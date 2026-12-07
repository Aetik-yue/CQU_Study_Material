# -*- coding: utf-8 -*-
"""
Steam 多语区游戏评论：Stage 3 核心业务指标聚合与 MySQL 入库脚本
严格适配云端集群环境：Spark 2.4.4 + Hadoop 2.8.5 + Python 3.6.8 (Worker 1g)

功能：
1. 读取 DWD 分区 Snappy Parquet (/steam/dwd/reviews_clean) 与补丁/CCU 维表；
2. 计算 5 张离线核心业务表（表 1/2/3/4/8）：
   - game_overview_debiased（贝叶斯加权脱水评分初版 + 三方剪刀差，待 Stage 4 模型 P_valid 回填）
   - language_region_stats（五语区分化 + 相对英文区 Delta）
   - playtime_bucket_stats（6 档游玩时长口碑与弃坑率曲线）
   - patch_timeline_impact（周粒度分语区口碑波峰 + rolling Z-Score 变点 + 补丁事件关联）
   - purchase_and_dev_stats（购买渠道 / 退款 / Steam Deck / 官方回复安抚改评率对比）
3. 导出为 JSON 文件（供前端 Mock / Stage 4 本地消费），并在开启 --write-mysql 时通过 pymysql (utf8mb4) 幂等写入 MySQL。
"""

import argparse
import bisect
import datetime
import json
import math
import os

from pyspark.sql import SparkSession
from pyspark.sql import functions as F


def build_bucket_expr():
    return (
        F.when(F.col("playtime_at_review") < 30, F.lit("<0.5h"))
        .when(F.col("playtime_at_review") < 120, F.lit("0.5-2h"))
        .when(F.col("playtime_at_review") < 600, F.lit("2-10h"))
        .when(F.col("playtime_at_review") < 3000, F.lit("10-50h"))
        .when(F.col("playtime_at_review") < 12000, F.lit("50-200h"))
        .otherwise(F.lit(">200h"))
    )

BUCKET_ORDER = {
    "<0.5h": 1,
    "0.5-2h": 2,
    "2-10h": 3,
    "10-50h": 4,
    "50-200h": 5,
    ">200h": 6,
}


def safe_round(val, ndigits=4):
    if val is None:
        return None
    return round(float(val), ndigits)


def load_ccu_map(spark, ccu_path):
    """尝试从 HDFS 读取 dim_ccu_all.jsonl，不存在则优雅返回空字典。"""
    if not ccu_path:
        return {}
    try:
        cdf = spark.read.json(ccu_path).select(
            F.col("appid").cast("string").alias("appid"),
            F.col("player_count").cast("int").alias("player_count"),
        )
        return dict((r["appid"], int(r["player_count"])) for r in cdf.collect() if r["appid"] and r["player_count"] is not None)
    except Exception:
        return {}


def load_patches_by_app(spark, patches_path):
    """加载官方补丁列表，按 appid 排序日期，供周粒度波峰精准标注最近补丁。"""
    if not patches_path:
        return {}
    try:
        pdf = spark.read.json(patches_path).select(
            F.col("appid").cast("string").alias("appid"),
            F.col("gid").cast("string").alias("gid"),
            F.col("title").cast("string").alias("title"),
            F.col("date").cast("long").alias("patch_date"),
        ).filter(F.col("appid").isNotNull() & F.col("patch_date").isNotNull())
        by_app = {}
        for r in pdf.collect():
            by_app.setdefault(r["appid"], []).append((int(r["patch_date"]), r["gid"], r["title"] or ""))
        index = {}
        for aid, items in by_app.items():
            items.sort(key=lambda x: x[0])
            index[aid] = (
                [x[0] for x in items],
                [x[1] for x in items],
                [x[2] for x in items],
            )
        return index
    except Exception:
        return {}


