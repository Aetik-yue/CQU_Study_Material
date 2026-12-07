# 实验四选题二：基于 Java Socket 的多人聊天系统

## 功能

- 多个客户端通过 TCP 长连接加入同一聊天房间。
- 文字、图片、文件均通过服务器转发。
- 在线成员列表实时刷新；客户端直接关闭进程或断网后自动剔除。
- 从在线列表选择 1 人进行私聊，选择 2 人及以上进行群聊；服务器只向显式目标 ID 路由，不使用全员广播冒充群聊。
- 文件按 64 KiB 分块传输，发送端与接收端均显示百分比进度；网络读写在后台线程执行，不阻塞 Swing 界面。
- 文件结束使用 SHA-256 校验，接收文件按客户端 ID 分目录保存，图片自动显示缩略图。

## 技术栈

Java 21、Java Socket/ServerSocket、Swing、DataInputStream/DataOutputStream、SHA-256。无第三方运行依赖。

## 目录

```text
multi-chat/
├─ src/main/java/com/cqu/chat/
│  ├─ Protocol.java          长度前缀帧协议、字段与分块编解码
│  ├─ ChatServer.java        在线成员、目标路由、传输会话、日志
│  ├─ ChatServerMain.java    服务端控制台/无界面模式
│  └─ ChatClient.java        Swing 聊天界面、进度窗口、文件收发
├─ src/test/java/com/cqu/chat/
│  ├─ IntegrationChatTest.java 三客户端集成测试（50 项断言）
│  └─ CaptureChatDemo.java     GUI 演示与证据截图
├─ evidence/                 测试日志、服务器日志、实测截图
├─ build.bat
├─ run-server.bat
├─ run-client.bat
└─ run-tests.bat
```

## 编译运行

要求 JDK 17 及以上，`java`、`javac` 已加入 PATH。

```bat
build.bat
run-server.bat
run-client.bat
```

可多次运行 `run-client.bat`，或直接运行 JAR：

```bat
java -jar multi-chat.jar
java -Dfile.encoding=UTF-8 -cp multi-chat.jar com.cqu.chat.ChatClient 127.0.0.1 Alice
```

服务器默认端口 TCP 8889。跨机器部署时，将客户端连接地址改为服务器 IP，并放行端口。

## 使用

1. 启动服务器。
2. 启动至少三个客户端，分别填写 Alice、Bob、Carol 并连接。
3. 在 Alice 的在线列表中只选 Bob，发送文字：只有 Bob 收到。
4. 同时选 Bob 与 Carol，发送文字或文件：两人收到，其他成员不会收到。
5. 点击“发送图片”或“发送文件”，观察百分比进度；接收端自动保存并校验文件。
6. 关闭 Carol 客户端，Alice 与 Bob 的在线列表自动移除 Carol。

## 应用协议

帧结构：`4 字节大端帧长 + 1 字节类型 + 变长字段`，最大帧 1 MiB。

| 类型 | 值 | 方向 | 字段 |
|---|---:|---|---|
| JOIN | 1 | C→S | 昵称 |
| WELCOME | 2 | S→C | 客户端 ID |
| PRESENCE | 3 | S→C | 人数、（ID、昵称）×N |
| ERROR | 4 | S→C | 错误文本 |
| TEXT | 5 | C→S | 目标数、目标 ID、文字 |
| FILE_HEADER | 6 | C→S | transferId、目标、类型、文件名、长度、分块数、SHA-256 |
| FILE_CHUNK | 7 | C→S | transferId、序号、分块字节 |
| FILE_END | 8 | C→S | transferId |
| LEAVE | 9 | C→S | 无 |
| DELIVER_TEXT | 10 | S→C | 发送者 ID/昵称、文字 |
| DELIVER_FILE_HEADER | 11 | S→C | 发送者、transferId、类型、文件名、长度、分块数、SHA-256 |
| DELIVER_FILE_CHUNK | 12 | S→C | transferId、序号、分块字节 |
| DELIVER_FILE_END | 13 | S→C | transferId |

服务器在 FILE_HEADER 时创建传输会话，校验发送者、目标在线状态、文件大小、分块数与 SHA-256 格式；FILE_CHUNK 校验序号和长度；FILE_END 删除会话并通知目标。所有 socket 写入使用同一锁，避免多个线程把报文写交错。

## 测试

```bat
run-tests.bat
```

通过标准：`RESULT ALL GREEN assertions=50`。测试覆盖私聊隔离、显式群聊、文件头/分块/结束、200000 字节重组、SHA-256、断线列表剔除。

## 证据文件

- `chat-alice.png`：Alice 的私聊/群聊/文件发送记录。
- `chat-bob.png`、`chat-carol.png`：收到私聊、群聊、图片缩略图与文件保存提示。
- `transfer-progress.png`：4 MiB 文件发送到 26% 时的真实进度窗口。
- `chat-after-leave.png`：Carol 离开后在线列表由 3 人变为 2 人。
- `integration-test.txt`：50 项断言日志。
- `server.log`：服务器成员与目标路由日志。

## 边界

当前为单房间、最多 50 人、文件最大 100 MiB（图片 20 MiB），历史消息不持久化。公网部署需增加账号认证、TLS 加密、限流与内容审核。
