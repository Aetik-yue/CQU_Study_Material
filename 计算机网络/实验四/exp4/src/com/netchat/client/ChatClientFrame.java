package com.netchat.client;

import com.netchat.protocol.Frame;
import com.netchat.protocol.Payloads;

import javax.imageio.ImageIO;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.DefaultListCellRenderer;
import javax.swing.DefaultListModel;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JScrollBar;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTextArea;
import javax.swing.ListSelectionModel;
import javax.swing.plaf.basic.BasicProgressBarUI;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.border.EmptyBorder;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Desktop;
import java.awt.Dimension;
import java.awt.FileDialog;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Image;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * NetChat 客户端图形主界面（Swing）。
 * 支持实时刷新的在线用户列表、一对一私聊、专属多人群组会话、
 * 文本气泡、图片内联预览、文件接收校验卡片以及非阻塞实时传输进度面板。
 */
public final class ChatClientFrame extends JFrame implements ChatClientCore.ClientListener {
    private static final DateTimeFormatter HMS_FMT = DateTimeFormatter.ofPattern("HH:mm:ss");

    private record ConversationKey(byte scope, String id) {
    }

    public record ChatRecord(
            String sender,
            boolean self,
            long timestampMs,
            String kind, // TEXT, IMAGE, FILE, SYSTEM
            String text,
            Path filePath,
            long fileSize,
            boolean verified,
            String sha256,
            ImageIcon cachedThumbnail
    ) {
        public ChatRecord(String sender, boolean self, long timestampMs, String kind,
                          String text, Path filePath, long fileSize, boolean verified, String sha256) {
            this(sender, self, timestampMs, kind, text, filePath, fileSize, verified, sha256, null);
        }
    }

    private final ChatClientCore core;
    private final String username;

    private final JLabel connStatusLabel = new JLabel("● 已连接 | 心跳正常");
    private final JLabel onlineHeaderLabel = new JLabel("在线用户 (0)");
    private final JLabel groupHeaderLabel = new JLabel("我的群组 (0)");
    private final DefaultListModel<String> onlineListModel = new DefaultListModel<>();
    private final DefaultListModel<String> groupListModel = new DefaultListModel<>();
    private final JList<String> onlineList = new JList<>(onlineListModel);
    private final JList<String> groupList = new JList<>(groupListModel);

    private final JLabel chatBadgeLabel = new JLabel("未选择会话");
    private final JLabel chatTitleLabel = new JLabel("请从左侧选择在线用户发起私聊，或创建/选择群组");
    private final JLabel chatMembersLabel = new JLabel(" ");

    private final JPanel messagesContainer = new JPanel();
    private final JScrollPane messagesScroll = new JScrollPane(messagesContainer);

    private final JPanel transferDock = new JPanel();
    private final Map<String, TransferRowWidgets> activeTransferRows = new LinkedHashMap<>();

    private final JTextArea inputArea = new JTextArea(3, 30);
    private final JButton sendBtn = UiTheme.primaryButton("发送消息");
    private final JButton imgBtn = UiTheme.secondaryButton("发送图片");
    private final JButton fileBtn = UiTheme.secondaryButton("发送文件");

    private final Map<String, Payloads.GroupInfo> groupMap = new ConcurrentHashMap<>();
    private final Map<ConversationKey, List<ChatRecord>> histories = new ConcurrentHashMap<>();
    private final Map<ConversationKey, Integer> unreadCounts = new ConcurrentHashMap<>();
    private final List<String> latestOnlineUsers = new ArrayList<>();
    private ConversationKey currentConversation;
    // 默认 4 MB/s 平滑速率：既能让几 MB 文件清晰展示平滑进度条，又避免瞬间满载打爆老旧 Win7 网卡驱动或硬盘 I/O
    private volatile long demoThrottleBytesPerSec = 4L * 1024 * 1024;

    private static final class TransferRowWidgets {
        final JPanel panel;
        final JLabel titleLabel;
        final JProgressBar bar;
        final JLabel detailLabel;

        TransferRowWidgets(JPanel panel, JLabel titleLabel, JProgressBar bar, JLabel detailLabel) {
            this.panel = panel;
            this.titleLabel = titleLabel;
            this.bar = bar;
            this.detailLabel = detailLabel;
        }
    }

