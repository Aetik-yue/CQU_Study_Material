package com.cqu.whiteboard;

import java.awt.Color;
import java.io.*;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;

/** 不依赖 GUI 的三客户端集成测试，全部断言通过才退出 0。 */
public class IntegrationTest {
    private static int assertions;
    static class Client implements AutoCloseable {
        final Socket socket;
        final DataOutputStream out;
        final DataInputStream in;
        Client(int port, String name) throws IOException {
            socket = new Socket("127.0.0.1", port); socket.setSoTimeout(2000);
            out = new DataOutputStream(new BufferedOutputStream(socket.getOutputStream()));
            in = new DataInputStream(new BufferedInputStream(socket.getInputStream()));
            Protocol.write(out, Protocol.JOIN, p -> Protocol.writeText(p, name));
        }
        Protocol.Frame read() throws IOException { return Protocol.read(in); }
        void send(int type, Protocol.PacketWriter body) throws IOException { Protocol.write(out, type, body); }
        @Override public void close() throws IOException { socket.close(); }
    }
    record Member(String name, int id) { }

    static void check(boolean ok, String label) {
        assertions++;
        if (!ok) throw new AssertionError(label);
        System.out.println("PASS " + label);
    }

    static Protocol.Frame welcome(Client c, String label) throws IOException {
        Protocol.Frame f;
        do { f = c.read(); } while (f.type() == Protocol.PRESENCE || f.type() == Protocol.STATE);
        check(f.type() == Protocol.WELCOME, label);
        return f;
    }

    static List<Member> members(Client c) throws IOException {
        Protocol.Frame f;
        do { f = c.read(); } while (f.type() == Protocol.STATE || f.type() == Protocol.DRAW || f.type() == Protocol.CLEAR);
        check(f.type() == Protocol.PRESENCE, "收到在线列表报文");
        return membersFrom(f);
    }

    static List<Member> membersFrom(Protocol.Frame f) throws IOException {
        int count = f.fields().readInt(); List<Member> result = new ArrayList<>();
        for (int i = 0; i < count; i++) { int id = f.fields().readInt(); result.add(new Member(Protocol.readText(f.fields()), id)); }
        return result;
    }

    static List<Member> membersUntil(Client c, int expected, String label) throws IOException {
        long deadline = System.nanoTime() + 3_000_000_000L;
        do {
            List<Member> list = members(c);
            if (list.size() == expected) { check(true, label); return list; }
        } while (System.nanoTime() < deadline);
        check(false, label + "（超时）");
        return List.of();
    }

    static DrawOp nextDraw(Client c, int sender) throws IOException {
        Protocol.Frame f = c.read(); check(f.type() == Protocol.DRAW, "收到 DRAW 广播");
        check(f.fields().readInt() == sender, "广播包含正确发送者 ID");
        return Protocol.readOp(f.fields());
    }

