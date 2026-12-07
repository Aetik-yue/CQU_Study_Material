# 《Steam 游戏评论“跨语区口碑脱水、水军团伙挖掘与高时长痛点诊断”多源大数据决策平台》项目方案与会话交接文档（v2.0 高维进阶版）

> **用途**：供新会话快速接手全部项目背景、云边协同架构、5 源多语区 Schema、13 条工程避坑规范、5 大硬核算法矩阵与 11.30 一答前冲刺排期。  
> **当前日期**：2026-11-25（基于 20:09 跨语区实测版升级为 **5 源星型数仓 + 云边协同 Lambda + 5 大硬核算法** 进阶方案；已适配 2026-10-22 Steam 新版接口）  
> **课程信息**：《大数据架构与技术》（指导教师：冯永） | 2 人并行团队 | 两次 3 分钟答辩（**一答截止：2026-11-30 下周一**）+ **最终 Word 课程报告**  
> **云端集群（已重装实测全绿）**：华为云双节点（CentOS 8.2、Hadoop 2.8.5、Spark 2.4.4、实测 **Python 3.6.8**、`jieba 0.42.1`、`numpy 1.19.5`、Worker 内存上限 `1g`、MySQL，可选 Kafka + Spark Structured Streaming）  
> **本地算力**：NVIDIA GeForce RTX 4060 Laptop GPU（现代 Python + PyTorch 2.6 CUDA 12.4 + BGE Embedding + HNSW 向量库）  
> **2026 课件高分考点全覆盖**：第 2 章多源多语区采集 / 第 3.1 & 6.2 章六维质控+Kappa+HNSW 混合向量检索 / 第 3.2 章 ECharts 交互大屏+LLM RAG 自动洞察 / 第 4/5/7.1/7.2 章 HDFS ODS-DWD 分区 Parquet 湖仓+Spark+Lambda 流式预警 / 第 8.1/8.2/8.3 章 MLlib+LightGBM+TextCNN+BiGRU+MacBERT+MinHashLSH+PageRank+HDBSCAN。

---

## 一、 选题立意与核心业务价值

### 1. 解决什么真实痛点？
在 Steam 游戏上线、促销或版本更新后，仅看商店总好评率往往严重失真，评论区混杂三类核心噪声与结构性偏差：
1. **“云玩家 / 情绪刷评 / 跨作复读水军团伙”干扰**：游玩时长极短（如 `< 0.5 小时` 甚至退款临界 `< 2 小时`）、免费激活刷评、或跨多款游戏复制粘贴玩梗、刷屏 ASCII 盲文字符画与无脑骂街，导致商店总好评率剧烈失真（好评/差评轰炸）。
2. **“高时长真爱差评被淹没 & 缺乏弃坑杀伤力归因”**：真正玩了几十上百小时的深度玩家，因后期数值崩坏、联机掉线、外挂泛滥、优化恶化或更新背刺打出差评，字字干货却埋没在海量短评段子中；更关键的是，传统舆情只统计词频，厂商根本分不清哪些痛点导致玩家**“嘴硬继续玩（真香党）”**，哪些痛点直接触发高留存玩家**“永久弃坑流失”**。
3. **“跨语言/地区评价标准撕裂与多源商业视角割裂”**：Steam 不同语言区（如**简中区 `schinese`、日区 `japanese`、韩区 `koreana` vs 英文区 `english`**）在评分苛刻度与关注焦点上存在系统性偏差——简中与日区常因机翻/缺中文、跨国联机延迟、国区定价或社区节奏导致好评率远低于英文区；同时单一评论文本割裂了**官方补丁发布节点、Metacritic 媒体评分、同时在线人数（CCU）与史低促销事件**，无法区分“游戏本体硬伤”与“特定语区本地化/运营事故”。

### 2. 平台四大硬核产出（为什么一定要做？）
1. **多维贝叶斯口碑“脱水”、跨语区偏差还原与三方剪刀差**：联合游玩时长、模型预测有效概率、购买渠道、复读惩罚、评论语区（`language`）与版本补丁轴计算**贝叶斯脱水好评率**，量化对比“Steam 原始好评率 vs 贝叶斯脱水好评率 vs 跨语区均衡加权好评率 vs Metacritic 媒体评分”四方剪刀差。
2. **双重防泄露（无时长 + 无事后社区投票）+ 语区感知的评测生态四分类**：对比云端 Spark MLlib 与本地 GPU 深度模型共 **7 大模型 + 5 组递进消融实验**（不仅剔除 `playtime_*`，更严防线上新评不可见的 `votes_up`/`weighted_vote_score` 事后投票泄露，并定量验证加入 `language` 语区维度的增益），实现新评论发布瞬间的含金量精准判别。
3. **分布式水军团伙挖掘与跨作鉴赏家图谱**：利用 Spark `MinHashLSH` + 连通分量从数十万评论中成窝端出“跨作/同作复读水军簇”与“ASCII 刷屏模板家族”，并在“玩家—游戏”二部图上跑 RDD PageRank/HITS 挖掘核心硬核鉴赏家与职业差评师。
4. **高时长差评跨语区 6 维 ABSA 痛点漂移 & 弃坑杀伤力矩阵 + AI 决策简报**：基于 BGE 向量聚类与 6 维方面级归因，输出随补丁演进的痛点漂移曲线、结合 `author_last_played` 的“痛点 × 弃坑率四象限优先级榜”，以及基于 HNSW 混合检索 + 五要素 Prompt 的 **AI 游戏制作人 RAG 决策副驾驶**。

---

## 二、 5 源异构星型数仓、30 款精选 AppID 与完整 Schema

### 1. 五大公开免登录数据源（星型数仓 5 表联合 Join）

