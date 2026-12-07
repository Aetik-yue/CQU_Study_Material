package com.netchat;

import com.netchat.client.ChatClientCore;
import com.netchat.client.ChatClientFrame;
import com.netchat.client.LoginDialog;
import com.netchat.client.UiTheme;
import com.netchat.protocol.Payloads;

import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import java.nio.file.Path;

public final class ClientMain {
    public static void main(String[] args) {
        UiTheme.installLookAndFeel();
        SwingUtilities.invokeLater(() -> {
            while (true) {
                LoginDialog dlg = new LoginDialog(null);
                dlg.setVisible(true);
                if (!dlg.isAccepted()) {
                    return;
                }
                ChatClientCore core = new ChatClientCore(Path.of("downloads"));
                try {
                    Payloads.LoginResp resp = core.connect(dlg.getHost(), dlg.getPort(), dlg.getUsername(), false);
                    if (!resp.success()) {
                        JOptionPane.showMessageDialog(null, resp.message(), "登录失败", JOptionPane.WARNING_MESSAGE);
                        continue;
                    }
                    ChatClientFrame frame = new ChatClientFrame(core);
                    core.setListener(frame);
                    core.startLoops();
                    frame.setVisible(true);
                    return;
                } catch (Exception ex) {
                    JOptionPane.showMessageDialog(null,
                            "连接服务器失败：" + ex.getMessage(), "网络错误", JOptionPane.ERROR_MESSAGE);
                }
            }
        });
    }
}
