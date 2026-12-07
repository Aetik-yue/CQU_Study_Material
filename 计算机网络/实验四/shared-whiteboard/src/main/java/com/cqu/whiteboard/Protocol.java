package com.cqu.whiteboard;

import java.io.*;
import java.util.ArrayList;
import java.util.List;

/** 定长帧协议：4 字节长度 + 1 字节类型 + UTF-8 字段，避免 TCP 粘包/拆包。 */
public final class Protocol {
    public static final int JOIN = 1, WELCOME = 2, PRESENCE = 3, STATE = 4,
            DRAW = 5, CLEAR = 6, LEAVE = 7, ERROR = 8, SHARE = 9, CANCEL = 10;
    private static final int MAX_FRAME = 4 * 1024 * 1024;

    private Protocol() { }

    public static void write(DataOutputStream out, int type, PacketWriter body) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream fields = new DataOutputStream(bytes);
        body.write(fields);
        fields.flush();
        if (bytes.size() > MAX_FRAME) throw new IOException("报文超过 4 MiB");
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

    public static void writeText(DataOutputStream out, String text) throws IOException {
        if (text == null || text.length() > 1000) throw new IOException("文本字段非法");
        out.writeUTF(text);
    }

    public static String readText(DataInputStream in) throws IOException {
        String text = in.readUTF();
        if (text.length() > 1000) throw new IOException("文本字段过长");
        return text;
    }

    public static void writeOp(DataOutputStream out, DrawOp op) throws IOException {
        out.writeInt(op.kind());
        out.writeDouble(op.x1()); out.writeDouble(op.y1());
        out.writeDouble(op.x2()); out.writeDouble(op.y2());
        out.writeInt(op.color()); out.writeFloat(op.width());
        out.writeUTF(op.text() == null ? "" : op.text());
        out.writeInt(op.fontSize());
    }

    public static DrawOp readOp(DataInputStream in) throws IOException {
        int kind = in.readInt();
        if (kind < DrawOp.LINE || kind > DrawOp.TEXT) throw new IOException("非法绘图类型");
        DrawOp op = new DrawOp(kind, in.readDouble(), in.readDouble(), in.readDouble(), in.readDouble(),
                in.readInt(), in.readFloat(), readText(in), in.readInt());
        if (!Double.isFinite(op.x1()) || !Double.isFinite(op.y1()) || !Double.isFinite(op.x2())
                || !Double.isFinite(op.y2()) || !Float.isFinite(op.width()) || op.width() < 0.5f || op.width() > 30f
                || op.fontSize() < 10 || op.fontSize() > 96) throw new IOException("绘图参数非法");
        return op;
    }

    @FunctionalInterface
    public interface PacketWriter { void write(DataOutputStream out) throws IOException; }
    public record Frame(int type, DataInputStream fields) { }
}
