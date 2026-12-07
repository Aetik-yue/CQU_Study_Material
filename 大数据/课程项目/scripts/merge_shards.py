# -*- coding: utf-8 -*-
"""
Steam 双机采集数据合并、全局去重、多语区抽样与质量统计脚本

用法示例：
  python scripts/merge_shards.py --inputs data/raw_A data/raw_B --out-dir data/merged --sample-size 2000
"""
import argparse
import glob
import json
import os
import random
import sys
from collections import Counter, defaultdict
from typing import Any, Dict, List, Set, Tuple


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


def resolve_path(p: str, base_dir: str) -> str:
    return p if os.path.isabs(p) else os.path.join(base_dir, p)


def collect_matching_files(input_dirs: List[str], pattern: str) -> List[str]:
    files: List[str] = []
    for d in input_dirs:
        files.extend(sorted(glob.glob(os.path.join(d, pattern))))
    return files


def merge_games(files: List[str], out_path: str) -> int:
    by_appid: Dict[str, Dict[str, Any]] = {}
    for fp in files:
        with open(fp, "r", encoding="utf-8", errors="replace") as f:
            for line in f:
                s = line.strip()
                if not s:
                    continue
                try:
                    obj = json.loads(s)
                except json.JSONDecodeError:
                    continue
                appid = str(obj.get("appid", ""))
                if not appid:
                    continue
                prev = by_appid.get(appid)
                if prev is None or int(obj.get("collected_at") or 0) >= int(prev.get("collected_at") or 0):
                    by_appid[appid] = obj

    with open(out_path, "w", encoding="utf-8") as out_f:
        for appid in sorted(by_appid.keys(), key=lambda x: int(x) if x.isdigit() else 0):
            out_f.write(json.dumps(by_appid[appid], ensure_ascii=False) + "\n")
    return len(by_appid)


def merge_patches(files: List[str], out_path: str) -> int:
    seen: Set[Tuple[str, str]] = set()
    rows: List[Dict[str, Any]] = []
    for fp in files:
        with open(fp, "r", encoding="utf-8", errors="replace") as f:
            for line in f:
                s = line.strip()
                if not s:
                    continue
                try:
                    obj = json.loads(s)
                except json.JSONDecodeError:
                    continue
                key = (str(obj.get("appid", "")), str(obj.get("gid", "")))
                if not key[0] or not key[1] or key in seen:
                    continue
                seen.add(key)
                rows.append(obj)

    rows.sort(key=lambda x: (str(x.get("appid", "")), -int(x.get("date") or 0)))
    with open(out_path, "w", encoding="utf-8") as out_f:
        for obj in rows:
            out_f.write(json.dumps(obj, ensure_ascii=False) + "\n")
    return len(rows)


def merge_ccu(files: List[str], out_path: str) -> int:
    by_appid: Dict[str, Dict[str, Any]] = {}
    for fp in files:
        with open(fp, "r", encoding="utf-8", errors="replace") as f:
            for line in f:
                s = line.strip()
                if not s:
                    continue
                try:
                    obj = json.loads(s)
                except json.JSONDecodeError:
                    continue
                appid = str(obj.get("appid", ""))
                if not appid:
                    continue
                prev = by_appid.get(appid)
                if prev is None or int(obj.get("collected_at") or 0) >= int(prev.get("collected_at") or 0):
                    by_appid[appid] = obj

    with open(out_path, "w", encoding="utf-8") as out_f:
        for appid in sorted(by_appid.keys(), key=lambda x: int(x) if x.isdigit() else 0):
            out_f.write(json.dumps(by_appid[appid], ensure_ascii=False) + "\n")
    return len(by_appid)


