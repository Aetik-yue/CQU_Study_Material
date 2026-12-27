# -*- coding: utf-8 -*-
"""
Steam 多语区游戏评论：Stage 4 历史差评轰炸事件流倍速回放器
严格适配 Python 3.6.8+（无第三方强依赖，支持 FileStream 目录分片投放 & Kafka Topic 双模式）

模式说明：
1. --mode filestream（弹性推荐，零额外中间件运维）：按真实 timestamp_created 顺序切分微批 JSONL 落盘至监控目录，供 Spark Structured Streaming 实时触发；
2. --mode kafka：推送消息至 Kafka Topic（需安装 kafka-python==2.0.2）。
"""

import argparse
import json
import os
import time


def stream_chronological_reviews(input_path, target_appids=None, min_ts=0, max_events=20000):
    """按评论真实发布时间（timestamp_created）升序读取历史事件，用于仿真实时流式回放。"""
    events = []
    with open(input_path, "r", encoding="utf-8") as f:
        for line in f:
            line = line.strip()
            if not line:
                continue
            r = json.loads(line)
            aid = str(r.get("appid") or "")
            if target_appids and aid not in target_appids:
                continue
            ts = int(r.get("timestamp_created") or 0)
            if ts <= min_ts:
                continue
            events.append({
                "recommendationid": str(r.get("recommendationid") or ""),
                "appid": aid,
                "game_name": r.get("game_name") or aid,
                "language": r.get("language") or "unknown",
                "voted_up": bool(r.get("voted_up", False)),
                "playtime_at_review": int(r.get("playtime_at_review") or r.get("playtime_forever") or 0),
                "post_review_playtime": int(r.get("post_review_playtime") or 0),
                "timestamp_created": ts,
                "review_text": (r.get("review_text") or "")[:300],
            })
    events.sort(key=lambda x: x["timestamp_created"])
    if max_events > 0 and len(events) > max_events:
        events = events[-max_events:]
    return events


def main():
    """解析回放参数并按微批写入 FileStream 监控目录（原子 rename 防半写）或推送至 Kafka Topic。"""
    parser = argparse.ArgumentParser(description="Steam Reviews Bombing Event Replay Producer")
    parser.add_argument("--input", default="data/merged/ods_reviews_all.jsonl")
    parser.add_argument("--mode", choices=["filestream", "kafka"], default="filestream")
    parser.add_argument("--out-dir", default="/home/hadoop/steam_bigdata/stream_input")
    parser.add_argument("--kafka-bootstrap", default="master:9092")
    parser.add_argument("--kafka-topic", default="steam_reviews_stream")
    parser.add_argument("--appids", default="553850,2246340,730,1172470,949230")
    parser.add_argument("--batch-size", type=int, default=400)
    parser.add_argument("--interval-sec", type=float, default=1.0)
    parser.add_argument("--max-events", type=int, default=12000)
    args = parser.parse_args()

    target_set = set(a.strip() for a in args.appids.split(",") if a.strip())
    events = stream_chronological_reviews(args.input, target_set, max_events=args.max_events)
    print("[REPLAY] Loaded {0} chronological events for appids={1}".format(len(events), sorted(list(target_set))))

    if args.mode == "filestream":
        if not os.path.exists(args.out_dir):
            os.makedirs(args.out_dir)
        batch_idx = 0
        for start in range(0, len(events), args.batch_size):
            batch = events[start:start + args.batch_size]
            batch_idx += 1
            # 先写临时隐藏文件再原子 rename，避免 Structured Streaming 读到未写完的半截 JSON 行
            tmp_path = os.path.join(args.out_dir, ".batch_{0:05d}.jsonl.tmp".format(batch_idx))
            final_path = os.path.join(args.out_dir, "batch_{0:05d}.jsonl".format(batch_idx))
            with open(tmp_path, "w", encoding="utf-8") as wf:
                for ev in batch:
                    wf.write(json.dumps(ev, ensure_ascii=False) + "\n")
            os.rename(tmp_path, final_path)
            print("[FILESTREAM] Emitted {0} ({1} events, last_ts={2})".format(
                os.path.basename(final_path), len(batch), batch[-1]["timestamp_created"]
            ))
            if args.interval_sec > 0:
                time.sleep(args.interval_sec)
    else:
        from kafka import KafkaProducer
        producer = KafkaProducer(
            bootstrap_servers=args.kafka_bootstrap.split(","),
            value_serializer=lambda v: json.dumps(v, ensure_ascii=False).encode("utf-8"),
        )
        for idx, ev in enumerate(events, 1):
            producer.send(args.kafka_topic, value=ev)
            if idx % args.batch_size == 0:
                producer.flush()
                print("[KAFKA] Sent {0}/{1} events".format(idx, len(events)))
                if args.interval_sec > 0:
                    time.sleep(args.interval_sec)
        producer.flush()
        producer.close()


if __name__ == "__main__":
    main()
