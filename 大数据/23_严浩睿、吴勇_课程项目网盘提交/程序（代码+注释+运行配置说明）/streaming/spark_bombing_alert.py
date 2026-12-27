# -*- coding: utf-8 -*-
"""
Steam 多语区游戏评论：Stage 4 Spark Structured Streaming 两级差评轰炸实时预警引擎
严格适配云端集群环境：Spark 2.4.4 + Python 3.6.8 (Worker 1g)

核心机制（对齐交接文档 4.2/4.3 与课件第 7 章）：
- 基于真实 Event Time（timestamp_created 转 Timestamp）+ Watermark ("2 hours") + 滑动窗口 ("6 hours", "1 hour")；
- 双层异常检测触发两级告警：
  1. ALARM_A_BOMBING（疑似差评轰炸）：窗口评论数 >= 12，差评率 >= 65%，且 <2h 短时长占比 >= 35%；
  2. ALARM_B_RETENTION_CRISIS（核心玩家留存危机）：窗口评论数 >= 10，差评率 >= 55%，且 30h+ 硬核差评 >= 5 条；
- 支持 FileStream 目录流（零 Kafka 依赖兜底）或 Kafka Topic 流读取，foreachBatch 幂等写 JSON 与 MySQL 表 10。
"""

import argparse
import json
import os

from pyspark.sql import SparkSession
from pyspark.sql import functions as F
from pyspark.sql import types as T


STREAM_SCHEMA = T.StructType([
    T.StructField("recommendationid", T.StringType(), True),
    T.StructField("appid", T.StringType(), True),
    T.StructField("game_name", T.StringType(), True),
    T.StructField("language", T.StringType(), True),
    T.StructField("voted_up", T.BooleanType(), True),
    T.StructField("playtime_at_review", T.IntegerType(), True),
    T.StructField("post_review_playtime", T.IntegerType(), True),
    T.StructField("timestamp_created", T.LongType(), True),
    T.StructField("review_text", T.StringType(), True),
])


def build_alert_rows(rows):
    """依据 6 小时滑动窗口聚合指标判定两级实时告警（Alarm A 短时刷屏轰炸 / Alarm B 硬核留存危机）。"""
    alerts = []
    for r in rows:
        vol = int(r["review_volume"])
        neg_cnt = int(r["neg_count"])
        short_neg = int(r["short_neg_count"])
        hc_neg = int(r["hardcore_neg_count"])
        neg_rate = float(neg_cnt) / max(vol, 1)
        short_ratio = float(short_neg) / max(neg_cnt, 1)

        level = None
        msg = None
        if vol >= 12 and neg_rate >= 0.65 and short_ratio >= 0.35:
            level = "ALARM_A_BOMBING"
            msg = "[轰炸告警] {0} 6h窗口暴增{1}评(差评{2:.1f}%, <2h短评占{3:.1f}%)".format(
                r["game_name"], vol, neg_rate * 100.0, short_ratio * 100.0
            )
        elif vol >= 10 and neg_rate >= 0.55 and hc_neg >= 5:
            level = "ALARM_B_RETENTION_CRISIS"
            msg = "[留存危机] {0} 6h内出现{1}条30h+硬核玩家差评(差评率{2:.1f}%)".format(
                r["game_name"], hc_neg, neg_rate * 100.0
            )

        if level is not None:
            alerts.append({
                "appid": str(r["appid"]),
                "game_name": r["game_name"] or str(r["appid"]),
                "language": "ALL",
                "window_start": str(r["window_start"]),
                "window_end": str(r["window_end"]),
                "alert_level": level,
                "review_volume": vol,
                "neg_rate": round(neg_rate, 4),
                "short_playtime_ratio": round(short_ratio, 4),
                "hardcore_neg_count": hc_neg,
                "alert_message": msg[:480],
            })
    return alerts


def append_alerts_mysql(alerts, host, port, user, password, db_name):
    """将当前微批触发的告警记录批量写入 MySQL realtime_bombing_alerts 表。"""
    import pymysql

    if not alerts:
        return
    conn = pymysql.connect(
        host=host, port=port, user=user, password=password,
        database=db_name, charset="utf8mb4", autocommit=True,
    )
    try:
        sql = (
            "INSERT INTO realtime_bombing_alerts "
            "(appid, game_name, language, window_start, window_end, alert_level, "
            "review_volume, neg_rate, short_playtime_ratio, hardcore_neg_count, alert_message) "
            "VALUES (%s,%s,%s,%s,%s,%s,%s,%s,%s,%s,%s)"
        )
        payload = [
            (
                a["appid"], a["game_name"], a["language"], a["window_start"], a["window_end"],
                a["alert_level"], a["review_volume"], a["neg_rate"],
                a["short_playtime_ratio"], a["hardcore_neg_count"], a["alert_message"],
            )
            for a in alerts
        ]
        with conn.cursor() as cur:
            cur.executemany(sql, payload)
    finally:
        conn.close()


