# 实验三 KMeans & Spark 分布式实践 —— 完整复现指南

> 本指南记录 2026-11-18 实验三的完整操作过程，每一条命令都经过真实执行验证。
> 适用范围：master（121.36.41.238，你的华为云账号）+ slave01（120.46.86.255，组员机器）双节点集群。
> 阅读顺序：第 0 章先建立全局认识 → 之后按章节顺序一步步做即可，全程约 40 分钟（不含等待）。

---

## 第 0 章 开始前必须了解的三件事

### 0.1 集群长什么样

```
                    ┌─────────────────────────────────────────┐
                    │  master  121.36.41.238（公网）           │
                    │           192.168.0.185（内网）          │
                    │  角色：NameNode / SecondaryNameNode      │
                    │        ResourceManager / Spark Master    │
                    │        （+ 驱动器 driver 在这里跑）       │
                    └─────────────────────────────────────────┘
                                     │ 跨节点通信走公网 IP
                                     ▼
                    ┌─────────────────────────────────────────┐
                    │  slave01 120.46.86.255（公网）           │
                    │          192.168.0.19（内网）            │
                    │  角色：DataNode / NodeManager / Worker   │
                    │        （Executor 在这里跑）             │
                    └─────────────────────────────────────────┘
```

两条"铁律"，理解它们就知道后面每一步为什么这么做：

1. **两台机器内网互相不通**（云网络层隔离，`ping 192.168.0.19` 会报 No route to host），所以一切跨节点通信都走**公网 IP + 主机名**。每台机器的 `/etc/hosts` 规则是：**本机写内网 IP，对方写公网 IP**（这个在实验一已经配好了，不用动）。
2. **所有集群操作必须用 `hadoop` 用户执行，绝不能用 root**。root 启动 Hadoop 会因 HDFS 目录属主不对而失败。

### 0.2 实验全流程地图

| 步骤 | 做什么 | 在哪做 | 大约耗时 |
|---|---|---|---|
| 1 | SSH 连上 master | 你的电脑 | 1 分钟 |
| 2 | 环境检查（Java/Hadoop/Spark/Python） | master | 2 分钟 |
| 3 | 给 master 装 matplotlib | master + 你的电脑 | 10 分钟 |
| 4 | 启动集群（HDFS→YARN→Spark） | master | 3 分钟 |
| 5 | 验收 7 个进程 + HDFS 上传 iris.data | master | 3 分钟 |
| 6 | 写 iris.py 和 kmeans.py | master | 5 分钟 |
| 7 | spark-submit 提交运行 | master | **10 分钟** |
| 8 | 看结果：costs、k_cost.png、Web UI | master/浏览器 | 5 分钟 |
| 9 | 截图 + 写报告 | 你的电脑 | 自定 |

### 0.3 你会用到的东西

- 你的电脑（Windows），能访问外网和华为云
- SSH 私钥：`C:\Users\yanha\.ssh\id_rsa`（已授权到两台机器的 hadoop 用户）
- iris.data 数据集：`E:\严浩睿的珍藏学习资料\大数据\cap\ex3\iris.data`（150 行，4551 字节）

---

## 第 1 章 连接服务器

### 1.1 推荐方式：本地 PowerShell + SSH 密钥

打开 PowerShell，执行：

```powershell
ssh -o BatchMode=yes -o StrictHostKeyChecking=no -i C:\Users\yanha\.ssh\id_rsa hadoop@121.36.41.238
```

- `-o BatchMode=yes`：禁止弹交互提示，密钥不通就立刻报错（而不是卡住问你密码）
- `-o StrictHostKeyChecking=no`：第一次连接不询问是否信任主机指纹
- 成功标志：出现 `[hadoop@master ~]$` 这样的提示符，且没有要密码

### 1.2 备选方式：华为云控制台网页终端

如果 SSH 不通（比如安全组改了），可以登录华为云控制台 → 弹性云服务器 → 点 ecs-master 右侧的「远程登录」：

- **VNC 登录**：服务器真实控制台，开机画面、`ecs-master login:` 登录提示符都在这里，适合截图证明"是真机器"。进去后输入 `hadoop` + 密码 `123456`。
- **CloudShell**：控制台里的网页 SSH。注意一次只允许一个 CloudShell 会话，上一个没关掉时新的会一直转圈"连接远程服务器"，遇到就先关掉旧标签页。