| 数据源 | 表名 / 层级 | 官方公开接口 / 来源（零登录、低风控） | 核心字段与高阶业务价值 |
| :--- | :--- | :--- | :--- |
| **源 1：多语区全量评测事实流** | `ods_reviews` | `https://api.steampowered.com/IUserReviewsService/GetAppReviews/v1/?input_json={"appid":...,"languages":["schinese"],"filter":1,...}` | 五语区定向分页主事实表（目标 **35 万～50 万+ 条**；2026-10-22 后新官方接口免 Key，天然返回 `language`、`last_played`、`refunded`、`primarily_steam_deck`） |
| **源 2：游戏静态与媒体评分维表** | `dim_games` | `https://store.steampowered.com/api/appdetails?appids={appid}&cc=cn&l=schinese` | 原价/现价/折扣、开发商/发行商、发行日、Genres/Tags、DLC 数、是否免费、**Metacritic 媒体评分**（支撑三方剪刀差） |
| **源 3：官方补丁公告事件流** | `dim_patches` | `https://api.steampowered.com/ISteamNews/GetNewsForApp/v2/?appid={appid}&count=100&feeds=steam_community_announcements` | 自动拉取历次 Patch / DLC 更新时间戳与公告正文，Spark SQL 范围 Join 自动生成 `days_since_last_patch` 与更新语义对齐 |
| **源 4：在线人数与促销事件表** | `dim_ccu_promo` | `https://api.steampowered.com/ISteamUserStats/GetNumberOfCurrentPlayers/v1/?appid={appid}` + SteamCharts 月度 CCU 峰值 & 史低促销日静态表 | 检验“差评轰炸是否引发真实 CCU 崩盘”以及“史低打折涌入的新玩家是否为云玩家差评主力” |
| **源 5：百万级扩展压测集** | `ods_reviews_scale_bench` | 叠加 Kaggle 公开多语言 Steam 百万级评测集（独立存于 HDFS 压测目录，扩容至 **100 万～200 万行**） | 专用于“单机 Pandas vs Spark Local vs 双节点 Cluster”在百万行级下的加速比与内存拐点压测 |

* **五语区定向分页配比策略（严格保留，避免仅用 `language=all` 导致英文挤占中文样本）**：
  * **主分析语区**：`schinese`（简体中文，占比 **60%～65%**，约 **22 万～30 万+ 条**，支撑深度中文分词、6 维痛点诊断与 MLlib/MacBERT 细粒度建模）；
  * **核心对照语区**：`english`（**20%～25%**）、`japanese`（**8%～10%**）、`tchinese` / `koreana`（**5%**），合计约 **13 万～20 万条**，支撑跨语区好评率偏差、痛点分化对比与语区增益消融。

### 2. 精选 30 款代表性游戏 AppID 清单（全量核实，8 款标注 `★五语区重点对照`）

> **采集策略**：8 款 `★五语区重点对照` 抓全五语区（`schinese` / `english` / `japanese` / `tchinese` / `koreana`）；其余 22 款主抓 `schinese` + 适量 `english`/`japanese` 基线对照，确保通宵稳定跑满 **35 万～50 万+ 条** 且跨作用户重合度高。

| 分组定位 | 序号 | AppID | 游戏名称 | 典型分析价值 / 覆盖事件 |
| :--- | :---: | :--- | :--- | :--- |
| **A. 口碑逆袭 / 版本反转典型（5 款）** | 1 | `1091500` | Cyberpunk 2077（赛博朋克 2077） `★五语区重点对照` | 首发崩盘 → 2.0+往日之影全面逆袭、媒体 vs 玩家剪刀差 |
| | 2 | `275850` | No Man's Sky（无人深空） | 持续数年免费更新实现史诗级口碑大反转 |
| | 3 | `1517290` | Battlefield 2042（战地 2042） | 首发灾难优化与长期补丁修复口碑变化 |
| | 4 | `1142710` | Total War: WARHAMMER III（全面战争：战锤 3） | DLC 定价风波与官方认错回暖经典时间轴 |
| | 5 | `582010` | Monster Hunter: World（怪物猎人：世界） | 跨语区高时长老玩家基线、冰原更新前后口碑波动 |
| **B. 差评轰炸 / 优化翻车 / 语区分化经典（8 款）** | 6 | `553850` | HELLDIVERS 2（地狱潜兵 2） `★五语区重点对照` | PSN 强制绑定与锁区差评轰炸、全语区联动事件波峰 |
| | 7 | `1180320` | 三国杀 | Steam 差评传奇、高密集玩梗刷屏与跨作水军模板高发地 |
| | 8 | `2357570` | Overwatch 2（守望先锋 2） `★五语区重点对照` | 高时长老玩家痛心差评 + 大量玩梗/ASCII 刷屏噪声 |
| | 9 | `2246340` | Monster Hunter Wilds（怪物猎人：荒野） `★五语区重点对照` | 近期大作性能优化翻车 vs 核心玩法好评撕裂 |
| | 10 | `2054970` | Dragon's Dogma 2（龙之信条 2） | 首发微交易谣言误读 + 主城掉帧优化争议 |
| | 11 | `1716740` | Starfield（星空） | 典型“玩了 80~150 小时却打差评”的期望落差与长时长吐槽 |
| | 12 | `949230` | Cities: Skylines II（城市：天际线 2） | 首发性能严重翻车与媒体评分剪刀差 |
| | 13 | `1172470` | Apex Legends | 通行证改制引发的集中差评轰炸 + 外挂联机痛点 |
| **C. 长线运营网游 / 免费白嫖 vs 超高时长老玩家（6 款）** | 14 | `730` | Counter-Strike 2（CS2） `★五语区重点对照` | CS:GO 强制升级争议、外挂与亚服延迟跨语区痛点 |
| | 15 | `570` | Dota 2 | 极高时长（千小时级）深度玩家比例最高，富含数值/匹配吐槽 |
| | 16 | `578080` | PUBG: BATTLEGROUNDS | 免费转制前后白嫖短评与外挂/服务器弃坑对照 |
| | 17 | `230410` | Warframe（星际战甲） | 肝度与长线更新评价稳健基线、官方积极互动代表 |
| | 18 | `1203220` | NARAKA: BLADEPOINT（永劫无间） | 国产买断转免费运营策略变化与外挂/匹配吐槽 |
| | 19 | `1085660` | Destiny 2（命运 2） | 退库 DLC 与长线老玩家“又骂又玩”嘴硬真香样本库 |
| **D. 国产现象级与跨区文化热点（5 款）** | 20 | `2358720` | Black Myth: Wukong（黑神话：悟空） `★五语区重点对照` | 超大样本量、中英文叙事文化理解差异与空气墙/优化痛点 |
| | 21 | `1623730` | Palworld（幻兽帕鲁） `★五语区重点对照` | EA 抢先体验、联机存档 Bug 与后续更新留存追踪 |
| | 22 | `1468810` | 鬼谷八荒（Tale of Immortal） | 创意工坊事件经典差评轰炸与后续口碑回归样本 |
| | 23 | `1366540` | 戴森球计划（Dyson Sphere Program） | 国产高口碑独立买断典范、硬核高时长正面反馈样本 |
| | 24 | `1086940` | Baldur's Gate 3（博德之门 3） | 长篇深度评测富矿，适合验证高价值有效好评识别 |
| **E. 高口碑买断神作 / 健康口碑基线（6 款）** | 25 | `1245620` | Elden Ring（艾尔登法环） `★五语区重点对照` | 本体神作 vs 黄金树幽影 DLC 数值/优化口碑波动对比 |
| | 26 | `292030` | The Witcher 3: Wild Hunt（巫师 3） | 次世代更新短期差评波峰 + 史低促销新玩家涌入对照 |
| | 27 | `1174180` | Red Dead Redemption 2（荒野大镖客 2） | 慢热长时长好评 + R星启动器/闪退等非玩法痛点剥离 |
| | 28 | `814380` | Sekiro: Shadows Die Twice（只狼） | 典型高难劝退（`<2h` 退款差评） vs 通关真爱对比 |
| | 29 | `413150` | Stardew Valley（星露谷物语） | 全语区超高健康好评基线 + 大版本免费更新长青曲线 |
| | 30 | `367520` | Hollow Knight（空洞骑士） | 独立买断高性价比基线、文本简洁但真实度高 |

