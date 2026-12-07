package com.netchat.client;

import com.netchat.protocol.Frame;
import com.netchat.protocol.PacketType;
import com.netchat.protocol.Payloads;
import com.netchat.protocol.ProtocolCodec;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.PriorityBlockingQueue;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * NetChat 客户端核心网络引擎：
 * - 独立读线程、优先级写线程（避免大文件分片阻塞心跳/文本）、定时心跳线程与异步文件分片线程池；
 * - 所有耗时网络与磁盘 I/O 均与 Swing EDT 彻底解耦，确保大文件/大图传输过程界面零卡顿。
 */
public final class ChatClientCore {
    public static final long HEARTBEAT_INTERVAL_MS = 3000L;

    public record TransferProgress(
            String transferId,
            byte scope,
            String targetId,
            String sender,
            String fileName,
            boolean isImage,
            boolean isUpload,
            long transferredBytes,
            long totalBytes,
            double speedBytesPerSec
    ) {
        public double percent() {
            return totalBytes <= 0 ? 100.0 : Math.min(100.0, transferredBytes * 100.0 / totalBytes);
        }
    }

    public record TransferCompleted(
            String transferId,
            byte scope,
            String targetId,
            String sender,
            String fileName,
            boolean isImage,
            boolean isUpload,
            long totalSize,
            Path localFile,
            boolean sha256Verified,
            String sha256
    ) {
    }

    public interface ClientListener {
        void onUserListUpdated(List<Payloads.OnlineUserInfo> users);
        void onGroupSynced(Payloads.GroupInfo group);
        void onChatTextReceived(Payloads.ChatText msg);
        void onTransferProgress(TransferProgress progress);
        void onTransferCompleted(TransferCompleted completed);
        void onHeartbeatRtt(long rttMs);
        void onSystemNotice(String level, String message);
        void onDisconnected(String reason);
    }

    private static final class IncomingTransfer {
        final Payloads.TransferInit init;
        final Path outputPath;
        final OutputStream out;
        final MessageDigest digest;
        final long startNs;
        long receivedBytes;
        long lastProgressNotifyNs;

        IncomingTransfer(Payloads.TransferInit init, Path outputPath) throws Exception {
            this.init = init;
            this.outputPath = outputPath;
            this.out = new BufferedOutputStream(Files.newOutputStream(outputPath), 64 * 1024);
            this.digest = MessageDigest.getInstance("SHA-256");
            this.startNs = System.nanoTime();
            this.lastProgressNotifyNs = 0L;
        }
    }

    private volatile ClientListener listener;
    private final Path downloadRoot;
    private final PriorityBlockingQueue<Frame> sendQueue = new PriorityBlockingQueue<>();
    private final AtomicLong enqueueCounter = new AtomicLong(0);
    private final AtomicInteger seqGenerator = new AtomicInteger(0);
    private final AtomicBoolean connected = new AtomicBoolean(false);
    private final AtomicBoolean loopsStarted = new AtomicBoolean(false);
    private final AtomicBoolean heartbeatPaused = new AtomicBoolean(false);
    private final ConcurrentHashMap<String, IncomingTransfer> incomingTransfers = new ConcurrentHashMap<>();

    private Socket socket;
    private DataInputStream in;
    private DataOutputStream out;
    private String username;
    private String serverHost;
    private int serverPort;

    private Thread readerThread;
    private Thread writerThread;
    private ScheduledExecutorService heartbeatScheduler;
    private ExecutorService transferExecutor;

    public ChatClientCore(Path downloadRoot) {
        this(null, downloadRoot);
    }

    public ChatClientCore(ClientListener listener, Path downloadRoot) {
        this.listener = listener;
        this.downloadRoot = downloadRoot;
    }

    public void setListener(ClientListener listener) {
        this.listener = listener;
    }

    public Payloads.LoginResp connect(String host, int port, String desiredUsername) throws IOException {
        return connect(host, port, desiredUsername, true);
    }

