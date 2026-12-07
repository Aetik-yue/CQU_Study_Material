# Steam 评论大数据湖仓：存储压测 + Local vs 集群压测完整实测报告

> **测试时间**：2026-11-26  
> **测试环境**：华为云双节点（CentOS 8.2、Hadoop 2.8.5、Spark 2.4.4、Python 3.6.8）  
> **测试数据集**：`/steam/ods/reviews/ods_reviews_all.jsonl`（**371,097 条**五语区评论，Raw JSONL 体积 **384.20 MB**）+ `dim_games_all.jsonl`（30 款）+ `dim_patches_all.jsonl`（2,477 条）  
> **一致性校验**：Local 与集群模式产出六维质控统计指标 **100% 严格一致**（保留有效记录 **367,646 条**，保留率 **99.07%**，剔除无效行 **3,451 条**，ASCII/刷屏打标 **4,655 条**；三格式同款查询均精确返回 **5 个语区** 聚合结果）

---

## 一、压测 1：HDFS 存储格式与分区裁剪性能对比（ODS vs DWD）

**测试查询**：筛选 `appid == "1091500"`（赛博朋克 2077）且 `review_year >= "2024"`（`review_ym >= "2024-01"`），按五语区 `language` 分组统计评论数与好评率（`result_rows = 5`）。

| 存储格式 / 分层 | HDFS 路径 | 占用体积 (MB) | 体积占比 | 空间节省率 | 查询耗时 (s) | 查询加速比 |
| :--- | :--- | :---: | :---: | :---: | :---: | :---: |
| **Raw JSONL (ODS)** | `/steam/ods/reviews` | **384.20** | `100.00%` | — | **10.265** | `1.00x`（基准） |
| **无分区 Snappy Parquet** | `/steam/dwd/reviews_clean_nopart` | **130.11** | `33.87%` | **`66.13%`** | **2.211** | **`4.64x`** |
| **分区 Snappy Parquet `(appid, review_year)` (DWD)** | `/steam/dwd/reviews_clean` | **133.85** | `34.84%` | **`65.16%`** | **2.034** | **`5.05x`** |

### 核心原理解读（一答 P5 亮点）
1. **列式存储 + Snappy 压缩**：DWD Parquet 相比 Raw JSONL **节省 65.16% 存储空间**（压缩至原体积的 34.84%），且查询只读取 `appid / review_year / language / voted_up` 4 列（列裁剪），无需扫描占体积大头的长文本 `review_text`，耗时从 `10.265s` 骤降至 `2.211s`（提速 `4.64x`）。
2. **分区裁剪（Partition Pruning）**：按 `(appid, review_year)` 分区仅增加 `3.74 MB` 分区文件开销，却让 Spark 直接跳过其余 29 款游戏和 2024 年前的目录，查询进一步缩短至 **`2.034s`**（相对 Raw JSONL 提速 **`5.05x`**）；数据量扩至百万级后，分区裁剪优势会进一步放大。

---

## 二、压测 2：计算模式对比（Local 单机 vs 双节点集群全量 ETL）

**测试任务**：全量 371,097 条五语区评论读取、显式类型容错、六维质控统计、30 款游戏维表 Broadcast Join、2,477 条补丁二分查找关联、跨语区 `review_unit_len` 与弃坑/ASCII 衍生列计算，并写出分区 Snappy Parquet 至 HDFS。

| 运行模式 | Master 地址 | 资源配置 | 全量 ETL 端到端耗时 | 相对加速比 | 耗时降幅 |
| :--- | :--- | :--- | :---: | :---: | :---: |
| **Local 单机模式** | `local[1]` | `--driver-memory 2g`（1 核，在 `master` 执行） | **1406.93 秒**（23 分 27 秒） | `1.00x`（基准） | — |
| **双节点集群模式** | `spark://master:7077` | `--driver-memory 2g --executor-memory 1g --total-executor-cores 1` | **115.33 秒**（1 分 55 秒） | **`12.20x`** | **`-91.80%`** |

### 核心原理解读（Data Locality 实证）
- 同为 1 Core，集群模式比 Local 模式快 **`12.20x`**，直观验证了大数据架构的核心原理 **“移动计算，而非移动数据（Data Locality）”**：
  - 集群模式将计算 Task 调度到存有 HDFS 数据块的 `slave01` Executor **本地磁盘直接读写**，省去跨节点网络传输；
  - `local[1]` 强制在 `master` 执行，必须跨公网反复拉取 384.2 MB 原始数据并回写几十个分区 Parquet，网络 I/O 成为绝对瓶颈。

---

## 三、归档文件清单

- 完整存储压测 JSON：`output/storage_benchmark.json`
- 全量集群六维质控报告：`output/qc_report_full.json`
- Local 压测六维质控报告：`output/qc_report_bench_local.json`
- 2,000 条样例报告：`output/qc_report_sample.json`
- 云端压测脚本备份：`code/spark_clean_qc.py`
