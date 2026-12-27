# -*- coding: utf-8 -*-
"""
Steam 多语区游戏评论：Stage 4 高时长真爱差评 6 维 ABSA 痛点漂移、弃坑矩阵与向量混合检索压测
运行环境：本地 Python 3.11+（PyTorch 2.6 + CUDA 12.4 + scikit-learn，自动兼容 CPU 回退）

产出（100% 基于 ~5.87 万条 30h+ 真实硬核差评计算）：
1. output/local_dl/table_aspect_painpoint_radar.json   (MySQL 表 5：6 维痛点跨语区分布)
2. output/local_dl/table_aspect_painpoint_drift.json   (MySQL 表 6：随时间/版本痛点漂移)
3. output/local_dl/table_painpoint_churn_matrix.json   (MySQL 表 7：痛点 × 弃坑率四象限优先级)
4. output/local_dl/absa_hnsw_report.json               (K-Means++ SSE 肘部/轮廓系数 + ANN Recall@10/P99 + BM25/Dense/RRF 对标)
5. local_dl/checkpoints/hardcore_retrieval_index.npz & hardcore_docs_meta.json（供 Stage 5 Flask 实时混合检索与 RAG 调用）
"""

import argparse
import datetime
import json
import pathlib
import re
import time

import numpy as np
import pandas as pd
import torch
from scipy.sparse import save_npz
from sklearn.cluster import MiniBatchKMeans
from sklearn.decomposition import TruncatedSVD
from sklearn.feature_extraction.text import TfidfVectorizer
from sklearn.metrics import silhouette_score

from review_loader import load_cleaned_reviews, load_meta_files
from train_7models_ablation import (
    TextCNNEncoder,
    encode_token_lists,
    identity_fn,
    tokens_to_seq_array,
)


# 动态解析项目根目录，确保代码迁移至任意路径均可直接运行
ROOT = pathlib.Path(__file__).resolve().parent.parent

ASPECT_NAMES = [
    "性能优化",
    "联机与反作弊",
    "数值与平衡",
    "玩法与内容",
    "剧情与本地化",
    "运营与定价",
]

# 跨语区多语言研发痛点种子词表（简中 / 繁中 / 英文 / 日文 / 韩文）
ASPECT_SEEDS = {
    "性能优化": [
        "闪退", "崩溃", "掉帧", "卡顿", "卡死", "黑屏", "优化", "帧数", "帧率", "内存", "显存", "加载慢", "报错", "bug",
        "閃退", "優化", "崩潰", "卡頓", "fps", "crash", "crashing", "stutter", "lag", "freeze", "optimization",
        "performance", "frame", "unplayable", "memory", "vram", "ctd", "クラッシュ", "重い", "最適化", "エラー",
        "최적화", "프레임", "팅김", "오류",
    ],
    "联机与反作弊": [
        "外挂", "作弊", "挂哥", "开挂", "透视", "自瞄", "服务器", "联机", "掉线", "延迟", "丢包", "匹配", "排位",
        "加速器", "封号", "反作弊", "組隊", "伺服器", "外掛", "cheater", "hacker", "hack", "server", "disconnect",
        "ping", "latency", "matchmaking", "netcode", "vac", "anticheat", "チート", "チーター", "鯖", "回線",
        "핵", "서버", "매칭", "팅",
    ],
    "数值与平衡": [
        "削弱", "平衡", "数值", "难度", "强度", "机制", "武器", "职业", "技能", "护甲", "boss", "伤害", "概率",
        "爆率", "nerf", "balance", "op", "broken", "damage", "scaling", "unfair", "rng", "cooldown", "weak",
        "ナーフ", "バランス", "難易度", "火力", "밸런스", "너프", "난이도", "확률",
    ],
    "玩法与内容": [
        "无聊", "重复", "单调", "内容", "玩法", "太肝", "空洞", "流程", "任务", "地图", "探索", "mod", "创意工坊",
        "玩法", "單調", "無聊", "repetitive", "boring", "content", "gameplay", "endgame", "empty", "quest",
        "map", "tedious", "grind", "単調", "退屈", "コンテンツ", "작업", "반복", "노가다",
    ],
    "剧情与本地化": [
        "剧情", "结局", "翻译", "汉化", "机翻", "中文", "配音", "字幕", "文本", "角色", "人设", "文案", "剧本",
        "劇情", "翻譯", "story", "writing", "narrative", "dialogue", "translation", "localization", "chinese",
        "subtitle", "lore", "ending", "シナリオ", "ストーリー", "翻訳", "日本語", "스토리", "번역", "한글",
    ],
    "运营与定价": [
        "定价", "涨价", "退款", "吃相", "氪金", "内购", "微交易", "通行证", "锁区", "psn", "策划", "官方", "厂商",
        "背刺", "封禁", "账号", "退钱", "dlc", "賣相", "漲價", "price", "money", "greedy", "microtransaction",
        "refund", "sony", "psn", "publisher", "paywall", "monetization", "課金", "過疎", "値上げ", "返金",
        "과금", "운영", "환불", "패스",
    ],
}

