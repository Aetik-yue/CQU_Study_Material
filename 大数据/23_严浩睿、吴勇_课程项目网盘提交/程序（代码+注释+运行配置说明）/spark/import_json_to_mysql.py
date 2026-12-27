# -*- coding: utf-8 -*-
"""
将已跑好的 Stage 3 离线 JSON（S3.1 5 张表 + S3.2 第 9 表）一键幂等灌入 MySQL (utf8mb4)
适用场景：Spark 已跑完产出 JSON，后续配好 MySQL/MariaDB 后 1 秒补入库，无需重跑 Spark。
兼容 Python 3.6.8 + PyMySQL==1.0.2
"""

import argparse
import json
import os
import pymysql


TABLE_FILES = [
    ("game_overview_debiased", "eda_tables/table_game_overview_debiased.json"),
    ("language_region_stats", "eda_tables/table_language_region_stats.json"),
    ("playtime_bucket_stats", "eda_tables/table_playtime_bucket_stats.json"),
    ("patch_timeline_impact", "eda_tables/table_patch_timeline_impact.json"),
    ("purchase_and_dev_stats", "eda_tables/table_purchase_and_dev_stats.json"),
    ("spam_cluster_and_graph", "lsh_graph/table_spam_cluster_and_graph.json"),
]


def main():
    """批量读取 Stage 3 离线聚合 JSON 文件，以 ON DUPLICATE KEY UPDATE 幂等写入 MySQL 6 张基础表。"""
    parser = argparse.ArgumentParser(description="Import Stage 3 JSON tables into MySQL")
    parser.add_argument("--output-dir", default="/home/hadoop/steam_bigdata/output")
    parser.add_argument("--host", default="127.0.0.1")
    parser.add_argument("--port", type=int, default=3306)
    parser.add_argument("--user", default="root")
    parser.add_argument("--password", default="")
    parser.add_argument("--db", default="steam_analytics")
    args = parser.parse_args()

    conn = pymysql.connect(
        host=args.host,
        port=args.port,
        user=args.user,
        password=args.password,
        database=args.db,
        charset="utf8mb4",
        autocommit=False,
    )
    try:
        with conn.cursor() as cur:
            for tbl_name, rel_path in TABLE_FILES:
                fpath = os.path.join(args.output_dir, rel_path)
                if not os.path.exists(fpath):
                    print("[SKIP] Not found:", fpath)
                    continue
                with open(fpath, "r", encoding="utf-8") as f:
                    rows = json.load(f)
                if not rows:
                    print("[EMPTY]", tbl_name)
                    continue
                # 动态拼接幂等 Upsert SQL，按 1000 行分批提交防止单包过大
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

            print("\n=== MySQL Row Count Verification ===")
            for tbl_name, _ in TABLE_FILES:
                cur.execute("SELECT COUNT(*) FROM `{0}`".format(tbl_name))
                cnt = cur.fetchone()[0]
                print("  {0:28s}: {1}".format(tbl_name, cnt))
    finally:
        conn.close()


if __name__ == "__main__":
    main()
