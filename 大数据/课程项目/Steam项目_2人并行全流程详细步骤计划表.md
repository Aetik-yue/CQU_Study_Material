# 《Steam 游戏评论大数据平台》2 人并行全流程详细步骤计划表

> **定位分工**：[Steam游戏评论大数据项目方案_交接文档.md](file:///d:/QQ/大数据架构/RealProj/Steam游戏评论大数据项目方案_交接文档.md) 负责**技术规格、Schema 字典与避坑规范**；本计划表负责**从此时此刻（2026-11-25 21:00）起，精确到步骤、命令、负责人与交接点的打勾执行清单**。  
> **课程要求**：《大数据架构与技术》（指导教师：冯永） | 2 人并行 | **一答截止：2026-11-30（下周一，3 分钟）** | **二答（12 月中旬，3 分钟）+ 最终 Word 课程报告**

---

## 一、 实时进度看板与双端资源速查（基线：`2026-11-25 21:00`）

### 1. 已完成里程碑（✅ Baseline）
- [x] **云端集群底座**：华为云双节点（CentOS 8.2、Hadoop 2.8.5、Spark 2.4.4、实测 `Python 3.6.8`、`jieba 0.42.1`、`numpy 1.19.5`、Worker `1g`）已重装并实测全绿。
- [x] **接口实测与方案定稿**：完成 2026-10-22 Steam 新接口 `IUserReviewsService/GetAppReviews/v1/` 探测（确认 `filter=1/3` 整数枚举，捕获原生 `refunded` 与 `primarily_steam_deck` 字段），并更新交接文档 v2.0。
- [x] **双机零重叠采集脚本就绪**：已开发并烟雾测试通过 [crawl_pc_A.py](file:///d:/QQ/大数据架构/RealProj/scripts/crawl_pc_A.py)、[crawl_pc_B.py](file:///d:/QQ/大数据架构/RealProj/scripts/crawl_pc_B.py)（各 15 款零重叠、各含 4 款五语区重点对照、共享同一 SHA-256 盐值）与 [merge_shards.py](file:///d:/QQ/大数据架构/RealProj/scripts/merge_shards.py)。
- [x] **首轮数据与 Git 同步完成**：电脑 A 已抓取 15 款静态维表/补丁（1,105 条）/CCU、`sample_2000_multi_lang_A.jsonl` 与 25,786 条评论快照并推至 `Yong-W-learner` 分支（Commit `4358383`）；电脑 A 全量爬虫（PID `23692`）正在后台通宵运行。

### 2. 双端协作资源速查
- **GitHub 仓库**：https://github.com/Aetik-yue/bigdata （当前工作与数据分发分支：`Yong-W-learner`）
- **云端计算层**：华为云双节点 `master (121.36.41.238)` + `slave01`（`Python 3.6.8`，负责 HDFS 湖仓、PySpark 质控/10 表、`MinHashLSH`、PageRank、MLlib、流预警与 MySQL）
- **本地算力层**：NVIDIA GeForce RTX 4060 Laptop GPU（现代 Python + CUDA 12.4，负责 LightGBM/TextCNN/BiGRU/MacBERT 深度建模、BGE+HNSW 向量检索、6 维 ABSA 聚类与 RAG 副驾驶）

---

## 二、 全周期 6 阶段宏观进度总览

| 阶段 | 时间窗 | 目标节点 | 预估并行工时 | 优先级 | 核心交付物 |
| :--- | :--- | :--- | :---: | :---: | :--- |
| **阶段 0** | **11.25 今晚（21:00–23:00+挂机）** | 双机满速抓取 + HDFS 样本打通 | 1.5h 人工 + 挂机 | 🔴 一答保底 | 安全组放通、集群 4 张验收图、电脑 B 开爬、`spark_clean_qc.py` 在 2000 样例上跑通 |
| **阶段 1** | **11.26 全天** | 一答技术底座 100% 完工 | 3.5h | 🔴 一答保底 | 35 万~50 万全量 4 源入 HDFS、分区 DWD Parquet、六维质控表、存储/集群压测、100 条 4 分类盲标 Kappa（`>0.85`） |
| **阶段 2** | **11.27 – 11.29** | 11.30 第一次 3 分钟答辩冲刺 | 3.0h | 🔴 一答保底 | 6 页高密度一答 PPT + 700 字逐字稿 + 6 问 Q&A + 3 遍掐表合练（`2:45–2:55`） |
| **阶段 3** | **12.01 – 12.03（Sprint 1）** | 云端批处理 + 图算法 + 百万压测 | 4.5h | 🟠 二答核心 | MySQL 10 表、`MinHashLSH` 连通分量水军簇、RDD PageRank、MLlib 3 模型 5 组消融、百万行拐点压测 |
| **阶段 4** | **12.04 – 12.06（Sprint 2）** | 本地 GPU 深度/ABSA/HNSW + 流预警 | 5.0h | 🟡 冲高拉差 | RTX 4060 7 模型对标、6 维 ABSA 漂移与弃坑四象限、HNSW 参数压测、Kafka+Streaming 两级预警流 |
| **阶段 5** | **12.07 – 二答前（Sprint 3）** | 可视化平台 + 二答 + Word 报告 | 6.0h | 🔴 二答交付 | Flask+ECharts 三模块大屏（含 AI 制作人 RAG）、30s 录屏、7 页二答 PPT 合练、最终 Word 课程报告 |

---

## 三、 逐阶段颗粒度步骤计划表（可逐项打勾执行）

### 阶段 0：11.25 今晚（21:00 – 23:00 + 通宵挂机）—— 双机起跑 & 样本上云

| 步骤 | 状态 | 建议时间 | 负责人 | 具体操作与可执行命令 / 脚本 | 验收标准 & 关键交接点 |
| :--- | :---: | :--- | :---: | :--- | :--- |
| **`S0.1`** | 🔄 进行中 | 21:00 – 明早 | **A** | 保持电脑 A 后台进程 `python scripts/crawl_pc_A.py --workers 3 --scale 1.0` 通宵挂机（目标 20 万~23 万条），期间勿休眠断网。 | 翌晨 `ods_reviews_A.jsonl` 达 18 万~23 万+ 条，15 款游戏均完成。 |
| **`S0.2`** | [ ] | 21:05 – 21:30 (25m) | **B** | 登录华为云控制台，将 **`slave01` 对 `master (121.36.41.238/32)` 安全组入站规则由 `TCP:50010` 放宽为全部协议**；在双节点截齐 **4 张集群验收图**（`master`/`slave01` `jps`、HDFS `50070`、YARN `8088`、Spark `8080` WebUI）存入 `assets/cluster/`。 | 4 张截图清晰可见 Live Nodes=2、Workers=2；安全组全部协议互通测试无超时。 |
| **`S0.3`** | [ ] | 21:30 – 21:50 (20m) | **B** | 从 `Yong-W-learner` 分支拉取 `scripts/crawl_pc_B.py`、`data/raw_A/sample_2000_multi_lang_A.jsonl` 与 3 张 `dim_*_A.jsonl`；电脑 B 执行 `python crawl_pc_B.py --workers 3 --scale 1.0`（若需代理加 `--proxy http://127.0.0.1:端口`）通宵挂机。 | 电脑 B 日志正常打印 `[INIT] 连通性自检通过` 并持续刷新 `[REV-B]` 计数。 |
| **`S0.4`** | [ ] | 21:50 – 22:45 (55m) | **B** | 在 HDFS 建目录 `/steam/ods/{reviews,games,patches,ccu}/`，上传 `sample_2000_multi_lang_A.jsonl` 与 3 张维表；编写并按 **`Python 3.6.8`** 语法跑通 `spark/spark_clean_qc.py`（含 `weighted_vote_score` 显式 `cast`、ASCII 盲文检测打标、`review_unit_len`、`is_churned_after_review`、补丁范围 Join 与分区 Parquet 写出）。 | **★交接点 1**：双节点 `spark-submit` 在 2,000 条样本上零报错跑通，成功写出 `/steam/dwd/reviews_clean_sample/` 分区 Parquet 与初版 `qc_report.json`。 |

---

### 阶段 1：11.26 全天 —— 数据合体、湖仓压测与 4 分类盲标质控（一答技术底座 100% 完工）

| 步骤 | 状态 | 建议时间 | 负责人 | 具体操作与可执行命令 / 脚本 | 验收标准 & 关键交接点 |
| :--- | :---: | :--- | :---: | :--- | :--- |
| **`S1.1`** | [ ] | 09:00 – 09:40 (40m) | **A + B** | 核查双机抓取总量（合计目标 **35 万~50 万+ 条**）。B 将 `data/raw_B` 打包压缩通过局域网/网盘传给 A（**严禁把百 MB JSONL 推上 Git**）；A 运行：`python scripts/merge_shards.py --inputs data/raw_A data/raw_B --out-dir data/merged --sample-size 2000`。 | `merge_summary.json` 显示覆盖 30 款游戏、五语区比例达标（简中约 60%~65%），生成 4 份 `*_all.jsonl`。 |
| **`S1.2`** | [ ] | 09:40 – 10:30 (50m) | **A** | ① 截取 4 类典型脏数据样例图（ASCII 盲文画、退款短评、字符串 `weighted_vote_score`、中/英/日评分差异）存入 `assets/data_samples/`；<br>② 编写并执行 `scripts/make_blind_sample_4cls.py` 从 `ods_reviews_all.jsonl` 分层抽 **100 条**，导出无真值标签的 `blind_100_for_A.json` 与 `blind_100_for_B.json` 发给 B。 | `blind_100_for_A.json`、`blind_100_for_B.json`（各 100 条）与对照参考表 `blind_100_weak_ref.json` 生成完毕，覆盖高时长差评/好评/短评/噪声 4 类态。 |
| **`S1.3`** | [ ] | 10:00 – 11:40 (100m) | **B** | ① 将全量 4 源上传 HDFS `/steam/ods/`（大文件可通过网盘传至云机）；<br>② 双节点跑全量 `spark_clean_qc.py` 生成 `/steam/dwd/reviews_clean/`（按 `(appid, review_ym)` 分区 Snappy Parquet）与全量 `qc_report.json`；<br>③ 实测记录 **压测 1（Raw JSONL vs 无分区 Parquet vs 分区 Parquet 磁盘体积与聚合查询耗时）** 及 **压测 2 初版（Local vs 双节点全量清洗耗时）**。 | **★交接点 2**：输出六维质控前后对比表、Parquet 压缩比与耗时加速比数据、全量清洗后 Parquet 导出至本地一份供 A 建模。 |
| **`S1.4`** | [ ] | 14:00 – 14:50 (10~15m) | **A + B** | 两人使用 `python scripts/fast_label_4cls.py A/B`（免回车极速按键）背靠背独立完成 100 条 **4 分类盲标**（严格按交接文档 4.1 节口径：`0=玩梗/ASCII/刷屏`、`1=云玩家/浅尝宣泄`、`2=建设性好评`、`3=高时长真爱差评`）。 | A、B 两份盲标结果文件 `human_label` 非空率 100%。 |
| **`S1.5`** | [ ] | 14:50 – 15:20 (30m) | **A** | 编写并运行 `scripts/calc_kappa.py`，分别计算 **4 分类 Kappa** 与 **二分类映射（`{2,3}→1` vs `{0,1}→0`）Kappa**（目标 `> 0.85`），抽查分歧样本并记录裁决表作为一答质控亮点。 | **★交接点 3**：Kappa 报告 JSON 与盲标混淆矩阵截图保存至 `assets/qc/`，阶段 1 底座 100% 闭环！ |

---

### 阶段 2：11.27 – 11.29 —— 第一次 3 分钟答辩冲刺（11.30 死线）

| 步骤 | 状态 | 建议时间 | 负责人 | 具体操作与可执行命令 / 脚本 | 验收标准 & 关键交接点 |
| :--- | :---: | :--- | :---: | :--- | :--- |
| **`S2.1`** | [ ] | 11.27 全天 (1.5h) | **A + B** | 按下表分工并行制作 6 页一答 PPT（少废话、多截图、多对比表，**不讲概念定义**）：A 负责 P1–P3，B 负责 P4–P6，晚上合稿为 `docs/一答PPT_v1.pptx`。 | 6 页核心图文全部落位。 |
| **`S2.2`** | [ ] | 11.28 晚上 (0.5h) | **A + B** | 统一全套 PPT 配色、字号与表格三线风格；核对所有截图（`jps`、WebUI、脏数据、六维质控表、Parquet 压测表、Kappa）清晰可读无模糊。 | 定稿 `docs/一答PPT_final.pptx`。 |
| **`S2.3`** | [ ] | 11.29 全天 (1.0h) | **A + B** | ① 定稿 **680～720 字** 一答口播逐字稿；<br>② 整理 **6 个评委高频问答卡**（JSONL 防串行、五语区长度对齐、双重防泄露逻辑、为何采用云边协同、`MinHashLSH` 分布式必要性、11.30 一答到二答衔接）；<br>③ 两人掐表合练 **至少 3 遍**。 | **★交接点 4**：连续 3 遍脱稿/半脱稿演讲稳定控制在 **2 分 45 秒 ~ 2 分 55 秒**，11.30 一答 100% 就绪！ |

#### 📎 第一次 3 分钟答辩 6 页 PPT 逐页设计表

| 页号 | 口播控时 | 负责人 | 页面核心主题 | 必放硬核素材 / 证据 |
| :---: | :---: | :---: | :--- | :--- |
| **P1** | 0:00–0:25 (25s) | **A** | **痛点破题与立意** | 真实失真案例对比（云玩家/退款刷评/简中 vs 英文 $\Delta$ 好评率剪刀差/高时长真爱差评被淹没） |
| **P2** | 0:25–0:55 (30s) | **A** | **5 源异构数据与 30 款五语区 Schema** | 5 源 API 架构框（含 `refunded` / `primarily_steam_deck` / `last_played`）、五语区配比饼图、30 款选品矩阵 |
| **P3** | 0:55–1:30 (35s) | **A** | **PySpark 六维质控与 4 分类盲标 Kappa** | 原始脏数据对比图 + 六维质控前后量化对比表 + 100 条双人盲标 Kappa（`>0.85`）结果 |
| **P4** | 1:30–1:55 (25s) | **B** | **华为云双节点集群部署与验收** | 拓扑与环境表（Hadoop 2.8.5 / Spark 2.4.4 / Python 3.6.8）+ **4 张集群实测截图**（`jps`/HDFS/YARN/Spark） |
| **P5** | 1:55–2:25 (30s) | **B** | **ODS/DWD 分区 Parquet 湖仓与初版性能压测** | `Raw JSONL` vs `无分区 Parquet` vs `分区 Parquet` 磁盘压缩比与查询耗时表 + Local vs 双节点清洗耗时对比 |
| **P6** | 2:25–2:55 (30s) | **B** | **云边协同 Lambda 架构图与二阶段规划** | 完整端到端云边协同 Lambda 架构图 + 二答 5 大算法矩阵与分工里程碑 |

---

### 阶段 3：12.01 – 12.03（二答 Sprint 1）—— 云端 Spark 10 表 + 图挖掘 + MLlib 消融 + 百万级压测

| 步骤 | 状态 | 建议时间 | 负责人 | 具体操作与可执行命令 / 脚本 | 验收标准 & 关键交接点 |
| :--- | :---: | :--- | :---: | :--- | :--- |
| **`S3.1`** | [ ] | 12.01 (1.5h) | **B** | 在 MySQL 创建 `steam_analytics` 库（`utf8mb4` 10 张业务表 DDL）；编写并跑通 `spark/spark_eda_10tables.py`，通过 `pymysql` 写入离线 7 张基础统计表（含 `language_region_stats`、`playtime_bucket_stats`、`patch_timeline_impact`、`purchase_and_dev_stats`、`cross_lang_comparison` 等）并先写初版 `game_overview_debiased`。 | MySQL 7 张离线表数据完整入库，无 Emoji/日韩乱码报错，核对总数一致。 |
| **`S3.2`** | [ ] | 12.02 上午 (1.5h) | **B** | 编写并跑通 `spark/spark_lsh_graph.py`：<br>① 过滤 `<5` 字符短评及 `numNonzeros == 0` 向量后运行 `MinHashLSH(numHashTables=5)`（Jaccard `>=0.75`）+ 连通分量聚类水军复读簇；<br>② 用 PySpark RDD 手写幂迭代 PageRank/HITS 挖掘“作者—游戏”二部图意见领袖与跨作黑粉。 | 生成 `spam_cluster_and_graph` 表写入 MySQL，导出图谱节点/边 JSON 与水军惩罚因子 `beta_non_dup` 供模型与大屏使用。 |
| **`S3.3`** | [ ] | 12.02 下午 (1.5h) | **A** | 在云端双节点跑通 `spark/spark_mllib_train.py`（`CountVectorizer(2500)+IDF` + `ChiSqSelector(250)` 防 `1g` OOM）：训练 `LR` / `RF` / `GBT`，跑完 **5 组递进消融（`G1~G5`，含无时长 `G2`、无时长+无事后投票 `G3`、再剔除语区 `G4`、纯文本 `G5`）** 并导出 Top-10 正负关键词权重 JSON。 | 产出 `mllib_ablation_report.json` 与 Flask 轻量词表权重，定量证实加入 `language` 语区维度的增益。 |
| **`S3.4`** | [ ] | 12.03 (1.5h) | **A + B** | 下载 Kaggle 公开百万级 Steam 评测集（扩充至 **100 万~200 万行**）上传 `/steam/ods/scale_bench/`；在 **10 万 / 35 万 / 100 万+** 三档规模下实测 `Pandas 单机` vs `Spark Local` vs `华为云双节点 Cluster` 在清洗、窗口聚合与 `MinHashLSH` 上的耗时与内存拐点。 | **★交接点 5**：产出百万级扩展拐点压测折线图数据（证明大数据集群拐点优势），存入 `assets/perf/`。 |

---

### 阶段 4：12.04 – 12.06（二答 Sprint 2）—— 本地 GPU 深度/ABSA/HNSW + 流式差评轰炸预警

| 步骤 | 状态 | 建议时间 | 负责人 | 具体操作与可执行命令 / 脚本 | 验收标准 & 关键交接点 |
| :--- | :---: | :--- | :---: | :--- | :--- |
| **`S4.1`** | [ ] | 12.04 (2.0h) | **A** | 在本地 **RTX 4060** 跑通 `local_dl/train_7models_ablation.py`：在 4 分类盲标校准集 + 弱监督池上补齐 `LightGBM`、`TextCNN-TabFusion`、`BiGRU-Att-TabFusion` 与微调 `hfl/chinese-macbert-base` 多模态融合模型，汇总 **7 模型跨范式对标表 + ROC/混淆矩阵 + 5 组消融金标结果**；并执行**贝叶斯置信度加权脱水评分公式**回填更新 MySQL `game_overview_debiased`。 | 7 模型全部出分且无泄露 `G3` 组效果扎实；保存最优本地模型权重与推理接口供页面 2 调用。 |
| **`S4.2`** | [ ] | 12.05 (2.0h) | **A** | 在本地 **RTX 4060** 跑通 `local_dl/build_absa_hnsw.py`：<br>① 抽取 5 万~10 万条高时长差评 `BGE-small-zh-v1.5` 向量 → UMAP 降维 + HDBSCAN / K-Means++ 聚类（输出 SSE 肘部图与轮廓系数）→ 归因至 **6 大研发维度** 并产出 `aspect_painpoint_radar`、`aspect_painpoint_drift`、`painpoint_churn_matrix` 写入 MySQL；<br>② 构建 HNSW 索引并跑 **压测 3（Flat vs HNSW 不同 `M/efSearch` 的 Recall@10 与 P99 延迟，及 BM25 vs BGE vs RRF 混合检索对比）**。 | 向量索引、3 张 ABSA 痛点与弃坑表全部落库，HNSW 压测曲线入 `assets/perf/`。 |
| **`S4.3`** | [ ] | 12.06 (1.5h) | **B** | 搭建准实时流式预警链路：`streaming/replay_producer.py`（按真实 `timestamp_created` 倍速回放历史差评轰炸期评测入 Kafka）+ `streaming/spark_bombing_alert.py`（Spark Structured Streaming，基于 Event Time + Watermark + 滑动窗口），触发两级告警（差评轰炸 vs 核心玩家留存危机）写入 `realtime_bombing_alerts` 与 Redis。 | **★交接点 6**：回放过程中实时产生准确告警记录并落地 MySQL/Redis，保留告警触发运行截图。 |

---

### 阶段 5：12.07 – 二答前（二答 Sprint 3）—— 三模块大屏、AI 副驾驶、录屏、二答 PPT 与 Word 课程报告

| 步骤 | 状态 | 建议时间 | 负责人 | 具体操作与可执行命令 / 脚本 | 验收标准 & 关键交接点 |
| :--- | :---: | :--- | :---: | :--- | :--- |
| **`S5.1`** | [ ] | 12.07 (1.5h) | **B** | 编写 `web/app.py` Flask 后端（不挂 `SparkSession`）：提供 10 张 MySQL 表查询 API、`/api/predict`（加载导出权重+本地 GPU 推理+HNSW Top-3 召回）、`/api/rag_brief`（五要素 Prompt 拼接聚合指标 + HNSW Top-5 高时长差评调大模型生成制作人决策简报）；用 `curl`/脚本测通全部接口与兜底异常处理。 | 所有 API HTTP 200 且 `/api/predict` 单条推理延迟 `< 150ms`。 |
| **`S5.2`** | [ ] | 12.08 (2.0h) | **A** | 开发 `web/templates/` 三模块深色科技风前端：<br>① **页面 1 全景大屏**（三方剪刀差柱图、跨语区 $\Delta$ 矩阵、时长弃坑双轴折线、补丁事件波峰+实时告警滚动条、6 维雷达&漂移面积图、弃坑四象限散点、水军图谱）；<br>② **页面 2 在线诊断台**（含**“模拟新发实时评论：屏蔽时长与点赞”**演示开关、4 类概率仪表盘、关键词与语区归因条形图、Top-3 相似差评）；<br>③ **页面 3/侧边栏 AI 制作人 RAG 副驾驶**。 | 页面自适应无遮挡，图表联动与筛选下钻流畅。 |
| **`S5.3`** | [ ] | 12.09 上午 (1.0h) | **A + B** | 全链路联调（云端 MySQL + 本地推理/HNSW + 前端三页面）；录制 **30 秒高清保底操作演示视频**（覆盖大屏切换、一键防泄露实时鉴评、RAG 简报生成）并导出离线保底静态 HTML（防答辩断网）。 | 录屏清晰流畅，离线 HTML 可直接浏览器演示。 |
| **`S5.4`** | [ ] | 12.09 下午–12.10 (1.5h) | **A + B** | 制作 **7 页二答 PPT**（P1 全流程架构、P2 多表清洗与图/LSH 流程、P3 7 模型 5 组消融与百万级拐点压测、P4 ABSA 痛点漂移与 HNSW 压测、P5 全景大屏与实时告警展示、P6 在线四分类与 AI 副驾驶演示/录屏、P7 业务洞察与结论）；合稿 700 字逐字稿并掐表合练 **3 遍（2:45–2:55）**。 | 二答 PPT 与口播 100% 就绪。 |
| **`S5.5`** | [ ] | 二答前后收尾 | **A + B** | 分工撰写 **最终 Word 课程报告**：A 负责背景立意、多语区采集、7 模型与 ABSA/HNSW 算法及前端可视化章节；B 负责集群部署、ODS/DWD 湖仓、10 表 SQL、LSH/PageRank、流式预警、后端及全篇统稿排版、目录图表编号校验。 | **★交接点 7**：完成最终 Word 课程报告定稿、导出提交版 PDF/DOCX 并归档全套代码至 GitHub `main`！ |

---

## 四、 标准化项目目录结构约定（`RealProj/`）

```text
RealProj/
├── .gitignore
├── Steam游戏评论大数据项目方案_交接文档.md      # 技术规格、Schema 与 13 条避坑字典
├── Steam项目_2人并行全流程详细步骤计划表.md    # 本文档：分阶段可打勾作战计划表
├── scripts/                                    # 阶段 0~1：双机采集、合并与盲标质控
│   ├── crawl_pc_A.py                           # [已建成] 电脑 A 分片采集器
│   ├── crawl_pc_B.py                           # [已建成] 电脑 B 分片采集器
│   ├── merge_shards.py                         # [已建成] 双机去重合并与汇总脚本
│   ├── make_blind_sample_4cls.py               # [已建成] 100 条 4 分类分层抽样
│   ├── fast_label_4cls.py                      # [已建成] 免回车极速键盘盲标工具
│   └── calc_kappa.py                           # [已建成] Cohen's Kappa 质控脚本
├── spark/                                      # 阶段 0~3：云端 PySpark (严格 Python 3.6.8)
│   ├── spark_clean_qc.py                       # 六维质控 + 分区 Parquet + 存储压测
│   ├── spark_eda_10tables.py                   # 10 张核心指标聚合写 MySQL
│   ├── spark_lsh_graph.py                      # MinHashLSH 水军团伙 + RDD PageRank/HITS
│   └── spark_mllib_train.py                    # LR/RF/GBT 对比 + 5 组消融 + Top10 权重导出
├── local_dl/                                   # 阶段 4：本地 RTX 4060 深度建模与向量库
│   ├── train_7models_ablation.py               # LightGBM/TextCNN/BiGRU/MacBERT + 贝叶斯回填
│   └── build_absa_hnsw.py                      # BGE+UMAP+HDBSCAN 6 维归因 + HNSW 参数压测
├── streaming/                                  # 阶段 4：准实时差评轰炸预警流
│   ├── replay_producer.py                      # 历史事件倍速回放写 Kafka
│   └── spark_bombing_alert.py                  # Structured Streaming Watermark 两级告警
├── web/                                        # 阶段 5：Flask + ECharts 三模块演示平台
│   ├── app.py
│   ├── static/
│   └── templates/
├── data/                                       # 本地数据目录（大 JSONL/Parquet 严禁推 Git）
│   ├── raw_A/  raw_B/  merged/  snapshots/  blind_label/
└── assets/                                     # 随手归档的 PPT 与 Word 报告高频截图素材
    ├── cluster/  data_samples/  qc/  perf/  algo/  demo/
```

---

## 五、 答辩与 Word 报告《12 项必存证据截图打勾清单》（统一存 `assets/`）

- [ ] **1. `assets/cluster/`**：华为云双节点 `jps` 进程、HDFS `50070`、YARN `8088`、Spark `8080` 共 **4 张验收截图**（阶段 0）。
- [ ] **2. `assets/data_samples/`**：原始脏数据样例（ASCII 盲文字符画、退款评、跨语区差异案例）（阶段 1）。
- [ ] **3. `assets/qc/`**：PySpark 六维质控前后对比表 & 100 条 4 分类盲标 Cohen's Kappa 结果（阶段 1）。
- [ ] **4. `assets/perf/`**：`Raw JSONL` vs `无分区 Parquet` vs `分区 Parquet` 磁盘压缩比与扫描耗时表（阶段 1）。
- [ ] **5. `assets/perf/`**：10 万 / 35 万 / 100 万+ 百万级行下 `Pandas` vs `Spark Local` vs `双节点 Cluster` 耗时拐点曲线（阶段 3）。
- [ ] **6. `assets/algo/`**：7 模型跨范式对比表 + 5 组递进消融实验（`G1~G5`，重点展示无时长无投票 `G3` 与跨语区净增益 `G3 vs G4`）（阶段 3/4）。
- [ ] **7. `assets/algo/`**：`MinHashLSH` 检出的跨作刷屏水军模板簇截图 & 二部图 PageRank Top 节点（阶段 3）。
- [ ] **8. `assets/algo/`**：高时长差评 K-Means++ SSE 肘部图/轮廓系数 + 6 维 ABSA 痛点漂移图 & 弃坑率四象限表（阶段 4）。
- [ ] **9. `assets/perf/`**：HNSW 索引参数（`M`/`efSearch`）Recall@10 与 P99 延迟权衡曲线 + BM25 vs BGE vs RRF 对比表（阶段 4）。
- [ ] **10. `assets/demo/`**：Kafka + Structured Streaming 两级差评轰炸实时告警触发运行截图（阶段 4）。
- [ ] **11. `assets/demo/`**：ECharts 全景大屏、在线防泄露诊断台、AI 制作人 RAG 决策简报高清全屏截图（阶段 5）。
- [ ] **12. `assets/demo/`**：**30 秒高清系统演示录屏** + 离线静态保底 HTML（阶段 5）。

---

## 六、 双人并行防翻车铁律 & 弹性降级预案

1. **大文件严禁走 Git**：单机超过 50 MB 的 `ods_reviews_*.jsonl` 或百万级数据集全部通过**局域网/网盘直传**并由 `.gitignore` 屏蔽；Git 仅同步代码、文档、`2000` 条样本、小维表与关键指标报告。
2. **双端 Python 严格隔离**：所有丢上华为云集群 `spark/` 目录下的脚本，**严禁出现 `:=`、`dataclasses`、PyTorch 或 `chromadb`**，死守 `Python 3.6.8` 语法；所有重深度学习与向量索引全部留在本地 `RTX 4060` 的 `local_dl/` 目录执行。
3. **JSON 契约先行，前后端绝不干等**：阶段 5 一启动，B 先把 10 张 MySQL 表的接口 JSON 格式样例给 A，A 立即用 Mock JSON 同步写前端大屏，接口就绪后无缝切换。
4. **弹性降级预案（若二答前时间突遇挤压）**：
   * **绝对不可删减的底线**：HDFS 分区 Parquet 湖仓 + 10 张 MySQL 表核心统计 + Spark MLlib 消融 + LightGBM/TextCNN + 6 维痛点分析 + ECharts 大屏与在线诊断页。
   * **可弹性简化的高阶项**：若实时 Kafka 环境在双节点调度吃紧，可将 `streaming/` 降级为“基于 Spark Structured Streaming 文件流（监听目录增量投放 JSONL 批次）”实现同款 Event Time + Watermark 滑动窗口预警，逻辑与答辩效果完全一致且运维复杂度减半。