    public ChatClientFrame(ChatClientCore core) {
        super("NetChat 客户端 — " + core.getUsername());
        this.core = core;
        this.username = core.getUsername();

        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        setSize(1020, 660);
        setMinimumSize(new Dimension(860, 560));
        setLocationRelativeTo(null);
        getContentPane().setBackground(UiTheme.BG_CANVAS);
        setLayout(new BorderLayout());

        add(buildTopBar(), BorderLayout.NORTH);
        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, buildSidebar(), buildChatArea());
        split.setDividerLocation(240);
        split.setDividerSize(1);
        split.setBorder(null);
        add(split, BorderLayout.CENTER);

        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                core.disconnectGracefully();
            }
        });
    }

    public ChatClientCore getCore() {
        return core;
    }

    public void setDemoThrottleBytesPerSec(long bytesPerSec) {
        this.demoThrottleBytesPerSec = bytesPerSec;
    }

    public List<ChatRecord> getHistorySnapshot(byte scope, String targetId) {
        return new ArrayList<>(histories.getOrDefault(new ConversationKey(scope, targetId), List.of()));
    }

    public int getOnlineUserCount() {
        return latestOnlineUsers.size();
    }

    public boolean hasGroup(String groupId) {
        return groupMap.containsKey(groupId);
    }

    public void selectPrivateChat(String peerUsername) {
        SwingUtilities.invokeLater(() -> {
            groupList.clearSelection();
            int idx = onlineListModel.indexOf(peerUsername);
            if (idx >= 0) {
                onlineList.setSelectedIndex(idx);
            }
            openConversation(new ConversationKey(Frame.SCOPE_PRIVATE, peerUsername));
        });
    }

    public void selectGroupChat(String groupId) {
        SwingUtilities.invokeLater(() -> {
            onlineList.clearSelection();
            int idx = groupListModel.indexOf(groupId);
            if (idx >= 0) {
                groupList.setSelectedIndex(idx);
            }
            openConversation(new ConversationKey(Frame.SCOPE_GROUP, groupId));
        });
    }

    private JPanel buildTopBar() {
        JPanel bar = new JPanel(new BorderLayout(12, 0));
        bar.setBackground(UiTheme.HEADER_DARK);
        bar.setBorder(new EmptyBorder(10, 16, 10, 16));

        JPanel left = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        left.setOpaque(false);
        JLabel userLbl = new JLabel("当前用户：" + username);
        userLbl.setFont(UiTheme.FONT_SUBTITLE);
        userLbl.setForeground(Color.WHITE);
        JLabel endpointLbl = new JLabel("服务端 " + core.getServerEndpoint());
        endpointLbl.setFont(UiTheme.FONT_SMALL);
        endpointLbl.setForeground(new Color(0x94, 0xA3, 0xB8));
        connStatusLabel.setFont(UiTheme.FONT_BOLD);
        connStatusLabel.setForeground(new Color(0x4A, 0xDE, 0x80));
        left.add(userLbl);
        left.add(endpointLbl);
        left.add(connStatusLabel);
        bar.add(left, BorderLayout.WEST);

        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        right.setOpaque(false);
        JButton createGroupBtn = UiTheme.primaryButton("+ 创建群组");
        createGroupBtn.setBackground(UiTheme.GROUP_TEAL);
        createGroupBtn.addActionListener(e -> openCreateGroupDialog());
        JButton logoutBtn = UiTheme.secondaryButton("退出登录");
        logoutBtn.addActionListener(e -> {
            core.disconnectGracefully();
            dispose();
        });
        right.add(createGroupBtn);
        right.add(logoutBtn);
        bar.add(right, BorderLayout.EAST);
        return bar;
    }

    private JPanel buildSidebar() {
        JPanel side = new JPanel(new BorderLayout());
        side.setBackground(UiTheme.BG_SIDEBAR);
        side.setBorder(BorderFactory.createMatteBorder(0, 0, 0, 1, UiTheme.BORDER));

        // 在线用户区
        JPanel onlinePanel = new JPanel(new BorderLayout());
        onlinePanel.setBackground(UiTheme.BG_SIDEBAR);
        onlineHeaderLabel.setFont(UiTheme.FONT_BOLD);
        onlineHeaderLabel.setForeground(UiTheme.TEXT_SECONDARY);
        onlineHeaderLabel.setBorder(new EmptyBorder(10, 12, 6, 12));
        onlinePanel.add(onlineHeaderLabel, BorderLayout.NORTH);

        onlineList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        onlineList.setBackground(UiTheme.BG_SIDEBAR);
        onlineList.setFixedCellHeight(34);
        onlineList.setCellRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> list, Object value, int index,
                                                          boolean isSelected, boolean cellHasFocus) {
                JLabel lbl = (JLabel) super.getListCellRendererComponent(list, value, index, isSelected, false);
                String u = String.valueOf(value);
                boolean isMe = u.equals(username);
                int unread = unreadCounts.getOrDefault(new ConversationKey(Frame.SCOPE_PRIVATE, u), 0);
                String suffix = isMe ? " (我)" : (unread > 0 ? "  [" + unread + "]" : "");
                lbl.setText("●  " + u + suffix);
                lbl.setFont(unread > 0 ? UiTheme.FONT_BOLD : UiTheme.FONT_BODY);
                lbl.setBorder(new EmptyBorder(0, 14, 0, 10));
                if (isSelected) {
                    lbl.setBackground(UiTheme.PRIMARY_LIGHT);
                    lbl.setForeground(UiTheme.PRIMARY);
                } else {
                    lbl.setBackground(UiTheme.BG_SIDEBAR);
                    lbl.setForeground(isMe ? UiTheme.TEXT_MUTED : UiTheme.TEXT_PRIMARY);
                }
                return lbl;
            }
        });
        onlineList.addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                String selected = onlineList.getSelectedValue();
                if (selected != null && !selected.equals(username)) {
                    groupList.clearSelection();
                    openConversation(new ConversationKey(Frame.SCOPE_PRIVATE, selected));
                }
            }
        });
        JScrollPane onlineScroll = new JScrollPane(onlineList);
        onlineScroll.setBorder(null);
        onlinePanel.add(onlineScroll, BorderLayout.CENTER);

        // 群组区
        JPanel groupPanel = new JPanel(new BorderLayout());
        groupPanel.setBackground(UiTheme.BG_SIDEBAR);
        groupPanel.setBorder(BorderFactory.createMatteBorder(1, 0, 0, 0, UiTheme.BORDER));
        groupHeaderLabel.setFont(UiTheme.FONT_BOLD);
        groupHeaderLabel.setForeground(UiTheme.TEXT_SECONDARY);
        groupHeaderLabel.setBorder(new EmptyBorder(10, 12, 6, 12));
        groupPanel.add(groupHeaderLabel, BorderLayout.NORTH);

        groupList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        groupList.setBackground(UiTheme.BG_SIDEBAR);
        groupList.setFixedCellHeight(38);
        groupList.setCellRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> list, Object value, int index,
                                                          boolean isSelected, boolean cellHasFocus) {
                JLabel lbl = (JLabel) super.getListCellRendererComponent(list, value, index, isSelected, false);
                String gid = String.valueOf(value);
                Payloads.GroupInfo g = groupMap.get(gid);
                int unread = unreadCounts.getOrDefault(new ConversationKey(Frame.SCOPE_GROUP, gid), 0);
                String name = g != null ? g.groupName() + " (" + g.members().size() + "人)" : gid;
                if (unread > 0) {
                    name += "  [" + unread + "]";
                }
                lbl.setText("#  " + name);
                lbl.setFont(unread > 0 ? UiTheme.FONT_BOLD : UiTheme.FONT_BODY);
                lbl.setBorder(new EmptyBorder(0, 14, 0, 10));
                if (isSelected) {
                    lbl.setBackground(UiTheme.GROUP_TEAL_LIGHT);
                    lbl.setForeground(UiTheme.GROUP_TEAL);
                } else {
                    lbl.setBackground(UiTheme.BG_SIDEBAR);
                    lbl.setForeground(UiTheme.TEXT_PRIMARY);
                }
                return lbl;
            }
        });
        groupList.addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                String gid = groupList.getSelectedValue();
                if (gid != null) {
                    onlineList.clearSelection();
                    openConversation(new ConversationKey(Frame.SCOPE_GROUP, gid));
                }
            }
        });
        JScrollPane groupScroll = new JScrollPane(groupList);
        groupScroll.setBorder(null);
        groupPanel.add(groupScroll, BorderLayout.CENTER);

        JSplitPane vSplit = new JSplitPane(JSplitPane.VERTICAL_SPLIT, onlinePanel, groupPanel);
        vSplit.setResizeWeight(0.55);
        vSplit.setDividerSize(1);
        vSplit.setBorder(null);
        side.add(vSplit, BorderLayout.CENTER);
        return side;
    }

    private JPanel buildChatArea() {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setBackground(UiTheme.BG_CANVAS);

        // 会话标题栏
        JPanel header = new JPanel(new BorderLayout(8, 2));
        header.setBackground(Color.WHITE);
        header.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, UiTheme.BORDER),
                new EmptyBorder(10, 16, 10, 16)));
        JPanel titleRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        titleRow.setOpaque(false);
        chatBadgeLabel.setFont(UiTheme.FONT_SMALL);
        chatBadgeLabel.setOpaque(true);
        chatBadgeLabel.setBackground(UiTheme.BG_CANVAS);
        chatBadgeLabel.setForeground(UiTheme.TEXT_SECONDARY);
        chatBadgeLabel.setBorder(new EmptyBorder(2, 8, 2, 8));
        chatTitleLabel.setFont(UiTheme.FONT_SUBTITLE);
        chatTitleLabel.setForeground(UiTheme.TEXT_PRIMARY);
        titleRow.add(chatBadgeLabel);
        titleRow.add(chatTitleLabel);
        chatMembersLabel.setFont(UiTheme.FONT_SMALL);
        chatMembersLabel.setForeground(UiTheme.TEXT_MUTED);
        chatMembersLabel.setBorder(new EmptyBorder(2, 2, 0, 0));
        header.add(titleRow, BorderLayout.NORTH);
        header.add(chatMembersLabel, BorderLayout.SOUTH);
        panel.add(header, BorderLayout.NORTH);

        // 消息流
        messagesContainer.setBackground(UiTheme.BG_CANVAS);
        messagesContainer.setLayout(new BoxLayout(messagesContainer, BoxLayout.Y_AXIS));
        messagesContainer.setBorder(new EmptyBorder(12, 16, 12, 16));
        messagesScroll.setBorder(null);
        messagesScroll.getVerticalScrollBar().setUnitIncrement(18);
        panel.add(messagesScroll, BorderLayout.CENTER);

        // 底部区域（传输进度条 + 输入框）
        JPanel south = new JPanel(new BorderLayout());
        south.setBackground(Color.WHITE);

        transferDock.setLayout(new BoxLayout(transferDock, BoxLayout.Y_AXIS));
        transferDock.setBackground(new Color(0xF8, 0xFA, 0xFC));
        transferDock.setVisible(false);
        south.add(transferDock, BorderLayout.NORTH);

        JPanel composer = new JPanel(new BorderLayout(0, 6));
        composer.setBackground(Color.WHITE);
        composer.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, UiTheme.BORDER),
                new EmptyBorder(8, 14, 10, 14)));

        JPanel toolbar = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        toolbar.setOpaque(false);
        imgBtn.addActionListener(e -> chooseAndSendMedia(true));
        fileBtn.addActionListener(e -> chooseAndSendMedia(false));
        JLabel tipLbl = new JLabel("大图片与文件采用 32 KB 二进制分片异步传输，传输中可正常输入与切换会话");
        tipLbl.setFont(UiTheme.FONT_SMALL);
        tipLbl.setForeground(UiTheme.TEXT_MUTED);
        toolbar.add(imgBtn);
        toolbar.add(fileBtn);
        toolbar.add(Box.createHorizontalStrut(6));
        toolbar.add(tipLbl);
        composer.add(toolbar, BorderLayout.NORTH);

        inputArea.setFont(UiTheme.FONT_BODY);
        inputArea.setLineWrap(true);
        inputArea.setWrapStyleWord(true);
        inputArea.setBorder(new EmptyBorder(6, 8, 6, 8));
        inputArea.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER && !e.isShiftDown()) {
                    e.consume();
                    sendCurrentText();
                }
            }
        });
        JScrollPane inputScroll = new JScrollPane(inputArea);
        inputScroll.setBorder(BorderFactory.createLineBorder(UiTheme.BORDER));

        JPanel inputRow = new JPanel(new BorderLayout(10, 0));
        inputRow.setOpaque(false);
        inputRow.add(inputScroll, BorderLayout.CENTER);
        sendBtn.addActionListener(e -> sendCurrentText());
        JPanel sendWrap = new JPanel(new BorderLayout());
        sendWrap.setOpaque(false);
        sendWrap.add(sendBtn, BorderLayout.SOUTH);
        inputRow.add(sendWrap, BorderLayout.EAST);
        composer.add(inputRow, BorderLayout.CENTER);

        south.add(composer, BorderLayout.CENTER);
        panel.add(south, BorderLayout.SOUTH);
        return panel;
    }

    private void openCreateGroupDialog() {
        List<String> others = latestOnlineUsers.stream().filter(u -> !u.equals(username)).toList();
        CreateGroupDialog dlg = new CreateGroupDialog(this, username, others);
        dlg.setVisible(true);
        if (dlg.isConfirmed()) {
            core.createGroup(dlg.getGroupName(), dlg.getSelectedMembers());
        }
    }

    private void chooseAndSendMedia(boolean isImage) {
        if (currentConversation == null) {
            JOptionPane.showMessageDialog(this, "请先选择私聊对象或群组", "提示", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        // 使用操作系统原生 FileDialog，彻底避免 Swing JFileChooser 在部分 Windows 环境下扫描 Shell 导致界面卡死
        FileDialog fd = new FileDialog(this, isImage ? "选择要发送的图片" : "选择要发送的文件", FileDialog.LOAD);
        if (isImage) {
            fd.setFile("*.png;*.jpg;*.jpeg;*.bmp;*.gif");
        }
        fd.setVisible(true);
        String dir = fd.getDirectory();
        String fileName = fd.getFile();
        if (dir != null && fileName != null) {
            Path file = Path.of(dir, fileName);
            core.sendMediaAsync(currentConversation.scope(), currentConversation.id(),
                    file, isImage, demoThrottleBytesPerSec);
        }
    }

    private void sendCurrentText() {
        if (currentConversation == null) {
            JOptionPane.showMessageDialog(this, "请先在左侧选择聊天对象或群组", "提示", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        String text = inputArea.getText().trim();
        if (text.isEmpty()) {
            return;
        }
        inputArea.setText("");
        sendTextMessage(currentConversation.scope(), currentConversation.id(), text);
    }

    public void sendTextMessage(byte scope, String targetId, String text) {
        core.sendText(scope, targetId, text);
        ChatRecord rec = new ChatRecord(username, true, System.currentTimeMillis(),
                "TEXT", text, null, 0L, true, "");
        appendRecord(new ConversationKey(scope, targetId), rec);
    }

    private void openConversation(ConversationKey key) {
        currentConversation = key;
        unreadCounts.remove(key);
        onlineList.repaint();
        groupList.repaint();

        if (key.scope() == Frame.SCOPE_PRIVATE) {
            chatBadgeLabel.setText("一对一私聊");
            chatBadgeLabel.setBackground(UiTheme.PRIMARY_LIGHT);
            chatBadgeLabel.setForeground(UiTheme.PRIMARY);
            chatTitleLabel.setText(key.id());
            chatMembersLabel.setText("点对点定向转发：仅 " + username + " 与 " + key.id() + " 可见本会话内容");
        } else {
            Payloads.GroupInfo g = groupMap.get(key.id());
            chatBadgeLabel.setText("多人群组");
            chatBadgeLabel.setBackground(UiTheme.GROUP_TEAL_LIGHT);
            chatBadgeLabel.setForeground(UiTheme.GROUP_TEAL);
            chatTitleLabel.setText(g != null ? g.groupName() + "  (" + g.groupId() + ")" : key.id());
            chatMembersLabel.setText(g != null
                    ? "成员(" + g.members().size() + "人)：" + String.join("、", g.members())
                    : "群组会话");
        }
        rebuildMessageView();
    }

    private void appendRecord(ConversationKey key, ChatRecord record) {
        histories.computeIfAbsent(key, k -> new ArrayList<>()).add(record);
        SwingUtilities.invokeLater(() -> {
            if (key.equals(currentConversation)) {
                messagesContainer.add(renderMessageComponent(record));
                messagesContainer.add(Box.createVerticalStrut(10));
                messagesContainer.revalidate();
                messagesContainer.repaint();
                scrollToBottom();
            } else {
                unreadCounts.merge(key, 1, Integer::sum);
                onlineList.repaint();
                groupList.repaint();
            }
        });
    }

    private void rebuildMessageView() {
        messagesContainer.removeAll();
        if (currentConversation != null) {
            for (ChatRecord rec : histories.getOrDefault(currentConversation, List.of())) {
                messagesContainer.add(renderMessageComponent(rec));
                messagesContainer.add(Box.createVerticalStrut(10));
            }
        }
        messagesContainer.revalidate();
        messagesContainer.repaint();
        scrollToBottom();
    }

    private void scrollToBottom() {
        SwingUtilities.invokeLater(() -> {
            JScrollBar bar = messagesScroll.getVerticalScrollBar();
            bar.setValue(bar.getMaximum());
        });
    }

    private Component renderMessageComponent(ChatRecord rec) {
        if ("SYSTEM".equals(rec.kind())) {
            JPanel row = new JPanel(new FlowLayout(FlowLayout.CENTER, 0, 2));
            row.setOpaque(false);
            JLabel lbl = new JLabel(rec.text());
            lbl.setFont(UiTheme.FONT_SMALL);
            lbl.setForeground(UiTheme.TEXT_MUTED);
            lbl.setOpaque(true);
            lbl.setBackground(new Color(0xE2, 0xE8, 0xF0));
            lbl.setBorder(new EmptyBorder(3, 10, 3, 10));
            row.add(lbl);
            row.setMaximumSize(new Dimension(Integer.MAX_VALUE, 30));
            return row;
        }

        JPanel row = new JPanel(new FlowLayout(rec.self() ? FlowLayout.RIGHT : FlowLayout.LEFT, 0, 0));
        row.setOpaque(false);

        JPanel block = new JPanel();
        block.setOpaque(false);
        block.setLayout(new BoxLayout(block, BoxLayout.Y_AXIS));

        String ts = LocalTime.ofInstant(Instant.ofEpochMilli(rec.timestampMs()), ZoneId.systemDefault()).format(HMS_FMT);
        JLabel meta = new JLabel(rec.self() ? (ts + "  " + rec.sender()) : (rec.sender() + "  " + ts));
        meta.setFont(UiTheme.FONT_SMALL);
        meta.setForeground(UiTheme.TEXT_MUTED);
        meta.setAlignmentX(rec.self() ? Component.RIGHT_ALIGNMENT : Component.LEFT_ALIGNMENT);
        block.add(meta);
        block.add(Box.createVerticalStrut(3));

        JPanel bubble = new JPanel(new BorderLayout(0, 4));
        bubble.setBackground(rec.self() ? UiTheme.PRIMARY_LIGHT : Color.WHITE);
        bubble.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(rec.self() ? new Color(0x93, 0xC5, 0xFD) : UiTheme.BORDER),
                new EmptyBorder(8, 12, 8, 12)));
        bubble.setAlignmentX(rec.self() ? Component.RIGHT_ALIGNMENT : Component.LEFT_ALIGNMENT);

        if ("TEXT".equals(rec.kind())) {
            String html = "<html><body style='width:320px;font-family:\"Microsoft YaHei UI\";font-size:10pt;'>"
                    + escapeHtml(rec.text()).replace("\n", "<br>") + "</body></html>";
            JLabel textLbl = new JLabel(html);
            textLbl.setForeground(UiTheme.TEXT_PRIMARY);
            bubble.add(textLbl, BorderLayout.CENTER);
        } else if ("IMAGE".equals(rec.kind())) {
            JPanel imgBox = new JPanel(new BorderLayout(0, 6));
            imgBox.setOpaque(false);
            if (rec.cachedThumbnail() != null) {
                JLabel pic = new JLabel(rec.cachedThumbnail());
                pic.setBorder(BorderFactory.createLineBorder(UiTheme.BORDER));
                imgBox.add(pic, BorderLayout.CENTER);
            }
            String caption = String.format("%s (%s)  %s",
                    rec.text(), Payloads.formatSize(rec.fileSize()),
                    rec.verified() ? "[√ SHA-256 校验通过]" : "[× 校验异常]");
            JLabel capLbl = new JLabel(caption);
            capLbl.setFont(UiTheme.FONT_SMALL);
            capLbl.setForeground(rec.verified() ? UiTheme.ONLINE_GREEN : UiTheme.DANGER_RED);
            imgBox.add(capLbl, BorderLayout.SOUTH);
            bubble.add(imgBox, BorderLayout.CENTER);
        } else if ("FILE".equals(rec.kind())) {
            JPanel fileCard = new JPanel(new BorderLayout(10, 4));
            fileCard.setOpaque(false);
            JLabel icon = new JLabel("FILE", SwingConstants.CENTER);
            icon.setFont(new Font("Consolas", Font.BOLD, 11));
            icon.setOpaque(true);
            icon.setBackground(UiTheme.PRIMARY);
            icon.setForeground(Color.WHITE);
            icon.setPreferredSize(new Dimension(42, 42));
            fileCard.add(icon, BorderLayout.WEST);

            JPanel info = new JPanel();
            info.setOpaque(false);
            info.setLayout(new BoxLayout(info, BoxLayout.Y_AXIS));
            JLabel fn = new JLabel(rec.text());
            fn.setFont(UiTheme.FONT_BOLD);
            fn.setForeground(UiTheme.TEXT_PRIMARY);
            String shortHash = rec.sha256().isEmpty() ? "" : " | SHA-256: " + rec.sha256().substring(0, 10) + "...";
            JLabel sub = new JLabel(Payloads.formatSize(rec.fileSize())
                    + (rec.verified() ? "  [√ SHA-256 校验通过]" : "  [× 校验失败]") + shortHash);
            sub.setFont(UiTheme.FONT_SMALL);
            sub.setForeground(rec.verified() ? UiTheme.ONLINE_GREEN : UiTheme.DANGER_RED);
            info.add(fn);
            info.add(Box.createVerticalStrut(3));
            info.add(sub);
            fileCard.add(info, BorderLayout.CENTER);

            if (rec.filePath() != null) {
                JButton openBtn = UiTheme.secondaryButton("打开目录");
                openBtn.addActionListener(e -> {
                    try {
                        Desktop.getDesktop().open(rec.filePath().getParent().toFile());
                    } catch (Exception ignored) {
                    }
                });
                fileCard.add(openBtn, BorderLayout.EAST);
            }
            bubble.add(fileCard, BorderLayout.CENTER);
        }

        block.add(bubble);
        row.add(block);
        row.setMaximumSize(new Dimension(Integer.MAX_VALUE, row.getPreferredSize().height + 8));
        return row;
    }

    private static String escapeHtml(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    @Override
    public void onUserListUpdated(List<Payloads.OnlineUserInfo> users) {
        SwingUtilities.invokeLater(() -> {
            String prev = onlineList.getSelectedValue();
            latestOnlineUsers.clear();
            onlineListModel.clear();
            for (Payloads.OnlineUserInfo u : users) {
                latestOnlineUsers.add(u.username());
                onlineListModel.addElement(u.username());
            }
            onlineHeaderLabel.setText("在线用户 (" + users.size() + ")");
            if (prev != null && onlineListModel.contains(prev)) {
                onlineList.setSelectedValue(prev, false);
            }
        });
    }

    @Override
    public void onGroupSynced(Payloads.GroupInfo group) {
        SwingUtilities.invokeLater(() -> {
            groupMap.put(group.groupId(), group);
            if (!groupListModel.contains(group.groupId())) {
                groupListModel.addElement(group.groupId());
            }
            groupHeaderLabel.setText("我的群组 (" + groupListModel.size() + ")");
            ConversationKey gKey = new ConversationKey(Frame.SCOPE_GROUP, group.groupId());
            histories.computeIfAbsent(gKey, k -> new ArrayList<>());
            appendRecord(gKey, new ChatRecord("系统", false, System.currentTimeMillis(), "SYSTEM",
                    group.creator() + " 创建了群组「" + group.groupName() + "」，成员：" + String.join("、", group.members()),
                    null, 0L, true, ""));
            if (group.creator().equals(username)) {
                selectGroupChat(group.groupId());
            }
        });
    }

    @Override
    public void onChatTextReceived(Payloads.ChatText msg) {
        ConversationKey key = msg.scope() == Frame.SCOPE_PRIVATE
                ? new ConversationKey(Frame.SCOPE_PRIVATE, msg.sender())
                : new ConversationKey(Frame.SCOPE_GROUP, msg.targetId());
        ChatRecord rec = new ChatRecord(msg.sender(), false, msg.timestampMs(),
                "TEXT", msg.content(), null, 0L, true, "");
        appendRecord(key, rec);
    }

    @Override
    public void onTransferProgress(ChatClientCore.TransferProgress p) {
        SwingUtilities.invokeLater(() -> {
            TransferRowWidgets row = activeTransferRows.get(p.transferId());
            boolean newlyAdded = false;
            if (row == null) {
                JPanel pPanel = new JPanel(new BorderLayout(10, 4));
                pPanel.setBackground(new Color(0xEF, 0xF6, 0xFF));
                pPanel.setBorder(BorderFactory.createCompoundBorder(
                        BorderFactory.createMatteBorder(1, 0, 0, 0, UiTheme.BORDER),
                        new EmptyBorder(6, 14, 6, 14)));
                JLabel titleLbl = new JLabel();
                titleLbl.setFont(UiTheme.FONT_BOLD);
                titleLbl.setForeground(UiTheme.PRIMARY);
                JProgressBar bar = new JProgressBar(0, 1000);
                bar.setUI(new BasicProgressBarUI() {
                    @Override protected Color getSelectionBackground() { return UiTheme.TEXT_PRIMARY; }
                    @Override protected Color getSelectionForeground() { return Color.WHITE; }
                });
                bar.setStringPainted(true);
                bar.setFont(UiTheme.FONT_SMALL);
                bar.setForeground(UiTheme.PRIMARY);
                bar.setBackground(new Color(0xE2, 0xE8, 0xF0));
                bar.setPreferredSize(new Dimension(210, 18));
                JLabel detailLbl = new JLabel();
                detailLbl.setFont(UiTheme.FONT_SMALL);
                detailLbl.setForeground(UiTheme.TEXT_SECONDARY);
                pPanel.add(titleLbl, BorderLayout.WEST);
                pPanel.add(bar, BorderLayout.CENTER);
                pPanel.add(detailLbl, BorderLayout.EAST);

                row = new TransferRowWidgets(pPanel, titleLbl, bar, detailLbl);
                activeTransferRows.put(p.transferId(), row);
                transferDock.add(pPanel);
                transferDock.setVisible(true);
                newlyAdded = true;
            }
            String dir = p.isUpload() ? "发送中" : "接收中";
            String media = p.isImage() ? "图片" : "文件";
            row.titleLabel.setText(String.format("[%s%s] %s", dir, media, p.fileName()));
            int val = (int) Math.round(p.percent() * 10.0);
            row.bar.setValue(val);
            row.bar.setString(String.format("%.1f%%", p.percent()));
            row.detailLabel.setText(String.format("%s / %s  |  %s/s",
                    Payloads.formatSize(p.transferredBytes()),
                    Payloads.formatSize(p.totalBytes()),
                    Payloads.formatSize((long) p.speedBytesPerSec())));
            if (newlyAdded) {
                transferDock.revalidate();
                transferDock.repaint();
            }
        });
    }

    private static ImageIcon buildThumbnailOffEdt(Path filePath) {
        if (filePath == null) {
            return null;
        }
        try {
            BufferedImage img = ImageIO.read(filePath.toFile());
            if (img == null) {
                return null;
            }
            int maxW = 260, maxH = 165;
            double scale = Math.min(1.0, Math.min(maxW / (double) img.getWidth(), maxH / (double) img.getHeight()));
            int w = Math.max(1, (int) Math.round(img.getWidth() * scale));
            int h = Math.max(1, (int) Math.round(img.getHeight() * scale));
            BufferedImage thumb = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
            java.awt.Graphics2D g2 = thumb.createGraphics();
            g2.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION,
                    java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g2.drawImage(img, 0, 0, w, h, null);
            g2.dispose();
            return new ImageIcon(thumb);
        } catch (Throwable ignored) {
            return null;
        }
    }

    @Override
    public void onTransferCompleted(ChatClientCore.TransferCompleted c) {
        // 缩略图在后台网络线程提前解码缩放，绝不在 Swing EDT 中读取大图片导致界面卡死
        final ImageIcon thumb = c.isImage() ? buildThumbnailOffEdt(c.localFile()) : null;
        SwingUtilities.invokeLater(() -> {
            TransferRowWidgets row = activeTransferRows.remove(c.transferId());
            if (row != null) {
                transferDock.remove(row.panel);
                if (activeTransferRows.isEmpty()) {
                    transferDock.setVisible(false);
                }
                transferDock.revalidate();
                transferDock.repaint();
            }
            ConversationKey key;
            if (c.scope() == Frame.SCOPE_PRIVATE) {
                key = new ConversationKey(Frame.SCOPE_PRIVATE, c.isUpload() ? c.targetId() : c.sender());
            } else {
                key = new ConversationKey(Frame.SCOPE_GROUP, c.targetId());
            }
            ChatRecord rec = new ChatRecord(
                    c.sender(), c.isUpload(), System.currentTimeMillis(),
                    c.isImage() ? "IMAGE" : "FILE", c.fileName(),
                    c.localFile(), c.totalSize(), c.sha256Verified(), c.sha256(), thumb);
            appendRecord(key, rec);
        });
    }

    @Override
    public void onHeartbeatRtt(long rttMs) {
        SwingUtilities.invokeLater(() -> {
            connStatusLabel.setText("● 已连接 | 心跳 RTT " + rttMs + " ms");
            connStatusLabel.setForeground(new Color(0x4A, 0xDE, 0x80));
        });
    }

    @Override
    public void onSystemNotice(String level, String message) {
        SwingUtilities.invokeLater(() -> {
            if (currentConversation != null) {
                appendRecord(currentConversation, new ChatRecord("系统", false, System.currentTimeMillis(),
                        "SYSTEM", "系统通知：" + message, null, 0L, true, ""));
            }
        });
    }

    @Override
    public void onDisconnected(String reason) {
        SwingUtilities.invokeLater(() -> {
            connStatusLabel.setText("● 已断开（" + reason + "）");
            connStatusLabel.setForeground(new Color(0xF8, 0x71, 0x71));
            sendBtn.setEnabled(false);
            imgBtn.setEnabled(false);
            fileBtn.setEnabled(false);
        });
    }
}
