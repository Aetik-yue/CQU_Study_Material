package com.cqu.chat;

import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;

/** 三客户端集成测试：验证私聊隔离、显式群聊、文件分块与断线剔除。 */
public class IntegrationChatTest {
    private static int assertions;
    static class Client implements AutoCloseable {
        final Socket socket; final DataOutputStream out; final DataInputStream in; final int id;
        Client(int port, String name) throws IOException {
            socket = new Socket("127.0.0.1", port); socket.setSoTimeout(1500);
            out = new DataOutputStream(new BufferedOutputStream(socket.getOutputStream()));
            in = new DataInputStream(new BufferedInputStream(socket.getInputStream()));
            Protocol.write(out, Protocol.JOIN, p -> Protocol.text(p, name));
            Protocol.Frame welcome = read(Protocol.WELCOME); id = welcome.fields().readInt();
            presence(this);
        }
        Protocol.Frame read() throws IOException { return Protocol.read(in); }
        Protocol.Frame read(int type) throws IOException {
            Protocol.Frame f;
            do { f = read(); } while (f.type() == Protocol.PRESENCE);
            check(f.type() == type, "期望报文类型 " + type); return f;
        }
        void send(int type, Protocol.PacketWriter body) throws IOException { Protocol.write(out, type, body); }
        @Override public void close() throws IOException { socket.close(); }
    }
    static void check(boolean ok, String label) {
        assertions++; if (!ok) throw new AssertionError(label); System.out.println("PASS " + label);
    }
    static List<String> presence(Client c) throws IOException {
        Protocol.Frame f = c.read(); check(f.type() == Protocol.PRESENCE, "收到在线列表报文"); int count = f.fields().readInt(); List<String> names = new ArrayList<>();
        for (int i=0;i<count;i++) { f.fields().readInt(); names.add(Protocol.text(f.fields())); }
        return names;
    }
    static void expectSilence(Client c, String label) throws Exception {
        c.socket.setSoTimeout(250);
        try { c.read(); throw new AssertionError(label + "：不应收到报文"); }
        catch (SocketTimeoutException expected) { check(true, label); }
        finally { c.socket.setSoTimeout(1500); }
    }
    static String sha(byte[] data) throws Exception {
        byte[] hash = MessageDigest.getInstance("SHA-256").digest(data); StringBuilder b = new StringBuilder();
        for (byte x : hash) b.append(String.format("%02x", x)); return b.toString();
    }
    public static void main(String[] args) throws Exception {
        int port = args.length > 0 ? Integer.parseInt(args[0]) : 8899;
        Path evidence = Path.of("evidence"); Files.createDirectories(evidence);
        byte[] payload = new byte[200000]; new Random(42).nextBytes(payload);
        Files.write(evidence.resolve("test-payload.bin"), payload);
        ChatServer server = new ChatServer(port); server.start();
        try (Client alice = new Client(port, "Alice")) {
            try (Client bob = new Client(port, "Bob")) {
                check(presence(alice).size() == 2, "Alice 看到 Bob 上线");
                try (Client carol = new Client(port, "Carol")) {
                    check(presence(alice).size() == 3, "Alice 看到 Carol 上线");
                    check(presence(bob).size() == 3, "Bob 看到 Carol 上线");

            alice.send(Protocol.TEXT, p -> { Protocol.targets(p, List.of(bob.id)); Protocol.text(p, "私聊消息"); });
            Protocol.Frame privateMsg = bob.read(Protocol.DELIVER_TEXT);
            check(privateMsg.fields().readInt() == alice.id, "私聊发送者 ID 正确");
            check(Protocol.text(privateMsg.fields()).equals("Alice#"+alice.id), "私聊发送者名称正确");
            check(Protocol.text(privateMsg.fields()).equals("私聊消息"), "Bob 收到私聊文字");
            expectSilence(carol, "Carol 未收到 Alice 的私聊（非全员广播）");

            alice.send(Protocol.TEXT, p -> { Protocol.targets(p, List.of(bob.id, carol.id)); Protocol.text(p, "群聊消息"); });
            Protocol.Frame groupB = bob.read(Protocol.DELIVER_TEXT), groupC = carol.read(Protocol.DELIVER_TEXT);
            groupB.fields().readInt(); Protocol.text(groupB.fields()); groupC.fields().readInt(); Protocol.text(groupC.fields());
            check(Protocol.text(groupB.fields()).equals("群聊消息"), "Bob 收到群聊文字");
            check(Protocol.text(groupC.fields()).equals("群聊消息"), "Carol 收到群聊文字");

            String transferId = UUID.randomUUID().toString(); int chunks = (payload.length + Protocol.CHUNK_SIZE - 1) / Protocol.CHUNK_SIZE;
            String hash = sha(payload);
            alice.send(Protocol.FILE_HEADER, p -> {
                Protocol.text(p, transferId); Protocol.targets(p, List.of(bob.id)); Protocol.text(p, "FILE");
                Protocol.text(p, "test-payload.bin"); p.writeLong(payload.length); p.writeInt(chunks); Protocol.text(p, hash);
            });
            Protocol.Frame header = bob.read(Protocol.DELIVER_FILE_HEADER);
            check(header.fields().readInt() == alice.id, "文件头发送者正确");
            Protocol.text(header.fields()); check(Protocol.text(header.fields()).equals(transferId), "文件传输 ID 正确");
            check(Protocol.text(header.fields()).equals("FILE"), "文件类型正确");
            check(Protocol.text(header.fields()).equals("test-payload.bin"), "文件名正确");
            check(header.fields().readLong() == payload.length, "文件长度正确");
            check(header.fields().readInt() == chunks, "分块数正确");
            check(Protocol.text(header.fields()).equals(hash), "SHA-256 正确");
            expectSilence(carol, "Carol 未收到发给 Bob 的文件头");

            ByteArrayOutputStream received = new ByteArrayOutputStream();
            for (int seq=0; seq<chunks; seq++) {
                final int currentSeq = seq;
                alice.send(Protocol.FILE_CHUNK, p -> {
                    Protocol.text(p, transferId); p.writeInt(currentSeq);
                    int from = currentSeq * Protocol.CHUNK_SIZE, len = Math.min(Protocol.CHUNK_SIZE, payload.length-from);
                    Protocol.bytes(p, Arrays.copyOfRange(payload, from, from+len));
                });
                Protocol.Frame chunk = bob.read(Protocol.DELIVER_FILE_CHUNK);
                check(Protocol.text(chunk.fields()).equals(transferId), "分块传输 ID 正确 " + seq);
                check(chunk.fields().readInt() == seq, "分块序号正确 " + seq);
                received.write(Protocol.bytes(chunk.fields()));
            }
            alice.send(Protocol.FILE_END, p -> Protocol.text(p, transferId));
            Protocol.Frame end = bob.read(Protocol.DELIVER_FILE_END);
            check(Protocol.text(end.fields()).equals(transferId), "文件结束报文正确");
            check(Arrays.equals(received.toByteArray(), payload), "200000 字节文件分块重组逐字节一致");
            check(sha(received.toByteArray()).equals(hash), "接收文件 SHA-256 校验通过");
            Files.write(evidence.resolve("test-received.bin"), received.toByteArray());

            carol.close();
            check(presence(alice).size() == 2, "Carol 断线后 Alice 在线列表剔除");
            check(presence(bob).size() == 2, "Carol 断线后 Bob 在线列表剔除");
            }
            }
            System.out.println("RESULT ALL GREEN assertions=" + assertions);
        } finally { server.stop(); }
    }
}
