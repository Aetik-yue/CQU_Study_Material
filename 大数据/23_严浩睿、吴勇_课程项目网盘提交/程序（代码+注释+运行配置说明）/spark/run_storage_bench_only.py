# -*- coding: utf-8 -*-
"""
Steam 多语区游戏评论：HDFS ODS/DWD 三格式存储压测独立入口
对比 Raw JSONL、无分区 Snappy Parquet、按 (appid, review_year) 分区 Snappy Parquet 的体积与查询耗时。
"""
import json
import os
import sys

# 将同目录 spark/ 加入模块搜索路径，便于跨目录直接 spark-submit 调用
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from pyspark.sql import SparkSession
from spark_clean_qc import run_storage_benchmark

spark = (
    SparkSession.builder
    .appName("SteamReviews_Storage_Benchmark_Only")
    .config("spark.sql.parquet.compression.codec", "snappy")
    .getOrCreate()
)
spark.sparkContext.setLogLevel("WARN")

# HDFS 数据湖三层对照路径（可通过集群环境默认路径或手动修改覆盖）
raw_path = "hdfs://master:9000/steam/ods/reviews/ods_reviews_all.jsonl"
part_path = "hdfs://master:9000/steam/dwd/reviews_clean"
nopart_path = "hdfs://master:9000/steam/dwd/reviews_clean_nopart"

# 1. 从已落盘的分区 DWD 表生成一份无分区 Parquet 对照表
spark.read.parquet(part_path).coalesce(8).write.mode("overwrite").parquet(nopart_path)

# 2. 执行三格式 HDFS 物理体积与分区裁剪查询耗时压测
bench = run_storage_benchmark(spark, raw_path, nopart_path, part_path)
out_file = "/home/hadoop/steam_bigdata/output/storage_benchmark.json"
out_dir = os.path.dirname(out_file)
if out_dir and not os.path.exists(out_dir):
    os.makedirs(out_dir)
with open(out_file, "w", encoding="utf-8") as f:
    json.dump(bench, f, ensure_ascii=False, indent=2)

print("=== STORAGE BENCHMARK SAVED TO:", out_file, "===")
print(json.dumps(bench, ensure_ascii=False, indent=2))
spark.stop()