def match_week_patch(patches_index, appid, week_str):
    """在 [week_start - 3d, week_end + 3d] 窗内匹配最具代表性的官方补丁公告。"""
    if appid not in patches_index:
        return (None, None)
    try:
        dt = datetime.datetime.strptime(week_str, "%Y-%m-%d")
        ts_start = int(dt.timestamp()) - 3 * 86400
        ts_end = int(dt.timestamp()) + 10 * 86400
    except Exception:
        return (None, None)

    dates, gids, titles = patches_index[appid]
    pos = bisect.bisect_left(dates, ts_start)
    if pos < len(dates) and dates[pos] <= ts_end:
        return (gids[pos], titles[pos][:480])
    return (None, None)


def build_weighted_df(dwd_df):
    """
    为每条评论构造跨语区相对长度与贝叶斯脱水初版先验权重：
    Stage 4 会用训练好的 4 分类预测概率 P_valid 替换此处的启发式先验并回填 MySQL。
    """
    lang_medians = dwd_df.groupBy("language").agg(
        F.expr("percentile_approx(review_unit_len, 0.5)").alias("lang_p50_len")
    )
    global_row = dwd_df.agg(F.avg(F.col("voted_up").cast("double")).alias("g_pos")).collect()[0]
    mu_0 = float(global_row["g_pos"]) if global_row["g_pos"] is not None else 0.75

    df = dwd_df.withColumn("appid", F.col("appid").cast("string")).join(
        F.broadcast(lang_medians), on="language", how="left"
    ).withColumn(
        "lang_p50_safe", F.greatest(F.col("lang_p50_len").cast("double"), F.lit(1.0))
    ).withColumn(
        "rel_unit_len", F.col("review_unit_len").cast("double") / F.col("lang_p50_safe")
    ).withColumn(
        "hours_at_review", F.col("playtime_at_review").cast("double") / F.lit(60.0)
    )

    p_valid_raw = (
        F.lit(0.45)
        + F.when(F.col("rel_unit_len") >= 1.0, F.lit(0.25))
           .when(F.col("rel_unit_len") >= 0.4, F.lit(0.10))
           .otherwise(F.lit(0.0))
        + F.when(F.col("hours_at_review") >= 10.0, F.lit(0.20))
           .when(F.col("hours_at_review") >= 2.0, F.lit(0.10))
           .otherwise(F.lit(0.0))
        + F.when(F.col("review_unit_len") >= 5, F.lit(0.08)).otherwise(F.lit(0.0))
        - F.when(F.col("is_ascii_art_or_spam"), F.lit(0.40)).otherwise(F.lit(0.0))
        - F.when(F.col("refunded"), F.lit(0.25)).otherwise(F.lit(0.0))
    )

    alpha_purchase = (
        F.when(F.col("received_for_free"), F.lit(0.55))
        .when(F.col("steam_purchase"), F.lit(1.0))
        .otherwise(F.lit(0.75))
    )
    beta_non_dup = F.when(F.col("is_ascii_art_or_spam"), F.lit(0.10)).otherwise(F.lit(1.0))
    time_factor = F.greatest(F.log2(F.lit(1.0) + F.least(F.col("hours_at_review"), F.lit(500.0))), F.lit(0.25))

    df = df.withColumn(
        "p_valid_prior", F.least(F.greatest(p_valid_raw, F.lit(0.05)), F.lit(0.98))
    ).withColumn(
        "bayesian_w", F.col("p_valid_prior") * time_factor * alpha_purchase * beta_non_dup
    ).withColumn(
        "y_vote", F.when(F.col("voted_up"), F.lit(1.0)).otherwise(F.lit(0.0))
    ).withColumn(
        "bayesian_wy", F.col("bayesian_w") * F.col("y_vote")
    ).withColumn(
        "is_hardcore_neg", (F.col("playtime_at_review") >= 1800) & (~F.col("voted_up"))
    ).withColumn(
        "is_edited_after", F.col("timestamp_updated") > (F.col("timestamp_created") + F.lit(60))
    ).withColumn(
        "playtime_bucket", build_bucket_expr()
    )
    return df, mu_0


