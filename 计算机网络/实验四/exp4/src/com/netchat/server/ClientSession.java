package com.netchat.server;

import com.netchat.protocol.Frame;
import com.netchat.protocol.Payloads;
import com.netchat.protocol.ProtocolCodec;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.Socket;
import java.util.concurrent.PriorityBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 单个客户端 TCP 会话封装：独立写线程 + 优先级发送队列，避免大文件分片阻塞心跳和文本消息。
 */
public final class ClientSession {
    private final Socket socket;
    private final DataInputStream in;
    private final DataOutputStream out;
    private final String remoteAddr;
    private final long loginTimeMs;
    private volatile String username;
    private volatile long lastHeartbeatMs;
    private final PriorityBlockingQueue<Frame> sendQueue = new PriorityBlockingQueue<>();
    private final AtomicLong enqueueCounter = new AtomicLong(0);
    private final AtomicBoolean closed = new AtomicBoolean(false);
    private final Thread writerThread;

    public ClientSession(Socket socket, Runnable onWriteFailure) throws IOException {
        this.socket = socket;
        this.remoteAddr = socket.getInetAddress().getHostAddress() + ":" + socket.getPort();
        this.in = new DataInputStream(new BufferedInputStream(socket.getInputStream(), 64 * 1024));
        this.out = new DataOutputStream(new BufferedOutputStream(socket.getOutputStream(), 64 * 1024));
        long now = System.currentTimeMillis();
        this.loginTimeMs = now;
        this.lastHeartbeatMs = now;
        this.writerThread = new Thread(() -> runWriterLoop(onWriteFailure), "SessionWriter-" + remoteAddr);
        this.writerThread.setDaemon(true);
        this.writerThread.start();
    }

    private void runWriterLoop(Runnable onWriteFailure) {
        try {
            while (!closed.get()) {
                Frame frame = sendQueue.poll(500, TimeUnit.MILLISECONDS);
                if (frame == null) {
                    continue;
                }
                ProtocolCodec.writeFrame(out, frame);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (IOException e) {
            if (!closed.get() && onWriteFailure != null) {
                onWriteFailure.run();
            }
        }
    }

    public boolean enqueue(Frame frame) {
        if (closed.get()) {
            return false;
        }
        // 对批量分片帧(P2)施加有界背压，避免高速上传撑爆服务端堆内存，同时 P0/P1 控制与文本帧绝不阻塞
        if (frame.getPriority() >= 2) {
            int spins = 0;
            while (!closed.get() && sendQueue.size() > 128 && spins++ < 400) {
                try {
                    Thread.sleep(5);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }
        if (closed.get()) {
            return false;
        }
        sendQueue.offer(frame.withEnqueueOrder(enqueueCounter.incrementAndGet()));
        return true;
    }

    public Frame readNextFrame() throws IOException {
        return ProtocolCodec.readFrame(in);
    }

    public void touchHeartbeat() {
        this.lastHeartbeatMs = System.currentTimeMillis();
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getRemoteAddr() {
        return remoteAddr;
    }

    public long getLoginTimeMs() {
        return loginTimeMs;
    }

    public long getLastHeartbeatMs() {
        return lastHeartbeatMs;
    }

    public boolean isClosed() {
        return closed.get();
    }

    public Payloads.OnlineUserInfo toUserInfo() {
        return new Payloads.OnlineUserInfo(username, remoteAddr, loginTimeMs, lastHeartbeatMs);
    }

    public void close() {
        if (closed.compareAndSet(false, true)) {
            writerThread.interrupt();
            try {
                socket.close();
            } catch (IOException ignored) {
            }
        }
    }
}
