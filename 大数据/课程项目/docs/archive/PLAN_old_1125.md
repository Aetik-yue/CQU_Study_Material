# 《Steam 游戏评论“高时长真爱差评提取与云玩家/刷评识别”大数据平台》详细执行 Plan（含实测约束）

> **编制日期**：2026-11-25 20:06  
> **一答截止**：2026-11-30（下周一，3 分钟答辩）  
> **编制原则**：本 Plan 所有环境参数、接口地址、字段名、硬件上限均基于工作区既有文档与 2026-11-25 实测结果；**所有尚未核验的项均明确标注为 `[待核验]`，禁止凭空假设。**

---

## 第 0 部分：硬性约束清单（必读，违反必踩坑）

### 0.1 集群硬件与网络约束（来自 [实验三_交接Prompt.md](file:///e:/严浩睿的珍藏学习资料/大数据/实验三_交接Prompt.md) 与 [实验三_KMeans_复现指南.md](file:///e:/严浩睿的珍藏学习资料/大数据/实验三_KMeans_复现指南.md) 实测记录）
| 约束项 | 实测真实值 | 对本项目的工程影响 |
| :--- | :--- | :--- |
| **节点与网络** | `master`：公网 `121.36.41.238` / 内网 `192.168.0.185`<br>`slave01`：公网 `120.46.86.255` / 内网 `192.168.0.19`<br>**两机内网完全隔离（No route to host）** | 跨节点通信必须通过主机名走公网 IP；`/etc/hosts` 规则为“本机写内网 IP，对方写公网 IP”，**不得擅自改内网直连**。 |
| **机器规格** | `slave01` 实测：**2 vCPU / 3 GB 内存 / 40 GB 磁盘（剩余 33 GB）** | 属于极轻量内存环境。不可直接拉满几 GB 的 Spark 内存，也不能在上面跑重型深度学习或大模型本地推理。 |
| **Spark Standalone 资源上限** | `spark-env.sh` 配置：`SPARK_WORKER_CORES=1`、`SPARK_WORKER_MEMORY=1g`，`slaves` 仅含 `slave01` | 提交任务时 `spark.executor.memory` **绝对不能超过 `1g`**（建议 `768m` 或 `1g`），`spark.driver.memory` 建议 `768m`～`1g`，否则任务会永久卡在 `WAITING` 或触发 OOM。 |
| **操作用户与 HDFS** | 必须用 **`hadoop`** 用户；`dfs.replication=1`，`fs.defaultFS=hdfs://master:9000` | 禁止用 `root` 启停 Hadoop/Spark；**绝对禁止**对已有集群随便执行 `hdfs namenode -format`。 |
| **系统与 Python 版本** | **CentOS Linux 8.2.2004**；**Python 3.6.8**（`master` 有 `python` 别名，`slave01` 只有 `python3`） | 集群代码必须兼容 **Python 3.6 语法**（不可用 3.8+ 特性如海象运算符 `:=`、内置泛型 `list[str]` 等，需用 `typing.List`）；`PYSPARK_PYTHON=python3`。 |
| **pip 与离线安装约束** | `master` 默认 `pip 9.0.3` 且外网 PyPI 极慢/易超时；`pip 9.0.3` 不认 `manylinux2014` 标签 | 集群缺包（如 `jieba`）需在 Windows 本机下载 `cp36` / 纯 Python wheel 后 `scp` 上传离线安装；**PySpark UDF 用到的库（如 `jieba`）必须同时装在 `master` 和 `slave01`**。 |
| **Windows SSH 命令行坑** | PowerShell 双引号会提前把 `$JAVA_HOME` 等变量展开为空 | 远程复杂命令必须写成 `.sh` 脚本文件，通过 `Get-Content -Raw script.sh | ssh ... 'bash -s'` 执行。 |

