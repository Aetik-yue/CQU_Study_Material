# 实验一报告内容规划

## 表头
- 年级专业班级：占位（请填写）；姓名：占位（请填写）
- 实验题目：实验一 环境搭建（Hadoop 2.8.5 + Spark 2.4.4 双节点分布式集群）
- 实验时间：占位；实验地点：占位；实验性质保持 ☑综合性

## 一、实验目的（R6）
- 掌握 Linux 基础环境配置、JDK/Python 安装
- 掌握 Hadoop 2.8.5 完全分布式（HDFS+YARN）安装配置
- 掌握 Spark 2.4.4 Standalone 集群安装配置
- 掌握集群启动、进程查看、Web UI 与示例验证

## 二、实验项目内容（R7）
- 两台华为云 CentOS 8.2 服务器（master/slave01）
- 主机名与 hosts、SSH 免密、yum 源
- JDK1.8、Python3.6、Hadoop2.8.5、Spark2.4.4
- HDFS/YARN/Spark 配置、集群启动、SparkPi 与 HDFS 读写验证

## 三、实验过程或算法（源程序）（R8）
- 网络与 hosts（m04、s04）
- 环境变量 .bashrc（m08）
- Hadoop 五个配置（m09 core、m10 hdfs、m11 mapred、m12 yarn、m13 slaves）
- Spark 配置（m15 master spark-env、s05 slave spark-env）

## 四、实验结果及分析（R9）
- 基础环境：m01/s01 OS用户、m02/s02 Java、m03/s03 Python、m05 yum、m06 Hadoop版本、m07 Spark版本
- 进程：m16 master jps、s06 slave jps
- SSH 免密：m17 localhost、m18 slave
- SparkPi：m19（Pi≈3.142）
- HDFS 读写：m20
- Web UI：w01 Spark Master、w02 HDFS、w03 YARN、w04 Spark Worker、w05 NodeManager
- 结论：双节点集群全部进程正确、示例与读写成功、Web UI 可达
