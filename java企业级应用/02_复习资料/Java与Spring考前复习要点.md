# 《Java 企业级应用》考前要点总结

> 覆盖范围：**第 9 章 多线程（PPT 92 页）** · **2.1 JDBC 教程（PPT 106 页）** · **Spring / Spring Boot 核心**
>
> 标记说明：★★★ 必考（大题/简答高发）｜★★ 常考（选择、填空、简答）｜★ 了解（可能出选择题）
>
> 建议用法：先通读第 1～6 节建立框架，再用第 7 节「20 问速背」自测，最后看第 8 节「考前最后一眼」。

---

## 0. 知识地图与命题判断

| 模块 | 核心内容 | 常见题型 | 重要度 |
|---|---|---|---|
| 多线程 | 创建方式、生命周期、锁、线程池、并发三大特性 | 选择、判断、代码阅读、简答 | ★★★ |
| JDBC | 六步走、PreparedStatement、事务、连接池 | 填空、简答、代码补全 | ★★★ |
| Spring IoC | 控制反转、依赖注入、Bean 生命周期与作用域 | 名词解释、简答、选择 | ★★★ |
| Spring AOP | 切面术语、通知类型、代理机制、事务 | 简答、综合应用 | ★★★ |
| Spring MVC | DispatcherServlet 流程、常用注解 | 简答、填空 | ★★ |
| Spring Boot | 自动配置、starter、常用注解 | 选择、简答 | ★★ |

**一句话主线**：
多线程解决「怎么让程序同时干活」，JDBC 解决「Java 怎么访问数据库」，Spring 用 **IoC 管对象**、用 **AOP 管横切逻辑**，最终由 Spring Boot 把这一切自动装配起来。

```
                    ┌─────────────────────────────┐
                    │        Spring Boot          │
                    │  自动配置 + starter + 内嵌容器 │
                    └──────────────┬──────────────┘
                                   │ 装配
        ┌──────────────────────────┼──────────────────────────┐
        │                          │                          │
   ┌────▼─────┐              ┌─────▼──────┐            ┌──────▼──────┐
   │   IoC    │─────────────▶│    AOP     │───────────▶│  事务 / MVC  │
   │ 管对象与依赖 │   代理增强    │ 日志/事务/权限 │  横切能力落地  │ 数据访问/Web │
   └────┬─────┘              └─────┬──────┘            └──────┬──────┘
        │                          │                          │
        └──────────────────────────┴──────────────────────────┘
                                   │ 底层持久化
                            ┌──────▼──────┐
                            │    JDBC     │
                            │ 六步走 · 五接口 │
                            └──────┬──────┘
                                   │ 并发执行
                            ┌──────▼──────┐
                            │   多线程     │
                            │ 线程池 · 锁  │
                            └─────────────┘
```

---

## 1. Runnable 与 Callable：最常考的一组对比

### 1.1 结论先行

| 对比维度 | `Runnable` | `Callable<V>` |
|---|---|---|
| 所在包 | `java.lang` | `java.util.concurrent` |
| 抽象方法 | `void run()` | `V call() throws Exception` |
| 返回值 | **没有返回值** | **有返回值**，类型为 V |
| 受检异常 | **不能抛受检异常**（只能 try-catch 或转成 RuntimeException） | **可以直接抛** `Exception` |
| 引入版本 | JDK 1.0 | JDK 5.0（随 `java.util.concurrent` 引入） |
| 启动方式 | `new Thread(r).start()`、`ExecutorService.execute(r)`、`submit(r)` | **只能** `ExecutorService.submit(c)`，返回 `Future<V>` |
| 获取结果 | 无结果；只能写外部变量（成员变量/数组）间接承接 | `Future.get()` / `get(timeout, unit)` |
| 异常传递 | 线程内异常不会传回调用方（除非设 `UncaughtExceptionHandler`） | 异常被包装进 `ExecutionException`，由 `get()` 抛出 |
| 是否函数式接口 | 是，`() -> {}` | 是，`() -> 返回值` |

### 1.2 为什么会有这两个接口

`Runnable` 的 `run()` 签名是 `public abstract void run();`，**没有 `throws`**。Java 重写方法不能扩大异常范围，所以实现类里不能抛受检异常，也不能 `return` 值。

`Callable` 的签名是 `V call() throws Exception;`，一次解决两个问题：**有返回值 + 能抛异常**。

```java
// Runnable：无返回值，不能抛受检异常
Runnable r = () -> System.out.println("干活");

// Callable：有返回值，可以抛受检异常
Callable<Integer> c = () -> {
    Thread.sleep(500);      // 这里可以抛 InterruptedException
    return 6 * 7;
};
```

### 1.3 执行方式与 Future

```java
ExecutorService pool = Executors.newFixedThreadPool(2);

// Runnable：execute 无返回；submit 返回 Future<?>，get() 永远是 null
pool.execute(r);
Future<?> f1 = pool.submit(r);

// Callable：submit 返回 Future<V>
Future<Integer> f2 = pool.submit(c);
Integer result = f2.get();                       // 阻塞直到有结果
Integer result2 = f2.get(1, TimeUnit.SECONDS);   // 超时抛 TimeoutException
```

`Future` 常用方法（★★）：