    public static void main(String[] args) throws Exception {
        int port = args.length > 0 ? Integer.parseInt(args[0]) : 18888;
        WhiteboardServer server = new WhiteboardServer(port); server.start();
        try (Client alice = new Client(port, "Alice")) {
            Protocol.Frame welcomeA = welcome(alice, "Alice 收到 WELCOME");
            int aid = welcomeA.fields().readInt(); check(!welcomeA.fields().readBoolean(), "初始状态为未共享");
            Protocol.readText(welcomeA.fields()); check(welcomeA.fields().readInt() == 0, "初始快照为空");
            membersUntil(alice, 1, "Alice 独自在线");
            try (Client bob = new Client(port, "Bob")) {
                Protocol.Frame welcomeB = welcome(bob, "Bob 收到 WELCOME");
                welcomeB.fields().readInt(); welcomeB.fields().readBoolean(); Protocol.readText(welcomeB.fields()); welcomeB.fields().readInt();
                membersUntil(alice, 2, "Alice 看到 Bob 上线");
                membersUntil(bob, 2, "Bob 看到在线列表");
                try (Client carol = new Client(port, "Carol")) {
                    Protocol.Frame welcomeC = welcome(carol, "Carol 收到 WELCOME");
                    welcomeC.fields().readInt(); welcomeC.fields().readBoolean(); Protocol.readText(welcomeC.fields()); welcomeC.fields().readInt();
                    membersUntil(alice, 3, "Alice 看到 Carol 上线");
                    membersUntil(bob, 3, "Bob 看到 Carol 上线");

            alice.send(Protocol.SHARE, p -> {});
            for (Client c : List.of(alice, bob, carol)) {
                Protocol.Frame state = c.read(); boolean value;
                while (true) {
                    if (state.type() == Protocol.STATE) {
                        value = state.fields().readBoolean(); Protocol.readText(state.fields());
                        if (value) break;
                    }
                    state = c.read();
                }
                check(true, "共享状态广播到达 " + c.socket.getLocalPort());
                check(value, "共享状态为 true");
            }

            DrawOp line = DrawOp.line(10, 10, 120, 90, Color.BLUE, 2.5f);
            alice.send(Protocol.DRAW, p -> Protocol.writeOp(p, line));
            DrawOp receivedB = nextDraw(bob, aid), receivedC = nextDraw(carol, aid);
            check(receivedB.equals(line), "Bob 完整还原直线参数"); check(receivedC.equals(line), "Carol 完整还原直线参数");
            DrawOp text = DrawOp.text(30, 140, "实验四共享白板", Color.RED, 20);
            alice.send(Protocol.DRAW, p -> Protocol.writeOp(p, text));
            check(nextDraw(bob, aid).equals(text), "中文文字广播无乱码");

            try (Client late = new Client(port, "Late")) {
                Protocol.Frame lateWelcome = welcome(late, "迟到成员收到 WELCOME");
                lateWelcome.fields().readInt(); check(lateWelcome.fields().readBoolean(), "迟到成员知道当前正在共享");
                Protocol.readText(lateWelcome.fields());
                int snapshot = lateWelcome.fields().readInt(); check(snapshot == 2, "迟到成员收到两条历史绘图");
                check(Protocol.readOp(lateWelcome.fields()).equals(line), "快照第 1 条正确");
                check(Protocol.readOp(lateWelcome.fields()).equals(text), "快照第 2 条正确");
                membersUntil(late, 4, "迟到成员看到完整在线列表");
                membersUntil(alice, 4, "原成员看到迟到成员上线");
                late.send(Protocol.CANCEL, p -> {});
            }
            for (Client c : List.of(alice, bob, carol)) {
                Protocol.Frame f = c.read(); boolean value;
                while (true) {
                    if (f.type() == Protocol.STATE) {
                        value = f.fields().readBoolean(); Protocol.readText(f.fields());
                        if (!value) break;
                    } else if (f.type() == Protocol.PRESENCE) membersFrom(f);
                    f = c.read();
                }
                check(true, "取消共享状态广播到达 " + c.socket.getLocalPort());
                check(!value, "共享状态为 false");
            }
            membersUntil(alice, 3, "迟到成员离开后在线数恢复为 3");
            membersUntil(bob, 3, "Bob 的在线列表同步移除");

            try (Client newcomer = new Client(port, "New")) {
                Protocol.Frame f = welcome(newcomer, "新成员收到 WELCOME"); f.fields().readInt();
                check(!f.fields().readBoolean(), "新成员看到共享已取消"); Protocol.readText(f.fields());
                check(f.fields().readInt() == 0, "取消共享后历史清空，新成员看到空白板");
                membersUntil(newcomer, 4, "新成员在线列表正确");
                newcomer.send(Protocol.DRAW, p -> Protocol.writeOp(p, line));
                boolean rejected = false;
                try {
                    while (true) {
                        Protocol.Frame fail = newcomer.read();
                        if (fail.type() == Protocol.ERROR) { rejected = true; break; }
                    }
                } catch (EOFException expected) { rejected = true; }
                check(rejected, "未共享时 DRAW 被拒绝并关闭连接");
            }
            }
            }
            System.out.println("RESULT ALL GREEN assertions=" + assertions);
        } finally {
            server.stop();
        }
    }
}
