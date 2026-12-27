# -*- coding: utf-8 -*-
"""
本地全量实数离线镜像表 & 流式窗口回放 & Pandas 规模基线生成脚本
运行环境：本地 Python 3.11+（pandas / numpy）

目标：基于全量清洗后真实评论，在本地生成严格对齐 MySQL DDL 的真实业务 JSON（表 1/2/3/4/8/9/10），
供 Stage 5 决策大屏零 Mock 直接驱动，并测算单机 Pandas 扩展性基线。
"""

import bisect
import datetime
import json
import math
import pathlib
import re
import shutil
import sys
import time

import numpy as np
import pandas as pd

# 动态解析项目根目录，确保跨路径可直接运行
ROOT = pathlib.Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ROOT / "local_dl"))

from review_loader import load_cleaned_reviews, load_meta_files  # noqa: E402


BUCKET_ORDER = {
    "<0.5h": 1,
    "0.5-2h": 2,
    "2-10h": 3,
    "10-50h": 4,
    "50-200h": 5,
    ">200h": 6,
}

NORM_RE = re.compile(r"[\s\W_]+", re.UNICODE)


def bucketize(pt_min_arr):
    """将评论时的游玩分钟数离散化为 6 个梯度分桶（<0.5h 至 >200h）。"""
    out = np.empty(len(pt_min_arr), dtype=object)
    out[:] = ">200h"
    out[pt_min_arr < 12000] = "50-200h"
    out[pt_min_arr < 3000] = "10-50h"
    out[pt_min_arr < 600] = "2-10h"
    out[pt_min_arr < 120] = "0.5-2h"
    out[pt_min_arr < 30] = "<0.5h"
    return out


def match_patch_for_week(patches_by_app, aid, week_str):
    if aid not in patches_by_app:
        return None, None
    try:
        dt = datetime.datetime.strptime(week_str, "%Y-%m-%d")
        ts_s = int(dt.timestamp()) - 3 * 86400
        ts_e = int(dt.timestamp()) + 10 * 86400
    except Exception:
        return None, None
    items = patches_by_app[aid]
    dates = [x[0] for x in items]
    pos = bisect.bisect_left(dates, ts_s)
    if pos < len(items) and items[pos][0] <= ts_e:
        return items[pos][1], items[pos][2][:480]
    return None, None


