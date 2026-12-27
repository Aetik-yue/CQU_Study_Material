# -*- coding: utf-8 -*-
"""
本地全量 JSONL 数据统一加载与清洗工具（与 PySpark 清洗口径完全一致）
供 build_absa_hnsw.py 与 build_local_full_tables.py 复用，避免逻辑重复。
"""

import gzip
import json
import pathlib
import re
import time

import numpy as np
import pandas as pd

from train_7models_ablation import (
    BRAILLE_BOX_RE,
    CJK_LANGS,
    PUNCT_SPACE_RE,
    REPEAT_SPAM_RE,
    VALID_LANGS,
)


def _open_text_auto(path):
    """自动识别 .gz 压缩文件与普通 UTF-8 文本文件并返回文件句柄。"""
    p = str(path)
    if p.endswith(".gz"):
        return gzip.open(p, "rt", encoding="utf-8")
    return open(p, "r", encoding="utf-8")


def load_meta_files(games_path, ccu_path=None, patches_path=None):
    """加载游戏静态维表、实时在线人数（CCU）维表与按时间排序的官方补丁事件表。"""
    games_meta = {}
    with _open_text_auto(games_path) as f:
        for line in f:
            g = json.loads(line)
            games_meta[str(g["appid"])] = g

    ccu_meta = {}
    if ccu_path and pathlib.Path(ccu_path).exists():
        with _open_text_auto(ccu_path) as f:
            for line in f:
                c = json.loads(line)
                ccu_meta[str(c["appid"])] = int(c["player_count"])

    patches_by_app = {}
    if patches_path and pathlib.Path(patches_path).exists():
        with _open_text_auto(patches_path) as f:
            for line in f:
                p = json.loads(line)
                aid = str(p.get("appid") or "")
                dt = p.get("date")
                if aid and dt is not None:
                    patches_by_app.setdefault(aid, []).append((int(dt), str(p.get("gid") or ""), str(p.get("title") or "")))
        for aid in patches_by_app:
            patches_by_app[aid].sort(key=lambda x: x[0])

    return games_meta, ccu_meta, patches_by_app


def load_cleaned_reviews(reviews_path, negative_only=False, min_playtime_minutes=None):
    """
    按与云端 PySpark (spark_clean_qc.py) 完全一致的六维质控口径加载全量评论。
    支持直接读取 .jsonl 或 .jsonl.gz，可按差评标记与最低游玩时长过滤（如 30h+ 硬核差评）。
    """
    t0 = time.time()
    records = []
    with _open_text_auto(reviews_path) as f:
        for line in f:
            r = json.loads(line)
            # 1) 语区合法性过滤与差评筛选
            lang = r.get("language") or "unknown"
            if lang not in VALID_LANGS:
                continue
            voted_up = bool(r.get("voted_up", False))
            if negative_only and voted_up:
                continue
            # 2) 时间戳与游玩时长合法性校验及防倒挂修正
            ts_created = int(r.get("timestamp_created") or 0)
            pt_forever = int(r.get("playtime_forever") or 0)
            if ts_created <= 0 or pt_forever < 0:
                continue
            raw_pt_rev = r.get("playtime_at_review")
            pt_at_rev = int(raw_pt_rev) if raw_pt_rev is not None else pt_forever
            if pt_at_rev < 0:
                continue
            if min_playtime_minutes is not None and pt_at_rev < min_playtime_minutes:
                continue
            pt_forever = max(pt_forever, pt_at_rev)
            post_pt = max(0, pt_forever - pt_at_rev)

            # 3) ASCII 盲文字符画/复读刷屏先打标再清洗，并按语种对齐有效长度
            txt = r.get("review_text") or ""
            art_hits = len(BRAILLE_BOX_RE.findall(txt))
            is_spam = (art_hits >= 3) or bool(REPEAT_SPAM_RE.search(txt))
            clean_txt = re.sub(r"\s+", " ", BRAILLE_BOX_RE.sub(" ", txt)).strip()
            if lang in CJK_LANGS:
                ulen = len(PUNCT_SPACE_RE.sub("", clean_txt))
            else:
                ulen = len(clean_txt.split()) if clean_txt else 0
            if ulen <= 0:
                continue

            # 4) 评后永久弃坑判别：评后新增时长 <= 30 分钟且最后登录在评论后 7 天内
            last_played = int(r.get("author_last_played") or 0)
            churned = (post_pt <= 30) and (last_played > 0) and (last_played <= ts_created + 7 * 86400)
            try:
                wvs = float(r.get("weighted_vote_score") or 0.0)
            except Exception:
                wvs = 0.0

            records.append({
                "recommendationid": str(r["recommendationid"]),
                "appid": str(r["appid"]),
                "game_name": r.get("game_name") or "",
                "game_group": r.get("game_group") or "",
                "language": lang,
                "voted_up": voted_up,
                "author_steamid_hash": r.get("author_steamid_hash") or "",
                "clean_review_text": clean_txt,
                "is_ascii_art_or_spam": int(is_spam),
                "review_unit_len": int(ulen),
                "playtime_at_review": pt_at_rev,
                "playtime_forever": pt_forever,
                "post_review_playtime": post_pt,
                "is_churned": int(churned),
                "timestamp_created": ts_created,
                "timestamp_updated": int(r.get("timestamp_updated") or 0),
                "has_dev_response": int(bool(r.get("has_dev_response", False))),
                "steam_purchase": int(bool(r.get("steam_purchase", False))),
                "received_for_free": int(bool(r.get("received_for_free", False))),
                "written_during_early_access": int(bool(r.get("written_during_early_access", False))),
                "primarily_steam_deck": int(bool(r.get("primarily_steam_deck", False))),
                "refunded": int(bool(r.get("refunded", False))),
                "weighted_vote_score": wvs,
            })

    df = pd.DataFrame(records)
    df["hours_at_review"] = df["playtime_at_review"] / 60.0
    df["post_review_hours"] = df["post_review_playtime"] / 60.0
    print(f"[LOADER] Loaded {len(df):,} rows in {time.time() - t0:.2f}s (neg_only={negative_only}, min_pt={min_playtime_minutes})")
    return df