def compute_game_and_lang_tables(df, mu_0, ccu_map):
    """计算表 1 game_overview_debiased 与表 2 language_region_stats。"""
    m_game = 20.0
    m_lang = 10.0

    # 先按 (appid, language) 聚合一次，同时服务表 2 和跨语区均衡加权评分
    gl_rows = df.groupBy("appid", "language").agg(
        F.max("game_name").alias("game_name"),
        F.count("*").alias("cnt"),
        F.avg("y_vote").alias("raw_pos"),
        F.sum("bayesian_w").alias("sum_w"),
        F.sum("bayesian_wy").alias("sum_wy"),
        F.avg("hours_at_review").alias("avg_hours"),
        F.expr("percentile_approx(review_unit_len, 0.5)").alias("p50_len"),
        F.avg(F.col("is_hardcore_neg").cast("double")).alias("hc_neg_ratio"),
        F.avg(F.col("is_churned_after_review").cast("double")).alias("churn_rate"),
    ).collect()

    # 构建按 appid 分组的英文区基线及均衡跨语区得分
    app_lang_map = {}
    for r in gl_rows:
        aid = r["appid"]
        lang = r["language"]
        cnt = int(r["cnt"])
        raw_pos = float(r["raw_pos"])
        sum_w = float(r["sum_w"] or 0.0)
        sum_wy = float(r["sum_wy"] or 0.0)
        deb_pos = (m_lang * mu_0 + sum_wy) / (m_lang + sum_w)
        app_lang_map.setdefault(aid, {})[lang] = {
            "game_name": r["game_name"] or aid,
            "cnt": cnt,
            "raw_pos": raw_pos,
            "deb_pos": deb_pos,
            "avg_hours": float(r["avg_hours"] or 0.0),
            "p50_len": int(r["p50_len"] or 0),
            "hc_neg_ratio": float(r["hc_neg_ratio"] or 0.0),
            "churn_rate": float(r["churn_rate"] or 0.0),
        }

    lang_table = []
    balanced_map = {}
    for aid, langs_dict in app_lang_map.items():
        en_info = langs_dict.get("english")
        en_raw = en_info["raw_pos"] if en_info and en_info["cnt"] >= 30 else None
        en_deb = en_info["deb_pos"] if en_info and en_info["cnt"] >= 30 else None

        valid_langs = [v["deb_pos"] for v in langs_dict.values() if v["cnt"] >= 30]
        if valid_langs:
            balanced_map[aid] = sum(valid_langs) / float(len(valid_langs))

        for lang, info in langs_dict.items():
            d_raw = (info["raw_pos"] - en_raw) if en_raw is not None else None
            d_deb = (info["deb_pos"] - en_deb) if en_deb is not None else None
            lang_table.append({
                "appid": aid,
                "game_name": info["game_name"],
                "language": lang,
                "review_count": info["cnt"],
                "raw_pos_rate": safe_round(info["raw_pos"], 4),
                "debiased_pos_rate": safe_round(info["deb_pos"], 4),
                "delta_vs_english": safe_round(d_raw, 4),
                "delta_debiased_vs_english": safe_round(d_deb, 4),
                "avg_hours_at_review": safe_round(info["avg_hours"], 2),
                "p50_unit_len": info["p50_len"],
                "hardcore_neg_ratio": safe_round(info["hc_neg_ratio"], 4),
                "churn_rate": safe_round(info["churn_rate"], 4),
            })

    # 追加全站 ALL × 5 语区汇总行到表 2
    all_lang_rows = df.groupBy("language").agg(
        F.count("*").alias("cnt"),
        F.avg("y_vote").alias("raw_pos"),
        F.sum("bayesian_w").alias("sum_w"),
        F.sum("bayesian_wy").alias("sum_wy"),
        F.avg("hours_at_review").alias("avg_hours"),
        F.expr("percentile_approx(review_unit_len, 0.5)").alias("p50_len"),
        F.avg(F.col("is_hardcore_neg").cast("double")).alias("hc_neg_ratio"),
        F.avg(F.col("is_churned_after_review").cast("double")).alias("churn_rate"),
    ).collect()

    all_lang_tmp = {}
    for r in all_lang_rows:
        sum_w = float(r["sum_w"] or 0.0)
        sum_wy = float(r["sum_wy"] or 0.0)
        all_lang_tmp[r["language"]] = {
            "cnt": int(r["cnt"]),
            "raw_pos": float(r["raw_pos"]),
            "deb_pos": (m_lang * mu_0 + sum_wy) / (m_lang + sum_w),
            "avg_hours": float(r["avg_hours"] or 0.0),
            "p50_len": int(r["p50_len"] or 0),
            "hc_neg_ratio": float(r["hc_neg_ratio"] or 0.0),
            "churn_rate": float(r["churn_rate"] or 0.0),
        }
    all_en_raw = all_lang_tmp["english"]["raw_pos"] if "english" in all_lang_tmp else None
    all_en_deb = all_lang_tmp["english"]["deb_pos"] if "english" in all_lang_tmp else None
    for lang, info in all_lang_tmp.items():
        lang_table.append({
            "appid": "ALL",
            "game_name": "全站多语区总览",
            "language": lang,
            "review_count": info["cnt"],
            "raw_pos_rate": safe_round(info["raw_pos"], 4),
            "debiased_pos_rate": safe_round(info["deb_pos"], 4),
            "delta_vs_english": safe_round(info["raw_pos"] - all_en_raw if all_en_raw is not None else None, 4),
            "delta_debiased_vs_english": safe_round(info["deb_pos"] - all_en_deb if all_en_deb is not None else None, 4),
            "avg_hours_at_review": safe_round(info["avg_hours"], 2),
            "p50_unit_len": info["p50_len"],
            "hardcore_neg_ratio": safe_round(info["hc_neg_ratio"], 4),
            "churn_rate": safe_round(info["churn_rate"], 4),
        })

    # 表 1：game_overview_debiased
    g_rows = df.groupBy("appid").agg(
        F.max("game_name").alias("game_name"),
        F.max("game_group").alias("game_group"),
        F.count("*").alias("cnt"),
        F.avg("y_vote").alias("raw_pos"),
        F.sum("bayesian_w").alias("sum_w"),
        F.sum("bayesian_wy").alias("sum_wy"),
        F.max("metacritic_score").alias("mc_score"),
        F.sum(F.when(F.col("is_hardcore_neg"), 1).otherwise(0)).alias("hc_neg_cnt"),
        F.sum(F.when(F.col("refunded"), 1).otherwise(0)).alias("ref_cnt"),
        F.avg(F.col("is_churned_after_review").cast("double")).alias("churn_rate"),
        F.max("game_is_free").alias("is_free"),
        F.max("game_price_cny").alias("price_cny"),
        F.max("game_genres").alias("game_genres"),
    ).collect()

    overview_table = []
    for r in g_rows:
        aid = r["appid"]
        raw_pos = float(r["raw_pos"])
        deb_pos = (m_game * mu_0 + float(r["sum_wy"] or 0.0)) / (m_game + float(r["sum_w"] or 0.0))
        mc_score = int(r["mc_score"]) if r["mc_score"] is not None else None
        gap_mc = round(deb_pos * 100.0 - mc_score, 2) if mc_score is not None and mc_score > 0 else None
        bal = balanced_map.get(aid, deb_pos)
        overview_table.append({
            "appid": aid,
            "game_name": r["game_name"] or aid,
            "game_group": r["game_group"] or "",
            "total_reviews": int(r["cnt"]),
            "raw_pos_rate": safe_round(raw_pos, 4),
            "debiased_pos_rate": safe_round(deb_pos, 4),
            "balanced_cross_lang_pos_rate": safe_round(bal, 4),
            "metacritic_score": mc_score,
            "gap_debiased_vs_raw": safe_round(deb_pos - raw_pos, 4),
            "gap_player_vs_mc": gap_mc,
            "hardcore_neg_count": int(r["hc_neg_cnt"]),
            "refunded_count": int(r["ref_cnt"]),
            "churn_rate": safe_round(r["churn_rate"], 4),
            "ccu_snapshot": ccu_map.get(aid),
            "is_free": 1 if r["is_free"] else 0,
            "price_cny": safe_round(r["price_cny"], 2),
            "game_genres": (r["game_genres"] or "")[:250],
            "is_model_backfilled": 0,
        })

    overview_table.sort(key=lambda x: x["total_reviews"], reverse=True)
    lang_table.sort(key=lambda x: (x["appid"], -x["review_count"]))
    return overview_table, lang_table


