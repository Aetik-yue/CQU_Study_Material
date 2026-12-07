package com.netchat.server;

import com.netchat.client.UiTheme;
import com.netchat.protocol.Payloads;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.JTextPane;
import javax.swing.SwingUtilities;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import javax.swing.text.BadLocationException;
import javax.swing.text.Style;
import javax.swing.text.StyleConstants;
import javax.swing.text.StyledDocument;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.io.IOException;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * NetChat 服务端可视化监控台（Swing）。
 */
public final class ServerFrame extends JFrame implements ChatServer.ServerListener {
    private static final DateTimeFormatter HMS_FMT = DateTimeFormatter.ofPattern("HH:mm:ss");

    private final JTextField portField = new JTextField(String.valueOf(ChatServer.DEFAULT_PORT), 6);
    private final JTextField timeoutField = new JTextField("9", 3);
    private final JButton toggleButton = UiTheme.primaryButton("启动服务端");
    private final JLabel statusBadge = new JLabel("● 未启动");

    private final JLabel onlineCountLabel = new JLabel("0");
    private final JLabel groupCountLabel = new JLabel("0");
    private final JLabel packetCountLabel = new JLabel("0");
    private final JLabel trafficLabel = new JLabel("0 B");

    private final DefaultTableModel userTableModel;
    private final DefaultTableModel groupTableModel;
    private final JTextPane logPane = new JTextPane();

    private ChatServer server;

