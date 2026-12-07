# 实验三交接 Prompt（可直接复制粘贴给另一个 harness）

你要接管一套已在华为云上搭好的 Hadoop 2.8.5 + Spark 2.4.4 双节点集群，完成《大数据架构与技术》课程**实验三：KMeans & Spark 分布式实践**，并产出 Word 实验报告。全程必须使用**真实截图**（真实终端/真实浏览器截屏），绝对禁止渲染、绘图、伪造终端界面。

---

## 一、先看当前真实状态（2026-11-18 实测，必须先处理）

| 项目 | 状态 |
|---|---|
| master 121.36.41.238 | **整机不可达**：22/8080/8088/50070/9000/7077 全部超时，ping 不通。判断为 ECS 已关机或公网 IP 变更 |
| slave01 120.46.86.255 | 可达，SSH 免密正常；eth0=192.168.0.19/24；Hadoop 2.8.5、Spark 2.4.4、matplotlib 3.3.4 已装 |
| slave 上进程 | `jps` 只有 Jps，DataNode/NodeManager/Worker **均未运行**（集群是停的） |
| Ex3 目录 | `/home/hadoop/Experiment/` 下只有 Ex2_WordCount，**没有 Ex3_KMeansI 目录**，HDFS 里也没有 iris 数据 |
| iris 数据集 | 已备好：`E:\严浩睿的珍藏学习资料\大数据\cap\ex3\iris.data`（150 行、4551 字节，UCI 原版格式：4 个浮点 + 物种名，逗号分隔，无表头） |

**第一步必须做的事：**
1. 登录华为云控制台 → 弹性云服务器 → 找到 master 实例（原公网 IP 121.36.41.238），确认是否处于「关机」状态，若是则开机。
2. 开机后确认它的弹性公网 IP 是否仍是 121.36.41.238。若变了，两台机器的 `/etc/hosts` 都要同步改（见第三节的 hosts 规则），然后重启集群。
3. 若该实例已被释放/删除：优先按原配置重建一台（配置见第三、四节），新集群需要重新 `hdfs namenode -format`（**只对全新集群才可以 format**）。
4. 安全组：两台都必须绑定放通全部端口的规则（原为 `Sys-FullAccess`）。若重建实例，要重新绑定。

---

## 二、访问凭据与连接方式

**本地密钥（已授权到两台机器的 hadoop 用户）**
- 私钥：`C:\Users\yanha\.ssh\id_rsa`
- 公钥：`C:\Users\yanha\.ssh\id_rsa.pub`（注释 yanhaoruiruihaoyan@163.com）

**免密连接命令（Windows PowerShell 本机执行）**
```
ssh -o BatchMode=yes -o StrictHostKeyChecking=no -i C:\Users\yanha\.ssh\id_rsa hadoop@121.36.41.238
ssh -o BatchMode=yes -o StrictHostKeyChecking=no -i C:\Users\yanha\.ssh\id_rsa hadoop@120.46.86.255
```

**密码（备用）**
- master 的 root：`406144885yY!`（paramiko/ssh 可用）
- master 的 hadoop 用户：`123456`
- slave 的 hadoop 密码未知，用密钥登录即可

**免密关系现状**
- 本地 Windows → master/slave01：已通（两台 `~hadoop/.ssh/authorized_keys` 都含本地公钥）
- master → slave01：已通（master 上 hadoop 的 `id_rsa.pub` 已加入 slave 的 authorized_keys）
- master → master（localhost）：已通（本机公钥已加入自己的 authorized_keys）

**Windows 上用 PowerShell 远程执行的两个坑**
1. 双引号里的 `$JAVA_HOME`、`$f` 等会被**本地 PowerShell 提前展开成空**。含 `$` 的远程命令必须用**单引号**包裹整体命令，或改用命令文件方式。
2. master 曾出现 `sshd_config` 第 50 行 `PubkeyAuthentication no` 导致免密失效，改回 `yes` 并 `systemctl restart sshd` 后恢复。若免密突然失效，先查这一行。

