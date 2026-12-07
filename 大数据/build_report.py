# -*- coding: utf-8 -*-
import shutil
from pathlib import Path
from docx import Document
from docx.shared import Cm, Pt, RGBColor
from docx.enum.text import WD_ALIGN_PARAGRAPH
from docx.oxml.ns import qn

BASE = Path(r"E:\严浩睿的珍藏学习资料\大数据")
TPL = BASE / "实验报告模板.docx"
OUT = BASE / "实验一_环境搭建_实验报告.docx"
SHOTS = BASE / "cap" / "shots"

shutil.copy2(TPL, OUT)
doc = Document(str(OUT))
table = doc.tables[0]

def set_cn(run, cn="宋体", size=12, bold=False, color=(0, 0, 0)):
    run.font.name = "Times New Roman"
    run._element.rPr.rFonts.set(qn("w:eastAsia"), cn)
    run.font.size = Pt(size)
    run.font.bold = bold
    run.font.color.rgb = RGBColor(*color)

def fill_cell(cell, text, size=12):
    p = cell.paragraphs[0]
    r = p.add_run(text)
    set_cn(r, "宋体", size)

def add_body(cell, text, indent=True, size=12):
    p = cell.add_paragraph()
    p.alignment = WD_ALIGN_PARAGRAPH.JUSTIFY
    if indent:
        p.paragraph_format.first_line_indent = Pt(24)
    p.paragraph_format.line_spacing = 1.5
    r = p.add_run(text)
    set_cn(r, "宋体", size)
    return p

fig_no = 0
def add_figure(cell, fname, caption):
    global fig_no
    fig_no += 1
    path = SHOTS / fname
    pic_p = cell.add_paragraph()
    pic_p.alignment = WD_ALIGN_PARAGRAPH.CENTER
    pic_p.paragraph_format.space_before = Pt(6)
    run = pic_p.add_run()
    run.add_picture(str(path), width=Cm(14.3))
    cap_p = cell.add_paragraph()
    cap_p.alignment = WD_ALIGN_PARAGRAPH.CENTER
    cap_p.paragraph_format.space_after = Pt(8)
    cr = cap_p.add_run("图%d  %s" % (fig_no, caption))
    set_cn(cr, "宋体", 10.5)

# ---------- 表头 ----------
r1 = table.rows[0].cells
fill_cell(r1[2], "（请填写年级、专业、班级）")
fill_cell(r1[6], "（请填写姓名）")
r2 = table.rows[1].cells
fill_cell(r2[1], "实验一  环境搭建（Hadoop 2.8.5 + Spark 2.4.4 双节点分布式集群）")
r3 = table.rows[2].cells
fill_cell(r3[1], "（请填写实验时间）")
fill_cell(r3[4], "（请填写实验地点）")

# ---------- 一、实验目的 (R6) ----------
c_purpose = table.rows[5].cells[0]
for t in [
    "1. 掌握 Linux 服务器基础环境的配置方法，包括主机名与网络映射、SSH 免密登录、yum 软件源配置，以及 JDK 1.8 和 Python 3.6 的安装与环境变量设置。",
    "2. 掌握 Hadoop 2.8.5 完全分布式集群的安装与配置，理解 HDFS（NameNode、DataNode、SecondaryNameNode）与 YARN（ResourceManager、NodeManager）各组件的作用。",
    "3. 掌握 Spark 2.4.4 Standalone 独立集群的安装与配置，理解 Master 与 Worker 的角色及集群资源分配。",
    "4. 掌握集群的启动顺序、jps 进程查看、Web UI 监控方法，并通过 SparkPi 示例与 HDFS 文件读写验证集群的可用性。",
]:
    add_body(c_purpose, t, indent=False)

# ---------- 二、实验项目内容 (R7) ----------
c_content = table.rows[6].cells[0]
for t in [
    "本实验在两台华为云弹性云服务器上进行，操作系统均为 CentOS Linux 8.2.2004，分别作为主节点 master（公网 121.36.41.238）和从节点 slave01（公网 120.46.86.255）。",
    "主要内容包括：（1）配置两台主机的主机名、/etc/hosts 网络映射与 SSH 免密登录，修复 CentOS 8 已停服的 yum 源；（2）安装 JDK 1.8、Python 3.6，部署 Hadoop 2.8.5 与 Spark 2.4.4（without-hadoop 版本）并配置环境变量；（3）修改 Hadoop 的 core-site、hdfs-site、mapred-site、yarn-site、slaves 等配置文件，以及 Spark 的 spark-env、slaves 配置；（4）按顺序启动 HDFS、YARN 与 Spark 集群，使用 jps 检查进程，通过 SparkPi、HDFS 读写及五个 Web UI 验证集群运行结果。",
]:
    add_body(c_content, t)