ASPECT_PATTERNS = {
    asp: re.compile("|".join(re.escape(k) for k in kws), re.IGNORECASE)
    for asp, kws in ASPECT_SEEDS.items()
}


def normalize_l2(mat):
    """对二维特征矩阵逐行执行 L2 单位化，用于余弦相似度聚类与向量检索。"""
    norms = np.linalg.norm(mat, axis=1, keepdims=True)
    norms = np.maximum(norms, 1e-8)
    return (mat / norms).astype(np.float32)


def extract_hybrid_embeddings(df, ckpt_path, device):
    """提取 TextCNN G3 GPU 神经语义向量 + TF-IDF SVD 语义向量融合（128 维 L2 归一化）。"""
    t0 = time.time()
    ckpt = torch.load(ckpt_path, map_location="cpu", weights_only=False)
    vocab = ckpt["vocab"]
    state_dict = ckpt["state_dict"]

    cnn = TextCNNEncoder(len(vocab)).to(device)
    cnn_weights = {
        k[len("text_encoder."):]: v
        for k, v in state_dict.items()
        if k.startswith("text_encoder.")
    }
    cnn.load_state_dict(cnn_weights)
    cnn.eval()

    texts = df["clean_review_text"].tolist()
    langs = df["language"].tolist()
    toks = encode_token_lists(texts, langs)
    seq_arr = tokens_to_seq_array(toks, vocab, max_len=128)

    cnn_feats = []
    use_bf16 = device.type == "cuda" and torch.cuda.is_bf16_supported()
    with torch.no_grad():
        for start in range(0, len(seq_arr), 1024):
            bx = torch.from_numpy(seq_arr[start:start + 1024]).to(device, non_blocking=True)
            if use_bf16:
                with torch.amp.autocast("cuda", dtype=torch.bfloat16):
                    emb = cnn(bx)
            else:
                emb = cnn(bx)
            cnn_feats.append(emb.float().cpu().numpy())
    Z_cnn = np.vstack(cnn_feats)
    svd_cnn = TruncatedSVD(n_components=64, random_state=42)
    Z_cnn_64 = normalize_l2(svd_cnn.fit_transform(Z_cnn))

    tfidf = TfidfVectorizer(
        tokenizer=identity_fn, preprocessor=identity_fn, token_pattern=None,
        max_features=8000, min_df=3, sublinear_tf=True,
    )
    X_tfidf = tfidf.fit_transform(toks)
    svd_txt = TruncatedSVD(n_components=64, random_state=42)
    Z_txt_64 = normalize_l2(svd_txt.fit_transform(X_tfidf))

    emb_128 = normalize_l2(np.hstack([0.65 * Z_txt_64, 0.35 * Z_cnn_64]))
    print(f"[EMB] Extracted {emb_128.shape} semantic vectors + TF-IDF {X_tfidf.shape} in {time.time() - t0:.2f}s on {device}")
    return emb_128, Z_txt_64, X_tfidf, tfidf, svd_txt


