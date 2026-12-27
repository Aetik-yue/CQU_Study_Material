# -*- coding: utf-8 -*-
"""
Steam 多语区游戏评论：PySpark 六维质控清洗、多源 Join 与 ODS/DWD 存储压测脚本
严格适配集群环境：Spark 2.4.4 + Hadoop 2.8.5 + Python 3.6.8 (Worker 1g)
"""

import argparse
import bisect
import json
import os
import subprocess
import time

from pyspark.sql import SparkSession
from pyspark.sql import Window
from pyspark.sql import functions as F
from pyspark.sql import types as T


VALID_LANGUAGES = [
    "schinese", "english", "japanese", "tchinese", "koreana",
    "russian", "german", "french", "spanish", "portuguese", "brazilian"
]


def safe_col_cast(df, col_name, target_type, default_val=None):
    """兼容 JSON Schema 推断差异（如全 null 列或 string 数字），安全转换类型。"""
    if col_name not in df.columns:
        c = F.lit(default_val).cast(target_type)
    else:
        c = F.col(col_name).cast(target_type)
    if default_val is not None:
        c = F.coalesce(c, F.lit(default_val).cast(target_type))
    return c


def hdfs_du_bytes(hdfs_path):
    """调用 hdfs dfs -du -s 获取 HDFS 目录/文件的真实物理字节数（不含副本倍率）。"""
    try:
        out = subprocess.check_output(
            ["hdfs", "dfs", "-du", "-s", hdfs_path],
            stderr=subprocess.STDOUT
        ).decode("utf-8", errors="ignore").strip()
        if not out:
            return None
        first_token = out.splitlines()[-1].split()[0]
        return int(first_token)
    except Exception:
        return None


def build_patch_lookup(spark, patches_path):
    """
    将 2,400 余条 dim_patches 收集为按 appid 排序的时间戳索引并广播。
    使用 bisect_right 在 O(log P) 内完成最近补丁匹配，彻底避免 1g Worker 上的范围 Join 数据膨胀与 OOM。
    """
    pdf = spark.read.json(patches_path).select(
        F.col("appid").cast("string").alias("appid"),
        F.col("gid").cast("string").alias("gid"),
        F.col("date").cast("long").alias("patch_date")
    ).filter(F.col("appid").isNotNull() & F.col("patch_date").isNotNull())

    patch_map = {}
    for row in pdf.collect():
        aid = row["appid"]
        patch_map.setdefault(aid, []).append((int(row["patch_date"]), row["gid"]))

    sorted_index = {}
    for aid, items in patch_map.items():
        items.sort(key=lambda x: x[0])
        sorted_index[aid] = (
            [x[0] for x in items],
            [x[1] for x in items]
        )
    return spark.sparkContext.broadcast(sorted_index)


def run_storage_benchmark(spark, raw_path, nopart_path, part_path):
    """
    压测 1：对比 Raw JSONL vs 无分区 Parquet vs 按 (appid, review_ym) 分区 Snappy Parquet
    在 HDFS 上的占用体积、压缩比及分区裁剪查询耗时。
    """
    bench = {"formats": {}}
    targets = [
        ("raw_jsonl", "json", raw_path),
        ("parquet_unpartitioned", "parquet", nopart_path),
        ("parquet_partitioned", "parquet", part_path)
    ]

    for name, fmt, path in targets:
        size_bytes = hdfs_du_bytes(path)
        t0 = time.time()
        if fmt == "json":
            qdf = spark.read.json(path).withColumn(
                "review_year",
                F.from_unixtime(F.col("timestamp_created").cast("long"), "yyyy")
            ).withColumn(
                "review_ym",
                F.from_unixtime(F.col("timestamp_created").cast("long"), "yyyy-MM")
            )
        else:
            qdf = spark.read.parquet(path)

        res = qdf.filter(
            (F.col("appid") == "1091500") &
            (F.col("review_year") >= "2024") &
            (F.col("review_ym") >= "2024-01")
        ).groupBy("language").agg(
            F.count("*").alias("cnt"),
            F.avg(F.col("voted_up").cast("double")).alias("pos_rate")
        ).collect()
        elapsed = round(time.time() - t0, 3)

        bench["formats"][name] = {
            "hdfs_path": path,
            "size_bytes": size_bytes,
            "size_mb": round(size_bytes / (1024.0 * 1024.0), 2) if size_bytes else None,
            "query_seconds": elapsed,
            "result_rows": len(res)
        }

    raw_b = bench["formats"]["raw_jsonl"]["size_bytes"]
    part_b = bench["formats"]["parquet_partitioned"]["size_bytes"]
    raw_t = bench["formats"]["raw_jsonl"]["query_seconds"]
    part_t = bench["formats"]["parquet_partitioned"]["query_seconds"]
    if raw_b and part_b:
        bench["compression_ratio_vs_raw"] = round(float(part_b) / float(raw_b), 4)
        bench["space_saving_pct"] = round((1.0 - float(part_b) / float(raw_b)) * 100.0, 2)
    if raw_t and part_t and part_t > 0:
        bench["query_speedup_partitioned_vs_raw"] = round(raw_t / part_t, 2)
    return bench


