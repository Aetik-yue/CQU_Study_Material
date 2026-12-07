package com.netchat.protocol;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.List;

/**
 * 所有 NCSP 应用层消息载荷数据结构与二进制序列化实现。
 */
public final class Payloads {
    private Payloads() {
    }

    public record LoginReq(String username) {
        public byte[] toBytes() {
            return ProtocolCodec.encode(out -> ProtocolCodec.writeUtf(out, username));
        }

        public static LoginReq fromBytes(byte[] data) throws IOException {
            DataInputStream in = ProtocolCodec.decodeStream(data);
            return new LoginReq(ProtocolCodec.readUtf(in));
        }
    }

    public record LoginResp(boolean success, String message, String username) {
        public byte[] toBytes() {
            return ProtocolCodec.encode(out -> {
                out.writeBoolean(success);
                ProtocolCodec.writeUtf(out, message);
                ProtocolCodec.writeUtf(out, username);
            });
        }

        public static LoginResp fromBytes(byte[] data) throws IOException {
            DataInputStream in = ProtocolCodec.decodeStream(data);
            return new LoginResp(in.readBoolean(), ProtocolCodec.readUtf(in), ProtocolCodec.readUtf(in));
        }
    }

    public record OnlineUserInfo(String username, String remoteAddr, long loginTimeMs, long lastHeartbeatMs) {
    }

    public record UserListSync(List<OnlineUserInfo> users) {
        public byte[] toBytes() {
            return ProtocolCodec.encode(out -> {
                out.writeInt(users.size());
                for (OnlineUserInfo u : users) {
                    ProtocolCodec.writeUtf(out, u.username());
                    ProtocolCodec.writeUtf(out, u.remoteAddr());
                    out.writeLong(u.loginTimeMs());
                    out.writeLong(u.lastHeartbeatMs());
                }
            });
        }

        public static UserListSync fromBytes(byte[] data) throws IOException {
            DataInputStream in = ProtocolCodec.decodeStream(data);
            int count = in.readInt();
            List<OnlineUserInfo> list = new ArrayList<>(Math.max(0, count));
            for (int i = 0; i < count; i++) {
                list.add(new OnlineUserInfo(
                        ProtocolCodec.readUtf(in),
                        ProtocolCodec.readUtf(in),
                        in.readLong(),
                        in.readLong()
                ));
            }
            return new UserListSync(list);
        }
    }

    public record Heartbeat(long timestampMs) {
        public byte[] toBytes() {
            return ProtocolCodec.encode(out -> out.writeLong(timestampMs));
        }

        public static Heartbeat fromBytes(byte[] data) throws IOException {
            return new Heartbeat(ProtocolCodec.decodeStream(data).readLong());
        }
    }

    public record GroupCreateReq(String groupName, List<String> members) {
        public byte[] toBytes() {
            return ProtocolCodec.encode(out -> {
                ProtocolCodec.writeUtf(out, groupName);
                out.writeInt(members.size());
                for (String m : members) {
                    ProtocolCodec.writeUtf(out, m);
                }
            });
        }

        public static GroupCreateReq fromBytes(byte[] data) throws IOException {
            DataInputStream in = ProtocolCodec.decodeStream(data);
            String name = ProtocolCodec.readUtf(in);
            int count = in.readInt();
            List<String> list = new ArrayList<>(Math.max(0, count));
            for (int i = 0; i < count; i++) {
                list.add(ProtocolCodec.readUtf(in));
            }
            return new GroupCreateReq(name, list);
        }
    }

    public record GroupInfo(String groupId, String groupName, String creator, List<String> members, long createdAtMs) {
        public byte[] toBytes() {
            return ProtocolCodec.encode(out -> {
                ProtocolCodec.writeUtf(out, groupId);
                ProtocolCodec.writeUtf(out, groupName);
                ProtocolCodec.writeUtf(out, creator);
                out.writeInt(members.size());
                for (String m : members) {
                    ProtocolCodec.writeUtf(out, m);
                }
                out.writeLong(createdAtMs);
            });
        }

        public static GroupInfo fromBytes(byte[] data) throws IOException {
            DataInputStream in = ProtocolCodec.decodeStream(data);
            String id = ProtocolCodec.readUtf(in);
            String name = ProtocolCodec.readUtf(in);
            String creator = ProtocolCodec.readUtf(in);
            int count = in.readInt();
            List<String> members = new ArrayList<>(Math.max(0, count));
            for (int i = 0; i < count; i++) {
                members.add(ProtocolCodec.readUtf(in));
            }
            long created = in.readLong();
            return new GroupInfo(id, name, creator, members, created);
        }
    }

    public record ChatText(byte scope, String targetId, String sender, String msgId, long timestampMs, String content) {
        public byte[] toBytes() {
            return ProtocolCodec.encode(out -> {
                out.writeByte(scope);
                ProtocolCodec.writeUtf(out, targetId);
                ProtocolCodec.writeUtf(out, sender);
                ProtocolCodec.writeUtf(out, msgId);
                out.writeLong(timestampMs);
                ProtocolCodec.writeUtf(out, content);
            });
        }

        public static ChatText fromBytes(byte[] data) throws IOException {
            DataInputStream in = ProtocolCodec.decodeStream(data);
            return new ChatText(
                    in.readByte(),
                    ProtocolCodec.readUtf(in),
                    ProtocolCodec.readUtf(in),
                    ProtocolCodec.readUtf(in),
                    in.readLong(),
                    ProtocolCodec.readUtf(in)
            );
        }
    }