    public Payloads.LoginResp connect(String host, int port, String desiredUsername, boolean autoStartLoops) throws IOException {
        this.serverHost = host;
        this.serverPort = port;
        Socket s = new Socket();
        s.connect(new InetSocketAddress(host, port), 5000);
        s.setTcpNoDelay(true);
        s.setKeepAlive(true);
        DataInputStream dis = new DataInputStream(new BufferedInputStream(s.getInputStream(), 64 * 1024));
        DataOutputStream dos = new DataOutputStream(new BufferedOutputStream(s.getOutputStream(), 64 * 1024));

        Frame loginReq = new Frame(PacketType.LOGIN_REQ, (short) 0, nextSeq(),
                new Payloads.LoginReq(desiredUsername).toBytes());
        ProtocolCodec.writeFrame(dos, loginReq);

        Frame respFrame = ProtocolCodec.readFrame(dis);
        if (respFrame.getType() != PacketType.LOGIN_RESP) {
            s.close();
            throw new IOException("服务端返回非预期登录响应帧: " + respFrame.getType());
        }
        Payloads.LoginResp resp = Payloads.LoginResp.fromBytes(respFrame.getPayload());
        if (!resp.success()) {
            s.close();
            return resp;
        }

        this.socket = s;
        this.in = dis;
        this.out = dos;
        this.username = resp.username();
        this.connected.set(true);
        if (autoStartLoops) {
            startLoops();
        }
        return resp;
    }