---

## 三、环境清单（关键事实）

| 项目 | 值 |
|---|---|
| 系统 | CentOS Linux 8.2.2004（**不是**指导书写的 7.6） |
| yum 源 | 阿里云 centos-vault 归档 8.2.2004（CentOS 8 已 EOL，用 7 的源必报错） |
| Java | openjdk 1.8；master 为 1.8.0_272，slave 为 1.8.0_312；软链 `/usr/lib/jvm/java-1.8.0-openjdk` |
| Python | 3.6.8；**master 有 `python` 别名，slave 只有 `python3`** |
| Hadoop | 2.8.5，安装于 `/usr/local/hadoop`，PID 目录 `/usr/local/hadoop/pids` |
| Spark | 2.4.4（without-hadoop 包），安装于 `/usr/local/spark`，py4j 0.10.7，Scala 2.11.12 |
| 配置目录 | `/usr/local/hadoop/etc/hadoop/`、`/usr/local/spark/conf/` |
| 防火墙 | firewalld 已关闭 |
| 规格（slave 实测） | 2 vCPU / 3 GB 内存 / 40 GB 磁盘（剩余 33 GB） |

**网络铁律（已反复验证，不要重试）**
- 两台同属 VPC `192.168.0.0/24`，但**内网双向不通**：`No route to host`，防火墙已关、安全组全放行仍不通（云网络层隔离）。
- 因此一切跨节点通信走**公网 IP + 主机名**。
- `/etc/hosts` 规则：**本机写内网 IP，对方写公网 IP**。
  - master：`192.168.0.185 master` + `121.36.41.238 slave01`
  - slave：`192.168.0.19 slave01` + `121.36.41.238 master`
- ⚠️ slave 现有 hosts 写成 `slave01# 本机写内网IP`（注释紧贴主机名、无空格），`getent hosts slave01` 会解析成 IPv6 链路本地地址。建议改成 `slave01  # 本机写内网IP`（加空格），并确认 `getent hosts slave01` 返回 `192.168.0.19`。

---

## 四、配置文件全文（可直接复制还原）

### 4.1 `/usr/local/hadoop/etc/hadoop/core-site.xml`
```xml
<?xml version="1.0" encoding="UTF-8"?>
<?xml-stylesheet type="text/xsl" href="configuration.xsl"?>
<configuration>
    <property>
        <name>fs.defaultFS</name>
        <value>hdfs://master:9000</value>
    </property>
    <property>
        <name>hadoop.tmp.dir</name>
        <value>/usr/local/hadoop/tmp</value>
    </property>
</configuration>
```

### 4.2 `/usr/local/hadoop/etc/hadoop/hdfs-site.xml`
```xml
<?xml version="1.0" encoding="UTF-8"?>
<?xml-stylesheet type="text/xsl" href="configuration.xsl"?>
<configuration>
    <property>
        <name>dfs.replication</name>
        <value>1</value>
    </property>
    <property>
        <name>dfs.namenode.name.dir</name>
        <value>file:/usr/local/hadoop/tmp/dfs/name</value>
    </property>
    <property>
        <name>dfs.datanode.data.dir</name>
        <value>file:/usr/local/hadoop/tmp/dfs/data</value>
    </property>
    <property>
        <name>dfs.client.use.datanode.hostname</name>
        <value>true</value>
    </property>
    <property>
        <name>dfs.datanode.use.datanode.hostname</name>
        <value>true</value>
    </property>
    <property>
        <name>dfs.datanode.hostname</name>
        <value>slave01</value>
    </property>
    <property>
        <name>dfs.namenode.secondary.http-address</name>
        <value>master:50090</value>
    </property>
</configuration>
```
> ⚠️ 三个 `use.datanode.hostname` / `dfs.datanode.hostname` **必须保留**。公网环境下如果 DataNode 只宣告内网 IP，客户端会连不上 DataNode，表现为 `cat`/`put` 卡住或报 `Could not obtain block`。