### 1.3 ⚠️ Windows 上执行远程命令的最大坑（必读）

**不要把带 `$`、带引号的复杂命令直接写在 ssh 命令后面。** PowerShell 会把双引号里的 `$JAVA_HOME`、`$f` 提前展开成空，命令到服务器上就残缺了。

**正确做法：把命令写成脚本文件，通过 stdin 喂给远程 bash。** 本指南所有多行命令都用这个模式：

```powershell
# 本地先写好 E:\...\ex3_check.sh，然后：
Get-Content -Raw 'E:\...\ex3_check.sh' | ssh -o BatchMode=yes -o StrictHostKeyChecking=no -i C:\Users\yanha\.ssh\id_rsa hadoop@121.36.41.238 'bash -s'
```

简单命令（如 `jps`）可以直接 `ssh ... hadoop@121.36.41.238 'jps'`，单引号包裹即可。

---

## 第 2 章 环境检查（确认集群组件都在）

把下面内容存为 `ex3_check.sh`，按 1.3 的方式执行：

```bash
#!/bin/bash
source ~/.bashrc 2>/dev/null      # SSH 非交互登录不会自动加载 .bashrc，必须手动 source
echo "==JAVA=="
java -version 2>&1 | head -2
echo "==HADOOP=="
/usr/local/hadoop/bin/hadoop version 2>/dev/null | head -1
echo "==SPARK=="
/usr/local/spark/bin/spark-submit --version 2>&1 | head -2
echo "==PY=="
python3 --version
python3 -c "import matplotlib; print('matplotlib', matplotlib.__version__)" 2>&1
echo "==HOSTS=="
cat /etc/hosts
echo "==SSH-SLAVE=="
ssh -o BatchMode=yes -o ConnectTimeout=5 slave01 "hostname; jps; getent hosts slave01 master" 2>&1
echo "==DONE=="
```

**预期输出与判读：**

| 检查项 | 预期 | 说明 |
|---|---|---|
| Java | `openjdk version "1.8.0_272"` | 必须是 JDK 8 |
| Hadoop | `Hadoop 2.8.5` | |
| Spark | 版本横幅（Welcome to / ____） | 实际是 2.4.4 |
| Python | `Python 3.6.8` | Spark 2.4 只支持到 3.7 |
| matplotlib | **很可能报 ModuleNotFoundError** | 见第 3 章，这是正常的，master 默认没装 |
| hosts | master 那行是 `192.168.0.185 master...`、slave 那行是 `120.46.86.255 slave01...` | 注释和主机名之间没空格是小事，不影响使用 |
| ssh-slave | 返回 `slave01` + jps 列表 | 证明 master→slave01 免密正常 |

---

## 第 3 章 给 master 安装 matplotlib（最容易卡住的一步，慢慢看）

### 3.1 为什么不能直接 `pip3 install matplotlib`

master 在内网阿里云源都连不通、直连外网镜像又极慢（实测清华源 12 分钟下不完一个 11MB 的 wheel）。所以策略是：**在你的 Windows 电脑上下载好所有 wheel，上传到服务器，用本地文件安装**。

另外 master 的 pip 是 **9.0.3**（CentOS 8 自带），非常老，有两个后果：
- `--user` 安装可以用，但**不认 `manylinux2014` 平台标签**（Pillow 8.x 的 wheel 标签带这个，pip 会直接说"找不到符合条件的版本"）
- 所以 Pillow 要特殊处理（见 3.4）

### 3.2 第一步：在 Windows 本地下载 wheel

打开 PowerShell（在你自己电脑上跑，网速快）：

```powershell
python -m pip download "matplotlib==3.3.4" --only-binary=:all: --platform manylinux1_x86_64 --platform manylinux2010_x86_64 --platform manylinux2014_x86_64 --python-version 36 --implementation cp --abi cp36m -d "E:\严浩睿的珍藏学习资料\大数据\cap\ex3\wheels"
```

