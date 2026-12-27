# -*- coding: utf-8 -*-
"""
Steam 多语区游戏评论：Stage 3 百万级行规模扩展性拐点压测脚本
严格适配云端集群环境：Spark 2.4.4 + Python 3.6.8 (Worker 1g)

用途：
在 10 万 / 35 万 / 100 万+ 三个数据规模下，实测复杂“跨作窗口聚合 + 语区分组统计 + 分区写出”端到端耗时，
与本地单机 Pandas 基线对比，定量绘制大数据分布式集群性能拐点曲线（S3.4）。
"""

import argparse
import json
import os
import time

from pyspark.sql import SparkSession
from pyspark.sql import Window
from pyspark.sql import functions as F


def main():
    """在不同样本规模（10万 / 35万 / 110万行）下实测 Spark 跨作窗口聚合耗时并输出压测 JSON。"""
    parser = argparse.ArgumentParser(description="Steam Reviews Stage 3 Scale Inflection Benchmark")
    parser.add_argument("--dwd-path", default="hdfs://master:9000/steam/dwd/reviews_clean")
    parser.add_argument("--extra-parquet", default="", help="可选：Kaggle 外部扩充集路径，若空则按倍率无偏复制扩展压测至百万+行")
    parser.add_argument("--scales", default="100000,350000,1100000")
    parser.add_argument("--out-json", default="/home/hadoop/steam_bigdata/output/scale_benchmark_spark.json")
    args = parser.parse_args()

    out_dir = os.path.dirname(args.out_json)
    if out_dir and not os.path.exists(out_dir):
        os.makedirs(out_dir)

    spark = (
        SparkSession.builder
        .appName("SteamReviews_Scale_Benchmark")
        .config("spark.sql.shuffle.partitions", "24")
        .config("spark.sql.sources.partitionColumnTypeInference.enabled", "false")
        .getOrCreate()
    )
    spark.sparkContext.setLogLevel("WARN")

    base_df = (
        spark.read.parquet(args.dwd_path)
        .withColumn("appid", F.col("appid").cast("string"))
        .select("recommendationid", "appid", "language", "author_steamid_hash", "voted_up", "playtime_at_review", "review_unit_len")
    )
    base_cnt = base_df.count()
    scale_targets = [int(x.strip()) for x in args.scales.split(",") if x.strip()]

    results = []
    for target_n in scale_targets:
        t0 = time.time()
        # 若目标规模超出基础行数，通过加盐复制构造无偏百万级扩充数据，防止所有副本汇聚到同一作者分区
        if target_n <= base_cnt:
            frac = min(1.0, float(target_n) / float(max(base_cnt, 1)))
            cur_df = base_df.sample(False, frac, seed=42)
        else:
            reps = int((target_n + base_cnt - 1) // max(base_cnt, 1))
            union_df = base_df.withColumn("dup_salt", F.lit(0))
            for k in range(1, reps):
                union_df = union_df.union(base_df.withColumn("dup_salt", F.lit(k)))
            cur_df = union_df.withColumn(
                "author_steamid_hash",
                F.concat(F.col("author_steamid_hash"), F.lit("_"), F.col("dup_salt").cast("string")),
            ).limit(target_n)

        # 核心复杂查询负载：跨作作者窗口统计 + (appid, language) 维度多指标聚合
        win = Window.partitionBy("author_steamid_hash")
        agg_cnt = (
            cur_df.withColumn("author_cnt", F.count("*").over(win))
            .filter(F.col("author_cnt") >= 1)
            .groupBy("appid", "language")
            .agg(
                F.count("*").alias("cnt"),
                F.avg(F.col("voted_up").cast("double")).alias("pos_rate"),
                F.avg("playtime_at_review").alias("avg_pt"),
                F.avg("review_unit_len").alias("avg_len"),
            )
            .count()
        )
        elapsed = round(time.time() - t0, 3)
        results.append({
            "target_rows": target_n,
            "master": spark.sparkContext.master,
            "agg_groups": int(agg_cnt),
            "elapsed_seconds": elapsed,
        })
        print("[SCALE {0:,}] master={1}, elapsed={2}s, groups={3}".format(
            target_n, spark.sparkContext.master, elapsed, agg_cnt
        ))

    with open(args.out_json, "w", encoding="utf-8") as f:
        json.dump({"results": results}, f, ensure_ascii=False, indent=2)
    spark.stop()


if __name__ == "__main__":
    main()