### 4.3 `/usr/local/hadoop/etc/hadoop/mapred-site.xml`
```xml
<?xml version="1.0" encoding="UTF-8"?>
<?xml-stylesheet type="text/xsl" href="configuration.xsl"?>
<configuration>
    <property>
        <name>mapreduce.framework.name</name>
        <value>yarn</value>
    </property>
    <property>
        <name>mapreduce.application.classpath</name>
        <value>$HADOOP_MAPRED_HOME/share/hadoop/mapreduce/*:$HADOOP_MAPRED_HOME/share/hadoop/mapreduce/lib/*</value>
    </property>
</configuration>
```

### 4.4 `/usr/local/hadoop/etc/hadoop/yarn-site.xml`
```xml
<?xml version="1.0" encoding="UTF-8"?>
<configuration>
    <property>
        <name>yarn.nodemanager.aux-services</name>
        <value>mapreduce_shuffle</value>
    </property>
    <property>
        <name>yarn.resourcemanager.hostname</name>
        <value>master</value>
    </property>
    <property>
        <name>yarn.log-aggregation-enable</name>
        <value>true</value>
    </property>
</configuration>
```

### 4.5 `/usr/local/hadoop/etc/hadoop/slaves`
```
slave01
```

### 4.6 `~/.bashrc`（hadoop 用户，两台都要有；路径按各机实际 JDK 版本）
```bash
export JAVA_HOME=/usr/lib/jvm/java-1.8.0-openjdk-1.8.0.272.b10-1.el8_2.x86_64   # slave 为 1.8.0.312.b07-2.el8_5.x86_64
export HADOOP_HOME=/usr/local/hadoop
export PATH=$HADOOP_HOME/bin:$HADOOP_HOME/sbin:$PATH
export SPARK_HOME=/usr/local/spark
export PYSPARK_PYTHON=python3      # master 可用 python3.6，slave 只有 python3
export PYTHONPATH=$SPARK_HOME/python:$SPARK_HOME/python/lib/py4j-0.10.7-src.zip:$PYTHONPATH
export PATH=$SPARK_HOME/bin:$PATH
```
> 改完要 `source ~/.bashrc`。注意 SSH 非交互执行时 `.bashrc` 未必自动加载，必要时在命令前显式 `source ~/.bashrc`。

### 4.7 `/usr/local/spark/conf/spark-env.sh`（master）
```bash
export JAVA_HOME=/usr/lib/jvm/java-1.8.0-openjdk
export HADOOP_HOME=/usr/local/hadoop
export HADOOP_CONF_DIR=/usr/local/hadoop/etc/hadoop
export SPARK_MASTER_HOST=master
export SPARK_MASTER_PORT=7077
export SPARK_WORKER_CORES=1
export SPARK_WORKER_MEMORY=1g
export SPARK_LOCAL_IP=master
export SPARK_PUBLIC_DNS=master
export SPARK_DIST_CLASSPATH=$(/usr/local/hadoop/bin/hadoop classpath)
```

### 4.8 `/usr/local/spark/conf/spark-env.sh`（slave）
```bash
export JAVA_HOME=/usr/lib/jvm/java-1.8.0-openjdk
export HADOOP_HOME=/usr/local/hadoop
export HADOOP_CONF_DIR=/usr/local/hadoop/etc/hadoop
export SPARK_MASTER_HOST=master
export SPARK_MASTER_PORT=7077
export SPARK_WORKER_CORES=1
export SPARK_WORKER_MEMORY=1g
export SPARK_LOCAL_IP=slave01
export SPARK_PUBLIC_DNS=slave01
export SPARK_DIST_CLASSPATH=$(/usr/local/hadoop/bin/hadoop classpath)
```

### 4.9 `/usr/local/spark/conf/slaves`
```
slave01
```

---

## 五、启停与验证（顺序不能乱）

**启动**
```bash
# 1) HDFS + YARN
/usr/local/hadoop/sbin/start-dfs.sh
/usr/local/hadoop/sbin/start-yarn.sh
# 2) Spark
/usr/local/spark/sbin/start-master.sh
/usr/local/spark/sbin/start-slaves.sh
```