def main():
    """启动 Spark Structured Streaming 实时预警作业（Event-Time + 2h Watermark + 6h/1h 滑动窗口）。"""
    parser = argparse.ArgumentParser(description="Steam Reviews Structured Streaming Bombing Alert")
    parser.add_argument("--source", choices=["filestream", "kafka"], default="filestream")
    parser.add_argument("--input-dir", default="/home/hadoop/steam_bigdata/stream_input")
    parser.add_argument("--kafka-bootstrap", default="master:9092")
    parser.add_argument("--kafka-topic", default="steam_reviews_stream")
    parser.add_argument("--checkpoint-dir", default="/home/hadoop/steam_bigdata/stream_ckpt")
    parser.add_argument("--out-json", default="/home/hadoop/steam_bigdata/output/streaming/realtime_alerts.jsonl")
    parser.add_argument("--write-mysql", action="store_true")
    parser.add_argument("--mysql-host", default="127.0.0.1")
    parser.add_argument("--mysql-port", type=int, default=3306)
    parser.add_argument("--mysql-user", default="root")
    parser.add_argument("--mysql-password", default="")
    parser.add_argument("--mysql-db", default="steam_analytics")
    args = parser.parse_args()

    out_dir = os.path.dirname(args.out_json)
    if out_dir and not os.path.exists(out_dir):
        os.makedirs(out_dir)

    spark = (
        SparkSession.builder
        .appName("SteamReviews_Bombing_Alert_Streaming")
        .config("spark.sql.shuffle.partitions", "8")
        .getOrCreate()
    )
    spark.sparkContext.setLogLevel("WARN")

    if args.source == "filestream":
        raw_stream = spark.readStream.schema(STREAM_SCHEMA).json(args.input_dir)
    else:
        kdf = (
            spark.readStream.format("kafka")
            .option("kafka.bootstrap.servers", args.kafka_bootstrap)
            .option("subscribe", args.kafka_topic)
            .option("startingOffsets", "earliest")
            .load()
        )
        raw_stream = kdf.select(F.from_json(F.col("value").cast("string"), STREAM_SCHEMA).alias("d")).select("d.*")

    # 将评论发布时间戳转为事件时间（Event Time），并设置 2 小时乱序容忍水位线（Watermark）
    events_df = (
        raw_stream.filter(F.col("appid").isNotNull() & (F.col("timestamp_created") > 0))
        .withColumn("event_time", F.from_unixtime(F.col("timestamp_created")).cast("timestamp"))
        .withWatermark("event_time", "2 hours")
    )

    # 按 6 小时窗口、1 小时滑动步长统计总评论量、差评数、<2h 短时长差评数与 30h+ 硬核差评数
    agg_stream = (
        events_df.groupBy(F.window(F.col("event_time"), "6 hours", "1 hour"), F.col("appid"))
        .agg(
            F.max("game_name").alias("game_name"),
            F.count("*").alias("review_volume"),
            F.sum(F.when(~F.col("voted_up"), 1).otherwise(0)).alias("neg_count"),
            F.sum(F.when((~F.col("voted_up")) & (F.col("playtime_at_review") < 120), 1).otherwise(0)).alias("short_neg_count"),
            F.sum(F.when((~F.col("voted_up")) & (F.col("playtime_at_review") >= 1800), 1).otherwise(0)).alias("hardcore_neg_count"),
        )
        .select(
            F.col("appid"),
            F.col("game_name"),
            F.date_format(F.col("window.start"), "yyyy-MM-dd HH:mm:ss").alias("window_start"),
            F.date_format(F.col("window.end"), "yyyy-MM-dd HH:mm:ss").alias("window_end"),
            F.col("review_volume"),
            F.col("neg_count"),
            F.col("short_neg_count"),
            F.col("hardcore_neg_count"),
        )
    )

    def _process_batch(batch_df, batch_id):
        rows = batch_df.collect()
        alerts = build_alert_rows(rows)
        if not alerts:
            return
        with open(args.out_json, "a", encoding="utf-8") as wf:
            for a in alerts:
                wf.write(json.dumps(a, ensure_ascii=False) + "\n")
        print("[BATCH {0}] Triggered {1} alerts! Sample: {2}".format(batch_id, len(alerts), alerts[0]["alert_message"]))
        if args.write_mysql:
            append_alerts_mysql(alerts, args.mysql_host, args.mysql_port, args.mysql_user, args.mysql_password, args.mysql_db)

    query = (
        agg_stream.writeStream
        .outputMode("update")
        .option("checkpointLocation", args.checkpoint_dir)
        .foreachBatch(_process_batch)
        .start()
    )
    query.awaitTermination()


if __name__ == "__main__":
    main()