### 3. 核心数据 Schema（**全程 UTF-8 JSONL → 分区 Parquet，禁止转 CSV**）

> **硬性工程规范（务必严格执行）**：
> 1. **禁止转 CSV**：多语言评论正文含大量逗号、双引号、换行、日韩假名与 Emoji，转 CSV 必导致 Spark 读取列错位。原始数据必须存 **UTF-8 编码 JSON Lines（`.jsonl`）** 上 HDFS ODS 层，清洗后转为 **按 `(appid, review_ym)` 分区的 Snappy Parquet** 落盘 DWD 层。
> 2. **Steam 接口类型避坑**：官方接口返回的 `weighted_vote_score` 经常为字符串（如 `"0.5234"`），部分记录 `playtime_at_review` 或 `last_played` 可能为 `null`；采集落盘时统一扁平化，同时在 `spark_clean_qc.py` 中强制做显式 `cast` 与 `coalesce` 容错。

| 字段名 | 类型 | 来源 / 阶段 | 说明与高阶业务用途 |
| :--- | :--- | :--- | :--- |
| `recommendationid` | string | 原生 / 事实 | 评测唯一 ID（全局去重主键） |
| `appid` / `game_name` | string | 原生 / 事实 | 游戏 ID 与游戏名称（星型数仓关联键） |
| `game_genre` | string | `dim_games` Join | 游戏品类标签（单机RPG/联机FPS/独立策略等） |
| `language` | string | 原生 / 事实 | **【多语区核心】** `schinese`/`english`/`japanese`/`tchinese`/`koreana`，用于跨语区口碑偏差校正与分类特征 |
| `fetch_filter` | int | 采集标记 | `1`=按发布时间倒序（时间轴分析只取 `fetch_filter=1` 防采样偏差），`3`=历史高赞补充 |
| `author_steamid_hash` | string | 原生脱敏 | 作者 SteamID 的 SHA-256 脱敏哈希（隐私合规 + 跨作二部图关联键） |
| `author_num_games_owned` | int | 原生 / 事实 | 账号库存游戏数（区分单游戏小号 vs 资深玩家） |
| `author_num_reviews` | int | 原生 / 事实 | 账号历史撰写评测总数 |
| `author_last_played` | long | **【v2.0 新增原生】** | 作者最后一次游玩该游戏时间戳（核心留存/永久弃坑判别依据） |
| `playtime_forever` | int | 原生 / 事实 | 截至采集时的总游玩分钟数 |
| `playtime_at_review` | int | 原生 / 事实 | 撰写评测瞬间的游玩分钟数（核心分级依据，消融组 `G2/G3/G4` 严格屏蔽） |
| `playtime_last_two_weeks` | int | 原生 / 事实 | 近两周游玩分钟数 |
| `voted_up` | bool | 原生 / 事实 | `true` 好评 / `false` 差评 |
| `review_text` | string | 原生 / 事实 | 评测正文内容 |
| `timestamp_created` | long | 原生 / 事实 | 评测发布时间（版本事件轴与流式回放 Event Time） |
| `timestamp_updated` | long | 原生 / 事实 | 评测最后修改时间（与 `has_dev_response` 联合评估官方安抚效果） |
| `timestamp_dev_responded` | long | **【v2.0 新增原生】** | 官方开发者回复时间戳（nullable） |
| `has_dev_response` | bool | **【v2.0 新增原生】** | 官方是否下场回复（及 `developer_response` 截断摘要） |
| `votes_up` | int | 原生 / 事实 | 被认为“有价值”的点赞数（**事后特征，实时预测消融 `G3/G4` 屏蔽**） |
| `votes_funny` | int | 原生 / 事实 | 被点“欢乐”数（玩梗抖机灵特征，**事后特征，`G3/G4` 屏蔽**） |
| `weighted_vote_score` | float | 原生 / 事实 | Steam 官方加权有用度评分（接口常返回 string，需显式 `cast("double")`，**`G3/G4` 屏蔽**） |
| `comment_count` | int | 原生 / 事实 | 评测下方评论回复数（**`G3/G4` 屏蔽**） |
| `steam_purchase` | bool | 原生 / 事实 | 是否 Steam 商店直接购买（区分退款/非直购激活码） |
| `received_for_free` | bool | 原生 / 事实 | 是否免费获赠 |
| `written_during_early_access` | bool | 原生 / 事实 | 是否在抢先体验（EA）期间撰写 |
| `primarily_steam_deck` | bool | **【新接口实测原生】** | 是否主要在 Steam Deck 掌机游玩（官方原生字段，可做掌机优化专项痛点切片） |
| `refunded` | bool | **【新接口实测原生】** | 是否已退款（官方原生实锤退款标记！直接解决旧接口只能靠 `<2h` 猜退款的痛点） |
| `post_review_playtime` | int | 衍生 / DWD | `playtime_forever - playtime_at_review`（识别“打完差评又怒玩 200 小时”的嘴硬/真香党） |
| `review_unit_len` | int | 衍生 / DWD | **【语区对齐】** 中日韩按有效字符数、英文按词数统计，消除跨语种长度尺度偏差 |
| `is_churned_after_review` | bool | **【v2.0 新增衍生】** | 评测后几乎零新增游玩且 `author_last_played <= timestamp_created + 7*86400`（核心玩家**永久弃坑**标签） |
| `days_since_last_patch` / `nearest_patch_id` | int / string | **【v2.0 新增衍生】** | 与 `dim_patches` 做 Spark SQL 范围 Join 自动计算的“距最近补丁天数”及关联补丁 ID |
| `is_ascii_art_or_spam` | bool | **【v2.0 新增衍生】** | ASCII 盲文点阵字符画 / 方框字符 / 超高字符重复度噪声标志（先打标后清洗） |
| `author_cross_game_*` | struct/cols | **【v2.0 新增衍生】** | Spark Window 按 `author_steamid_hash` 跨 30 款游戏聚合的“跨作评测数/个人好评率/跨作均时长”（识别职业差评师） |