def merge_reviews_and_stats(files: List[str], out_path: str) -> Dict[str, Any]:
    seen_ids: Set[str] = set()
    raw_total = 0
    invalid_lines = 0
    unique_total = 0
    lang_counts: Counter = Counter()
    game_counts: Counter = Counter()
    filter_counts: Counter = Counter()
    author_games: Dict[str, Set[str]] = defaultdict(set)

    voted_up_cnt = 0
    refunded_cnt = 0
    steam_deck_cnt = 0
    dev_resp_cnt = 0

    with open(out_path, "w", encoding="utf-8") as out_f:
        for fp in files:
            with open(fp, "r", encoding="utf-8", errors="replace") as in_f:
                for line in in_f:
                    s = line.strip()
                    if not s:
                        continue
                    raw_total += 1
                    try:
                        obj = json.loads(s)
                    except json.JSONDecodeError:
                        invalid_lines += 1
                        continue
                    rid = str(obj.get("recommendationid", ""))
                    if not rid or rid in seen_ids:
                        continue
                    seen_ids.add(rid)
                    unique_total += 1

                    lang = str(obj.get("language") or "unknown")
                    appid = str(obj.get("appid") or "")
                    gname = str(obj.get("game_name") or appid)
                    flt = str(obj.get("fetch_filter", "unknown"))
                    ahash = str(obj.get("author_steamid_hash") or "")

                    lang_counts[lang] += 1
                    game_counts[f"{appid}:{gname}"] += 1
                    filter_counts[flt] += 1
                    if ahash and appid:
                        author_games[ahash].add(appid)

                    if obj.get("voted_up"):
                        voted_up_cnt += 1
                    if obj.get("refunded"):
                        refunded_cnt += 1
                    if obj.get("primarily_steam_deck"):
                        steam_deck_cnt += 1
                    if obj.get("has_dev_response"):
                        dev_resp_cnt += 1

                    out_f.write(json.dumps(obj, ensure_ascii=False) + "\n")

    cross_game_authors = sum(1 for apps in author_games.values() if len(apps) >= 2)
    size_mb = round(os.path.getsize(out_path) / (1024 * 1024), 2) if os.path.exists(out_path) else 0.0

    lang_dist = {
        k: {
            "count": v,
            "ratio_pct": round(100.0 * v / unique_total, 2) if unique_total else 0.0,
        }
        for k, v in lang_counts.most_common()
    }

    return {
        "raw_lines": raw_total,
        "invalid_lines": invalid_lines,
        "duplicate_removed": raw_total - invalid_lines - unique_total,
        "unique_reviews": unique_total,
        "file_size_mb": size_mb,
        "unique_games_covered": len(game_counts),
        "unique_authors": len(author_games),
        "cross_game_authors": cross_game_authors,
        "positive_rate_pct": round(100.0 * voted_up_cnt / unique_total, 2) if unique_total else 0.0,
        "refunded_count": refunded_cnt,
        "refunded_rate_pct": round(100.0 * refunded_cnt / unique_total, 2) if unique_total else 0.0,
        "primarily_steam_deck_count": steam_deck_cnt,
        "primarily_steam_deck_rate_pct": round(100.0 * steam_deck_cnt / unique_total, 2) if unique_total else 0.0,
        "has_dev_response_count": dev_resp_cnt,
        "has_dev_response_rate_pct": round(100.0 * dev_resp_cnt / unique_total, 2) if unique_total else 0.0,
        "language_distribution": lang_dist,
        "filter_distribution": dict(filter_counts),
        "game_distribution": dict(game_counts.most_common()),
    }


def stratified_sample_reviews(
    merged_reviews_path: str,
    sample_out_path: str,
    lang_dist: Dict[str, Dict[str, Any]],
    unique_total: int,
    sample_size: int,
    seed: int = 42,
) -> int:
    """按语区比例通过蓄水池采样流式抽取 sample_size 条样例，低内存防 OOM。"""
    if unique_total == 0 or sample_size <= 0:
        open(sample_out_path, "w", encoding="utf-8").close()
        return 0

    rng = random.Random(seed)
    target_total = min(sample_size, unique_total)
    quotas: Dict[str, int] = {}
    for lang, info in lang_dist.items():
        quotas[lang] = max(1, int(round(target_total * info["count"] / unique_total)))

    # 微调总数严格贴近 target_total
    diff = sum(quotas.values()) - target_total
    if diff != 0 and quotas:
        top_lang = max(quotas.keys(), key=lambda k: quotas[k])
        quotas[top_lang] = max(1, quotas[top_lang] - diff)

    reservoirs: Dict[str, List[str]] = defaultdict(list)
    seen_per_lang: Counter = Counter()

    with open(merged_reviews_path, "r", encoding="utf-8", errors="replace") as f:
        for line in f:
            s = line.strip()
            if not s:
                continue
            try:
                lang = str(json.loads(s).get("language") or "unknown")
            except json.JSONDecodeError:
                continue
            k = quotas.get(lang, 0)
            if k <= 0:
                continue
            seen_per_lang[lang] += 1
            n = seen_per_lang[lang]
            buf = reservoirs[lang]
            if len(buf) < k:
                buf.append(s + "\n")
            else:
                j = rng.randint(1, n)
                if j <= k:
                    buf[j - 1] = s + "\n"

    sampled: List[str] = []
    for buf in reservoirs.values():
        sampled.extend(buf)
    rng.shuffle(sampled)
    sampled = sampled[:target_total]

    with open(sample_out_path, "w", encoding="utf-8") as out_f:
        out_f.writelines(sampled)
    return len(sampled)


