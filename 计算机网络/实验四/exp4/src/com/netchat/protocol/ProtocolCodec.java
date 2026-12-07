package com.netchat.protocol;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * NCSP 协议二进制编解码器：通过固定 16 字节长度前缀帧头彻底解决 TCP 粘包与拆包问题。
 */
public final class ProtocolCodec {
    private ProtocolCodec() {
    }

    public static void writeFrame(DataOutputStream out, Frame frame) throws IOException {
        byte[] payload = frame.getPayload();
        if (payload.length > Frame.MAX_PAYLOAD_SIZE) {
            throw new IOException("Frame payload exceeds limit: " + payload.length);
        }
        out.writeShort(Frame.MAGIC);
        out.writeByte(Frame.VERSION);
        out.writeByte(frame.getType().getCode());
        out.writeShort(frame.getFlags());
        out.writeInt(frame.getSeq());
        out.writeShort(0);
        out.writeInt(payload.length);
        if (payload.length > 0) {
            out.write(payload);
        }
        out.flush();
    }

    public static Frame readFrame(DataInputStream in) throws IOException {
        byte[] header = new byte[Frame.HEADER_SIZE];
        in.readFully(header);
        DataInputStream hin = new DataInputStream(new ByteArrayInputStream(header));
        short magic = hin.readShort();
        if (magic != Frame.MAGIC) {
            throw new IOException(String.format("Invalid NCSP magic: 0x%04X", magic));
        }
        byte version = hin.readByte();
        if (version != Frame.VERSION) {
            throw new IOException("Unsupported NCSP version: " + version);
        }
        PacketType type = PacketType.fromCode(hin.readByte());
        short flags = hin.readShort();
        int seq = hin.readInt();
        hin.readShort(); // reserved
        int payloadLength = hin.readInt();
        if (payloadLength < 0 || payloadLength > Frame.MAX_PAYLOAD_SIZE) {
            throw new IOException("Illegal payload length: " + payloadLength);
        }
        byte[] payload = new byte[payloadLength];
        if (payloadLength > 0) {
            in.readFully(payload);
        }
        return new Frame(type, flags, seq, payload);
    }

    public static void writeUtf(DataOutputStream out, String value) throws IOException {
        if (value == null) {
            out.writeInt(0);
            return;
        }
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        out.writeInt(bytes.length);
        out.write(bytes);
    }

    public static String readUtf(DataInputStream in) throws IOException {
        int len = in.readInt();
        if (len < 0 || len > Frame.MAX_PAYLOAD_SIZE) {
            throw new IOException("Illegal UTF string length: " + len);
        }
        if (len == 0) {
            return "";
        }
        byte[] bytes = new byte[len];
        in.readFully(bytes);
        return new String(bytes, StandardCharsets.UTF_8);
    }

    @FunctionalInterface
    public interface PayloadWriter {
        void write(DataOutputStream out) throws IOException;
    }

    public static byte[] encode(PayloadWriter writer) {
        try {
            ByteArrayOutputStream baos = new ByteArrayOutputStream(256);
            DataOutputStream dos = new DataOutputStream(baos);
            writer.write(dos);
            dos.flush();
            return baos.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("Failed to encode payload", e);
        }
    }

    public static DataInputStream decodeStream(byte[] payload) {
        return new DataInputStream(new ByteArrayInputStream(payload));
    }
}