---

## 三、 云边协同 Lambda 架构、湖仓分层与 2 人并行分工

### 1. 端到端云边协同 Lambda 架构图

```text
+----------------------------------------------------------------------------------------+
| 1. 数据采集与仿真层 (Python aiohttp 合规异步采集 + 事件回放器)                            |
|  [源1: appreviews 五语区] [源2: appdetails+媒体分] [源3: ISteamNews 补丁] [源4: CCU/促销] |
|  [源5: Kaggle 百万级压测集]               [历史差评轰炸期倍速回放流 -> Kafka Topic]       |
+-------------------------------------------+--------------------------------------------+
                                            |
          +---------------------------------+---------------------------------+
          v (离线批处理链路: HDFS 湖仓分层)                                    v (准实时预警链路)
+---------------------------------------------------+     +------------------------------+
| 2A. 云端分布式湖仓与计算 (华为云双节点 Spark 2.4.4) |     | 2B. 流式差评轰炸预警引擎      |
|  - ODS: /steam/ods/{reviews,games,patches,ccu}/   |     |  - Kafka -> Spark Structured |
|  - DWD: /steam/dwd/reviews_clean/ (Snappy Parquet |     |    Streaming / Flink         |
|         partitionBy("appid", "review_ym"))        |     |  - EventTime + Watermark +   |
|  - ETL: 六维质控 + 5表Join + 弃坑/补丁/跨作衍生列   |     |    滑动窗口 + 两级CEP告警     |
|  - 算法: MLlib(LR/RF/GBT) + MinHashLSH连通分量     |     |    (轰炸告警 vs 留存危机告警)  |
|         + RDD二部图PageRank/HITS + 百万级拐点压测   |     +--------------+---------------+
+------------------------+--------------------------+                    |
                         | (DWS/ADS 聚合结果经 pymysql utf8mb4 入库)       |
                         v                                               v
+---------------------------------------------------+     +------------------------------+
| 3. 存储与本地 GPU 推理/向量层 (云边协同核心亮点!)   |     | 4. 业务存储与展示服务         |
|  [本地 RTX 4060 CUDA 12.4 现代 Python 环境]        |     |  - MySQL (10张业务聚合表)     |
|  - 深度模型: LightGBM / TextCNN-Fusion /           | <==>|  - Redis (实时告警/缓存)      |
|    BiGRU-Att-Fusion / MacBERT-TabFusion           |     |  - 可选 HBase (明细点查)      |
|  - 向量库: BGE-small-zh-v1.5 + HNSW (Qdrant/FAISS)|     |  - Flask API + ECharts 大屏   |
|  - ABSA 6维聚类 (UMAP+HDBSCAN) & RAG 制作人副驾驶  |     |    + 在线诊断台 + RAG 洞察页  |
+---------------------------------------------------+     +------------------------------+
```

### 2. 2 人并行分工表（适配华为云双节点 + 本地 RTX 4060 云边协同）

| 角色 | 核心职责主线 | 主要产出物 |
| :--- | :--- | :--- |
| **同学 A（数据 + 本地 GPU 算法 + 前端）** | 5 源多语区异步采集与脱敏 → 200~300 条 4 分类盲标 A → 本地 GPU 深度模型（LightGBM/TextCNN/BiGRU/MacBERT）与 BGE+HNSW 向量库/ABSA 聚类 → ECharts 三模块前端大屏与 RAG 副驾驶页 | 35 万~50 万多语区多源 JSONL、盲标集 A、MLlib/本地 GPU 7 模型 5 组消融实验结果、HNSW 检索压测、ECharts 前端三模块页面、一答 P1–P3 / 二答 P1–P4 + 对应 Word 报告章节 |
| **同学 B（集群 + Spark 批流 + 后端）** | 华为云双节点运维（含安全组放通）与 4 张验收截图 → PySpark 六维质控与 ODS/DWD 分区 Parquet 湖仓压测 → Spark SQL 10 大指标入 MySQL + `MinHashLSH`/RDD PageRank + 准实时流预警 → Flask 后端 API、30s 演示录屏 & Word 课程报告汇编 | 4 张集群截图、`spark_clean_qc.py`、盲标集 B 与 Kappa 报告、存储/百万级集群压测表、10 张 MySQL 业务表、流式预警脚本、Flask API（含 `/api/predict` & `/api/rag_brief`）、一答 P4–P6 / 二答 P5–P7 + 最终 Word 报告汇编 |

### 3. 13 条硬核技术选型与避坑清单（新会话写代码务必严格遵守）

1. **严格适配集群实测 `Python 3.6.8` + `Spark 2.4.4` 与安全组规则**：
   * 双节点已实测为 **`Python 3.6.8`**（仅 `python3` 命令）、`jieba 0.42.1`、`numpy 1.19.5`，Worker 内存上限 **`1g`**；所有运行在云端集群的 PySpark/Flask 脚本严禁使用 Python 3.7+/3.8+ 语法（如海象运算符 `:=`、`dataclasses`、`from __future__ import annotations`），装包锁定 3.6 兼容版本：`PyMySQL==1.0.2`、`Flask==2.0.3`、`scikit-learn==0.24.2`、`pandas==1.1.5`。
   * 阶段三跑大规模 Shuffle 或 YARN 前，务必确认已将 **`slave01` 对 `master (121.36.41.238/32)` 的安全组入站规则由仅 `TCP:50010` 放宽为全部协议**，否则 Spark Shuffle 阶段必超时卡死。
2. **多语言文本处理与尺度对齐（`review_unit_len`）**：
   * **严禁用统一字符数阈值跨语种判“短评/水评”**：中文 30 字已有完整论据，英文 30 字符仅 5 个词；清洗与特征工程必须计算**语区规范化长度 `review_unit_len`**（中日韩按有效字符数、英文按空格分词词数）及**“相对本语区中位长度比值”**。
   * **分词与 NLP 双轨架构**：全语区统一参与口碑脱水、跨语区偏差、时长分桶与补丁事件轴计算；细粒度分词上，中文主链路用 `mapPartitions` 懒加载 `jieba` 分词，英文对照区用轻量正则分词 + 停用词表（无需额外重装 `nltk`/`spacy`），避免用 `jieba` 强切日/韩/英文引入噪声词。
3. **文本特征用 `CountVectorizer` 替代 `HashingTF`**：
   * `CountVectorizer(vocabSize=2500, minDF=5) + IDF` 词表完全可逆，二答输出 **Top-10 特征重要度** 和 **在线单条特征归因条形图** 时，才能精确还原是哪些关键词与语区/行为特征拉高或拉低了含金量得分。