### 0.2 数据源接口实测约束（2026-11-25 20:04–20:05 本机实测验证）
| 验证项 | 实测结果 | 工程约束 |
| :--- | :--- | :--- |
| **旧版接口现状** | `https://store.steampowered.com/appreviews/{appid}?json=1` 返回 **302 重定向到首页 HTML** | **已失效！禁止使用旧版 `store.steampowered.com/appreviews` 地址。** |
| **新版可用接口** | `GET https://api.steampowered.com/IUserReviewsService/GetAppReviews/v1/` 实测 **HTTP 200 返回 JSON**（无需 API Key 可匿名访问） | 所有采集脚本必须请求 `api.steampowered.com/IUserReviewsService/GetAppReviews/v1/`。 |
| **中文筛选参数坑** | 直接传 query 参数 `language=schinese` 会被忽略（返回 `english`）；必须使用 `input_json` 传数组：`"languages": ["schinese"]` | 采集请求必须构造：`params={"input_json": json.dumps({"appid": ..., "filter": ..., "languages": ["schinese"], "num_per_page": 100, "cursor": ...})}`，并做二次校验 `item["language"] == "schinese"`。 |
| **单游戏拉取窗口上限** | 实测 `appid=2358720`：`filter="recent"` 仅返回 `total_matching=1632`；`filter="all", day_range=365` 返回 `total_matching=15699`（而总评数 `total_reviews=762707`） | 单靠 1 个游戏拿不到几十万条；要凑足 **20 万+ 条**，需精选 **20~30 款高热/高争议游戏**，分别拉取 `filter="all"`（拆 `review_type="positive"` 与 `"negative"` 两次拉取以突破单窗配额）+ `filter="recent"` + `filter="updated"`，按 `recommendationid` 全局去重；若需百万级压测则需叠加公开历史数据集。 |
| **真实返回字段（无 guesses）** | `response.reviews[]` 实测字段：`recommendationid`, `author`, `language`, `review`, `timestamp_created`, `timestamp_updated`, `voted_up`, `votes_up`, `votes_funny`, `weighted_vote_score`, `comment_count`, `steam_purchase`, `received_for_free`, `written_during_early_access`, `primarily_steam_deck`, `refunded`（部分含 `hardware`）。<br>`author` 实测字段：`steamid`, `num_reviews`, `playtime_forever`, `playtime_last_two_weeks`, `playtime_at_review`, `last_played`。 | **重要纠偏**：新接口 `author` **不包含 `num_games_owned`（库存游戏数）**！任何特征工程、质控规则、表结构严禁引用不存在的 `num_games_owned` 字段；但新接口直接提供 **`refunded`（是否已退款）** 布尔字段，是抓“退款短评/云玩家”的极强真值信号。 |

### 0.3 本地开发环境现状（2026-11-25 实测）
* Windows 本机：`Python 3.11.7`，已装 `requests 2.33.0`、`scikit-learn 1.9.0`、`pandas 3.0.5`、`numpy 2.4.3`；**未安装** `jieba`、`flask`、`pymysql`。
* 因此，**爬虫采集、200 条盲标、本地辅助脚本可直接在本机 Python 3.11 跑通**（无需先折腾集群依赖）；缺失的 `jieba` / `flask` / `pymysql` 按需在本地或运行机安装。

### 0.4 课程与答辩规范约束（来自 [《大数据架构与技术》课程报告模板.docx](file:///e:/严浩睿的珍藏学习资料/大数据/《大数据架构与技术》课程报告模板.docx) 与往届参考 PPT）
* **真实性铁律**：所有终端输出、Hadoop/Spark WebUI、运行耗时截图必须为**真实执行截屏**，严禁伪造或模拟渲染输出。
* **一答（11.30，3 分钟）重点**：① 团队分工；② 集群环境与工具（Hadoop 2.8.5 + Spark 2.4.4 真实进程与 WebUI）；③ 数据集来源、规模、业务痛点与六维质控/盲标一致性；④ 清洗跑通实证与二阶段架构规划。
* **二答重点**：可视化分析指标（MySQL）、Spark MLlib 训练/消融与 4040 SparkUI 实证、Web 应用在线演示（独立 Web 服务读取离线导出的轻量模型/MySQL 数据，**不在 Web 请求里启动 SparkSession**）、课程总结。

---

## 第 1 部分：前置环境核查清单（执行 Phase 1 前必做，`[待核验]` 项）

在写任何业务脚本之前，同学 B 需先用 15 分钟核验以下 5 项未知状态（依据实际输出决定后续动作）：

1. **`[待核验]` 华为云双节点开机与公网 IP 状态**：
   - 在本地 PowerShell 测试 SSH 连接 `master`（`121.36.41.238`）与 `slave01`（`120.46.86.255`），确认两机均已开机且 `/etc/hosts` 正确解析（尤其检查 `实验三_交接Prompt.md` 提到的 `slave01` hosts 注释空格问题）。