| 方法 | 作用 | 注意 |
|---|---|---|
| `get()` | 取结果 | **阻塞**；任务异常被包成 `ExecutionException` |
| `get(timeout, unit)` | 限时取结果 | 超时抛 `TimeoutException`，生产更安全 |
| `isDone()` | 是否完成 | 不阻塞，但轮询本身耗 CPU |
| `cancel(true)` | 取消任务 | 参数 true 才会尝试中断正在执行的任务 |
| `isCancelled()` | 是否被取消 | — |

> **考点延伸**：`FutureTask` 实现了 `RunnableFuture`，既可以直接 `new Thread(futureTask).start()`，又能用 `futureTask.get()` 拿结果 —— 它是把 `Callable` 交给 `Thread` 执行的桥梁。

### 1.4 使用场景怎么选

**用 Runnable：**
- 只关心「把事做完」，不需要结果（写日志、发通知、异步清理）。
- 任务本身就是「执行动作」，用 `execute()` 提交最自然。
- 想直接 `new Thread(task)` 起线程。

**用 Callable：**
- 需要**计算结果**（求和、查库、远程调用返回值）。
- 需要把**异常传回调用方**统一处理。
- 需要**并行聚合**：多个 `Callable` 一起提交，再用 `Future.get()` 汇总，或用 `CompletableFuture.allOf()`。
- 需要**超时控制**（`get(timeout)`）。

> **一句话答题模板**：
> Runnable 是「只负责跑、不交结果」的任务，`run()` 无返回值且不能抛受检异常；Callable 是「跑完要交货」的任务，`call()` 有返回值且可抛异常，必须配合线程池 `submit()` 和 `Future` 使用。不需要结果用 Runnable，需要结果、异常或超时控制用 Callable。

### 1.5 常见追问

**Q：Runnable 想拿结果怎么办？**
只能借助外部变量（如 `AtomicInteger`、`FutureTask`、数组），并注意**可见性**问题；这恰恰说明需要 Callable。

**Q：Callable 能不能直接 `new Thread(callable)`？**
不能。`Thread` 的构造器只收 `Runnable`，需要先用 `FutureTask` 包装：
```java
FutureTask<Integer> task = new FutureTask<>(callable);
new Thread(task).start();
Integer v = task.get();
```

**Q：`submit(Runnable)` 返回的 `Future.get()` 是什么？**
返回 `null`（任务正常结束）。另外还有 `submit(Runnable, T result)` 可以指定返回结果。

---

## 2. 多线程其余高频考点（第 9 章 PPT 提炼）

### 2.1 三种创建方式 ★★★

| 方式 | 写法 | 优点 | 缺点 |
|---|---|---|---|
| 继承 `Thread` | `class A extends Thread`，重写 `run()` | 写法最短、直观 | 占用唯一继承名额；任务与线程绑定 |
| 实现 `Runnable` | `class A implements Runnable`，交给 `new Thread(task)` | 任务与执行者解耦；可多实现；同一任务可复用 | 无返回值 |
| 实现 `Callable` | 配合线程池 + `Future` | 有返回值、可抛异常 | 写法稍复杂 |

> **结论：优先 Runnable / Callable，能实现接口就别继承父类。**

**`start()` 与 `run()` 的区别（必考）：**

| | `start()` | `run()` |
|---|---|---|
| 本质 | 启动新线程，由 JVM 调用 `run()` | 普通方法调用 |
| 执行线程 | 新线程 | 当前线程 |
| 并发效果 | 真并发 | 串行 |
| 调用次数 | 同一对象只能一次，第二次抛 `IllegalThreadStateException` | 可多次 |

### 2.2 线程六种状态 ★★

`NEW` → `RUNNABLE` → (`BLOCKED` / `WAITING` / `TIMED_WAITING`) → `TERMINATED`

| 状态 | 进入原因 | 离开条件 |
|---|---|---|
| `NEW` | `new Thread()` | 调用 `start()` |
| `RUNNABLE` | 已启动，等待 CPU 或正在运行 | 被调度、阻塞 |
| `BLOCKED` | 等 `synchronized` 锁 | 抢到锁 |
| `WAITING` | `wait()`、`join()`（无超时） | 被 `notify/notifyAll` 唤醒，或目标线程结束 |
| `TIMED_WAITING` | `sleep(n)`、`wait(n)`、`join(n)` | 超时或被唤醒 |
| `TERMINATED` | `run()` 正常返回或抛异常 | 不可再启动 |

### 2.3 sleep / wait / yield / join ★★★

| 方法 | 是否释放锁 | 何时继续 | 归属 |
|---|---|---|---|
| `sleep(n)` | **不释放** | 睡够 n 毫秒 | `Thread` 静态方法 |
| `wait()` / `wait(n)` | **释放锁** | 被 `notify/notifyAll` 唤醒或超时 | `Object` 方法，**必须在同步块内** |
| `yield()` | 不释放 | 回到就绪队列重新竞争 | `Thread` 静态方法，提示性 |
| `join()` | 不涉及（调用方无需持锁） | 目标线程结束 | `Thread` 实例方法 |

> **口诀**：sleep 抱着锁睡，到点自己醒；wait 交还锁，等人叫或超时。
>
> `wait()` 不在 `synchronized` 中调用会抛 `IllegalMonitorStateException`。

### 2.4 synchronized 的三种写法与锁对象 ★★★