4. **Spark 2.4.4 树模型防 OOM（`1g` Worker 保护）**：
   * `LR` 可直接吃高维稀疏 TF-IDF + 语区 One-Hot + 数值特征；`RandomForest` / `GBTClassifier` 训练前先通过 `ChiSqSelector(numTopFeatures=250)` 对文本特征降维再拼接 `language` 编码与行为数值特征，防止 `1g` Worker 内存溢出。
5. **MySQL 写入走 Python `pymysql` 而不是 Spark JDBC**：
   * 10 张统计聚合表仅几十到数千行，Spark 算完输出 JSON / `collect()` 后，由 Python `pymysql` 指定 `charset='utf8mb4'` 批量入库，完美避开 Spark 2.4.4 JDBC 驱动匹配及 4 字节 Emoji/日韩字符报错。
6. **云边分离解决向量库与深度学习兼容（重要升级！）**：
   * 云端 `Python 3.6.8` 集群绝不强装 `chromadb` 或新版 PyTorch（云端保底可保留 `sklearn` TF-IDF 检索）；真正的 **`BGE-small-zh-v1.5` + `Qdrant/Chroma/FAISS-HNSW` 向量检索库、HDBSCAN 聚类与 `LightGBM`/`TextCNN`/`BiGRU`/`MacBERT` 深度模型严格部署在本地 RTX 4060 现代 Python 环境**，通过消费 HDFS/MySQL 导出的 Parquet/JSON 实现云边无缝联调，既踩中课件 6.2/8.3 高分考点又零环境冲突。
7. **Flask 在线推理不挂 `SparkSession`**：
   * 在线服务加载 Spark 导出的轻量词表/IDF/语区基线/LR 权重 JSON，或调用本地 GPU 轻量推理/HNSW 服务，保证毫秒级响应。
8. **图分析不折腾 `graphframes` jar 包**：
   * 在“多游戏活跃玩家/跨作高频差评账号—游戏”二部图上，直接使用 PySpark RDD 手写 20 行幂迭代 PageRank / HITS（也可配合单机 `networkx` 校验），零外部 jar 依赖。
9. **严防“事后社区投票泄露”（新增关键原则！）**：
   * `votes_up`、`votes_funny`、`weighted_vote_score`、`comment_count` 是评论发表数天甚至数月后才累积的**事后社区反馈特征**。玩家刚发出评论的那一秒，这些字段全为 `0`。必须在消融实验 **`G3/G4` 中严格同时剔除 `playtime_*` 与 `votes_*`**，才能证明模型具备真正的线上实时拦截能力！
10. **Spark 2.4.4 `MinHashLSH` 零向量报错与 `1g` 内存保护**：
    * Spark 2.4.4 的 `MinHashLSH` 若遇到全零稀疏向量（`vector.numNonzeros == 0`）会直接抛出 `IllegalArgumentException` 导致整个作业挂掉！执行前务必过滤 `< 5` 个有效字符的短评，且在 `transform` 前显式过滤掉 `numNonzeros == 0` 的行，设置 `numHashTables=5`，防止 `1g` Worker OOM。
11. **`appdetails` 官方限流保护**：
    * Steam `appdetails` 接口有约每 5 分钟 200 次的严格 IP 限流，但本项目共 30 款游戏只需请求 30 次，串行加 `1.5s` 延时不到 1 分钟即可全量抓完，严禁对 `appdetails` 开启高并发异步请求。
12. **ASCII 盲文字符画与复读噪声先打标再清洗**：
    * Steam 评论区充斥大量由 Unicode 盲文点阵（`\u2800-\u28ff`）、方框绘制符（`\u2500-\u257f`）组成的“摸猫猫/竖大拇指”字符画及单句复读模板。ETL 时必须用正则先检测并打标 `is_ascii_art_or_spam = True`（计入质控与分类负样本特征），再清除字符画符号，避免污染词云、向量检索与序列长度统计。
13. **2026-10-22 Steam 新评论接口迁移与 `filter` 整数枚举规范（实测关键避坑！）**：
    * 旧接口 `store.steampowered.com/appreviews/{appid}?json=1` 已于 2026-10-22 退役（全量 302 跳首页），必须迁移至 `https://api.steampowered.com/IUserReviewsService/GetAppReviews/v1/` 并把参数打包进 `input_json`。
    * `languages` 须传数组（如 `["schinese"]`）；`filter` 须传**整数枚举**（`1` = 按发布时间倒序、`2` = 更新时间倒序、`3` = 历史最高赞），传字符串 `"recent"` 会失效并退回默认值 `0`！`author` 字典可能缺 `num_games_owned`，但新接口原生赠送 `refunded` 与 `primarily_steam_deck` 两个高价值布尔字段。国内请求该端点需开启代理。

---

## 四、 核心模块、10 大业务表与 5 大硬核算法矩阵

### 4.1 阶段一/二：升级版 PySpark 六维质控、4 分类盲标与 3 组架构级压测

* **六维质控统计表（`spark_clean_qc.py` 输出，一答核心）**：
  1. **完整性**：关键字段（`review_text`、`playtime_at_review`、`appid`、`language`）及关联维表字段非空率；
  2. **唯一性**：按 `recommendationid` 全局去重前/后对比（防止跨语区或分页游标重叠引入重复行）；
  3. **一致性**：校验 `playtime_at_review <= playtime_forever`、`timestamp_updated >= timestamp_created`、`author_last_played >= timestamp_created - 86400`、合法语言枚举集合；
  4. **有效性**：剔除纯符号、负时长与未来时间戳；统计 ASCII 盲文字符画与复读噪声检出率；**对超长文本/极端高游玩时长仅打分位数或 `3σ` 异常标记列而不删除**（防止误杀 2000 小时硬核真爱党）；并按五语区分别输出 `review_unit_len` 有效长度分布；
  5. **准确性（4 分类双人盲标口径，提前对齐防分歧）**：抽取 **200～300 条**分层样本（涵盖长时长差评、长时长好评、短时长情绪/退款评、ASCII/玩梗及中间模糊态），A/B 双人独立盲标并计算 **Cohen's Kappa（目标 > 0.85）**：
     * `0 = 玩梗/ASCII/刷屏噪声`（复制粘贴模板、盲文字符画、跨作玩梗段子）；
     * `1 = 云玩家/浅尝无理由宣泄`（无有效细节的“好玩/垃圾/退钱/差评”短评）；
     * `2 = 高价值建设性好评`（包含具体玩法、剧情、画面、音乐或机制评价）；
     * `3 = 高时长真爱差评 / 可行动痛点反馈`（指出明确 Bug、优化、外挂、数值、本地化或运营问题的硬核差评）；
     * *向下兼容*：可一键映射为二分类（`{2, 3} -> 1` 有效评测 vs `{0, 1} -> 0` 低价值噪声）用于快速对照基线；
  6. **时效性与覆盖度**：`dim_patches` 补丁时间窗覆盖率校验，以及五语区（`schinese` / `english` / `japanese` / `tchinese` / `koreana`）配比均衡度校验。