2. **`[待核验]` HDFS / YARN / Spark 集群启停状态**：
   - 以 `hadoop` 用户登录 `master` 启动集群，验收 `master` 4 进程（`NameNode`、`SecondaryNameNode`、`ResourceManager`、`Master`）和 `slave01` 3 进程（`DataNode`、`NodeManager`、`Worker`），并确认浏览器能打开 `50070`、`8080`、`8088`、`8081` WebUI。
3. **`[待核验]` 集群 Python 3.6.8 依赖包现状**：
   - 在 `master` 与 `slave01` 上检查 `python3 -c "import jieba, pymysql, flask, sklearn"` 哪些已装、哪些缺失（已知 `slave01` 装过 `matplotlib==3.3.4`）。
4. **`[待核验]` MySQL / MariaDB 安装位置与账号**：
   - 核查 `master` 上是否已安装 MySQL/MariaDB，还是由同学 B 在本地 Windows 安装 MySQL（阶段三才需要，一答前先确认即可）。
5. **`[待核验]` 采集速率与翻页稳定性**：
   - 先用 2 个游戏实测翻页 20 页（2,000 条），确认是否触发 Steam `429 Too Many Requests` 以及最佳请求间隔（如 `0.8s~1.5s`）。

---

## 第 2 部分：数据架构与标准化 Schema 设计

### 2.1 存储格式规范
* **原始层（HDFS `/user/hadoop/steam/raw/`）**：按游戏/批次存放 **JSON Lines（`.jsonl`）**，禁止使用 CSV（防止 `review` 字段内换行符、英文逗号、引号破坏列对齐）。
* **清洗层（HDFS `/user/hadoop/steam/clean_parquet/`）**：PySpark 清洗与衍生字段计算后落盘为 **Parquet**（列式压缩，阶段三 Spark SQL 与 MLlib 秒级读取，省内存）。

### 2.2 落盘字段标准（100% 对齐 `IUserReviewsService/GetAppReviews/v1/` 实测结构）
每行一条扁平化脱敏 JSON：
* **基础标识**：`recommendationid` (string, 主键)、`appid` (string)、`game_name` (string)、`game_category` (string, 自建标签：大作争议/独立神作/长线网游)
* **脱敏作者**：`author_steamid_hash` (string, `sha256(steamid)`，不存明文 SteamID)、`author_num_reviews` (int)
* **时长维度（分钟）**：`playtime_forever` (int)、`playtime_at_review` (int)、`playtime_last_two_weeks` (int)、`post_review_playtime` (int 衍生：`max(0, playtime_forever - playtime_at_review)`)
* **评价与交互**：`voted_up` (bool)、`review_text` (string)、`review_len` (int 衍生)、`timestamp_created` (long)、`timestamp_updated` (long)、`votes_up` (int)、`votes_funny` (int)、`weighted_vote_score` (float)、`comment_count` (int)
* **购买与状态标识**：`steam_purchase` (bool)、`received_for_free` (bool)、`written_during_early_access` (bool)、`primarily_steam_deck` (bool)、`refunded` (bool)

---

## 第 3 部分：分阶段执行计划（11.25 – 二答结束）

### 阶段一：环境核查、数据采集与 HDFS/Spark 底座（11.25 今晚 – 11.26）
> **目标**：11.26 晚前完成全部技术底座与截图，为 11.30 一答留足 3 天打磨期。

