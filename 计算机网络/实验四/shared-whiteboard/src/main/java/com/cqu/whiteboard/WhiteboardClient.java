package com.cqu.whiteboard;

import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.io.*;
import java.net.Socket;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/** Swing 客户端：所有网络报文在读取线程处理，GUI 更新统一切回 EDT。 */
public class WhiteboardClient extends JFrame {
    private final String defaultHost;
    private final DefaultListModel<String> onlineModel = new DefaultListModel<>();
    private final List<DrawOp> operations = new CopyOnWriteArrayList<>();
    private final BoardPanel board = new BoardPanel();
    private final JLabel status = new JLabel("未连接");
    private final JLabel shareStatus = new JLabel("共享未开始");
    private final JToggleButton line = new JToggleButton("直线"), rect = new JToggleButton("矩形"), oval = new JToggleButton("椭圆"),
            textTool = new JToggleButton("文字");
    private final JButton colorButton = new JButton("颜色");
    private final JButton share = new JButton("发起共享"), cancel = new JButton("取消共享"), clear = new JButton("清空画板");
    private final JTextField hostField, nameField;
    private final JButton connect = new JButton("连接");
    private volatile Socket socket;
    private volatile DataOutputStream out;
    private volatile boolean connected, sharing;
    private volatile String initiator = "";
    private Color color = Color.BLACK;
    private int tool = DrawOp.LINE;