| 写法 | 锁对象 | 作用范围 |
|---|---|---|
| `synchronized` 实例方法 | `this`（当前实例） | 同一对象的所有同步方法互斥 |
| `static synchronized` 方法 | `类名.class`（Class 对象） | 该类的所有对象共用一把锁 |
| `synchronized (obj) {}` | 括号里的对象 | 仅代码块 |

**得分点：**
- `synchronized` 锁的是**对象**，不是代码。
- 实例方法与静态方法的锁**不是同一把**。
- 锁对象不同 = 没有互斥。
- `synchronized` 是**可重入**的（同一线程可重复获取，计数加一）。
- `wait/notify` 的三条铁律：必须在同步块内、必须配对、条件判断用 **while** 不用 if（防虚假唤醒）。

### 2.5 线程池七大参数与执行顺序 ★★★

```java
new ThreadPoolExecutor(
    corePoolSize,      // 1 核心线程数（常驻）
    maximumPoolSize,   // 2 最大线程数
    keepAliveTime,     // 3 非核心线程空闲存活时间
    unit,              // 4 时间单位
    workQueue,         // 5 任务队列（必须有界）
    threadFactory,     // 6 线程工厂（建议命名）
    handler            // 7 拒绝策略
);
```

**提交任务时的判断顺序（必背）：**

```
核心线程未满 → 创建核心线程执行
    ↓ 已满
队列未满 → 放入队列排队
    ↓ 已满
线程数未达最大 → 创建非核心线程
    ↓ 已达最大
执行拒绝策略
```

**四种拒绝策略：**

| 策略 | 行为 |
|---|---|
| `AbortPolicy`（默认） | 抛 `RejectedExecutionException` |
| `CallerRunsPolicy` | 让提交任务的线程自己跑（降速） |
| `DiscardPolicy` | 静默丢弃 |
| `DiscardOldestPolicy` | 丢队列最老的，再重试 |

**线程数估算：**
- CPU 密集型：`核数 + 1`
- IO 密集型：`核数 × (1 + 等待时间 / 计算时间)`

> **为什么不用 `Executors` 的快捷方法？**
> `newFixedThreadPool` / `newSingleThreadExecutor` 用**无界队列**，任务堆积会 OOM；`newCachedThreadPool` 最大线程数为 `Integer.MAX_VALUE`，可能创建过多线程。生产应手写 `ThreadPoolExecutor` + 有界队列。

### 2.6 并发三大特性与 volatile ★★★

| 特性 | 含义 | 破坏后的表现 | 解决 |
|---|---|---|---|
| **原子性** | 操作要么全做、要么不做 | `i++` 丢更新 | 锁、`AtomicInteger` |
| **可见性** | 一个线程改了，另一个立刻看见 | 循环读到旧值退不出 | `volatile`、锁 |
| **有序性** | 指令不被随意重排 | 拿到半初始化对象 | `volatile`、happens-before |

**volatile 能保证**：可见性 + 禁止重排序。
**volatile 不能保证**：原子性（`volatile int i; i++` 仍然不安全）。
**典型用法**：一个线程写标志位，其他线程只读。

**双重检查单例（DCL）为什么必须加 volatile：**
`instance = new Singleton()` 分三步：分配内存 → 初始化 → 赋值引用。②③ 可能重排，别的线程可能看到「非空但未初始化」的对象。

```java
private static volatile Singleton instance;
```

### 2.7 死锁四个必要条件 ★★

互斥、持有并等待、不可抢占、循环等待 —— **四者同时成立才死锁**，破坏任意一个即可。

最常用的破坏方式：**给锁规定全局顺序**（破坏循环等待）、**tryLock 超时**（破坏不可抢占）。

排查：`jstack <pid>` 看等待链；JConsole / VisualVM 一键检测。

### 2.8 虚拟线程（了解即可）★

- JDK 21 正式转正（JEP 444），由 **JVM 调度**，M:N 复用到少量载体线程。
- 阻塞时**卸载**，调用栈存到堆，载体线程去跑别人。
- **极便宜**：创建成本约等于 new 对象，可开十万到百万级。
- **不要池化**：池化会把并发锁死在池大小上。
- 适合 **IO 密集型**；CPU 密集型没有收益。
- `ThreadLocal` 慎用，改用 `ScopedValue`。

---

## 3. JDBC 六步走：必须能默写

### 3.1 先记住 JDBC 是什么

JDBC（Java Database Connectivity）是 Java 访问关系型数据库的**标准接口**，不是实现。`java.sql` 包里几乎全是接口，具体实现由数据库厂商的驱动 jar 提供。

**核心接口（PPT 称「五个接口」）：**

| 名称 | 职责 | 线程安全 |
|---|---|---|
| `Driver` | 连接数据库的入口 | 是 |
| `DriverManager` | 管理驱动、创建连接（**它是类，不是接口**） | 是 |
| `Connection` | 一个数据库连接，也是**事务的边界** | **否** |
| `Statement` | 执行 SQL 的载体（含 `PreparedStatement`） | **否** |
| `ResultSet` | 查询结果的游标 | **否** |

> **两条铁律**：① `Connection` 必须用连接池复用；② `Connection/Statement/ResultSet` 都不是线程安全的，不能存成成员变量共享。

### 3.2 六步流程（★★★ 必背）

