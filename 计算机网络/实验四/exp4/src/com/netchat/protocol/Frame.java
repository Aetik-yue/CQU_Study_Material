package com.netchat.protocol;

/**
 * NCSP (NetChat Socket Protocol) v1.0 固定帧头 + 变长载荷帧对象。
 * 帧头总长 16 字节（大端序）：
 * [0..1]   magic (2B)        = 0x4E43 ("NC")
 * [2]      version (1B)      = 0x01
 * [3]      type (1B)         = PacketType code
 * [4..5]   flags (2B)        = bit0: scope(0=私聊,1=群聊), bit1: media(0=文件,1=图片)
 * [6..9]   seq (4B)          = 帧序列号
 * [10..11] reserved (2B)     = 保留字段 (0x0000)
 * [12..15] payloadLength(4B) = 载荷长度（字节）
 */
public final class Frame implements Comparable<Frame> {
    public static final short MAGIC = 0x4E43; // "NC"
    public static final byte VERSION = 0x01;
    public static final int HEADER_SIZE = 16;
    public static final int MAX_PAYLOAD_SIZE = 1024 * 1024; // 1 MB
    public static final int CHUNK_SIZE = 32 * 1024;         // 32 KB

    public static final byte SCOPE_PRIVATE = 0;
    public static final byte SCOPE_GROUP = 1;

    public static final short FLAG_SCOPE_GROUP = 0x0001;
    public static final short FLAG_MEDIA_IMAGE = 0x0002;

    private final PacketType type;
    private final short flags;
    private final int seq;
    private final byte[] payload;
    private final int priority;
    private final long enqueueOrder;

    public Frame(PacketType type, short flags, int seq, byte[] payload) {
        this(type, flags, seq, payload, type.getDefaultPriority(), 0L);
    }

    public Frame(PacketType type, short flags, int seq, byte[] payload, int priority, long enqueueOrder) {
        this.type = type;
        this.flags = flags;
        this.seq = seq;
        this.payload = payload == null ? new byte[0] : payload;
        this.priority = priority;
        this.enqueueOrder = enqueueOrder;
    }

    public Frame withEnqueueOrder(long order) {
        return new Frame(type, flags, seq, payload, priority, order);
    }

    public PacketType getType() {
        return type;
    }

    public short getFlags() {
        return flags;
    }

    public int getSeq() {
        return seq;
    }

    public byte[] getPayload() {
        return payload;
    }

    public int getPriority() {
        return priority;
    }

    public int totalBytes() {
        return HEADER_SIZE + payload.length;
    }

    @Override
    public int compareTo(Frame other) {
        int cmp = Integer.compare(this.priority, other.priority);
        if (cmp != 0) {
            return cmp;
        }
        return Long.compare(this.enqueueOrder, other.enqueueOrder);
    }
}