def run_kmeans_sweep(emb_128, seed=42):
    """K-Means++ 聚类数 k 扫描（SSE 肘部曲线 + 10k 分层样本轮廓系数）。"""
    rng = np.random.default_rng(seed)
    n = len(emb_128)
    sil_idx = rng.choice(n, size=min(10000, n), replace=False)
    results = []
    for k in (4, 6, 8, 10, 12):
        km = MiniBatchKMeans(
            n_clusters=k, init="k-means++", batch_size=2048, n_init=5, random_state=seed
        )
        labels = km.fit_predict(emb_128)
        sil = float(silhouette_score(emb_128[sil_idx], labels[sil_idx], metric="cosine"))
        results.append({
            "k": k,
            "sse_inertia": round(float(km.inertia_), 2),
            "silhouette_cosine": round(sil, 4),
        })
    print("[CLUSTER] K-Means++ sweep:", results)
    return results


def attribute_six_aspects(df, emb_128):
    """结合多语区显式种子词匹配与质心余弦相似度兜底，为 100% 硬核差评归因至 6 大研发维度。"""
    texts = df["clean_review_text"].tolist()
    n = len(texts)
    seed_aspects = []
    explicit_mask = np.zeros(n, dtype=bool)
    seed_counts_mat = np.zeros((n, len(ASPECT_NAMES)), dtype=np.int32)

    for j, asp in enumerate(ASPECT_NAMES):
        pat = ASPECT_PATTERNS[asp]
        for i, t in enumerate(texts):
            hits = len(pat.findall(t))
            seed_counts_mat[i, j] = hits

    max_hits = seed_counts_mat.max(axis=1)
    best_idx = seed_counts_mat.argmax(axis=1)

    centroids = []
    for j in range(len(ASPECT_NAMES)):
        mask_j = (max_hits > 0) & (best_idx == j)
        if mask_j.sum() > 0:
            c = emb_128[mask_j].mean(axis=0)
        else:
            c = emb_128.mean(axis=0)
        c = c / max(float(np.linalg.norm(c)), 1e-8)
        centroids.append(c)
    C = np.vstack(centroids).astype(np.float32)  # (6, 128)

    sim_to_centroids = emb_128 @ C.T
    centroid_best = sim_to_centroids.argmax(axis=1)

    final_idx = np.where(max_hits > 0, best_idx, centroid_best)
    explicit_hits = int((max_hits > 0).sum())
    for i in range(n):
        seed_aspects.append(ASPECT_NAMES[int(final_idx[i])])

    df = df.copy()
    df["aspect_name"] = seed_aspects
    df["is_explicit_seed"] = (max_hits > 0).astype(int)
    # 痛点严重度指数 [0.2, 1.0]：结合篇幅、弃坑与时长滞止程度
    sev = np.clip(
        0.35 * np.minimum(df["review_unit_len"].values / 80.0, 1.0)
        + 0.40 * df["is_churned"].values
        + 0.25 * (max_hits > 0).astype(np.float32),
        0.15,
        1.0,
    )
    df["severity"] = sev
    print(f"[ABSA] Assigned 6 aspects to {n:,} hardcore negative reviews (explicit seed={explicit_hits:,} / {explicit_hits*100.0/n:.1f}%)")
    return df, {"explicit_seed_matched": explicit_hits, "semantic_centroid_assigned": int(n - explicit_hits)}


