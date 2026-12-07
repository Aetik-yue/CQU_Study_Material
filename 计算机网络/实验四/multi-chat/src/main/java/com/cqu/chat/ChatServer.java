package com.cqu.chat;

import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

/** 单房间服务器：维护在线成员、群聊会话，并按显式目标 ID 路由私聊/群聊与文件分块。 */
public class ChatServer {
    private final int port;
    private final AtomicInteger ids = new AtomicInteger();
    private final AtomicInteger groupSeq = new AtomicInteger();
    private final Map<Integer, ClientHandler> clients = new ConcurrentHashMap<>();
    private final Map<String, Transfer> transfers = new ConcurrentHashMap<>();
    private final Map<String, Group> groups = new ConcurrentHashMap<>();
    private final Object writeLock = new Object();
    private volatile boolean running;
    private ServerSocket serverSocket;
    private final List<String> logs = Collections.synchronizedList(new ArrayList<>());

    public ChatServer(int port) { this.port = port; }
    public boolean isRunning() { return running; }
    public List<String> getLogs() { return logs; }

    public void start() throws IOException {
        if (running) return;
        serverSocket = new ServerSocket();
        serverSocket.setReuseAddress(true);
        serverSocket.bind(new InetSocketAddress("0.0.0.0", port));
        running = true;
        Thread thread = new Thread(this::acceptLoop, "chat-acceptor");
        thread.setDaemon(true); thread.start();
        log("服务器启动，监听 0.0.0.0:" + port);
    }

    private void acceptLoop() {
        while (running) {
            try {
                Socket socket = serverSocket.accept();
                socket.setTcpNoDelay(true);
                new ClientHandler(socket, ids.incrementAndGet()).start();
            } catch (IOException e) {
                if (running) log("accept 异常: " + e.getMessage());
            }
        }
    }

    private void log(String message) {
        String line = java.time.LocalTime.now().withNano(0) + " " + message;
        logs.add(line); System.out.println(line);
    }

    private void broadcastPresence() throws IOException {
        synchronized (writeLock) {
            for (ClientHandler client : clients.values()) {
                try {
                    Protocol.write(client.out, Protocol.PRESENCE, out -> {
                        out.writeInt(clients.size());
                        for (ClientHandler c : clients.values()) {
                            out.writeInt(c.id); Protocol.text(out, c.name);
                        }
                    });
                } catch (IOException e) { closeClient(client); }
            }
        }
    }

    private void sendGroupInfo(Group group) {
        List<Integer> onlineMembers = new ArrayList<>();
        for (int memberId : group.members) {
            if (clients.containsKey(memberId)) onlineMembers.add(memberId);
        }
        synchronized (writeLock) {
            for (int recipientId : onlineMembers) {
                ClientHandler target = clients.get(recipientId);
                if (target == null) continue;
                try {
                    Protocol.write(target.out, Protocol.GROUP_INFO, out -> {
                        Protocol.text(out, group.id);
                        Protocol.text(out, group.name);
                        out.writeInt(onlineMembers.size());
                        for (int mid : onlineMembers) {
                            ClientHandler member = clients.get(mid);
                            out.writeInt(mid);
                            Protocol.text(out, member != null ? member.name : ("成员#" + mid));
                        }
                    });
                } catch (IOException e) { closeClient(target); }
            }
        }
    }

    private void route(int type, List<Integer> targetIds, PacketBody body) throws IOException {
        synchronized (writeLock) {
            for (int id : targetIds) {
                ClientHandler target = clients.get(id);
                if (target == null) continue;
                try { Protocol.write(target.out, type, body::write); }
                catch (IOException e) { closeClient(target); }
            }
        }
    }

    private void requireTargets(List<Integer> ids) throws IOException {
        if (ids.isEmpty() || ids.size() > 49) throw new IOException("接收者数量非法");
        for (int id : ids) if (!clients.containsKey(id)) throw new IOException("目标用户已离线: " + id);
    }

    private void validateFileHeader(String kind, long size, int chunks, String sha) throws IOException {
        if (!kind.equals("FILE") && !kind.equals("IMAGE")) throw new IOException("文件类型非法");
        if (size < 0 || size > Protocol.MAX_FILE_SIZE) throw new IOException("文件大小超限");
        if (chunks != (int) ((size + Protocol.CHUNK_SIZE - 1) / Protocol.CHUNK_SIZE)) throw new IOException("分块数不匹配");
        if (!sha.matches("[0-9a-fA-F]{64}")) throw new IOException("SHA-256 非法");
        if (transfers.size() >= 200) throw new IOException("并发传输过多");
    }