参数解释（看不懂没关系，照抄即可）：
- `matplotlib==3.3.4`：锁定 3.3.4，这是最后一个支持 Python 3.6 的 matplotlib
- `--platform ... --python-version 36 --abi cp36m`：告诉 pip"我要的是 Linux 上 Python 3.6 的版本"，这样在 Windows 上也能下到正确的 Linux wheel（跨平台下载）

**预期结果**：目录下出现 9 个文件——matplotlib、numpy、kiwisolver、cycler、pyparsing、python-dateutil、six、tzdata、Pillow 的 .whl。

### 3.3 第二步：上传到服务器

```powershell
# 先在服务器上建目录（新版 Windows scp 不会自动建目录，不建会报 realpath 错）
ssh -o BatchMode=yes -o StrictHostKeyChecking=no -i C:\Users\yanha\.ssh\id_rsa hadoop@121.36.41.238 'mkdir -p /home/hadoop/wheels'

# 上传整个目录里的所有 wheel
scp -o BatchMode=yes -o StrictHostKeyChecking=no -i C:\Users\yanha\.ssh\id_rsa "E:\严浩睿的珍藏学习资料\大数据\cap\ex3\wheels\*" hadoop@121.36.41.238:/home/hadoop/wheels/
```

约 30MB，半分钟到一分钟传完（scp 成功时没有任何输出，是正常的）。

### 3.4 第三步：安装

把下面内容存为 `ex3_pip.sh` 执行（用 1.3 的 stdin 方式）：

```bash
#!/bin/bash
SP=~/.local/lib/python3.6/site-packages
cd /home/hadoop/wheels

# 1) 装除 Pillow 外的全部依赖（--no-deps 让 pip 别去解析依赖关系，老实装这一堆就行）
python3 -m pip install --user --no-index --find-links=/home/hadoop/wheels --no-deps \
  matplotlib numpy kiwisolver cycler pyparsing python-dateutil six 2>&1 | tail -3

# 2) Pillow 特殊处理：旧 pip 不认它的 manylinux2014 标签，直接手动解压 wheel 到 site-packages
#    （wheel 本质上就是 zip 包，解压位置就是 pip 该装的位置）
python3 -m zipfile -e "Pillow-8.4.0-cp36-cp36m-manylinux_2_17_x86_64.manylinux2014_x86_64.whl" "$SP"
ls "$SP" | grep -i -E "PIL|pillow"
```

### 3.5 第四步：验证（必须看到 MPL_SAVEFIG_OK）

```bash
cat > /tmp/mpl_test.py <<'PYEOF'
import matplotlib
matplotlib.use('Agg')          # 无图形界面服务器的关键开关，不能省
import matplotlib.pyplot as plt
fig, ax = plt.subplots(figsize=(8, 6))
ax.plot([2, 3, 4], [100.0, 40.0, 33.0])
ax.set_xlabel('k')
ax.set_ylabel('cost')
fig.savefig('/tmp/mpl_test.png')
print('MPL_SAVEFIG_OK', matplotlib.__version__)
PYEOF
python3 /tmp/mpl_test.py
```

看到 `MPL_SAVEFIG_OK 3.3.4` 且 `/tmp/mpl_test.png` 生成，才算真的装好。

> 小知识：`matplotlib.use('Agg')` 是必须的——服务器没有图形界面，默认后端会直接报错；Agg 是把图渲染到内存再存文件的后端。实验代码 kmeans.py 里也有这一行。

---

## 第 4 章 启动集群（顺序不能乱）

### 4.1 启动顺序与原理

HDFS 和 YARN 是 Spark 的地基（Spark 要读 HDFS 上的数据），所以必须先起 Hadoop 再起 Spark；Hadoop 内部先 HDFS 后 YARN：

```bash
#!/bin/bash
source ~/.bashrc 2>/dev/null
# ① HDFS：NameNode（master）+ DataNode（slave）+ SecondaryNameNode（master）
/usr/local/hadoop/sbin/start-dfs.sh
# ② YARN：ResourceManager（master）+ NodeManager（slave）
/usr/local/hadoop/sbin/start-yarn.sh
# ③ Spark：Master（master）
/usr/local/spark/sbin/start-master.sh
# ④ Spark：Worker（slave）——这个脚本会 SSH 到 slave01 上把 Worker 拉起来
/usr/local/spark/sbin/start-slaves.sh
sleep 25     # JVM 启动慢，等它 25 秒再验收
echo "==MASTER JPS=="
jps
echo "==SLAVE JPS=="
ssh -o BatchMode=yes -o ConnectTimeout=5 slave01 'jps'
```

