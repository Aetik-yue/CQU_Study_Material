# -*- coding: utf-8 -*-
"""
Steam 多源多语区异步采集脚本（电脑 B 分片 | 独立单文件，零内部模块依赖）
适配 2026-10-22 Steam 新版接口：https://api.steampowered.com/IUserReviewsService/GetAppReviews/v1/

依赖：pip install requests
用法示例：
  1. 烟雾自检（验证 4 接口与代理联通）：
     python scripts/crawl_pc_B.py --smoke-test --out-dir data/smoke_test_B
  2. 先抓约 2000 条多语区样例上 HDFS 调试 PySpark：
     python scripts/crawl_pc_B.py --sample-only
  3. 正式全量挂机采集（约 20 万~23 万条，支持断点续传）：
     python scripts/crawl_pc_B.py --workers 3 --scale 1.0
"""
import argparse
import concurrent.futures
import hashlib
import html
import json
import os
import random
import re
import signal
import sys
import threading
import time
from typing import Any, Dict, List, Optional, Set, Tuple

import requests

# ==================== 双机全局唯一共享配置 ====================
SHARD = "B"
STEAM_ID_HASH_SALT = "CQU_STEAM_BIGDATA_2026_V2"  # 双机必须完全一致，保证跨机用户哈希统一

# 电脑 B 专属 15 款游戏（与 A 零重叠，含 4 款 ★五语区重点对照）
# tuple: (appid, game_name, game_group, is_five_lang)
GAMES = [
    ("1142710", "Total War: WARHAMMER III", "A_逆袭反转", False),
    ("582010", "Monster Hunter: World", "A_逆袭反转", False),
    ("2357570", "Overwatch 2", "B_轰炸翻车", True),
    ("2246340", "Monster Hunter Wilds", "B_轰炸翻车", True),
    ("949230", "Cities: Skylines II", "B_轰炸翻车", False),
    ("1172470", "Apex Legends", "B_轰炸翻车", False),
    ("578080", "PUBG: BATTLEGROUNDS", "C_长线网游", False),
    ("230410", "Warframe", "C_长线网游", False),
    ("1085660", "Destiny 2", "C_长线网游", False),
    ("1623730", "Palworld", "D_国产热点", True),
    ("1366540", "戴森球计划", "D_国产热点", False),
    ("1086940", "Baldur's Gate 3", "D_国产热点", False),
    ("1245620", "Elden Ring", "E_神作基线", True),
    ("1174180", "Red Dead Redemption 2", "E_神作基线", False),
    ("367520", "Hollow Knight", "E_神作基线", False),
]

FIVE_LANG_QUOTAS = {
    "schinese": 10000,
    "english": 5000,
    "japanese": 2200,
    "tchinese": 800,
    "koreana": 800,
}

BASE_LANG_QUOTAS = {
    "schinese": 9500,
    "english": 2500,
    "japanese": 800,
}

EXTRA_TOP_HELPFUL_SCHINESE = 200  # filter=3 历史高赞补充条数

URL_REVIEWS = "https://api.steampowered.com/IUserReviewsService/GetAppReviews/v1/"
URL_APPDETAILS = "https://store.steampowered.com/api/appdetails"
URL_NEWS = "https://api.steampowered.com/ISteamNews/GetNewsForApp/v2/"
URL_CCU = "https://api.steampowered.com/ISteamUserStats/GetNumberOfCurrentPlayers/v1/"

USER_AGENT = (
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) "
    "AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36"
)
TAG_RE = re.compile(r"<[^>]+>|\[/?[a-zA-Z*][^\]]*\]")
WS_RE = re.compile(r"\s+")

_thread_local = threading.local()
_stop_event = threading.Event()


def setup_stdio() -> None:
    try:
        sys.stdout.reconfigure(encoding="utf-8", errors="replace")
        sys.stderr.reconfigure(encoding="utf-8", errors="replace")
    except Exception:
        pass


def resolve_base_dir() -> str:
    script_dir = os.path.dirname(os.path.abspath(__file__))
    if os.path.basename(script_dir).lower() == "scripts":
        return os.path.dirname(script_dir)
    return script_dir


def get_session(proxy: Optional[str]) -> requests.Session:
    sess = getattr(_thread_local, "session", None)
    if sess is None:
        sess = requests.Session()
        sess.headers.update({"User-Agent": USER_AGENT, "Accept-Language": "zh-CN,zh;q=0.9,en;q=0.8"})
        if proxy:
            sess.trust_env = False
            sess.proxies = {"http": proxy, "https": proxy}
        else:
            sess.trust_env = True
        _thread_local.session = sess
    return sess