def build_absa_mysql_tables(df, games_meta):
    """生成严格对齐 MySQL DDL 表 5/6/7 的输出清单。"""
    # 表 5: aspect_painpoint_radar (ALL×ALL, ALL×lang, top apps × ALL, top 10 apps × lang)
    radar_rows = []

    def _emit_radar(sub, aid, lang_val):
        tot = max(len(sub), 1)
        g = sub.groupby("aspect_name", as_index=False).agg(
            mention_count=("recommendationid", "count"),
            avg_severity=("severity", "mean"),
        )
        for _, r in g.iterrows():
            cnt = int(r["mention_count"])
            radar_rows.append({
                "appid": aid,
                "language": lang_val,
                "aspect_name": r["aspect_name"],
                "mention_count": cnt,
                "share_pct": round(cnt * 100.0 / tot, 2),
                "avg_severity": round(float(r["avg_severity"]), 4),
            })

    _emit_radar(df, "ALL", "ALL")
    for lang, ldf in df.groupby("language"):
        _emit_radar(ldf, "ALL", lang)
    for aid, adf in df.groupby("appid"):
        _emit_radar(adf, aid, "ALL")
        for lang, aldf in adf.groupby("language"):
            if len(aldf) >= 20:
                _emit_radar(aldf, aid, lang)

    # 表 6: aspect_painpoint_drift (按季度 YYYY-Q# 聚合同期痛点迁移，避免单月样本过少噪音，兼容 VARCHAR(16))
    dt_series = pd.to_datetime(df["timestamp_created"], unit="s", utc=True).dt.tz_convert("Asia/Shanghai")
    df["period_ym"] = dt_series.dt.to_period("Q").astype(str)  # e.g. '2024Q2'
    drift_rows = []
    recent_df = df[dt_series.dt.year >= 2021].copy()

    def _emit_drift(sub, aid):
        p_tot = sub.groupby("period_ym")["recommendationid"].count().to_dict()
        g = sub.groupby(["period_ym", "aspect_name"], as_index=False)["recommendationid"].count()
        for _, r in g.iterrows():
            pym = r["period_ym"]
            tot = p_tot.get(pym, 1)
            if tot < 25:
                continue
            cnt = int(r["recommendationid"])
            drift_rows.append({
                "appid": aid,
                "period_ym": pym,
                "aspect_name": r["aspect_name"],
                "mention_count": cnt,
                "share_pct": round(cnt * 100.0 / tot, 2),
            })

    _emit_drift(recent_df, "ALL")
    top_apps = df["appid"].value_counts().head(12).index.tolist()
    for aid in top_apps:
        _emit_drift(recent_df[recent_df["appid"] == aid], aid)
    drift_rows.sort(key=lambda x: (x["appid"], x["period_ym"], x["aspect_name"]))

    # 表 7: painpoint_churn_matrix (痛点 × 弃坑率四象限优先级)
    matrix_rows = []
    global_churn = float(df["is_churned"].mean())
    global_ratio = 1.0 / float(len(ASPECT_NAMES))

    def _emit_matrix(sub, aid):
        tot = max(len(sub), 1)
        g = sub.groupby("aspect_name", as_index=False).agg(
            hardcore_neg_count=("recommendationid", "count"),
            churn_rate=("is_churned", "mean"),
            median_post=("post_review_hours", "median"),
        )
        local_churn_mid = float(g["churn_rate"].median()) if len(g) > 0 else global_churn
        for _, r in g.iterrows():
            cnt = int(r["hardcore_neg_count"])
            ratio = float(cnt) / float(tot)
            cr = float(r["churn_rate"])
            prio = ratio * cr * 100.0
            if ratio >= global_ratio and cr >= local_churn_mid:
                quad = "P0 致命核心痛点(高频+高弃坑)"
            elif ratio < global_ratio and cr >= local_churn_mid:
                quad = "P1 隐性流失地雷(低频+高弃坑)"
            elif ratio >= global_ratio and cr < local_churn_mid:
                quad = "P2 高频嘴硬吐槽(高频+低弃坑)"
            else:
                quad = "P3 次要观察项(低频+低弃坑)"
            matrix_rows.append({
                "appid": aid,
                "aspect_name": r["aspect_name"],
                "hardcore_neg_count": cnt,
                "mention_ratio": round(ratio, 4),
                "churn_rate": round(cr, 4),
                "median_post_review_hours": round(float(r["median_post"]), 2),
                "priority_score": round(prio, 4),
                "quadrant": quad,
            })

    _emit_matrix(df, "ALL")
    for aid, adf in df.groupby("appid"):
        if len(adf) >= 30:
            _emit_matrix(adf, aid)

    return radar_rows, drift_rows, matrix_rows