| 任务编号 | 负责 | 具体动作与交付物 | 关键约束 / 验收标准 |
| :--- | :---: | :--- | :--- |
| **T1.1 集群体检与截图** | **B** | 核验第 1 部分 5 个待核验项；启动 Hadoop+Spark；截齐 **4 张集群验收图**（`jps`、HDFS `50070`、Spark `8080`、YARN `8088`）；准备双机 `jieba` 离线 wheel 安装（若缺失）。 | 必须以 `hadoop` 用户启动；截真实浏览器/终端图，存入 `assets/`。 |
| **T1.2 选品与采集脚本** | **A** | 确定 **20~25 款 Steam 游戏 AppID 清单**（涵盖争议大作/好评独立/长线联机）；编写 `crawl_steam_reviews.py`（调用 `IUserReviewsService/GetAppReviews/v1/` + `input_json` 中文过滤 + SHA-256 脱敏 + 断点续爬）。 | **先爬 2,000 条样例（`sample_2000.jsonl`）立即发 B 调试**，主脚本后台慢爬冲 **20 万+ 条去重中文评测**。 |
| **T1.3 PySpark 清洗与六维质控** | **B** | 编写 `spark_clean_qc.py`（Python 3.6 兼容）：<br>1. `recommendationid` 全局去重；<br>2. 过滤空文本、纯符号/纯刷屏字符、`language != 'schinese'`；<br>3. 逻辑一致性校验（`playtime_at_review <= playtime_forever`、`timestamp_updated >= timestamp_created`）；<br>4. 输出**六维质控对比表**（完整性/唯一性/一致性/有效性/准确性口径/时效性）；<br>5. 清洗结果存为 HDFS Parquet；<br>6. 同脚本跑一次 `--master local[2]` vs `--master spark://master:7077`（`executor-memory 768m`）记录耗时。 | 若在集群内做 `jieba` 分词，`jieba` 必须已在 `slave01` 安装；否则清洗脚本只做结构化质控与基础长度/正则过滤，分词放阶段三前或用已验证可用的 `jieba` UDF（避免阶段一卡死在 `slave01` 导包）。 |
| **T1.4 200 条人工盲标与 Kappa** | **A+B** | 从清洗后的 Parquet/JSONL 中**分层抽样 200 条**（隐藏 `playtime`、`voted_up`、`refunded`、`votes_up` 等数值标签，**只留游戏名与评论正文**），A/B 两人独立盲标：`1 = 高含金量有效评测`、`0 = 云玩家/情绪宣泄/无意义水评`、`2 = 不确定`。计算 **Cohen's Kappa（目标 > 0.85）** 与分歧仲裁。 | 这 200 条盲标金标集用于验证课程要求的“质控准确性”维度，**不得泄露时长与点赞数给标注人**。 |

---

### 阶段二：第一次 3 分钟答辩冲刺（11.27 – 11.29，一答时间：11.30）
| 任务 | 负责 | 内容规划 | 验收标准 |
| :--- | :---: | :--- | :--- |
| **T2.1 一答 PPT P1–P3** | **A** | P1：项目分工与选题痛点（好评/差评轰炸失真 vs 高时长真爱差评被淹没）；P2：Steam 新版 WebAPI 合规采集与脱敏 Schema（20 万+ 实测体量）；P3：六维质控清洗前后对比表 + 200 条盲标 Kappa 结果。 | 每页聚焦数据表与真实截图，少堆大段文字。 |
| **T2.2 一答 PPT P4–P6** | **B** | P4：华为云双节点架构（含公网通信铁律与 4 张真实集群验收截图）；P5：HDFS JSONL→Parquet 落盘实证 + `spark_clean_qc.py` 运行日志与 Local/集群耗时对比；P6：整体系统架构图 + 二阶段分析/建模/大屏规划。 | 所有截图均来自真实集群与真实跑数日志。 |
| **T2.3 口播与问答合练** | **A+B** | 定稿 680~720 字逐字稿；整理高频问答（为什么不用 CSV、为什么不用库存游戏数字段、为什么新接口要传 `input_json`、1GB Worker 内存调优、无时长防泄露消融思路）；掐表试讲 3 遍。 | 严格卡在 **2 分 45 秒 ~ 2 分 55 秒**。 |

---

### 阶段三：Spark SQL 生态指标 + MLlib 建模消融（12.01 – 12.04）
> **硬约束提醒**：所有统计聚合与模型训练在集群完成；MySQL 入库由 Python `pymysql`（`utf8mb4`）批量写入；MLlib 严格遵守 `1g` 内存上限。