    public WhiteboardClient(String host, String name) {
        super("共享白板系统 — " + name + " — 计算机网络实验四");
        this.defaultHost = host;
        setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        setSize(1180, 760);
        setLocationRelativeTo(null);
        addWindowListener(new WindowAdapter() {
            @Override public void windowClosing(WindowEvent e) { disconnect(); dispose(); System.exit(0); }
        });
        JPanel north = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 6));
        north.add(new JLabel("服务器：")); hostField = new JField(host, 16); north.add(hostField);
        north.add(new JLabel("昵称：")); nameField = new JField(name, 10); north.add(nameField);
        north.add(connect);
        JToolBar tools = new JToolBar(); tools.setFloatable(false);
        ButtonGroup group = new ButtonGroup(); group.add(line); group.add(rect); group.add(oval); group.add(textTool); line.setSelected(true);
        tools.add(line); tools.add(rect); tools.add(oval); tools.add(textTool); tools.addSeparator(); tools.add(colorButton);
        tools.addSeparator(); tools.add(share); tools.add(cancel); tools.add(clear);
        JPanel top = new JPanel(new BorderLayout()); top.add(north, BorderLayout.NORTH); top.add(tools, BorderLayout.CENTER);
        add(top, BorderLayout.NORTH);
        JPanel center = new JPanel(new BorderLayout());
        board.setBackground(Color.WHITE); board.setBorder(BorderFactory.createLineBorder(new Color(180, 190, 200)));
        center.add(board, BorderLayout.CENTER);
        JPanel east = new JPanel(new BorderLayout()); east.setPreferredSize(new Dimension(190, 0));
        east.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        JLabel onlineTitle = new JLabel("在线成员（" + "）"); east.add(onlineTitle, BorderLayout.NORTH);
        JList<String> onlineList = new JList<>(onlineModel);
        east.add(new JScrollPane(onlineList), BorderLayout.CENTER);
        onlineModel.addListDataListener(new javax.swing.event.ListDataListener() {
            public void intervalAdded(javax.swing.event.ListDataEvent e) { refresh(); }
            public void intervalRemoved(javax.swing.event.ListDataEvent e) { refresh(); }
            public void contentsChanged(javax.swing.event.ListDataEvent e) { refresh(); }
            void refresh() { onlineTitle.setText("在线成员（" + onlineModel.size() + "）"); }
        });
        center.add(east, BorderLayout.EAST); add(center, BorderLayout.CENTER);
        JPanel south = new JPanel(new BorderLayout()); south.setBorder(BorderFactory.createEmptyBorder(5, 10, 5, 10));
        south.add(status, BorderLayout.WEST); south.add(shareStatus, BorderLayout.EAST); add(south, BorderLayout.SOUTH);
        connect.addActionListener(e -> { if (connected) disconnect(); else connect(); });
        line.addActionListener(e -> setTool(DrawOp.LINE)); rect.addActionListener(e -> setTool(DrawOp.RECT)); oval.addActionListener(e -> setTool(DrawOp.OVAL)); textTool.addActionListener(e -> setTool(DrawOp.TEXT));
        colorButton.addActionListener(e -> { Color selected = JColorChooser.showDialog(this, "选择画笔颜色", color); if (selected != null) color = selected; });
        share.addActionListener(e -> sendSimple(Protocol.SHARE)); cancel.addActionListener(e -> sendSimple(Protocol.CANCEL)); clear.addActionListener(e -> sendSimple(Protocol.CLEAR));
        updateControls();
    }

    private static class JField extends JTextField {
        JField(String text, int cols) { super(text, cols); putClientProperty("JComponent.roundRect", true); }
    }

    private void setTool(int value) { tool = value; line.setSelected(value == DrawOp.LINE); rect.setSelected(value == DrawOp.RECT); oval.setSelected(value == DrawOp.OVAL); textTool.setSelected(value == DrawOp.TEXT); }
    private void updateControls() {
        boolean ready = connected && sharing;
        line.setEnabled(ready); rect.setEnabled(ready); oval.setEnabled(ready); textTool.setEnabled(ready); colorButton.setEnabled(ready); clear.setEnabled(ready);
        share.setEnabled(connected && !sharing); cancel.setEnabled(connected && sharing);
        connect.setText(connected ? "断开" : "连接");
        shareStatus.setText(sharing ? "共享中 · 发起人 " + initiator : "共享未开始");
    }

    private void connect() {
        String host = hostField.getText().trim(), name = nameField.getText().trim();
        if (name.isEmpty()) { JOptionPane.showMessageDialog(this, "请输入昵称"); return; }
        connect.setEnabled(false);
        new Thread(() -> {
            try {
                Socket s = new Socket(host, WhiteboardServerMain.DEFAULT_PORT);
                s.setTcpNoDelay(true);
                DataOutputStream writer = new DataOutputStream(new BufferedOutputStream(s.getOutputStream()));
                Protocol.write(writer, Protocol.JOIN, p -> Protocol.writeText(p, name));
                socket = s; out = writer; connected = true;
                onEdt(() -> { status.setText("已连接 " + s.getRemoteSocketAddress()); updateControls(); });
                new Thread(() -> {
                    try { readLoop(s, new DataInputStream(new BufferedInputStream(s.getInputStream()))); }
                    catch (IOException ex) { onEdt(() -> status.setText("连接读取失败：" + ex.getMessage())); }
                }, "client-reader").start();
            } catch (Exception ex) {
                onEdt(() -> { status.setText("连接失败：" + ex.getMessage()); connect.setEnabled(true); });
            }
        }, "client-connector").start();
    }

    void disconnect() {
        if (out != null) sendSimple(Protocol.LEAVE);
        connected = false; sharing = false;
        try { if (socket != null) socket.close(); } catch (IOException ignored) { }
        out = null; socket = null;
        onEdt(() -> { status.setText("未连接"); operations.clear(); onlineModel.clear(); board.repaint(); updateControls(); });
    }

    private void sendSimple(int type) {
        DataOutputStream writer = out;
        if (writer == null) return;
        new Thread(() -> {
            try { synchronized (writer) { Protocol.write(writer, type, p -> { }); } }
            catch (IOException e) { onEdt(() -> status.setText("发送失败：" + e.getMessage())); }
        }).start();
    }

    private void sendDraw(DrawOp op) {
        DataOutputStream writer = out;
        if (writer == null) return;
        new Thread(() -> {
            try { synchronized (writer) { Protocol.write(writer, Protocol.DRAW, p -> Protocol.writeOp(p, op)); } }
            catch (IOException e) { onEdt(() -> status.setText("发送失败：" + e.getMessage())); }
        }).start();
    }

    private void readLoop(Socket s, DataInputStream in) {
        try {
            while (connected) {
                Protocol.Frame f = Protocol.read(in);
                switch (f.type()) {
                    case Protocol.WELCOME -> {
                        f.fields().readInt(); sharing = f.fields().readBoolean(); initiator = Protocol.readText(f.fields());
                        int count = f.fields().readInt(); if (count < 0 || count > 10000) throw new IOException("快照条数非法");
                        for (int i = 0; i < count; i++) operations.add(Protocol.readOp(f.fields()));
                    }
                    case Protocol.PRESENCE -> {
                        int count = f.fields().readInt(); if (count < 0 || count > 50) throw new IOException("在线人数非法");
                        List<String> names = new java.util.ArrayList<>();
                        for (int i = 0; i < count; i++) { f.fields().readInt(); names.add(Protocol.readText(f.fields())); }
                        onEdt(() -> { onlineModel.clear(); names.forEach(onlineModel::addElement); });
                    }
                    case Protocol.STATE -> {
                        sharing = f.fields().readBoolean(); initiator = Protocol.readText(f.fields());
                        if (!sharing) operations.clear();
                    }
                    case Protocol.DRAW -> { f.fields().readInt(); DrawOp op = Protocol.readOp(f.fields()); operations.add(op); }
                    case Protocol.CLEAR -> { f.fields().readInt(); operations.clear(); }
                    case Protocol.ERROR -> {
                        String message = Protocol.readText(f.fields());
                        onEdt(() -> JOptionPane.showMessageDialog(this, message));
                    }
                    default -> throw new IOException("未知服务器报文");
                }
                onEdt(() -> { board.repaint(); updateControls(); });
            }
        } catch (Exception e) {
            if (connected) onEdt(() -> { status.setText("连接已断开：" + e.getMessage()); connected = false; sharing = false; out = null; socket = null; updateControls(); });
        }
    }

    private static void onEdt(Runnable r) { SwingUtilities.invokeLater(r); }

    private final class BoardPanel extends JPanel {
        private Point start, current;
        private String pendingText;
        private Point textAt;
        BoardPanel() {
            setCursor(Cursor.getPredefinedCursor(Cursor.CROSSHAIR_CURSOR));
            MouseAdapter adapter = new MouseAdapter() {
                @Override public void mousePressed(MouseEvent e) {
                    if (!connected || !sharing) { status.setText("请先连接并等待共享开始"); return; }
                    start = e.getPoint(); current = start;
                    if (tool == DrawOp.TEXT) {
                        String input = JOptionPane.showInputDialog(WhiteboardClient.this, "输入要同步的文字：", "文字标注", JOptionPane.PLAIN_MESSAGE);
                        if (input != null && !input.isBlank()) {
                            pendingText = input; textAt = start;
                            sendDraw(DrawOp.text(start.x, start.y - 18, input, color, 20));
                        }
                        start = null;
                    }
                }
                @Override public void mouseDragged(MouseEvent e) { current = e.getPoint(); repaint(); }
                @Override public void mouseReleased(MouseEvent e) {
                    if (start != null && tool != DrawOp.TEXT) {
                        double distance = start.distance(e.getPoint());
                        if (distance >= 2) sendDraw(DrawOp.shape(tool, start.x, start.y, e.getX(), e.getY(), color, 2.5f));
                    }
                    start = null; current = null; repaint();
                }
            };
            addMouseListener(adapter); addMouseMotionListener(adapter);
        }
        @Override protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g;
            operations.forEach(op -> op.paint(g2));
            if (start != null && current != null) DrawOp.shape(tool, start.x, start.y, current.x, current.y, color, 2.5f).paint(g2);
        }
    }

    public static void main(String[] args) {
        String host = args.length > 0 ? args[0] : "127.0.0.1", name = args.length > 1 ? args[1] : "成员";
        SwingUtilities.invokeLater(() -> new WhiteboardClient(host, name).setVisible(true));
    }
}
