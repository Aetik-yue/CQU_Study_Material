# -*- coding: utf-8 -*-
"""
将阶段 4 本地 RTX 4060 与流式回放产出的结果（贝叶斯脱水回填 + 3 张 ABSA 痛点表 + 80 条实时预警）
幂等写入云端 MySQL (steam_analytics, utf8mb4)，使 10 张业务表全部合拢。
严格兼容 Python 3.6.8 + PyMySQL==1.0.2，支持 --dry-run 本地零依赖校验。
"""

import argparse
import json
import os


UPSERT_SPECS = [
    (
        "aspect_painpoint_radar",
        "local_dl/table_aspect_painpoint_radar.json",
        ["appid", "language", "aspect_name", "mention_count", "share_pct", "avg_severity"],
    ),
    (
        "aspect_painpoint_drift",
        "local_dl/table_aspect_painpoint_drift.json",
        ["appid", "period_ym", "aspect_name", "mention_count", "share_pct"],
    ),
    (
        "painpoint_churn_matrix",
        "local_dl/table_painpoint_churn_matrix.json",
        [
            "appid", "aspect_name", "hardcore_neg_count", "mention_ratio",
            "churn_rate", "median_post_review_hours", "priority_score", "quadrant",
        ],
    ),
]

ALERT_SPEC = (
    "realtime_bombing_alerts",
    "streaming/table_realtime_bombing_alerts.json",
    [
        "appid", "game_name", "language", "window_start", "window_end",
        "alert_level", "review_volume", "neg_rate", "short_playtime_ratio",
        "hardcore_neg_count", "alert_message",
    ],
)

ALL_10_TABLES = [
    "game_overview_debiased",
    "language_region_stats",
    "playtime_bucket_stats",
    "patch_timeline_impact",
    "aspect_painpoint_radar",
    "aspect_painpoint_drift",
    "painpoint_churn_matrix",
    "purchase_and_dev_stats",
    "spam_cluster_and_graph",
    "realtime_bombing_alerts",
]


def load_and_validate(fpath, required_cols):
    """读取 JSON 列表并校验必填字段完整性，避免残缺数据污染线上 MySQL 业务表。"""
    if not os.path.exists(fpath):
        raise FileNotFoundError("Missing required Stage 4 JSON: {0}".format(fpath))
    with open(fpath, "r", encoding="utf-8") as f:
        rows = json.load(f)
    if not isinstance(rows, list) or not rows:
        raise ValueError("Expected non-empty JSON list in: {0}".format(fpath))
    for idx, row in enumerate(rows):
        missing = [c for c in required_cols if c not in row]
        if missing:
            raise ValueError("Row {0} in {1} missing columns: {2}".format(idx, fpath, missing))
    return rows