    private List<Integer> otherOnlineGroupMembers(Group group, int senderId) throws IOException {
        if (group == null || !group.members.contains(senderId)) throw new IOException("群聊不存在或无权发送");
        List<Integer> targets = new ArrayList<>();
        for (int mid : group.members) {
            if (mid != senderId && clients.containsKey(mid)) targets.add(mid);
        }
        return targets;
    }

    private void closeClient(ClientHandler client) {
        if (clients.remove(client.id) != null) {
            transfers.entrySet().removeIf(e -> e.getValue().senderId == client.id);
            log(client.displayName() + " 离开，当前在线 " + clients.size());
            try { broadcastPresence(); } catch (IOException ignored) { }
            for (Group group : new ArrayList<>(groups.values())) {
                if (group.members.remove(Integer.valueOf(client.id))) {
                    if (group.members.isEmpty()) groups.remove(group.id);
                    else sendGroupInfo(group);
                }
            }
        }
        try { client.socket.close(); } catch (IOException ignored) { }
    }

    public void stop() {
        running = false;
        try { if (serverSocket != null) serverSocket.close(); } catch (IOException ignored) { }
        for (ClientHandler client : new ArrayList<>(clients.values())) closeClient(client);
        groups.clear();
        log("服务器停止");
    }

    @FunctionalInterface
    interface PacketBody { void write(DataOutputStream out) throws IOException; }

    private static final class Transfer {
        final int senderId;
        final List<Integer> targets;
        final String kind;
        final String filename;
        final long size;
        final int chunks;
        final String sha256;

        Transfer(int senderId, List<Integer> targets, String kind, String filename,
                 long size, int chunks, String sha256) {
            this.senderId = senderId;
            this.targets = targets;
            this.kind = kind;
            this.filename = filename;
            this.size = size;
            this.chunks = chunks;
            this.sha256 = sha256;
        }
    }

    private static final class Group {
        final String id;
        final String name;
        final List<Integer> members = new CopyOnWriteArrayList<>();

        Group(String id, String name, Collection<Integer> initialMembers) {
            this.id = id;
            this.name = name;
            this.members.addAll(initialMembers);
        }
    }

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
        void start() { thread = new Thread(this, "chat-client-" + id); thread.start(); }

