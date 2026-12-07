# 实验四：基于 Java Socket 的共享白板系统

## 1. 实验题目与要求

依据《01 实验4 Socket编程-20261110.pptx》的“共享白板系统”题目实现：

- 服务器转发多个客户端的文字、直线、矩形、圆形等绘图数据，实时同步。
- 所有参与者均可发起或取消共享；取消后所有客户端立即清空白板并禁止绘图。
- 在线参与者列表和共享状态实时一致；客户端断开后自动剔除。
- 网络断开后重新连接，共享期间的历史内容可恢复。
- 提供可视化界面，采用 TCP 长连接，并定义详细应用协议。

## 2. 技术栈

- Java 21
- Java Socket / ServerSocket（TCP）
- Swing（GUI、EDT）
- 自定义长度前缀二进制帧协议（UTF-8 文本、double/float/int 字段）
- 无第三方运行依赖

## 3. 目录结构

```text
shared-whiteboard/
├─ src/main/java/com/cqu/whiteboard/
│  ├─ Protocol.java          应用层帧协议与字段编解码
│  ├─ DrawOp.java            可重放绘图操作记录
│  ├─ WhiteboardServer.java  房间、在线列表、状态机、历史快照、广播
│  ├─ WhiteboardServerMain.java 服务端控制台/无界面模式
│  └─ WhiteboardClient.java  客户端 GUI、鼠标绘图、网络读取线程
├─ src/test/java/com/cqu/whiteboard/
│  ├─ IntegrationTest.java   三客户端协议集成测试（55 项断言）
│  └─ CaptureDemo.java       Swing 事件驱动的 GUI 演示与截图
├─ evidence/                 测试日志、服务器日志、实测截图
├─ build.bat
├─ run-server.bat
├─ run-client.bat
└─ run-tests.bat
```

## 4. 编译与运行

要求已安装 JDK 17 或更高版本，并配置 `java`、`javac` 到 PATH。

```bat
build.bat
run-server.bat
run-client.bat
```

在不同机器上部署时，将客户端连接地址由 `127.0.0.1` 改为服务器 IP；服务器需放行 TCP 8888 端口。可在多台机器或同一机器启动多个客户端，昵称分别填写。

也可直接运行已打包的 JAR：

```bat
java -jar shared-whiteboard.jar
java -Dfile.encoding=UTF-8 -cp shared-whiteboard.jar com.cqu.whiteboard.WhiteboardClient 127.0.0.1 Client
```

无界面服务器模式：

```bat
java -cp target\classes com.cqu.whiteboard.WhiteboardServerMain --headless 8888
```

## 5. 使用步骤

1. 启动服务器，看到“服务器启动，监听 0.0.0.0:8888”。
2. 启动至少两个客户端，填写不同昵称并点击“连接”。
3. 任意客户端点击“发起共享”，其他客户端进入可绘制状态。
4. 选择直线、矩形、椭圆或文字，在画板上拖动/点击；所有在线客户端同步显示。
5. 任意客户端点击“取消共享”，所有客户端立即清空并退出可绘制状态。
6. 共享期间新加入的客户端通过 `WELCOME` 快照恢复已有图形；关闭客户端后，其他端在线列表自动移除该成员。

## 6. 应用协议

所有报文采用：

```text
4 字节大端帧长度 | 1 字节报文类型 | 变长字段
```

| 类型 | 值 | 方向 | 字段 |
|---|---:|---|---|
| JOIN | 1 | C→S | 昵称 UTF |
| WELCOME | 2 | S→C | 客户端 ID、共享状态、发起人、快照条数、DrawOp×N |
| PRESENCE | 3 | S→C | 人数、（ID、昵称）×N |
| STATE | 4 | S→C | 共享状态、发起人 |
| DRAW | 5 | C→S / S→C | 绘图操作；广播时增加发送者 ID |
| CLEAR | 6 | C→S / S→C | 发送者 ID（广播时） |
| LEAVE | 7 | C→S | 无 |
| ERROR | 8 | S→C | 错误文本 UTF |
| SHARE | 9 | C→S | 无 |
| CANCEL | 10 | C→S | 无 |

`DrawOp` 字段：类型、起止坐标、ARGB 颜色、线宽、文字内容、字号。服务器对每个连接使用独立线程；广播和快照通过同一把锁保证报文顺序；GUI 更新统一提交到 Swing EDT。

## 7. 测试

```bat
run-tests.bat
```

通过标准：输出 `RESULT ALL GREEN assertions=55`。测试覆盖：三客户端上线与列表刷新、共享状态广播、直线/中文文字转发、迟到成员快照、任意成员取消共享、取消后历史清空、断线列表移除、未共享时 DRAW 被拒绝。

GUI 实测证据位于 `evidence/`：

- `client-alice.png`、`client-bob.png`、`client-carol.png`：三端图形与文字一致。
- `client-late-join.png`：迟到成员恢复历史并看到 4 人在线。
- `client-after-leave.png`：成员离开后在线列表自动剔除。
- `client-cancelled.png`：取消共享后画板清空、绘图工具禁用。
- `integration-test.txt`：55 项断言完整日志。
- `server.log`：真实服务器加入/离开/共享/取消日志。

## 8. 已知边界

当前实现为单房间、最多 50 人、内存保存绘图历史，适用于课程实验。未实现持久化、账号认证和 TLS 加密；若部署到不可信公网，应进一步增加身份认证、加密传输和历史持久化。
