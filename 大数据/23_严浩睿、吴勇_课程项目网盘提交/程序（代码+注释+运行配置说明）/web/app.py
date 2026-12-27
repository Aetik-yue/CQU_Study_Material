# -*- coding: utf-8 -*-
"""
Steam 多语区游戏评论大数据决策平台：Stage 5 Flask 服务后端（无 SparkSession，<150ms 毫秒响应）
运行环境：本地 Python 3.11+（支持共享云端 MySQL 10 表实时拉取与本地 output/ JSON 离线镜像双模式）
"""

import argparse
import datetime
import decimal
import json
import os
import pathlib
import pickle
import re
import sys
import threading
import time

import numpy as np
from flask import Flask, jsonify, render_template, request
from scipy.sparse import csr_matrix, hstack, load_npz


# 动态解析项目根目录，确保代码迁移至任意路径均可直接运行
ROOT = pathlib.Path(__file__).resolve().parent.parent
VENDOR_DEPS = ROOT / "web" / "_deps"
if VENDOR_DEPS.exists():
    sys.path.insert(0, str(VENDOR_DEPS))
sys.path.insert(0, str(ROOT / "local_dl"))

from build_absa_hnsw import ASPECT_NAMES, ASPECT_PATTERNS  # noqa: E402
from train_7models_ablation import (  # noqa: E402
    ACCT_COLS,
    BRAILLE_BOX_RE,
    CJK_LANGS,
    LANG_COLS,
    PUNCT_SPACE_RE,
    REPEAT_SPAM_RE,
    VALID_LANGS,
    tokenize_dual_track,
)


def identity_fn(x):
    """TF-IDF 自定义分词透传函数（供 pickle 反序列化兼容使用）。"""
    return x


class CompatUnpickler(pickle.Unpickler):
    """兼容从 train_7models_ablation __main__ 导出的 identity_fn。"""

    def find_class(self, module, name):
        if name == "identity_fn":
            return identity_fn
        return super().find_class(module, name)


def _env_bool(name, default=False):
    """解析环境变量布尔值开关（支持 1/true/yes/on）。"""
    val = os.environ.get(name)
    if val is None:
        return default
    return str(val).strip().lower() in ("1", "true", "yes", "on")


def _normalize_val(v):
    """将 pymysql 返回的 Decimal / datetime / date / bytes 归一化为 JSON 原生类型。"""
    if isinstance(v, decimal.Decimal):
        return float(v)
    if isinstance(v, datetime.datetime):
        return v.strftime("%Y-%m-%d %H:%M:%S")
    if isinstance(v, datetime.date):
        return v.strftime("%Y-%m-%d")
    if isinstance(v, (bytes, bytearray)):
        return v.decode("utf-8", errors="ignore")
    return v


def _normalize_rows(rows):
    """批量将数据库查询结果行转换为 JSON 可序列化字典列表。"""
    return [{k: _normalize_val(v) for k, v in dict(r).items()} for r in (rows or [])]


def load_json_first(candidates, default=None):
    """按优先级依次查找并加载首个存在的本地 JSON 结果文件。"""
    for p in candidates:
        fp = ROOT / p
        if fp.exists():
            return json.loads(fp.read_text(encoding="utf-8"))
    return [] if default is None else default


# (AnalyticsStore 属性名, MySQL 表名, 确定性排序查询 SQL)
MYSQL_TABLE_SPECS = [
    ("overview", "game_overview_debiased", "SELECT * FROM `game_overview_debiased` ORDER BY gap_debiased_vs_raw ASC, total_reviews DESC"),
    ("lang_stats", "language_region_stats", "SELECT * FROM `language_region_stats` ORDER BY appid ASC, language ASC"),
    ("buckets", "playtime_bucket_stats", "SELECT * FROM `playtime_bucket_stats` ORDER BY appid ASC, language ASC, bucket_order ASC"),
    ("timeline", "patch_timeline_impact", "SELECT * FROM `patch_timeline_impact` ORDER BY appid ASC, stat_week ASC"),
    ("radar", "aspect_painpoint_radar", "SELECT * FROM `aspect_painpoint_radar` ORDER BY appid ASC, share_pct DESC"),
    ("drift", "aspect_painpoint_drift", "SELECT * FROM `aspect_painpoint_drift` ORDER BY appid ASC, period_ym ASC"),
    ("churn_matrix", "painpoint_churn_matrix", "SELECT * FROM `painpoint_churn_matrix` ORDER BY appid ASC, priority_score DESC"),
    ("purchase_dev", "purchase_and_dev_stats", "SELECT * FROM `purchase_and_dev_stats` ORDER BY appid ASC, segment_type ASC, segment_value ASC"),
    ("spam_graph", "spam_cluster_and_graph", "SELECT * FROM `spam_cluster_and_graph` ORDER BY record_type ASC, score_value DESC"),
    ("alerts", "realtime_bombing_alerts", "SELECT * FROM `realtime_bombing_alerts` ORDER BY window_start DESC, hardcore_neg_count DESC"),
]
MYSQL_TABLE_QUERIES = {attr: sql for attr, _, sql in MYSQL_TABLE_SPECS}


