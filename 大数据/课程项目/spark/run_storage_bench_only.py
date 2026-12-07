# -*- coding: utf-8 -*-
import json, sys
sys.path.insert(0, "/home/hadoop/steam_bigdata/spark")
from pyspark.sql import SparkSession
from spark_clean_qc import run_storage_benchmark

spark = (
    SparkSession.builder
    .appName("SteamReviews_Storage_Benchmark_Only")
    .config("spark.sql.parquet.compression.codec", "snappy")
    .getOrCreate()
)
spark.sparkContext.setLogLevel("WARN")

raw_path = "hdfs://master:9000/steam/ods/reviews/ods_reviews_all.jsonl"
part_path = "hdfs://master:9000/steam/dwd/reviews_clean"
nopart_path = "hdfs://master:9000/steam/dwd/reviews_clean_nopart"

# 从已写好的分区表生成一份无分区对照表
spark.read.parquet(part_path).coalesce(8).write.mode("overwrite").parquet(nopart_path)

# 执行三格式体积与查询耗时对比
bench = run_storage_benchmark(spark, raw_path, nopart_path, part_path)
out_file = "/home/hadoop/steam_bigdata/output/storage_benchmark.json"
with open(out_file, "w", encoding="utf-8") as f:
    json.dump(bench, f, ensure_ascii=False, indent=2)

print("=== STORAGE BENCHMARK SAVED TO:", out_file, "===")
print(json.dumps(bench, ensure_ascii=False, indent=2))
spark.stop()
