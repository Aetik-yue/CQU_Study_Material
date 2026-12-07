# 考试代码模板库

面向《Java 企业级应用》期末/随堂考试的简答题型编程题，按考点分目录，每个文件都可独立编译运行。
所有方法都带统一格式的注释：**【题型】【思路】【步骤】【易错】【复杂度】**，考试时可直接对照套用。

## 目录

| 目录 | 文件 | 核心模板 | 适用题型 |
|---|---|---|---|
| 01_基础语法 | `BasicsSyntax.java` | 基本类型、类型转换、运算符、switch、值传递、var、Scanner | 写出运行结果、判断编译错误、补全输入输出 |
| 02_循环与条件 | `LoopsConditions.java` | 九九表、素数、水仙花、斐波那契、整数逆序、GCD/LCM、图形、完数、进制转换、闰年 | 循环嵌套、条件判断、数学小题 |
| 03_数组 | `ArrayTemplates.java` | 最值、求和平均、有序判断、逆置、第二大、去重、合并、左旋、移动零、最大子数组、转置、杨辉三角、频率、复制 | 数组遍历、双指针、二维数组 |
| 04_字符串 | `StringTemplates.java` | 回文、反转、字符统计、词频、子串计数、异位词、压缩、公共前缀、首字母大写、去空格、第一个不重复字符 | 字符串处理、StringBuilder、字符统计 |
| 05_递归 | `RecursionTemplates.java` | 阶乘、斐波那契（含记忆化）、递归求和/反转、汉诺塔、递归二分、全排列、递归 GCD、快速幂、网格路径、爬楼梯 | 递归三要素、回溯、分治 |
| 06_排序与查找 | `SortSearchTemplates.java` | 冒泡、选择、插入、快速、归并、计数、顺序查找、二分、lower/upperBound、对象排序 | 手写排序、二分边界、Comparator |
| 07_数据结构 | `DataStructureTemplates.java` | 动态数组、栈、循环队列、单链表（反转/中点/删除）、BST（插入/遍历/高度/叶子）、HashMap 词频、堆 Top-K | 手写容器、链表、二叉树、Map 应用 |
| 08_面向对象 | `OopTemplates.java` | 封装、继承、多态、抽象类、接口、equals/hashCode、static 计数、枚举、record、Comparator | 类设计、继承多态、接口编程 |
| 09_异常与IO | `ExceptionIoTemplates.java` | 自定义异常、异常链、finally/return、try-with-resources、按行读写、字节复制、NIO.2、序列化 | 异常处理、文件读写、资源关闭 |
| 10_JDBC | `JdbcTemplateDemo.java` | 六步走、PreparedStatement CRUD、ResultSet 映射、事务提交/回滚 | JDBC 编程、DAO、事务 |

## 编译与运行

在 `考试代码模板` 目录下执行：

```bash
# 编译全部
javac -encoding UTF-8 -d out $(find . -name "*.java")

# 运行某一个（类名即文件名）
java -cp out ArrayTemplates
```

Windows 命令提示符：

```bat
dir /s /b *.java > sources.txt
javac -encoding UTF-8 -d out @sources.txt
java -cp out ArrayTemplates
```

> 注意：源文件是 UTF-8 编码。如果控制台中文乱码，在 IDEA 中把
> `File Encodings` 全部设为 UTF-8，或运行时加 `-Dstdout.encoding=UTF-8`。

## 使用建议

1. **先看注释里的【题型】**，确认和考题属于同一类，再抄代码骨架。
2. **改三处**：方法名、参数、边界条件。其余结构一般不用动。
3. **写完对照【易错】**逐条自查，尤其是：空数组、全负数、下标越界、重复元素、整数溢出。
4. 考试时间紧时，优先写「能跑对」的版本，不要一上来追求最优解。

## 文件说明

- `考试代码模板手册.md`：把全部源码 + 说明汇总成一份可打印/可搜索的手册。
- 每个 `.java` 文件都包含 `main` 方法，可直接运行看输出。