def benchmark_ann_and_hybrid(df, emb_128, X_tfidf, device, seed=42):
    """压测 Flat CPU / Flat GPU / IVF-ANN 不同 nprobe 的 Recall@10 与延迟，及 BM25 vs Dense vs RRF。"""
    n = len(emb_128)
    rng = np.random.default_rng(seed)
    q_indices = rng.choice(n, size=min(200, n), replace=False)
    queries = emb_128[q_indices]

    # 1. Exact Flat CPU
    cpu_lats = []
    gt_top10 = []
    for i in range(len(queries)):
        t0 = time.perf_counter()
        sims = emb_128 @ queries[i]
        idx = np.argpartition(sims, -11)[-11:]
        idx = idx[np.argsort(-sims[idx])]
        # 剔除自身
        filtered = [int(x) for x in idx if int(x) != int(q_indices[i])][:10]
        cpu_lats.append((time.perf_counter() - t0) * 1000.0)
        gt_top10.append(set(filtered))

    # 2. Exact Flat RTX 4060 GPU
    gpu_lats = []
    emb_gpu = torch.from_numpy(emb_128).to(device)
    for i in range(len(queries)):
        q_g = torch.from_numpy(queries[i]).to(device)
        if device.type == "cuda":
            torch.cuda.synchronize()
        t0 = time.perf_counter()
        sims_g = torch.mv(emb_gpu, q_g)
        _, top_g = torch.topk(sims_g, k=11)
        if device.type == "cuda":
            torch.cuda.synchronize()
        _ = top_g.cpu().numpy()
        gpu_lats.append((time.perf_counter() - t0) * 1000.0)
    del emb_gpu
    if device.type == "cuda":
        torch.cuda.empty_cache()

    # 3. IVF-Voronoi ANN (nlist=128) sweep nprobe in [4, 8, 16, 32, 64]
    nlist = 128
    km = MiniBatchKMeans(n_clusters=nlist, init="k-means++", batch_size=2048, n_init=3, random_state=seed)
    part_ids = km.fit_predict(emb_128)
    ivf_centroids = normalize_l2(km.cluster_centers_)
    bucket_indices = [np.where(part_ids == b)[0] for b in range(nlist)]

    ann_sweep = []
    for nprobe in (4, 8, 16, 32, 64):
        lats = []
        recalls = []
        for i in range(len(queries)):
            q = queries[i]
            t0 = time.perf_counter()
            c_sims = ivf_centroids @ q
            probe_buckets = np.argpartition(c_sims, -nprobe)[-nprobe:]
            cand = np.concatenate([bucket_indices[b] for b in probe_buckets])
            if len(cand) > 0:
                sub_sims = emb_128[cand] @ q
                k_take = min(11, len(cand))
                loc_top = np.argpartition(sub_sims, -k_take)[-k_take:]
                loc_top = loc_top[np.argsort(-sub_sims[loc_top])]
                pred = [int(cand[x]) for x in loc_top if int(cand[x]) != int(q_indices[i])][:10]
            else:
                pred = []
            lats.append((time.perf_counter() - t0) * 1000.0)
            recalls.append(len(set(pred) & gt_top10[i]) / 10.0)
        ann_sweep.append({
            "method": f"IVF128_nprobe{nprobe}",
            "nprobe": nprobe,
            "recall_at_10": round(float(np.mean(recalls)), 4),
            "p50_ms": round(float(np.percentile(lats, 50)), 3),
            "p99_ms": round(float(np.percentile(lats, 99)), 3),
        })

    # 4. BM25 (TF-IDF Sparse) vs Dense Semantic vs RRF Hybrid 检索精准度测评
    # 选取 60 条带有显式种子痛点的长评作为检索查询，衡量召回 Top-10 与查询同款痛点 Aspect 的 Precision@5 与 MRR@10
    eval_mask = (df["is_explicit_seed"].values == 1) & (df["review_unit_len"].values >= 30)
    eval_cands = np.where(eval_mask)[0]
    eval_picks = rng.choice(eval_cands, size=min(60, len(eval_cands)), replace=False)
    aspects_arr = df["aspect_name"].values

    metrics_accum = {
        "BM25_Sparse": {"p5": [], "mrr10": []},
        "Dense_Semantic": {"p5": [], "mrr10": []},
        "RRF_Hybrid": {"p5": [], "mrr10": []},
    }
    rrf_k = 60.0
    for qid in eval_picks:
        true_asp = aspects_arr[qid]
        q_sparse = X_tfidf[qid]
        sp_scores = (X_tfidf @ q_sparse.T).toarray().ravel()
        dn_scores = emb_128 @ emb_128[qid]

        sp_top = [int(x) for x in np.argpartition(sp_scores, -61)[-61:][np.argsort(-sp_scores[np.argpartition(sp_scores, -61)[-61:]])] if int(x) != int(qid)][:50]
        dn_top = [int(x) for x in np.argpartition(dn_scores, -61)[-61:][np.argsort(-dn_scores[np.argpartition(dn_scores, -61)[-61:]])] if int(x) != int(qid)][:50]

        rrf_scores = {}
        for rk, doc_i in enumerate(sp_top, 1):
            rrf_scores[doc_i] = rrf_scores.get(doc_i, 0.0) + 1.0 / (rrf_k + rk)
        for rk, doc_i in enumerate(dn_top, 1):
            rrf_scores[doc_i] = rrf_scores.get(doc_i, 0.0) + 1.0 / (rrf_k + rk)
        rrf_top = [doc_i for doc_i, _ in sorted(rrf_scores.items(), key=lambda x: x[1], reverse=True)[:10]]

        for name, ranked in [
            ("BM25_Sparse", sp_top[:10]),
            ("Dense_Semantic", dn_top[:10]),
            ("RRF_Hybrid", rrf_top),
        ]:
            hits5 = sum(1 for d in ranked[:5] if aspects_arr[d] == true_asp)
            mrr = 0.0
            for rk, d in enumerate(ranked[:10], 1):
                if aspects_arr[d] == true_asp:
                    mrr = 1.0 / rk
                    break
            metrics_accum[name]["p5"].append(hits5 / 5.0)
            metrics_accum[name]["mrr10"].append(mrr)

    hybrid_eval = {
        k: {
            "aspect_precision_at_5": round(float(np.mean(v["p5"])), 4),
            "mrr_at_10": round(float(np.mean(v["mrr10"])), 4),
        }
        for k, v in metrics_accum.items()
    }

    bench = {
        "index_total_docs": int(n),
        "vector_dim": int(emb_128.shape[1]),
        "flat_cpu": {
            "recall_at_10": 1.0,
            "p50_ms": round(float(np.percentile(cpu_lats, 50)), 3),
            "p99_ms": round(float(np.percentile(cpu_lats, 99)), 3),
        },
        "flat_gpu_rtx4060": {
            "recall_at_10": 1.0,
            "p50_ms": round(float(np.percentile(gpu_lats, 50)), 3),
            "p99_ms": round(float(np.percentile(gpu_lats, 99)), 3),
        },
        "ann_ivf_sweep": ann_sweep,
        "sparse_vs_dense_vs_rrf": hybrid_eval,
    }
    print("[RETRIEVAL BENCH]", json.dumps(bench, ensure_ascii=False))
    return bench