def safe_int(val: Any) -> Optional[int]:
    if val is None or val == "":
        return None
    try:
        return int(val)
    except (TypeError, ValueError):
        return None


def safe_float(val: Any) -> Optional[float]:
    if val is None or val == "":
        return None
    try:
        return float(val)
    except (TypeError, ValueError):
        return None


def hash_steamid(steamid: Any) -> str:
    raw = f"{STEAM_ID_HASH_SALT}:{str(steamid or '')}"
    return hashlib.sha256(raw.encode("utf-8")).hexdigest()


def clean_snippet(raw: str, max_len: int = 500) -> str:
    if not raw:
        return ""
    text = html.unescape(raw)
    text = TAG_RE.sub(" ", text)
    text = WS_RE.sub(" ", text).strip()
    return text[:max_len]


def request_json(
    url: str,
    params: Dict[str, Any],
    proxy: Optional[str],
    timeout: int = 20,
    max_retries: int = 5,
) -> Optional[Dict[str, Any]]:
    sess = get_session(proxy)
    for attempt in range(1, max_retries + 1):
        if _stop_event.is_set():
            return None
        try:
            resp = sess.get(url, params=params, timeout=timeout)
            if resp.status_code == 200:
                return resp.json()
            if resp.status_code == 429:
                wait_s = min(60.0, 8.0 * attempt + random.uniform(1.0, 3.0))
                print(f"[WARN] HTTP 429 限流，等待 {wait_s:.1f}s 后重试 ({attempt}/{max_retries})...")
                time.sleep(wait_s)
                continue
            if resp.status_code in (500, 502, 503, 504):
                time.sleep(min(20.0, 2.0 ** attempt + random.uniform(0.2, 1.0)))
                continue
            print(f"[WARN] 请求异常 HTTP {resp.status_code}: {url} -> {resp.text[:160]}")
            return None
        except Exception as exc:
            if attempt == max_retries:
                print(f"[WARN] 请求失败已达最大重试次数: {url} | {type(exc).__name__}: {exc}")
                return None
            time.sleep(min(20.0, 1.8 ** attempt + random.uniform(0.2, 0.8)))
    return None


def probe_connectivity(proxy: Optional[str]) -> bool:
    print(f"[INIT] 正在测试 Steam 新接口连通性 (SHARD={SHARD}, proxy={proxy or '系统环境默认'})...")
    payload = {
        "appid": int(GAMES[0][0]),
        "languages": ["schinese"],
        "filter": 1,
        "purchase_type": "all",
        "num_per_page": 1,
        "cursor": "*",
    }
    data = request_json(
        URL_REVIEWS,
        {"input_json": json.dumps(payload)},
        proxy=proxy,
        timeout=15,
        max_retries=2,
    )
    revs = (data or {}).get("response", {}).get("reviews")
    if isinstance(revs, list) and len(revs) > 0:
        print("[INIT] 连通性自检通过！Steam 新版 GetAppReviews/v1 接口正常返回 JSON。")
        return True

    print("\n" + "=" * 68)
    print("[ERROR] 无法连通 Steam 官方接口 (api.steampowered.com)！")
    print("排查建议：")
    print("  1. 国内直连 Steam 接口通常会超时，请先开启代理工具（如 Clash/v2rayN）；")
    print("  2. 显式传入代理参数重试，例如：--proxy http://127.0.0.1:7897 或 10809；")
    print("  3. 确认命令行环境变量 HTTP_PROXY / HTTPS_PROXY 未指向无效端口。")
    print("=" * 68 + "\n")
    return False


def load_existing_ids(filepath: str, key_fields: Tuple[str, ...]) -> Set[Tuple[str, ...]]:
    seen: Set[Tuple[str, ...]] = set()
    if not os.path.exists(filepath):
        return seen
    with open(filepath, "r", encoding="utf-8", errors="replace") as f:
        for line in f:
            line = line.strip()
            if not line:
                continue
            try:
                obj = json.loads(line)
                seen.add(tuple(str(obj.get(k, "")) for k in key_fields))
            except json.JSONDecodeError:
                continue
    return seen