    public record TransferInit(
            byte scope,
            String targetId,
            String sender,
            String transferId,
            boolean isImage,
            String fileName,
            long totalSize,
            int totalChunks,
            String sha256
    ) {
        public byte[] toBytes() {
            return ProtocolCodec.encode(out -> {
                out.writeByte(scope);
                ProtocolCodec.writeUtf(out, targetId);
                ProtocolCodec.writeUtf(out, sender);
                ProtocolCodec.writeUtf(out, transferId);
                out.writeBoolean(isImage);
                ProtocolCodec.writeUtf(out, fileName);
                out.writeLong(totalSize);
                out.writeInt(totalChunks);
                ProtocolCodec.writeUtf(out, sha256);
            });
        }

        public static TransferInit fromBytes(byte[] data) throws IOException {
            DataInputStream in = ProtocolCodec.decodeStream(data);
            return new TransferInit(
                    in.readByte(),
                    ProtocolCodec.readUtf(in),
                    ProtocolCodec.readUtf(in),
                    ProtocolCodec.readUtf(in),
                    in.readBoolean(),
                    ProtocolCodec.readUtf(in),
                    in.readLong(),
                    in.readInt(),
                    ProtocolCodec.readUtf(in)
            );
        }
    }

    public record TransferChunk(
            byte scope,
            String targetId,
            String sender,
            String transferId,
            int chunkIndex,
            byte[] data
    ) {
        public byte[] toBytes() {
            return ProtocolCodec.encode(out -> {
                out.writeByte(scope);
                ProtocolCodec.writeUtf(out, targetId);
                ProtocolCodec.writeUtf(out, sender);
                ProtocolCodec.writeUtf(out, transferId);
                out.writeInt(chunkIndex);
                out.writeInt(data.length);
                out.write(data);
            });
        }

        public static TransferChunk fromBytes(byte[] payload) throws IOException {
            DataInputStream in = ProtocolCodec.decodeStream(payload);
            byte scope = in.readByte();
            String targetId = ProtocolCodec.readUtf(in);
            String sender = ProtocolCodec.readUtf(in);
            String transferId = ProtocolCodec.readUtf(in);
            int chunkIndex = in.readInt();
            int len = in.readInt();
            if (len < 0 || len > Frame.MAX_PAYLOAD_SIZE) {
                throw new IOException("Illegal chunk length: " + len);
            }
            byte[] bytes = new byte[len];
            in.readFully(bytes);
            return new TransferChunk(scope, targetId, sender, transferId, chunkIndex, bytes);
        }
    }

    public record TransferComplete(
            byte scope,
            String targetId,
            String sender,
            String transferId,
            String sha256
    ) {
        public byte[] toBytes() {
            return ProtocolCodec.encode(out -> {
                out.writeByte(scope);
                ProtocolCodec.writeUtf(out, targetId);
                ProtocolCodec.writeUtf(out, sender);
                ProtocolCodec.writeUtf(out, transferId);
                ProtocolCodec.writeUtf(out, sha256);
            });
        }

        public static TransferComplete fromBytes(byte[] payload) throws IOException {
            DataInputStream in = ProtocolCodec.decodeStream(payload);
            return new TransferComplete(
                    in.readByte(),
                    ProtocolCodec.readUtf(in),
                    ProtocolCodec.readUtf(in),
                    ProtocolCodec.readUtf(in),
                    ProtocolCodec.readUtf(in)
            );
        }
    }

    public record TransferAck(String transferId, boolean verified, String message) {
        public byte[] toBytes() {
            return ProtocolCodec.encode(out -> {
                ProtocolCodec.writeUtf(out, transferId);
                out.writeBoolean(verified);
                ProtocolCodec.writeUtf(out, message);
            });
        }

        public static TransferAck fromBytes(byte[] payload) throws IOException {
            DataInputStream in = ProtocolCodec.decodeStream(payload);
            return new TransferAck(ProtocolCodec.readUtf(in), in.readBoolean(), ProtocolCodec.readUtf(in));
        }
    }

    public record SystemNotice(String level, String message) {
        public byte[] toBytes() {
            return ProtocolCodec.encode(out -> {
                ProtocolCodec.writeUtf(out, level);
                ProtocolCodec.writeUtf(out, message);
            });
        }

        public static SystemNotice fromBytes(byte[] payload) throws IOException {
            DataInputStream in = ProtocolCodec.decodeStream(payload);
            return new SystemNotice(ProtocolCodec.readUtf(in), ProtocolCodec.readUtf(in));
        }
    }

    public static String sha256Hex(Path file) throws IOException {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] buf = new byte[64 * 1024];
            try (InputStream in = Files.newInputStream(file)) {
                int n;
                while ((n = in.read(buf)) > 0) {
                    md.update(buf, 0, n);
                }
            }
            return bytesToHex(md.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    public static String bytesToHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }

    public static String formatSize(long bytes) {
        if (bytes < 1024) {
            return bytes + " B";
        }
        if (bytes < 1024 * 1024) {
            return String.format("%.1f KB", bytes / 1024.0);
        }
        if (bytes < 1024L * 1024 * 1024) {
            return String.format("%.2f MB", bytes / (1024.0 * 1024.0));
        }
        return String.format("%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0));
    }
}