* **3 组系统架构级性能压测（用实测数字证明大数据架构必要性）**：
  1. **存储湖仓压测（一答必出）**：对比 `Raw JSONL` vs `无分区 Parquet` vs `按 (appid, review_ym) 分区 Snappy Parquet` 在 HDFS 上的磁盘体积（压缩比）与典型 Spark SQL 聚合/单游戏筛选耗时（展示谓词下推 + 分区裁剪加速效果）。
  2. **分布式扩展性拐点压测（一答出初版，二答上百万级）**：在 **10 万 / 35 万 / 100 万+ 行（叠加 Kaggle 集）** 三个规模梯队下，实测“单机 Pandas vs Spark Local vs 华为云双节点 Cluster”在六维清洗、跨作窗口聚合、`MinHashLSH` 相似度计算与 MLlib 训练上的耗时与内存稳定性拐点曲线。
  3. **HNSW 向量检索压测（二答必出）**：在 **5 万～10 万条**高时长差评向量库上，对比暴力精确检索（Flat）与 HNSW 不同参数 `(M, efSearch)` 的 **Recall@10 与 P99 延迟（ms）** 权衡曲线，并对比 **BM25 vs BGE 稠密 vs RRF 混合检索** 的检索相关性。

### 4.2 阶段三：Spark SQL 10 大业务指标表（`pymysql utf8mb4` 写入 MySQL）

1. `game_overview_debiased`：各游戏原始全站好评率 vs **贝叶斯脱水好评率** vs **跨语区均衡加权好评率** vs **Metacritic 媒体评分**（四方对比剪刀差）；
2. `language_region_stats`：按 `appid × language` 统计五语区的评论数、原始好评率、脱水好评率、**相对英文区的好评率差值（$\Delta$ 好评率）**、平均时长与高时长差评占比；
3. `playtime_bucket_stats`：6 档游玩时长分桶（`<0.5h`、`0.5~2h(退款临界)`、`2~10h`、`10~50h`、`50~200h`、`>200h`）在全站及各主要语区下的好评率、`review_unit_len`、有用度与 **`is_churned_after_review` 弃坑率** 变化曲线；
4. `patch_timeline_impact`：按天/周聚合的分语区好评率波峰 + 自动关联 `dim_patches` 补丁节点 + 滚动 Z-Score 异常变点标红 + 关联 CCU/史低促销标签（精准定位某次更新是“全语区崩盘”还是“简中/日区局部翻车”）；
5. `aspect_painpoint_radar`：高时长真爱差评（`playtime_at_review >= 30h` 且差评）在 **6 大研发可行动维度**（`性能优化` / `联机与反作弊` / `数值与平衡` / `玩法与内容` / `剧情与本地化` / `运营与定价`）的雷达占比 + **中/英/日跨语区痛点对照**；
6. `aspect_painpoint_drift`：随版本补丁演进的 6 维痛点主题漂移时间序列（堆叠面积图，刻画“首发期骂闪退优化 → 中后期骂数值崩坏与更新背刺”的演变轨迹）；
7. `painpoint_churn_matrix`：**痛点 × 弃坑率四象限优先级表**（统计每类痛点下玩家的永久弃坑率与 `post_review_playtime` 中位数，直接输出研发团队的 Bug 修复优先级排行）；
8. `purchase_and_dev_stats`：商店直购 vs 免费获赠 vs 非商店激活 vs EA 期间情感差异 + **官方下场回复（`has_dev_response`）vs 冷处理** 后的评测修改率（`timestamp_updated > timestamp_created`）与口碑回暖差异；
9. `spam_cluster_and_graph`：`MinHashLSH` 检出的 Top 刷屏/跨作复读团伙簇 + 二部图 PageRank/HITS Top 意见领袖与职业差评账号 + “嘴硬真香党（`post_review_playtime > 0`）”比例；
10. `realtime_bombing_alerts`：准实时流滑动窗口产出的两级预警日志（**告警 A：疑似差评轰炸** vs **告警 B：核心玩家留存危机**）。

### 4.3 阶段三：5 大硬核算法矩阵（覆盖课件 8.1 / 8.2 / 8.3 全三章）

#### 算法一：评测生态四分类（7 模型跨范式对标 + 5 组递进防泄露与语区增益消融）
* **预测目标**：4 分类预测（`0 玩梗/ASCII噪声`、`1 云玩家/浅尝宣泄`、`2 高价值好评`、`3 高时长真爱差评`），输出 Macro-F1、Weighted-F1、每类 Precision/Recall、One-vs-Rest ROC-AUC 与推理延迟。
* **7 模型跨范式对标**：
  * **云端 Spark MLlib（分布式扩展组）**：`LogisticRegression` vs `RandomForestClassifier` vs `GBTClassifier`（One-vs-Rest）；
  * **本地 RTX 4060（深度与集成上限组）**：`LightGBM` vs `TextCNN-TabFusion` vs `BiGRU-Attention-TabFusion` vs **微调中文预训练模型（`hfl/chinese-macbert-base` + 结构化行为多模态融合）**。
* **5 组递进对照消融实验（双重防泄露 + 语区增益实证）**：
  * **组 `G1`（全特征基线）**：文本特征 + 账号/购买特征 + 语言地区特征 + 游玩时长 `playtime_*` + 事后社区投票 `votes_*`；
  * **组 `G2`（剔除游玩时长 — 防时长捷径泄露）**：屏蔽 `playtime_*`；
  * **组 `G3`（剔除时长 + 事后社区投票 — 线上真无泄露核心组！）**：同时严禁输入 `playtime_*` 与 `votes_up`/`votes_funny`/`weighted_vote_score`/`comment_count`，保留文本 + 账号/购买 + **`language` 语言地区上下文**，验证新评论刚发出的瞬时识别极限；
  * **组 `G4`（`G3` 再剔除语言地区特征）**：与 `G3` 直接对照，**定量验证加入“语言/地区维度”对真实线上实时识别 F1 与 AUC 的净增益**；
  * **组 `G5`（纯文本语义）**：仅 `CountVectorizer + IDF`，导出最具区分度的 Top-10 正负向关键词用于可解释展示。