def append_jsonl(filepath: str, rows: List[Dict[str, Any]], lock: threading.Lock) -> None:
    if not rows:
        return
    lines = [json.dumps(r, ensure_ascii=False) + "\n" for r in rows]
    with lock:
        with open(filepath, "a", encoding="utf-8") as f:
            f.writelines(lines)


def load_checkpoint(ckpt_path: str) -> Dict[str, Dict[str, Any]]:
    if not os.path.exists(ckpt_path):
        return {}
    try:
        with open(ckpt_path, "r", encoding="utf-8") as f:
            data = json.load(f)
            return data if isinstance(data, dict) else {}
    except Exception:
        return {}


def save_checkpoint(ckpt_path: str, ckpt_data: Dict[str, Dict[str, Any]], lock: threading.Lock) -> None:
    with lock:
        tmp_path = ckpt_path + ".tmp"
        with open(tmp_path, "w", encoding="utf-8") as f:
            json.dump(ckpt_data, f, ensure_ascii=False, indent=2)
        os.replace(tmp_path, ckpt_path)


def collect_metadata(
    games: List[Tuple[str, str, str, bool]],
    out_dir: str,
    proxy: Optional[str],
    write_lock: threading.Lock,
) -> None:
    """采集 dim_games（串行 1.5s 防限流）、dim_patches（ISteamNews）与 dim_ccu。"""
    games_path = os.path.join(out_dir, f"dim_games_{SHARD}.jsonl")
    patches_path = os.path.join(out_dir, f"dim_patches_{SHARD}.jsonl")
    ccu_path = os.path.join(out_dir, f"dim_ccu_{SHARD}.jsonl")

    seen_games = load_existing_ids(games_path, ("appid",))
    seen_patches = load_existing_ids(patches_path, ("appid", "gid"))
    seen_ccu = load_existing_ids(ccu_path, ("appid",))

    print(f"[META] 开始采集 {len(games)} 款游戏的静态详情、补丁日志与实时 CCU...")
    for idx, (appid, gname, ggroup, _) in enumerate(games, 1):
        if _stop_event.is_set():
            break
        now_ts = int(time.time())

        # 1. appdetails（串行 + 1.5s 延时保护）
        if (appid,) not in seen_games:
            detail_json = request_json(
                URL_APPDETAILS,
                {"appids": appid, "cc": "cn", "l": "schinese"},
                proxy=proxy,
            )
            entry = (detail_json or {}).get(appid, {})
            if entry.get("success") and isinstance(entry.get("data"), dict):
                d = entry["data"]
                pov = d.get("price_overview") if isinstance(d.get("price_overview"), dict) else {}
                mc = d.get("metacritic") if isinstance(d.get("metacritic"), dict) else {}
                rd = d.get("release_date") if isinstance(d.get("release_date"), dict) else {}
                row = {
                    "appid": appid,
                    "name": d.get("name") or gname,
                    "game_group": ggroup,
                    "is_free": bool(d.get("is_free", False)),
                    "price_initial_cny": round(safe_int(pov.get("initial")) / 100.0, 2)
                    if safe_int(pov.get("initial")) is not None
                    else 0.0,
                    "price_final_cny": round(safe_int(pov.get("final")) / 100.0, 2)
                    if safe_int(pov.get("final")) is not None
                    else 0.0,
                    "discount_percent": safe_int(pov.get("discount_percent")) or 0,
                    "metacritic_score": safe_int(mc.get("score")),
                    "release_date": rd.get("date") or "",
                    "developers": d.get("developers") or [],
                    "publishers": d.get("publishers") or [],
                    "genres": [g.get("description") for g in (d.get("genres") or []) if isinstance(g, dict)],
                    "categories": [c.get("description") for c in (d.get("categories") or []) if isinstance(c, dict)],
                    "dlc_count": len(d.get("dlc") or []),
                    "collected_at": now_ts,
                }
                append_jsonl(games_path, [row], write_lock)
                seen_games.add((appid,))
            time.sleep(1.5)

        # 2. ISteamNews 补丁事件流
        news_json = request_json(
            URL_NEWS,
            {"appid": appid, "count": 100, "feeds": "steam_community_announcements"},
            proxy=proxy,
        )
        news_items = (news_json or {}).get("appnews", {}).get("newsitems", [])
        new_patch_rows: List[Dict[str, Any]] = []
        for item in news_items:
            gid = str(item.get("gid", ""))
            if not gid or (appid, gid) in seen_patches:
                continue
            seen_patches.add((appid, gid))
            new_patch_rows.append(
                {
                    "appid": appid,
                    "gid": gid,
                    "title": item.get("title") or "",
                    "date": safe_int(item.get("date")) or 0,
                    "feedname": item.get("feedname") or "",
                    "url": item.get("url") or "",
                    "contents_snippet": clean_snippet(item.get("contents") or "", 500),
                    "collected_at": now_ts,
                }
            )
        append_jsonl(patches_path, new_patch_rows, write_lock)

        # 3. 实时在线人数 CCU
        if (appid,) not in seen_ccu:
            ccu_json = request_json(URL_CCU, {"appid": appid}, proxy=proxy)
            resp_obj = (ccu_json or {}).get("response", {})
            ccu_row = {
                "appid": appid,
                "game_name": gname,
                "player_count": safe_int(resp_obj.get("player_count")) if resp_obj.get("result") == 1 else None,
                "collected_at": now_ts,
            }
            append_jsonl(ccu_path, [ccu_row], write_lock)
            seen_ccu.add((appid,))

        print(f"[META] ({idx}/{len(games)}) {gname} ({appid}) 元数据与补丁({len(new_patch_rows)}条)已落盘")