def main() -> None:
    setup_stdio()
    parser = argparse.ArgumentParser(description="Steam 双机分片合并与多语区统计")
    parser.add_argument("--inputs", nargs="+", default=["data/raw_A", "data/raw_B"], help="输入分片目录列表")
    parser.add_argument("--out-dir", default="data/merged", help="合并输出目录")
    parser.add_argument("--sample-size", type=int, default=2000, help="分层抽样输出条数（默认 2000）")
    args = parser.parse_args()

    base_dir = resolve_base_dir()
    in_dirs = [resolve_path(p, base_dir) for p in args.inputs]
    out_dir = resolve_path(args.out_dir, base_dir)
    os.makedirs(out_dir, exist_ok=True)

    review_files = collect_matching_files(in_dirs, "ods_reviews_*.jsonl")
    game_files = collect_matching_files(in_dirs, "dim_games_*.jsonl")
    patch_files = collect_matching_files(in_dirs, "dim_patches_*.jsonl")
    ccu_files = collect_matching_files(in_dirs, "dim_ccu_*.jsonl")

    if not review_files:
        print(f"[ERROR] 未在 {in_dirs} 中找到任何 ods_reviews_*.jsonl 文件！")
        sys.exit(1)

    games_cnt = merge_games(game_files, os.path.join(out_dir, "dim_games_all.jsonl"))
    patches_cnt = merge_patches(patch_files, os.path.join(out_dir, "dim_patches_all.jsonl"))
    ccu_cnt = merge_ccu(ccu_files, os.path.join(out_dir, "dim_ccu_all.jsonl"))

    merged_reviews_path = os.path.join(out_dir, "ods_reviews_all.jsonl")
    stats = merge_reviews_and_stats(review_files, merged_reviews_path)

    sample_out_path = os.path.join(out_dir, f"sample_{args.sample_size}_multi_lang.jsonl")
    sampled_cnt = stratified_sample_reviews(
        merged_reviews_path,
        sample_out_path,
        stats["language_distribution"],
        stats["unique_reviews"],
        args.sample_size,
    )

    summary = {
        "input_dirs": in_dirs,
        "output_dir": out_dir,
        "meta_counts": {
            "dim_games_all": games_cnt,
            "dim_patches_all": patches_cnt,
            "dim_ccu_all": ccu_cnt,
        },
        "sample_exported": {
            "file": os.path.basename(sample_out_path),
            "count": sampled_cnt,
        },
        "reviews_stats": stats,
    }

    summary_path = os.path.join(out_dir, "merge_summary.json")
    with open(summary_path, "w", encoding="utf-8") as f:
        json.dump(summary, f, ensure_ascii=False, indent=2)

    print("\n" + "=" * 72)
    print(f"[MERGE DONE] 输出目录: {out_dir}")
    print(f"  元数据覆盖: dim_games={games_cnt} 款 | dim_patches={patches_cnt} 条 | dim_ccu={ccu_cnt} 款")
    print(
        f"  评论汇总: 原始读取 {stats['raw_lines']} -> 去重移除 {stats['duplicate_removed']} -> "
        f"唯一评论 {stats['unique_reviews']} 条 ({stats['file_size_mb']} MB)"
    )
    print(
        f"  覆盖与作者: 游戏 {stats['unique_games_covered']} 款 | 去重作者 {stats['unique_authors']} | "
        f"跨作重复作者 {stats['cross_game_authors']}"
    )
    print(
        f"  关键指标占比: 好评 {stats['positive_rate_pct']}% | 退款 {stats['refunded_rate_pct']}% | "
        f"SteamDeck {stats['primarily_steam_deck_rate_pct']}% | 官方回复 {stats['has_dev_response_rate_pct']}%"
    )
    print("  语区分布:")
    for lang, info in stats["language_distribution"].items():
        print(f"    - {lang:12s}: {info['count']:7d} 条 ({info['ratio_pct']:5.2f}%)")
    print(f"  抽样输出: {sample_out_path} ({sampled_cnt} 条)")
    print(f"  统计报告: {summary_path}")
    print("=" * 72 + "\n")


if __name__ == "__main__":
    main()