### 4.2 验收标准（7 个进程，一个不能少）

**master 上 `jps` 应该有 4 个：**

| 进程 | 角色 |
|---|---|
| NameNode | HDFS 名字节点，管文件系统的元数据 |
| SecondaryNameNode | 定期合并编辑日志，辅助 NameNode |
| ResourceManager | YARN 资源总管 |
| Master | Spark 集群总管 |

**slave01 上 `jps` 应该有 3 个：**

| 进程 | 角色 |
|---|---|
| DataNode | HDFS 数据节点，真正存数据块 |
| NodeManager | YARN 单节点资源管理 |
| Worker | Spark 单节点工作进程，里面跑 Executor |

> 提示：如果输出 `namenode running as process xxx. Stop it first.`，说明集群**已经在运行**（之前启过），不用管，直接验收即可。

### 4.3 Web UI 对照表（浏览器直接开，http 不是 https）

| 界面 | 地址 | 看什么 |
|---|---|---|
| Spark Master | http://121.36.41.238:8080 | Workers、Running/Completed Applications |
| HDFS NameNode | http://121.36.41.238:50070 | Overview（集群 ID、Live Nodes） |
| YARN RM | http://121.36.41.238:8088 | Cluster Metrics、Nodes |
| Spark Worker | http://120.46.86.255:8081 | Running Executors |
| NodeManager | http://120.46.86.255:8042 | Node 健康状态 |

---

## 第 5 章 准备 HDFS 数据

### 5.1 建目录、传数据、验证

```bash
#!/bin/bash
source ~/.bashrc 2>/dev/null
# 等 HDFS 退出安全模式（刚启动时 NameNode 有 30 秒左右只读安全模式）
/usr/local/hadoop/bin/hdfs dfsadmin -safemode get        # 应输出 Safe mode is OFF

# 建 HDFS 目录（注意路径，代码里要一致）
/usr/local/hadoop/bin/hadoop fs -mkdir -p /ex/ex3dataset

# 两台机器都建本地工作目录（driver 在 master 写图，slave 也建一份是因为 Executor 可能需要）
mkdir -p /home/hadoop/Experiment/Ex3_KMeansI/src /home/hadoop/Experiment/Ex3_KMeansI/results
ssh -o BatchMode=yes -o ConnectTimeout=5 slave01 'mkdir -p /home/hadoop/Experiment/Ex3_KMeansI/src /home/hadoop/Experiment/Ex3_KMeansI/results'

# 上传数据（iris.data 要从本地电脑先 scp 到 master 的 src 目录，见下）
/usr/local/hadoop/bin/hadoop fs -put -f /home/hadoop/Experiment/Ex3_KMeansI/src/iris.data /ex/ex3dataset

# 验证：能看到 4551 字节的 iris.data
/usr/local/hadoop/bin/hadoop fs -ls -R /
```

上传前先把数据文件和代码文件传到 master 的 `src` 目录（在自己电脑上跑）：

```powershell
scp -o BatchMode=yes -o StrictHostKeyChecking=no -i C:\Users\yanha\.ssh\id_rsa "E:\严浩睿的珍藏学习资料\大数据\cap\ex3\iris.data" "E:\严浩睿的珍藏学习资料\大数据\cap\ex3\iris.py" "E:\严浩睿的珍藏学习资料\大数据\cap\ex3\kmeans.py" hadoop@121.36.41.238:/home/hadoop/Experiment/Ex3_KMeansI/src/
```

**验证标准**：`hdfs fs -ls -R /` 里必须有一行：

```
-rw-r--r--   1 hadoop supergroup       4551 ... /ex/ex3dataset/iris.data
```

`hadoop fs -cat /ex/ex3dataset/iris.data | head -3` 应看到 `5.1,3.5,1.4,0.2,Iris-setosa` 这样的内容。

> ⚠️ 第一个 put 可能要等 1~2 分钟才返回（公网 DataNode 路径 + JVM 启动），不是卡死，耐心等。

