package com.cqu.chat;

import javax.swing.*;
import java.awt.*;
import java.util.List;

/** 服务端控制台：显示监听状态、成员加入/离开与私聊/群聊路由日志。 */
public class ChatServerMain {
    public static final int DEFAULT_PORT = 8889;
    private final ChatServer server = new ChatServer(DEFAULT_PORT);
    private final DefaultListModel<String> model = new DefaultListModel<>();
    private final JTextArea log = new JTextArea();

    private void show() {
        JFrame frame = new JFrame("多人聊天服务器 — 实验四");
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE); frame.setSize(820, 500); frame.setLocationRelativeTo(null);
        JButton toggle = new JButton("启动服务器");
        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT));
        top.add(new JLabel("监听端口：" + DEFAULT_PORT + "（TCP）")); top.add(toggle); frame.add(top, BorderLayout.NORTH);
        log.setEditable(false); log.setFont(new Font("Consolas", Font.PLAIN, 13)); frame.add(new JScrollPane(log), BorderLayout.CENTER);
        toggle.addActionListener(e -> {
            if (server.isRunning()) { server.stop(); toggle.setText("启动服务器"); }
            else try { server.start(); toggle.setText("停止服务器"); }
            catch (Exception ex) { JOptionPane.showMessageDialog(frame, ex.getMessage()); }
        });
        new Timer(300, e -> {
            List<String> lines = server.getLogs();
            while (model.size() < lines.size()) { model.addElement(lines.get(model.size())); log.append(model.get(model.size()-1) + "\n"); }
            log.setCaretPosition(log.getDocument().getLength());
        }).start();
        frame.setVisible(true);
    }

    public static void main(String[] args) throws Exception {
        if (args.length > 0 && args[0].equals("--headless")) {
            ChatServer server = new ChatServer(args.length > 1 ? Integer.parseInt(args[1]) : DEFAULT_PORT);
            server.start(); Runtime.getRuntime().addShutdownHook(new Thread(server::stop)); Thread.currentThread().join();
        } else SwingUtilities.invokeLater(new ChatServerMain()::show);
    }
}