def compute_playtime_buckets(df):
    """计算表 3 playtime_bucket_stats（全站、全站分语区、分游戏汇总）。"""
    rows = []

    def _agg_and_collect(sub_df, group_cols, fixed_app=None, fixed_lang=None):
        agg_df = sub_df.groupBy(*(group_cols + ["playtime_bucket"])).agg(
            F.count("*").alias("cnt"),
            F.avg("y_vote").alias("pos_rate"),
            F.avg("review_unit_len").alias("avg_unit_len"),
            F.avg("weighted_vote_score").alias("avg_wv"),
            F.avg(F.col("is_churned_after_review").cast("double")).alias("churn_rate"),
            F.avg(F.col("refunded").cast("double")).alias("refund_rate"),
        )
        for r in agg_df.collect():
            bkt = r["playtime_bucket"]
            rows.append({
                "appid": fixed_app if fixed_app is not None else r["appid"],
                "language": fixed_lang if fixed_lang is not None else r["language"],
                "playtime_bucket": bkt,
                "bucket_order": BUCKET_ORDER.get(bkt, 9),
                "review_count": int(r["cnt"]),
                "pos_rate": safe_round(r["pos_rate"], 4),
                "avg_unit_len": safe_round(r["avg_unit_len"], 2),
                "avg_weighted_vote": safe_round(r["avg_wv"], 4),
                "churn_rate": safe_round(r["churn_rate"], 4),
                "refund_rate": safe_round(r["refund_rate"], 4),
            })

    _agg_and_collect(df, [], fixed_app="ALL", fixed_lang="ALL")
    _agg_and_collect(df, ["language"], fixed_app="ALL")
    _agg_and_collect(df, ["appid"], fixed_lang="ALL")
    rows.sort(key=lambda x: (x["appid"], x["language"], x["bucket_order"]))
    return rows