def flatten_review(
    rev: Dict[str, Any],
    appid: str,
    game_name: str,
    game_group: str,
    fetch_filter: int,
    now_ts: int,
) -> Dict[str, Any]:
    author = rev.get("author") if isinstance(rev.get("author"), dict) else {}
    pf = safe_int(author.get("playtime_forever"))
    par = safe_int(author.get("playtime_at_review"))
    post_pt = max(0, pf - par) if (pf is not None and par is not None) else None
    dev_resp_raw = rev.get("developer_response") or ""
    ts_dev = safe_int(rev.get("timestamp_dev_responded"))

    return {
        "recommendationid": str(rev.get("recommendationid", "")),
        "appid": str(appid),
        "game_name": game_name,
        "game_group": game_group,
        "language": rev.get("language") or "",
        "fetch_filter": fetch_filter,
        "author_steamid_hash": hash_steamid(author.get("steamid")),
        "author_num_games_owned": safe_int(author.get("num_games_owned")),
        "author_num_reviews": safe_int(author.get("num_reviews")),
        "author_last_played": safe_int(author.get("last_played")),
        "playtime_forever": pf,
        "playtime_at_review": par,
        "playtime_last_two_weeks": safe_int(author.get("playtime_last_two_weeks")),
        "post_review_playtime": post_pt,
        "voted_up": bool(rev.get("voted_up", False)),
        "review_text": rev.get("review") or "",
        "timestamp_created": safe_int(rev.get("timestamp_created")),
        "timestamp_updated": safe_int(rev.get("timestamp_updated")),
        "timestamp_dev_responded": ts_dev,
        "has_dev_response": bool(dev_resp_raw or ts_dev),
        "developer_response": str(dev_resp_raw)[:500],
        "votes_up": safe_int(rev.get("votes_up")) or 0,
        "votes_funny": safe_int(rev.get("votes_funny")) or 0,
        "weighted_vote_score": safe_float(rev.get("weighted_vote_score")) or 0.0,
        "comment_count": safe_int(rev.get("comment_count")) or 0,
        "steam_purchase": bool(rev.get("steam_purchase", False)),
        "received_for_free": bool(rev.get("received_for_free", False)),
        "written_during_early_access": bool(rev.get("written_during_early_access", False)),
        "primarily_steam_deck": bool(rev.get("primarily_steam_deck", False)),
        "refunded": bool(rev.get("refunded", False)),
        "collected_at": now_ts,
    }