| 步骤 | 动作 | 关键 API |
|---|---|---|
| 1 | **加载驱动** | `Class.forName("com.mysql.cj.jdbc.Driver")`（JDBC 4.0 后可省略） |
| 2 | **获取连接** | `DriverManager.getConnection(url, user, password)` |
| 3 | **创建 Statement** | `conn.createStatement()` / `conn.prepareStatement(sql)` |
| 4 | **执行 SQL** | `executeQuery()` → `ResultSet`；`executeUpdate()` → `int` |
| 5 | **处理结果集** | `while (rs.next()) { rs.getString("列名"); }` |
| 6 | **关闭资源** | `ResultSet → Statement → Connection`（**逆序**） |

### 3.3 完整代码（推荐 try-with-resources 写法）

```java
String url = "jdbc:mysql://localhost:3306/school"
           + "?useSSL=false&serverTimezone=Asia/Shanghai&characterEncoding=utf8";
String sql = "SELECT id, name, score FROM student WHERE score > ?";

try (Connection conn = DriverManager.getConnection(url, "root", "123456");
     PreparedStatement ps = conn.prepareStatement(sql)) {

    ps.setDouble(1, 85);                 // 第 3 步：预编译 SQL，设置参数
    try (ResultSet rs = ps.executeQuery()) {   // 第 4 步：执行查询
        while (rs.next()) {                    // 第 5 步：遍历结果集
            System.out.println(
                rs.getInt("id") + "\t" +
                rs.getString("name") + "\t" +
                rs.getDouble("score"));
        }
    }
}   // 第 6 步：try-with-resources 自动逆序关闭 rs → ps → conn
```

> 若不用 try-with-resources，必须在 `finally` 中按 `ResultSet → Statement → Connection` 顺序关闭，并各自判空、各自 try-catch。

### 3.4 三个必考细节

1. **第 1 步可省略**：JDBC 4.0 起通过 SPI 自动注册驱动。若报 `No suitable driver found`，先查驱动 jar 是否在 classpath、URL 前缀是否写对。
2. **取值用列名，不用下标**：`rs.getString("name")` 稳定；`rs.getXxx(int)` 的**下标从 1 开始**（和数组相反），SQL 加一列就错位。
3. **关闭顺序不能乱**：`ResultSet → Statement → Connection`，是创建顺序的逆序；关闭 `Statement` 会连带关闭它的 `ResultSet`。

### 3.5 Statement / PreparedStatement / CallableStatement ★★★

| | `Statement` | `PreparedStatement` | `CallableStatement` |
|---|---|---|---|
| SQL | 字符串拼接，每次编译 | **预编译**，`?` 占位 | 调用存储过程 |
| SQL 注入 | **有风险** | **可防范** | 可防范 |
| 性能 | 每次解析编译 | 重复执行更快 | — |
| 可读性 | 拼接后很差 | 参数分离，清晰 | — |

```java
// 错误：SQL 注入
String sql = "SELECT * FROM user WHERE name = '" + name + "'";

// 正确：预编译 + 占位符
String sql = "SELECT * FROM user WHERE name = ?";
PreparedStatement ps = conn.prepareStatement(sql);
ps.setString(1, name);
```

> **原理**：PreparedStatement 先把带 `?` 的 SQL 交给数据库**预编译**成执行计划，参数后传且只当作**数据**，不参与 SQL 语法解析，所以 `' OR '1'='1` 只会被当成一个普通字符串。

### 3.6 JDBC 事务 ★★

```java
Connection conn = ...;
try {
    conn.setAutoCommit(false);   // 开启事务（关闭自动提交）
    // ... 多条 SQL ...
    conn.commit();               // 提交
} catch (Exception e) {
    conn.rollback();             // 回滚
    throw e;
} finally {
    conn.setAutoCommit(true);    // 恢复自动提交（连接池会复用连接）
    conn.close();
}
```

**ACID：** 原子性（Atomicity）、一致性（Consistency）、隔离性（Isolation）、持久性（Durability）。

**隔离级别（由低到高）：** `READ_UNCOMMITTED` → `READ_COMMITTED` → `REPEATABLE_READ` → `SERIALIZABLE`。
**对应问题：** 脏读 → 不可重复读 → 幻读。

### 3.7 连接池 ★★

- 为什么用：建立 `Connection` 是重操作（TCP 握手、认证），频繁创建销毁成本高。
- 作用：预先创建一批连接，用完**归还**而不是关闭，实现复用、限流、健康检查。
- 常见实现：**HikariCP**（Spring Boot 默认）、Druid、C3P0。
- 关键参数：最大连接数、最小空闲、获取连接超时、空闲存活时间。

---

## 4. Spring IoC：控制反转与依赖注入

### 4.1 概念（名词解释高频）

**IoC（Inversion of Control，控制反转）**：把对象的**创建权**和**依赖关系的维护权**从程序代码中反转给 Spring 容器。程序不再主动 `new` 对象，而是被动等待容器注入。

**DI（Dependency Injection，依赖注入）**：IoC 的**具体实现方式**，容器在创建 Bean 时，把它所需的依赖对象注入进去。

> **关系**：IoC 是**思想**，DI 是**手段**；IoC 容器 = Bean 工厂 + 依赖装配器 + 生命周期管理器。

### 4.2 作用（简答按点给分）

