# Java 企业级应用 · 开卷考试知识手册

> 覆盖：第 1～8 章 + JDBC 教程（共 9 份课件，约 700 页）
> 用途：开卷考试快速定位、按主题检索、考前速览
> 说明：第 9 章《多线程》见另一份《Java与Spring考前复习要点.md》，本册不重复收录。

---

## 使用说明

| 步骤 | 做法 |
|---|---|
| 1 | **先看第 0 章索引**：把题目里的关键词，映射到具体小节，直接翻过去 |
| 2 | **每章末尾有「易错清单」**：判断、填空、改错题的高发点都在那里 |
| 3 | **看标记**：按下表的四种标记快速判断内容性质 |
| 4 | **去重原则**：同一知识点只保留最完整的一处，其余位置用「→ §x.x」指向 |

| 标记 | 含义 |
|---|---|
| 【必背】 | 名词解释、简答的高频采分点 |
| 【对比】 | 两张表以上容易混的内容 |
| 【坑】 | 代码阅读、判断正误的陷阱 |
| 【模板】 | 可直接套用的代码结构 |

---

## 目录

- [第 0 章 速查索引](#第-0-章-速查索引)
- [第 1 章 Java 概述](#第-1-章-java-概述)
- [第 2 章 程序设计基础](#第-2-章-程序设计基础)
- [第 3 章 数组](#第-3-章-数组)
- [第 4 章 类和对象设计](#第-4-章-类和对象设计)
- [第 5 章 继承与多态](#第-5-章-继承与多态)
- [第 6 章 标准类库](#第-6-章-标准类库)
- [第 7 章 异常处理](#第-7-章-异常处理)
- [第 8 章 输入输出处理](#第-8-章-输入输出处理)
- [第 9 章 JDBC](#第-9-章-jdbc)
- [附录 A 关键字与修饰符总表](#附录-a-关键字与修饰符总表)
- [附录 B 常用 API 速查](#附录-b-常用-api-速查)
- [附录 C 开卷答题模板](#附录-c-开卷答题模板)

---

# 第 0 章 速查索引

## 0.1 按关键词定位

| 题目里出现这些词 | 翻到 |
|---|---|
| 字节码、跨平台、JDK/JRE/JVM | §1.3～1.4 |
| 堆、栈、方法区、元空间 | §1.7 |
| GC、可达性分析、GC Roots、垃圾回收算法 | §1.9 |
| 类加载、双亲委派、0xCAFEBABE | §1.10 |
| 标识符、关键字、注释、字面量 | §2.1 |
| 基本类型、范围、默认值、溢出 | §2.3 |
| 自动转换、强制转换、类型提升 | §2.4 |
| 运算符、短路、优先级、位运算 | §2.5 |
| if、switch、for、break、continue | §2.6 |
| 数组、下标、length、越界 | §3.1～3.4 |
| 数组复制、Arrays.sort、binarySearch | §3.5～3.6 |
| 二维数组、锯齿数组 | §3.7 |
| 值传递、可变参数 | §3.8 |
| 类、对象、构造方法、重载 | §4.2～4.3 |
| record、不可变对象 | §4.4、§4.10 |
| 初始化顺序、静态块 | §4.5 |
| ==、equals、hashCode、Integer 缓存 | §4.7 |
| package、import、访问修饰符 | §4.8 |
| final、static、abstract | §4.9 |
| 继承、重写、super、this | §5.1～5.3 |
| 向上转型、向下转型、instanceof | §5.4 |
| 多态、动态分派、里氏替换 | §5.5 |
| 抽象类、sealed、final | §5.6 |
| 接口、default、函数式接口 | §5.7 |
| 内部类、匿名类、Lambda | §5.8 |
| 泛型、擦除、通配符、PECS | §5.9 |
| 反射、Class、invoke | §5.10 |
| 注解、元注解、枚举 | §5.11～5.12 |
| String、StringBuilder、split | §6.2～6.3 |
| 正则、Pattern、Matcher、分组 | §6.4 |
| 包装类、装箱、拆箱、parseInt | §6.5 |
| System、Runtime、Math、Random | §6.6～6.7 |
| Date、Calendar、LocalDate、Duration | §6.8 |
| List、Set、Map、ArrayList、HashMap | §6.9 |
| 迭代器、ConcurrentModificationException | §6.10 |
| Stream、filter、map、collect | §6.11 |
| 异常、Checked、RuntimeException | §7.1～7.2 |
| throw、throws、finally、返回值 | §7.3～7.5 |
| try-with-resources、AutoCloseable | §7.6 |
| 自定义异常、异常链 | §7.7 |
| 字节流、字符流、缓冲流 | §8.2～8.4、§8.6～8.7 |
| File、Path、Files、walk | §8.5、§8.9 |
| 序列化、Serializable、transient | §8.8 |
| Channel、Buffer、NIO | §8.10 |
| JDBC 六步、DriverManager、ResultSet | §9.2 |
| PreparedStatement、SQL 注入 | §9.3 |
| 事务、ACID、隔离级别 | §9.4 |
| 连接池、JdbcTemplate | §9.5～9.6 |
| 进程/线程、Runnable/Callable、线程池、锁 | 另册《Java与Spring考前复习要点.md》§1～2 |

## 0.2 全书对比表清单（判断/选择高频）

| 对比主题 | 位置 |
|---|---|
| 进程 vs 线程 | 另册 §2.1 |
| JDK vs JRE vs JVM | §1.3 |
| 重载 vs 重写 | §5.2 |
| 抽象类 vs 接口 | §5.7 |
| 成员内部类 vs 静态内部类 | §5.8 |
| ArrayList vs LinkedList | §6.9 |
| HashSet vs TreeSet vs LinkedHashSet | §6.9 |
| HashMap vs TreeMap | §6.9 |
| String vs StringBuilder vs StringBuffer | §6.3 |
| 字节流 vs 字符流 | §8.2 |
| File vs Path/Files | §8.9 |
| Statement vs PreparedStatement | §9.3 |
| Checked vs Unchecked | §7.2 |

---

# 第 1 章 Java 概述

## 1.1 Java 的定位与特点

【必背】Java 是一门**面向对象、跨平台、支持并发**的编程语言，1995 年由 Sun 发布，2010 年 Oracle 收购 Sun；2006 年 GPL 开源 OpenJDK。2017 年起每 6 个月发布一个版本，LTS 版本是教学与生产的主线（本课程基线 JDK 25）。

**十大特点（按「设计 / 运行 / 生态」三组记）**

| 组别 | 特点 | 一句话解释 |
|---|---|---|
| 语言设计 | 简单 | 去掉指针与多重继承，自动内存管理（GC） |
| | 面向对象 | 封装、继承、多态三支柱 |
| | 健壮 | 强类型、异常机制、GC 兜底 |
| | 安全 | 字节码校验、沙箱、无指针 |
| 运行机制 | 结构中立 | 编译产物是字节码，不绑定 CPU/OS |
| | 可移植 | 同一份 .class 换平台照跑 |
| | 解释型 + 编译型 | javac 编译，JVM 解释/JIT 执行 |
| | 高性能 | JIT、逃逸分析、GC 优化 |
| | 多线程 | 语言级线程支持 |
| 生态 | 动态 | 反射、动态代理、热加载 |

## 1.2 三大平台

| 平台 | 定位 | 典型场景 |
|---|---|---|
| Java SE | 标准版，语言核心 + 基础类库 | 桌面、命令行、本课程全部示例 |
| Java EE（Jakarta EE） | 企业版，Web、事务、消息、分布式 | 企业级后端 |
| Java ME | 微型版，嵌入式与移动设备 | 机顶盒、旧式手机 |

## 1.3 JDK / JRE / JVM 三者关系

【必背】`JDK ⊃ JRE ⊃ JVM`，装 JDK 就够了。

| 名称 | 全称 | 包含什么 | 给谁用 |
|---|---|---|---|
| JDK | Java Development Kit | JRE + javac、jar、javadoc、jdb 等工具 | 开发者 |
| JRE | Java Runtime Environment | JVM + 核心类库 | 运行 Java 程序的人 |
| JVM | Java Virtual Machine | 字节码执行引擎、内存管理、GC | 真正跑代码的虚拟机 |

- **javac**：`.java` → `.class`（编译期，只做一次）。
- **java**：启动 JVM，加载并执行 `.class`（运行期）。
- **jar**：打包；**javadoc**：生成 API 文档。

## 1.4 编译与运行过程

```
Hello.java --javac--> Hello.class（字节码）--JVM--> 机器指令
```

- Java 是**半编译、半解释**：javac 负责语法与类型检查，JVM 负责解释执行与 JIT 即时编译。
- 字节码与平台无关，这是「一次编写，到处运行」的根本。
- **类加载**发生在运行期，不是编译期。

## 1.5 程序结构与输入输出

【模板】

```java
package ch01;                 // 1. 包：必须是第一条非注释语句
import java.util.Scanner;     // 2. 导入

public class Hello {          // 3. 类名 = 文件名
    public static void main(String[] args) {   // 4. 入口
        System.out.println("Hello");
    }
}
```

| 输入方式 | 写法 | 特点 |
|---|---|---|
| 命令行参数 | `main(String[] args)` | 启动时传入，`args[0]` 是第一个参数 |
| Scanner | `new Scanner(System.in)` | 控制台读，`nextInt()` / `nextLine()` |
| JOptionPane | `JOptionPane.showInputDialog(...)` | 图形对话框，返回 String |
| Console | `System.console().readPassword()` | 不回显，适合密码 |

【坑】`nextInt()` 后紧接 `nextLine()` 会读到空行，需要多调一次 `nextLine()` 吃掉换行符。

## 1.6 JVM 运行时数据区

【必背】五块内存，按「线程私有 / 共享」分两组。

| 区域 | 私有/共享 | 存什么 | 可能抛出的错误 |
|---|---|---|---|
| 程序计数器 PC | 私有 | 当前线程下一条字节码指令地址 | 唯一不会 OOM 的区域 |
| 虚拟机栈 | 私有 | 栈帧（局部变量、操作数栈、返回地址） | `StackOverflowError` |
| 本地方法栈 | 私有 | native 方法调用现场 | `StackOverflowError` |
| 堆 Heap | 共享 | 对象实例、数组 | `OutOfMemoryError: Java heap space` |
| 方法区 | 共享 | 类元数据、常量、静态变量、JIT 代码 | `OutOfMemoryError: Metaspace` |

**堆的分代**

| 区域 | 内容 | 回收特点 |
|---|---|---|
| 新生代 Young | Eden + 两个 Survivor | 回收频繁，用复制算法 |
| 老年代 Old | 存活久的对象 | 回收少，用标记-整理 |
| 元空间 Metaspace | 类元数据 | **使用本地内存，不在堆里** |

【坑】JDK 8 起永久代（PermGen）已被移除，取而代之是元空间（Metaspace）。

## 1.7 对象的内存布局与访问定位

| 部分 | 内容 |
|---|---|
| 对象头 Header | Mark Word（哈希码、GC 分代年龄、锁状态）+ 类型指针 |
| 实例数据 Instance Data | 父类与子类的字段内容 |
| 对齐填充 Padding | 保证对象大小是 8 字节的整数倍 |

| 访问方式 | 优点 | 缺点 |
|---|---|---|
| 句柄 | reference 稳定，对象移动只改句柄池 | 多一次间接寻址 |
| 直接指针 | 快，少一次跳转 | 对象移动要改 reference |

HotSpot 默认使用**直接指针**。

## 1.8 垃圾回收

**判断对象死活**

| 方法 | 原理 | 缺陷 |
|---|---|---|
| 引用计数法 | 有引用 +1，失效 -1，为 0 回收 | **无法解决循环引用** |
| 可达性分析 | 从 GC Roots 向下遍历，不可达即可回收 | 需要 Stop The World 枚举根 |

【必背】GC Roots 常见来源：**虚拟机栈中的局部变量、方法区的静态变量与常量、本地方法栈中的引用、活跃线程**。

**四种回收算法**

| 算法 | 思路 | 优点 | 缺点 |
|---|---|---|---|
| 标记-清除 | 标记存活，清除其余 | 简单 | 产生内存碎片 |
| 复制 | 存活对象复制到另一半 | 无碎片、快 | 浪费一半空间 |
| 标记-整理 | 标记后把存活对象移向一端 | 无碎片 | 移动成本高 |
| 分代回收 | 按年龄分区，各区用不同算法 | 综合方案，现代 JVM 默认 | 不是独立算法 |

**常见收集器**

| 收集器 | 特点 | 分代 |
|---|---|---|
| Serial | 单线程、简单 | 新生代 |
| ParNew | Serial 的多线程版 | 新生代 |
| Parallel Scavenge | 并行、吞吐量优先 | 新生代 |
| CMS | 并发标记清除、低停顿 | 老年代 |
| G1 | 分区、可预测停顿，JDK 9 起服务端默认 | 全堆 |
| ZGC | 超低停顿、支持大堆 | 全堆 |

## 1.9 类文件与类加载

**Class 文件结构**：魔数 `0xCAFEBABE`（前 4 字节）+ 版本号 + 常量池 + 访问标志 + 类/父类/接口索引 + 字段表 + 方法表 + 属性表。

**类加载五阶段**

```
加载 → 验证 → 准备 → 解析 → 初始化
```

| 阶段 | 做什么 |
|---|---|
| 加载 | 获取二进制字节流，生成 Class 对象 |
| 验证 | 文件格式、元数据、字节码、符号引用验证 |
| 准备 | 为静态变量分配内存并赋**零值**（final 常量在此阶段赋值） |
| 解析 | 符号引用 → 直接引用 |
| 初始化 | 执行 `<clinit>()`，即静态变量赋值与静态块 |

**双亲委派模型**

```
Bootstrap ClassLoader（C++，核心类库）
        ↑
Platform ClassLoader（平台类）
        ↑
Application ClassLoader（应用类，classpath）
```

- 收到加载请求，先委派给父加载器；父加载器无法完成，才自己加载。
- 好处：**避免类被重复加载，防止核心类库被篡改**（如自定义 `java.lang.String` 不会被加载）。

## 1.10 本章易错清单

- 【坑】Java 是「编译型 + 解释型」，不是纯解释型。
- 【坑】JVM 不是跨平台的原因；**字节码 + JVM 的组合**才是。
- 【坑】方法区是逻辑概念，JDK 8 后由元空间实现，用的是本地内存。
- 【坑】`StackOverflowError` 属于 `Error`，不是 `Exception`。
- 【坑】准备阶段赋零值，初始化阶段才执行静态赋值语句。

---

# 第 2 章 程序设计基础

## 2.1 标识符、关键字、注释、字面量

**标识符规则**

- 首字符：字母、下划线 `_`、美元符 `$`、Unicode 字母（可用中文）。
- 后续字符：上述 + 数字。
- **不能以数字开头**，不能是关键字，不能含运算符。
- 大小写敏感，长度不限。

**命名约定**

| 元素 | 规则 | 示例 |
|---|---|---|
| 类 / 接口 | 大驼峰 UpperCamelCase | `StudentScore` |
| 方法 / 变量 | 小驼峰 lowerCamelCase | `getScore`、`studentName` |
| 常量 | 全大写 + 下划线 | `MAX_COUNT` |
| 包 | 全小写，反写域名 | `cn.edu.cqu.chapter2` |

**关键字**：51 个，全部小写。`true` / `false` / `null` 是字面量，不是关键字。

**注释三种**

```java
// 单行
/* 多行，不能嵌套 */
/** 文档注释，javadoc 可提取 */
```

**字面量**

| 类型 | 写法 | 注意 |
|---|---|---|
| 整数 | `100`、`0b1010`、`0134`、`0x23FE` | 默认 int；long 加 `L` |
| 浮点 | `3.14`、`3.14F`、`3.14E2` | 默认 double；float 加 `F` |
| 字符 | `'a'`、`'\n'`、`'\u4E2D'` | 单引号，只能一个字符 |
| 布尔 | `true` / `false` | 不能与整数互转 |
| 字符串 | `"abc"` | 双引号，是对象 |
| null | `null` | 引用类型的空值 |

## 2.2 变量与常量

**变量三要素**：类型、名字、初值。先声明后用；**局部变量必须先赋值**，成员变量有默认值。

| 对比 | 局部变量 | 成员变量 |
|---|---|---|
| 声明位置 | 方法 / 构造器 / 代码块内 | 类体中 |
| 默认值 | 无，必须显式初始化 | 有默认值 |
| 生命周期 | 随方法调用 | 随对象 |
| 修饰符 | 不能加访问修饰符 | 可以 |
| 存储位置 | 栈 | 堆（对象内） |

**作用域**：块级作用域，`{}` 划定；内层可遮蔽外层同名变量。

**`var`（JDK 10+）**：局部变量类型推断，**必须声明时初始化**，类型一旦确定不能改，不能用于成员变量、方法参数、返回值。

**`final` 常量**：只能赋值一次；命名全大写；`final` 修饰引用只锁引用，对象内容仍可变。

## 2.3 八种基本数据类型

| 类型 | 位宽 | 范围 | 默认值 | 包装类 |
|---|---|---|---|---|
| byte | 8 | -128 ~ 127 | 0 | Byte |
| short | 16 | -32768 ~ 32767 | 0 | Short |
| int | 32 | -2³¹ ~ 2³¹-1 | 0 | Integer |
| long | 64 | -2⁶³ ~ 2⁶³-1 | 0L | Long |
| float | 32 | IEEE 754 单精度 | 0.0F | Float |
| double | 64 | IEEE 754 双精度 | 0.0D | Double |
| char | 16 | 0 ~ 65535（Unicode） | `'\u0000'` | Character |
| boolean | 1（逻辑） | true / false | false | Boolean |

【坑】**整数溢出静默回绕**：`int` 最大值 + 1 = 最小值，不报错。需要检测用 `Math.addExact()`。

【坑】**浮点精度**：`0.1 + 0.2 == 0.3` 为 `false`。精确计算用 `BigDecimal`，且**必须用字符串构造**：`new BigDecimal("0.1")`。

**char 与 int**：`char` 参与运算先提升为 int；`'a'` = 97；`(char)(97)` = `'a'`。

## 2.4 类型转换

**自动类型转换（宽化）**

```
byte → short → int → long → float → double
                ↑
              char
```

- 小容器倒进大容器，安全。
- `char` 可以转 int，但 `boolean` 不参与任何数值转换。

**强制类型转换（窄化）**：`(目标类型) 值`，可能截断或溢出；浮点转整数直接砍掉小数位。

**表达式类型提升**

1. `byte` / `short` / `char` 参与算术运算，先各自提升为 `int`。
2. 结果类型取操作数中「最高」的类型。
3. `byte x = 10; x += 5;` 能编译（扩展赋值隐含强转）；`x = x + 5;` 编译报错（结果是 int）。

## 2.5 运算符

| 类别 | 运算符 | 注意 |
|---|---|---|
| 算术 | `+ - * / %` | 整数除法向零取整：`-7/2 = -3`；`%` 符号跟被除数 |
| 自增自减 | `++ --` | 前缀先加后用，后缀先用后加 |
| 关系 | `> >= < <= == !=` | 结果是 boolean |
| 逻辑 | 逻辑与 `&&`、逻辑或、逻辑非 `!` | **短路**：左边能定结果，右边不执行 |
| 赋值 | `= += -= *= /= %=` | 扩展赋值隐含强转 |
| 三元 | `条件 ? 值1 : 值2` | 唯一三目运算符，两值类型要兼容 |
| 位运算 | `&` `^` `~` `<<` `>>` `>>>`（另有按位或） | `>>` 符号位补，`>>>` 无符号补 0 |

【必背】优先级：**算术 > 关系 > 逻辑 > 赋值**；一元与赋值是右结合。

【坑】字符串拼接：`"1" + 2 + 3` = `"123"`；`1 + 2 + "3"` = `"33"`（从左到右）。

## 2.6 控制语句

**分支**

| 语句 | 要点 |
|---|---|
| `if` | 条件必须是 boolean，不能写 `if (x = 1)` |
| `if-else` / 阶梯 if | 从上到下判断，第一个为真执行，其余跳过；**严格条件放前面** |
| `switch` | 表达式类型：byte/short/int/char/String/枚举；**穿透**：没有 break 会继续执行下一个 case |
| switch 表达式（JDK 14+） | `case X -> 值`；多分支用 `yield` 返回值；必须穷尽或写 default |
| switch 模式匹配（JDK 21+） | `case Circle c -> ...`，按类型分支，可配 `when` 守卫 |

**循环**

| 循环 | 特点 |
|---|---|
| `while` | 先判断后执行，可能一次都不执行 |
| `do-while` | 先执行后判断，**至少执行一次** |
| `for` | 初始化、条件、更新三要素写一行 |
| 增强 for | `for (类型 x : 数组/集合)`，只能读，不能改结构 |

**跳转**

- `break`：终止整个循环（或 switch）。
- `continue`：跳过本轮剩余语句，进入下一轮。
- 带标签：`outer: for (...) { break outer; }`，可跳出多层嵌套。

## 2.7 本章易错清单

- 【坑】`int` 字面量超出范围不加 `L` 直接编译错误。
- 【坑】`float f = 3.14;` 编译错误，必须写 `3.14F`。
- 【坑】`byte b = 10; b = b + 1;` 编译错误，`b += 1;` 正确。
- 【坑】`switch` 忘记 `break` 会穿透。
- 【坑】`do-while` 至少执行一次，`while` 可能零次。
- 【坑】`&&` 和 `&` 的区别：前者短路，后者两边都算。

---

# 第 3 章 数组

## 3.1 概念与内存模型

【必背】数组是**一组相同类型的有序数据集合**，在内存中占一块**连续**空间，通过「数组名 + 下标」访问。

**三条铁律**：定长、同型、下标从 0 开始。

- `a[i]` 的地址 = 首地址 + `i × 元素宽度`，所以随机访问是 O(1)。
- 数组是**对象**，`int[] a = new int[3]` 在堆上分配；直接打印得到 `[I@1b6d3586`（`[` 表示数组，`I` 表示 int）。
- 长度是属性 `a.length`，**不是方法**，写 `a.length()` 编译错误。

**元素默认值**：int 0、long 0L、float 0.0F、double 0.0、char `'\u0000'`、boolean false、引用 null。

## 3.2 声明、创建与初始化

```java
int[] a;                 // 声明：只拿到引用，不分配空间
a = new int[5];          // 创建：堆上分配 5 个 int，默认 0
int[] b = new int[3];    // 声明 + 创建
int[] c = {1, 2, 3};     // 静态初始化：长度由初值个数决定
int[] d = new int[]{1, 2, 3};  // 静态初始化完整写法
```

| 初始化方式 | 写法 | 谁赋值 |
|---|---|---|
| 默认初始化 | `new int[3]` | JVM 赋零值 |
| 动态初始化 | `new int[3]` 后逐个赋值 | 程序员 |
| 静态初始化 | `{1,2,3}` | 声明时确定 |

## 3.3 遍历与常见异常

```java
for (int i = 0; i < a.length; i++) { ... }   // 需要下标
for (int x : a) { ... }                      // 只读遍历
```

| 异常 | 触发条件 |
|---|---|
| `ArrayIndexOutOfBoundsException` | 下标 < 0 或 ≥ length，编译期查不出 |
| `NullPointerException` | 数组引用为 null，还去访问 `a.length` 或 `a[i]` |

## 3.4 数组复制

| 方式 | 写法 | 语义 |
|---|---|---|
| for 循环 | 逐个赋值 | 灵活，可自定义 |
| `System.arraycopy` | `arraycopy(src, srcPos, dest, destPos, len)` | **native，最快**，可自我复制 |
| `Arrays.copyOf` | `copyOf(原数组, 新长度)` | 返回新数组，可扩容；原数组不变 |
| `clone()` | `a.clone()` | 返回新数组，**浅拷贝** |

【坑】对象数组的复制是**浅拷贝**：只复制引用，两个数组元素指向同一批对象。

## 3.5 Arrays 工具类

| 方法 | 作用 | 注意 |
|---|---|---|
| `toString(a)` | 数组转字符串 | 直接打印数组只有地址 |
| `sort(a)` | 排序 | 基本类型双轴快排（不稳定）；对象数组 TimSort（稳定） |
| `sort(a, comparator)` | 自定义排序 | 对象数组可用 |
| `binarySearch(a, key)` | 二分查找 | **必须先排序**；找不到返回 `-(插入点) - 1` |
| `fill(a, val)` | 全部填充 | 可指定区间 |
| `equals(a, b)` | 逐元素比较 | 不是 `==` |
| `asList(...)` | 数组转 List | **返回视图，长度固定**，不能 add/remove |
| `stream(a)` | 转 Stream | 接函数式写法 |

【坑】`Arrays.asList` 返回的是 `java.util.Arrays$ArrayList`，不是 `java.util.ArrayList`；`add()` 会抛 `UnsupportedOperationException`。

【坑】`"a.b.c".split(".")` 得到空数组，因为 `.` 是正则元字符，要写 `split("\\.")`。

**现代补充**

| 方法 | 作用 |
|---|---|
| `Objects.checkIndex(i, len)` | 越界抛 `IndexOutOfBoundsException`，省去手写 if |
| `Arrays.compare(a, b)` | 按字典序逐元素比较，返回负数/0/正数 |
| `Arrays.mismatch(a, b)` | 返回第一处不同的下标，完全相同返回 -1 |
| `Arrays.stream(a)` | 数组转 Stream |

## 3.6 二维数组

【必背】Java 没有真正的二维数组，只有**数组的数组**：外层数组的每个元素又是一个一维数组。

```java
int[][] a = new int[2][3];   // 规则数组：2 行 3 列，一次分配完
int[][] b = new int[3][];    // 不规则数组：只开外层，每行还是 null
b[0] = new int[2];
b[1] = new int[4];           // 每行长度可以不同（锯齿数组）
```

- 遍历：外层 `a.length` 是行数，内层 `a[i].length` 是第 i 行的列数。
- 静态初始化：`int[][] c = {{1,2}, {3,4,5}};`
- 转置：`b[j][i] = a[i][j]`，注意新数组维度是 `[列数][行数]`。

## 3.7 数组与方法：值传递

【必背】Java **只有值传递**。基本类型传数值副本，引用类型传引用副本（地址副本）。

| 操作 | 调用方能看到吗 | 原因 |
|---|---|---|
| 方法内改 `a[0]` | **能** | 副本和原引用指向同一个数组对象 |
| 方法内 `a = new int[]{...}` | **不能** | 只改了副本的指向，原引用没变 |
| 方法返回数组 | 能 | 返回的是新数组的引用 |

**可变参数**：`void f(int... nums)` 本质是 `int[]`，必须放在参数列表最后，一个方法只能有一个。

## 3.8 本章易错清单

- 【坑】`a.length` 没有括号。
- 【坑】数组下标从 0 开始，最后一个元素是 `length - 1`。
- 【坑】`Arrays.asList` 是视图，长度固定。
- 【坑】`binarySearch` 前必须排序，否则结果不可靠。
- 【坑】二维数组 `new int[3][]` 后直接 `a[0][0]` 会 NPE。
- 【坑】对象数组复制是浅拷贝。

---

# 第 4 章 类和对象设计

## 4.1 面向对象四特性

| 特性 | 含义 | 关键词 |
|---|---|---|
| 抽象 | 只保留问题需要的特征，丢掉无关细节 | `abstract`、接口 |
| 封装 | 数据与行为打包，隐藏实现细节 | `private` + getter/setter |
| 继承 | 子类复用父类的公共特征 | `extends` |
| 多态 | 同一接口，多种实现 | 重写 + 向上转型 |

【必背】封装的好处：隐藏实现、保护数据、降低耦合、便于修改。

## 4.2 类与对象

- **类**是模板/原型，定义时不占对象内存；**对象**是实例，每个实例各有一份字段。
- 对象的三个要素：属性（字段）、行为（方法）、标识（引用地址）。
- `new` 做三件事：**分配内存 → 调用构造方法初始化 → 返回引用**。

## 4.3 定义类

```java
[修饰符] class 类名 [extends 父类] [implements 接口] {
    // 成员变量
    // 成员方法
    // 构造方法
}
```

**成员变量**：`[修饰符] 类型 名字 [= 初值];`

**成员方法**：`[修饰符] 返回值类型 方法名([参数列表]) { }`；无返回值写 `void`。

**构造方法五条规则**

1. 方法名必须与类名相同。
2. 没有返回值类型（连 void 都不写）。
3. 只能通过 `new` 调用。
4. 可以重载。
5. 没写任何构造方法时，编译器补一个无参构造；一旦写了有参构造，无参构造就没了。

**方法重载**：同一个类中，方法名相同、**参数列表不同**（个数、类型、顺序）；返回值不同不构成重载。

**`var` 与菱形运算符（两处类型推断）**

```java
var age = 18;                       // 推断为 int
var list = new ArrayList<String>(); // 推断为 ArrayList<String>
List<String> names = new ArrayList<>();  // 菱形：右侧类型由左侧推断
```

- `var` 只能用于**局部变量**，必须声明时初始化，类型确定后不能改。
- `var` 是静态类型推断，不是动态类型；`var x;` 编译错误。

## 4.4 record（JDK 16+）

```java
record Student(int no, String name, int score) { }
```

编译器自动生成：**private final 字段、全参构造、访问器 `no()`、`equals()`、`hashCode()`、`toString()`**。

- `record` 隐式 final，不能继承其他类，也不能被继承。
- 可以实现接口。
- **紧凑构造器**用于校验：

```java
record Student(int no, String name, int score) {
    Student {
        if (score < 0 || score > 100) throw new IllegalArgumentException();
    }
}
```

## 4.5 对象初始化顺序

【必背】完整顺序：

```
1 父类静态块 / 静态字段
2 子类静态块 / 静态字段
3 父类实例块 / 实例字段
4 父类构造器
5 子类实例块 / 实例字段
6 子类构造器
```

- 静态部分**只执行一次**，在类首次主动使用时。
- 实例部分**每次 new 都执行**。
- 字段初始化与实例块按**书写顺序**执行，在构造器体之前。

【坑】父类构造器中调用被子类重写的方法，会执行子类版本，此时子类字段还是默认值（0 / null）。

## 4.6 this 与 static

| 关键字 | 用法 |
|---|---|
| `this` | ① 区分同名字段与参数；② 调用本类其他构造器 `this(...)`；③ 返回当前对象 |
| `this(...)` | 必须放在构造方法第一条语句（JDK 25 JEP 513 放宽：不引用实例的语句可写在前面） |
| `static` 字段 | 属于类，全类共用一份，可用 `类名.字段` 访问 |
| `static` 方法 | 属于类，不能访问实例成员，没有 `this` |
| `static` 块 | 类初始化时执行一次 |

【坑】静态方法里不能直接访问实例变量和实例方法。

## 4.7 == 与 equals、hashCode

【必背】

- `==`：基本类型比值；引用类型比**地址**（是不是同一个对象）。
- `equals()`：`Object` 默认实现等价于 `==`；重写后比**内容**。
- **契约**：`equals` 判定相等的两个对象，`hashCode` 必须相同；反之不要求。

| 场景 | 结果 |
|---|---|
| `Integer a = 127, b = 127; a == b` | true（Integer 缓存 -128～127） |
| `Integer a = 128, b = 128; a == b` | false（超出缓存，各自 new） |
| `Double a = 1.0, b = 1.0; a == b` | false（浮点包装类无缓存） |
| `"java" == new String("java")` | false（一个在常量池，一个在堆） |
| `"java".equals(new String("java"))` | true |

【必背】只重写 `equals` 不重写 `hashCode`，`HashSet` / `HashMap` 会找不到「相等」的对象——因为落进了不同的桶。

## 4.8 包与访问控制

```java
package cn.edu.cqu.chapter4;   // 第一条非注释语句，与目录结构一致
import java.time.LocalDate;    // 单类导入
import java.util.*;            // 通配导入
import static java.lang.Math.PI;  // 静态导入
```

**四个访问范围**

| 修饰符 | 本类 | 同包 | 不同包子类 | 任何位置 |
|---|---|---|---|---|
| `private` | ✓ | ✗ | ✗ | ✗ |
| 缺省（不写） | ✓ | ✓ | ✗ | ✗ |
| `protected` | ✓ | ✓ | ✓ | ✗ |
| `public` | ✓ | ✓ | ✓ | ✓ |

- 顶层类只能写 `public` 或缺省。
- `protected` 在子类中只能以子类身份访问，不能用父类引用。
- 选修饰符原则：**默认 private，需要才逐级放宽**。

## 4.9 类与成员修饰符

| 修饰符 | 修饰类 | 修饰方法 | 修饰变量 |
|---|---|---|---|
| `final` | 不能被继承 | 不能被重写 | 只能赋值一次（常量） |
| `abstract` | 不能被实例化 | 只有签名没有方法体 | — |
| `static` | 只能修饰内部类 | 属于类，无 this | 属于类，全类共享 |
| `native` | — | 由本地代码实现 | — |
| `synchronized` | — | 同步方法 | — |
| `transient` | — | — | 序列化时跳过 |
| `volatile` | — | — | 保证可见性、禁止重排 |

【坑】`final` 与 `abstract` 不能同时修饰一个类/方法（语义相反）。
【坑】`abstract` 方法不能是 `private`、`static`、`final`。

## 4.10 不可变对象三原则

1. 所有字段 `private final`，构造器中完成赋值。
2. 不提供任何修改状态的方法（不写 setter）。
3. 如果字段是可变对象（数组、集合、日期），**进出都做防御性拷贝**。

```java
public final class Period {
    private final Date start;
    public Period(Date start) { this.start = new Date(start.getTime()); }
    public Date start() { return new Date(start.getTime()); }
}
```

## 4.11 本章易错清单

- 【坑】构造方法没有返回值类型，写 `void` 就变成普通方法。
- 【坑】写了有参构造，编译器不再补无参构造。
- 【坑】`static` 方法不能访问实例成员。
- 【坑】`Integer` 缓存只在 -128～127。
- 【坑】`final` 数组内容仍可修改。
- 【坑】`protected` 跨包时只能通过子类引用访问。

---

# 第 5 章 继承与多态

## 5.1 继承

```java
[修饰符] class 子类 extends 父类 { }
```

- Java 是**单继承**：一个类只能有一个直接父类。
- 继承具有**传递性**：A → B → C，C 拥有 A 的非私有成员。
- `private` 成员**不被继承**（不可见），但对象里仍有父类的私有字段。
- **构造器不被继承**，只被调用。

**三条边界**

| 成员 | 是否被继承 |
|---|---|
| public / protected 成员 | 是 |
| 缺省成员 | 同包时是，跨包否 |
| private 成员 | 否（不可见） |
| 构造方法 | 否（只调用） |

## 5.2 重写与重载

**重写六条硬规定**

| 规定 | 说明 |
|---|---|
| 方法名、参数列表相同 | 否则是重载，不是重写 |
| 返回类型相同或**协变** | 子类可返回更具体的类型 |
| 访问权限**不能收窄** | 父 public，子不能 protected |
| 不能抛出更宽的受检异常 | 父不抛，子一个受检异常都不能抛 |
| `final` 方法不能重写 | 编译报错 |
| `static` 方法不能重写 | 那是「隐藏」，写 `@Override` 报错 |
| `private` 方法不参与重写 | 子类同名方法只是新方法 |

**重载 vs 重写**

| 对比项 | 重载 overload | 重写 override |
|---|---|---|
| 位置 | 同一个类（或父子类） | 子类与父类之间 |
| 方法名 | 相同 | 相同 |
| 参数列表 | **必须不同** | **必须相同** |
| 返回类型 | 可不同 | 相同或协变 |
| 访问权限 | 无关 | 不能收窄 |
| 异常 | 无关 | 不能加宽 |
| 绑定时机 | 编译期（静态绑定） | 运行期（动态分派） |
| 多态类型 | 编译多态 | 运行多态 |

【坑】**字段隐藏**：子类同名字段不覆盖父类字段，`c.i` 取的是**声明类型**对应的字段；方法才看实际对象。

**Object 类的五个常用方法**

| 方法 | 默认行为 | 是否常重写 |
|---|---|---|
| `toString()` | 类名@哈希码 | **是**，返回可读信息 |
| `equals(Object)` | 等价于 `==` | **是**，改判逻辑相等 |
| `hashCode()` | 对象地址派生 | **是**，与 equals 成对 |
| `getClass()` | 返回运行时 Class 对象 | 否（final） |
| `clone()` | 浅拷贝 | 少用，需实现 `Cloneable` |

【必背】`equals` 与 `hashCode` 契约：equals 相等则 hashCode 必须相等；重写一个就必须重写另一个。

## 5.3 super 与 this

| 用法 | 含义 |
|---|---|
| `super.方法()` | 调用父类被重写的方法 |
| `super.字段` | 访问父类被隐藏的字段 |
| `super(...)` | 调用父类构造器，必须是构造方法第一条语句 |
| `this.方法()` | 调用本类方法 |
| `this(...)` | 调用本类其他构造器，必须第一条 |

- 子类构造器没写 `super(...)` 时，编译器自动补 `super();`；父类没有无参构造则编译报错。
- `super` 不是「父类对象」，而是当前对象中父类部分的引用。

## 5.4 转型与 instanceof

| 转型 | 写法 | 安全性 |
|---|---|---|
| 向上转型（自动） | `Person p = new Student();` | 安全，子类一定「是一个」父类 |
| 向下转型（强制） | `Student s = (Student) p;` | 可能 `ClassCastException` |

```java
if (p instanceof Student s) {   // JDK 16 模式匹配：判断 + 绑定
    s.study();
}
```

- `instanceof` 用**实际类型**判断，声明类型不参与。
- 模式变量作用域是流敏感的：条件为真后才可见。
- JDK 21 支持 `switch` 模式匹配，可配 `when` 守卫。

## 5.5 多态与动态分派

【必背】多态 = **同一个父类引用，调用同一个方法，运行时表现出不同子类的行为**。

**三个前提**：继承、重写、向上转型。

**动态分派**：
- 编译期：按**声明类型**检查方法是否存在（父类引用只能调父类有的方法）。
- 运行期：按**实际类型**选择重写后的方法。
- 只有**实例方法**参与动态分派；字段、static 方法、private 方法都看声明类型。

```java
Animal a = new Dog();
a.sound();       // 调用 Dog 的 sound()
```

**设计原则**

| 原则 | 一句话 |
|---|---|
| 组合优于继承 | 继承是强耦合，父类一改子类就可能坏；能持有就别继承 |
| 里氏替换 | 子类必须能替换父类而不改变程序正确性；正方形不能继承长方形 |
| 开闭原则 | 对扩展开放，对修改关闭；加子类不改调用方代码 |

## 5.6 抽象类与 sealed

**抽象类五条规则**

1. 不能实例化（`new` 编译报错）。
2. 抽象方法只有签名，没有方法体。
3. 含抽象方法的类必须声明为 `abstract`。
4. 抽象类**不一定**含抽象方法（作用只是禁止实例化）。
5. 抽象类可以被继承，子类必须实现所有抽象方法，否则子类也得是抽象类。

【坑】`abstract` 不能与 `final`、`private`、`static` 组合。

**sealed（JDK 17+）**

```java
public sealed class Shape permits Circle, Rect, Square { }
```

- 子类必须是 `final`、`sealed` 或 `non-sealed` 三者之一。
- 好处：**穷尽性检查**，switch 可以不写 default；限制继承范围，便于维护。

**三档继承控制**：`final`（禁止继承）→ `sealed`（限定名单）→ 开放（默认）。

## 5.7 接口

```java
[修饰符] interface 接口名 {
    double PI = 3.14159;          // 隐含 public static final
    double area();                // 隐含 public abstract
    default boolean isEmpty() { return area() == 0; }  // JDK 8
    static InterfaceName of() { ... }                   // JDK 8
    private void helper() { ... }                        // JDK 9
}
```

**四类方法**

| 方法 | 版本 | 作用 |
|---|---|---|
| 抽象方法 | 一直有 | 实现类必须重写 |
| `default` | JDK 8 | 默认实现，让接口可演进 |
| `static` | JDK 8 | 接口自己的工具方法，用接口名调用 |
| `private` | JDK 9 | 供 default 方法复用，不对外暴露 |

**接口特点**：不能有实例字段、不能有构造器、不能被 `new`、可以多实现、接口可以多继承接口。

**抽象类 vs 接口**

| 对比项 | 抽象类 | 接口 |
|---|---|---|
| 构造器 | 有 | 没有 |
| 实例字段 | 能有 | 不能（字段隐含 public static final） |
| 方法实现 | 普通方法即可 | 需 default / static / private |
| 继承数量 | 只能继承一个 | 可以实现多个 |
| 访问修饰符 | 四种都行 | 方法隐含 public |
| 适用场景 | 共享状态 + 复用实现 | 定义能力与契约 |

【坑】两个接口有同名 default 方法，实现类**必须重写**，否则编译报错；可用 `InterfaceA.super.hello()` 指定。

**函数式接口**：只有一个抽象方法的接口，可用 Lambda 实现。常用：`Runnable`、`Comparator`、`Function`、`Consumer`、`Supplier`、`Predicate`。

## 5.8 内部类与 Lambda

| 类型 | 位置 | 特点 |
|---|---|---|
| 成员内部类 | 类体中，与字段同级 | 持有外部类引用，可访问外部 private |
| 局部内部类 | 方法内 | 只能在该方法内用，不能有 static 成员 |
| 静态内部类 | 类体中，加 static | 不需要外部实例，不能访问外部实例成员 |
| 匿名内部类 | `new 接口/父类() { ... }` | 一次性使用，没有名字 |

【坑】非静态内部类隐式持有外部类引用，长生命周期容器里放内部类实例可能导致外部类无法回收（内存泄漏）。**优先用静态内部类**。

**Lambda**：`(参数) -> 表达式` 或 `(参数) -> { 语句; return 值; }`

- 本质是函数式接口的匿名实现。
- 参数类型可省略，由编译器推断。
- 捕获的局部变量必须是 `final` 或**事实 final**。
- Lambda 没有自己的 `this`，`this` 指向外部类实例。

## 5.9 泛型

```java
class Box<T> { private T value; }
static <T extends Number> double sum(List<T> list) { ... }
```

**类型擦除**：编译后泛型参数被擦除，只保留原始类型（`List<String>` → `List`）。所以：

- `List<String>` 和 `List<Integer>` 在运行时是同一个类。
- 不能 `new T[]`、不能 `instanceof T`、不能定义 `static T` 字段。
- 泛型不支持基本类型，必须用包装类。

**通配符与 PECS**

| 写法 | 能读 | 能写 | 用途 |
|---|---|---|---|
| `<? extends T>` | 能（当作 T 读） | 不能 | 生产者 Producer |
| `<? super T>` | 只能读成 Object | 能 | 消费者 Consumer |

【必背】PECS：**Producer Extends, Consumer Super**（extends 出、super 进）。

**有界类型参数**：`<T extends Number & Comparable<T>>`，类在前、接口在后，用 `&` 连接。

## 5.10 反射

【必背】反射 = 在**运行期**动态获取类的信息并操作对象（创建实例、读写字段、调用方法）。

**获取 Class 对象的三种方式**

```java
Class<?> c1 = Class.forName("java.lang.String");  // 全限定名
Class<?> c2 = "abc".getClass();                   // 对象.getClass()
Class<?> c3 = String.class;                       // 类名.class
```

三者返回**同一个对象**（一个类在 JVM 中只有一个 Class 对象）。

| 操作 | API |
|---|---|
| 创建实例 | `c.getDeclaredConstructor().newInstance()`（`Class.newInstance()` 已废弃） |
| 获取字段 | `getField` / `getDeclaredField` |
| 获取方法 | `getMethod` / `getDeclaredMethod` |
| 调用方法 | `method.invoke(obj, args)`，静态方法 obj 传 null |
| 访问私有 | `setAccessible(true)`（受模块封装限制） |

【坑】JDK 9 模块化后，未 `exports` / `opens` 的包，反射访问会被拒绝；JDK 16 起默认强封装。

## 5.11 注解

**元注解**

| 元注解 | 作用 |
|---|---|
| `@Retention` | 保留到什么时候：SOURCE / CLASS / RUNTIME |
| `@Target` | 能标在哪里：TYPE、METHOD、FIELD、PARAMETER 等 |
| `@Documented` | 是否出现在 javadoc |
| `@Inherited` | 子类是否继承父类的注解 |
| `@Repeatable` | 是否可重复标注 |

```java
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface Test {
    String value() default "";
}
```

- 注解本身不做事，**由注解处理器/框架通过反射读取**后才生效。
- 常见内建注解：`@Override`、`@Deprecated`、`@SuppressWarnings`、`@FunctionalInterface`。

## 5.12 枚举

```java
enum Size {
    SMALL(1), MEDIUM(2), LARGE(3);
    private final int code;
    Size(int code) { this.code = code; }   // 构造器隐含 private
    public int getCode() { return code; }
}
```

- 枚举隐式继承 `java.lang.Enum`，不能再继承别的类，但可以实现接口。
- 枚举常量是**单例**，用 `==` 比较即可。
- 常用方法：`values()`、`valueOf(String)`、`name()`、`ordinal()`。
- `EnumSet` / `EnumMap` 基于位向量/数组，性能优于普通集合。

## 5.13 模块系统（了解）

```java
module com.example.app {
    requires java.sql;          // 依赖
    exports com.example.api;    // 允许 import
    opens com.example.model;    // 允许反射
}
```

- `exports` 管「能不能 import」，`opens` 管「能不能反射」，两者互不替代。
- 没有 `module-info` 的 jar 在模块路径上成为「自动模块」，导出全部包。
- `jlink` 可按模块裁剪运行时镜像。

## 5.14 ATM 案例：面向对象设计流程

【模板】八步法：

```
需求文档 → 找名词 → 定类与关系 → 识别属性 → 画活动图 → 识别操作 → 画时序图 → 定可见性 → 编码
```

- 名词不一定是类：用户、账号、密码可能只是属性或参与者。
- 关系：组合（零件，实心菱形）、聚合（外部依赖，空心菱形）、关联、继承。
- 继承只出现一次（`Transaction` 抽象父类），其余用组合/关联。
- 三类交易：`BalanceInquiry`、`Withdrawal`、`Deposit`，父类引用调用 `execute()` 体现多态。

## 5.15 本章易错清单

- 【坑】重写不能收窄访问权限、不能加宽受检异常。
- 【坑】`static` 方法「隐藏」不是「重写」。
- 【坑】字段看声明类型，方法看实际类型。
- 【坑】抽象类不能 `new`，但可以有构造器（供子类调用）。
- 【坑】接口字段隐含 `public static final`。
- 【坑】泛型擦除导致 `List<String>` 与 `List<Integer>` 运行时同类。
- 【坑】`<? extends T>` 不能写，`<? super T>` 不能读成 T。

---

# 第 6 章 标准类库

## 6.1 常用包

| 包 | 内容 |
|---|---|
| `java.lang` | String、Math、System、包装类、Object（**自动导入**） |
| `java.util` | 集合、日期、Scanner、Random |
| `java.io` | 流、File |
| `java.nio.file` | Path、Files |
| `java.time` | 新日期时间 API |
| `java.util.concurrent` | 线程池、并发容器 |
| `java.util.function` | 函数式接口 |
| `java.util.regex` | Pattern、Matcher |

## 6.2 String

【必背】String **不可变**：一旦创建，内容不能修改；所有「修改」方法都返回新对象。

```java
String s = "abc";
s += "d";          // 不是改原对象，而是新建 "abcd"
```

**常用方法（按用途记）**

| 用途 | 方法 |
|---|---|
| 长度与字符 | `length()`、`charAt(i)`、`isEmpty()` |
| 比较 | `equals()`、`equalsIgnoreCase()`、`compareTo()`、`startsWith()`、`endsWith()` |
| 检索 | `indexOf()`、`lastIndexOf()`、`contains()`；找不到返回 **-1** |
| 截取替换 | `substring(begin, end)`（左闭右开）、`replace()`、`replaceAll()`、`trim()` |
| 转换拆分 | `split()`、`toCharArray()`、`toUpperCase()`、`valueOf()` |

【坑】`substring(1, 3)` 取下标 1、2，不含 3；长度 = 3 - 1 = 2。
【坑】`replace` 按字面量替换，`replaceAll` 第一个参数是**正则**。
【坑】`split(".")` 要写 `split("\\.")`。

**== 与 equals**：详见 §4.7。字符串比较一律用 `equals`。

## 6.3 StringBuilder 与 StringBuffer

| 类 | 可变性 | 线程安全 | 性能 |
|---|---|---|---|
| String | 不可变 | 安全（不可变天然安全） | 频繁拼接慢 |
| StringBuilder | 可变 | **不安全** | 快，单线程首选 |
| StringBuffer | 可变 | 安全（synchronized） | 稍慢，多线程用 |

```java
StringBuilder sb = new StringBuilder();
sb.append("a").append(1).append(true);   // 链式调用
String s = sb.toString();
```

【必背】循环里大量拼接字符串必须用 `StringBuilder`，否则每次 `+=` 都创建新对象并复制内容，复杂度 O(n²)。

## 6.4 正则表达式

**元字符速查**

| 类别 | 写法 | 含义 |
|---|---|---|
| 字符类 | `[abc]` | a、b、c 中任意一个 |
| | `[^abc]` | 不是 a、b、c 的任意字符 |
| | `[a-z0-9]` | 范围，方括号内是并集 |
| | `.` | 任意一个字符（默认不含换行） |
| 预定义 | `\d` / `\D` | 数字 / 非数字 |
| | `\w` / `\W` | 字母数字下划线 / 非单词字符 |
| | `\s` / `\S` | 空白 / 非空白 |
| 量词 | `*` / `+` / `?` | 0+ 次 / 1+ 次 / 0 或 1 次 |
| | `{n}` / `{n,}` / `{n,m}` | 精确 n 次 / 至少 n 次 / n 到 m 次 |
| | `*?` / `+?` | 非贪婪（懒惰）匹配 |
| 边界 | `^` / `$` | 字符串开头 / 结尾 |
| | `\b` / `\B` | 单词边界 / 非单词边界 |
| 分组 | `(...)` | 捕获组，编号从 1 开始 |
| | `(?:...)` | 非捕获组，不占编号 |
| | 竖线 | 表示“或” |
| 转义 | `\\` | 让元字符变普通字符 |

**三类任务模板**

| 任务 | 写法 |
|---|---|
| 校验 | `str.matches("^1[3-9]\\d{9}$")` |
| 提取 | `while (m.find()) { m.group(); }` |
| 替换 | `str.replaceAll("(\\d{3})\\d{4}(\\d{4})", "$1****$2")` |

**Pattern / Matcher**

```java
Pattern p = Pattern.compile("\\d+");
Matcher m = p.matcher("a12b345");
while (m.find()) {
    System.out.println(m.group());   // 12, 345
}
```

| 方法 | 匹配范围 |
|---|---|
| `matches()` | **整个字符串**是否完全匹配 |
| `find()` | 从任意位置找**子串**，可循环 |
| `lookingAt()` | 从**开头**匹配，不要求到结尾 |

【坑】`Pattern.compile` 有编译成本，循环里不要重复编译，应提取为常量复用。

## 6.5 包装类

| 基本类型 | 包装类 | 字符串转数字 |
|---|---|---|
| byte | Byte | `Byte.parseByte` |
| short | Short | `Short.parseShort` |
| int | Integer | `Integer.parseInt` |
| long | Long | `Long.parseLong` |
| float | Float | `Float.parseFloat` |
| double | Double | `Double.parseDouble` |
| char | Character | — |
| boolean | Boolean | `Boolean.parseBoolean` |

- **装箱**：基本类型 → 包装类（`Integer.valueOf(1)`）；**拆箱**：包装类 → 基本类型（`intValue()`）。
- 自动装箱/拆箱由编译器完成。
- `Integer` 缓存 **-128～127**；`Double` 无缓存。
- 包装类可以为 `null`，拆箱时可能抛 `NullPointerException`。

## 6.6 System 与 Runtime

| 方法 | 作用 |
|---|---|
| `System.currentTimeMillis()` | 1970-01-01 到现在的毫秒数（墙上时间） |
| `System.nanoTime()` | 纳秒级，**适合测耗时**，不受系统时间调整影响 |
| `System.arraycopy(...)` | native 数组复制，最快 |
| `System.getenv()` / `getProperty()` | 环境变量 / 系统属性 |
| `System.exit(0)` | 终止 JVM |
| `Runtime.getRuntime()` | 获取唯一 Runtime 实例（单例） |
| `rt.freeMemory()` / `totalMemory()` | 内存观察 |
| `rt.exec(...)` | 启动外部程序 |

## 6.7 Math 与 Random

| Math 方法 | 作用 |
|---|---|
| `abs` / `max` / `min` | 绝对值、最值 |
| `round` | 四舍五入（`Math.round(-1.5)` = -1，向正无穷方向取整） |
| `floor` / `ceil` | 向下 / 向上取整 |
| `pow` / `sqrt` | 幂 / 平方根 |
| `random()` | [0.0, 1.0) 的 double |

```java
Random r = new Random();
int x = r.nextInt(100);            // [0, 100)
int y = r.nextInt(90) + 10;        // [10, 99]
int z = (int)(Math.random() * 100) + 1;  // [1, 100]
```

- `nextInt(bound)` 返回 `[0, bound)`；`nextInt()` 返回整个 int 范围（含负数）。
- 指定种子 `new Random(7)` 可复现随机序列。

## 6.8 日期时间

**旧 API（了解，能读老代码）**

| 类 | 特点 | 坑 |
|---|---|---|
| `Date` | 时间点 | 可变、线程不安全；年份从 1900 算 |
| `Calendar` | 日历分量 | **月份从 0 开始**；可变、线程不安全 |
| `SimpleDateFormat` | 格式化/解析 | **线程不安全**，多线程要各自 new |

**新 API（java.time，JDK 8+，新代码首选）**

| 类 | 用途 |
|---|---|
| `LocalDate` | 日期（年月日） |
| `LocalTime` | 时间（时分秒） |
| `LocalDateTime` | 日期 + 时间 |
| `Instant` | 时间线上的绝对时刻（UTC） |
| `ZonedDateTime` | 带时区的日期时间 |
| `Duration` | 时间差（秒/纳秒） |
| `Period` | 日期差（年/月/日） |
| `DateTimeFormatter` | 格式化/解析，**不可变、线程安全** |

```java
LocalDate today = LocalDate.now();
LocalDate next = today.plusDays(1);      // 返回新对象，today 不变
long days = ChronoUnit.DAYS.between(today, next);
String s = today.format(DateTimeFormatter.ofPattern("yyyy-MM-dd"));
```

【必背】java.time 所有类**不可变**，所有修改方法都返回新对象，忘记接收返回值等于没改。

## 6.9 集合框架

**总览**

```
Iterable
 └── Collection
      ├── List：ArrayList、LinkedList、Vector
      ├── Set：HashSet、LinkedHashSet、TreeSet
      └── Queue：ArrayDeque、PriorityQueue、BlockingQueue
Map（独立分支）：HashMap、LinkedHashMap、TreeMap、Hashtable
```

**List**

| 实现 | 底层 | 特点 | 适用 |
|---|---|---|---|
| ArrayList | 动态数组 | 随机访问 O(1)，中间插入删除 O(n)，扩容约 1.5 倍 | **默认选它** |
| LinkedList | 双向链表 | 头尾插入删除 O(1)，随机访问 O(n)；实现 Deque | 频繁头尾操作、当队列/栈用 |
| Vector | 动态数组 | 线程安全（synchronized），已过时 | 老代码 |

**Set**

| 实现 | 底层 | 顺序 | 判重依据 |
|---|---|---|---|
| HashSet | 哈希表 | 不保证 | `hashCode` + `equals` |
| LinkedHashSet | 哈希表 + 链表 | **插入顺序** | `hashCode` + `equals` |
| TreeSet | 红黑树 | **排序** | `compareTo` / `Comparator` |

**Queue**

| 操作 | 失败抛异常 | 失败返回特殊值 |
|---|---|---|
| 入队 | `add(e)` | `offer(e)` → false |
| 出队 | `remove()` | `poll()` → null |
| 查看队首 | `element()` | `peek()` → null |

**Map**

| 实现 | 底层 | 顺序 | 特点 |
|---|---|---|---|
| HashMap | 数组 + 链表 + 红黑树 | 不保证 | 允许一个 null 键、多个 null 值；默认选它 |
| LinkedHashMap | HashMap + 链表 | 插入/访问顺序 | 可做 LRU |
| TreeMap | 红黑树 | **按 key 排序** | 范围查询 |
| Hashtable | 哈希表 | 不保证 | 线程安全，已过时 |

```java
Map<String, Integer> map = new HashMap<>();
map.put("张三", 95);
map.getOrDefault("李四", 0);
map.containsKey("张三");
for (Map.Entry<String, Integer> e : map.entrySet()) { ... }
```

【必背】HashMap 用 key 的 `hashCode` 定位桶，用 `equals` 在桶内比较；自定义对象作 key 必须同时重写两者。

**Collections 工具类**：`sort`、`reverse`、`shuffle`、`max`、`min`、`unmodifiableList`、`synchronizedList`。

**Comparable vs Comparator**

| 对比 | Comparable | Comparator |
|---|---|---|
| 包 | `java.lang` | `java.util` |
| 方法 | `compareTo(T o)` | `compare(T a, T b)` |
| 位置 | 类自己实现（内比较器） | 外部传入（外比较器） |
| 排序规则 | 只能有一种默认规则 | 可定义多种规则 |
| 使用 | `Collections.sort(list)` | `list.sort(comparator)` |

```java
class Student implements Comparable<Student> {
    public int compareTo(Student o) { return Integer.compare(this.score, o.score); }
}
list.sort((a, b) -> b.getScore() - a.getScore());   // 降序
list.sort(Comparator.comparing(Student::getName).thenComparing(Student::getScore));
```

## 6.10 迭代器

```java
Iterator<String> it = list.iterator();
while (it.hasNext()) {
    String s = it.next();
    if (s.equals("x")) it.remove();   // 唯一安全的遍历中删除方式
}
```

【坑】for-each 遍历时调用集合的 `add` / `remove` 会抛 `ConcurrentModificationException`（fail-fast）；要用 `Iterator.remove()`。

## 6.11 Stream

【必背】Stream 三阶段：**创建流 → 中间操作（惰性）→ 终结操作（触发执行）**。

| 阶段 | 方法 |
|---|---|
| 创建 | `list.stream()`、`Arrays.stream(arr)`、`Stream.of(...)`、`Files.lines(path)` |
| 中间 | `filter`、`map`、`flatMap`、`distinct`、`sorted`、`limit`、`skip`、`peek` |
| 终结 | `forEach`、`collect`、`count`、`reduce`、`anyMatch`、`findFirst`、`max`、`min` |

```java
List<String> result = students.stream()
    .filter(s -> s.getScore() >= 60)
    .map(Student::getName)
    .sorted()
    .collect(Collectors.toList());
```

| 操作 | 作用 | 元素个数 |
|---|---|---|
| `filter` | 按条件保留 | 可能变少 |
| `map` | 一对一转换 | 不变 |
| `flatMap` | 一对多展开 | 可能变多 |
| `distinct` | 去重（依赖 equals） | 变少 |
| `sorted` | 排序 | 不变 |
| `limit(n)` / `skip(n)` | 截取 / 跳过 | 变少 |

**Collectors 常用**

| 方法 | 结果 |
|---|---|
| `toList()` / `toSet()` | List / Set |
| `toMap(k, v)` | Map |
| `joining(",")` | 拼接字符串 |
| `groupingBy(Function)` | 分组 Map |
| `counting()` / `summingInt()` | 计数 / 求和 |

【坑】没有终结操作，中间操作不会执行；一个 Stream 只能消费一次，用完再操作抛 `IllegalStateException`。

## 6.12 本章易错清单

- 【坑】String 不可变，循环拼接用 StringBuilder。
- 【坑】`substring` 左闭右开。
- 【坑】`split(".")` 要转义。
- 【坑】Integer 缓存 -128～127，比较用 equals。
- 【坑】Calendar 月份从 0 开始。
- 【坑】SimpleDateFormat 线程不安全。
- 【坑】`Arrays.asList` 长度固定。
- 【坑】for-each 中删除元素抛 ConcurrentModificationException。
- 【坑】Stream 惰性，且只能消费一次。

---

# 第 7 章 异常处理

## 7.1 为什么需要异常

| 方案 | 问题 |
|---|---|
| 错误码 | 正常逻辑被 if 淹没；错误可被静默忽略；无堆栈信息 |

异常处理三大好处：**错误处理与正常代码分离、异常可沿调用栈传播、能保留堆栈定位问题**。

## 7.2 Throwable 体系

```
Throwable
├── Error（JVM 级致命错误，不该 catch）
│    ├── OutOfMemoryError
│    ├── StackOverflowError
│    └── LinkageError
└── Exception
     ├── RuntimeException（非受检）
     │    ├── NullPointerException
     │    ├── ArithmeticException
     │    ├── ClassCastException
     │    ├── ArrayIndexOutOfBoundsException
     │    └── NumberFormatException
     └── 其他（受检 Checked）
          ├── IOException（FileNotFoundException）
          ├── SQLException
          └── ClassNotFoundException
```

**Checked vs Unchecked**

| 对比 | Checked | Unchecked |
|---|---|---|
| 继承 | Exception（不含 RuntimeException） | RuntimeException、Error |
| 编译器 | **强制**捕获或 throws | 不检查 |
| 原因 | 外部环境（文件、网络） | 代码逻辑、非法入参 |
| 处理 | 必须处理：恢复、提示、转换 | 提前判断为主，catch 兜底 |
| 代表 | IOException、SQLException | NPE、ArithmeticException |

**Throwable 五个常用方法**

| 方法 | 作用 |
|---|---|
| `getMessage()` | 异常详细信息，可能为 null |
| `getCause()` | 根因异常 |
| `printStackTrace()` | 打印完整堆栈 |
| `toString()` | 异常类名 + 消息 |
| `getStackTrace()` | 堆栈数组 |

【必背】读堆栈：最后一行是入口 `main`，第一个 `at` 是异常抛出的位置。

## 7.3 throw 与 throws

| 对比 | throw | throws |
|---|---|---|
| 位置 | **方法体内** | **方法签名上**（参数表之后） |
| 后面跟 | 一个异常对象 `new ...` | 一个或多个异常类型 |
| 数量 | 一次一个 | 可多个，逗号分隔 |
| 作用 | 真正抛出 | 声明「我可能会抛」 |

```java
public void read() throws IOException {   // 声明
    throw new IOException("文件损坏");     // 抛出
}
```

- `throws` 是承诺，`throw` 是履行。
- 抛出的 Checked 异常必须在签名中声明，否则编译不过。

## 7.4 try-catch-finally

```java
try {
    // 可能抛异常的代码
} catch (具体异常 e) {
    // 处理
} catch (父异常 e) {
    // 兜底
} finally {
    // 一定执行（除非 JVM 退出）
}
```

**规则**

1. `try` 不能单独存在，至少配一个 `catch` 或 `finally`。
2. 多个 `catch` 按书写顺序匹配，**子类在前、父类在后**；顺序写反编译报错。
3. JDK 7 起支持多重捕获：`catch (IOException | SQLException e)`，类型之间不能是父子关系。
4. `finally` 一定执行，除非 `System.exit()` 或 JVM 崩溃。

【坑】**finally 与 return**：`finally` 在 `return` 之前执行；如果 `finally` 里也写了 `return`，会覆盖前面的返回值。

```java
static int f() {
    try { return 1; }
    finally { return 2; }   // 返回 2
}
```

【坑】`finally` 里修改基本类型返回值无效（值已压栈），修改引用对象内容有效。

## 7.5 try-with-resources

```java
try (BufferedReader br = new BufferedReader(new FileReader("a.txt"))) {
    return br.readLine();
}
```

- 资源必须实现 `AutoCloseable`（或 `Closeable`）。
- 多个资源用分号分隔，**关闭顺序与声明顺序相反**。
- 自动关闭，不需要写 `finally`。
- 关闭时抛出的异常会被「抑制」（suppressed），可通过 `getSuppressed()` 查看。

## 7.6 自定义异常

```java
public class InsufficientBalanceException extends RuntimeException {
    public InsufficientBalanceException(String message) { super(message); }
    public InsufficientBalanceException(String message, Throwable cause) { super(message, cause); }
}
```

| 父类 | 类型 | 适用 |
|---|---|---|
| `Exception` | Checked | 调用方有明确应对办法，值得强制处理 |
| `RuntimeException` | Unchecked | 编程错误、参数非法，不想污染方法签名 |

**异常链**：`new BusinessException("下单失败", e)` 保留根因；`printStackTrace()` 会打印 `Caused by:` 链。

## 7.7 最佳实践与反模式

**该做**

1. 先捕获具体异常，再捕获宽泛异常。
2. 不要吞异常：至少记录日志或转换后抛出。
3. 资源用 try-with-resources。
4. 分层转换：DAO 抛技术异常，Service 转业务异常。
5. 自定义异常带 cause。
6. 日志记录完整堆栈，不只打印 message。

**不该做**

| 反模式 | 后果 |
|---|---|
| 空 catch | 错误被静默吞掉，问题在远处爆发 |
| `catch (Exception e)` 一把抓 | 掩盖未知异常，无法分别处理 |
| 只 `printStackTrace()` | 生产环境没有日志落地 |
| 用异常控制流程 | 性能差、语义不清 |
| 捕获后不处理也不抛 | 上层永远不知道失败 |

## 7.8 本章易错清单

- 【坑】`Error` 不该 catch。
- 【坑】Checked 异常不处理编译不过。
- 【坑】`finally` 里 return 会覆盖 try 的返回值。
- 【坑】多 catch 顺序：子类必须在前。
- 【坑】try-with-resources 关闭顺序与声明相反。
- 【坑】自定义异常继承 `Exception` 是受检，继承 `RuntimeException` 是非受检。

---

# 第 8 章 输入输出处理

## 8.1 流的概念

【必背】流是**有序的字节序列**，单向、读完即过，没有下标、不能回头。

- 方向站在**程序**角度：输入流 = 读入程序，输出流 = 写出程序。
- 数据源/目的地：文件、内存、网络、标准输入输出。

## 8.2 四大家族

| 抽象类 | 处理单位 | 关键方法 | 典型实现 |
|---|---|---|---|
| `InputStream` | 字节（8 位） | `read()` | FileInputStream、BufferedInputStream |
| `OutputStream` | 字节 | `write()` | FileOutputStream |
| `Reader` | 字符（16 位） | `read()` | FileReader、BufferedReader |
| `Writer` | 字符 | `write()` | FileWriter、PrintWriter |

【必背】命名规律：带 `Stream` 的是字节流，带 `Reader` / `Writer` 的是字符流；`Input` 是读，`Output` 是写。

**选型**

| 数据类型 | 用什么 |
|---|---|
| 文本 | 字符流（避免中文被拆断） |
| 图片、音视频、压缩包、序列化数据 | 字节流（编码转换会破坏原始字节） |
| 拿不准 | 字节流 |

## 8.3 装饰器模式

```java
BufferedReader br = new BufferedReader(
    new InputStreamReader(
        new FileInputStream("data.txt"),
        StandardCharsets.UTF_8));
```

- 装饰器与被装饰者继承同一个抽象类，套完类型不变，可继续套。
- **关最外层 = 关全部**。
- 包装顺序：**先字节 → 再桥接字符 → 最后缓冲**，顺序反了编译不过。

| 前缀 | 增加的能力 |
|---|---|
| `Buffered` | 缓冲 |
| `Data` | 读写基本类型 |
| `Object` | 读写对象 |
| `Print` | 格式化输出 |

## 8.4 标准输入输出

| 字段 | 类型 | 用途 |
|---|---|---|
| `System.in` | InputStream | 键盘输入（字节） |
| `System.out` | PrintStream | 标准输出 |
| `System.err` | PrintStream | 错误输出 |

```java
System.out.print("不换行");
System.out.println("换行");
System.out.printf("%d %.2f %s%n", 1, 3.14, "x");
```

- `printf` 不自动换行，`%n` 是平台无关换行符。
- `%d` 整数、`%f` 浮点（默认 6 位小数）、`%.2f` 两位小数、`%s` 字符串、`%5d` 宽度 5 右对齐、`%-5d` 左对齐。
- `System.out` 是带缓冲的，`println` / `printf` / 换行时自动 flush。

**Scanner**：`hasNextInt()` 判断、`nextInt()` 读、`nextLine()` 读整行。

## 8.5 File 类

【必背】`File` 只表示**路径**，不表示文件内容；它不能读写文件内容。

| 方法 | 作用 |
|---|---|
| `exists()` | 是否存在 |
| `isFile()` / `isDirectory()` | 是文件 / 目录 |
| `length()` | 字节数 |
| `getName()` / `getPath()` / `getAbsolutePath()` | 名称 / 路径 / 绝对路径 |
| `mkdir()` / `mkdirs()` | 创建目录（单级 / 多级） |
| `createNewFile()` | 创建空文件 |
| `delete()` | 删除（目录必须为空） |
| `list()` / `listFiles()` | 列目录（String[] / File[]） |

【坑】`mkdirs()` 与 `mkdir()` 不同：前者会创建不存在的父目录。
【坑】`delete()` 失败只返回 false，不抛异常。

## 8.6 字节流

```java
try (InputStream in = new FileInputStream("a.bin");
     OutputStream out = new FileOutputStream("b.bin")) {
    byte[] buf = new byte[8192];
    int n;
    while ((n = in.read(buf)) != -1) {
        out.write(buf, 0, n);
    }
}
```

| 方法 | 返回 |
|---|---|
| `read()` | 读 1 字节，末尾返回 **-1** |
| `read(byte[] b)` | 读最多 b.length 字节，返回实际个数 |
| `read(b, off, len)` | 读最多 len 字节存到 off 处 |

- `FileOutputStream(file, true)` 追加模式；默认覆盖。
- 不 `close()` / `flush()`，数据可能还在缓冲区。
- **Buffered 流**：默认缓冲区 8192 字节，逐字节读写与缓冲读写性能差两个数量级。
- `transferTo(out)`：Java 9+，一行拷贝，性能最好。
- `readAllBytes()` / `readNBytes()`：一次读完（适合小文件）。

**DataInputStream / DataOutputStream**：按**基本类型定长**读写（`writeInt` 4 字节、`writeDouble` 8 字节），存的是二进制而不是可读文本；必须与 `DataInputStream` 成对使用，读写顺序一致。

## 8.7 字符流与编码

```java
try (BufferedReader br = new BufferedReader(
        new InputStreamReader(new FileInputStream("a.txt"), StandardCharsets.UTF_8))) {
    String line;
    while ((line = br.readLine()) != null) {   // 末尾返回 null
        System.out.println(line);
    }
}
```

| 类 | 作用 |
|---|---|
| `FileReader` / `FileWriter` | 字符流基本形态（使用默认编码，不推荐） |
| `InputStreamReader` / `OutputStreamWriter` | **桥接流**：字节 ↔ 字符，构造时指定 Charset |
| `BufferedReader` / `BufferedWriter` | 缓冲，按行读写 |
| `PrintWriter` | 格式化输出，`print` / `println` / `printf` |

【必背】乱码根源：**读写两端编码不一致**。铁律：两端显式指定同一个 `Charset`（推荐 `StandardCharsets.UTF_8`）。

- Java 18 起默认编码统一为 UTF-8（JEP 400），但仍建议显式指定。
- `readLine()` 返回 null 表示末尾，空行返回 `""`。
- `BufferedWriter` 换行要 `newLine()`，不会自动补。

## 8.8 序列化

【必背】序列化 = 把对象状态转成字节流；反序列化 = 从字节流恢复对象。

```java
class Student implements Serializable {
    private static final long serialVersionUID = 1L;
    private String name;
    private transient String password;   // 不参与序列化
}
```

| 关键字/接口 | 作用 |
|---|---|
| `Serializable` | **标记接口**，没有任何方法，实现它才允许序列化 |
| `serialVersionUID` | 版本号；不一致时反序列化抛 `InvalidClassException` |
| `transient` | 该字段不参与序列化，反序列化后为默认值 |

```java
try (ObjectOutputStream out = new ObjectOutputStream(new FileOutputStream("s.bin"))) {
    out.writeObject(student);
}
try (ObjectInputStream in = new ObjectInputStream(new FileInputStream("s.bin"))) {
    Student s = (Student) in.readObject();
}
```

【坑】静态字段属于类，不参与序列化；父类未实现 Serializable 时，父类字段不会被序列化（需父类有无参构造）。

## 8.9 NIO.2：Path 与 Files

【必背】`Path` 管**地址**，`Files` 管**操作**。

```java
Path p = Path.of("data", "a.txt");       // Java 11+ 推荐
Path abs = p.toAbsolutePath();
Path other = p.resolve("sub");           // 拼接路径
Path rel = base.relativize(other);       // 相对路径
Path norm = p.normalize();               // 去掉 . 和 ..
```

| Files 方法 | 作用 |
|---|---|
| `exists` / `notExists` | 存在性 |
| `isRegularFile` / `isDirectory` | 类型判断 |
| `size` / `getLastModifiedTime` | 属性 |
| `createFile` / `createDirectory` / `createDirectories` | 创建 |
| `copy` / `move` / `delete` | 复制 / 移动 / 删除 |
| `readString` / `readAllLines` / `readAllBytes` | 一步读小文件 |
| `writeString` / `write` | 一步写小文件 |
| `lines` | 按行流式读大文件 |
| `walk` / `walkFileTree` | 遍历目录 |
| `mismatch` | 比较两个文件，返回 -1 表示相同 |

- `Files.copy` 默认不覆盖，要覆盖加 `StandardCopyOption.REPLACE_EXISTING`。
- `Files.walk` 返回 Stream，适合「收集清单」；`walkFileTree` 适合「边遍历边处理」。
- 一步读写只适合小文件，大文件用 `lines()` / `newBufferedReader()` 流式处理。

## 8.10 Channel 与 Buffer

```
Channel（通道）负责搬运，Buffer（缓冲区）负责装。
```

| 概念 | 说明 |
|---|---|
| `FileChannel` | 可定位、截断、加锁；`FileChannel.open(path, options)` |
| `ByteBuffer` | `put` 写、`flip` 切换读模式、`get` 读、`clear` 清空 |
| `RandomAccessFile` | `seek(pos)` 随机访问，适合定长记录 |
| 内存映射 | `FileChannel.map(...)` 把文件映射到内存，适合大文件随机访问 |

## 8.11 日志

| 方案 | 说明 |
|---|---|
| `System.out` | 无级别、不能关闭、不能落文件，不适合生产 |
| `java.util.logging`（JUL） | JDK 自带，级别 SEVERE / WARNING / INFO / CONFIG / FINE / FINER / FINEST |
| SLF4J + Logback | 事实标准，门面 + 实现，支持占位符 `{}` |

【必背】日志级别从高到低：**ERROR > WARN > INFO > DEBUG > TRACE**。

## 8.12 本章易错清单

- 【坑】`read()` 到末尾返回 -1，不是 0。
- 【坑】字符流不指定编码，换平台可能乱码。
- 【坑】`File` 不能读写内容，只能管路径。
- 【坑】`mkdir()` 不能创建多级目录，要用 `mkdirs()`。
- 【坑】序列化时 `static` 和 `transient` 字段不参与。
- 【坑】`Files.readString` 适合小文件，大文件会 OOM。
- 【坑】装饰器包装顺序不能乱。

---

# 第 9 章 JDBC

## 9.1 JDBC 是什么

【必背】JDBC（Java Database Connectivity）是 Java 访问关系型数据库的**标准接口**，不是实现；`java.sql` 包几乎全是接口，实现由数据库厂商的驱动 jar 提供。

**核心接口**

| 名称 | 职责 | 线程安全 |
|---|---|---|
| `Driver` | 连接数据库的入口 | 是 |
| `DriverManager` | 管理驱动、创建连接（**是类不是接口**） | 是 |
| `Connection` | 一个数据库连接，也是**事务边界** | 否 |
| `Statement` | 执行 SQL 的载体 | 否 |
| `ResultSet` | 查询结果游标 | 否 |

【必背】两条铁律：① Connection 必须用连接池复用；② Connection / Statement / ResultSet 都不是线程安全的，不能作为成员变量共享。

## 9.2 六步走

| 步骤 | 动作 | API |
|---|---|---|
| 1 | 加载驱动 | `Class.forName("com.mysql.cj.jdbc.Driver")`（JDBC 4.0 后可省） |
| 2 | 获取连接 | `DriverManager.getConnection(url, user, pwd)` |
| 3 | 创建 Statement | `createStatement()` / `prepareStatement(sql)` |
| 4 | 执行 SQL | `executeQuery()` → ResultSet；`executeUpdate()` → int |
| 5 | 处理结果集 | `while (rs.next())` |
| 6 | 关闭资源 | `ResultSet → Statement → Connection`（逆序） |

```java
String url = "jdbc:mysql://localhost:3306/school?useSSL=false&serverTimezone=Asia/Shanghai";
String sql = "SELECT id, name, score FROM student WHERE score > ?";

try (Connection conn = DriverManager.getConnection(url, "root", "123456");
     PreparedStatement ps = conn.prepareStatement(sql)) {
    ps.setDouble(1, 85);
    try (ResultSet rs = ps.executeQuery()) {
        while (rs.next()) {
            System.out.println(rs.getInt("id") + "\t" + rs.getString("name"));
        }
    }
}
```

**三个细节**

1. 第 1 步可省：JDBC 4.0 起 SPI 自动注册；报 `No suitable driver found` 先查 jar 和 URL。
2. 取值用列名，不用下标：`getXxx(int)` 下标从 **1** 开始，SQL 加列就错位。
3. 关闭顺序不能乱：`ResultSet → Statement → Connection`；关 Statement 会连带关 ResultSet。

**三个执行方法**

| 方法 | 用于 | 返回 |
|---|---|---|
| `executeQuery()` | SELECT | `ResultSet` |
| `executeUpdate()` | INSERT / UPDATE / DELETE / DDL | `int` 影响行数 |
| `execute()` | 不确定语句类型 | `boolean`，true 表示有结果集 |

## 9.3 三种 Statement

| | Statement | PreparedStatement | CallableStatement |
|---|---|---|---|
| SQL | 字符串拼接，每次编译 | **预编译**，`?` 占位 | 调用存储过程 |
| SQL 注入 | 有风险 | **可防范** | 可防范 |
| 性能 | 每次解析 | 重复执行更快 | — |
| 可读性 | 差 | 好 | — |

```java
// 错误：注入
String sql = "SELECT * FROM user WHERE name = '" + name + "'";
// 正确：预编译
PreparedStatement ps = conn.prepareStatement("SELECT * FROM user WHERE name = ?");
ps.setString(1, name);
```

【必背】PreparedStatement 防注入原理：SQL 先预编译成执行计划，参数后传且只当**数据**，不参与语法解析。

## 9.4 事务

```java
Connection conn = ...;
try {
    conn.setAutoCommit(false);
    // 多条 SQL
    conn.commit();
} catch (Exception e) {
    conn.rollback();
    throw e;
} finally {
    conn.setAutoCommit(true);
    conn.close();
}
```

**ACID**：原子性、一致性、隔离性、持久性。

**隔离级别**

| 级别 | 脏读 | 不可重复读 | 幻读 |
|---|---|---|---|
| READ_UNCOMMITTED | 可能 | 可能 | 可能 |
| READ_COMMITTED | 避免 | 可能 | 可能 |
| REPEATABLE_READ | 避免 | 避免 | 可能（MySQL 默认，间隙锁可避免） |
| SERIALIZABLE | 避免 | 避免 | 避免 |

## 9.5 连接池

- 为什么：建立连接是重操作（TCP 握手、认证），频繁创建销毁成本高。
- 作用：复用连接、限制并发、健康检查、快速响应。
- 常见实现：**HikariCP**（Spring Boot 默认）、Druid、C3P0。
- 关键参数：最大连接数、最小空闲、获取超时、空闲存活时间。

## 9.6 与 Spring 的关系

- Spring 的 `JdbcTemplate` 封装了第 2～6 步：借连接、建 PreparedStatement、遍历 ResultSet、关闭/归还连接。
- 业务只需写 SQL 和 `RowMapper`。
- **底层仍然是 JDBC**，最终落到 `Connection / PreparedStatement / ResultSet`。

---

# 附录 A 关键字与修饰符总表

## A.1 访问修饰符

| 修饰符 | 本类 | 同包 | 子类 | 任何位置 |
|---|---|---|---|---|
| private | ✓ | ✗ | ✗ | ✗ |
| 缺省 | ✓ | ✓ | ✗ | ✗ |
| protected | ✓ | ✓ | ✓ | ✗ |
| public | ✓ | ✓ | ✓ | ✓ |

## A.2 常用修饰符

| 修饰符 | 类 | 方法 | 字段 | 一句话 |
|---|---|---|---|---|
| static | 内部类 | ✓ | ✓ | 属于类，不属于对象 |
| final | ✓ | ✓ | ✓ | 不可继承 / 重写 / 赋值 |
| abstract | ✓ | ✓ | ✗ | 未完成，必须被继承/实现 |
| synchronized | ✗ | ✓ | ✗ | 同步锁 |
| volatile | ✗ | ✗ | ✓ | 可见性 + 禁止重排 |
| transient | ✗ | ✗ | ✓ | 序列化时跳过 |
| native | ✗ | ✓ | ✗ | 本地方法实现 |

## A.3 Java 关键字分类（51 个）

| 类别 | 关键字 |
|---|---|
| 访问控制 | public、protected、private |
| 类/接口 | class、interface、extends、implements、enum、record |
| 对象 | new、this、super、instanceof |
| 修饰符 | static、final、abstract、synchronized、volatile、transient、native、sealed、non-sealed、strictfp |
| 流程 | if、else、switch、case、default、while、do、for、break、continue、return、yield |
| 异常 | try、catch、finally、throw、throws、assert |
| 包 | package、import |
| 类型 | byte、short、int、long、float、double、char、boolean、void、var |
| 值 | true、false、null |
| 其他 | instanceof、module、requires、exports、opens、uses、provides、with、to、open |

---

# 附录 B 常用 API 速查

## B.1 String

| 方法 | 返回 | 说明 |
|---|---|---|
| `length()` | int | 长度 |
| `charAt(i)` | char | 第 i 个字符 |
| `substring(b, e)` | String | [b, e) |
| `indexOf(s)` | int | 首次位置，找不到 -1 |
| `lastIndexOf(s)` | int | 末次位置 |
| `contains(s)` | boolean | 是否包含 |
| `equals(s)` | boolean | 内容比较 |
| `equalsIgnoreCase(s)` | boolean | 忽略大小写 |
| `compareTo(s)` | int | 字典序 |
| `replace(a, b)` | String | 字面量替换 |
| `replaceAll(regex, s)` | String | 正则替换 |
| `split(regex)` | String[] | 拆分 |
| `trim()` / `strip()` | String | 去首尾空白 |
| `toCharArray()` | char[] | 转字符数组 |
| `valueOf(x)` | String | 任意类型转字符串 |

## B.2 集合

| 接口/类 | 关键方法 |
|---|---|
| Collection | add、remove、contains、size、isEmpty、clear、iterator |
| List | get(i)、set(i, e)、add(i, e)、remove(i)、indexOf |
| Set | add（重复返回 false）、contains |
| Map | put、get、getOrDefault、containsKey、keySet、values、entrySet |
| Queue | offer、poll、peek |
| Deque | addFirst、addLast、pollFirst、pollLast |
| Iterator | hasNext、next、remove |

## B.3 异常

| 异常 | 触发 |
|---|---|
| NullPointerException | 调用 null 的方法/字段 |
| ArithmeticException | 整数除以 0 |
| ArrayIndexOutOfBoundsException | 数组下标越界 |
| StringIndexOutOfBoundsException | 字符串下标越界 |
| ClassCastException | 强转失败 |
| NumberFormatException | 数字格式错误 |
| IllegalArgumentException | 参数非法 |
| IllegalStateException | 状态不允许 |
| ConcurrentModificationException | 遍历中修改集合 |
| UnsupportedOperationException | 不支持的操作（如 Arrays.asList add） |
| FileNotFoundException | 文件不存在 |
| IOException | IO 失败 |
| SQLException | 数据库操作失败 |
| ClassNotFoundException | 类找不到 |
| StackOverflowError | 栈溢出（Error） |
| OutOfMemoryError | 内存溢出（Error） |

---

# 附录 C 开卷答题模板

## C.1 名词解释（三句话）

```
① 英文全称 + 中文名；
② 一句话定义（是什么）；
③ 一句话作用/特点（为什么用它）。
```

例：**多态**（Polymorphism）是指同一父类引用调用同一方法时，运行时根据实际对象类型执行不同实现；它让调用方只依赖父类接口，新增子类无需修改调用代码。

## C.2 简答题（分点写）

- 先给结论，再分 3～5 点展开，每点一个小标题。
- 对比题用表格，规则题用编号。
- 最后补一句「所以……」回扣题目。

## C.3 代码阅读题（四步）

```
① 找类型：声明类型 vs 实际类型；
② 找绑定：字段/静态方法看声明，实例方法看实际；
③ 找异常：空指针、越界、类型转换、除零；
④ 找顺序：静态块 → 实例块 → 构造器；try → catch → finally → return。
```

## C.4 编程题（先骨架后细节）

- 类：字段 private，构造器注入，getter/setter 按需。
- 集合：优先 `List` / `Map`，声明用接口。
- 异常：`try-with-resources` 关资源，业务异常继承 `RuntimeException`。
- JDBC：六步 + PreparedStatement + try-with-resources。

## C.5 考前 10 分钟只看这些

1. JDK/JRE/JVM 关系、JVM 五块内存。
2. 八种基本类型范围、类型转换规则。
3. 数组三铁律、复制四法、`Arrays.asList` 的坑。
4. 初始化顺序 1～6、`==` vs `equals`、Integer 缓存。
5. 重写六规则、重载 vs 重写、多态动态分派。
6. 抽象类 vs 接口、泛型擦除与 PECS。
7. String 不可变、StringBuilder、集合选型。
8. 异常体系、finally 与 return、try-with-resources。
9. 字节流 vs 字符流、编码、序列化三关键字。
10. JDBC 六步、PreparedStatement、事务 ACID。

---

*本手册依据第 1～8 章及 JDBC 教程课件整理；课件中的教学叙事、课堂练习与重复示例已删除，仅保留概念、规则、API 与易错点。*