#### 算法二：分布式刷屏水军团伙与跨作图谱挖掘
* **近重复刷屏团伙（Spark `MinHashLSH` + 连通分量）**：对清洗后的评论做 2-gram Shingles，经 Spark `MinHashLSH(numHashTables=5)` 检索所有 **Jaccard 相似度 ≥ 0.75** 的评论对（已过滤空向量防止报错），构建相似边图后通过迭代连通分量聚合，精准端出“跨多款游戏复制粘贴的刷评团伙”与“热门玩梗模板家族”。
* **二部图中心性挖掘（PySpark RDD PageRank / HITS）**：在“脱敏作者—游戏 AppID”交互二部图（区分正面推荐边与长时长硬核差评边）上运行幂迭代 PageRank / HITS，识别跨作活跃硬核鉴赏家与高频异常黑粉账号。

#### 算法三：高时长差评跨语区 6 维 ABSA 痛点聚类 & 弃坑杀伤力建模
* 对全量高时长差评抽取 `BGE-small-zh-v1.5` 语义向量（英文/日文对照区同步抽取多语种或翻译映射特征），经 **UMAP 降维 + HDBSCAN / K-Means++ 聚类**（输出 K-Means++ 不同 $k$ 值的 SSE 肘部图与轮廓系数），结合弱监督种子词典与向量相似度将高时长差评精准归因至 **6 大研发维度**，并按主题追踪“版本痛点漂移”与“玩家永久弃坑率（`is_churned_after_review`）”。

#### 算法四：可解释贝叶斯加权跨语区脱水评分模型 + 时序异常变点检测
* **贝叶斯置信度加权脱水评分公式**：

$$\text{Score}_{\text{debiased}}(g) = \frac{m \cdot \mu_0 + \sum_{i \in g} w_i \cdot y_i}{m + \sum_{i \in g} w_i}, \quad w_i = P_{\text{valid}}(x_i) \cdot \log_2\big(1 + \min(t_i, T_{\max})\big) \cdot \alpha_{\text{purchase}}(i) \cdot \beta_{\text{non-dup}}(i)$$

  其中 $y_i \in \{0, 1\}$ 为好评标记，$P_{\text{valid}}(x_i)$ 为分类器给出的高价值有效评测概率（属于类别 `2` 或 `3` 之和），$t_i$ 为评测时游玩小时数（对数饱和抑制极端挂机刷时长），$\alpha_{\text{purchase}}(i)$ 为购买渠道可信度系数（商店直购 > 非直购 > 免费激活），$\beta_{\text{non-dup}}(i)$ 为 `MinHashLSH` 复读团伙惩罚因子，$m, \mu_0$ 为贝叶斯先验平滑项。
* **时序异常变点检测**：基于分语区日度好评率时间序列做 **STL 趋势分解 + 滚动 Z-Score 检验**（$|Z| > 3$ 标红），自动对齐 `dim_patches` 官方补丁节点定位版本口碑崩盘/反转拐点。

#### 算法五：BGE + HNSW 混合语义检索 & AI 游戏制作人 RAG 决策副驾驶
* 在本地 RTX 4060 上将 5 万～10 万条高时长真爱差评构建为 **BGE 稠密向量（HNSW 索引）+ BM25 稀疏倒排** 双路检索库，通过 **RRF（倒数排名融合）** 召回 Top-5 最具代表性的高时长差评原文，结合 Spark 聚合指标 JSON，按课件 3.2 章五要素 Prompt 框架调用大模型 API，实时生成带真实玩家原引的**《版本口碑诊断与研发迭代简报》**。

### 4.4 阶段四：可视化大屏、在线诊断台与 AI 决策副驾驶三模块平台

1. **页面 1：《Steam 跨语区口碑脱水与硬核痛点演进全景大屏》**（深色科技风）：
   * 核心 KPI 指标卡；
   * 原始好评率 vs 贝叶斯脱水好评率 vs 跨语区均衡好评率 vs Metacritic 媒体评分多维对比柱状图；
   * **跨语区口碑偏差矩阵**（直观展示简中区/日区/韩区 vs 英文区 $\Delta$ 好评率，支持一键切换“脱水前 / 脱水后”）；
   * 时长分桶口碑 & 弃坑率双轴折线图（支持按语区下钻）；
   * **补丁事件时间轴波峰图**（叠加简中 vs 英文 vs 日文多曲线、自动标注官方 Patch 节点与流式差评轰炸实时告警滚动条）；
   * **6 维 ABSA 痛点雷达图、随版本漂移堆叠面积图 & “痛点 × 弃坑率”四象限散点图**（附中/英痛点对照榜）；
   * **水军复读簇与跨作关系图谱** + 购买渠道与官方回复（`has_dev_response`）效果对比图。
2. **页面 2：《在线评测含金量四分类与 6 维痛点归因台》**：
   * 输入项：游戏类型 + **评论语区（简中/英文/日文等）** + 玩家评论正文（支持一键切换 **“模拟新发实时评论（严格屏蔽时长与点赞）”** 开关，直观演示无泄露预测能力）；
   * 实时输出：结合语区基线校正后的 **4 类概率分布仪表盘**、**关键词与语区特征正负归因条形图**、**6 维痛点自动归因标签**，以及 HNSW 混合检索召回的 **Top-3 历史最相似高时长真爱差评参考**。
3. **页面 3 / 侧边栏：《AI 游戏制作人决策副驾驶（RAG 自动洞察）》**：
   * 选择目标游戏、语区与关注版本时间窗（或输入自然语言问题如“为什么《星空》100小时以上玩家都在打差评，最劝退的是什么？”），实时输出结构化《版本迭代决策简报》并高亮可溯源的高时长差评原句。

---

## 五、 分阶段控风险排期（保 11.30 一答，冲 12 月二答高分）

> **核心风控原则**：一答前（11.25–11.29）严守底线，只落地“5 源多语区采集 + HDFS ODS/DWD 分区湖仓 + 六维质控 + 4 分类盲标 Kappa + 湖仓压缩/集群耗时初测”；所有高难算法（流式预警、7 模型大战、`MinHashLSH`、ABSA 漂移、HNSW 压测、RAG 副驾驶）统一在 P6 架构蓝图中亮出并在 12.01 后分 3 个 Sprint 稳步交付！