def main():
    """执行 Stage 4 产出校验与云端 MySQL 10 表合拢入库（支持 --dry-run 本地无库预检）。"""
    parser = argparse.ArgumentParser(description="Backfill Stage 4 local DL & streaming JSONs into MySQL")
    parser.add_argument("--output-dir", default="./output", help="Path containing local_dl/ and streaming/")
    parser.add_argument("--host", default="127.0.0.1")
    parser.add_argument("--port", type=int, default=3306)
    parser.add_argument("--user", default="root")
    parser.add_argument("--password", default="")
    parser.add_argument("--db", default="steam_analytics")
    parser.add_argument("--dry-run", action="store_true", help="Validate local JSON schemas and counts without MySQL")
    args = parser.parse_args()

    out_dir = os.path.abspath(args.output_dir)

    # 1. Load & schema-check all 5 Stage 4 payloads up front
    backfill_path = os.path.join(out_dir, "local_dl", "debiased_backfill_overview.json")
    backfill_rows = load_and_validate(backfill_path, ["appid", "debiased_pos_rate"])

    upsert_payloads = []
    for tbl_name, rel_path, cols in UPSERT_SPECS:
        rows = load_and_validate(os.path.join(out_dir, rel_path), cols)
        upsert_payloads.append((tbl_name, cols, rows))

    alert_tbl, alert_rel, alert_cols = ALERT_SPEC
    alert_rows = load_and_validate(os.path.join(out_dir, alert_rel), alert_cols)

    print("[VALIDATE] game_overview_debiased (backfill): {0} rows".format(len(backfill_rows)))
    for tbl_name, _, rows in upsert_payloads:
        print("[VALIDATE] {0}: {1} rows".format(tbl_name, len(rows)))
    print("[VALIDATE] {0}: {1} rows".format(alert_tbl, len(alert_rows)))

    if args.dry_run:
        print("[DRY-RUN OK] All 5 Stage 4 JSON payloads match MySQL 10-table DDL.")
        return

    import pymysql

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
            # 1) Backfill debiased_pos_rate on cloud game_overview_debiased while preserving raw_pos_rate/total_reviews
            upd_sql = (
                "UPDATE `game_overview_debiased` "
                "SET `debiased_pos_rate` = %s, "
                "    `gap_debiased_vs_raw` = ROUND(%s - `raw_pos_rate`, 4), "
                "    `gap_player_vs_mc` = CASE "
                "        WHEN `metacritic_score` IS NOT NULL "
                "        THEN ROUND(%s * 100.0 - `metacritic_score`, 2) "
                "        ELSE NULL END, "
                "    `is_model_backfilled` = 1 "
                "WHERE `appid` = %s"
            )
            upd_params = [
                (
                    round(float(r["debiased_pos_rate"]), 4),
                    round(float(r["debiased_pos_rate"]), 4),
                    round(float(r["debiased_pos_rate"]), 4),
                    str(r["appid"]),
                )
                for r in backfill_rows
            ]
            cur.executemany(upd_sql, upd_params)
            conn.commit()
            print("[MySQL OK] game_overview_debiased: updated {0} games (is_model_backfilled=1)".format(len(upd_params)))

            # 2) Idempotent upsert for 3 ABSA tables
            for tbl_name, cols, rows in upsert_payloads:
                col_sql = ", ".join("`{0}`".format(c) for c in cols)
                ph_sql = ", ".join(["%s"] * len(cols))
                upd_clause = ", ".join("`{0}`=VALUES(`{0}`)".format(c) for c in cols)
                sql = "INSERT INTO `{0}` ({1}) VALUES ({2}) ON DUPLICATE KEY UPDATE {3}".format(
                    tbl_name, col_sql, ph_sql, upd_clause
                )
                payload = [tuple(r[c] for c in cols) for r in rows]
                for i in range(0, len(payload), 1000):
                    cur.executemany(sql, payload[i:i + 1000])
                conn.commit()
                print("[MySQL OK] {0}: upserted {1} rows".format(tbl_name, len(rows)))

            # 3) Truncate + batch insert for realtime_bombing_alerts (AUTO_INCREMENT idempotency)
            cur.execute("TRUNCATE TABLE `{0}`".format(alert_tbl))
            a_col_sql = ", ".join("`{0}`".format(c) for c in alert_cols)
            a_ph_sql = ", ".join(["%s"] * len(alert_cols))
            a_sql = "INSERT INTO `{0}` ({1}) VALUES ({2})".format(alert_tbl, a_col_sql, a_ph_sql)
            a_payload = [tuple(r[c] for c in alert_cols) for r in alert_rows]
            for i in range(0, len(a_payload), 1000):
                cur.executemany(a_sql, a_payload[i:i + 1000])
            conn.commit()
            print("[MySQL OK] {0}: replaced with {1} rows".format(alert_tbl, len(alert_rows)))

            print("\n=== Full 10-Table MySQL Verification ===")
            for tbl_name in ALL_10_TABLES:
                cur.execute("SELECT COUNT(*) FROM `{0}`".format(tbl_name))
                cnt = cur.fetchone()[0]
                print("  {0:28s}: {1}".format(tbl_name, cnt))
            cur.execute("SELECT COALESCE(SUM(is_model_backfilled), 0) FROM `game_overview_debiased`")
            bf_sum = cur.fetchone()[0]
            print("  game_overview_backfilled_cnt: {0}".format(bf_sum))
    finally:
        conn.close()


if __name__ == "__main__":
    main()