def build_lang_stats(df):
    mu_0 = float(df["voted_up"].mean())
    p50_global = df.groupby("language")["review_unit_len"].median().clip(lower=1.0).to_dict()
    rel_len = df["review_unit_len"] / df["language"].map(p50_global)
    p_prior = np.clip(
        0.45
        + np.where(rel_len >= 1.0, 0.25, np.where(rel_len >= 0.4, 0.10, 0.0))
        + np.where(df["hours_at_review"] >= 10.0, 0.20, np.where(df["hours_at_review"] >= 2.0, 0.10, 0.0))
        + np.where(df["review_unit_len"] >= 5, 0.08, 0.0)
        - np.where(df["is_ascii_art_or_spam"] == 1, 0.40, 0.0)
        - np.where(df["refunded"] == 1, 0.25, 0.0),
        0.05,
        0.98,
    )
    alpha = np.where(df["received_for_free"] == 1, 0.55, np.where(df["steam_purchase"] == 1, 1.0, 0.75))
    beta = np.where(df["is_ascii_art_or_spam"] == 1, 0.10, 1.0)
    tf = np.maximum(np.log2(1.0 + np.minimum(df["hours_at_review"], 500.0)), 0.25)

    w = df[["appid", "game_name", "language", "voted_up", "hours_at_review", "review_unit_len", "is_churned", "playtime_at_review"]].copy()
    w["w_i"] = p_prior * tf * alpha * beta
    w["wy_i"] = w["w_i"] * w["voted_up"].astype(float)
    w["hc_neg"] = ((w["playtime_at_review"] >= 1800) & (~w["voted_up"])).astype(float)

    rows = []
    gl = w.groupby(["appid", "language"], as_index=False).agg(
        game_name=("game_name", "first"),
        cnt=("voted_up", "count"),
        raw_pos=("voted_up", "mean"),
        sum_w=("w_i", "sum"),
        sum_wy=("wy_i", "sum"),
        avg_h=("hours_at_review", "mean"),
        p50_len=("review_unit_len", "median"),
        hc_ratio=("hc_neg", "mean"),
        churn=("is_churned", "mean"),
    )
    gl["deb_pos"] = (10.0 * mu_0 + gl["sum_wy"]) / (10.0 + gl["sum_w"])

    en_base = gl[(gl["language"] == "english") & (gl["cnt"] >= 30)].set_index("appid")[["raw_pos", "deb_pos"]].to_dict("index")
    for _, r in gl.iterrows():
        aid = r["appid"]
        en = en_base.get(aid)
        rows.append({
            "appid": aid,
            "game_name": r["game_name"],
            "language": r["language"],
            "review_count": int(r["cnt"]),
            "raw_pos_rate": round(float(r["raw_pos"]), 4),
            "debiased_pos_rate": round(float(r["deb_pos"]), 4),
            "delta_vs_english": round(float(r["raw_pos"] - en["raw_pos"]), 4) if en else None,
            "delta_debiased_vs_english": round(float(r["deb_pos"] - en["deb_pos"]), 4) if en else None,
            "avg_hours_at_review": round(float(r["avg_h"]), 2),
            "p50_unit_len": int(r["p50_len"]),
            "hardcore_neg_ratio": round(float(r["hc_ratio"]), 4),
            "churn_rate": round(float(r["churn"]), 4),
        })

    # ALL x language rollup
    al = w.groupby("language", as_index=False).agg(
        cnt=("voted_up", "count"),
        raw_pos=("voted_up", "mean"),
        sum_w=("w_i", "sum"),
        sum_wy=("wy_i", "sum"),
        avg_h=("hours_at_review", "mean"),
        p50_len=("review_unit_len", "median"),
        hc_ratio=("hc_neg", "mean"),
        churn=("is_churned", "mean"),
    )
    al["deb_pos"] = (10.0 * mu_0 + al["sum_wy"]) / (10.0 + al["sum_w"])
    en_all = al[al["language"] == "english"].iloc[0]
    for _, r in al.iterrows():
        rows.append({
            "appid": "ALL",
            "game_name": "全站多语区总览",
            "language": r["language"],
            "review_count": int(r["cnt"]),
            "raw_pos_rate": round(float(r["raw_pos"]), 4),
            "debiased_pos_rate": round(float(r["deb_pos"]), 4),
            "delta_vs_english": round(float(r["raw_pos"] - en_all["raw_pos"]), 4),
            "delta_debiased_vs_english": round(float(r["deb_pos"] - en_all["deb_pos"]), 4),
            "avg_hours_at_review": round(float(r["avg_h"]), 2),
            "p50_unit_len": int(r["p50_len"]),
            "hardcore_neg_ratio": round(float(r["hc_ratio"]), 4),
            "churn_rate": round(float(r["churn"]), 4),
        })
    return rows


def build_bucket_stats(df):
    w = df[["appid", "language", "voted_up", "review_unit_len", "weighted_vote_score", "is_churned", "refunded"]].copy()
    w["playtime_bucket"] = bucketize(df["playtime_at_review"].values)
    rows = []

    def _emit(grp_cols, fixed_app=None, fixed_lang=None):
        g = w.groupby(grp_cols + ["playtime_bucket"], as_index=False).agg(
            cnt=("voted_up", "count"),
            pos=("voted_up", "mean"),
            ulen=("review_unit_len", "mean"),
            wvs=("weighted_vote_score", "mean"),
            churn=("is_churned", "mean"),
            ref=("refunded", "mean"),
        )
        for _, r in g.iterrows():
            b = r["playtime_bucket"]
            rows.append({
                "appid": fixed_app if fixed_app is not None else r["appid"],
                "language": fixed_lang if fixed_lang is not None else r["language"],
                "playtime_bucket": b,
                "bucket_order": BUCKET_ORDER[b],
                "review_count": int(r["cnt"]),
                "pos_rate": round(float(r["pos"]), 4),
                "avg_unit_len": round(float(r["ulen"]), 2),
                "avg_weighted_vote": round(float(r["wvs"]), 4),
                "churn_rate": round(float(r["churn"]), 4),
                "refund_rate": round(float(r["ref"]), 4),
            })

    _emit([], fixed_app="ALL", fixed_lang="ALL")
    _emit(["language"], fixed_app="ALL")
    _emit(["appid"], fixed_lang="ALL")
    rows.sort(key=lambda x: (x["appid"], x["language"], x["bucket_order"]))
    return rows