**停止**
```bash
/usr/local/spark/sbin/stop-all.sh
/usr/local/hadoop/sbin/stop-yarn.sh
/usr/local/hadoop/sbin/stop-dfs.sh
```

**用 hadoop 用户执行**（用 root 执行会因 HDFS 目录属主不对而失败）。

**验收进程**
- master `jps`：`NameNode`、`SecondaryNameNode`、`ResourceManager`、`Master`（4 个）
- slave01 `jps`：`DataNode`、`NodeManager`、`Worker`（3 个）

**Web UI（http，不是 https）**
- Spark Master：http://121.36.41.238:8080
- HDFS NameNode：http://121.36.41.238:50070
- YARN RM：http://121.36.41.238:8088
- Spark Worker：http://120.46.86.255:8081
- NodeManager：http://120.46.86.255:8042

**HDFS 故障排查基线（原集群真实 ID，重启后用来判断是否同一集群）**
- clusterID：`CID-caba2e24-ae9f-47d3-b7dd-272cbd819d30`
- NameNode namespaceID：`1786782895`
- blockpoolID：`BP-1347635080-192.168.0.185-1793796715483`
> 重启后若 DataNode 起不来，看 `hdfs-site` 的 DataNode 日志是否报 clusterID 不一致。**绝不要为了"修好"而执行 `hdfs namenode -format`**——那会清空 namespace，DataNode 全部失联。

---

## 六、实验三具体要求（来自 Ex3_KMeans聚类.pdf）

**任务**：用 Iris 数据集做 KMeans 聚类，把同种鸢尾花聚为一簇；输出 k-cost 折线图，找出拐点即最佳 k；打印每条样本的聚类预测。

**前置准备**
1. 两台机都装 matplotlib（slave 已装 3.3.4；master 需确认，没有就 `sudo pip3 install matplotlib -i https://pypi.tuna.tsinghua.edu.cn/simple`）。
2. 建 HDFS 目录并上传数据（注意：**用代码里一致的路径 `/ex/ex3dataset`**）：
```bash
cd /usr/local/hadoop
./bin/hadoop fs -mkdir -p /ex/ex3dataset
./bin/hadoop fs -put /home/hadoop/Experiment/Ex3_KMeansI/src/iris.data /ex/ex3dataset
./bin/hadoop fs -ls -R /
```
   期望看到 `-rw-r--r-- 1 hadoop supergroup 4551 ... /ex/ex3dataset/iris.data`。
3. 建本地目录（两台都建，driver 在 master 写图）：
```bash
mkdir -p /home/hadoop/Experiment/Ex3_KMeansI/src /home/hadoop/Experiment/Ex3_KMeansI/results
```

**代码文件（放在 `/home/hadoop/Experiment/Ex3_KMeansI/`）**

`iris.py`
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

`kmeans.py`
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

**提交运行**
```bash
cd /usr/local/spark
bin/spark-submit --master spark://master:7077 \
  --py-files /home/hadoop/Experiment/Ex3_KMeansI/kmeans.py \
  --executor-memory 1G \
  /home/hadoop/Experiment/Ex3_KMeansI/iris.py
```
期望：任务全部在 slave 的 Executor 上执行，末尾打印若干 `[...] is predicted as cluster1/0/2`，并在 master 生成 `/home/hadoop/Experiment/Ex3_KMeansI/results/k_cost.png`。

**结果分析要点**
- k-cost 曲线在 **k=3** 处出现第一次明显拐角（k=3 之前快速下降，之后趋缓），故最佳 k=3；Iris 本身只有 3 个亚种，结论吻合。
- 配套截图：`k_cost.png` 用看图工具/浏览器打开截图（这是"实验结果"的核心图）。

**已知报错及处理**
- `An error occurred while trying to connect to the Java server (127.0.0.1:42523)`：先 `stop-all.sh` 关 Spark，再关 Hadoop，然后按第五节顺序重启；仍不行重启 master 实例再启动。
- `Could not obtain block` / `put` 卡住：检查 hdfs-site 三个 datanode hostname 配置与 slave 的 8081/50010 端口放通。

