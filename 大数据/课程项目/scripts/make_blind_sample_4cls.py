# -*- coding: utf-8 -*-
"""
4 分类分层盲标抽样器（生成 100 条背靠背盲标集与弱监督对照基准）
严格不暴露分层来源 stratum，防止标注者产生心理暗示。

用法：
  python scripts/make_blind_sample_4cls.py
  python scripts/make_blind_sample_4cls.py --input data/merged/ods_reviews_all.jsonl --out-dir data/blind_label --total 100
"""
import argparse
import json
import os
import random
import re
import sys
from collections import defaultdict
from typing import Any, Dict, List


CJK_LANGUAGES = {"schinese", "tchinese", "japanese", "koreana"}
ART_CHAR_RE = re.compile(r"[\u2800-\u28ff\u2500-\u257f\u2580-\u259f]")
WS_RE = re.compile(r"\s+")

LABEL_GUIDE = {
    "0": "玩梗 / ASCII字符画 / 刷屏复读噪声（如摸猫猫、复制粘贴模板、跨作玩梗段子）",
    "1": "云玩家 / 浅尝无理由情绪宣泄（无具体论据的“好玩/垃圾/退钱/差评”短评）",
    "2": "高价值建设性好评（包含具体玩法、剧情、画面、音乐或机制正面论据）",
    "3": "高时长真爱差评 / 可行动痛点反馈（指出明确 Bug、优化、外挂、数值、本地化或运营硬伤的差评）",
}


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


def is_art_or_spam(text: str) -> bool:
    if not text:
        return False
    art_hits = len(ART_CHAR_RE.findall(text))
    no_space = WS_RE.sub("", text)
    total_len = len(no_space)
    if art_hits >= 6 or (total_len > 0 and art_hits / total_len > 0.25):
        return True
    if total_len >= 12:
        freq: Dict[str, int] = {}
        for ch in no_space:
            freq[ch] = freq.get(ch, 0) + 1
        max_cnt = max(freq.values()) if freq else 0
        if max_cnt / total_len > 0.60 and len(freq) <= 4:
            return True
    return False


def calc_unit_len(text: str, lang: str) -> int:
    cleaned = ART_CHAR_RE.sub(" ", text or "")
    cleaned = WS_RE.sub(" ", cleaned).strip()
    if not cleaned:
        return 0
    if lang in CJK_LANGUAGES:
        return len(WS_RE.sub("", cleaned))
    return len(cleaned.split())


def classify_stratum(obj: Dict[str, Any]) -> int:
    """返回弱先验分层编号 0/1/2/3，未命中返回 -1。"""
    text = obj.get("review_text") or ""
    lang = obj.get("language") or ""
    if lang not in {"schinese", "english", "japanese"}:
        return -1
    if not text.strip():
        return -1

    pt_min = int(obj.get("playtime_at_review") or 0)
    votes_funny = int(obj.get("votes_funny") or 0)
    voted_up = bool(obj.get("voted_up", False))
    refunded = bool(obj.get("refunded", False))
    art = is_art_or_spam(text)
    ulen = calc_unit_len(text, lang)

    if art or (votes_funny >= 5 and ulen <= 25) or (votes_funny >= 3 and ulen <= 10):
        return 0
    if (pt_min <= 120 or refunded) and 1 <= ulen <= 15:
        return 1
    if (not voted_up) and pt_min >= 1800 and ulen >= 30:
        return 3
    if voted_up and pt_min >= 600 and ulen >= 40:
        return 2
    return -1


def reservoir_push(buf: List[Dict[str, Any]], seen_cnt: int, item: Dict[str, Any], cap: int, rng: random.Random) -> None:
    if len(buf) < cap:
        buf.append(item)
    else:
        j = rng.randint(1, seen_cnt)
        if j <= cap:
            buf[j - 1] = item