1. **Spark SQL 6 大业务表（同学 B 主导）**：
   - `game_overview_stats`：各游戏原始好评率 vs 剔除低时长（`< 2h`）/已退款（`refunded=true`）/低质水评后的**“脱水真实好评率”**对比；
   - `playtime_bucket_stats`：游玩时长分桶（`<0.5h`、`0.5~2h`、`2~10h`、`10~50h`、`50~200h`、`>200h`）的好评率、平均字数与 `weighted_vote_score` 分布；
   - `version_timeline_stats`：按天/周统计的好评率与差评波峰（定位具体游戏翻车/更新节点）；
   - `hardcore_painpoints`：**高时长真爱差评**（`playtime_at_review >= 1800` 分钟且 `voted_up=false`）高频痛点词云与分类统计；
   - `purchase_refund_stats`：商店直购 / 免费获赠 / 已退款 / EA 期间评测的情绪与有用度差异；
   - `post_review_behavior_stats`：评测后继续游玩时长 `post_review_playtime` 统计（“嘴硬真香党”比例）及跨游戏活跃/异常评测者画像（可选用 PySpark RDD 手写幂迭代 PageRank）。
2. **MLlib 三模型对比与防特征泄露消融（同学 A 主导）**：
   - **任务**：基于规则+人工校准构造监督样本（如高价值有效评测 vs 低价值短评/云玩家水评，并用 200 条人工盲标作独立验证）。
   - **特征管线**：`jieba` 分词 → **`CountVectorizer(vocabSize=2000~2500, minDF=5)` + `IDF`**（可逆词表，严禁用不可逆的 `HashingTF`）；对 `RF` / `GBT` 前置 **`ChiSqSelector(numTopFeatures=200)`** 降维以防 `1g` Worker 内存溢出。
   - **三模型指标**：输出 `LogisticRegression` / `RandomForestClassifier` / `GBTClassifier` 的 Accuracy / Precision / Recall / F1 / AUC，并截 **SparkUI（4040 端口）** 真实任务图。
   - **三组防泄露消融**：① 全特征基线 → ② **剔除所有 `playtime_*` 与 `refunded` 直觉泄露字段**（只保留文本+购买渠道/互动模式）→ ③ 纯文本语义，导出 Top-10 关键词重要度。
   - **模型导出**：将最优 LR 词表、IDF 向量及系数导出为轻量 JSON；同时用 `scikit-learn` TF-IDF + 余弦相似度构建高时长差评痛点检索索引（`.pkl`/`.npy`，**不装 `chromadb`**）。

---

### 阶段四：Flask + ECharts 平台搭建与第二次答辩（12.05 – 二答）
1. **API 契约先行（A/B 先定 JSON 格式，Mock 并行开发）**：
   - 6 个 MySQL 统计查询接口（对应 6 张表）+ 1 个 `/api/predict` 在线诊断接口（纯内存加载轻量 JSON 词表权重与 sklearn 相似度索引，**绝对不启动 SparkSession**）。
2. **双页面前端**：
   - **页面 1：《Steam 游戏口碑脱水与硬核痛点全景大屏》**：深色主题 + KPI 卡 + 原始 vs 脱水好评率柱状图 + 时长分桶双折线 + 更新波峰时间轴 + 高时长差评痛点词云 + 购买/退款分布。
   - **页面 2：《在线评测“含金量”鉴定与痛点归因台》**：输入评论文本 → 输出有效评测概率仪表盘、关键词正负贡献条形图、历史最相似的 3 条高时长真爱差评参考。
3. **保底交付**：录制 30 秒高清系统演示视频，并导出静态 JSON 内嵌版离线 HTML 防止答辩现场断网或云主机到期。
4. **二答 PPT（7 页）与课程报告**：按 [《大数据架构与技术》课程报告模板.docx](file:///e:/严浩睿的珍藏学习资料/大数据/《大数据架构与技术》课程报告模板.docx) 结构同步沉淀课程报告。

---

## 第 4 部分：今日（11.25）立即开工的 3 个动作

1. **同学 B（立刻执行）**：用 `ssh -i C:\Users\yanha\.ssh\id_rsa hadoop@121.36.41.238` 验证 `master` 与 `slave01` 开机状态、进程及 `python3` 包情况，完成第 1 部分 5 项核验并截好 4 张集群图。
2. **同学 A（立刻执行）**：拟定 20~25 个 Steam AppID 清单（建议明确写入 `apps.json`），编写并测试基于 `https://api.steampowered.com/IUserReviewsService/GetAppReviews/v1/`（`input_json` + `languages: ["schinese"]`）的采集脚本，先出 2,000 条样例交付 B。
3. **协同约定**：所有代码与数据统一按固定目录归档（如本地 `课程项目/scripts/`、`课程项目/data/`、`课程项目/assets/`），服务器统一放在 `/home/hadoop/steam_project/` 下。