def compute_patch_timeline(df, patches_index):
    """计算表 4 patch_timeline_impact（周粒度波峰 + 滚动 8 周 Z-Score 异常变点 + 补丁节点标注）。"""
    wdf = df.withColumn(
        "stat_week",
        F.date_format(F.date_trunc("week", F.from_unixtime(F.col("timestamp_created"))), "yyyy-MM-dd")
    )
    weekly_rows = wdf.groupBy("appid", "language", "stat_week").agg(
        F.max("game_name").alias("game_name"),
        F.count("*").alias("cnt"),
        F.avg("y_vote").alias("pos_rate"),
    ).filter(F.col("cnt") >= 5).collect()

    series_map = {}
    for r in weekly_rows:
        key = (r["appid"], r["language"])
        series_map.setdefault(key, []).append({
            "appid": r["appid"],
            "game_name": r["game_name"] or r["appid"],
            "language": r["language"],
            "stat_week": r["stat_week"],
            "review_count": int(r["cnt"]),
            "pos_rate": float(r["pos_rate"]),
        })

    out_rows = []
    for (aid, lang), items in series_map.items():
        items.sort(key=lambda x: x["stat_week"])
        hist = []
        for it in items:
            z = None
            rmean = None
            is_anom = 0
            if len(hist) >= 4:
                win = hist[-8:]
                rmean = sum(win) / float(len(win))
                var = sum((v - rmean) ** 2 for v in win) / float(len(win))
                rstd = math.sqrt(var)
                if rstd > 1e-4:
                    z = (it["pos_rate"] - rmean) / rstd
                    if abs(z) > 3.0:
                        is_anom = 1
            pgid, ptitle = match_week_patch(patches_index, aid, it["stat_week"])
            out_rows.append({
                "appid": aid,
                "game_name": it["game_name"],
                "language": lang,
                "stat_week": it["stat_week"],
                "review_count": it["review_count"],
                "pos_rate": safe_round(it["pos_rate"], 4),
                "rolling_mean_pos": safe_round(rmean, 4),
                "rolling_zscore": safe_round(z, 3),
                "is_anomaly": is_anom,
                "patch_gid": pgid,
                "patch_title": ptitle,
            })
            hist.append(it["pos_rate"])

    out_rows.sort(key=lambda x: (x["appid"], x["language"], x["stat_week"]))
    return out_rows