def build_patch_timeline(df, patches_by_app):
    dt = pd.to_datetime(df["timestamp_created"], unit="s", utc=True).dt.tz_convert("Asia/Shanghai")
    week_str = dt.dt.to_period("W").apply(lambda p: p.start_time.strftime("%Y-%m-%d"))
    tmp = pd.DataFrame({
        "appid": df["appid"],
        "game_name": df["game_name"],
        "language": df["language"],
        "stat_week": week_str,
        "voted_up": df["voted_up"].astype(float),
    })
    wg = tmp.groupby(["appid", "language", "stat_week"], as_index=False).agg(
        game_name=("game_name", "first"),
        cnt=("voted_up", "count"),
        pos=("voted_up", "mean"),
    )
    wg = wg[wg["cnt"] >= 5].sort_values(["appid", "language", "stat_week"])

    rows = []
    for (aid, lang), sub in wg.groupby(["appid", "language"]):
        hist = []
        for _, r in sub.iterrows():
            pos_v = float(r["pos"])
            rmean, z, anom = None, None, 0
            if len(hist) >= 4:
                win = hist[-8:]
                rmean = float(np.mean(win))
                rstd = float(np.std(win))
                if rstd > 1e-4:
                    z = (pos_v - rmean) / rstd
                    if abs(z) > 3.0:
                        anom = 1
            pgid, ptitle = match_patch_for_week(patches_by_app, aid, r["stat_week"])
            rows.append({
                "appid": aid,
                "game_name": r["game_name"],
                "language": lang,
                "stat_week": r["stat_week"],
                "review_count": int(r["cnt"]),
                "pos_rate": round(pos_v, 4),
                "rolling_mean_pos": round(rmean, 4) if rmean is not None else None,
                "rolling_zscore": round(z, 3) if z is not None else None,
                "is_anomaly": anom,
                "patch_gid": pgid,
                "patch_title": ptitle,
            })
            hist.append(pos_v)
    return rows


def build_purchase_dev(df):
    w = df[["appid", "voted_up", "hours_at_review", "review_unit_len", "is_churned",
            "steam_purchase", "received_for_free", "written_during_early_access",
            "primarily_steam_deck", "refunded", "has_dev_response"]].copy()
    w["edited"] = (df["timestamp_updated"] > df["timestamp_created"] + 60).astype(float)
    w["channel"] = np.where(w["received_for_free"] == 1, "received_for_free",
                   np.where(w["steam_purchase"] == 1, "steam_purchase", "non_steam_key"))
    w["dev_flag"] = np.where(w["has_dev_response"] == 1, "has_dev_response", "no_dev_response")

    rows = []

    def _emit(sub, seg_type, col=None, fixed=None):
        if len(sub) == 0:
            return
        g_all = sub.groupby([col] if col else np.zeros(len(sub)), as_index=False).agg(
            cnt=("voted_up", "count"),
            pos=("voted_up", "mean"),
            avg_h=("hours_at_review", "mean"),
            avg_l=("review_unit_len", "mean"),
            edit_r=("edited", "mean"),
            churn=("is_churned", "mean"),
        )
        for _, r in g_all.iterrows():
            rows.append({
                "appid": "ALL",
                "segment_type": seg_type,
                "segment_value": fixed if fixed else r[col],
                "review_count": int(r["cnt"]),
                "pos_rate": round(float(r["pos"]), 4),
                "avg_hours_at_review": round(float(r["avg_h"]), 2),
                "avg_unit_len": round(float(r["avg_l"]), 2),
                "edit_after_review_rate": round(float(r["edit_r"]), 4),
                "churn_rate": round(float(r["churn"]), 4),
            })

        g_cols = ["appid", col] if col else ["appid"]
        for _, r in sub.groupby(g_cols, as_index=False).agg(
            cnt=("voted_up", "count"),
            pos=("voted_up", "mean"),
            avg_h=("hours_at_review", "mean"),
            avg_l=("review_unit_len", "mean"),
            edit_r=("edited", "mean"),
            churn=("is_churned", "mean"),
        ).iterrows():
            rows.append({
                "appid": r["appid"],
                "segment_type": seg_type,
                "segment_value": fixed if fixed else r[col],
                "review_count": int(r["cnt"]),
                "pos_rate": round(float(r["pos"]), 4),
                "avg_hours_at_review": round(float(r["avg_h"]), 2),
                "avg_unit_len": round(float(r["avg_l"]), 2),
                "edit_after_review_rate": round(float(r["edit_r"]), 4),
                "churn_rate": round(float(r["churn"]), 4),
            })

    _emit(w, "purchase_channel", col="channel")
    _emit(w, "dev_response", col="dev_flag")
    _emit(w[w["written_during_early_access"] == 1], "special_flag", fixed="early_access")
    _emit(w[w["primarily_steam_deck"] == 1], "special_flag", fixed="steam_deck")
    _emit(w[w["refunded"] == 1], "special_flag", fixed="refunded")
    return rows