1. **解耦**：业务类只依赖接口，不关心实现类的创建细节。
2. **可测试**：可以方便地注入 Mock 对象做单元测试。
3. **可替换**：换实现只改配置/注解，不改调用方代码。
4. **统一管理**：Bean 的作用域、生命周期、初始化/销毁逻辑集中管理。
5. **为 AOP 提供基础**：容器创建的 Bean 可以被代理增强。

### 4.3 三种依赖注入方式 ★★★

| 方式 | 写法 | 优点 | 缺点 |
|---|---|---|---|
| **构造器注入**（推荐） | 构造方法参数 | 依赖不可变、不为空、便于测试、避免循环依赖 | 参数多时略啰嗦 |
| **Setter 注入** | `setXxx()` + `@Autowired` | 灵活，可重新注入 | 对象可能处于不完整状态 |
| **字段注入** | 字段上 `@Autowired` | 写法最简 | 反射注入、难以单测、隐藏依赖、不推荐 |

```java
@Service
public class OrderService {
    private final OrderRepository repo;

    // 构造器注入：Spring 4.3 起单构造器可省略 @Autowired
    public OrderService(OrderRepository repo) {
        this.repo = repo;
    }
}
```

### 4.4 装配注解 ★★★

| 注解 | 作用 |
|---|---|
| `@Component` | 通用组件，交给容器管理 |
| `@Controller` | 控制层（Web） |
| `@Service` | 业务层（语义化） |
| `@Repository` | 持久层，额外做**异常转换**（转成 `DataAccessException`） |
| `@Configuration` + `@Bean` | Java Config 方式注册 Bean（常用于第三方类） |
| `@Autowired` | 按**类型**注入（byType），可配 `@Qualifier` 指定名称 |
| `@Resource` | JDK 注解，默认按**名称**注入（byName），找不到再按类型 |
| `@Value` | 注入普通属性/配置值 |
| `@ComponentScan` | 指定扫描包 |

> **易混**：`@Component` 用在**自己写的类**上；`@Bean` 用在**配置类的方法**上，适合给第三方类注册 Bean。二者最终都变成容器里的 Bean。

### 4.5 Bean 的作用域 ★★

| 作用域 | 含义 |
|---|---|
| `singleton`（**默认**） | 容器内只有**一个实例**，随容器创建和销毁 |
| `prototype` | 每次 `getBean()` / 每次注入都**新建**一个实例，容器不负责销毁 |
| `request` | 每个 HTTP 请求一个实例（Web） |
| `session` | 每个 HTTP Session 一个实例（Web） |
| `application` | 每个 ServletContext 一个实例（Web） |

### 4.6 Bean 生命周期 ★★★（能说出顺序即可）

```
实例化（new）
  → 属性注入（DI）
  → Aware 接口回调（BeanNameAware / BeanFactoryAware / ApplicationContextAware）
  → BeanPostProcessor.postProcessBeforeInitialization
  → @PostConstruct
  → InitializingBean.afterPropertiesSet()
  → init-method
  → BeanPostProcessor.postProcessAfterInitialization（AOP 代理常在这里生成）
  → 使用
  → @PreDestroy
  → DisposableBean.destroy()
  → destroy-method
```

> Singleton Bean 由容器管理销毁；**prototype Bean 容器不管理销毁**，用完由 JVM GC 回收。

### 4.7 循环依赖与三级缓存 ★（进阶加分项）

- 只能解决 **singleton + 字段/Setter 注入** 的循环依赖。
- 构造器注入的循环依赖**无法解决**（对象还没实例化，无法提前暴露引用），可用 `@Lazy` 打破。
- 三级缓存：
  1. `singletonObjects`：一级，完整 Bean。
  2. `earlySingletonObjects`：二级，提前暴露的早期引用。
  3. `singletonFactories`：三级，`ObjectFactory` 工厂（用于生成早期引用/代理）。

---

## 5. Spring AOP：面向切面编程

### 5.1 概念

**AOP（Aspect-Oriented Programming，面向切面编程）**：把散落在各业务方法中的**横切关注点**（日志、事务、权限、缓存、监控、异常处理）抽取成独立的「切面」，在运行时不修改源代码，把增强逻辑**织入**到目标方法周围。

> **与 OOP 的关系**：AOP 是 OOP 的**补充**，不是替代。OOP 用继承/组合解决纵向的模块化，AOP 解决横向的、跨多个类的重复逻辑。

### 5.2 核心术语 ★★★（名词解释必背）

| 术语 | 英文 | 含义 |
|---|---|---|
| **切面** | Aspect | 横切关注点的模块化，即 `@Aspect` 标注的类 |
| **连接点** | JoinPoint | 程序执行中可以插入切面的点（Spring AOP **只支持方法级**） |
| **切点** | Pointcut | 匹配连接点的**表达式**，决定「在哪里增强」 |
| **通知** | Advice | 在切点处执行的**动作**，决定「增强什么、何时增强」 |
| **织入** | Weaving | 把切面应用到目标对象、生成代理对象的过程（Spring 在**运行时**织入） |
| **目标对象** | Target | 被代理的原始对象 |
| **代理对象** | Proxy | 织入增强后生成的对象 |

> **一句话串起来**：在**切点**匹配到的**连接点**上，把**切面**里的**通知**，通过**织入**生成**代理对象**，最终作用到**目标对象**。