# ---------- 三、实验过程或算法（源程序）(R8) ----------
c_proc = table.rows[7].cells[0]
add_body(c_proc, "（一）网络与主机映射：两台主机均在 /etc/hosts 中配置映射，规则为“本机写内网 IP、对方写公网 IP”，保证本机进程可正常绑定网卡，跨节点通信走公网。", indent=False)
add_figure(c_proc, "m04_hosts.png", "master 节点 /etc/hosts 网络映射配置")
add_figure(c_proc, "s04_hosts.png", "slave01 节点 /etc/hosts 网络映射配置")
add_body(c_proc, "（二）环境变量：在 ~/.bashrc 中统一配置 JAVA_HOME、HADOOP_HOME、SPARK_HOME、PYTHONPATH（含 py4j）、PYSPARK_PYTHON 及 PATH。", indent=False)
add_figure(c_proc, "m08_bashrc.png", "master 节点 .bashrc 环境变量配置")
add_body(c_proc, "（三）Hadoop 配置文件：指定默认文件系统、临时目录、副本数、DataNode 主机名宣告、MapReduce 运行框架、YARN ResourceManager 及从节点。", indent=False)
add_figure(c_proc, "m09_core.png", "Hadoop core-site.xml 核心配置")
add_figure(c_proc, "m10_hdfs.png", "Hadoop hdfs-site.xml 配置")
add_figure(c_proc, "m11_mapred.png", "Hadoop mapred-site.xml 配置")
add_figure(c_proc, "m12_yarn.png", "Hadoop yarn-site.xml 配置")
add_figure(c_proc, "m13_slaves.png", "Hadoop/Spark slaves 从节点配置")
add_body(c_proc, "（四）Spark 配置：指定 Master 主机与端口、Worker 核数与内存，主从节点分别设置 SPARK_LOCAL_IP 与 SPARK_PUBLIC_DNS，并通过 SPARK_DIST_CLASSPATH 关联 Hadoop。", indent=False)
add_figure(c_proc, "m15_spark_env.png", "master 节点 spark-env.sh 配置")
add_figure(c_proc, "s05_spark_env.png", "slave01 节点 spark-env.sh 配置")

# ---------- 四、实验结果及分析 (R9) ----------
c_res = table.rows[8].cells[0]
add_body(c_res, "（一）基础环境验证：两台主机系统版本、用户、JDK、Python、yum 源及 Hadoop、Spark 版本均符合要求。", indent=False)
add_figure(c_res, "m01_os_user.png", "master 操作系统版本与当前用户")
add_figure(c_res, "s01_os.png", "slave01 操作系统版本与主机名")
add_figure(c_res, "m02_java.png", "master JDK 版本（1.8.0_272）")
add_figure(c_res, "s02_java.png", "slave01 JDK 版本（1.8.0_312）")
add_figure(c_res, "m03_python.png", "master Python 版本（3.6.8）")
add_figure(c_res, "s03_python.png", "slave01 Python 版本（3.6.8）")
add_figure(c_res, "m05_yum.png", "阿里云 CentOS 8 归档 yum 源配置")
add_figure(c_res, "m06_hadoop_version.png", "Hadoop 2.8.5 版本验证")
add_figure(c_res, "m07_spark_version.png", "Spark 2.4.4 版本验证")
add_body(c_res, "（二）集群进程验证：master 上运行 NameNode、SecondaryNameNode、ResourceManager、Master 共 4 个核心进程；slave01 上运行 DataNode、NodeManager、Worker 共 3 个核心进程，进程分布正确。", indent=False)
add_figure(c_res, "m16_jps.png", "master 节点 jps 进程（4 个核心进程）")
add_figure(c_res, "s06_jps.png", "slave01 节点 jps 进程（3 个核心进程）")
add_body(c_res, "（三）SSH 免密验证：master 到本机及 slave01 均无需输入密码即可登录，免密配置生效。", indent=False)
add_figure(c_res, "m17_ssh_localhost.png", "master 本地 SSH 免密登录验证")
add_figure(c_res, "m18_ssh_slave.png", "master 到 slave01 SSH 免密登录及从节点进程")
add_body(c_res, "（四）Spark 计算验证：以集群模式提交 SparkPi，100 个任务全部在 slave01 的 Executor 上执行，计算结果 Pi is roughly 3.1420947142094713，任务正常结束。", indent=False)
add_figure(c_res, "m19_sparkpi.png", "SparkPi 集群模式计算结果")
add_body(c_res, "（五）HDFS 读写验证：成功在 HDFS 创建目录、上传本地文件，并通过 ls 与 cat 正确列出和读取文件内容，分布式文件系统读写正常。", indent=False)
add_figure(c_res, "m20_hdfs_rw.png", "HDFS 文件上传、列表与读取验证")
add_body(c_res, "（六）Web UI 验证：Spark Master、HDFS NameNode、YARN ResourceManager、Spark Worker、NodeManager 五个 Web 界面均可正常访问，资源与节点信息显示正确。", indent=False)
add_figure(c_res, "w01_spark_master.png", "Spark Master Web UI（8080）")
add_figure(c_res, "w02_hdfs_namenode.png", "HDFS NameNode Web UI（50070）")
add_figure(c_res, "w03_yarn.png", "YARN ResourceManager Web UI（8088）")
add_figure(c_res, "w04_spark_worker.png", "Spark Worker Web UI（8081）")
add_figure(c_res, "w05_nodemanager.png", "NodeManager Web UI（8042）")
add_body(c_res, "实验结论：Hadoop 2.8.5 与 Spark 2.4.4 双节点分布式集群搭建成功，7 个核心进程在两台节点上分布正确，SSH 免密、SparkPi 计算、HDFS 读写均验证通过，五个 Web UI 正常可达，完成了实验一的全部要求。", indent=False)

doc.save(str(OUT))
print("SAVED:", OUT)
print("figures:", fig_no)
