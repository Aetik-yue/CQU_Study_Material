package com.cqu.whiteboard;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/** 单房间服务器：广播绘图、在线列表和共享状态，并向新成员发送快照。 */
public class WhiteboardServer {
    private final int port;
    private final AtomicInteger ids = new AtomicInteger();
    private final Map<Integer, ClientHandler> clients = new ConcurrentHashMap<>();
    private final List<DrawOp> history = Collections.synchronizedList(new ArrayList<>());
    private final Object broadcastLock = new Object();
    private volatile boolean running;
    private volatile boolean shared;
    private volatile String initiator = "";
    private ServerSocket serverSocket;
    private final List<String> logLines = Collections.synchronizedList(new ArrayList<>());

    public WhiteboardServer(int port) { this.port = port; }
    public boolean isRunning() { return running; }
    public List<String> getLogLines() { return logLines; }

    public void start() throws IOException {
        if (running) return;
        serverSocket = new ServerSocket();
        serverSocket.setReuseAddress(true);
        serverSocket.bind(new InetSocketAddress("0.0.0.0", port));
        running = true;
        Thread acceptor = new Thread(this::acceptLoop, "whiteboard-acceptor");
        acceptor.setDaemon(true);
        acceptor.start();
        log("服务器启动，监听 0.0.0.0:" + port);
    }

    private void acceptLoop() {
        while (running) {
            try {
                Socket socket = serverSocket.accept();
                socket.setTcpNoDelay(true);
                ClientHandler handler = new ClientHandler(socket, ids.incrementAndGet());
                handler.start();
            } catch (IOException e) {
                if (running) log(" accept 异常: " + e.getMessage());
            }
        }
    }

    private void accept(ClientHandler handler, String name) throws IOException {
        if (clients.size() >= 50) throw new IOException("房间已满（最多 50 人）");
        handler.name = name;
        clients.put(handler.id, handler);
        log(handler.displayName() + " 加入，当前在线 " + clients.size());
    }

    private void broadcast(int type, PacketBody body) throws IOException {
        synchronized (broadcastLock) {
            for (ClientHandler client : clients.values()) {
                try {
                    Protocol.write(client.out, type, body::write);
                } catch (IOException e) {
                    closeClient(client);
                }
            }
        }
    }

    private void broadcastPresence() throws IOException {
        broadcast(Protocol.PRESENCE, out -> {
            out.writeInt(clients.size());
            for (ClientHandler c : clients.values()) {
                out.writeInt(c.id);
                Protocol.writeText(out, c.name);
            }
        });
    }

    private void broadcastState() throws IOException {
        broadcast(Protocol.STATE, out -> {
            out.writeBoolean(shared);
            Protocol.writeText(out, initiator);
        });
    }

    private void log(String text) {
        String line = java.time.LocalTime.now().withNano(0) + " " + text;
        logLines.add(line);
        System.out.println(line);
    }

    private void closeClient(ClientHandler client) {
        if (clients.remove(client.id) != null) {
            log(client.displayName() + " 离开，当前在线 " + clients.size());
            try { broadcastPresence(); } catch (IOException ignored) { }
        }
        try { client.socket.close(); } catch (IOException ignored) { }
    }

    public void stop() {
        running = false;
        try { if (serverSocket != null) serverSocket.close(); } catch (IOException ignored) { }
        for (ClientHandler client : List.copyOf(clients.values())) closeClient(client);
        log("服务器停止");
    }

    @FunctionalInterface
    interface PacketBody { void write(DataOutputStream out) throws IOException; }

    private final class ClientHandler implements Runnable {
        final Socket socket;
        final int id;
        final DataInputStream in;
        final DataOutputStream out;
        volatile String name = "匿名";
        Thread thread;

        ClientHandler(Socket socket, int id) throws IOException {
            this.socket = socket; this.id = id;
            in = new DataInputStream(new BufferedInputStream(socket.getInputStream()));
            out = new DataOutputStream(new BufferedOutputStream(socket.getOutputStream()));
        }

        String displayName() { return name + "#" + id; }
        void start() { thread = new Thread(this, "client-" + id); thread.start(); }

        @Override public void run() {
            try {
                Protocol.Frame hello = Protocol.read(in);
                if (hello.type() != Protocol.JOIN) throw new IOException("首个报文必须为 JOIN");
                String requested = Protocol.readText(hello.fields()).trim();
                if (requested.isEmpty() || requested.length() > 24) throw new IOException("昵称长度应为 1~24");
                accept(this, requested);
                synchronized (broadcastLock) {
                    Protocol.write(out, Protocol.WELCOME, w -> {
                        w.writeInt(id); w.writeBoolean(shared); Protocol.writeText(w, initiator);
                        w.writeInt(history.size());
                        for (DrawOp op : history) Protocol.writeOp(w, op);
                    });
                    broadcastPresence();
                    broadcastState();
                }
                while (running) {
                    Protocol.Frame frame = Protocol.read(in);
                    switch (frame.type()) {
                        case Protocol.DRAW -> {
                            DrawOp op = Protocol.readOp(frame.fields());
                            synchronized (broadcastLock) {
                                if (!shared) throw new IOException("当前未开始共享");
                                history.add(op);
                                broadcast(Protocol.DRAW, p -> {
                                    p.writeInt(id); Protocol.writeOp(p, op);
                                });
                            }
                        }
                        case Protocol.CLEAR -> {
                            synchronized (broadcastLock) {
                                if (!shared) throw new IOException("当前未开始共享");
                                history.clear();
                                broadcast(Protocol.CLEAR, p -> p.writeInt(id));
                            }
                        }
                        case Protocol.SHARE, Protocol.CANCEL -> {
                            synchronized (broadcastLock) {
                                if (frame.type() == Protocol.SHARE) {
                                    if (shared) throw new IOException("共享已由其他成员发起");
                                    shared = true;
                                    initiator = displayName();
                                    log(initiator + " 发起共享");
                                } else {
                                    if (!shared) throw new IOException("当前没有进行中的共享");
                                    log(initiator + " 的共享被 " + displayName() + " 取消");
                                    shared = false;
                                    initiator = "";
                                    history.clear();
                                }
                                broadcastState();
                            }
                        }
                        case Protocol.LEAVE -> { return; }
                        default -> throw new IOException("不支持的报文类型: " + frame.type());
                    }
                }
            } catch (Exception e) {
                if (running && !(e instanceof EOFException)) log(displayName() + " 异常: " + e.getMessage());
            } finally {
                closeClient(this);
            }
        }
    }
}