### 5.3 五种通知类型 ★★★

| 注解 | 类型 | 执行时机 |
|---|---|---|
| `@Before` | 前置通知 | 目标方法执行**前** |
| `@AfterReturning` | 返回通知 | 目标方法**正常返回后**（可拿返回值） |
| `@AfterThrowing` | 异常通知 | 目标方法**抛异常后** |
| `@After` | 最终通知 | 无论成功失败都执行（类似 finally） |
| `@Around` | 环绕通知 | **包裹**目标方法，最强大 |

**执行顺序（正常）：**
`@Around 前半 → @Before → 目标方法 → @Around 后半 → @AfterReturning → @After`

**执行顺序（异常）：**
`@Around 前半 → @Before → 目标方法抛异常 → @AfterThrowing → @After`

> `@Around` 的参数是 `ProceedingJoinPoint`，**必须调用 `proceed()`** 目标方法才会执行；不调用就等于拦截掉了。

### 5.4 切点表达式 ★★

```
execution(* com.example.service..*.*(..))
   │      │        │        │ │  │
   │      │        │        │ │  └─ (..) 任意参数（0 个或多个）
   │      │        │        │ └──── .* 任意方法名
   │      │        │        └────── * 任意类名
   │      │        └─────────────── .. 当前包及所有子包
   │      └──────────────────────── 包名
   └─────────────────────────────── * 任意返回类型
```

常用写法：
- `execution(* com.example.service.*.*(..))`：service 包下所有类的所有方法。
- `execution(* com.example..*Service.*(..))`：所有子包中 `XxxService` 类的所有方法。
- `@annotation(com.example.Log)`：所有标注了 `@Log` 的方法。
- `within(com.example.service..*)`：包内所有类。

### 5.5 代理机制 ★★

| | JDK 动态代理 | CGLIB |
|---|---|---|
| 前提 | 目标类**必须实现接口** | 目标类**不能是 final**，方法不能是 final/private |
| 原理 | `Proxy.newProxyInstance` + `InvocationHandler`，生成接口实现类 | 生成目标类的**子类**（ASM 字节码） |
| 包 | `java.lang.reflect` | 第三方（Spring 已内置） |
| Spring 默认 | 有接口时用 JDK 代理 | 无接口时用 CGLIB |

> **Spring Boot 2.x 起** `spring.aop.proxy-target-class` 默认 `true`，**统一使用 CGLIB 代理**（保证 `@Transactional` 等在类内部调用/类型转换时行为一致）。

**AOP 失效的经典场景（必考）：**

1. **同类内部自调用**：`this.methodB()` 不经过代理对象，增强不生效。
   - 解决：注入自身、`AopContext.currentProxy()`、把方法拆到另一个 Bean。
2. **方法不是 public**：Spring AOP 默认只增强 public 方法。
3. **类没有被 Spring 管理**：自己 `new` 出来的对象没有代理。
4. **final 类 / final 方法**：CGLIB 无法继承/重写。
5. **异常被 catch 吞掉**：事务/异常通知收不到。

### 5.6 典型应用场景 ★★★

| 场景 | 说明 |
|---|---|
| **声明式事务** | `@Transactional` 就是 AOP 的典型实现 |
| **统一日志** | 记录方法入参、返回值、耗时 |
| **权限校验** | 方法执行前检查当前用户角色 |
| **接口限流 / 防重复提交** | 基于注解 + 切面 |
| **缓存** | 查缓存 → 未命中执行方法 → 写缓存 |
| **性能监控** | `@Around` 统计耗时 |
| **统一异常处理** | 切面捕获并转换异常 |

### 5.7 代码示例

```java
@Aspect
@Component
public class LogAspect {

    // 切点：service 包及子包下所有方法
    @Pointcut("execution(* com.example.service..*.*(..))")
    public void servicePointcut() {}

    @Around("servicePointcut()")
    public Object around(ProceedingJoinPoint pjp) throws Throwable {
        long start = System.currentTimeMillis();
        try {
            return pjp.proceed();          // 必须调用，目标方法才执行
        } finally {
            long cost = System.currentTimeMillis() - start;
            System.out.println(pjp.getSignature() + " 耗时 " + cost + " ms");
        }
    }
}
```

---

## 6. Spring 其余重点模块

### 6.1 Spring MVC 请求流程 ★★

```
浏览器请求
  → DispatcherServlet（前端控制器）
  → HandlerMapping（找 Handler + 拦截器链）
  → HandlerAdapter（适配调用）
  → Controller（业务处理）
  → 返回 ModelAndView 或 @ResponseBody 对象
  → ViewResolver 解析视图 / HttpMessageConverter 写 JSON
  → 响应浏览器
```

**常用注解：**

| 注解 | 作用 |
|---|---|
| `@RequestMapping` | 映射请求路径，可限定 `method`、`consumes`、`produces` |
| `@GetMapping` / `@PostMapping` | 限定请求方法的简化写法 |
| `@RequestParam` | 取查询参数 / 表单参数 |
| `@PathVariable` | 取路径变量 `/user/{id}` |
| `@RequestBody` | 取请求体 JSON，反序列化为对象 |
| `@ResponseBody` | 返回值序列化为 JSON 写入响应体 |
| `@RestController` | `@Controller` + `@ResponseBody` |
| `@ControllerAdvice` + `@ExceptionHandler` | 全局异常处理 |