        @Override public void run() {
            try {
                Protocol.Frame hello = Protocol.read(in);
                if (hello.type() != Protocol.JOIN) throw new IOException("首个报文必须为 JOIN");
                String requested = Protocol.text(hello.fields()).trim();
                if (requested.isEmpty() || requested.length() > 24) throw new IOException("昵称长度应为 1~24");
                if (clients.size() >= 50) throw new IOException("房间已满");
                name = requested; clients.put(id, this);
                log(displayName() + " 加入，当前在线 " + clients.size());
                synchronized (writeLock) {
                    Protocol.write(out, Protocol.WELCOME, w -> w.writeInt(id));
                    broadcastPresence();
                }
                while (running) {
                    Protocol.Frame frame = Protocol.read(in);
                    switch (frame.type()) {
                        case Protocol.TEXT: {
                            List<Integer> targets = Protocol.targets(frame.fields());
                            String message = Protocol.text(frame.fields());
                            requireTargets(targets);
                            route(Protocol.DELIVER_TEXT, targets, out -> {
                                out.writeInt(id); Protocol.text(out, displayName()); Protocol.text(out, message);
                            });
                            log(displayName() + " -> " + targets + " 文字 " + message.length() + " 字符");
                            break;
                        }
                        case Protocol.FILE_HEADER: {
                            String transferId = Protocol.text(frame.fields());
                            List<Integer> targets = Protocol.targets(frame.fields());
                            String kind = Protocol.text(frame.fields());
                            String filename = Protocol.text(frame.fields());
                            long size = frame.fields().readLong();
                            int chunks = frame.fields().readInt();
                            String sha = Protocol.text(frame.fields());
                            requireTargets(targets);
                            validateFileHeader(kind, size, chunks, sha);
                            Transfer transfer = new Transfer(id, Collections.unmodifiableList(new ArrayList<>(targets)),
                                    kind, filename, size, chunks, sha);
                            transfers.put(transferId, transfer);
                            route(Protocol.DELIVER_FILE_HEADER, targets, out -> {
                                out.writeInt(id); Protocol.text(out, displayName()); Protocol.text(out, transferId);
                                Protocol.text(out, kind); Protocol.text(out, filename);
                                out.writeLong(size); out.writeInt(chunks); Protocol.text(out, sha);
                            });
                            log(displayName() + " -> " + targets + " " + kind + " " + filename + " " + size + " bytes");
                            break;
                        }
                        case Protocol.FILE_CHUNK: {
                            String transferId = Protocol.text(frame.fields());
                            Transfer transfer = transfers.get(transferId);
                            if (transfer == null || transfer.senderId != id) throw new IOException("传输会话不存在");
                            int seq = frame.fields().readInt();
                            byte[] data = Protocol.bytes(frame.fields());
                            if (seq < 0 || seq >= transfer.chunks) throw new IOException("分块序号非法");
                            int expected = (int) Math.min(Protocol.CHUNK_SIZE, transfer.size - (long) seq * Protocol.CHUNK_SIZE);
                            if (data.length != expected) throw new IOException("分块长度不匹配");
                            route(Protocol.DELIVER_FILE_CHUNK, transfer.targets, out -> {
                                Protocol.text(out, transferId); out.writeInt(seq); Protocol.bytes(out, data);
                            });
                            break;
                        }
                        case Protocol.FILE_END: {
                            String transferId = Protocol.text(frame.fields());
                            Transfer transfer = transfers.remove(transferId);
                            if (transfer == null || transfer.senderId != id) throw new IOException("传输会话不存在");
                            route(Protocol.DELIVER_FILE_END, transfer.targets, out -> Protocol.text(out, transferId));
                            log(displayName() + " 文件传输完成 " + transfer.filename);
                            break;
                        }
                        case Protocol.GROUP_CREATE: {
                            String rawName = Protocol.text(frame.fields()).trim();
                            List<Integer> memberIds = Protocol.targets(frame.fields());
                            requireTargets(memberIds);
                            Set<Integer> unique = new LinkedHashSet<>();
                            unique.add(id);
                            unique.addAll(memberIds);
                            String groupName = rawName;
                            if (groupName.isEmpty()) {
                                StringBuilder sb = new StringBuilder();
                                for (int mid : unique) {
                                    ClientHandler c = clients.get(mid);
                                    if (c != null) {
                                        if (sb.length() > 0) sb.append("、");
                                        sb.append(c.name);
                                    }
                                }
                                groupName = sb.length() > 24 ? sb.substring(0, 24) + "..." : sb.toString();
                            } else if (groupName.length() > 40) {
                                groupName = groupName.substring(0, 40);
                            }
                            String groupId = "G" + groupSeq.incrementAndGet();
                            Group group = new Group(groupId, groupName, unique);
                            groups.put(groupId, group);
                            sendGroupInfo(group);
                            log(displayName() + " 创建群聊 [" + groupName + "] (" + unique.size() + "人)");
                            break;
                        }
                        case Protocol.GROUP_TEXT: {
                            String groupId = Protocol.text(frame.fields());
                            String message = Protocol.text(frame.fields());
                            Group group = groups.get(groupId);
                            List<Integer> targets = otherOnlineGroupMembers(group, id);
                            if (!targets.isEmpty()) {
                                route(Protocol.DELIVER_GROUP_TEXT, targets, out -> {
                                    Protocol.text(out, groupId); out.writeInt(id);
                                    Protocol.text(out, displayName()); Protocol.text(out, message);
                                });
                            }
                            log(displayName() + " -> 群[" + group.name + "] 文字 " + message.length() + " 字符");
                            break;
                        }
                        case Protocol.GROUP_FILE_HEADER: {
                            String groupId = Protocol.text(frame.fields());
                            String transferId = Protocol.text(frame.fields());
                            String kind = Protocol.text(frame.fields());
                            String filename = Protocol.text(frame.fields());
                            long size = frame.fields().readLong();
                            int chunks = frame.fields().readInt();
                            String sha = Protocol.text(frame.fields());
                            Group group = groups.get(groupId);
                            List<Integer> targets = otherOnlineGroupMembers(group, id);
                            validateFileHeader(kind, size, chunks, sha);
                            Transfer transfer = new Transfer(id, Collections.unmodifiableList(targets),
                                    kind, filename, size, chunks, sha);
                            transfers.put(transferId, transfer);
                            if (!targets.isEmpty()) {
                                route(Protocol.DELIVER_GROUP_FILE_HEADER, targets, out -> {
                                    Protocol.text(out, groupId); out.writeInt(id);
                                    Protocol.text(out, displayName()); Protocol.text(out, transferId);
                                    Protocol.text(out, kind); Protocol.text(out, filename);
                                    out.writeLong(size); out.writeInt(chunks); Protocol.text(out, sha);
                                });
                            }
                            log(displayName() + " -> 群[" + group.name + "] " + kind + " " + filename + " " + size + " bytes");
                            break;
                        }
                        case Protocol.LEAVE:
                            return;
                        default:
                            throw new IOException("不支持的报文类型: " + frame.type());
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
