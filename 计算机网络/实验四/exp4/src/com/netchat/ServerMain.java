package com.netchat;

import com.netchat.client.UiTheme;
import com.netchat.server.ChatServer;
import com.netchat.server.ServerFrame;

import javax.swing.SwingUtilities;

public final class ServerMain {
    public static void main(String[] args) {
        int port = ChatServer.DEFAULT_PORT;
        if (args.length > 0) {
            port = Integer.parseInt(args[0]);
        }
        final int listenPort = port;
        UiTheme.installLookAndFeel();
        SwingUtilities.invokeLater(() -> {
            ServerFrame frame = new ServerFrame();
            frame.setVisible(true);
            try {
                frame.startServerProgrammatically(listenPort, ChatServer.DEFAULT_HEARTBEAT_TIMEOUT_MS);
            } catch (Exception e) {
                frame.onLog("ERROR", "自动启动监听失败: " + e.getMessage());
            }
        });
    }
}