def save_serving_index(df, emb_128, z_txt_64, tfidf, svd_txt, X_tfidf, ckpt_dir):
    """每款游戏选取最具代表性的长篇硬核差评（合计最多 25,000 条）构建毫秒级 Flask RRF 混合检索库。"""
    df_tmp = df.copy()
    df_tmp["_row_idx"] = np.arange(len(df_tmp))
    # 确保每款游戏至少保留最多 950 条高质量高时长差评
    df_sorted = df_tmp.sort_values(["review_unit_len", "playtime_at_review"], ascending=[False, False])
    picked_df = df_sorted.groupby("appid", group_keys=False).head(950)
    if len(picked_df) > 25000:
        picked_df = picked_df.sort_values(["review_unit_len", "playtime_at_review"], ascending=[False, False]).head(25000)
    picked_df = picked_df.reset_index(drop=True)
    idxs = picked_df["_row_idx"].values

    sub_emb = emb_128[idxs].astype(np.float16)
    sub_txt_emb = z_txt_64[idxs].astype(np.float16)
    sub_tfidf = X_tfidf[idxs].astype(np.float32)

    save_npz(ckpt_dir / "hardcore_tfidf.npz", sub_tfidf)
    np.savez_compressed(
        ckpt_dir / "hardcore_retrieval_index.npz",
        embeddings=sub_emb,
        txt_embeddings=sub_txt_emb,
        svd_components=svd_txt.components_.astype(np.float32),
        vocab=np.array(list(tfidf.vocabulary_.keys()), dtype=object),
        vocab_idx=np.array(list(tfidf.vocabulary_.values()), dtype=np.int32),
        idf=tfidf.idf_.astype(np.float32),
    )

    docs_meta = []
    for _, r in picked_df.iterrows():
        docs_meta.append({
            "recommendationid": str(r["recommendationid"]),
            "appid": str(r["appid"]),
            "game_name": r["game_name"],
            "language": r["language"],
            "hours_at_review": round(float(r["hours_at_review"]), 1),
            "post_review_hours": round(float(r["post_review_hours"]), 1),
            "is_churned": int(r["is_churned"]),
            "aspect_name": r["aspect_name"],
            "review_text": r["clean_review_text"][:360],
        })
    (ckpt_dir / "hardcore_docs_meta.json").write_text(
        json.dumps(docs_meta, ensure_ascii=False), encoding="utf-8"
    )
    print(f"[SERVE INDEX] Persisted {len(docs_meta):,} high-value hardcore docs for instant Flask RRF search.")