**Filter 与 Interceptor 的区别（高频）：**

| | Filter | Interceptor |
|---|---|---|
| 规范 | Servlet 规范 | Spring MVC |
| 作用范围 | 所有请求（含静态资源） | 只拦截 Controller 请求 |
| 执行位置 | DispatcherServlet **之前** | DispatcherServlet **之后**、Controller 前后 |
| 能否拿到 Handler | 不能 | 能 |

### 6.2 Spring Boot 自动配置 ★★

**`@SpringBootApplication` 是三个注解的组合：**

```java
@SpringBootConfiguration   // 本质是 @Configuration
@EnableAutoConfiguration   // 开启自动配置
@ComponentScan             // 扫描当前包及子包
```

**自动配置原理（简答模板）：**

1. `@EnableAutoConfiguration` 通过 `@Import(AutoConfigurationImportSelector.class)` 导入配置类。
2. 选择器读取 `META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports`（Spring Boot 2.7 之前是 `META-INF/spring.factories`），拿到所有候选自动配置类。
3. 每个自动配置类上都有一堆**条件注解**，按条件筛选：
   - `@ConditionalOnClass`：classpath 上有某个类才生效。
   - `@ConditionalOnMissingBean`：容器里没有这个 Bean 才生效（**允许用户自定义覆盖**）。
   - `@ConditionalOnProperty`：配置项满足条件才生效。
4. 生效的配置类读取 `xxxProperties`（`@ConfigurationProperties` 绑定 `application.yml`），把 Bean 注册进容器。

> **一句话**：**约定大于配置** —— 起步依赖把 jar 备齐，自动配置按条件把 Bean 装好，用户只需改配置或自定义 Bean 覆盖默认值。

**starter 的作用：** 依赖聚合 + 触发自动配置。例如 `spring-boot-starter-web` = Spring MVC + 内嵌 Tomcat + Jackson。

### 6.3 Spring 事务 ★★★

**`@Transactional` 的本质**：基于 AOP 的声明式事务。容器为 Bean 生成代理，方法调用前后由 `TransactionInterceptor` 通过 `PlatformTransactionManager` 开启、提交或回滚事务。

**七个传播行为（记住默认和常用）：**

| 传播行为 | 含义 |
|---|---|
| `REQUIRED`（**默认**） | 有事务就加入，没有就新建 |
| `REQUIRES_NEW` | 总是新建事务，原事务挂起 |
| `SUPPORTS` | 有事务就加入，没有就非事务执行 |
| `NOT_SUPPORTED` | 非事务执行，原事务挂起 |
| `MANDATORY` | 必须在事务中，否则抛异常 |
| `NEVER` | 必须不在事务中，否则抛异常 |
| `NESTED` | 嵌套事务（保存点），外层回滚会带着内层一起回滚 |

**回滚规则：**
- 默认只对 `RuntimeException` 和 `Error` 回滚。
- **受检异常默认不回滚**，需 `@Transactional(rollbackFor = Exception.class)`。

**事务失效的 6 个经典原因（必考）：**
1. 同类内部自调用（不经过代理）。
2. 方法非 public。
3. 异常被 `catch` 吞掉，没有抛出。
4. 抛的是受检异常且未配置 `rollbackFor`。
5. 类没有被 Spring 管理（自己 new）。
6. 数据库引擎不支持事务（如 MyISAM）；多线程操作（事务绑定 ThreadLocal 连接）。

### 6.4 JdbcTemplate：JDBC 六步走的框架封装 ★★

| 六步走 | JdbcTemplate 是否替你做 |
|---|---|
| 1 加载驱动 | 是（Spring Boot 自动配置） |
| 2 获取连接 | 是（从 `DataSource` 连接池借） |
| 3 创建 Statement | 是（内部用 `PreparedStatement`） |
| 4 执行 SQL | 是 |
| 5 处理结果集 | 半自动：你写 `RowMapper` 映射，它负责遍历 |
| 6 关闭资源 | 是（模板方法内部 finally 关闭/归还） |

```java
@Repository
public class StudentDao {
    private final JdbcTemplate jdbc;

    public StudentDao(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public List<Student> findAbove(double score) {
        String sql = "SELECT id, name, score FROM student WHERE score > ?";
        return jdbc.query(sql, (rs, rowNum) -> new Student(
                rs.getInt("id"), rs.getString("name"), rs.getDouble("score")), score);
    }

    public int updateScore(int id, double score) {
        return jdbc.update("UPDATE student SET score = ? WHERE id = ?", score, id);
    }
}
```

**要点：**
- `JdbcTemplate` 需要 `DataSource`，Spring Boot 会自动配置。
- 异常统一转换为 `DataAccessException` 体系（`@Repository` 的异常转换也在这里体现）。
- 常用方法：`update()`、`query()`、`queryForObject()`、`queryForList()`、`batchUpdate()`。
- **底层仍然是 JDBC**，最终落到 `Connection / PreparedStatement / ResultSet` —— 这就是课件说的「所有框架都建立在它之上」。

### 6.5 IoC 与 AOP 对比记忆

