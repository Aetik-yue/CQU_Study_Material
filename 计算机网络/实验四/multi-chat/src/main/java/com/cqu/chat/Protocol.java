package com.cqu.chat;

import java.io.*;
import java.util.ArrayList;
import java.util.List;

/** 长度前缀应用协议：控制报文、群聊会话与 64 KiB 文件分块共用同一 TCP 连接。 */
public final class Protocol {
    public static final int JOIN = 1, WELCOME = 2, PRESENCE = 3, ERROR = 4,
            TEXT = 5, FILE_HEADER = 6, FILE_CHUNK = 7, FILE_END = 8, LEAVE = 9,
            DELIVER_TEXT = 10, DELIVER_FILE_HEADER = 11, DELIVER_FILE_CHUNK = 12, DELIVER_FILE_END = 13,
            GROUP_CREATE = 14, GROUP_INFO = 15, GROUP_TEXT = 16, DELIVER_GROUP_TEXT = 17,
            GROUP_FILE_HEADER = 18, DELIVER_GROUP_FILE_HEADER = 19;
    public static final int CHUNK_SIZE = 64 * 1024;
    public static final long MAX_FILE_SIZE = 100L * 1024 * 1024;
    private static final int MAX_FRAME = 1024 * 1024;

    private Protocol() { }

    public static void write(DataOutputStream out, int type, PacketWriter body) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream fields = new DataOutputStream(bytes);
        body.write(fields);
        fields.flush();
        if (bytes.size() > MAX_FRAME) throw new IOException("报文超过 1 MiB");
        out.writeInt(bytes.size() + 1);
        out.writeByte(type);
        bytes.writeTo(out);
        out.flush();
    }

    public static Frame read(DataInputStream in) throws IOException {
        int length = in.readInt();
        if (length < 1 || length > MAX_FRAME) throw new IOException("非法帧长度: " + length);
        int type = in.readUnsignedByte();
        byte[] payload = new byte[length - 1];
        in.readFully(payload);
        return new Frame(type, new DataInputStream(new ByteArrayInputStream(payload)));
    }

    public static String text(DataInputStream in) throws IOException {
        String value = in.readUTF();
        if (value.length() > 10000) throw new IOException("文本字段过长");
        return value;
    }

    public static void text(DataOutputStream out, String value) throws IOException {
        if (value == null || value.length() > 10000) throw new IOException("文本字段非法");
        out.writeUTF(value);
    }

    public static void bytes(DataOutputStream out, byte[] value) throws IOException {
        if (value.length > CHUNK_SIZE) throw new IOException("分块超过 64 KiB");
        out.writeInt(value.length);
        out.write(value);
    }

    public static byte[] bytes(DataInputStream in) throws IOException {
        int length = in.readInt();
        if (length < 0 || length > CHUNK_SIZE) throw new IOException("分块长度非法");
        byte[] value = new byte[length];
        in.readFully(value);
        return value;
    }

    public static void targets(DataOutputStream out, List<Integer> ids) throws IOException {
        if (ids == null || ids.isEmpty() || ids.size() > 49) throw new IOException("接收者数量必须为 1~49");
        out.writeInt(ids.size());
        for (int id : ids) out.writeInt(id);
    }

    public static List<Integer> targets(DataInputStream in) throws IOException {
        int count = in.readInt();
        if (count < 1 || count > 49) throw new IOException("接收者数量非法");
        List<Integer> ids = new ArrayList<>();
        for (int i = 0; i < count; i++) ids.add(in.readInt());
        return ids;
    }

    @FunctionalInterface
    public interface PacketWriter { void write(DataOutputStream out) throws IOException; }

    public static final class Frame {
        private final int type;
        private final DataInputStream fields;

        public Frame(int type, DataInputStream fields) {
            this.type = type;
            this.fields = fields;
        }

        public int type() { return type; }
        public DataInputStream fields() { return fields; }
    }
}