def build_spam_and_graph(df):
    """复现模板刷屏簇、跨作作者二部图 PageRank 与嘴硬真香统计（全量真数）。"""
    # 1. 复读模板簇
    cand = df[df["review_unit_len"] >= 3][["appid", "game_name", "clean_review_text", "voted_up", "author_steamid_hash"]].copy()
    cand["norm_text"] = cand["clean_review_text"].str.lower().str.replace(r"[\s\W_]+", "", regex=True)
    cand = cand[cand["norm_text"].str.len() >= 5]
    tpl = cand.groupby("norm_text", as_index=False).agg(
        cluster_size=("appid", "count"),
        cross_game_count=("appid", "nunique"),
        unique_authors=("author_steamid_hash", "nunique"),
        neg_cnt=("voted_up", lambda s: int((~s).sum())),
        sample_text=("clean_review_text", "first"),
        games=("game_name", lambda s: sorted(list(set(s)))[:10]),
    )
    tpl = tpl[tpl["cluster_size"] >= 3].copy()
    tpl["is_cross"] = (tpl["cross_game_count"] >= 2).astype(int)
    tpl = tpl.sort_values(["is_cross", "cluster_size"], ascending=[False, False]).head(60)

    out_rows = []
    for idx, (_, r) in enumerate(tpl.iterrows(), 1):
        prefix = f"[跨作x{int(r['cross_game_count'])}] " if r["cross_game_count"] >= 2 else "[高频复读] "
        stxt = str(r["sample_text"]).replace("\n", " ").strip()
        out_rows.append({
            "record_type": "lsh_cluster",
            "entity_id": f"lsh_cluster_{idx:03d}",
            "entity_label": (prefix + stxt)[:220],
            "cluster_size": int(r["cluster_size"]),
            "cross_game_count": int(r["cross_game_count"]),
            "score_value": 1.0,
            "neg_ratio": round(float(r["neg_cnt"]) / max(int(r["cluster_size"]), 1), 4),
            "sample_text": stxt[:600],
            "meta_json": json.dumps({"unique_authors": int(r["unique_authors"]), "games": r["games"]}, ensure_ascii=False),
        })

    # 2. 二部图 PageRank（全量跨作作者）
    acnt = df[df["author_steamid_hash"] != ""].groupby("author_steamid_hash")["appid"].nunique()
    cross_authors = set(acnt[acnt >= 2].index)
    cdf = df[df["author_steamid_hash"].isin(cross_authors)][["author_steamid_hash", "appid", "game_name", "voted_up", "hours_at_review"]]
    edges_df = cdf[["author_steamid_hash", "appid"]].drop_duplicates()

    adj = {}
    for u, g in zip(edges_df["author_steamid_hash"].values, edges_df["appid"].values):
        un, gn = "u:" + u, "g:" + g
        adj.setdefault(un, []).append(gn)
        adj.setdefault(gn, []).append(un)
    nodes = list(adj.keys())
    n_nodes = len(nodes)
    ranks = {nd: 1.0 / n_nodes for nd in nodes}
    d = 0.85
    base = (1.0 - d) / n_nodes
    for _ in range(10):
        nxt = {nd: base for nd in nodes}
        for src, nbrs in adj.items():
            share = d * ranks[src] / len(nbrs)
            for dst in nbrs:
                nxt[dst] += share
        ranks = nxt

    top_u = sorted([(k, v) for k, v in ranks.items() if k.startswith("u:")], key=lambda x: x[1], reverse=True)[:30]
    top_u_hashes = {k[2:] for k, _ in top_u}
    u_meta = {}
    for ah, sub in cdf[cdf["author_steamid_hash"].isin(top_u_hashes)].groupby("author_steamid_hash"):
        u_meta[ah] = {
            "total": len(sub),
            "cross": sub["appid"].nunique(),
            "neg_r": float((~sub["voted_up"]).mean()),
            "avg_h": float(sub["hours_at_review"].mean()),
            "games": sorted(list(set(sub["game_name"]))),
            "items": list(zip(sub["appid"], sub["voted_up"], sub["hours_at_review"])),
        }

    graph_nodes, graph_edges = [], []
    seen = set()
    for idx, (nid, sc) in enumerate(top_u, 1):
        ah = nid[2:]
        m = u_meta[ah]
        role = "跨作职业黑粉" if m["neg_r"] >= 0.75 else ("跨作深度鉴赏家" if m["avg_h"] >= 50.0 else "多作活跃玩家")
        out_rows.append({
            "record_type": "pagerank_author",
            "entity_id": ah,
            "entity_label": f"{role} #{idx} ({ah[:8]}...|{m['avg_h']:.0f}h)",
            "cluster_size": m["total"],
            "cross_game_count": m["cross"],
            "score_value": round(sc * 10000.0, 6),
            "neg_ratio": round(m["neg_r"], 4),
            "sample_text": f"评价游戏：{', '.join(m['games'][:8])}",
            "meta_json": json.dumps({"role": role, "avg_hours": round(m["avg_h"], 1), "games": m["games"]}, ensure_ascii=False),
        })
        if nid not in seen:
            seen.add(nid)
            graph_nodes.append({"id": nid, "name": f"{ah[:6]}({role})", "category": "author", "role": role, "value": round(sc * 10000.0, 3), "neg_ratio": round(m["neg_r"], 4)})
        for aid, vup, hrs in m["items"]:
            gid = "g:" + str(aid)
            graph_edges.append({"source": nid, "target": gid, "voted_up": bool(vup), "hours": round(float(hrs), 1)})

    g_stats = df.groupby("appid", as_index=False).agg(
        game_name=("game_name", "first"),
        total=("voted_up", "count"),
        neg_r=("voted_up", lambda s: float((~s).mean())),
    )
    for _, r in g_stats.iterrows():
        gid = "g:" + str(r["appid"])
        sc = ranks.get(gid, 0.0)
        ca = len(set(adj.get(gid, [])))
        out_rows.append({
            "record_type": "pagerank_game",
            "entity_id": str(r["appid"]),
            "entity_label": str(r["game_name"])[:220],
            "cluster_size": int(r["total"]),
            "cross_game_count": int(ca),
            "score_value": round(sc * 10000.0, 6),
            "neg_ratio": round(float(r["neg_r"]), 4),
            "sample_text": f"跨作互联活跃玩家 {ca} 人",
            "meta_json": "{}",
        })
        if gid not in seen:
            seen.add(gid)
            graph_nodes.append({"id": gid, "name": r["game_name"], "category": "game", "value": round(sc * 10000.0, 3), "neg_ratio": round(float(r["neg_r"]), 4)})

    # 3. 嘴硬真香统计
    neg_df = df[~df["voted_up"]]
    for aid, sub in [("ALL", neg_df)] + list(neg_df.groupby("appid")):
        tot = len(sub)
        p50 = int((sub["post_review_playtime"] >= 3000).sum())
        cgt = int((sub["post_review_playtime"] > 0).sum())
        gname = "全站负评汇总" if aid == "ALL" else str(sub["game_name"].iloc[0])
        out_rows.append({
            "record_type": "tsundere_stat",
            "entity_id": str(aid),
            "entity_label": f"{gname[:160]} (50h+ 真香率 {p50*100.0/max(tot,1):.1f}%)",
            "cluster_size": tot,
            "cross_game_count": p50,
            "score_value": round(float(sub["post_review_hours"].mean()), 4),
            "neg_ratio": round(float(p50) / max(tot, 1), 4),
            "sample_text": f"总差评 {tot} | 评后继续玩 {cgt} | 评后继续玩 50h+ {p50}",
            "meta_json": json.dumps({"neg_total": tot, "continued_plus50h": p50}, ensure_ascii=False),
        })

    return out_rows, {"nodes": graph_nodes, "edges": graph_edges, "total_bipartite_nodes": n_nodes}