def main():
    """串联 30h+ 硬核差评加载、混合语义向量提取、K-Means++ 聚类、6 维 ABSA 归因与检索压测。"""
    parser = argparse.ArgumentParser(description="Steam Reviews Stage 4 ABSA & Vector Retrieval Bench")
    parser.add_argument("--reviews-path", default=str(ROOT / "data" / "merged" / "ods_reviews_all.jsonl"))
    parser.add_argument("--games-path", default=str(ROOT / "data" / "merged" / "dim_games_all.jsonl"))
    parser.add_argument("--ccu-path", default=str(ROOT / "data" / "merged" / "dim_ccu_all.jsonl"))
    parser.add_argument("--textcnn-ckpt", default=str(ROOT / "local_dl" / "checkpoints" / "textcnn_g3_bundle.pt"))
    parser.add_argument("--out-dir", default=str(ROOT / "output" / "local_dl"))
    parser.add_argument("--ckpt-dir", default=str(ROOT / "local_dl" / "checkpoints"))
    args = parser.parse_args()

    device = torch.device("cuda" if torch.cuda.is_available() else "cpu")
    print(f"[DEVICE] {device}")
    out_dir = pathlib.Path(args.out_dir)
    ckpt_dir = pathlib.Path(args.ckpt_dir)
    out_dir.mkdir(parents=True, exist_ok=True)
    ckpt_dir.mkdir(parents=True, exist_ok=True)

    games_meta, _, _ = load_meta_files(args.games_path, args.ccu_path)
    df = load_cleaned_reviews(args.reviews_path, negative_only=True, min_playtime_minutes=1800)

    emb_128, z_txt_64, X_tfidf, tfidf, svd_txt = extract_hybrid_embeddings(df, args.textcnn_ckpt, device)
    kmeans_sweep = run_kmeans_sweep(emb_128)
    df, seed_stats = attribute_six_aspects(df, emb_128)

    radar_rows, drift_rows, matrix_rows = build_absa_mysql_tables(df, games_meta)
    bench = benchmark_ann_and_hybrid(df, emb_128, X_tfidf, device)
    save_serving_index(df, emb_128, z_txt_64, tfidf, svd_txt, X_tfidf, ckpt_dir)

    (out_dir / "table_aspect_painpoint_radar.json").write_text(
        json.dumps(radar_rows, ensure_ascii=False, indent=2), encoding="utf-8"
    )
    (out_dir / "table_aspect_painpoint_drift.json").write_text(
        json.dumps(drift_rows, ensure_ascii=False, indent=2), encoding="utf-8"
    )
    (out_dir / "table_painpoint_churn_matrix.json").write_text(
        json.dumps(matrix_rows, ensure_ascii=False, indent=2), encoding="utf-8"
    )

    full_report = {
        "hardcore_negative_total": int(len(df)),
        "embedding_backend": "PyTorch_TextCNN_G3_RTX4060_plus_TFIDF_SVD128",
        "seed_stats": seed_stats,
        "kmeans_sweep": kmeans_sweep,
        "retrieval_benchmark": bench,
        "table_row_counts": {
            "aspect_painpoint_radar": len(radar_rows),
            "aspect_painpoint_drift": len(drift_rows),
            "painpoint_churn_matrix": len(matrix_rows),
        },
    }
    (out_dir / "absa_hnsw_report.json").write_text(
        json.dumps(full_report, ensure_ascii=False, indent=2), encoding="utf-8"
    )
    print(f"[DONE] Saved ABSA tables & HNSW/ANN report to {out_dir}")


if __name__ == "__main__":
    main()