---

## 第 6 章 编写代码

### 6.1 目录结构（⚠️ 这里栽过跟头，认真看）

```
/home/hadoop/Experiment/Ex3_KMeansI/
├── iris.py          ← 主程序，必须在根目录！
├── kmeans.py        ← 封装类，必须在根目录！
├── src/
│   └── iris.data    ← 数据集放这里
└── results/
    ├── k_cost.png   ← 运行后生成
    └── spark_run.log
```

**为什么 iris.py 必须在根目录？** 指导书的 spark-submit 命令写的是 `/home/hadoop/Experiment/Ex3_KMeansI/iris.py`。我一开始把 py 文件放在 `src/` 里，提交后报 `python3.6: can't open file '.../iris.py': [Errno 2]`。src 里放好用的副本也行，但根目录必须有一份。如果已经放错了，修复命令：

```bash
cp /home/hadoop/Experiment/Ex3_KMeansI/src/iris.py /home/hadoop/Experiment/Ex3_KMeansI/src/kmeans.py /home/hadoop/Experiment/Ex3_KMeansI/
```

### 6.2 iris.py（主程序：读数据 + 串流程）

```python
from pyspark.sql import Row
from pyspark.ml.linalg import Vectors
from pyspark import SparkConf, SparkContext
from pyspark.sql import SparkSession
from kmeans import Kmeans

DATAPATH = 'hdfs://master:9000/ex/ex3dataset/iris.data'
SAVAPATH = '/home/hadoop/Experiment/Ex3_KMeansI/results/'

conf = SparkConf().setAppName("ex3").setMaster("spark://master:7077")
sc = SparkContext(conf=conf)
sc.setLogLevel("WARN")
spark = SparkSession(sc)

def getDF():
    """读取数据并过滤空行，返回 DataFrame"""
    rawData = sc.textFile(DATAPATH).filter(lambda ele: ele.strip() != '')
    dataDF = rawData.map(lambda line: line.split(',')) \
                    .map(lambda p: Row(features=Vectors.dense(
                        float(p[0]), float(p[1]), float(p[2]), float(p[3])))) \
                    .toDF()
    return dataDF

def f(x):
    rel = {}
    rel['features'] = Vectors.dense(float(x[0]), float(x[1]), float(x[2]), float(x[3]))
    return rel

def main():
    dataDF = getDF()
    km = Kmeans()
    km.searchK(SAVAPATH, dataDF, 2, 12)
    km.printResults(dataDF, best_k=3)

if __name__ == "__main__":
    main()
```

**逐段解释：**

- `DATAPATH`：HDFS 上的数据路径，**必须和第 5 章上传的位置一致**
- `setAppName("ex3")`：应用名，Web UI 的 Completed Applications 里显示的就是它
- `setMaster("spark://master:7077")`：告诉 Spark 提交到 Standalone 集群（而不是 local 本地模式）
- `setLogLevel("WARN")`：把 INFO 日志关掉，不然输出被刷屏
- `getDF()`：`textFile` 读 HDFS → `filter` 过滤空行 → 第一层 `map` 按逗号切分 → 第二层 `map` 把每行包成 `Row(features=Vectors.dense(4个float))` → `toDF()` 变成 DataFrame。**物种名那一列直接丢掉**，聚类只用 4 个数值特征
- `f()`：指导书模板里的工具函数（RDD 版转 Vector），本主流程没用到，但保留原样
- `main()`：先 `searchK(SAVAPATH, dataDF, 2, 12)` 试算 k=2 到 11 的所有代价并存图，再 `printResults(dataDF, best_k=3)` 用 k=3 打印预测

### 6.3 kmeans.py（封装 Kmeans 类：找 K + 打印结果）