def compute_purchase_and_dev(df):
    """计算表 8 purchase_and_dev_stats（购买渠道 / 特殊标签 / 官方回复与改评回暖率）。"""
    seg_df = df.withColumn(
        "purchase_channel",
        F.when(F.col("received_for_free"), F.lit("received_for_free"))
        .when(F.col("steam_purchase"), F.lit("steam_purchase"))
        .otherwise(F.lit("non_steam_key"))
    ).withColumn(
        "dev_resp_flag",
        F.when(F.col("has_dev_response"), F.lit("has_dev_response"))
        .otherwise(F.lit("no_dev_response"))
    )

    out_rows = []

    def _emit(sub_df, seg_type, col_name=None, fixed_val=None):
        # 全局汇总
        g_cols = [col_name] if col_name else []
        for r in sub_df.groupBy(*g_cols).agg(
            F.count("*").alias("cnt"),
            F.avg("y_vote").alias("pos_rate"),
            F.avg("hours_at_review").alias("avg_hours"),
            F.avg("review_unit_len").alias("avg_len"),
            F.avg(F.col("is_edited_after").cast("double")).alias("edit_rate"),
            F.avg(F.col("is_churned_after_review").cast("double")).alias("churn_rate"),
        ).collect():
            out_rows.append({
                "appid": "ALL",
                "segment_type": seg_type,
                "segment_value": fixed_val if fixed_val else r[col_name],
                "review_count": int(r["cnt"]),
                "pos_rate": safe_round(r["pos_rate"], 4),
                "avg_hours_at_review": safe_round(r["avg_hours"], 2),
                "avg_unit_len": safe_round(r["avg_len"], 2),
                "edit_after_review_rate": safe_round(r["edit_rate"], 4),
                "churn_rate": safe_round(r["churn_rate"], 4),
            })

        # 按 appid 分组
        a_cols = ["appid"] + ([col_name] if col_name else [])
        for r in sub_df.groupBy(*a_cols).agg(
            F.count("*").alias("cnt"),
            F.avg("y_vote").alias("pos_rate"),
            F.avg("hours_at_review").alias("avg_hours"),
            F.avg("review_unit_len").alias("avg_len"),
            F.avg(F.col("is_edited_after").cast("double")).alias("edit_rate"),
            F.avg(F.col("is_churned_after_review").cast("double")).alias("churn_rate"),
        ).collect():
            out_rows.append({
                "appid": r["appid"],
                "segment_type": seg_type,
                "segment_value": fixed_val if fixed_val else r[col_name],
                "review_count": int(r["cnt"]),
                "pos_rate": safe_round(r["pos_rate"], 4),
                "avg_hours_at_review": safe_round(r["avg_hours"], 2),
                "avg_unit_len": safe_round(r["avg_len"], 2),
                "edit_after_review_rate": safe_round(r["edit_rate"], 4),
                "churn_rate": safe_round(r["churn_rate"], 4),
            })

    _emit(seg_df, "purchase_channel", col_name="purchase_channel")
    _emit(seg_df, "dev_response", col_name="dev_resp_flag")
    _emit(seg_df.filter(F.col("written_during_early_access")), "special_flag", fixed_val="early_access")
    _emit(seg_df.filter(F.col("primarily_steam_deck")), "special_flag", fixed_val="steam_deck")
    _emit(seg_df.filter(F.col("refunded")), "special_flag", fixed_val="refunded")

    out_rows.sort(key=lambda x: (x["appid"], x["segment_type"], x["segment_value"]))
    return out_rows


