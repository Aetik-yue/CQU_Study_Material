package com.netchat.server;

import com.netchat.protocol.Frame;
import com.netchat.protocol.PacketType;
import com.netchat.protocol.Payloads;

import java.io.EOFException;
import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * NetChat TCP 多人聊天转发服务器核心引擎。
 * 支持在线用户注册与实时推送、应用层心跳保活与异常断线自动剔除、
 * 严格路由的一对一私聊与成员隔离的多人群组通信（文字/图片/分片文件）。
 */
public final class ChatServer {
    public static final int DEFAULT_PORT = 9000;
    public static final long DEFAULT_HEARTBEAT_TIMEOUT_MS = 9000L;
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm:ss.SSS");

    public interface ServerListener {
        void onLog(String level, String message);
        void onUsersChanged(List<Payloads.OnlineUserInfo> users);
        void onGroupsChanged(List<Payloads.GroupInfo> groups);
        void onStatsChanged(long forwardedFrames, long forwardedBytes);
        void onRunningStateChanged(boolean running, int port);
    }

    private final int port;
    private final long heartbeatTimeoutMs;
    private final ServerListener listener;

    private final ConcurrentHashMap<String, ClientSession> sessions = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, ChatGroup> groups = new ConcurrentHashMap<>();
    private final AtomicInteger seqGenerator = new AtomicInteger(0);
    private final AtomicInteger groupIdGenerator = new AtomicInteger(1000);
    private final AtomicLong forwardedFrames = new AtomicLong(0);
    private final AtomicLong forwardedBytes = new AtomicLong(0);
    private final AtomicLong lastStatsNotifyNs = new AtomicLong(0);
    private final AtomicBoolean running = new AtomicBoolean(false);

    private ServerSocket serverSocket;
    private ExecutorService clientPool;
    private ScheduledExecutorService heartbeatMonitor;
    private Thread acceptThread;

    public ChatServer(int port, long heartbeatTimeoutMs, ServerListener listener) {
        this.port = port;
        this.heartbeatTimeoutMs = heartbeatTimeoutMs;
        this.listener = listener;
    }