```python
import matplotlib
matplotlib.use('Agg')          # 无图形界面的服务器必须用 Agg，否则 pyplot 报错
import matplotlib.pyplot as plt
from pyspark.ml.clustering import KMeans

class Kmeans:
    def searchK(self, SAVAPATH, dataDF, k_min, k_max):
        k_range = range(k_min, k_max)
        costs = []
        for k in k_range:
            kmeansModel = KMeans().setK(k) \
                .setFeaturesCol('features') \
                .setPredictionCol('prediction') \
                .fit(dataDF)
            try:
                costk = kmeansModel.computeCost(dataDF)
            except Exception:
                costk = kmeansModel.summary.trainingCost
            costs.append(costk)

        fig, ax = plt.subplots(1, 1, figsize=(8, 6))
        ax.plot(k_range, costs)
        ax.set_xlabel('k')
        ax.set_ylabel('cost')
        plt.savefig(SAVAPATH + 'k_cost.png')
        plt.close(fig)
        print("costs:", list(zip(list(k_range), costs)))

    def printResults(self, dataDF, best_k, end=50):
        kmeansModel = KMeans().setK(best_k) \
            .setFeaturesCol('features') \
            .setPredictionCol('prediction') \
            .fit(dataDF)
        resDF = kmeansModel.transform(dataDF)
        resList = resDF.select('features', 'prediction').collect()
        for item in resList[:end]:
            print(str(item[0]) + ' is predicted as cluster' + str(item[1]))
```

**逐段解释：**

- `searchK`：循环 k=2..11，每个 k 用 `KMeans().fit(dataDF)` 训练一个模型，`computeCost` 算出代价（所有样本到其簇质心的距离平方和），收集到 `costs` 列表。`try/except` 是兼容写法：某些版本没有 `computeCost` 时退回 `summary.trainingCost`
- 画图部分：`plt.subplots(1, 1, figsize=(8, 6))` 建 8×6 英寸画布，画 k-cost 折线，存成 `k_cost.png`
- `printResults`：用最佳 k（=3）重新 fit，`transform` 给每条样本打上 prediction 标签，`collect()` 拉回 driver，打印前 50 条

### 6.4 把代码放上服务器

```powershell
scp -o BatchMode=yes -o StrictHostKeyChecking=no -i C:\Users\yanha\.ssh\id_rsa "E:\严浩睿的珍藏学习资料\大数据\cap\ex3\iris.py" "E:\严浩睿的珍藏学习资料\大数据\cap\ex3\kmeans.py" hadoop@121.36.41.238:/home/hadoop/Experiment/Ex3_KMeansI/
```

（如果之前传到 src 了，按 6.1 的 cp 命令复制到根目录。）

---

## 第 7 章 提交运行（spark-submit）

### 7.1 提交命令

在 master 上执行（用 hadoop 用户）：

```bash
cd /usr/local/spark
bin/spark-submit --master spark://master:7077 \
  --py-files /home/hadoop/Experiment/Ex3_KMeansI/kmeans.py \
  --executor-memory 1G \
  /home/hadoop/Experiment/Ex3_KMeansI/iris.py
```

**逐参数解释：**

| 参数 | 含义 |
|---|---|
| `--master spark://master:7077` | 提交到 Standalone 集群的 Master（7077 是它的端口）。如果写 `local` 就是单机模式，那才叫没做分布式 |
| `--py-files .../kmeans.py` | 把 kmeans.py 分发给所有 Executor。因为 iris.py 里 `from kmeans import Kmeans`，Executor 上也要能 import 到它 |
| `--executor-memory 1G` | 每个 Executor 给 1GB 堆内存（机器总共 3GB，1G 是稳妥值） |
| 最后一个是主程序 | Python 应用的入口就是主 .py 文件本身，不需要 `--class`（那是 Java/Scala 才用的） |

### 7.2 运行要多久、会发生什么

- 前 40~60 秒：driver 启动、向 Master 注册、Master 让 slave01 起 Executor，日志里会出现 `Registered executor ... (120.46.86.255:xxxxx) with ID 0`——**这行证明 Executor 真的跑在从节点上**
- 之后约 8~9 分钟：searchK 循环训练 10 个 KMeans 模型（k=2..11），每个模型几十个 stage，单核慢慢跑。期间日志很安静是正常的（代码里设了 WARN 级）
- 最后：打印 `costs: [...]` 一行 + 50 条 `... is predicted as clusterN`，生成 `results/k_cost.png`

### 7.3 想边跑边留日志可以这样

