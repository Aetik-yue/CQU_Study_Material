-- ============================================================
-- GradeCloud 分布式微服务三库初始化脚本（Database-per-Service）
-- 执行：mysql -u root -proot < sql/init-databases.sql
-- ============================================================

CREATE DATABASE IF NOT EXISTS gradecloud_auth
  DEFAULT CHARACTER SET utf8mb4
  DEFAULT COLLATE utf8mb4_unicode_ci;

CREATE DATABASE IF NOT EXISTS gradecloud_academic
  DEFAULT CHARACTER SET utf8mb4
  DEFAULT COLLATE utf8mb4_unicode_ci;

CREATE DATABASE IF NOT EXISTS gradecloud_score
  DEFAULT CHARACTER SET utf8mb4
  DEFAULT COLLATE utf8mb4_unicode_ci;