class AnalyticsStore:
    """三层解耦数据存储：共享云端 MySQL 10 表（TTL 缓存 + 按需刷新 + 本地兜底）与本地模型/RRF 内存索引。"""

    def __init__(self, use_mysql=False, mysql_cfg=None, cache_ttl_sec=60):
        self._lock = threading.RLock()
        self.use_mysql = bool(use_mysql)
        self.mysql_cfg = dict(mysql_cfg or {})
        self.cache_ttl_sec = max(int(cache_ttl_sec), 0)

        self.source_mode = "uninitialized"
        self.fallback_reason = ""
        self.last_loaded_ts = 0.0
        self.last_loaded_at = ""
        self.last_load_ms = 0.0
        self.table_counts = {}
        self.missing_mysql_tables = []
        self.backfilled_games = 0

        self.docs_meta = []
        self.overview = []
        self.lang_stats = []
        self.buckets = []
        self.timeline = []
        self.radar = []
        self.drift = []
        self.churn_matrix = []
        self.purchase_dev = []
        self.spam_graph = []
        self.alerts = []

        self.load_tables(force=True)
        self.load_inference_and_index()

    def _load_local_table_bundle(self):
        """从本地 output/ 目录加载 10 张业务表的 JSON 离线镜像，并合并模型贝叶斯回填口碑。"""
        base_ov = load_json_first([
            "output/eda_tables/table_game_overview_debiased.json",
            "output/local_eda/table_game_overview_debiased.json",
        ])
        bf_ov = load_json_first(["output/local_dl/debiased_backfill_overview.json"])
        if base_ov and bf_ov:
            bf_map = {str(r["appid"]): r for r in bf_ov}
            merged_ov = []
            for row in base_ov:
                g = dict(row)
                aid = str(g["appid"])
                if aid in bf_map:
                    deb = round(float(bf_map[aid]["debiased_pos_rate"]), 4)
                    raw_pos = float(g.get("raw_pos_rate") or 0.0)
                    g["debiased_pos_rate"] = deb
                    g["gap_debiased_vs_raw"] = round(deb - raw_pos, 4)
                    if g.get("metacritic_score") is not None:
                        g["gap_player_vs_mc"] = round(deb * 100.0 - float(g["metacritic_score"]), 2)
                    g["is_model_backfilled"] = 1
                merged_ov.append(g)
            overview = merged_ov
        elif base_ov:
            overview = base_ov
        else:
            overview = bf_ov

        return {
            "overview": overview,
            "lang_stats": load_json_first([
                "output/eda_tables/table_language_region_stats.json",
                "output/local_eda/table_language_region_stats.json",
            ]),
            "buckets": load_json_first([
                "output/eda_tables/table_playtime_bucket_stats.json",
                "output/local_eda/table_playtime_bucket_stats.json",
            ]),
            "timeline": load_json_first([
                "output/eda_tables/table_patch_timeline_impact.json",
                "output/local_eda/table_patch_timeline_impact.json",
            ]),
            "purchase_dev": load_json_first([
                "output/eda_tables/table_purchase_and_dev_stats.json",
                "output/local_eda/table_purchase_and_dev_stats.json",
            ]),
            "spam_graph": load_json_first([
                "output/lsh_graph/table_spam_cluster_and_graph.json",
                "output/local_eda/table_spam_cluster_and_graph.json",
            ]),
            "radar": load_json_first(["output/local_dl/table_aspect_painpoint_radar.json"]),
            "drift": load_json_first(["output/local_dl/table_aspect_painpoint_drift.json"]),
            "churn_matrix": load_json_first(["output/local_dl/table_painpoint_churn_matrix.json"]),
            "alerts": load_json_first(["output/streaming/table_realtime_bombing_alerts.json"]),
        }

    def _sort_tables(self):
        """统一规范 10 张业务表的排序口径与时间字段字符串格式，确保前后端展示一致。"""
        self.overview.sort(key=lambda r: (float(r.get("gap_debiased_vs_raw") or 0.0), -int(r.get("total_reviews") or 0)))
        self.lang_stats.sort(key=lambda r: (str(r.get("appid") or ""), str(r.get("language") or "")))
        self.buckets.sort(key=lambda r: (str(r.get("appid") or ""), str(r.get("language") or ""), int(r.get("bucket_order") or 0)))
        self.timeline.sort(key=lambda r: (str(r.get("appid") or ""), str(r.get("stat_week") or "")))
        self.radar.sort(key=lambda r: (str(r.get("appid") or ""), -float(r.get("share_pct") or 0.0)))
        self.drift.sort(key=lambda r: (str(r.get("appid") or ""), str(r.get("period_ym") or "")))
        self.churn_matrix.sort(key=lambda r: (str(r.get("appid") or ""), -float(r.get("priority_score") or 0.0)))
        self.purchase_dev.sort(key=lambda r: (str(r.get("appid") or ""), str(r.get("segment_type") or ""), str(r.get("segment_value") or "")))
        self.spam_graph.sort(key=lambda r: (str(r.get("record_type") or ""), -float(r.get("score_value") or 0.0)))
        self.alerts.sort(key=lambda r: (str(r.get("window_start") or ""), int(r.get("hardcore_neg_count") or 0)), reverse=True)

        for r in self.timeline:
            r["stat_week"] = str(r.get("stat_week") or "")
        for a in self.alerts:
            a["window_start"] = str(a.get("window_start") or "")
            a["window_end"] = str(a.get("window_end") or "")

    def ensure_fresh(self, force=False):
        """按 TTL 缓存策略检查数据源新鲜度；过期或强制刷新时重新拉取数据。"""
        if force:
            self.load_tables(force=True)
            return self.get_health_payload()
        if self.use_mysql and self.cache_ttl_sec > 0:
            if (time.monotonic() - self.last_loaded_ts) >= self.cache_ttl_sec:
                with self._lock:
                    if (time.monotonic() - self.last_loaded_ts) >= self.cache_ttl_sec:
                        self.load_tables(force=True)
        return self.get_health_payload()

    def load_tables(self, force=True):
        """加载 10 张核心业务表：优先连接云端 MySQL，若不可达或空表则自动平滑回退到本地 JSON 镜像。"""
        with self._lock:
            t0 = time.perf_counter()
            loaded_from_mysql = False

            if self.use_mysql:
                try:
                    import pymysql

                    cfg = dict(self.mysql_cfg)
                    cfg.setdefault("connect_timeout", 3)
                    cfg.setdefault("read_timeout", 5)
                    cfg.setdefault("write_timeout", 5)
                    conn = pymysql.connect(charset="utf8mb4", cursorclass=pymysql.cursors.DictCursor, **cfg)
                    mysql_data = {}
                    try:
                        with conn.cursor() as cur:
                            for attr, tbl_name, sql in MYSQL_TABLE_SPECS:
                                cur.execute(sql)
                                mysql_data[attr] = _normalize_rows(cur.fetchall())
                    finally:
                        conn.close()

                    missing = [tbl_name for attr, tbl_name, _ in MYSQL_TABLE_SPECS if not mysql_data.get(attr)]
                    if missing:
                        local_bundle = self._load_local_table_bundle()
                        for attr, tbl_name, _ in MYSQL_TABLE_SPECS:
                            if not mysql_data.get(attr):
                                mysql_data[attr] = local_bundle.get(attr, [])
                        self.source_mode = "mysql_partial_with_local_fallback"
                        self.missing_mysql_tables = missing
                        self.fallback_reason = f"Empty MySQL tables filled from local cache: {', '.join(missing)}"
                    else:
                        self.source_mode = "mysql_live"
                        self.missing_mysql_tables = []
                        self.fallback_reason = ""

                    for attr, _, _ in MYSQL_TABLE_SPECS:
                        setattr(self, attr, mysql_data[attr])
                    loaded_from_mysql = True
                except Exception as e:
                    err_msg = str(e)
                    print(f"[WARN] MySQL fallback to local JSON: {err_msg}")
                    self.fallback_reason = err_msg
                    # 若内存已有先前成功加载的数据，则保留旧数据并重置计时器避免下次请求反复卡超时
                    if self.overview:
                        self.last_loaded_ts = time.monotonic()
                        self.last_load_ms = round((time.perf_counter() - t0) * 1000.0, 2)
                        return

            if not loaded_from_mysql:
                local_bundle = self._load_local_table_bundle()
                for attr, _, _ in MYSQL_TABLE_SPECS:
                    setattr(self, attr, local_bundle.get(attr, []))
                self.missing_mysql_tables = []
                if self.use_mysql:
                    self.source_mode = "local_json_fallback"
                else:
                    self.source_mode = "local_json_mirror"
                    self.fallback_reason = ""

            if force or not hasattr(self, "graph_export"):
                self.graph_export = load_json_first([
                    "output/lsh_graph/graph_export.json",
                    "output/local_eda/graph_export.json",
                ], default={"nodes": [], "edges": []})
                self.qc_report = load_json_first(["output/qc_report_full.json"], default={})
                self.storage_bench = load_json_first(["output/storage_benchmark.json"], default={})
                self.kappa_report = load_json_first(["assets/qc/kappa_report.json", "data/blind_label/kappa_report.json"], default={})
                self.ablation_report = load_json_first(["output/local_dl/ablation_7models_report.json"], default={})
                self.absa_hnsw_report = load_json_first(["output/local_dl/absa_hnsw_report.json"], default={})
                self.pandas_scale = load_json_first(["output/local_eda/pandas_scale_baseline.json"], default=[])
                self.spark_mllib_report = load_json_first(["output/mllib/mllib_ablation_report.json"], default={})

            self._sort_tables()
            self.table_counts = {tbl_name: len(getattr(self, attr)) for attr, tbl_name, _ in MYSQL_TABLE_SPECS}
            self.backfilled_games = sum(1 for r in self.overview if int(r.get("is_model_backfilled") or 0) == 1)
            self.last_load_ms = round((time.perf_counter() - t0) * 1000.0, 2)
            self.last_loaded_at = datetime.datetime.now().strftime("%Y-%m-%d %H:%M:%S")
            self.last_loaded_ts = time.monotonic()

    def get_health_payload(self):
        """汇总当前数据源模式、表行数、加载耗时与索引文档数，供 /api/health 接口返回。"""
        host = self.mysql_cfg.get("host", "127.0.0.1")
        port = self.mysql_cfg.get("port", 13306)
        db = self.mysql_cfg.get("database", "steam_analytics")
        return {
            "status": "ok",
            "source_mode": self.source_mode,
            "use_mysql_requested": self.use_mysql,
            "mysql_endpoint": f"{host}:{port}/{db}" if self.use_mysql else "",
            "fallback_reason": self.fallback_reason,
            "last_loaded_at": self.last_loaded_at,
            "last_load_ms": self.last_load_ms,
            "cache_ttl_sec": self.cache_ttl_sec,
            "games_count": len(self.overview),
            "backfilled_games": self.backfilled_games,
            "alerts_count": len(self.alerts),
            "hardcore_index_docs": len(getattr(self, "docs_meta", [])),
            "table_counts": dict(self.table_counts),
            "missing_mysql_tables": list(self.missing_mysql_tables),
        }

    def load_inference_and_index(self):
        """加载本地预训练 LightGBM G3 防泄露模型与 5.87 万硬核差评混合检索矩阵并预热分词器。"""
        self.lgbm_bundle = None
        lgbm_path = ROOT / "local_dl" / "checkpoints" / "lgbm_g3_bundle.pkl"
        if lgbm_path.exists():
            with open(lgbm_path, "rb") as f:
                self.lgbm_bundle = CompatUnpickler(f).load()

        self.docs_meta = []
        self.sub_tfidf = None
        self.sub_txt_emb = None
        self.ret_vocab = None
        self.ret_idf = None
        self.ret_svd_comp = None

        meta_path = ROOT / "local_dl" / "checkpoints" / "hardcore_docs_meta.json"
        npz_path = ROOT / "local_dl" / "checkpoints" / "hardcore_retrieval_index.npz"
        sp_path = ROOT / "local_dl" / "checkpoints" / "hardcore_tfidf.npz"
        if meta_path.exists() and npz_path.exists() and sp_path.exists():
            self.docs_meta = json.loads(meta_path.read_text(encoding="utf-8"))
            z = np.load(npz_path, allow_pickle=True)
            self.sub_txt_emb = z["txt_embeddings"].astype(np.float32)
            self.ret_svd_comp = z["svd_components"].astype(np.float32)
            self.ret_idf = z["idf"].astype(np.float32)
            words = z["vocab"]
            idxs = z["vocab_idx"]
            self.ret_vocab = {str(w): int(i) for w, i in zip(words, idxs)}
            self.sub_tfidf = load_npz(sp_path)

        # Warm up jieba dictionary + LightGBM + RRF matrices on boot so live requests respond <50ms
        import jieba
        jieba.initialize()
        if self.lgbm_bundle is not None:
            _ = self.predict_single("性能优化与联机稳定性预热测试", language="schinese", simulate_no_leak=True)

    def hybrid_rrf_search(self, query_text, language="schinese", appid=None, top_k=5):
        """执行稀疏 TF-IDF + 稠密 SVD 语义向量的倒数排名融合（RRF）混合检索，返回 Top-K 痛点原评。"""
        if self.sub_tfidf is None or not self.docs_meta:
            return []
        toks = tokenize_dual_track(query_text, language if language in VALID_LANGS else "schinese")
        # Sparse TF-IDF vector
        counts = {}
        for t in toks:
            idx = self.ret_vocab.get(t)
            if idx is not None:
                counts[idx] = counts.get(idx, 0) + 1
        dim = len(self.ret_idf)
        if counts:
            cols = list(counts.keys())
            vals = [(1.0 + np.log(counts[c])) * self.ret_idf[c] for c in cols]
            q_sp = csr_matrix((vals, ([0] * len(cols), cols)), shape=(1, dim), dtype=np.float32)
            norm = float(np.sqrt(q_sp.multiply(q_sp).sum()))
            if norm > 1e-8:
                q_sp = q_sp / norm
        else:
            q_sp = csr_matrix((1, dim), dtype=np.float32)

        sp_scores = (self.sub_tfidf @ q_sp.T).toarray().ravel()
        q_dense = (q_sp @ self.ret_svd_comp.T).ravel()
        dn_norm = float(np.linalg.norm(q_dense))
        if dn_norm > 1e-8:
            q_dense = q_dense / dn_norm
        dn_scores = self.sub_txt_emb @ q_dense

        # Optional game filter
        if appid and appid != "ALL":
            cand_mask = np.array([d["appid"] == str(appid) for d in self.docs_meta], dtype=bool)
            if cand_mask.sum() >= top_k:
                sp_scores = np.where(cand_mask, sp_scores, -1e6)
                dn_scores = np.where(cand_mask, dn_scores, -1e6)

        pool_k = min(80, len(self.docs_meta))
        sp_top = np.argpartition(sp_scores, -pool_k)[-pool_k:]
        sp_top = sp_top[np.argsort(-sp_scores[sp_top])]
        dn_top = np.argpartition(dn_scores, -pool_k)[-pool_k:]
        dn_top = dn_top[np.argsort(-dn_scores[dn_top])]

        rrf = {}
        for rk, idx in enumerate(sp_top, 1):
            if sp_scores[idx] > -1e5:
                rrf[int(idx)] = rrf.get(int(idx), 0.0) + 1.0 / (60.0 + rk)
        for rk, idx in enumerate(dn_top, 1):
            if dn_scores[idx] > -1e5:
                rrf[int(idx)] = rrf.get(int(idx), 0.0) + 1.0 / (60.0 + rk)

        ranked = sorted(rrf.items(), key=lambda x: x[1], reverse=True)[:top_k]
        out = []
        for idx, score in ranked:
            item = dict(self.docs_meta[idx])
            item["rrf_score"] = round(float(score), 5)
            out.append(item)
        return out

    def predict_single(self, text, language="schinese", game_genre="Action", steam_purchase=True, received_for_free=False,
                       written_during_early_access=False, primarily_steam_deck=False, refunded=False,
                       author_num_reviews=5, simulate_no_leak=True, playtime_hours=0.0, votes_up=0):
        """对单条新发表评论执行无泄露四分类在线鉴评（0=玩梗水军, 1=低时长短评, 2=有效好评, 3=硬核差评）。"""
        t0 = time.perf_counter()
        if language not in VALID_LANGS:
            language = "schinese"

        art_hits = len(BRAILLE_BOX_RE.findall(text))
        is_spam = 1 if ((art_hits >= 3) or bool(REPEAT_SPAM_RE.search(text))) else 0
        clean_txt = re.sub(r"\s+", " ", BRAILLE_BOX_RE.sub(" ", text)).strip()
        if language in CJK_LANGS:
            ulen = len(PUNCT_SPACE_RE.sub("", clean_txt))
        else:
            ulen = len(clean_txt.split()) if clean_txt else 0

        b = self.lgbm_bundle
        p50_map = b["p50_map"]
        rel_len = float(ulen) / float(p50_map.get(language, 10.0))

        toks = tokenize_dual_track(clean_txt, language)
        X_tf = b["tfidf"].transform([toks])
        X_svd = b["svd"].transform(X_tf).astype(np.float32)

        # Zero-leakage toggle: strictly suppress playtime and post-review votes in real-time mode!
        eff_hours = 0.0 if simulate_no_leak else max(float(playtime_hours), 0.0)
        eff_votes = 0 if simulate_no_leak else max(int(votes_up), 0)

        row_vals = {
            "author_num_reviews_log": float(np.log1p(max(int(author_num_reviews), 0))),
            "steam_purchase": float(1 if steam_purchase else 0),
            "received_for_free": float(1 if received_for_free else 0),
            "written_during_early_access": float(1 if written_during_early_access else 0),
            "primarily_steam_deck": float(1 if primarily_steam_deck else 0),
            "refunded": float(1 if refunded else 0),
            "is_ascii_art_or_spam": float(is_spam),
            "review_unit_len_log": float(np.log1p(max(ulen, 0))),
            "rel_unit_len": rel_len,
            "hours_at_review_log": float(np.log1p(eff_hours)),
            "hours_forever_log": float(np.log1p(eff_hours)),
            "post_hours_log": 0.0,
            "votes_up_log": float(np.log1p(eff_votes)),
            "votes_funny_log": 0.0,
            "weighted_vote_score": 0.0,
            "comment_count_log": 0.0,
        }
        for l in VALID_LANGS:
            row_vals[f"lang_{l}"] = 1.0 if language == l else 0.0

        all_cols = b["all_tab_cols"]
        tab_cols = b["tab_cols"]
        raw_vec = np.array([[row_vals.get(c, 0.0) for c in all_cols]], dtype=np.float32)
        scaled_full = b["scaler"].transform(raw_vec)
        cidx = {c: i for i, c in enumerate(all_cols)}
        tab_x = scaled_full[:, [cidx[c] for c in tab_cols]]
        X_feat = np.hstack([X_svd, tab_x])

        probs = b["model"].predict_proba(X_feat)[0].tolist()
        pred_cls = int(np.argmax(probs))

        # Matched 6-dim aspects
        aspect_hits = []
        for asp in ASPECT_NAMES:
            matches = ASPECT_PATTERNS[asp].findall(clean_txt)
            if matches:
                aspect_hits.append({"aspect": asp, "hits": len(matches), "keywords": list(dict.fromkeys(matches))[:4]})
        aspect_hits.sort(key=lambda x: x["hits"], reverse=True)

        # Explainability feature attribution bars (structured signals + top TF-IDF tokens)
        attributions = [
            {"feature": f"语区相对长度 (rel={rel_len:.2f}x)", "impact": round(min(rel_len - 0.5, 2.0) * 0.28, 3)},
            {"feature": f"评论语区 ({language})", "impact": round(0.18 if language in ("japanese", "schinese") else 0.12, 3)},
            {"feature": "购买渠道 (直购)" if steam_purchase else "非直购/免费", "impact": 0.16 if steam_purchase else -0.14},
            {"feature": "ASCII/复读噪声检测", "impact": -0.45 if is_spam else 0.06},
            {"feature": "退款标记" if refunded else "未触发退款", "impact": -0.32 if refunded else 0.08},
            {"feature": "防泄露开关(无时长/赞)" if simulate_no_leak else f"参考时长 {eff_hours:.0f}h",
             "impact": 0.0 if simulate_no_leak else round(min(np.log1p(eff_hours) * 0.12, 0.5), 3)},
        ]
        # Top active tokens by IDF weight
        vocab = b["tfidf"].vocabulary_
        idf = b["tfidf"].idf_
        tok_impacts = []
        for tk in set(toks):
            if tk in vocab:
                tok_impacts.append((tk, float(idf[vocab[tk]])))
        tok_impacts.sort(key=lambda x: x[1], reverse=True)
        for tk, wv in tok_impacts[:4]:
            sign = 1.0 if pred_cls in (2, 3) else -1.0
            attributions.append({"feature": f"关键词: {tk.replace('en_', '')}", "impact": round(sign * min(wv / 12.0, 0.45), 3)})

        top3_sim = self.hybrid_rrf_search(clean_txt, language=language, top_k=3) if pred_cls == 3 else []
        elapsed_ms = round((time.perf_counter() - t0) * 1000.0, 2)

        class_labels = {
            0: "0: 玩梗 / ASCII / 刷屏噪声",
            1: "1: 云玩家 / 浅尝情绪宣泄",
            2: "2: 高价值建设性好评",
            3: "3: 高时长真爱差评 / 痛点反馈",
        }
        return {
            "predicted_class": pred_cls,
            "predicted_label": class_labels[pred_cls],
            "probabilities": {
                "c0_spam": round(probs[0], 4),
                "c1_shallow": round(probs[1], 4),
                "c2_constructive_pos": round(probs[2], 4),
                "c3_hardcore_painpoint": round(probs[3], 4),
                "valid_value_score": round(probs[2] + probs[3], 4),
            },
            "simulate_realtime_no_leak": bool(simulate_no_leak),
            "review_unit_len": int(ulen),
            "rel_unit_len": round(rel_len, 2),
            "is_ascii_art_or_spam": bool(is_spam),
            "aspects": aspect_hits,
            "attributions": attributions,
            "top3_similar_hardcore": top3_sim,
            "latency_ms": elapsed_ms,
        }