| 日期 | 同学 A（数据 + 本地 GPU 算法 + 前端 + PPT 前半） | 同学 B（集群 + Spark 批流 + 后端 + PPT 后半） | 关键节点产出 |
| :--- | :--- | :--- | :--- |
| **11.25 今晚** | 敲定 30 款 AppID 清单；编写并运行 5 源多语区异步采集脚本（`appdetails` 30 条 + `ISteamNews` 补丁流 + 五语区 `appreviews`）；先抽 2,000 条多语区样例给 B，主脚本挂机冲 **35 万～50 万+ JSONL**。 | 登录华为云双节点（实测 Python 3.6.8 / Spark 2.4.4），**放通 `slave01 -> master (121.36.41.238/32)` 安全组全部协议**；截齐 **4 张集群验收图**（`jps`、HDFS/Spark/YARN WebUI）；接收 2,000 条样例上 HDFS 调通 `spark_clean_qc.py`。 | 4 张集群图 + 2,000 条多源多语区样例在 HDFS + 主爬虫挂机中 |
| **11.26 全天** | 全量多源多语区 JSONL 合并校验发给 B；抽取 **200～300 条 4 分类分层盲标集**并完成盲标 A；整理脏数据（ASCII 字符画、字符串 score 坑）与跨语区差异案例截图。 | 全量 ODS 上传 HDFS → 双节点跑通 `spark_clean_qc.py`（输出**六维质控表** + 写入按 `(appid, review_ym)` 分区的 **DWD Snappy Parquet** + 实测 **JSONL vs 分区 Parquet 压缩比/耗时** 与 **Local vs 双节点清洗耗时**）；完成盲标 B 并算出 **Cohen's Kappa（>0.85）**。 | **技术底座 100% 完工**（ODS/DWD 湖仓 + 六维质控表 + 压缩/集群压测 + Kappa） |
| **11.27–11.28** | 制作一答 PPT **P1–P3**（P1 痛点与三方剪刀差/跨语区案例、P2 5 源星型 Schema 与 30 款五语区选品、P3 六维质控+ASCII 去噪+4 分类 Kappa）。 | 制作一答 PPT **P4–P6**（P4 双节点配置与 4 张验收图、P5 分区 Parquet 压缩比与 Local vs 集群耗时对比、P6 云边协同 Lambda 架构图与 5 大算法二阶段蓝图）。 | **6 页高密度一答 PPT 初稿合稿** |
| **11.29 周日** | 定稿 680～720 字一答逐字稿，与 B 联合掐表合练 3 遍（严格控时 **2:45–2:55**）。 | 同步合练 + 整理 6 个高频问答 Q&A（JSONL 防串行、五语区长度对齐与价值、双重防泄露逻辑、为何采用云边协同、`MinHashLSH` 分布式必要性）。 | **11.30 第一次答辩 100% 就绪** |
| **12.01–12.03<br>二答 Sprint 1** | 在本地与云端协助跑通 `MinHashLSH` 连通分量及 Spark MLlib 3 模型对比（LR/RF/GBT）与 5 组消融；整理百万级 Kaggle 扩容集。 | 完成 Spark SQL **10 张业务表** 经 `pymysql(utf8mb4)` 入库 MySQL + PySpark RDD 二部图 PageRank/HITS + 百万行级 Local vs 双节点拐点压测。 | MySQL 10 表 + 水军团伙与图谱 + MLlib 消融 + 百万级扩展压测 |
| **12.04–12.06<br>二答 Sprint 2** | 本地 RTX 4060 跑通 `LightGBM` / `TextCNN` / `BiGRU-Att` / `MacBERT-TabFusion` 7 模型大战 + BGE/HDBSCAN 6 维 ABSA 漂移与弃坑四象限 + **HNSW 参数（Recall@10 vs P99 延迟）压测**。 | 搭建 Kafka + Spark Structured Streaming 历史差评轰炸事件回放器，跑通 Event Time + Watermark + 两级实时告警写入 Redis/MySQL。 | 7 模型完整对标 + ABSA 弃坑矩阵 + HNSW 压测 + 准实时预警流 |
| **12.07–二答前<br>二答 Sprint 3** | 搭建并联调 ECharts 三模块深色前端大屏、在线诊断页与 AI 制作人 RAG 副驾驶页；撰写二答 PPT P1–P4 及对应 Word 报告章节。 | 编写 Flask 全量 API（10 表查询 + `/api/predict` + `/api/rag_brief`）；录制 30s 高清保底演示视频与离线静态保底 HTML；制作二答 PPT P5–P7、合练 3 遍并**汇编交付最终 Word 课程报告**。 | **完整平台 + 30s 保底录屏 + 二答 3 分钟交付 + 最终 Word 课程报告** |

---

## 附录：新会话 / 今晚立即开工检查单（优先顺序）

1. **首步 1（双机分片数据采集器，已建成）**：`scripts/crawl_pc_A.py`、`scripts/crawl_pc_B.py` 与 `scripts/merge_shards.py`
   * 两台电脑各自运行对应分片脚本（各 15 款零重叠、各 4 款五语区重点对照，共享一致 `STEAM_ID_HASH_SALT`）；
   * 自动串行拉取 `appdetails`（`dim_games`，`1.5s` 延时防限流）、`ISteamNews`（`dim_patches`）、`CCU`（`dim_ccu`）以及新版 `GetAppReviews/v1` 五语区评测流（含 `last_played`、`refunded`、`primarily_steam_deck`、`developer_response`）；
   * 支持 `--sample-only` 先导约 2,000 条多语区样例给同学 B 上 HDFS，正式挂机跑满后用 `merge_shards.py` 合并去重与统计。
2. **首步 2（云端 PySpark 质控与湖仓建表）**：创建 `spark/spark_clean_qc.py`（严格遵守 **Python 3.6.8** 语法）
   * 读取 HDFS ODS JSONL → 显式 `cast` 容错 → 校验 6 维质控指标并输出质控前后对比 JSON；
   * 完成 ASCII 盲文字符画检测打标与清理、`review_unit_len` 跨语种对齐、`is_churned_after_review` 计算、与 `dim_patches` 范围 Join 生成 `days_since_last_patch`；
   * 写入按 `(appid, review_ym)` 分区的 DWD Snappy Parquet，并打印 Raw JSONL vs 无分区 Parquet vs 分区 Parquet 磁盘体积与查询耗时对比。
3. **首步 3（4 分类双人盲标抽样器）**：创建 `scripts/make_blind_sample_4cls.py` & `scripts/calc_kappa.py`
   * 从清洗后的全量 Parquet/JSONL 分层抽取 200～300 条样本（覆盖高时长差评、高时长好评、短时长情绪评、ASCII/玩梗及中间态），分别生成无标签 `blind_A.jsonl` 与 `blind_B.jsonl`，双人背靠背盲标后一键算出 Cohen's Kappa 系数（目标 `> 0.85`）。
