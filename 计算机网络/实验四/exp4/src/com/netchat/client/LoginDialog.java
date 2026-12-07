package com.netchat.client;

import com.netchat.server.ChatServer;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.border.EmptyBorder;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;

public final class LoginDialog extends JDialog {
    private final JTextField hostField = new JTextField("127.0.0.1", 18);
    private final JTextField portField = new JTextField(String.valueOf(ChatServer.DEFAULT_PORT), 18);
    private final JTextField userField = new JTextField("User1", 18);

    private boolean accepted = false;

    public LoginDialog(JFrame owner) {
        super(owner, "NetChat 客户端登录", true);
        setSize(400, 310);
        setResizable(false);
        setLocationRelativeTo(owner);
        getContentPane().setBackground(Color.WHITE);
        setLayout(new BorderLayout());

        JPanel banner = new JPanel(new BorderLayout(0, 4));
        banner.setBackground(UiTheme.HEADER_DARK);
        banner.setBorder(new EmptyBorder(16, 20, 16, 20));
        JLabel title = new JLabel("NetChat 多人聊天系统");
        title.setFont(UiTheme.FONT_TITLE);
        title.setForeground(Color.WHITE);
        JLabel sub = new JLabel("基于 Java TCP Socket 与 NCSP v1.0 应用层协议");
        sub.setFont(UiTheme.FONT_SMALL);
        sub.setForeground(new Color(0xCB, 0xD5, 0xE1));
        banner.add(title, BorderLayout.NORTH);
        banner.add(sub, BorderLayout.SOUTH);
        add(banner, BorderLayout.NORTH);

        JPanel form = new JPanel(new GridBagLayout());
        form.setBackground(Color.WHITE);
        form.setBorder(new EmptyBorder(16, 24, 12, 24));
        GridBagConstraints gc = new GridBagConstraints();
        gc.insets = new Insets(6, 4, 6, 4);
        gc.fill = GridBagConstraints.HORIZONTAL;

        addRow(form, gc, 0, "服务器地址:", hostField);
        addRow(form, gc, 1, "服务器端口:", portField);
        addRow(form, gc, 2, "用户昵称:", userField);
        add(form, BorderLayout.CENTER);

        JPanel bottom = new JPanel(new BorderLayout());
        bottom.setBackground(UiTheme.BG_SIDEBAR);
        bottom.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, UiTheme.BORDER),
                new EmptyBorder(10, 24, 10, 24)));
        JButton loginBtn = UiTheme.primaryButton("连接并登录");
        loginBtn.addActionListener(e -> onConfirm());
        getRootPane().setDefaultButton(loginBtn);
        bottom.add(loginBtn, BorderLayout.EAST);
        add(bottom, BorderLayout.SOUTH);
    }

    private void addRow(JPanel form, GridBagConstraints gc, int row, String label, JTextField field) {
        gc.gridx = 0;
        gc.gridy = row;
        gc.weightx = 0.0;
        JLabel l = new JLabel(label);
        l.setFont(UiTheme.FONT_BOLD);
        l.setForeground(UiTheme.TEXT_PRIMARY);
        form.add(l, gc);

        gc.gridx = 1;
        gc.weightx = 1.0;
        field.setFont(UiTheme.FONT_BODY);
        field.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(UiTheme.BORDER),
                new EmptyBorder(6, 8, 6, 8)));
        form.add(field, gc);
    }

    private void onConfirm() {
        String host = hostField.getText().trim();
        String user = userField.getText().trim();
        if (host.isEmpty() || user.isEmpty()) {
            JOptionPane.showMessageDialog(this, "请完整填写服务器地址和用户昵称", "提示", JOptionPane.WARNING_MESSAGE);
            return;
        }
        try {
            int p = Integer.parseInt(portField.getText().trim());
            if (p <= 0 || p > 65535) {
                throw new NumberFormatException();
            }
        } catch (NumberFormatException ex) {
            JOptionPane.showMessageDialog(this, "端口号必须为 1~65535 的整数", "提示", JOptionPane.WARNING_MESSAGE);
            return;
        }
        accepted = true;
        dispose();
    }

    public boolean isAccepted() {
        return accepted;
    }

    public String getHost() {
        return hostField.getText().trim();
    }

    public int getPort() {
        return Integer.parseInt(portField.getText().trim());
    }

    public String getUsername() {
        return userField.getText().trim();
    }
}