def main():
    parser = argparse.ArgumentParser(description="Steam Reviews Spark Clean & 6D QC")
    parser.add_argument("--mode", choices=["sample", "full", "bench_local"], default="sample")
    parser.add_argument("--reviews-path", default="")
    parser.add_argument("--games-path", default="hdfs://master:9000/steam/ods/games/dim_games_all.jsonl")
    parser.add_argument("--patches-path", default="hdfs://master:9000/steam/ods/patches/dim_patches_all.jsonl")
    parser.add_argument("--out-dwd", default="")
    parser.add_argument("--out-nopart", default="hdfs://master:9000/steam/dwd/reviews_clean_nopart")
    parser.add_argument("--local-out-dir", default="/home/hadoop/steam_bigdata/output")
    parser.add_argument("--partition-cols", default="appid,review_year", help="DWD 分区列，逗号分隔，默认 appid,review_year 防小文件过多")
    parser.add_argument("--run-bench", action="store_true", help="full 模式下同时写出无分区对照并跑存储压测")
    args = parser.parse_args()

    if not args.reviews_path:
        if args.mode == "sample":
            args.reviews_path = "hdfs://master:9000/steam/ods/reviews_sample/sample_2000_multi_lang_A.jsonl"
        else:
            args.reviews_path = "hdfs://master:9000/steam/ods/reviews/ods_reviews_all.jsonl"

    if not args.out_dwd:
        if args.mode == "sample":
            args.out_dwd = "hdfs://master:9000/steam/dwd/reviews_clean_sample"
        elif args.mode == "bench_local":
            args.out_dwd = "hdfs://master:9000/steam/dwd/reviews_clean_local_bench"
        else:
            args.out_dwd = "hdfs://master:9000/steam/dwd/reviews_clean"

    if not os.path.exists(args.local_out_dir):
        os.makedirs(args.local_out_dir)

    spark = (
        SparkSession.builder
        .appName("SteamReviews_6D_Clean_QC_{0}".format(args.mode))
        .config("spark.sql.parquet.compression.codec", "snappy")
        .config("spark.sql.shuffle.partitions", "24" if args.mode != "sample" else "8")
        .getOrCreate()
    )
    spark.sparkContext.setLogLevel("WARN")

    t_start = time.time()

    # 1. 读取 ODS 评论流并做显式类型容错
    raw_df = spark.read.json(args.reviews_path)
    df = raw_df.select(
        safe_col_cast(raw_df, "recommendationid", "string").alias("recommendationid"),
        safe_col_cast(raw_df, "appid", "string").alias("appid"),
        safe_col_cast(raw_df, "game_name", "string", "").alias("game_name"),
        safe_col_cast(raw_df, "game_group", "string", "").alias("game_group"),
        safe_col_cast(raw_df, "language", "string", "unknown").alias("language"),
        safe_col_cast(raw_df, "fetch_filter", "int", 0).alias("fetch_filter"),
        safe_col_cast(raw_df, "author_steamid_hash", "string", "").alias("author_steamid_hash"),
        safe_col_cast(raw_df, "author_num_games_owned", "int", -1).alias("author_num_games_owned"),
        safe_col_cast(raw_df, "author_num_reviews", "int", 0).alias("author_num_reviews"),
        safe_col_cast(raw_df, "author_last_played", "long", 0).alias("author_last_played"),
        safe_col_cast(raw_df, "playtime_forever", "int", 0).alias("playtime_forever"),
        safe_col_cast(raw_df, "playtime_at_review", "int").alias("playtime_at_review_raw"),
        safe_col_cast(raw_df, "playtime_last_two_weeks", "int", 0).alias("playtime_last_two_weeks"),
        safe_col_cast(raw_df, "post_review_playtime", "int").alias("post_review_playtime_raw"),
        safe_col_cast(raw_df, "voted_up", "boolean", False).alias("voted_up"),
        safe_col_cast(raw_df, "review_text", "string", "").alias("review_text"),
        safe_col_cast(raw_df, "timestamp_created", "long", 0).alias("timestamp_created"),
        safe_col_cast(raw_df, "timestamp_updated", "long", 0).alias("timestamp_updated"),
        safe_col_cast(raw_df, "timestamp_dev_responded", "long").alias("timestamp_dev_responded"),
        safe_col_cast(raw_df, "has_dev_response", "boolean", False).alias("has_dev_response"),
        safe_col_cast(raw_df, "developer_response", "string", "").alias("developer_response"),
        safe_col_cast(raw_df, "votes_up", "int", 0).alias("votes_up"),
        safe_col_cast(raw_df, "votes_funny", "int", 0).alias("votes_funny"),
        safe_col_cast(raw_df, "weighted_vote_score", "double", 0.0).alias("weighted_vote_score"),
        safe_col_cast(raw_df, "comment_count", "int", 0).alias("comment_count"),
        safe_col_cast(raw_df, "steam_purchase", "boolean", False).alias("steam_purchase"),
        safe_col_cast(raw_df, "received_for_free", "boolean", False).alias("received_for_free"),
        safe_col_cast(raw_df, "written_during_early_access", "boolean", False).alias("written_during_early_access"),
        safe_col_cast(raw_df, "primarily_steam_deck", "boolean", False).alias("primarily_steam_deck"),
        safe_col_cast(raw_df, "refunded", "boolean", False).alias("refunded"),
        safe_col_cast(raw_df, "collected_at", "long", 0).alias("collected_at")
    )
    df.cache()

    # 2. 六维质控 —— 维度 1：完整性（Raw 原始集统计）
    comp_row = df.agg(
        F.count("*").alias("raw_count"),
        F.sum(F.when(F.col("recommendationid").isNotNull() & (F.col("recommendationid") != ""), 1).otherwise(0)).alias("nn_recid"),
        F.sum(F.when(F.col("appid").isNotNull() & (F.col("appid") != ""), 1).otherwise(0)).alias("nn_appid"),
        F.sum(F.when(F.col("language") != "unknown", 1).otherwise(0)).alias("nn_lang"),
        F.sum(F.when(F.length(F.trim(F.col("review_text"))) > 0, 1).otherwise(0)).alias("nn_text"),
        F.sum(F.when(F.col("playtime_at_review_raw").isNotNull(), 1).otherwise(0)).alias("nn_playtime_at_review"),
        F.sum(F.when(F.col("timestamp_created") > 0, 1).otherwise(0)).alias("nn_ts_created"),
        F.sum(F.when(F.col("author_steamid_hash") != "", 1).otherwise(0)).alias("nn_author_hash")
    ).collect()[0]

    raw_count = int(comp_row["raw_count"])
    completeness = {
        "raw_count": raw_count,
        "recommendationid_rate": round(float(comp_row["nn_recid"]) / max(raw_count, 1), 6),
        "appid_rate": round(float(comp_row["nn_appid"]) / max(raw_count, 1), 6),
        "language_rate": round(float(comp_row["nn_lang"]) / max(raw_count, 1), 6),
        "review_text_non_empty_rate": round(float(comp_row["nn_text"]) / max(raw_count, 1), 6),
        "playtime_at_review_rate": round(float(comp_row["nn_playtime_at_review"]) / max(raw_count, 1), 6),
        "timestamp_created_rate": round(float(comp_row["nn_ts_created"]) / max(raw_count, 1), 6),
        "author_steamid_hash_rate": round(float(comp_row["nn_author_hash"]) / max(raw_count, 1), 6)
    }

    # 3. 维度 2：唯一性（按 recommendationid 全局去重）
    dedup_df = df.filter(
        F.col("recommendationid").isNotNull() & (F.col("recommendationid") != "") & F.col("appid").isNotNull()
    ).dropDuplicates(["recommendationid"])
    df.unpersist()
    dedup_df.cache()
    dedup_count = dedup_df.count()
    uniqueness = {
        "before_dedup": raw_count,
        "after_dedup": dedup_count,
        "duplicates_removed": raw_count - dedup_count,
        "duplicate_rate": round(float(raw_count - dedup_count) / max(raw_count, 1), 6)
    }

    # 4. 维度 3 & 4：一致性 + 有效性（ASCII 盲文字符画打标 & 语区规范化长度）
    braille_box_regex = u"[\u2800-\u28ff\u2500-\u257f]"
    punct_space_regex = u"[\\s\\p{P}\\p{S}\u2800-\u28ff\u2500-\u257f]+"

    # 若 playtime_at_review 为空则用 playtime_forever 兜底，但保留缺失标记
    work_df = dedup_df.withColumn(
        "playtime_at_review",
        F.coalesce(F.col("playtime_at_review_raw"), F.col("playtime_forever"), F.lit(0))
    ).withColumn(
        "ascii_symbol_cnt",
        F.length(F.col("review_text")) - F.length(F.regexp_replace(F.col("review_text"), braille_box_regex, ""))
    ).withColumn(
        "is_repeat_spam",
        F.col("review_text").rlike(r"(.)\1{9,}")
    ).withColumn(
        "is_ascii_art_or_spam",
        (F.col("ascii_symbol_cnt") >= 3) | F.col("is_repeat_spam")
    ).withColumn(
        "clean_review_text",
        F.trim(F.regexp_replace(F.regexp_replace(F.col("review_text"), braille_box_regex, " "), r"\s+", " "))
    ).withColumn(
        "effective_text_for_len",
        F.regexp_replace(F.col("clean_review_text"), punct_space_regex, "")
    ).withColumn(
        "review_unit_len",
        F.when(
            F.col("language").isin("schinese", "tchinese", "japanese", "koreana"),
            F.length(F.col("effective_text_for_len"))
        ).otherwise(
            F.when(F.length(F.trim(F.col("clean_review_text"))) == 0, F.lit(0))
             .otherwise(F.size(F.split(F.trim(F.col("clean_review_text")), r"\s+")))
        )
    )

    cons_val_row = work_df.agg(
        F.sum(F.when(F.col("playtime_at_review") > F.col("playtime_forever"), 1).otherwise(0)).alias("bad_pt_order"),
        F.sum(F.when((F.col("timestamp_updated") > 0) & (F.col("timestamp_updated") < F.col("timestamp_created")), 1).otherwise(0)).alias("bad_ts_order"),
        F.sum(F.when((F.col("author_last_played") > 0) & (F.col("author_last_played") < F.col("timestamp_created") - 86400), 1).otherwise(0)).alias("bad_last_played"),
        F.sum(F.when(~F.col("language").isin(VALID_LANGUAGES), 1).otherwise(0)).alias("bad_lang"),
        F.sum(F.when(F.col("is_ascii_art_or_spam"), 1).otherwise(0)).alias("ascii_spam_cnt"),
        F.sum(F.when((F.col("review_unit_len") <= 0) | (F.col("playtime_forever") < 0) | (F.col("timestamp_created") <= 0), 1).otherwise(0)).alias("invalid_drop_cnt")
    ).collect()[0]

    consistency = {
        "playtime_order_violation": int(cons_val_row["bad_pt_order"]),
        "timestamp_order_violation": int(cons_val_row["bad_ts_order"]),
        "last_played_violation": int(cons_val_row["bad_last_played"]),
        "unexpected_language_count": int(cons_val_row["bad_lang"])
    }

    # 仅剔除彻底空文本/非法时间戳/负时长；修复顺序异常但不误杀高时长老玩家
    clean_df = work_df.filter(
        (F.col("review_unit_len") > 0) &
        (F.col("playtime_forever") >= 0) &
        (F.col("playtime_at_review") >= 0) &
        (F.col("timestamp_created") > 0) &
        F.col("language").isin(VALID_LANGUAGES)
    ).withColumn(
        "playtime_forever_fixed",
        F.greatest(F.col("playtime_forever"), F.col("playtime_at_review"))
    ).drop("playtime_forever").withColumnRenamed("playtime_forever_fixed", "playtime_forever").withColumn(
        "post_review_playtime",
        F.greatest(F.col("playtime_forever") - F.col("playtime_at_review"), F.lit(0))
    ).withColumn(
        "is_churned_after_review",
        (F.col("post_review_playtime") <= 30) &
        (F.col("author_last_played") > 0) &
        (F.col("author_last_played") <= F.col("timestamp_created") + 7 * 86400)
    ).withColumn(
        "review_year",
        F.from_unixtime(F.col("timestamp_created"), "yyyy")
    ).withColumn(
        "review_ym",
        F.from_unixtime(F.col("timestamp_created"), "yyyy-MM")
    )

    dedup_df.unpersist()
    clean_df.cache()
    clean_count = clean_df.count()

    # 计算 P99 分位数异常标记列（只打标不删除，保护硬核高时长玩家）
    quantiles = clean_df.approxQuantile(["playtime_at_review", "review_unit_len"], [0.99], 0.01)
    pt_p99 = quantiles[0][0]
    len_p99 = quantiles[1][0]
    clean_df = clean_df.withColumn(
        "is_outlier_playtime_p99", F.col("playtime_at_review") > F.lit(pt_p99)
    ).withColumn(
        "is_outlier_len_p99", F.col("review_unit_len") > F.lit(len_p99)
    )

    # 5. 多源关联（dim_games 广播 Join + dim_patches bisect UDF + 跨作 Window 统计）
    games_raw = spark.read.json(args.games_path)
    games_df = games_raw.select(
        F.col("appid").cast("string").alias("appid"),
        F.col("is_free").cast("boolean").alias("game_is_free"),
        F.col("price_final_cny").cast("double").alias("game_price_cny"),
        F.col("discount_percent").cast("int").alias("game_discount_pct"),
        F.col("metacritic_score").cast("int").alias("metacritic_score"),
        F.col("dlc_count").cast("int").alias("game_dlc_count"),
        F.concat_ws(",", F.col("genres")).alias("game_genres")
    ).dropDuplicates(["appid"])

    bc_patches = build_patch_lookup(spark, args.patches_path)

    def find_nearest_patch(appid_val, ts_created):
        idx_map = bc_patches.value
        if not appid_val or ts_created is None or appid_val not in idx_map:
            return (None, -1)
        dates, gids = idx_map[appid_val]
        pos = bisect.bisect_right(dates, int(ts_created)) - 1
        if pos < 0:
            return (None, -1)
        days = int((int(ts_created) - dates[pos]) / 86400)
        return (gids[pos], days)

    patch_schema = T.StructType([
        T.StructField("nearest_patch_id", T.StringType(), True),
        T.StructField("days_since_last_patch", T.IntegerType(), True)
    ])
    nearest_patch_udf = F.udf(find_nearest_patch, patch_schema)

    author_win = Window.partitionBy("author_steamid_hash")
    dwd_df = clean_df.join(F.broadcast(games_df), on="appid", how="left").withColumn(
        "_patch_info", nearest_patch_udf(F.col("appid"), F.col("timestamp_created"))
    ).withColumn(
        "nearest_patch_id", F.col("_patch_info.nearest_patch_id")
    ).withColumn(
        "days_since_last_patch", F.col("_patch_info.days_since_last_patch")
    ).drop("_patch_info").withColumn(
        "author_cross_game_cnt",
        F.when(F.col("author_steamid_hash") != "", F.count("*").over(author_win)).otherwise(F.lit(1))
    ).withColumn(
        "author_cross_game_pos_rate",
        F.when(F.col("author_steamid_hash") != "", F.avg(F.col("voted_up").cast("double")).over(author_win)).otherwise(F.col("voted_up").cast("double"))
    ).withColumn(
        "author_cross_game_avg_hours",
        F.when(F.col("author_steamid_hash") != "", F.avg(F.col("playtime_at_review") / 60.0).over(author_win)).otherwise(F.col("playtime_at_review") / 60.0)
    )

    # 清理中间临时列，按 partition_cols 重分区再写出 DWD 分区 Parquet，避免 1g Worker 同时打开大量文件句柄 OOM
    dwd_df = dwd_df.drop(
        "playtime_at_review_raw", "post_review_playtime_raw",
        "ascii_symbol_cnt", "effective_text_for_len"
    )
    part_cols = [c.strip() for c in args.partition_cols.split(",") if c.strip()]
    dwd_df.repartition(*part_cols).write.mode("overwrite").partitionBy(*part_cols).parquet(args.out_dwd)

    # 6. 收集维度 4/5/6 汇总统计（直接从刚写好的 clean_df 和 out_dwd Parquet 读取，避免重复触发 Window shuffle）
    lang_rows = clean_df.groupBy("language").agg(
        F.count("*").alias("cnt"),
        F.avg(F.col("voted_up").cast("double")).alias("pos_rate"),
        F.avg("review_unit_len").alias("avg_unit_len"),
        F.expr("percentile_approx(review_unit_len, 0.5)").alias("p50_unit_len"),
        F.avg(F.col("playtime_at_review") / 60.0).alias("avg_hours_at_review")
    ).orderBy(F.desc("cnt")).collect()
    clean_df.unpersist()

    lang_stats = [
        {
            "language": r["language"],
            "count": int(r["cnt"]),
            "share_pct": round(float(r["cnt"]) * 100.0 / max(clean_count, 1), 2),
            "raw_pos_rate": round(float(r["pos_rate"]), 4),
            "avg_unit_len": round(float(r["avg_unit_len"]), 2),
            "p50_unit_len": int(r["p50_unit_len"]) if r["p50_unit_len"] is not None else 0,
            "avg_hours_at_review": round(float(r["avg_hours_at_review"]), 2)
        }
        for r in lang_rows
    ]

    dwd_saved = spark.read.parquet(args.out_dwd)
    cov_row = dwd_saved.agg(
        F.min(F.from_unixtime("timestamp_created", "yyyy-MM-dd")).alias("min_date"),
        F.max(F.from_unixtime("timestamp_created", "yyyy-MM-dd")).alias("max_date"),
        F.sum(F.when(F.col("game_genres").isNotNull(), 1).otherwise(0)).alias("matched_games"),
        F.sum(F.when((F.col("days_since_last_patch") >= 0) & (F.col("days_since_last_patch") <= 30), 1).otherwise(0)).alias("within_30d_patch"),
        F.sum(F.when(F.col("playtime_at_review") >= 1800, 1).otherwise(0)).alias("high_hour_cnt"),
        F.sum(F.when((F.col("playtime_at_review") >= 1800) & (~F.col("voted_up")), 1).otherwise(0)).alias("hardcore_neg_cnt"),
        F.sum(F.when((F.col("playtime_at_review") < 120) & (~F.col("voted_up")), 1).otherwise(0)).alias("under_2h_neg_cnt"),
        F.sum(F.when(F.col("refunded"), 1).otherwise(0)).alias("refunded_cnt"),
        F.sum(F.when(F.col("is_churned_after_review"), 1).otherwise(0)).alias("churned_cnt")
    ).collect()[0]

    total_etl_seconds = round(time.time() - t_start, 2)

    qc_report = {
        "mode": args.mode,
        "master": spark.sparkContext.master,
        "total_etl_seconds": total_etl_seconds,
        "dim1_completeness": completeness,
        "dim2_uniqueness": uniqueness,
        "dim3_consistency": consistency,
        "dim4_validity": {
            "clean_count": clean_count,
            "retention_rate": round(float(clean_count) / max(raw_count, 1), 4),
            "invalid_rows_dropped": int(cons_val_row["invalid_drop_cnt"]),
            "ascii_art_or_repeat_spam_flagged": int(cons_val_row["ascii_spam_cnt"]),
            "playtime_at_review_p99_minutes": round(float(pt_p99), 1),
            "review_unit_len_p99": round(float(len_p99), 1)
        },
        "dim5_accuracy_buckets_preview": {
            "hardcore_30h_plus_total": int(cov_row["high_hour_cnt"]),
            "hardcore_30h_plus_negative": int(cov_row["hardcore_neg_cnt"]),
            "under_2h_negative": int(cov_row["under_2h_neg_cnt"]),
            "refunded_reviews": int(cov_row["refunded_cnt"]),
            "churned_after_review": int(cov_row["churned_cnt"])
        },
        "dim6_timeliness_and_coverage": {
            "min_date": cov_row["min_date"],
            "max_date": cov_row["max_date"],
            "dim_games_matched_rows": int(cov_row["matched_games"]),
            "within_30d_after_patch_rows": int(cov_row["within_30d_patch"]),
            "within_30d_after_patch_rate": round(float(cov_row["within_30d_patch"]) / max(clean_count, 1), 4),
            "language_distribution": lang_stats
        }
    }

    if args.mode == "full" and args.run_bench:
        dwd_saved.coalesce(8).write.mode("overwrite").parquet(args.out_nopart)
        qc_report["storage_benchmark"] = run_storage_benchmark(
            spark, args.reviews_path, args.out_nopart, args.out_dwd
        )

    out_json = os.path.join(args.local_out_dir, "qc_report_{0}.json".format(args.mode))
    with open(out_json, "w", encoding="utf-8") as f:
        json.dump(qc_report, f, ensure_ascii=False, indent=2)

    print("=== QC REPORT SAVED TO: {0} ===".format(out_json))
    print(json.dumps(qc_report, ensure_ascii=False, indent=2))
    spark.stop()


if __name__ == "__main__":
    main()