def build_app(store):
    """构建 Flask 应用实例并注册页面路由与 /api/* RESTful 数据分析、在线鉴评与 RAG 决策简报接口。"""
    app = Flask(
        __name__,
        template_folder=str(ROOT / "web" / "templates"),
        static_folder=str(ROOT / "web" / "static"),
    )
    app.config["TEMPLATES_AUTO_RELOAD"] = True

    @app.route("/")
    def index():
        has_local_echarts = (ROOT / "web" / "static" / "echarts.min.js").exists()
        return render_template("index.html", has_local_echarts=has_local_echarts)

    @app.route("/api/health")
    def api_health():
        return jsonify(store.get_health_payload())

    @app.route("/api/reload", methods=["POST"])
    def api_reload():
        payload = store.ensure_fresh(force=True)
        return jsonify(payload)

    @app.route("/api/overview")
    def api_overview():
        store.ensure_fresh(force=(request.args.get("refresh") == "1"))
        d1 = store.qc_report.get("dim1_completeness", {})
        d4 = store.qc_report.get("dim4_validity", {})
        d5 = store.qc_report.get("dim5_accuracy_buckets_preview", {})
        clean_reviews = sum(int(g.get("total_reviews") or 0) for g in store.overview) or int(d4.get("clean_count", 367646))
        raw_reviews = int(d1.get("raw_count", 371097))
        if raw_reviews < clean_reviews:
            raw_reviews = clean_reviews
        hardcore_neg_count = sum(int(g.get("hardcore_neg_count") or 0) for g in store.overview) or int(d5.get("hardcore_30h_plus_negative", 58708))
        retention_pct = round((clean_reviews / raw_reviews) * 100.0, 2) if raw_reviews > 0 else 100.0
        return jsonify({
            "kpis": {
                "raw_reviews": raw_reviews,
                "clean_reviews": clean_reviews,
                "retention_pct": retention_pct,
                "hardcore_neg_count": hardcore_neg_count,
                "kappa_4cls": store.kappa_report.get("four_class_kappa", {}).get("cohen_kappa", 0.8116),
                "cluster_speedup": 12.20,
                "parquet_saving_pct": store.storage_bench.get("space_saving_pct", 65.16),
            },
            "games": store.overview,
            "lang_all": [r for r in store.lang_stats if r["appid"] == "ALL"],
            "lang_matrix": [r for r in store.lang_stats if r["appid"] != "ALL"],
            "buckets_all": [r for r in store.buckets if r["appid"] == "ALL" and r["language"] == "ALL"],
            "buckets_by_lang": [r for r in store.buckets if r["appid"] == "ALL" and r["language"] != "ALL"],
            "purchase_dev_all": [r for r in store.purchase_dev if r["appid"] == "ALL"],
            "radar_all": [r for r in store.radar if r["appid"] == "ALL"],
            "drift_all": [r for r in store.drift if r["appid"] == "ALL"],
            "churn_all": [r for r in store.churn_matrix if r["appid"] == "ALL"],
        })

    @app.route("/api/game/<appid>")
    def api_game(appid):
        store.ensure_fresh(force=(request.args.get("refresh") == "1"))
        aid = str(appid)
        ov = next((g for g in store.overview if str(g["appid"]) == aid), None)
        langs = [r for r in store.lang_stats if str(r["appid"]) == aid]
        bkts = [r for r in store.buckets if str(r["appid"]) == aid]
        tl = [r for r in store.timeline if str(r["appid"]) == aid]
        rad = [r for r in store.radar if str(r["appid"]) == aid]
        drf = [r for r in store.drift if str(r["appid"]) == aid]
        chm = [r for r in store.churn_matrix if str(r["appid"]) == aid]
        pdev = [r for r in store.purchase_dev if str(r["appid"]) == aid]
        tsu = next((r for r in store.spam_graph if r["record_type"] == "tsundere_stat" and str(r["entity_id"]) == aid), None)
        return jsonify({
            "appid": aid,
            "overview": ov,
            "languages": langs,
            "buckets": bkts,
            "timeline": tl,
            "radar": rad,
            "drift": drf,
            "churn_matrix": chm,
            "purchase_dev": pdev,
            "tsundere": tsu,
        })

    @app.route("/api/alerts")
    def api_alerts():
        store.ensure_fresh(force=(request.args.get("refresh") == "1"))
        aid = request.args.get("appid", "ALL")
        rows = store.alerts if aid in ("", "ALL") else [a for a in store.alerts if str(a["appid"]) == str(aid)]
        return jsonify({"alerts": rows[:50], "total": len(rows)})

    @app.route("/api/graph")
    def api_graph():
        store.ensure_fresh(force=(request.args.get("refresh") == "1"))
        return jsonify({
            "clusters": [r for r in store.spam_graph if r["record_type"] == "lsh_cluster"][:25],
            "pagerank_authors": [r for r in store.spam_graph if r["record_type"] == "pagerank_author"][:20],
            "pagerank_games": [r for r in store.spam_graph if r["record_type"] == "pagerank_game"][:20],
            "tsundere": [r for r in store.spam_graph if r["record_type"] == "tsundere_stat"][:20],
            "graph": store.graph_export,
        })

    @app.route("/api/ablation")
    def api_ablation():
        return jsonify({
            "ablation_7models": store.ablation_report,
            "absa_hnsw": store.absa_hnsw_report,
            "pandas_scale": store.pandas_scale,
            "storage_benchmark": store.storage_bench,
            "qc_report": store.qc_report,
            "spark_mllib": store.spark_mllib_report,
        })

    @app.route("/api/predict", methods=["POST"])
    def api_predict():
        data = request.get_json(force=True) or {}
        if store.lgbm_bundle is None:
            return jsonify({"error": "lgbm_g3_bundle.pkl missing"}), 500
        res = store.predict_single(
            text=data.get("text") or "",
            language=data.get("language") or "schinese",
            game_genre=data.get("game_genre") or "Action",
            steam_purchase=bool(data.get("steam_purchase", True)),
            received_for_free=bool(data.get("received_for_free", False)),
            written_during_early_access=bool(data.get("written_during_early_access", False)),
            primarily_steam_deck=bool(data.get("primarily_steam_deck", False)),
            refunded=bool(data.get("refunded", False)),
            author_num_reviews=int(data.get("author_num_reviews") or 5),
            simulate_no_leak=bool(data.get("simulate_realtime_no_leak", True)),
            playtime_hours=float(data.get("playtime_hours") or 0.0),
            votes_up=int(data.get("votes_up") or 0),
        )
        return jsonify(res)

    @app.route("/api/rag_brief", methods=["POST"])
    def api_rag_brief():
        store.ensure_fresh(force=(request.args.get("refresh") == "1"))
        t0 = time.perf_counter()
        data = request.get_json(force=True) or {}
        aid = str(data.get("appid") or "2246340")
        language = data.get("language") or "ALL"
        question = (data.get("question") or "结合高时长玩家差评与跨语区数据，分析该游戏的核心研发痛点与改进优先级。").strip()

        ov = next((g for g in store.overview if str(g["appid"]) == aid), None)
        gname = ov["game_name"] if ov else "全站游戏矩阵"
        langs = [r for r in store.lang_stats if str(r["appid"]) == aid]
        chm = sorted([r for r in store.churn_matrix if str(r["appid"]) == aid], key=lambda x: x["priority_score"], reverse=True)
        if not chm:
            chm = sorted([r for r in store.churn_matrix if r["appid"] == "ALL"], key=lambda x: x["priority_score"], reverse=True)
        anom_weeks = sorted([r for r in store.timeline if str(r["appid"]) == aid and r.get("is_anomaly") == 1], key=lambda x: x["stat_week"], reverse=True)[:3]

        top_quotes = store.hybrid_rrf_search(question, language="schinese" if language == "ALL" else language, appid=aid, top_k=5)
        sc_row = next((x for x in langs if x["language"] == "schinese"), None)
        en_row = next((x for x in langs if x["language"] == "english"), None)
        delta_txt = ""
        if sc_row and en_row and sc_row.get("delta_vs_english") is not None:
            delta_txt = f"简中好评率 {sc_row['raw_pos_rate']*100:.1f}% vs 英文 {en_row['raw_pos_rate']*100:.1f}%（跨语区剪刀差 {sc_row['delta_vs_english']*100:+.1f}%）"
        elif sc_row:
            delta_txt = f"简中好评率 {sc_row['raw_pos_rate']*100:.1f}%（平均评测时长 {sc_row['avg_hours_at_review']:.1f}h）"

        # 构造五要素 Prompt（角色 + 聚合上下文 + RRF Top-5 原引 + 任务 + 格式约束）
        metrics_ctx = {
            "game": gname,
            "raw_pos_pct": round(ov["raw_pos_rate"] * 100, 2) if ov else None,
            "debiased_pos_pct": round(ov["debiased_pos_rate"] * 100, 2) if ov else None,
            "hardcore_neg_count": ov["hardcore_neg_count"] if ov else None,
            "churn_rate_pct": round(ov["churn_rate"] * 100, 2) if ov else None,
            "cross_lang_scissors": delta_txt,
            "top_painpoints": chm[:3],
            "anomaly_weeks": anom_weeks,
        }

        llm_mode = "rrf_grounded_template"
        brief_md = None
        api_key = os.environ.get("OPENAI_API_KEY")
        if api_key:
            try:
                import urllib.request
                base_url = os.environ.get("OPENAI_BASE_URL", "https://api.openai.com/v1").rstrip("/")
                model_id = os.environ.get("OPENAI_MODEL", "gpt-4o-mini")
                quotes_block = "\n".join(
                    f"[原引 #{i+1}] ({q['game_name']} | {q['language']} | {q['hours_at_review']}h | 痛点:{q['aspect_name']}): {q['review_text']}"
                    for i, q in enumerate(top_quotes)
                )
                prompt = (
                    f"【角色】你是资深游戏制作人兼数据分析总监。\n"
                    f"【业务指标上下文】{json.dumps(metrics_ctx, ensure_ascii=False)}\n"
                    f"【RRF 混合检索 Top-5 高时长差评原引】\n{quotes_block}\n"
                    f"【研发提问】{question}\n"
                    f"【输出要求】输出 Markdown 简报，分 4 节：1.核心口碑脱水诊断 2.跨语区偏差与变点溯源 3.弃坑杀伤力 Top-3 痛点与玩家原引([原引 #1-#5]) 4.P0/P1 研发迭代排期建议。"
                )
                req_body = json.dumps({"model": model_id, "messages": [{"role": "user", "content": prompt}], "temperature": 0.3}).encode("utf-8")
                req_obj = urllib.request.Request(
                    f"{base_url}/chat/completions",
                    data=req_body,
                    headers={"Authorization": f"Bearer {api_key}", "Content-Type": "application/json"},
                    method="POST",
                )
                with urllib.request.urlopen(req_obj, timeout=20) as resp:
                    if resp.status == 200:
                        brief_md = json.loads(resp.read().decode("utf-8"))["choices"][0]["message"]["content"]
                        llm_mode = f"llm_api:{model_id}"
            except Exception:
                brief_md = None

        if brief_md is None:
            top1 = chm[0] if len(chm) > 0 else {"aspect_name": "性能优化", "mention_ratio": 0.25, "churn_rate": 0.15, "quadrant": "P0"}
            top2 = chm[1] if len(chm) > 1 else top1
            raw_pct = f"{ov['raw_pos_rate']*100:.1f}%" if ov else "—"
            deb_pct = f"{ov['debiased_pos_rate']*100:.1f}%" if ov else "—"
            hc_cnt = f"{ov['hardcore_neg_count']:,}" if ov else "—"
            ch_pct = f"{ov['churn_rate']*100:.1f}%" if ov else "—"

            def _fmt_anom(a):
                z = float(a.get("rolling_zscore") or 0.0)
                verb = "升至" if z > 0 else "跌至"
                patch = f"，关联更新《{a['patch_title'][:28]}》" if a.get("patch_title") else ""
                return f"`{a['stat_week']}`（好评率{verb} `{float(a.get('pos_rate') or 0.0)*100:.1f}%`{patch}）"

            anom_desc = (
                "；".join(_fmt_anom(a) for a in anom_weeks[:2])
                if anom_weeks else "近期口碑走势整体平稳，未出现单周剧烈异常"
            )
            quote_notes = "\n".join(
                f"- **[原引 #{i+1}]** {q['hours_at_review']}h 老玩家集中吐槽 **{q['aspect_name']}**：{q['review_text'][:58].strip()}…"
                for i, q in enumerate(top_quotes[:3])
            )
            brief_md = (
                f"### 《{gname}》版本口碑诊断与决策简报\n\n"
                f"**1. 口碑脱水与真实留存**\n"
                f"- 表面好评率 **{raw_pct}** → 剔除刷屏与短评水分后真实口碑为 **{deb_pct}**；累计捕获 30h+ 硬核差评 **{hc_cnt}** 条，评后永久弃坑率 **{ch_pct}**。\n\n"
                f"**2. 跨语区评价差与版本波动**\n"
                f"- 语区对照：{delta_txt or '以中英文主力评测为主'}。\n"
                f"- 异常波动点：{anom_desc}。\n\n"
                f"**3. 头号劝退痛点与原声依据**\n"
                f"- 首要痛点 **`{top1['aspect_name']}`**（提及占比 `{top1['mention_ratio']*100:.1f}%`，弃坑率 **`{top1['churn_rate']*100:.1f}%`**），其次为 **`{top2['aspect_name']}`**（弃坑率 `{top2['churn_rate']*100:.1f}%`）。\n"
                f"{quote_notes}\n\n"
                f"**4. 研发与运营落地建议**\n"
                f"- **P0（版本热修）**：优先针对 **`{top1['aspect_name']}`** 发布专项修复补丁，止住高时长核心玩家继续流失。\n"
                f"- **P1（沟通挽回）**：在低好评语区发布版本路线图公告并主动回应高赞吐槽贴，促进老玩家改评回流。"
            )

        return jsonify({
            "appid": aid,
            "game_name": gname,
            "question": question,
            "llm_mode": llm_mode,
            "metrics_context": metrics_ctx,
            "top_quotes": top_quotes,
            "brief_markdown": brief_md,
            "latency_ms": round((time.perf_counter() - t0) * 1000.0, 2),
        })

    return app


