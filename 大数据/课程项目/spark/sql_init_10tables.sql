-- ============================================================================
-- Steam 多语区游戏评论大数据平台：MySQL 10 张业务分析表 DDL (utf8mb4)
-- 兼容 MySQL 5.7 / 8.0，由 PySpark + pymysql (Python 3.6.8) 批量幂等写入
-- ============================================================================

CREATE DATABASE IF NOT EXISTS steam_analytics
  DEFAULT CHARACTER SET utf8mb4
  DEFAULT COLLATE utf8mb4_unicode_ci;

USE steam_analytics;

-- 1. 游戏全维度口碑总览表（原始 vs 贝叶斯脱水 vs 跨语区均衡 vs Metacritic 媒体分）
CREATE TABLE IF NOT EXISTS game_overview_debiased (
  appid VARCHAR(32) NOT NULL,
  game_name VARCHAR(255) NOT NULL,
  game_group VARCHAR(64) NOT NULL,
  total_reviews INT NOT NULL,
  raw_pos_rate DECIMAL(6,4) NOT NULL,
  debiased_pos_rate DECIMAL(6,4) NOT NULL,
  balanced_cross_lang_pos_rate DECIMAL(6,4) NULL,
  metacritic_score INT NULL,
  gap_debiased_vs_raw DECIMAL(6,4) NOT NULL,
  gap_player_vs_mc DECIMAL(6,2) NULL,
  hardcore_neg_count INT NOT NULL DEFAULT 0,
  refunded_count INT NOT NULL DEFAULT 0,
  churn_rate DECIMAL(6,4) NOT NULL DEFAULT 0.0000,
  ccu_snapshot INT NULL,
  is_free TINYINT(1) NOT NULL DEFAULT 0,
  price_cny DECIMAL(10,2) NULL,
  game_genres VARCHAR(255) NULL,
  is_model_backfilled TINYINT(1) NOT NULL DEFAULT 0,
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (appid)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 2. 五语区评价分化统计表（含相对英文区好评分差值 Delta）
CREATE TABLE IF NOT EXISTS language_region_stats (
  appid VARCHAR(32) NOT NULL,
  game_name VARCHAR(255) NOT NULL,
  language VARCHAR(32) NOT NULL,
  review_count INT NOT NULL,
  raw_pos_rate DECIMAL(6,4) NOT NULL,
  debiased_pos_rate DECIMAL(6,4) NOT NULL,
  delta_vs_english DECIMAL(6,4) NULL,
  delta_debiased_vs_english DECIMAL(6,4) NULL,
  avg_hours_at_review DECIMAL(10,2) NOT NULL,
  p50_unit_len INT NOT NULL,
  hardcore_neg_ratio DECIMAL(6,4) NOT NULL,
  churn_rate DECIMAL(6,4) NOT NULL,
  PRIMARY KEY (appid, language)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 3. 游玩时长 6 分桶口碑与弃坑率表
CREATE TABLE IF NOT EXISTS playtime_bucket_stats (
  appid VARCHAR(32) NOT NULL,
  language VARCHAR(32) NOT NULL,
  playtime_bucket VARCHAR(32) NOT NULL,
  bucket_order TINYINT NOT NULL,
  review_count INT NOT NULL,
  pos_rate DECIMAL(6,4) NOT NULL,
  avg_unit_len DECIMAL(10,2) NOT NULL,
  avg_weighted_vote DECIMAL(8,4) NOT NULL,
  churn_rate DECIMAL(6,4) NOT NULL,
  refund_rate DECIMAL(6,4) NOT NULL,
  PRIMARY KEY (appid, language, playtime_bucket)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 4. 官方补丁时间轴口碑波峰与异常变点表（rolling Z-Score）
CREATE TABLE IF NOT EXISTS patch_timeline_impact (
  appid VARCHAR(32) NOT NULL,
  game_name VARCHAR(255) NOT NULL,
  language VARCHAR(32) NOT NULL,
  stat_week DATE NOT NULL,
  review_count INT NOT NULL,
  pos_rate DECIMAL(6,4) NOT NULL,
  rolling_mean_pos DECIMAL(6,4) NULL,
  rolling_zscore DECIMAL(8,3) NULL,
  is_anomaly TINYINT(1) NOT NULL DEFAULT 0,
  patch_gid VARCHAR(64) NULL,
  patch_title VARCHAR(500) NULL,
  PRIMARY KEY (appid, language, stat_week)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 5. 高时长差评 6 维 ABSA 痛点雷达表（Stage 4 本地 GPU BGE/HDBSCAN 回填）
CREATE TABLE IF NOT EXISTS aspect_painpoint_radar (
  appid VARCHAR(32) NOT NULL,
  language VARCHAR(32) NOT NULL,
  aspect_name VARCHAR(64) NOT NULL,
  mention_count INT NOT NULL,
  share_pct DECIMAL(6,2) NOT NULL,
  avg_severity DECIMAL(6,4) NOT NULL,
  PRIMARY KEY (appid, language, aspect_name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 6. 随版本/时间演进的 6 维痛点漂移时序表（Stage 4 回填）
CREATE TABLE IF NOT EXISTS aspect_painpoint_drift (
  appid VARCHAR(32) NOT NULL,
  period_ym VARCHAR(16) NOT NULL,
  aspect_name VARCHAR(64) NOT NULL,
  mention_count INT NOT NULL,
  share_pct DECIMAL(6,2) NOT NULL,
  PRIMARY KEY (appid, period_ym, aspect_name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 7. 痛点 × 弃坑率四象限优先级矩阵表（Stage 4 回填）
CREATE TABLE IF NOT EXISTS painpoint_churn_matrix (
  appid VARCHAR(32) NOT NULL,
  aspect_name VARCHAR(64) NOT NULL,
  hardcore_neg_count INT NOT NULL,
  mention_ratio DECIMAL(6,4) NOT NULL,
  churn_rate DECIMAL(6,4) NOT NULL,
  median_post_review_hours DECIMAL(10,2) NOT NULL,
  priority_score DECIMAL(8,4) NOT NULL,
  quadrant VARCHAR(64) NOT NULL,
  PRIMARY KEY (appid, aspect_name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 8. 购买渠道、特殊标签与官方回复安抚效果表
CREATE TABLE IF NOT EXISTS purchase_and_dev_stats (
  appid VARCHAR(32) NOT NULL,
  segment_type VARCHAR(32) NOT NULL,
  segment_value VARCHAR(64) NOT NULL,
  review_count INT NOT NULL,
  pos_rate DECIMAL(6,4) NOT NULL,
  avg_hours_at_review DECIMAL(10,2) NOT NULL,
  avg_unit_len DECIMAL(10,2) NOT NULL,
  edit_after_review_rate DECIMAL(6,4) NOT NULL,
  churn_rate DECIMAL(6,4) NOT NULL,
  PRIMARY KEY (appid, segment_type, segment_value)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 9. MinHashLSH 水军复读团伙与 RDD 二部图 PageRank 中心性表（Stage 3 spark_lsh_graph.py 回填）
CREATE TABLE IF NOT EXISTS spam_cluster_and_graph (
  record_type VARCHAR(32) NOT NULL,
  entity_id VARCHAR(128) NOT NULL,
  entity_label VARCHAR(255) NOT NULL,
  cluster_size INT NOT NULL DEFAULT 1,
  cross_game_count INT NOT NULL DEFAULT 1,
  score_value DECIMAL(12,6) NOT NULL,
  neg_ratio DECIMAL(6,4) NULL,
  sample_text TEXT NULL,
  meta_json TEXT NULL,
  PRIMARY KEY (record_type, entity_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 10. 准实时流式差评轰炸两级告警日志表（Stage 4 Structured Streaming 回填）
CREATE TABLE IF NOT EXISTS realtime_bombing_alerts (
  alert_id BIGINT NOT NULL AUTO_INCREMENT,
  appid VARCHAR(32) NOT NULL,
  game_name VARCHAR(255) NOT NULL,
  language VARCHAR(32) NOT NULL DEFAULT 'ALL',
  window_start DATETIME NOT NULL,
  window_end DATETIME NOT NULL,
  alert_level VARCHAR(64) NOT NULL,
  review_volume INT NOT NULL,
  neg_rate DECIMAL(6,4) NOT NULL,
  short_playtime_ratio DECIMAL(6,4) NOT NULL,
  hardcore_neg_count INT NOT NULL DEFAULT 0,
  alert_message VARCHAR(500) NOT NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (alert_id),
  KEY idx_appid_window (appid, window_end)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