def run_review_task(
    task: Dict[str, Any],
    reviews_path: str,
    ckpt_path: str,
    ckpt_data: Dict[str, Dict[str, Any]],
    seen_rec_ids: Set[str],
    seen_lock: threading.Lock,
    write_lock: threading.Lock,
    ckpt_lock: threading.Lock,
    proxy: Optional[str],
) -> Tuple[str, int]:
    appid = task["appid"]
    gname = task["game_name"]
    ggroup = task["game_group"]
    lang = task["language"]
    flt = task["filter"]
    target = task["target"]
    task_key = f"{appid}_{lang}_{flt}"

    state = ckpt_data.get(task_key, {"cursor": "*", "fetched": 0, "done": False})
    if state.get("done") or state.get("fetched", 0) >= target:
        return task_key, 0

    cursor = state.get("cursor") or "*"
    fetched = int(state.get("fetched", 0))
    newly_added = 0
    zero_new_streak = 0

    while fetched < target and not _stop_event.is_set():
        page_size = min(100, max(20, target - fetched))
        payload = {
            "appid": int(appid),
            "languages": [lang],
            "filter": flt,
            "purchase_type": "all",
            "num_per_page": page_size,
            "cursor": cursor,
        }
        resp_json = request_json(
            URL_REVIEWS,
            {"input_json": json.dumps(payload)},
            proxy=proxy,
        )
        if not resp_json or "response" not in resp_json:
            break

        body = resp_json["response"]
        revs = body.get("reviews") or []
        next_cursor = body.get("cursor")

        if not revs:
            state["done"] = True
            ckpt_data[task_key] = state
            save_checkpoint(ckpt_path, ckpt_data, ckpt_lock)
            break

        now_ts = int(time.time())
        batch_rows: List[Dict[str, Any]] = []
        with seen_lock:
            for rev in revs:
                rid = str(rev.get("recommendationid", ""))
                if not rid or rid in seen_rec_ids:
                    continue
                seen_rec_ids.add(rid)
                batch_rows.append(flatten_review(rev, appid, gname, ggroup, flt, now_ts))

        if batch_rows:
            append_jsonl(reviews_path, batch_rows, write_lock)
            fetched += len(batch_rows)
            newly_added += len(batch_rows)
            zero_new_streak = 0
        else:
            zero_new_streak += 1

        is_end = (
            not next_cursor
            or next_cursor == cursor
            or fetched >= target
            or zero_new_streak >= 2
        )
        cursor = next_cursor or cursor
        state = {"cursor": cursor, "fetched": fetched, "done": is_end}
        ckpt_data[task_key] = state
        save_checkpoint(ckpt_path, ckpt_data, ckpt_lock)

        if is_end:
            break
        time.sleep(random.uniform(0.35, 0.75))

    print(f"[REV-{SHARD}] {gname}({appid}) [{lang}|f={flt}] +{newly_added} 条 (累计 {fetched}/{target})")
    return task_key, newly_added


def build_tasks(
    games: List[Tuple[str, str, str, bool]],
    scale: float,
    sample_only: bool,
    smoke_test: bool,
) -> List[Dict[str, Any]]:
    tasks: List[Dict[str, Any]] = []
    if smoke_test:
        for appid, gname, ggroup, _ in games[:2]:
            tasks.append({"appid": appid, "game_name": gname, "game_group": ggroup, "language": "schinese", "filter": 1, "target": 50})
            tasks.append({"appid": appid, "game_name": gname, "game_group": ggroup, "language": "english", "filter": 1, "target": 30})
        return tasks

    if sample_only:
        sample_quotas = {"schinese": 100, "english": 30, "japanese": 15}
        for appid, gname, ggroup, _ in games:
            for lang, q in sample_quotas.items():
                tasks.append({"appid": appid, "game_name": gname, "game_group": ggroup, "language": lang, "filter": 1, "target": q})
        return tasks

    for appid, gname, ggroup, is_five_lang in games:
        quotas = FIVE_LANG_QUOTAS if is_five_lang else BASE_LANG_QUOTAS
        for lang, base_q in quotas.items():
            scaled_q = max(50, int(round(base_q * scale)))
            tasks.append({"appid": appid, "game_name": gname, "game_group": ggroup, "language": lang, "filter": 1, "target": scaled_q})
        helpful_q = max(50, int(round(EXTRA_TOP_HELPFUL_SCHINESE * scale)))
        tasks.append({"appid": appid, "game_name": gname, "game_group": ggroup, "language": "schinese", "filter": 3, "target": helpful_q})
    return tasks


def export_sample_file(reviews_path: str, sample_path: str, limit: int = 2000) -> int:
    if not os.path.exists(reviews_path):
        return 0
    by_lang: Dict[str, List[str]] = {}
    with open(reviews_path, "r", encoding="utf-8", errors="replace") as f:
        for line in f:
            s = line.strip()
            if not s:
                continue
            try:
                lang = json.loads(s).get("language") or "other"
                by_lang.setdefault(lang, []).append(s + "\n")
            except json.JSONDecodeError:
                continue

    selected: List[str] = []
    total_avail = sum(len(v) for v in by_lang.values())
    if total_avail <= limit:
        for v in by_lang.values():
            selected.extend(v)
    else:
        for lang, lines in by_lang.items():
            k = max(1, int(round(limit * len(lines) / total_avail)))
            selected.extend(random.sample(lines, min(k, len(lines))))
        selected = selected[:limit]

    random.shuffle(selected)
    with open(sample_path, "w", encoding="utf-8") as f:
        f.writelines(selected)
    return len(selected)