    public void start() throws IOException {
        if (!running.compareAndSet(false, true)) {
            return;
        }
        serverSocket = new ServerSocket(port);
        serverSocket.setReuseAddress(true);
        clientPool = Executors.newCachedThreadPool(r -> {
            Thread t = new Thread(r, "ChatClientHandler-" + System.nanoTime());
            t.setDaemon(true);
            return t;
        });
        heartbeatMonitor = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "HeartbeatReaper");
            t.setDaemon(true);
            return t;
        });
        heartbeatMonitor.scheduleAtFixedRate(this::scanHeartbeatTimeouts, 1500, 1500, TimeUnit.MILLISECONDS);

        acceptThread = new Thread(this::acceptLoop, "ServerAccept-" + port);
        acceptThread.setDaemon(true);
        acceptThread.start();

        notifyState(true);
        log("INFO", String.format("服务端已启动，监听 TCP 端口 %d（心跳超时阈值 %d ms）", port, heartbeatTimeoutMs));
    }

    public void stop() {
        if (!running.getAndSet(false)) {
            return;
        }
        try {
            if (serverSocket != null) {
                serverSocket.close();
            }
        } catch (IOException ignored) {
        }
        for (ClientSession session : sessions.values()) {
            session.close();
        }
        sessions.clear();
        groups.clear();
        if (heartbeatMonitor != null) {
            heartbeatMonitor.shutdownNow();
        }
        if (clientPool != null) {
            clientPool.shutdownNow();
        }
        notifyUsersChanged();
        notifyGroupsChanged();
        notifyState(false);
        log("INFO", "服务端已停止监听并释放所有会话连接");
    }

    public boolean isRunning() {
        return running.get();
    }

    public int getPort() {
        return serverSocket != null ? serverSocket.getLocalPort() : port;
    }

    public List<Payloads.OnlineUserInfo> getOnlineUsersSnapshot() {
        List<Payloads.OnlineUserInfo> list = new ArrayList<>();
        for (ClientSession s : sessions.values()) {
            if (s.getUsername() != null && !s.isClosed()) {
                list.add(s.toUserInfo());
            }
        }
        list.sort(Comparator.comparingLong(Payloads.OnlineUserInfo::loginTimeMs));
        return list;
    }

    public List<Payloads.GroupInfo> getGroupsSnapshot() {
        List<Payloads.GroupInfo> list = new ArrayList<>();
        for (ChatGroup g : groups.values()) {
            list.add(g.toGroupInfo());
        }
        list.sort(Comparator.comparing(Payloads.GroupInfo::groupId));
        return list;
    }

    private void acceptLoop() {
        while (running.get()) {
            try {
                Socket socket = serverSocket.accept();
                socket.setTcpNoDelay(true);
                socket.setKeepAlive(true);
                socket.setSoTimeout((int) (heartbeatTimeoutMs + 3000));
                clientPool.submit(() -> handleClient(socket));
            } catch (SocketException e) {
                if (running.get()) {
                    log("WARN", "Accept 异常: " + e.getMessage());
                }
            } catch (IOException e) {
                if (running.get()) {
                    log("ERROR", "接入连接失败: " + e.getMessage());
                }
            }
        }
    }

    private void handleClient(Socket socket) {
        ClientSession session = null;
        String disconnectReason = "连接断开";
        try {
            final ClientSession[] ref = new ClientSession[1];
            session = new ClientSession(socket, () -> {
                if (ref[0] != null) {
                    disconnectSession(ref[0], "TCP 写通道异常");
                }
            });
            ref[0] = session;

            // 首包必须为 LOGIN_REQ
            Frame firstFrame = session.readNextFrame();
            if (firstFrame.getType() != PacketType.LOGIN_REQ) {
                sendLoginResp(session, false, "协议错误：首包必须为登录请求", "");
                return;
            }
            Payloads.LoginReq req = Payloads.LoginReq.fromBytes(firstFrame.getPayload());
            String username = req.username() == null ? "" : req.username().trim();
            if (username.isEmpty() || username.length() > 32) {
                sendLoginResp(session, false, "用户名无效（长度需在 1~32 个字符之间）", "");
                return;
            }
            if (sessions.putIfAbsent(username, session) != null) {
                sendLoginResp(session, false, "用户名 \"" + username + "\" 已在线，请更换其他昵称", "");
                log("WARN", String.format("拒绝重复登录：%s（来自 %s）", username, session.getRemoteAddr()));
                return;
            }
            session.setUsername(username);
            session.touchHeartbeat();
            sendLoginResp(session, true, "登录成功", username);
            log("INFO", String.format("[用户上线] %s (%s) 登录成功，当前在线 %d 人",
                    username, session.getRemoteAddr(), sessions.size()));

            broadcastUserList();
            syncExistingGroupsToUser(session);

            // 主读循环
            while (running.get() && !session.isClosed()) {
                Frame frame = session.readNextFrame();
                session.touchHeartbeat();
                dispatchFrame(session, frame);
            }
        } catch (SocketTimeoutException e) {
            disconnectReason = "Socket 读超时（未收到心跳）";
        } catch (EOFException e) {
            disconnectReason = "客户端主动关闭连接或进程终止";
        } catch (IOException e) {
            disconnectReason = "连接异常中断（" + e.getMessage() + "）";
        } finally {
            if (session != null) {
                disconnectSession(session, disconnectReason);
            } else {
                try {
                    socket.close();
                } catch (IOException ignored) {
                }
            }
        }
    }

    private void dispatchFrame(ClientSession session, Frame frame) throws IOException {
        switch (frame.getType()) {
            case HEARTBEAT_PING -> {
                Payloads.Heartbeat ping = Payloads.Heartbeat.fromBytes(frame.getPayload());
                session.touchHeartbeat();
                Frame pong = new Frame(PacketType.HEARTBEAT_PONG, (short) 0, nextSeq(),
                        new Payloads.Heartbeat(ping.timestampMs()).toBytes());
                session.enqueue(pong);
                notifyUsersChanged();
            }
            case LOGOUT_REQ -> {
                disconnectSession(session, "用户主动退出登录");
            }
            case GROUP_CREATE_REQ -> handleGroupCreate(session, frame);
            case CHAT_TEXT -> handleChatText(session, frame);
            case TRANSFER_INIT -> handleTransferInit(session, frame);
            case TRANSFER_CHUNK -> handleTransferChunk(session, frame);
            case TRANSFER_COMPLETE -> handleTransferComplete(session, frame);
            case TRANSFER_ACK -> handleTransferAck(session, frame);
            default -> log("WARN", "忽略未支持帧类型: " + frame.getType());
        }
    }

    private void handleGroupCreate(ClientSession creatorSession, Frame frame) throws IOException {
        Payloads.GroupCreateReq req = Payloads.GroupCreateReq.fromBytes(frame.getPayload());
        String creator = creatorSession.getUsername();
        String groupName = req.groupName() == null ? "" : req.groupName().trim();
        if (groupName.isEmpty()) {
            sendSystemNotice(creatorSession, "WARN", "群组名称不能为空");
            return;
        }
        Set<String> validOthers = new LinkedHashSet<>();
        for (String m : req.members()) {
            if (m != null && !m.equals(creator) && sessions.containsKey(m)) {
                validOthers.add(m);
            }
        }
        if (validOthers.size() < 2) {
            sendSystemNotice(creatorSession, "WARN", "组通信要求至少选择 2 位其他在线成员");
            return;
        }
        String groupId = "GRP-" + groupIdGenerator.incrementAndGet();
        ChatGroup group = new ChatGroup(groupId, groupName, creator, validOthers);
        groups.put(groupId, group);

        Payloads.GroupInfo info = group.toGroupInfo();
        byte[] payload = info.toBytes();
        // 严格仅向群成员推送 GROUP_SYNC，禁止向非成员广播
        for (String member : group.getMembersSnapshot()) {
            ClientSession target = sessions.get(member);
            if (target != null) {
                target.enqueue(new Frame(PacketType.GROUP_SYNC, Frame.FLAG_SCOPE_GROUP, nextSeq(), payload));
            }
        }
        notifyGroupsChanged();
        log("INFO", String.format("[创建群组] %s 创建群组 %s「%s」，成员(%d)：%s",
                creator, groupId, groupName, info.members().size(), String.join("、", info.members())));
    }

    private void handleChatText(ClientSession senderSession, Frame frame) throws IOException {
        Payloads.ChatText msg = Payloads.ChatText.fromBytes(frame.getPayload());
        String sender = senderSession.getUsername();
        // 强制服务端覆写 sender，防止客户端伪造发送者身份
        Payloads.ChatText verified = new Payloads.ChatText(
                msg.scope(), msg.targetId(), sender, msg.msgId(), msg.timestampMs(), msg.content());
        byte[] payload = verified.toBytes();

        List<ClientSession> targets = resolveForwardTargets(senderSession, verified.scope(), verified.targetId());
        if (targets.isEmpty()) {
            return;
        }
        short flags = verified.scope() == Frame.SCOPE_GROUP ? Frame.FLAG_SCOPE_GROUP : 0;
        for (ClientSession target : targets) {
            Frame outFrame = new Frame(PacketType.CHAT_TEXT, flags, nextSeq(), payload);
            target.enqueue(outFrame);
            recordForward(outFrame.totalBytes(), true);
        }
        String preview = verified.content().length() > 28
                ? verified.content().substring(0, 28) + "..."
                : verified.content();
        if (verified.scope() == Frame.SCOPE_PRIVATE) {
            log("ROUTE", String.format("[私聊文本] %s -> %s : \"%s\"", sender, verified.targetId(), preview));
        } else {
            ChatGroup g = groups.get(verified.targetId());
            String gName = g != null ? g.getGroupName() : verified.targetId();
            log("ROUTE", String.format("[群聊文本] %s -> %s(%s) [定向转发 %d 人] : \"%s\"",
                    sender, verified.targetId(), gName, targets.size(), preview));
        }
    }

    private void handleTransferInit(ClientSession senderSession, Frame frame) throws IOException {
        Payloads.TransferInit init = Payloads.TransferInit.fromBytes(frame.getPayload());
        String sender = senderSession.getUsername();
        Payloads.TransferInit verified = new Payloads.TransferInit(
                init.scope(), init.targetId(), sender, init.transferId(), init.isImage(),
                init.fileName(), init.totalSize(), init.totalChunks(), init.sha256());
        List<ClientSession> targets = resolveForwardTargets(senderSession, verified.scope(), verified.targetId());
        if (targets.isEmpty()) {
            return;
        }
        byte[] payload = verified.toBytes();
        short flags = buildTransferFlags(verified.scope(), verified.isImage());
        for (ClientSession target : targets) {
            Frame outFrame = new Frame(PacketType.TRANSFER_INIT, flags, nextSeq(), payload);
            target.enqueue(outFrame);
            recordForward(outFrame.totalBytes());
        }
        String kind = verified.isImage() ? "图片" : "文件";
        String scopeText = verified.scope() == Frame.SCOPE_PRIVATE ? "私聊" : "群聊";
        log("FILE", String.format("[%s%s开始] %s -> %s (%d目标) : %s (%s, %d分片)",
                scopeText, kind, sender, verified.targetId(), targets.size(), verified.fileName(),
                Payloads.formatSize(verified.totalSize()), verified.totalChunks()));
    }

    private void handleTransferChunk(ClientSession senderSession, Frame frame) throws IOException {
        Payloads.TransferChunk chunk = Payloads.TransferChunk.fromBytes(frame.getPayload());
        String sender = senderSession.getUsername();
        Payloads.TransferChunk verified = new Payloads.TransferChunk(
                chunk.scope(), chunk.targetId(), sender, chunk.transferId(), chunk.chunkIndex(), chunk.data());
        List<ClientSession> targets = resolveForwardTargets(senderSession, verified.scope(), verified.targetId());
        if (targets.isEmpty()) {
            return;
        }
        byte[] payload = verified.toBytes();
        for (ClientSession target : targets) {
            Frame outFrame = new Frame(PacketType.TRANSFER_CHUNK, frame.getFlags(), nextSeq(), payload);
            target.enqueue(outFrame);
            recordForward(outFrame.totalBytes());
        }
    }

    private void handleTransferComplete(ClientSession senderSession, Frame frame) throws IOException {
        Payloads.TransferComplete complete = Payloads.TransferComplete.fromBytes(frame.getPayload());
        String sender = senderSession.getUsername();
        Payloads.TransferComplete verified = new Payloads.TransferComplete(
                complete.scope(), complete.targetId(), sender, complete.transferId(), complete.sha256());
        List<ClientSession> targets = resolveForwardTargets(senderSession, verified.scope(), verified.targetId());
        if (targets.isEmpty()) {
            return;
        }
        byte[] payload = verified.toBytes();
        for (ClientSession target : targets) {
            Frame outFrame = new Frame(PacketType.TRANSFER_COMPLETE, frame.getFlags(), nextSeq(), payload);
            target.enqueue(outFrame);
            recordForward(outFrame.totalBytes(), true);
        }
        log("FILE", String.format("[传输完成] %s -> %s (transferId=%s, 定向转发 %d 人)",
                sender, verified.targetId(), verified.transferId(), targets.size()));
    }

    private void handleTransferAck(ClientSession receiverSession, Frame frame) throws IOException {
        Payloads.TransferAck ack = Payloads.TransferAck.fromBytes(frame.getPayload());
        log("FILE", String.format("[校验回执] %s 确认 %s : %s (%s)",
                receiverSession.getUsername(), ack.transferId(),
                ack.verified() ? "SHA-256 一致" : "校验失败", ack.message()));
    }

    /**
     * 核心路由解析器：严格区分一对一私聊与成员受限的群组转发，绝不执行全员广播。
     */
    private List<ClientSession> resolveForwardTargets(ClientSession senderSession, byte scope, String targetId) {
        String sender = senderSession.getUsername();
        List<ClientSession> targets = new ArrayList<>();
        if (scope == Frame.SCOPE_PRIVATE) {
            ClientSession peer = sessions.get(targetId);
            if (peer == null || peer.isClosed()) {
                sendSystemNotice(senderSession, "WARN", "目标用户 \"" + targetId + "\" 当前不在线，消息未送达");
                return targets;
            }
            targets.add(peer);
            return targets;
        }
        if (scope == Frame.SCOPE_GROUP) {
            ChatGroup group = groups.get(targetId);
            if (group == null) {
                sendSystemNotice(senderSession, "WARN", "群组 \"" + targetId + "\" 不存在");
                return targets;
            }
            if (!group.hasMember(sender)) {
                sendSystemNotice(senderSession, "ERROR", "权限拒绝：你不是群组 " + targetId + " 的成员");
                log("WARN", String.format("[越权拦截] 非群成员 %s 试图向 %s 发送数据", sender, targetId));
                return targets;
            }
            for (String member : group.getMembersSnapshot()) {
                if (!member.equals(sender)) {
                    ClientSession peer = sessions.get(member);
                    if (peer != null && !peer.isClosed()) {
                        targets.add(peer);
                    }
                }
            }
            return targets;
        }
        return targets;
    }

    private void scanHeartbeatTimeouts() {
        long now = System.currentTimeMillis();
        for (ClientSession session : new ArrayList<>(sessions.values())) {
            if (session.isClosed()) {
                continue;
            }
            long idleMs = now - session.getLastHeartbeatMs();
            if (idleMs > heartbeatTimeoutMs) {
                log("WARN", String.format("[心跳超时] 用户 %s (%s) 已 %d ms 未响应心跳，触发自动剔除",
                        session.getUsername(), session.getRemoteAddr(), idleMs));
                disconnectSession(session, "心跳超时自动剔除（" + idleMs + " ms 无响应）");
            }
        }
    }

    private void disconnectSession(ClientSession session, String reason) {
        String username = session.getUsername();
        boolean removed = false;
        if (username != null) {
            removed = sessions.remove(username, session);
        }
        session.close();
        if (removed) {
            log("INFO", String.format("[用户下线] %s (%s) 已从在线列表剔除 — 原因：%s，剩余在线 %d 人",
                    username, session.getRemoteAddr(), reason, sessions.size()));
            broadcastUserList();
            broadcastSystemNotice("INFO", "用户 " + username + " 已离线（" + reason + "）");
        }
    }

    private void broadcastUserList() {
        List<Payloads.OnlineUserInfo> snapshot = getOnlineUsersSnapshot();
        byte[] payload = new Payloads.UserListSync(snapshot).toBytes();
        for (ClientSession s : sessions.values()) {
            if (!s.isClosed()) {
                s.enqueue(new Frame(PacketType.USER_LIST_SYNC, (short) 0, nextSeq(), payload));
            }
        }
        notifyUsersChanged();
    }

    private void syncExistingGroupsToUser(ClientSession session) {
        String username = session.getUsername();
        for (ChatGroup group : groups.values()) {
            if (group.hasMember(username)) {
                session.enqueue(new Frame(PacketType.GROUP_SYNC, Frame.FLAG_SCOPE_GROUP, nextSeq(),
                        group.toGroupInfo().toBytes()));
            }
        }
    }

    private void broadcastSystemNotice(String level, String message) {
        byte[] payload = new Payloads.SystemNotice(level, message).toBytes();
        for (ClientSession s : sessions.values()) {
            if (!s.isClosed()) {
                s.enqueue(new Frame(PacketType.SYSTEM_NOTICE, (short) 0, nextSeq(), payload));
            }
        }
    }

    private void sendSystemNotice(ClientSession session, String level, String message) {
        session.enqueue(new Frame(PacketType.SYSTEM_NOTICE, (short) 0, nextSeq(),
                new Payloads.SystemNotice(level, message).toBytes()));
    }

    private void sendLoginResp(ClientSession session, boolean success, String message, String username) {
        session.enqueue(new Frame(PacketType.LOGIN_RESP, (short) 0, nextSeq(),
                new Payloads.LoginResp(success, message, username).toBytes()));
    }

    private short buildTransferFlags(byte scope, boolean isImage) {
        short flags = 0;
        if (scope == Frame.SCOPE_GROUP) {
            flags |= Frame.FLAG_SCOPE_GROUP;
        }
        if (isImage) {
            flags |= Frame.FLAG_MEDIA_IMAGE;
        }
        return flags;
    }

    private int nextSeq() {
        return seqGenerator.incrementAndGet();
    }

    private void recordForward(int bytes, boolean forceNotify) {
        long f = forwardedFrames.incrementAndGet();
        long b = forwardedBytes.addAndGet(bytes);
        if (listener != null) {
            long now = System.nanoTime();
            long prev = lastStatsNotifyNs.get();
            if (forceNotify || (now - prev >= 100_000_000L && lastStatsNotifyNs.compareAndSet(prev, now))) {
                listener.onStatsChanged(f, b);
            }
        }
    }

    private void recordForward(int bytes) {
        recordForward(bytes, false);
    }

    private void log(String level, String msg) {
        String line = String.format("[%s] [%s] %s", LocalTime.now().format(TIME_FMT), level, msg);
        if (listener != null) {
            listener.onLog(level, line);
        }
    }

    private void notifyUsersChanged() {
        if (listener != null) {
            listener.onUsersChanged(getOnlineUsersSnapshot());
        }
    }

    private void notifyGroupsChanged() {
        if (listener != null) {
            listener.onGroupsChanged(getGroupsSnapshot());
        }
    }

    private void notifyState(boolean state) {
        if (listener != null) {
            listener.onRunningStateChanged(state, getPort());
        }
    }
}