| | IoC | AOP |
|---|---|---|
| 全称 | Inversion of Control | Aspect-Oriented Programming |
| 解决的问题 | 对象创建与依赖耦合 | 横切逻辑散落、重复 |
| 核心机制 | 容器 + DI | 动态代理 + 织入 |
| 关键词 | 反转、注入、Bean | 切面、切点、通知、代理 |
| 典型体现 | `@Autowired`、`@Component` | `@Transactional`、日志切面 |
| 关系 | AOP 依赖 IoC 容器创建代理对象 | AOP 是 IoC 容器的一项能力 |

---

## 7. 20 问速背（合上书自测）

1. **Runnable 和 Callable 最大区别？**
   有无返回值、能否抛受检异常；Callable 必须配合线程池和 Future。

2. **Callable 能直接交给 Thread 吗？**
   不能，要用 `FutureTask` 包装。

3. **start() 和 run() 的区别？**
   start 开新线程由 JVM 调 run；run 是普通方法调用。start 只能调一次。

4. **线程有哪六种状态？**
   NEW、RUNNABLE、BLOCKED、WAITING、TIMED_WAITING、TERMINATED。

5. **sleep 和 wait 的区别？**
   sleep 不释放锁、Thread 静态方法、到点自醒；wait 释放锁、Object 方法、需在同步块、靠 notify 或超时唤醒。

6. **synchronized 修饰实例方法、静态方法、代码块，锁分别是谁？**
   this、类.class、括号里的对象。

7. **为什么 wait 要用 while 不用 if？**
   防虚假唤醒、防被其他线程抢先改条件。

8. **线程池七个参数？**
   corePoolSize、maximumPoolSize、keepAliveTime、unit、workQueue、threadFactory、handler。

9. **线程池提交任务的顺序？**
   核心线程 → 队列 → 最大线程 → 拒绝策略。

10. **volatile 能保证什么、不能保证什么？**
    保证可见性和有序性，不保证原子性。

11. **JDBC 六步？**
    加载驱动 → 获取连接 → 创建 Statement → 执行 SQL → 处理结果集 → 关闭资源（逆序）。

12. **为什么用 PreparedStatement？**
    预编译防 SQL 注入、重复执行性能好、参数分离可读性高。

13. **ResultSet 取值下标从几开始？**
    从 1 开始；推荐用列名。

14. **JDBC 关闭顺序？**
    ResultSet → Statement → Connection。

15. **什么是 IoC 和 DI？**
    IoC 是把对象创建与依赖维护权交给容器；DI 是它的实现方式，容器把依赖注入进来。

16. **Spring 三种注入方式，推荐哪种？**
    构造器、Setter、字段；推荐构造器注入。

17. **Bean 默认作用域？prototype 有什么特点？**
    singleton；prototype 每次获取都新建，容器不管理销毁。

18. **AOP 的核心术语？**
    Aspect、JoinPoint、Pointcut、Advice、Weaving、Target、Proxy。

19. **五种通知及执行顺序？**
    Around 前半 → Before → 目标 → Around 后半 → AfterReturning → After；异常走 AfterThrowing → After。

20. **@Transactional 为什么会失效？**
    自调用、非 public、异常被吞、受检异常未配 rollbackFor、类未被管理、引擎不支持/多线程。

---

## 8. 考前最后一眼：易混点对照

| 易混对 | 一句话区分 |
|---|---|
| IoC vs DI | IoC 是思想，DI 是实现 |
| BeanFactory vs ApplicationContext | 前者懒加载、基础；后者预加载单例、功能全 |
| `@Autowired` vs `@Resource` | 前者按类型（byType），后者按名称（byName） |
| `@Component` vs `@Bean` | 前者标自己的类，后者标配置类的方法 |
| JDK 代理 vs CGLIB | 前者靠接口，后者靠继承子类 |
| Filter vs Interceptor | 前者 Servlet 规范、管所有请求；后者 Spring MVC、只管 Controller |
| `@Controller` vs `@RestController` | 后者 = 前者 + `@ResponseBody` |
| `REQUIRED` vs `REQUIRES_NEW` | 前者加入现有事务，后者挂起现有事务另起新事务 |
| Statement vs PreparedStatement | 后者预编译 + 防注入 |
| `executeQuery` vs `executeUpdate` | 前者返回 ResultSet（查），后者返回影响行数（增删改） |
| 事务默认回滚异常 | RuntimeException / Error；受检异常不回滚 |

---

## 9. 明天的答题策略

1. **名词解释**：先给英文全称，再给一句话定义，最后补一句作用。例：IoC（Inversion of Control，控制反转）是指把对象的创建权和依赖维护权交给容器，从而降低耦合。
2. **简答题**：分点写，每点一个小标题。老师按点给分，不要写成一整段。
3. **代码题**：JDBC 六步走务必写出 `try-with-resources` 或 `finally` 关闭；多线程题先写 `Runnable`/`Callable`，再提交线程池。
4. **综合题**：只要涉及「日志/事务/权限/缓存」，先答 **AOP + 动态代理**；只要涉及「对象怎么来的、依赖怎么来的」，先答 **IoC + DI**。
5. **不确定时**：优先写「概念 + 作用 + 一个例子」，这三段几乎覆盖所有简答题的采分点。

---

*整理依据：第 9 章《多线程》课件（92 页）、2.1《JDBC 教程》课件（106 页）；Spring 部分按课程实验四/五的 Spring Boot 要求与 Spring 通用考试范围整理。*