```bash
cd /usr/local/spark
bin/spark-submit --master spark://master:7077 \
  --py-files /home/hadoop/Experiment/Ex3_KMeansI/kmeans.py \
  --executor-memory 1G \
  /home/hadoop/Experiment/Ex3_KMeansI/iris.py 2>&1 | tee /home/hadoop/Experiment/Ex3_KMeansI/results/spark_run.log
```

`tee` 让输出同时进终端和文件，断了也能回头查。

---

## 第 8 章 看结果、做分析

### 8.1 成功的三个标志

1. **日志里有 costs 行**，形如：

```
costs: [(2, 152.36870647734048), (3, 78.94084142614622), (4, 57.4732732654947), (5, 53.46677179487068), (6, 45.86215279326039), (7, 41.08740054944978), (8, 36.06904654282799), (9, 34.7196499999997), (10, 32.6093444444449), (11, 28.107356268877865)]
```

2. **50 条预测**，形如 `[5.1,3.5,1.4,0.2] is predicted as cluster1`（前 50 条样本全是 setosa，全聚到 cluster1，正确）
3. **results/k_cost.png 生成**（约 19KB）

### 8.2 怎么分析拐点（报告的核心论点）

把相邻 k 的降幅算出来：

| k | cost | 比上一个 k 降了多少 |
|---|---|---|
| 2 | 152.37 | — |
| 3 | 78.94 | **↓ 48%（最陡）** |
| 4 | 57.47 | ↓ 27% |
| 5 | 53.47 | ↓ 7% |
| 6 | 45.86 | ↓ 14% |
| … | … | 越来越小 |
| 11 | 28.11 | — |

**k=2→3 是断崖式下降，k=3 之后明显变缓**——曲线在 k=3 处出现"肘点"，所以最佳 K=3。这与 Iris 数据集本来就只有 3 个亚种完全吻合，实验自洽。

### 8.3 验证"确实是分布式跑的"

| 证据 | 在哪看 |
|---|---|
| Executor 注册在 slave01 | 运行日志里的 `Registered executor ... (120.46.86.255:...)` |
| Spark Master 8080 | Completed Applications 里有 `ex3`（用户 hadoop） |
| Spark Worker 8081 | ex3 的 Executor 列表（Finished/Running） |
| HDFS NameNode 5000 | Overview 里 Live Nodes=1、集群 ID（原始集群是 `CID-caba2e24-ae9f-47d3-b7dd-272cbd819d30`） |
| YARN 8088 /cluster/nodes | Active Nodes=1，slave01 RUNNING |

---

## 第 9 章 截图清单（写报告用，共 15 张）

| # | 内容 | 怎么截 |
|---|---|---|
| 1 | 服务器真实控制台登录界面 | 华为云控制台 VNC，`ecs-master login:` 画面 |
| 2 | master jps（4 进程）+ slave jps（3 进程） | 终端里跑 `jps` 和 `ssh slave01 jps` |
| 3 | HDFS 上传 iris.data + 验证 4551 字节 | `hadoop fs -put -f ...` 后 `hadoop fs -ls /ex/ex3dataset` |
| 4 | slave matplotlib 版本 + HDFS 目录 + results | 一条检查脚本一次跑完 |
| 5 | iris.py 源码 | `cat -n iris.py` |
| 6 | kmeans.py 源码 | `cat -n kmeans.py` |
| 7 | spark-submit 提交命令 | `cat -n ex3_run_spark.sh`（或直接敲命令的终端） |
| 8 | 运行输出（50 条预测 + results 目录） | 作业跑完的终端画面 |
| 9 | costs 数值行 | `grep 'costs:' spark_run.log` |
| 10 | k_cost.png 曲线 | 把图从服务器拉回本地用看图工具打开 |
| 11-15 | 五个 Web UI | 浏览器直接开 8080/8081/8088/50070/8042 |

拉图回本地：

```powershell
scp -o BatchMode=yes -o StrictHostKeyChecking=no -i C:\Users\yanha\.ssh\id_rsa hadoop@121.36.41.238:/home/hadoop/Experiment/Ex3_KMeansI/results/k_cost.png "E:\严浩睿的珍藏学习资料\大数据\cap\ex3\"
```

---

## 第 10 章 常见问题速查表（都是我实际撞过的）