---

## 七、真实截图规范（这是硬性要求）

用户明确拒绝"渲染/画出来的终端图"，必须是**真实屏幕截屏**。

**首选**：`computer_use_tool`（plane="cu"）控制真实桌面。
若报 `gui_session_task_terminal` 无法启动 GUI 会话，**改用 Pillow 对真实屏幕截屏**（本机已装 Pillow）：
```powershell
python -c "from PIL import ImageGrab; ImageGrab.grab().save(r'E:\严浩睿的珍藏学习资料\大数据\cap\shots\ex3\m01_xxx.png')"
```

**已验证可用的截图工作流**
1. `Start-Process wt` 或 `cmd`，在真实窗口里 `ssh` 到 master，保持交互式会话（会出现真实 Linux 提示符）。
2. 命令写入 `.cmd` 文件（`E:\...\cap\cmd\`），用 `Get-Content -Raw` 读到剪贴板再粘贴到窗口，**末尾不要带回车**，再单独发 Enter。这样能避免 PowerShell 把 `$JAVA_HOME` 展开成空。
3. 截图前必须把目标窗口拉到前台：
   - `cap\activate_term2.ps1`（用 AttachThreadInput 绕过前台锁定，可靠）
   - `cap\maximize_term.ps1`（发 SW_MAXIMIZE 最大化）
   - 普通 `AppActivate` 常失败，别只用它。
4. JVM 类命令（`hadoop version`、`spark-submit`、`jps`、`hdfs dfs`、`java -version`）启动慢，**等 10–20 秒再截**，必要时同一画面补截一张。
5. 每截一张就用 `Read` 打开图片核对：内容对、无弹窗遮挡、不是豆包窗口。
6. 浏览器截图：先 `Start-Process` 打开真实 Edge，等 8–10 秒，激活窗口并最大化；Edge 会弹"翻译英语页面？"浮窗，先 `AppActivate` 再 `SendKeys("{ESC}")` 关掉后重截。

**建议截图清单（实验三，约 15 张，命名 m/s/w + 序号）**
- master：`jps`、`hdfs dfs -ls -R /`、`hdfs dfs -cat`/`-put`、`iris.py` 源码、`kmeans.py` 源码、`spark-submit` 提交与输出、`ls results`、`k_cost.png` 打开图
- slave：`jps`（三进程）、`python3 -c "import matplotlib"` 版本
- Web：Spark Master 8080（Completed Applications 里有 ex3）、Spark Worker 8081、YARN 8088
- 截图统一存 `E:\严浩睿的珍藏学习资料\大数据\cap\shots\ex3\`（新建目录）

---

## 八、报告撰写

**模板**：`E:\严浩睿的珍藏学习资料\大数据\实验报告模板.doc`（已转换版 `实验报告模板.docx`，可直接用 python-docx 打开）。
**格式参考**：`E:\严浩睿的珍藏学习资料\大数据\实验一_环境搭建_实验报告.docx`（已完成，含 31 张真实截图，可直接照搬排版风格）。
**输出**：`E:\严浩睿的珍藏学习资料\大数据\实验三_KMeans聚类_实验报告.docx`，最后用 `present_files` 交付，`name` 带 `.docx` 后缀。

**模板结构**（表格 9 行）：表头（年级专业班级/姓名/实验题目/实验时间/实验地点/成绩/实验性质/教师评价）+ 四个正文章节，正文都填在同一列合并单元格里：
- 一、实验目的
- 二、实验项目内容
- 三、实验过程或算法（源程序）
- 四、实验结果及分析和（或）源程序调试过程

**填写要求**
- 实验题目：`实验三  KMeans & Spark 分布式实践`
- 实验性质保持 `☑综合性`
- 年级专业班级、姓名、实验时间、地点用 `（请填写…）` 占位，不要编造
- 正文宋体 12pt、1.5 倍行距、首行缩进 2 字符；标题黑体加粗黑色
- 每张图必须"嵌入型 + 水平居中 + 等比缩放（宽度约 14.3 cm）"，图下加题注 `图N  xxxx`，连续编号；正文用"如图N所示"引用
- 使用 Word skill 的新建流程：先读 `SKILL.md` → `writing-taxonomy.md` → `learning-and-training.md` → 写 `outline.md` → python-docx 生成 → 直接交付（生成后不回读校验）
- 报告正文字数不必很长，但要覆盖：环境准备、代码实现（两份 py 的关键函数）、提交命令、k 值拐点分析、聚类输出、Web UI 证据、结论

---

## 九、绝对禁忌

1. **不要执行 `hdfs namenode -format`**（除非确认是全新重建的集群）。原集群已有数据，format 会导致 clusterID 不一致、DataNode 全部失联。
2. **不要再尝试内网互通**（192.168.0.0/24 双向 No route to host，已多次验证）。
3. 不要用渲染/绘图生成的假终端图充当截图。
4. 不要用 root 启停 Hadoop/Spark（用 hadoop 用户）。
5. 不要修改 `C:\Users\yanha\.ssh` 下的密钥，也不要删除服务器上 `authorized_keys`。
6. 不要把 `$` 变量放进 PowerShell 双引号里再远程执行（会被本地展开成空）。
7. 不要用 `python3` 作为本机 Windows 的执行命令（Windows 用 `python`）。

---

## 十、验收清单（全部满足才算完成）

- [ ] master `jps` 有 NameNode / SecondaryNameNode / ResourceManager / Master 四个进程
- [ ] slave `jps` 有 DataNode / NodeManager / Worker 三个进程
- [ ] `hdfs dfs -ls -R /` 能看到 `/ex/ex3dataset/iris.data`，大小 4551 字节
- [ ] `spark-submit` 成功，输出多行 `is predicted as clusterN`
- [ ] master 上生成 `results/k_cost.png`，曲线拐点在 k=3
- [ ] Spark Master 8080 的 Completed Applications 里有 `ex3`
- [ ] 截图 ≥15 张，全部真实、清晰、无遮挡，逐一核对过
- [ ] Word 报告四章齐全、截图与图题连续编号、表头占位符保留
- [ ] 最终 docx 通过 `present_files` 交付

---

## 十一、可直接复用的本地资产

| 路径 | 用途 |
|---|---|
| `E:\严浩睿的珍藏学习资料\大数据\cap\ex3\iris.data` | 实验三数据集（150 行，4551 字节） |
| `E:\严浩睿的珍藏学习资料\大数据\cap\activate_term2.ps1` | 可靠地把窗口拉到前台（AttachThreadInput） |
| `E:\严浩睿的珍藏学习资料\大数据\cap\maximize_term.ps1` | 最大化指定标题的窗口 |
| `E:\严浩睿的珍藏学习资料\大数据\cap\cmd\*.cmd` | 命令文件样例（避免 `$` 被本地展开） |
| `E:\严浩睿的珍藏学习资料\大数据\cap\shots\` | 实验一 54 张真实截图（其中 31 张正式），可参考构图与命名 |
| `E:\严浩睿的珍藏学习资料\大数据\实验\Ex3_KMeans聚类.pdf` | 实验三指导书（注意：同目录 `Ex3_CustomerForecast.pdf` 标题其实是"实验四"） |
| `E:\严浩睿的珍藏学习资料\大数据\实验报告模板.docx` | 报告模板 |
| `E:\严浩睿的珍藏学习资料\大数据\实验一_环境搭建_实验报告.docx` | 排版与图题范例 |

---

**一句话总结**：先开华为云控制台把 master 开机并确认公网 IP → SSH 免密登录 → 启动 HDFS/YARN/Spark 并验收 7 个进程 → 建 `/ex/ex3dataset` 上传 iris.data → 写 iris.py / kmeans.py 并 spark-submit → 真实截图 → 按模板写 Word 报告交付。**任何情况下都不要 namenode -format。**