    public ServerFrame() {
        super("NetChat 服务端控制台");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(1080, 700);
        setMinimumSize(new Dimension(920, 580));
        setLocationRelativeTo(null);
        getContentPane().setBackground(UiTheme.BG_CANVAS);
        setLayout(new BorderLayout(0, 0));

        // 顶部栏
        JPanel topBar = new JPanel(new BorderLayout(12, 0));
        topBar.setBackground(UiTheme.HEADER_DARK);
        topBar.setBorder(new EmptyBorder(12, 18, 12, 18));

        JPanel brandPanel = new JPanel();
        brandPanel.setOpaque(false);
        brandPanel.setLayout(new BoxLayout(brandPanel, BoxLayout.Y_AXIS));
        JLabel title = new JLabel("NetChat TCP 聊天转发服务端");
        title.setFont(UiTheme.FONT_TITLE);
        title.setForeground(Color.WHITE);
        JLabel subtitle = new JLabel("应用层协议 NCSP v1.0  |  固定16字节帧头 · 优先级防队头阻塞 · 心跳超时自动剔除");
        subtitle.setFont(UiTheme.FONT_SMALL);
        subtitle.setForeground(new Color(0xCB, 0xD5, 0xE1));
        brandPanel.add(title);
        brandPanel.add(Box.createVerticalStrut(2));
        brandPanel.add(subtitle);
        topBar.add(brandPanel, BorderLayout.WEST);

        JPanel ctrlPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 4));
        ctrlPanel.setOpaque(false);
        JLabel portLbl = new JLabel("监听端口:");
        portLbl.setForeground(new Color(0xE2, 0xE8, 0xF0));
        portLbl.setFont(UiTheme.FONT_BODY);
        JLabel timeoutLbl = new JLabel("心跳超时(s):");
        timeoutLbl.setForeground(new Color(0xE2, 0xE8, 0xF0));
        timeoutLbl.setFont(UiTheme.FONT_BODY);
        styleInput(portField);
        styleInput(timeoutField);
        statusBadge.setFont(UiTheme.FONT_BOLD);
        statusBadge.setForeground(new Color(0xFB, 0xBF, 0x24));

        ctrlPanel.add(statusBadge);
        ctrlPanel.add(Box.createHorizontalStrut(8));
        ctrlPanel.add(portLbl);
        ctrlPanel.add(portField);
        ctrlPanel.add(timeoutLbl);
        ctrlPanel.add(timeoutField);
        ctrlPanel.add(toggleButton);
        topBar.add(ctrlPanel, BorderLayout.EAST);
        add(topBar, BorderLayout.NORTH);

        // 中部内容容器
        JPanel mainBody = new JPanel(new BorderLayout(12, 12));
        mainBody.setBackground(UiTheme.BG_CANVAS);
        mainBody.setBorder(new EmptyBorder(12, 14, 14, 14));

        // 指标卡片行
        JPanel kpiGrid = new JPanel(new GridLayout(1, 4, 12, 0));
        kpiGrid.setOpaque(false);
        kpiGrid.add(createKpiCard("在线客户端", onlineCountLabel, UiTheme.ONLINE_GREEN));
        kpiGrid.add(createKpiCard("活跃通信群组", groupCountLabel, UiTheme.GROUP_TEAL));
        kpiGrid.add(createKpiCard("累计转发帧数", packetCountLabel, UiTheme.PRIMARY));
        kpiGrid.add(createKpiCard("累计转发流量", trafficLabel, new Color(0x7C, 0x3A, 0xED)));
        mainBody.add(kpiGrid, BorderLayout.NORTH);

        // 表格区域（左：在线用户，右：群组）
        userTableModel = new DefaultTableModel(new Object[]{"用户名", "远程端点 (IP:Port)", "登录时间", "最近心跳", "状态"}, 0) {
            @Override
            public boolean isCellEditable(int row, int col) {
                return false;
            }
        };
        JTable userTable = createStyledTable(userTableModel);
        userTable.getColumnModel().getColumn(0).setPreferredWidth(95);
        userTable.getColumnModel().getColumn(1).setPreferredWidth(140);
        userTable.getColumnModel().getColumn(2).setPreferredWidth(75);
        userTable.getColumnModel().getColumn(3).setPreferredWidth(75);
        userTable.getColumnModel().getColumn(4).setPreferredWidth(65);

        groupTableModel = new DefaultTableModel(new Object[]{"群组 ID", "群组名称", "创建者", "成员列表"}, 0) {
            @Override
            public boolean isCellEditable(int row, int col) {
                return false;
            }
        };
        JTable groupTable = createStyledTable(groupTableModel);
        groupTable.getColumnModel().getColumn(0).setPreferredWidth(68);
        groupTable.getColumnModel().getColumn(1).setPreferredWidth(96);
        groupTable.getColumnModel().getColumn(2).setPreferredWidth(84);
        groupTable.getColumnModel().getColumn(3).setPreferredWidth(270);

        JPanel tablesPanel = new JPanel(new GridLayout(1, 2, 12, 0));
        tablesPanel.setOpaque(false);
        tablesPanel.add(wrapCard("在线客户端列表（实时心跳监测）", new JScrollPane(userTable)));
        tablesPanel.add(wrapCard("活跃群组路由表（仅限成员转发）", new JScrollPane(groupTable)));

        // 日志区
        logPane.setEditable(false);
        logPane.setBackground(new Color(0x0F, 0x17, 0x2A));
        logPane.setForeground(new Color(0xE2, 0xE8, 0xF0));
        logPane.setFont(new Font("Consolas", Font.PLAIN, 12));
        logPane.setBorder(new EmptyBorder(8, 10, 8, 10));
        JScrollPane logScroll = new JScrollPane(logPane);
        logScroll.setBorder(BorderFactory.createLineBorder(UiTheme.BORDER));

        JPanel logCard = wrapCard("服务端协议转发与在线状态日志", logScroll);

        JSplitPane splitPane = new JSplitPane(JSplitPane.VERTICAL_SPLIT, tablesPanel, logCard);
        splitPane.setResizeWeight(0.46);
        splitPane.setDividerSize(6);
        splitPane.setBorder(null);
        splitPane.setOpaque(false);
        mainBody.add(splitPane, BorderLayout.CENTER);
        add(mainBody, BorderLayout.CENTER);

        toggleButton.addActionListener(e -> toggleServer());
    }

    public ChatServer getServer() {
        return server;
    }

    public void startServerProgrammatically(int port, long heartbeatTimeoutMs) throws IOException {
        portField.setText(String.valueOf(port));
        timeoutField.setText(String.valueOf(Math.max(1, heartbeatTimeoutMs / 1000)));
        if (server != null && server.isRunning()) {
            server.stop();
        }
        server = new ChatServer(port, heartbeatTimeoutMs, this);
        server.start();
    }

    private void toggleServer() {
        if (server != null && server.isRunning()) {
            server.stop();
            return;
        }
        try {
            int port = Integer.parseInt(portField.getText().trim());
            long timeoutSec = Long.parseLong(timeoutField.getText().trim());
            server = new ChatServer(port, timeoutSec * 1000L, this);
            server.start();
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "启动失败: " + ex.getMessage(), "错误", JOptionPane.ERROR_MESSAGE);
        }
    }

    private JPanel createKpiCard(String title, JLabel valueLabel, Color accent) {
        JPanel card = new JPanel(new BorderLayout(0, 4));
        card.setBackground(Color.WHITE);
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(UiTheme.BORDER),
                new EmptyBorder(10, 14, 10, 14)));
        JLabel t = new JLabel(title);
        t.setFont(UiTheme.FONT_SMALL);
        t.setForeground(UiTheme.TEXT_MUTED);
        valueLabel.setFont(new Font("Microsoft YaHei UI", Font.BOLD, 22));
        valueLabel.setForeground(accent);
        card.add(t, BorderLayout.NORTH);
        card.add(valueLabel, BorderLayout.CENTER);
        return card;
    }

    private JPanel wrapCard(String heading, JScrollPane content) {
        JPanel card = new JPanel(new BorderLayout(0, 6));
        card.setBackground(Color.WHITE);
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(UiTheme.BORDER),
                new EmptyBorder(10, 12, 10, 12)));
        JLabel h = new JLabel(heading);
        h.setFont(UiTheme.FONT_BOLD);
        h.setForeground(UiTheme.TEXT_PRIMARY);
        content.setBorder(BorderFactory.createLineBorder(UiTheme.BORDER));
        card.add(h, BorderLayout.NORTH);
        card.add(content, BorderLayout.CENTER);
        return card;
    }

    private JTable createStyledTable(DefaultTableModel model) {
        JTable table = new JTable(model);
        table.setFont(UiTheme.FONT_BODY);
        table.setRowHeight(26);
        table.setGridColor(UiTheme.BORDER);
        table.setSelectionBackground(new Color(0xEF, 0xF6, 0xFF));
        table.setSelectionForeground(UiTheme.TEXT_PRIMARY);
        table.getTableHeader().setFont(UiTheme.FONT_BOLD);
        table.getTableHeader().setBackground(new Color(0xF8, 0xFA, 0xFC));
        table.getTableHeader().setForeground(UiTheme.TEXT_PRIMARY);
        DefaultTableCellRenderer pad = new DefaultTableCellRenderer();
        pad.setBorder(new EmptyBorder(0, 6, 0, 6));
        table.setDefaultRenderer(Object.class, pad);
        return table;
    }

    private void styleInput(JTextField tf) {
        tf.setFont(UiTheme.FONT_BODY);
        tf.setHorizontalAlignment(JTextField.CENTER);
        tf.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(0x47, 0x55, 0x69)),
                new EmptyBorder(3, 6, 3, 6)));
    }

    private static String fmtTime(long epochMs) {
        return LocalTime.ofInstant(Instant.ofEpochMilli(epochMs), ZoneId.systemDefault()).format(HMS_FMT);
    }

    @Override
    public void onLog(String level, String message) {
        SwingUtilities.invokeLater(() -> {
            StyledDocument doc = logPane.getStyledDocument();
            Style style = logPane.addStyle(level, null);
            Color c = switch (level) {
                case "WARN" -> new Color(0xFB, 0xBF, 0x24);
                case "ERROR" -> new Color(0xF8, 0x71, 0x71);
                case "ROUTE" -> new Color(0x60, 0xA5, 0xFA);
                case "FILE" -> new Color(0x34, 0xD3, 0x99);
                default -> new Color(0xE2, 0xE8, 0xF0);
            };
            StyleConstants.setForeground(style, c);
            StyleConstants.setFontFamily(style, "Microsoft YaHei UI");
            StyleConstants.setFontSize(style, 12);
            try {
                doc.insertString(doc.getLength(), message + "\n", style);
                logPane.setCaretPosition(doc.getLength());
            } catch (BadLocationException ignored) {
            }
        });
    }

    @Override
    public void onUsersChanged(List<Payloads.OnlineUserInfo> users) {
        SwingUtilities.invokeLater(() -> {
            userTableModel.setRowCount(0);
            for (Payloads.OnlineUserInfo u : users) {
                userTableModel.addRow(new Object[]{
                        u.username(),
                        u.remoteAddr(),
                        fmtTime(u.loginTimeMs()),
                        fmtTime(u.lastHeartbeatMs()),
                        "● 在线"
                });
            }
            onlineCountLabel.setText(String.valueOf(users.size()));
        });
    }

    @Override
    public void onGroupsChanged(List<Payloads.GroupInfo> groups) {
        SwingUtilities.invokeLater(() -> {
            groupTableModel.setRowCount(0);
            for (Payloads.GroupInfo g : groups) {
                groupTableModel.addRow(new Object[]{
                        g.groupId(),
                        g.groupName(),
                        g.creator(),
                        String.join("、", g.members()) + " (" + g.members().size() + "人)"
                });
            }
            groupCountLabel.setText(String.valueOf(groups.size()));
        });
    }

    @Override
    public void onStatsChanged(long forwardedFrames, long forwardedBytes) {
        SwingUtilities.invokeLater(() -> {
            packetCountLabel.setText(String.valueOf(forwardedFrames));
            trafficLabel.setText(Payloads.formatSize(forwardedBytes));
        });
    }

    @Override
    public void onRunningStateChanged(boolean running, int port) {
        SwingUtilities.invokeLater(() -> {
            portField.setEnabled(!running);
            timeoutField.setEnabled(!running);
            if (running) {
                toggleButton.setText("停止服务端");
                toggleButton.setBackground(new Color(0xDC, 0x26, 0x26));
                statusBadge.setText("● 运行中 :" + port);
                statusBadge.setForeground(new Color(0x4A, 0xDE, 0x80));
            } else {
                toggleButton.setText("启动服务端");
                toggleButton.setBackground(UiTheme.PRIMARY);
                statusBadge.setText("● 已停止");
                statusBadge.setForeground(new Color(0xFB, 0xBF, 0x24));
            }
        });
    }
}