def main() -> None:
    setup_stdio()
    parser = argparse.ArgumentParser(description="生成 100 条 4 分类双人盲标集")
    parser.add_argument("--input", default="data/merged/ods_reviews_all.jsonl", help="合并后的全量评论 JSONL")
    parser.add_argument("--out-dir", default="data/blind_label", help="盲标文件输出目录")
    parser.add_argument("--total", type=int, default=100, help="抽取总条数（4 的倍数，默认 100）")
    parser.add_argument("--seed", type=int, default=42, help="固定随机种子")
    args = parser.parse_args()

    base_dir = resolve_base_dir()
    in_path = args.input if os.path.isabs(args.input) else os.path.join(base_dir, args.input)
    out_dir = args.out_dir if os.path.isabs(args.out_dir) else os.path.join(base_dir, args.out_dir)
    os.makedirs(out_dir, exist_ok=True)

    if not os.path.exists(in_path):
        print(f"[ERROR] 输入文件不存在: {in_path}")
        sys.exit(1)

    rng = random.Random(args.seed)
    per_stratum = args.total // 4
    # 每层内语区目标配额（以简中为主 + 少量英日对照）
    lang_caps = {"schinese": max(150, per_stratum * 3), "english": 40, "japanese": 30}
    pools: Dict[int, Dict[str, List[Dict[str, Any]]]] = {s: defaultdict(list) for s in (0, 1, 2, 3)}
    seen_counts: Dict[int, Dict[str, int]] = {s: defaultdict(int) for s in (0, 1, 2, 3)}

    with open(in_path, "r", encoding="utf-8", errors="replace") as f:
        for line in f:
            s = line.strip()
            if not s:
                continue
            try:
                obj = json.loads(s)
            except json.JSONDecodeError:
                continue
            st = classify_stratum(obj)
            if st == -1:
                continue
            lang = obj.get("language") or ""
            seen_counts[st][lang] += 1
            reservoir_push(pools[st][lang], seen_counts[st][lang], obj, lang_caps[lang], rng)

    selected_pairs = []
    stratum_names = {
        0: "stratum_0_noise",
        1: "stratum_1_shallow",
        2: "stratum_2_pos_deep",
        3: "stratum_3_neg_hardcore",
    }
    lang_targets = {
        "schinese": int(round(per_stratum * 50 / 60)),
        "english": int(round(per_stratum * 6 / 60)),
        "japanese": per_stratum - int(round(per_stratum * 50 / 60)) - int(round(per_stratum * 6 / 60)),
    }

    for st in (0, 1, 2, 3):
        picked: List[Dict[str, Any]] = []
        used_ids = set()
        for lang, k in lang_targets.items():
            cand = pools[st][lang]
            take = min(k, len(cand))
            for item in rng.sample(cand, take):
                picked.append(item)
                used_ids.add(item["recommendationid"])

        # 若某语区候选不足，从同层其他语区池补齐到 per_stratum
        if len(picked) < per_stratum:
            rest = [x for lang in ("schinese", "english", "japanese") for x in pools[st][lang] if x["recommendationid"] not in used_ids]
            need = min(per_stratum - len(picked), len(rest))
            for item in rng.sample(rest, need):
                picked.append(item)
                used_ids.add(item["recommendationid"])

        for item in picked:
            selected_pairs.append((st, item))

    rng.shuffle(selected_pairs)

    items_blind = []
    weak_refs = []
    for idx, (st, obj) in enumerate(selected_pairs, 1):
        pt_hours = round(float(obj.get("playtime_at_review") or 0) / 60.0, 2)
        items_blind.append(
            {
                "sample_id": idx,
                "recommendationid": str(obj.get("recommendationid", "")),
                "appid": str(obj.get("appid", "")),
                "game_name": obj.get("game_name") or "",
                "language": obj.get("language") or "",
                "voted_up": bool(obj.get("voted_up", False)),
                "playtime_at_review_hours": pt_hours,
                "refunded": bool(obj.get("refunded", False)),
                "review_text": obj.get("review_text") or "",
                "human_label": None,
            }
        )
        weak_refs.append(
            {
                "sample_id": idx,
                "recommendationid": str(obj.get("recommendationid", "")),
                "stratum": stratum_names[st],
                "weak_label_4cls": st,
                "weak_label_2cls": 1 if st in (2, 3) else 0,
            }
        )

    for who in ("A", "B"):
        out_file = os.path.join(out_dir, f"blind_{len(items_blind)}_for_{who}.json")
        doc = {
            "meta": {
                "total": len(items_blind),
                "seed": args.seed,
                "annotator": who,
                "label_guide": LABEL_GUIDE,
                "instructions": "请逐条填写 human_label 为整数 0 / 1 / 2 / 3，两人背靠背独立完成，严禁参考 weak_ref。",
            },
            "items": items_blind,
        }
        with open(out_file, "w", encoding="utf-8") as f:
            json.dump(doc, f, ensure_ascii=False, indent=2)

    ref_file = os.path.join(out_dir, f"blind_{len(items_blind)}_weak_ref.json")
    with open(ref_file, "w", encoding="utf-8") as f:
        json.dump(weak_refs, f, ensure_ascii=False, indent=2)

    print(f"[BLIND] 已生成 {len(items_blind)} 条 4 分类盲标集 -> {out_dir}")
    for st in (0, 1, 2, 3):
        cnt = sum(1 for x in weak_refs if x["weak_label_4cls"] == st)
        print(f"  - {stratum_names[st]:24s}: {cnt} 条 (命中候选总池 schinese={seen_counts[st]['schinese']}, en={seen_counts[st]['english']}, jp={seen_counts[st]['japanese']})")


if __name__ == "__main__":
    main()