| 现象 | 原因 | 解法 |
|---|---|---|
| pip 装 matplotlib 卡十几分钟不动 | 服务器连外网镜像极慢 | 别等，杀掉 pip，改用第 3 章的"本地下载 wheel + 上传安装" |
| `Could not find a version that satisfies the requirement pillow` | pip 9.0.3 不认 manylinux2014 标签 | 不 rename、不换源，直接 `python3 -m zipfile -e <Pillow.whl> ~/.local/lib/python3.6/site-packages` |
| `python3.6: can't open file '.../iris.py'` | py 文件放在了 src/ 子目录 | `cp src/iris.py src/kmeans.py .` 复制到 Ex3_KMeansI 根目录 |
| 第一次 put 卡住 1~2 分钟 | 公网 DataNode + JVM 启动慢 | 不是故障，等；确认 HDFS 已退出安全模式 |
| `namenode running as process xxx. Stop it first.` | 集群已经在跑 | 不用重起，直接 jps 验收 |
| 远程命令里的 `$VAR` 变成空、引号错乱 | PowerShell 双引号提前展开 | 命令写进 .sh 文件，用 `Get-Content -Raw x.sh \| ssh ... 'bash -s'` 执行 |
| CloudShell 一直"连接远程服务器" | 上一个 CloudShell 会话没关 | 关掉旧标签页再开，或直接用本地 SSH |
| `jps` 只有 Jps | 集群没启 | 按第 4 章顺序启动 |
| 输出里出现 `WARN netlib.BLAS: Failed to load` | 没有原生 BLAS 库，退回纯 Java 实现 | **正常现象**，不影响结果，只是算得慢点 |
| 作业跑了 10 分钟还没动静 | 正常！10 个 KMeans 模型单核就要跑这么久 | 看 slave 的 Executor 日志确认在推进：`tail /usr/local/spark/work/app-*/0/stderr` |

---

## 第 11 章 写报告（模板结构速成）

- 模板：`E:\严浩睿的珍藏学习资料\大数据\实验报告模板.docx`
- 表头填：实验题目 `实验三  KMeans & Spark 分布式实践`；年级专业/姓名/时间/地点用 `（请填写）` 占位；实验性质保持 `☑综合性`
- 四章：一、实验目的 / 二、实验项目内容 / 三、实验过程或算法（源程序）/ 四、实验结果及分析和（或）源程序调试过程
- 格式：正文宋体 12pt、1.5 倍行距、首行缩进 2 字符；章节标题黑体
- 每张图：嵌入型、水平居中、宽 14.3cm（等比缩放），图下题注 `图N  说明`，连续编号，正文用"如图N所示"引用
- 生成脚本可参考 `E:\严浩睿的珍藏学习资料\大数据\cap\ex3\build_report_ex3.py`（python-docx，和实验一同一套写法）

---

## 附：一页纸命令速查（假设环境已就绪）

```bash
# 连接
ssh -o BatchMode=yes -o StrictHostKeyChecking=no -i C:\Users\yanha\.ssh\id_rsa hadoop@121.36.41.238

# 启动集群（master 上，hadoop 用户）
source ~/.bashrc
/usr/local/hadoop/sbin/start-dfs.sh && /usr/local/hadoop/sbin/start-yarn.sh
/usr/local/spark/sbin/start-master.sh && /usr/local/spark/sbin/start-slaves.sh
jps                                    # master: NameNode/SecondaryNameNode/ResourceManager/Master
ssh slave01 jps                        # slave:  DataNode/NodeManager/Worker

# 数据
/usr/local/hadoop/bin/hadoop fs -mkdir -p /ex/ex3dataset
/usr/local/hadoop/bin/hadoop fs -put -f /home/hadoop/Experiment/Ex3_KMeansI/src/iris.data /ex/ex3dataset
/usr/local/hadoop/bin/hadoop fs -ls -R /

# 提交
cd /usr/local/spark
bin/spark-submit --master spark://master:7077 \
  --py-files /home/hadoop/Experiment/Ex3_KMeansI/kmeans.py \
  --executor-memory 1G \
  /home/hadoop/Experiment/Ex3_KMeansI/iris.py

# 结果
ls -la /home/hadoop/Experiment/Ex3_KMeansI/results/     # k_cost.png 在这里
```
