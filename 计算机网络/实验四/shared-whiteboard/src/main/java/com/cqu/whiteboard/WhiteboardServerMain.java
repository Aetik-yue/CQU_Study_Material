package com.cqu.whiteboard;

import javax.swing.*;
import java.awt.*;
import java.util.List;

/** 服务端控制台：可启动/停止，并实时显示连接与转发日志。 */
public class WhiteboardServerMain {
    public static final int DEFAULT_PORT = 8888;
    private final WhiteboardServer server = new WhiteboardServer(DEFAULT_PORT);
    private final DefaultListModel<String> model = new DefaultListModel<>();
    private final JTextArea log = new JTextArea();

    private void startGui() {
        JFrame frame = new JFrame("共享白板服务器 — 实验四");
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        frame.setSize(760, 480); frame.setLocationRelativeTo(null);
        JButton toggle = new JButton("启动服务器");
        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT));
        top.add(new JLabel("监听端口：" + DEFAULT_PORT + "（TCP）")); top.add(toggle);
        log.setEditable(false); log.setFont(new Font("Consolas", Font.PLAIN, 13));
        frame.add(top, BorderLayout.NORTH); frame.add(new JScrollPane(log), BorderLayout.CENTER);
        toggle.addActionListener(e -> {
            if (server.isRunning()) { server.stop(); toggle.setText("启动服务器"); }
            else {
                try { server.start(); toggle.setText("停止服务器"); }
                catch (Exception ex) { JOptionPane.showMessageDialog(frame, ex.getMessage()); }
            }
        });
        new Timer(300, e -> {
            List<String> lines = server.getLogLines();
            while (model.size() < lines.size()) { model.addElement(lines.get(model.size())); log.append(model.get(model.size() - 1) + "\n"); }
            log.setCaretPosition(log.getDocument().getLength());
        }).start();
        frame.setVisible(true);
    }

    public static void main(String[] args) throws Exception {
        if (args.length > 0 && args[0].equals("--headless")) {
            WhiteboardServer server = new WhiteboardServer(args.length > 1 ? Integer.parseInt(args[1]) : DEFAULT_PORT);
            server.start();
            Runtime.getRuntime().addShutdownHook(new Thread(server::stop));
            Thread.currentThread().join();
        } else {
            SwingUtilities.invokeLater(new WhiteboardServerMain()::startGui);
        }
    }
}