def main() -> None:
    setup_stdio()
    parser = argparse.ArgumentParser(description=f"Steam 多源多语区采集器（电脑 {SHARD} 分片）")
    parser.add_argument("--out-dir", default=None, help=f"输出目录（默认 data/raw_{SHARD}）")
    parser.add_argument("--proxy", default=None, help="HTTP 代理地址，例如 http://127.0.0.1:7897")
    parser.add_argument("--workers", type=int, default=3, help="并发线程数（默认 3）")
    parser.add_argument("--scale", type=float, default=1.0, help="配额缩放系数（如 0.5 抓一半）")
    parser.add_argument("--sample-only", action="store_true", help="快速抓取约 2000 条多语区样例")
    parser.add_argument("--smoke-test", action="store_true", help="仅抓前 2 款少量数据验证全链路")
    parser.add_argument("--skip-meta", action="store_true", help="跳过 appdetails / ISteamNews / CCU")
    args = parser.parse_args()

    def handle_sig(signum, frame):
        print("\n[CTRL+C] 收到中断信号，正在等待当前页落盘与断点保存...")
        _stop_event.set()

    signal.signal(signal.SIGINT, handle_sig)

    base_dir = resolve_base_dir()
    out_dir = args.out_dir if args.out_dir else os.path.join("data", f"raw_{SHARD}")
    if not os.path.isabs(out_dir):
        out_dir = os.path.join(base_dir, out_dir)
    os.makedirs(out_dir, exist_ok=True)

    if not probe_connectivity(args.proxy):
        sys.exit(1)

    target_games = GAMES[:2] if args.smoke_test else GAMES
    write_lock = threading.Lock()
    seen_lock = threading.Lock()
    ckpt_lock = threading.Lock()

    if not args.skip_meta:
        collect_metadata(target_games, out_dir, args.proxy, write_lock)

    reviews_path = os.path.join(out_dir, f"ods_reviews_{SHARD}.jsonl")
    ckpt_suffix = "_smoke" if args.smoke_test else ("_sample" if args.sample_only else "")
    ckpt_path = os.path.join(out_dir, f"checkpoint_{SHARD}{ckpt_suffix}.json")

    ckpt_data = load_checkpoint(ckpt_path)
    existing_keys = load_existing_ids(reviews_path, ("recommendationid",))
    seen_rec_ids = {k[0] for k in existing_keys if k[0]}
    print(f"[INIT] 已有去重评论数: {len(seen_rec_ids)} | 断点文件: {os.path.basename(ckpt_path)}")

    tasks = build_tasks(GAMES, args.scale, args.sample_only, args.smoke_test)
    total_target = sum(t["target"] for t in tasks)
    print(f"[TASK] 分片 {SHARD} 共 {len(tasks)} 个语言子任务，目标增量约 {total_target} 条，并发度={args.workers}")

    start_t = time.time()
    total_new = 0
    with concurrent.futures.ThreadPoolExecutor(max_workers=max(1, args.workers)) as pool:
        futs = [
            pool.submit(
                run_review_task,
                t,
                reviews_path,
                ckpt_path,
                ckpt_data,
                seen_rec_ids,
                seen_lock,
                write_lock,
                ckpt_lock,
                args.proxy,
            )
            for t in tasks
        ]
        for fut in concurrent.futures.as_completed(futs):
            _, added = fut.result()
            total_new += added

    if args.sample_only:
        sample_path = os.path.join(out_dir, f"sample_2000_multi_lang_{SHARD}.jsonl")
        cnt = export_sample_file(reviews_path, sample_path, limit=2000)
        print(f"[SAMPLE] 已生成多语区样例文件 ({cnt} 条): {sample_path}")

    elapsed = time.time() - start_t
    print(f"[DONE] 分片 {SHARD} 本次新增 {total_new} 条（总去重 {len(seen_rec_ids)} 条），耗时 {elapsed:.1f}s -> {out_dir}")


if __name__ == "__main__":
    main()