    public void startLoops() {
        if (!connected.get() || !loopsStarted.compareAndSet(false, true)) {
            return;
        }
        transferExecutor = Executors.newFixedThreadPool(2, r -> {
            Thread t = new Thread(r, "TransferWorker-" + username);
            t.setDaemon(true);
            return t;
        });

        writerThread = new Thread(this::writerLoop, "ClientWriter-" + username);
        writerThread.setDaemon(true);
        writerThread.start();

        readerThread = new Thread(this::readerLoop, "ClientReader-" + username);
        readerThread.setDaemon(true);
        readerThread.start();

        heartbeatScheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "ClientHeartbeat-" + username);
            t.setDaemon(true);
            return t;
        });
        heartbeatScheduler.scheduleAtFixedRate(this::sendHeartbeatIfActive,
                HEARTBEAT_INTERVAL_MS, HEARTBEAT_INTERVAL_MS, TimeUnit.MILLISECONDS);
    }

    public String getUsername() {
        return username;
    }

    public String getServerEndpoint() {
        return serverHost + ":" + serverPort;
    }

    public boolean isConnected() {
        return connected.get();
    }

    /**
     * 用于模拟断网半开连接场景：暂停应用层心跳发送，验证服务端心跳超时自动剔除。
     */
    public void setHeartbeatPaused(boolean paused) {
        this.heartbeatPaused.set(paused);
    }

    public void sendText(byte scope, String targetId, String content) {
        if (!connected.get()) {
            return;
        }
        Payloads.ChatText msg = new Payloads.ChatText(
                scope, targetId, username, UUID.randomUUID().toString().substring(0, 8),
                System.currentTimeMillis(), content);
        short flags = scope == Frame.SCOPE_GROUP ? Frame.FLAG_SCOPE_GROUP : 0;
        enqueue(new Frame(PacketType.CHAT_TEXT, flags, nextSeq(), msg.toBytes()));
    }

    public void createGroup(String groupName, List<String> otherMembers) {
        if (!connected.get()) {
            return;
        }
        enqueue(new Frame(PacketType.GROUP_CREATE_REQ, Frame.FLAG_SCOPE_GROUP, nextSeq(),
                new Payloads.GroupCreateReq(groupName, otherMembers).toBytes()));
    }

    /**
     * 后台异步分片发送图片或文件，绝不阻塞调用线程（Swing EDT）。
     * @param maxBytesPerSec >0 时按指定速率平滑节流（用于演示/测试广域网链路下的非阻塞实时进度条），0 表示全速传输
     */
    public void sendMediaAsync(byte scope, String targetId, Path filePath, boolean isImage, long maxBytesPerSec) {
        if (!connected.get() || transferExecutor == null) {
            return;
        }
        transferExecutor.submit(() -> doSendMedia(scope, targetId, filePath, isImage, maxBytesPerSec));
    }

    private static final long UI_PROGRESS_INTERVAL_NS = 50_000_000L; // 50 ms 节流，防止大文件分片刷爆 Swing EDT

    private void doSendMedia(byte scope, String targetId, Path filePath, boolean isImage, long maxBytesPerSec) {
        try {
            long totalSize = Files.size(filePath);
            String fileName = filePath.getFileName().toString();
            int totalChunks = (int) Math.max(1L, (totalSize + Frame.CHUNK_SIZE - 1) / Frame.CHUNK_SIZE);
            String transferId = "TR-" + UUID.randomUUID().toString().substring(0, 8);
            short flags = (short) ((scope == Frame.SCOPE_GROUP ? Frame.FLAG_SCOPE_GROUP : 0)
                    | (isImage ? Frame.FLAG_MEDIA_IMAGE : 0));

            // 单遍边读边算 SHA-256，立即发送 TRANSFER_INIT 并展示 0% 进度，大文件无需预扫描卡顿
            Payloads.TransferInit init = new Payloads.TransferInit(
                    scope, targetId, username, transferId, isImage, fileName, totalSize, totalChunks, "");
            enqueue(new Frame(PacketType.TRANSFER_INIT, flags, nextSeq(), init.toBytes()));
            if (listener != null) {
                listener.onTransferProgress(new TransferProgress(
                        transferId, scope, targetId, username, fileName, isImage, true, 0L, totalSize, 0.0));
            }

            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            long startNs = System.nanoTime();
            long lastNotifyNs = startNs;
            long sent = 0;
            int chunkIdx = 0;
            byte[] buf = new byte[Frame.CHUNK_SIZE];

            try (InputStream fis = new BufferedInputStream(Files.newInputStream(filePath), 64 * 1024)) {
                int read;
                while (connected.get() && (read = fis.read(buf)) > 0) {
                    byte[] slice = (read == buf.length) ? buf.clone() : java.util.Arrays.copyOf(buf, read);
                    digest.update(slice);
                    Payloads.TransferChunk chunk = new Payloads.TransferChunk(
                            scope, targetId, username, transferId, chunkIdx++, slice);
                    // 发送队列背压，防止大文件撑爆堆内存
                    while (connected.get() && sendQueue.size() > 64) {
                        Thread.sleep(5);
                    }
                    enqueue(new Frame(PacketType.TRANSFER_CHUNK, flags, nextSeq(), chunk.toBytes()));
                    sent += read;

                    if (maxBytesPerSec > 0) {
                        double expectedSec = sent / (double) maxBytesPerSec;
                        double elapsedSec = (System.nanoTime() - startNs) / 1e9;
                        if (expectedSec > elapsedSec) {
                            long sleepMs = (long) ((expectedSec - elapsedSec) * 1000.0);
                            if (sleepMs > 0) {
                                Thread.sleep(Math.min(sleepMs, 100));
                            }
                        }
                    }

                    long nowNs = System.nanoTime();
                    if (listener != null && (nowNs - lastNotifyNs >= UI_PROGRESS_INTERVAL_NS || sent >= totalSize)) {
                        lastNotifyNs = nowNs;
                        double elapsed = Math.max(0.001, (nowNs - startNs) / 1e9);
                        listener.onTransferProgress(new TransferProgress(
                                transferId, scope, targetId, username, fileName, isImage, true,
                                sent, totalSize, sent / elapsed));
                    }
                }
            }

            if (!connected.get()) {
                return;
            }
            String sha256 = Payloads.bytesToHex(digest.digest());
            Payloads.TransferComplete complete = new Payloads.TransferComplete(
                    scope, targetId, username, transferId, sha256);
            enqueue(new Frame(PacketType.TRANSFER_COMPLETE, flags, nextSeq(), complete.toBytes()));
            if (listener != null) {
                listener.onTransferCompleted(new TransferCompleted(
                        transferId, scope, targetId, username, fileName, isImage, true,
                        totalSize, filePath, true, sha256));
            }
        } catch (Exception e) {
            if (listener != null) {
                listener.onSystemNotice("ERROR", "发送文件失败: " + e.getMessage());
            }
        }
    }

    public void disconnectGracefully() {
        if (connected.get()) {
            enqueue(new Frame(PacketType.LOGOUT_REQ, (short) 0, nextSeq(), new byte[0]));
            try {
                Thread.sleep(80);
            } catch (InterruptedException ignored) {
            }
        }
        closeInternal("主动断开连接");
    }

    public void closeAbruptlyForTest() {
        closeInternal("强制关闭连接");
    }

    private void sendHeartbeatIfActive() {
        if (!connected.get() || heartbeatPaused.get()) {
            return;
        }
        enqueue(new Frame(PacketType.HEARTBEAT_PING, (short) 0, nextSeq(),
                new Payloads.Heartbeat(System.currentTimeMillis()).toBytes()));
    }

    private void enqueue(Frame frame) {
        if (connected.get()) {
            sendQueue.offer(frame.withEnqueueOrder(enqueueCounter.incrementAndGet()));
        }
    }

    private void writerLoop() {
        try {
            while (connected.get()) {
                Frame f = sendQueue.poll(300, TimeUnit.MILLISECONDS);
                if (f == null) {
                    continue;
                }
                ProtocolCodec.writeFrame(out, f);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (IOException e) {
            closeInternal("写通道异常: " + e.getMessage());
        }
    }

    private void readerLoop() {
        try {
            while (connected.get()) {
                Frame frame = ProtocolCodec.readFrame(in);
                handleIncomingFrame(frame);
            }
        } catch (IOException e) {
            closeInternal("与服务端连接已断开（" + e.getMessage() + "）");
        }
    }

    private void handleIncomingFrame(Frame frame) throws IOException {
        switch (frame.getType()) {
            case USER_LIST_SYNC -> {
                Payloads.UserListSync sync = Payloads.UserListSync.fromBytes(frame.getPayload());
                if (listener != null) {
                    listener.onUserListUpdated(sync.users());
                }
            }
            case GROUP_SYNC -> {
                Payloads.GroupInfo group = Payloads.GroupInfo.fromBytes(frame.getPayload());
                if (listener != null) {
                    listener.onGroupSynced(group);
                }
            }
            case CHAT_TEXT -> {
                Payloads.ChatText msg = Payloads.ChatText.fromBytes(frame.getPayload());
                if (listener != null) {
                    listener.onChatTextReceived(msg);
                }
            }
            case HEARTBEAT_PONG -> {
                Payloads.Heartbeat pong = Payloads.Heartbeat.fromBytes(frame.getPayload());
                long rtt = Math.max(0L, System.currentTimeMillis() - pong.timestampMs());
                if (listener != null) {
                    listener.onHeartbeatRtt(rtt);
                }
            }
            case TRANSFER_INIT -> handleIncomingInit(Payloads.TransferInit.fromBytes(frame.getPayload()));
            case TRANSFER_CHUNK -> handleIncomingChunk(Payloads.TransferChunk.fromBytes(frame.getPayload()));
            case TRANSFER_COMPLETE -> handleIncomingComplete(Payloads.TransferComplete.fromBytes(frame.getPayload()));
            case SYSTEM_NOTICE -> {
                Payloads.SystemNotice notice = Payloads.SystemNotice.fromBytes(frame.getPayload());
                if (listener != null) {
                    listener.onSystemNotice(notice.level(), notice.message());
                }
            }
            default -> {
            }
        }
    }

    private void handleIncomingInit(Payloads.TransferInit init) {
        try {
            Path userDir = downloadRoot.resolve(sanitize(username));
            Files.createDirectories(userDir);
            String cleanName = sanitize(init.fileName());
            Path outFile = userDir.resolve(cleanName);
            if (Files.exists(outFile)) {
                outFile = userDir.resolve(init.transferId() + "_" + cleanName);
            }
            IncomingTransfer state = new IncomingTransfer(init, outFile);
            incomingTransfers.put(init.transferId(), state);
            if (listener != null) {
                listener.onTransferProgress(new TransferProgress(
                        init.transferId(), init.scope(), init.targetId(), init.sender(),
                        init.fileName(), init.isImage(), false, 0L, init.totalSize(), 0.0));
            }
        } catch (Exception e) {
            if (listener != null) {
                listener.onSystemNotice("ERROR", "无法创建接收文件: " + e.getMessage());
            }
        }
    }

    private void handleIncomingChunk(Payloads.TransferChunk chunk) {
        IncomingTransfer state = incomingTransfers.get(chunk.transferId());
        if (state == null) {
            return;
        }
        try {
            state.out.write(chunk.data());
            state.digest.update(chunk.data());
            state.receivedBytes += chunk.data().length;
            long nowNs = System.nanoTime();
            if (listener != null && (nowNs - state.lastProgressNotifyNs >= UI_PROGRESS_INTERVAL_NS
                    || state.receivedBytes >= state.init.totalSize())) {
                state.lastProgressNotifyNs = nowNs;
                double elapsed = Math.max(0.001, (nowNs - state.startNs) / 1e9);
                listener.onTransferProgress(new TransferProgress(
                        state.init.transferId(), state.init.scope(), state.init.targetId(),
                        state.init.sender(), state.init.fileName(), state.init.isImage(), false,
                        state.receivedBytes, state.init.totalSize(), state.receivedBytes / elapsed));
            }
        } catch (IOException e) {
            if (listener != null) {
                listener.onSystemNotice("ERROR", "写入文件分片失败: " + e.getMessage());
            }
        }
    }

    private void handleIncomingComplete(Payloads.TransferComplete complete) {
        IncomingTransfer state = incomingTransfers.remove(complete.transferId());
        if (state == null) {
            return;
        }
        try {
            state.out.flush();
            state.out.close();
            String actualHash = Payloads.bytesToHex(state.digest.digest());
            boolean verified = actualHash.equalsIgnoreCase(complete.sha256());
            enqueue(new Frame(PacketType.TRANSFER_ACK, (short) 0, nextSeq(),
                    new Payloads.TransferAck(complete.transferId(), verified,
                            state.init.fileName() + " (" + Payloads.formatSize(state.receivedBytes) + ")").toBytes()));
            if (listener != null) {
                listener.onTransferCompleted(new TransferCompleted(
                        state.init.transferId(), state.init.scope(), state.init.targetId(),
                        state.init.sender(), state.init.fileName(), state.init.isImage(), false,
                        state.init.totalSize(), state.outputPath, verified, actualHash));
            }
        } catch (IOException e) {
            if (listener != null) {
                listener.onSystemNotice("ERROR", "完成文件接收失败: " + e.getMessage());
            }
        }
    }

    private void closeInternal(String reason) {
        if (!connected.compareAndSet(true, false)) {
            return;
        }
        if (heartbeatScheduler != null) {
            heartbeatScheduler.shutdownNow();
        }
        if (transferExecutor != null) {
            transferExecutor.shutdownNow();
        }
        if (writerThread != null) {
            writerThread.interrupt();
        }
        for (IncomingTransfer t : incomingTransfers.values()) {
            try {
                t.out.close();
            } catch (IOException ignored) {
            }
        }
        incomingTransfers.clear();
        try {
            if (socket != null) {
                socket.close();
            }
        } catch (IOException ignored) {
        }
        if (listener != null) {
            listener.onDisconnected(reason);
        }
    }

    private int nextSeq() {
        return seqGenerator.incrementAndGet();
    }

    private static String sanitize(String name) {
        return name.replaceAll("[\\\\/:*?\"<>|]", "_");
    }
}