def build_streaming_alerts(df):
    """用与 Structured Streaming 完全等价的 EventTime 6h 滑动窗口回放历史真实差评轰炸与留存危机事件。"""
    w = df[["appid", "game_name", "timestamp_created", "voted_up", "playtime_at_review"]].copy()
    w["hour_bin"] = (w["timestamp_created"] // 3600) * 3600
    hg = w.groupby(["appid", "hour_bin"], as_index=False).agg(
        game_name=("game_name", "first"),
        vol=("voted_up", "count"),
        neg=("voted_up", lambda s: int((~s).sum())),
        short_neg=("playtime_at_review", lambda s: 0),
    )
    w["is_neg"] = (~w["voted_up"]).astype(int)
    w["is_short_neg"] = ((~w["voted_up"]) & (w["playtime_at_review"] < 120)).astype(int)
    w["is_hc_neg"] = ((~w["voted_up"]) & (w["playtime_at_review"] >= 1800)).astype(int)

    hg = w.groupby(["appid", "hour_bin"], as_index=False).agg(
        game_name=("game_name", "first"),
        vol=("is_neg", "count"),
        neg=("is_neg", "sum"),
        short_neg=("is_short_neg", "sum"),
        hc_neg=("is_hc_neg", "sum"),
    )

    alerts = []
    for aid, sub in hg.groupby("appid"):
        sub = sub.sort_values("hour_bin")
        hrs = sub["hour_bin"].values
        vols = sub["vol"].values
        negs = sub["neg"].values
        sns = sub["short_neg"].values
        hcs = sub["hc_neg"].values
        gname = str(sub["game_name"].iloc[0])

        # 每小时滑动 6 小时窗口（[t-5h, t]），且同游戏同类型至少隔 24h 去重避免重复刷屏
        last_emit = {"ALARM_A_BOMBING": -1, "ALARM_B_RETENTION_CRISIS": -1}
        for i in range(len(hrs)):
            t_end = int(hrs[i]) + 3600
            t_start = t_end - 6 * 3600
            mask = (hrs >= t_start) & (hrs < t_end)
            v = int(vols[mask].sum())
            n_neg = int(negs[mask].sum())
            sn = int(sns[mask].sum())
            hc = int(hcs[mask].sum())
            if v < 10:
                continue
            neg_rate = n_neg / float(v)
            sr = sn / float(max(n_neg, 1))
            ws = datetime.datetime.fromtimestamp(t_start).strftime("%Y-%m-%d %H:%M:%S")
            we = datetime.datetime.fromtimestamp(t_end).strftime("%Y-%m-%d %H:%M:%S")

            level, msg = None, None
            if v >= 12 and neg_rate >= 0.65 and sr >= 0.35 and (t_end - last_emit["ALARM_A_BOMBING"] >= 86400):
                level = "ALARM_A_BOMBING"
                last_emit[level] = t_end
                msg = f"[轰炸告警] {gname} 6h窗口暴增{v}评(差评{neg_rate*100:.1f}%, <2h短评占{sr*100:.1f}%)"
            elif v >= 10 and neg_rate >= 0.55 and hc >= 5 and (t_end - last_emit["ALARM_B_RETENTION_CRISIS"] >= 86400):
                level = "ALARM_B_RETENTION_CRISIS"
                last_emit[level] = t_end
                msg = f"[留存危机] {gname} 6h内出现{hc}条30h+硬核玩家差评(差评率{neg_rate*100:.1f}%)"

            if level:
                alerts.append({
                    "appid": aid,
                    "game_name": gname,
                    "language": "ALL",
                    "window_start": ws,
                    "window_end": we,
                    "alert_level": level,
                    "review_volume": v,
                    "neg_rate": round(neg_rate, 4),
                    "short_playtime_ratio": round(sr, 4),
                    "hardcore_neg_count": hc,
                    "alert_message": msg,
                })

    alerts.sort(key=lambda x: (x["window_end"], x["review_volume"]), reverse=True)
    return alerts[:80]


def benchmark_pandas_scale(df):
    """实测单机 Pandas 在 5万 / 10万 / 20万 / 36.8万 行上的同款跨作窗口+分组聚合耗时基线。"""
    results = []
    n_tot = len(df)
    cols = ["appid", "language", "author_steamid_hash", "voted_up", "playtime_at_review", "review_unit_len"]
    base = df[cols]
    for sz in (50000, 100000, 200000, n_tot):
        sub = base.iloc[:min(sz, n_tot)].copy()
        t0 = time.perf_counter()
        sub["author_cnt"] = sub.groupby("author_steamid_hash")["appid"].transform("count")
        _ = sub.groupby(["appid", "language"], as_index=False).agg(
            cnt=("voted_up", "count"),
            pos=("voted_up", "mean"),
            pt=("playtime_at_review", "mean"),
            ulen=("review_unit_len", "mean"),
        )
        elapsed = round(time.perf_counter() - t0, 3)
        results.append({"rows": int(len(sub)), "pandas_single_seconds": elapsed})
    return results


def main():
    eda_dir = ROOT / "output" / "local_eda"
    str_dir = ROOT / "output" / "streaming"
    eda_dir.mkdir(parents=True, exist_ok=True)
    str_dir.mkdir(parents=True, exist_ok=True)

    _, _, patches_by_app = load_meta_files(
        str(ROOT / "data" / "merged" / "dim_games_all.jsonl"),
        str(ROOT / "data" / "merged" / "dim_ccu_all.jsonl"),
        str(ROOT / "data" / "merged" / "dim_patches_all.jsonl"),
    )
    df = load_cleaned_reviews(str(ROOT / "data" / "merged" / "ods_reviews_all.jsonl"))

    backfill_src = ROOT / "output" / "local_dl" / "debiased_backfill_overview.json"
    if backfill_src.exists():
        shutil.copy2(backfill_src, eda_dir / "table_game_overview_debiased.json")

    lang_rows = build_lang_stats(df)
    bucket_rows = build_bucket_stats(df)
    timeline_rows = build_patch_timeline(df, patches_by_app)
    purchase_rows = build_purchase_dev(df)
    spam_rows, graph_export = build_spam_and_graph(df)
    alerts_rows = build_streaming_alerts(df)
    scale_rows = benchmark_pandas_scale(df)

    (eda_dir / "table_language_region_stats.json").write_text(json.dumps(lang_rows, ensure_ascii=False, indent=2), encoding="utf-8")
    (eda_dir / "table_playtime_bucket_stats.json").write_text(json.dumps(bucket_rows, ensure_ascii=False, indent=2), encoding="utf-8")
    (eda_dir / "table_patch_timeline_impact.json").write_text(json.dumps(timeline_rows, ensure_ascii=False, indent=2), encoding="utf-8")
    (eda_dir / "table_purchase_and_dev_stats.json").write_text(json.dumps(purchase_rows, ensure_ascii=False, indent=2), encoding="utf-8")
    (eda_dir / "table_spam_cluster_and_graph.json").write_text(json.dumps(spam_rows, ensure_ascii=False, indent=2), encoding="utf-8")
    (eda_dir / "graph_export.json").write_text(json.dumps(graph_export, ensure_ascii=False, indent=2), encoding="utf-8")
    (eda_dir / "pandas_scale_baseline.json").write_text(json.dumps(scale_rows, ensure_ascii=False, indent=2), encoding="utf-8")
    (str_dir / "table_realtime_bombing_alerts.json").write_text(json.dumps(alerts_rows, ensure_ascii=False, indent=2), encoding="utf-8")

    summary = {
        "language_region_stats": len(lang_rows),
        "playtime_bucket_stats": len(bucket_rows),
        "patch_timeline_impact": len(timeline_rows),
        "purchase_and_dev_stats": len(purchase_rows),
        "spam_cluster_and_graph": len(spam_rows),
        "realtime_bombing_alerts": len(alerts_rows),
        "pandas_scale_baseline": scale_rows,
    }
    print("[FULL MIRROR DONE]", json.dumps(summary, ensure_ascii=False, indent=2))


if __name__ == "__main__":
    main()
