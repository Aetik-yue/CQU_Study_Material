package com.netchat.protocol;

public enum PacketType {
    LOGIN_REQ((byte) 0x01, 0),
    LOGIN_RESP((byte) 0x02, 0),
    LOGOUT_REQ((byte) 0x03, 0),
    USER_LIST_SYNC((byte) 0x04, 1),
    HEARTBEAT_PING((byte) 0x05, 0),
    HEARTBEAT_PONG((byte) 0x06, 0),

    GROUP_CREATE_REQ((byte) 0x10, 1),
    GROUP_SYNC((byte) 0x11, 1),
    GROUP_LEAVE_REQ((byte) 0x12, 1),

    CHAT_TEXT((byte) 0x20, 1),
    TRANSFER_INIT((byte) 0x21, 2),
    TRANSFER_CHUNK((byte) 0x22, 2),
    TRANSFER_COMPLETE((byte) 0x23, 2),
    TRANSFER_ACK((byte) 0x24, 1),

    SYSTEM_NOTICE((byte) 0x30, 1);

    private final byte code;
    private final int defaultPriority;

    PacketType(byte code, int defaultPriority) {
        this.code = code;
        this.defaultPriority = defaultPriority;
    }

    public byte getCode() {
        return code;
    }

    public int getDefaultPriority() {
        return defaultPriority;
    }

    public static PacketType fromCode(byte code) {
        for (PacketType type : values()) {
            if (type.code == code) {
                return type;
            }
        }
        throw new IllegalArgumentException(String.format("Unknown PacketType code: 0x%02X", code));
    }
}