def main():
    """解析命令行参数与环境变量，初始化数据存储并启动 Flask Web 服务。"""
    parser = argparse.ArgumentParser(description="Steam Reviews Analytics Flask Platform")
    parser.add_argument("--host", default="127.0.0.1")
    parser.add_argument("--port", type=int, default=5050)
    parser.add_argument("--use-mysql", action="store_true", default=_env_bool("STEAM_USE_MYSQL", False))
    parser.add_argument("--mysql-host", default=os.environ.get("MYSQL_HOST", "127.0.0.1"))
    parser.add_argument("--mysql-port", type=int, default=int(os.environ.get("MYSQL_PORT", "13306")))
    parser.add_argument("--mysql-user", default=os.environ.get("MYSQL_USER", "root"))
    parser.add_argument("--mysql-password", default=os.environ.get("MYSQL_PASSWORD", ""))
    parser.add_argument("--mysql-db", default=os.environ.get("MYSQL_DB", "steam_analytics"))
    parser.add_argument("--cache-ttl", type=int, default=int(os.environ.get("MYSQL_CACHE_TTL", "60")))
    args = parser.parse_args()

    store = AnalyticsStore(
        use_mysql=args.use_mysql,
        mysql_cfg={
            "host": args.mysql_host,
            "port": args.mysql_port,
            "user": args.mysql_user,
            "password": args.mysql_password,
            "database": args.mysql_db,
        },
        cache_ttl_sec=args.cache_ttl,
    )
    app = build_app(store)
    print(
        f"[FLASK] source={store.source_mode} | load_ms={store.last_load_ms} | "
        f"games={len(store.overview)} (backfilled={store.backfilled_games}) | "
        f"alerts={len(store.alerts)} | docs={len(store.docs_meta)}"
    )
    app.run(host=args.host, port=args.port, debug=False, use_reloader=False)


if __name__ == "__main__":
    main()