def upsert_mysql(tables_dict, host, port, user, password, db_name):
    """通过 pymysql (utf8mb4) 批量幂等写入 MySQL，规避 Spark JDBC 驱动及 4 字节 Emoji 报错。"""
    import pymysql

    conn = pymysql.connect(
        host=host,
        port=port,
        user=user,
        password=password,
        database=db_name,
        charset="utf8mb4",
        autocommit=False,
    )
    try:
        with conn.cursor() as cur:
            for tbl_name, rows in tables_dict.items():
                if not rows:
                    continue
                cols = list(rows[0].keys())
                col_sql = ", ".join("`{0}`".format(c) for c in cols)
                ph_sql = ", ".join(["%s"] * len(cols))
                upd_sql = ", ".join("`{0}`=VALUES(`{0}`)".format(c) for c in cols)
                sql = "INSERT INTO `{0}` ({1}) VALUES ({2}) ON DUPLICATE KEY UPDATE {3}".format(
                    tbl_name, col_sql, ph_sql, upd_sql
                )
                payload = [tuple(r[c] for c in cols) for r in rows]
                for i in range(0, len(payload), 1000):
                    cur.executemany(sql, payload[i:i + 1000])
                conn.commit()
                print("[MySQL OK] {0}: upserted {1} rows".format(tbl_name, len(rows)))
    finally:
        conn.close()


def main():
    parser = argparse.ArgumentParser(description="Steam Reviews Stage 3 EDA 10-Tables Pipeline")
    parser.add_argument("--dwd-path", default="hdfs://master:9000/steam/dwd/reviews_clean")
    parser.add_argument("--patches-path", default="hdfs://master:9000/steam/ods/patches/dim_patches_all.jsonl")
    parser.add_argument("--ccu-path", default="hdfs://master:9000/steam/ods/ccu/dim_ccu_all.jsonl")
    parser.add_argument("--local-out-dir", default="/home/hadoop/steam_bigdata/output/eda_tables")
    parser.add_argument("--write-mysql", action="store_true")
    parser.add_argument("--mysql-host", default="127.0.0.1")
    parser.add_argument("--mysql-port", type=int, default=3306)
    parser.add_argument("--mysql-user", default="root")
    parser.add_argument("--mysql-password", default="")
    parser.add_argument("--mysql-db", default="steam_analytics")
    args = parser.parse_args()

    if not os.path.exists(args.local_out_dir):
        os.makedirs(args.local_out_dir)

    spark = (
        SparkSession.builder
        .appName("SteamReviews_EDA_10Tables")
        .config("spark.sql.shuffle.partitions", "24")
        .config("spark.sql.sources.partitionColumnTypeInference.enabled", "false")
        .getOrCreate()
    )
    spark.sparkContext.setLogLevel("WARN")

    dwd_raw = spark.read.parquet(args.dwd_path)
    ccu_map = load_ccu_map(spark, args.ccu_path)
    patches_index = load_patches_by_app(spark, args.patches_path)

    df, mu_0 = build_weighted_df(dwd_raw)
    df.cache()

    overview_rows, lang_rows = compute_game_and_lang_tables(df, mu_0, ccu_map)
    bucket_rows = compute_playtime_buckets(df)
    timeline_rows = compute_patch_timeline(df, patches_index)
    purchase_dev_rows = compute_purchase_and_dev(df)

    df.unpersist()

    tables = {
        "game_overview_debiased": overview_rows,
        "language_region_stats": lang_rows,
        "playtime_bucket_stats": bucket_rows,
        "patch_timeline_impact": timeline_rows,
        "purchase_and_dev_stats": purchase_dev_rows,
    }

    summary = {"mu_0": safe_round(mu_0, 4), "table_row_counts": {}}
    for tname, trows in tables.items():
        summary["table_row_counts"][tname] = len(trows)
        out_file = os.path.join(args.local_out_dir, "table_{0}.json".format(tname))
        with open(out_file, "w", encoding="utf-8") as f:
            json.dump(trows, f, ensure_ascii=False, indent=2)
        print("[JSON OK] {0} -> {1} rows".format(out_file, len(trows)))

    sum_file = os.path.join(args.local_out_dir, "eda_10tables_summary.json")
    with open(sum_file, "w", encoding="utf-8") as f:
        json.dump(summary, f, ensure_ascii=False, indent=2)

    if args.write_mysql:
        upsert_mysql(tables, args.mysql_host, args.mysql_port, args.mysql_user, args.mysql_password, args.mysql_db)

    spark.stop()


if __name__ == "__main__":
    main()
