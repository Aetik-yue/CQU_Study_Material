package com.cqu.chat;

import javax.imageio.ImageIO;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.text.*;
import java.awt.*;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.image.BufferedImage;
import java.io.*;
import java.net.Socket;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/** 现代桌面聊天客户端：支持私聊/群聊独立会话窗口、组建群聊、图片缩略图与文件分块收发。 */
public class ChatClient extends JFrame {
    private static final Color BG_SIDEBAR = new Color(245, 246, 248);
    private static final Color BG_SELECTED = new Color(220, 235, 255);
    private static final Color BG_WHITE = Color.WHITE;
    private static final Color BORDER_COLOR = new Color(225, 228, 232);
    private static final Color ACCENT_BLUE = new Color(37, 99, 235);
    private static final Color ACCENT_GREEN = new Color(16, 185, 129);
    private static final Color UNREAD_RED = new Color(239, 68, 68);
    private static final Color TEXT_PRIMARY = new Color(17, 24, 39);
    private static final Color TEXT_MUTED = new Color(107, 114, 128);

    private final DefaultListModel<Conversation> conversationModel = new DefaultListModel<>();
    private final JList<Conversation> conversationList = new JList<>(conversationModel);
    private final Map<String, Conversation> conversations = new LinkedHashMap<>();
    private final Map<Integer, String> onlinePeers = new LinkedHashMap<>();
    private final Map<String, Incoming> incoming = new HashMap<>();

    private final DefaultStyledDocument emptyDoc = new DefaultStyledDocument();
    private final JTextPane chatPane = new JTextPane(emptyDoc);
    private final JScrollPane chatScroll = new JScrollPane(chatPane);
    private final JTextField serverField = new JTextField("127.0.0.1", 13);
    private final JTextField nameField = new JTextField("成员", 10);
    private final JButton connectButton = new JButton("连接");
    private final JLabel statusLabel = new JLabel("○ 未连接");

    private final JLabel sidebarTitle = new JLabel("会话 (0)");
    private final JButton createGroupButton = new JButton("+ 建群");
    private final JLabel chatTitleLabel = new JLabel("未选择会话");
    private final JLabel chatSubtitleLabel = new JLabel("请连接服务器并在左侧选择联系人或新建群聊");
    private final JButton groupMembersButton = new JButton("群成员");

    private final JTextArea input = new JTextArea(3, 30);
    private final JButton sendText = new JButton("发送");
    private final JButton sendImage = new JButton("发送图片");
    private final JButton sendFile = new JButton("发送文件");

    private final AtomicBoolean transferring = new AtomicBoolean(false);
    private volatile Socket socket;
    private volatile DataOutputStream out;
    private volatile boolean connected;
    private int clientId;
    private String selfName = "成员";
    private String activeKey;
    private boolean selectNextGroup;

    public ChatClient(String host, String name) {
        super("多人聊天系统 — " + name + " — 计算机网络实验四");
        serverField.setText(host);
        nameField.setText(name);
        setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        setSize(1120, 740);
        setMinimumSize(new Dimension(860, 560));
        setLocationRelativeTo(null);
        addWindowListener(new java.awt.event.WindowAdapter() {
            @Override public void windowClosing(java.awt.event.WindowEvent e) { disconnect(); dispose(); System.exit(0); }
        });

        initEmptyDoc();
        buildUi();
        bindEvents();
        updateControls();
    }

    private void initEmptyDoc() {
        try {
            SimpleAttributeSet titleAttr = new SimpleAttributeSet();
            StyleConstants.setFontSize(titleAttr, 16);
            StyleConstants.setBold(titleAttr, true);
            StyleConstants.setForeground(titleAttr, TEXT_PRIMARY);
            SimpleAttributeSet bodyAttr = new SimpleAttributeSet();
            StyleConstants.setFontSize(bodyAttr, 13);
            StyleConstants.setForeground(bodyAttr, TEXT_MUTED);
            emptyDoc.insertString(0, "欢迎使用多人聊天系统\n\n", titleAttr);
            emptyDoc.insertString(emptyDoc.getLength(),
                    "1. 在顶部填写服务器 IP 与昵称后点击「连接」\n"
                    + "2. 点击左侧任意在线联系人，即可打开独立的一对一私聊窗口\n"
                    + "3. 点击左侧「+ 建群」可勾选多名在线成员组建独立群聊窗口\n"
                    + "4. 每个私聊与群聊窗口的消息、图片、文件记录和未读提醒相互独立", bodyAttr);
        } catch (BadLocationException ignored) { }
    }

    private void buildUi() {
        JPanel root = new JPanel(new BorderLayout());
        setContentPane(root);

        // Top connection bar
        JPanel topBar = new JPanel(new BorderLayout());
        topBar.setBackground(BG_WHITE);
        topBar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, BORDER_COLOR),
                new EmptyBorder(8, 12, 8, 12)));
        JPanel connLeft = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        connLeft.setOpaque(false);
        connLeft.add(new JLabel("服务器："));
        connLeft.add(serverField);
        connLeft.add(new JLabel("昵称："));
        connLeft.add(nameField);
        connLeft.add(connectButton);
        topBar.add(connLeft, BorderLayout.WEST);

        statusLabel.setForeground(TEXT_MUTED);
        topBar.add(statusLabel, BorderLayout.EAST);
        root.add(topBar, BorderLayout.NORTH);

        // Left sidebar: conversation list + create group button
        JPanel sidebar = new JPanel(new BorderLayout());
        sidebar.setPreferredSize(new Dimension(280, 0));
        sidebar.setBackground(BG_SIDEBAR);
        sidebar.setBorder(BorderFactory.createMatteBorder(0, 0, 0, 1, BORDER_COLOR));

        JPanel sideHeader = new JPanel(new BorderLayout(8, 0));
        sideHeader.setBackground(BG_SIDEBAR);
        sideHeader.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, BORDER_COLOR),
                new EmptyBorder(10, 12, 10, 10)));
        sidebarTitle.setFont(sidebarTitle.getFont().deriveFont(Font.BOLD, 13f));
        sidebarTitle.setForeground(TEXT_PRIMARY);
        createGroupButton.setFocusPainted(false);
        sideHeader.add(sidebarTitle, BorderLayout.WEST);
        sideHeader.add(createGroupButton, BorderLayout.EAST);
        sidebar.add(sideHeader, BorderLayout.NORTH);

        conversationList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        conversationList.setBackground(BG_SIDEBAR);
        conversationList.setFixedCellHeight(62);
        conversationList.setCellRenderer(new ConversationRenderer());
        JScrollPane sideScroll = new JScrollPane(conversationList);
        sideScroll.setBorder(null);
        sidebar.add(sideScroll, BorderLayout.CENTER);
        root.add(sidebar, BorderLayout.WEST);

        // Right main chat area
        JPanel rightPanel = new JPanel(new BorderLayout());
        rightPanel.setBackground(BG_WHITE);

        // Chat header
        JPanel chatHeader = new JPanel(new BorderLayout());
        chatHeader.setBackground(BG_WHITE);
        chatHeader.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, BORDER_COLOR),
                new EmptyBorder(10, 16, 10, 16)));
        JPanel headerTitles = new JPanel(new GridLayout(2, 1, 0, 2));
        headerTitles.setOpaque(false);
        chatTitleLabel.setFont(chatTitleLabel.getFont().deriveFont(Font.BOLD, 15f));
        chatTitleLabel.setForeground(TEXT_PRIMARY);
        chatSubtitleLabel.setFont(chatSubtitleLabel.getFont().deriveFont(12f));
        chatSubtitleLabel.setForeground(TEXT_MUTED);
        headerTitles.add(chatTitleLabel);
        headerTitles.add(chatSubtitleLabel);
        chatHeader.add(headerTitles, BorderLayout.CENTER);

        groupMembersButton.setVisible(false);
        groupMembersButton.setFocusPainted(false);
        chatHeader.add(groupMembersButton, BorderLayout.EAST);
        rightPanel.add(chatHeader, BorderLayout.NORTH);

        // Chat history pane
        chatPane.setEditable(false);
        chatPane.setBackground(new Color(250, 251, 252));
        chatPane.setMargin(new Insets(14, 18, 14, 18));
        chatScroll.setBorder(null);
        rightPanel.add(chatScroll, BorderLayout.CENTER);

        // Bottom composer
        JPanel composer = new JPanel(new BorderLayout());
        composer.setBackground(BG_WHITE);
        composer.setBorder(BorderFactory.createMatteBorder(1, 0, 0, 0, BORDER_COLOR));

        JPanel toolbar = new JPanel(new BorderLayout());
        toolbar.setBackground(BG_WHITE);
        toolbar.setBorder(new EmptyBorder(6, 12, 4, 12));
        JPanel toolBtns = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        toolBtns.setOpaque(false);
        sendImage.setFocusPainted(false);
        sendFile.setFocusPainted(false);
        toolBtns.add(sendImage);
        toolBtns.add(sendFile);
        JLabel hintLabel = new JLabel("Enter 发送 · Shift+Enter 换行");
        hintLabel.setFont(hintLabel.getFont().deriveFont(11f));
        hintLabel.setForeground(TEXT_MUTED);
        toolbar.add(toolBtns, BorderLayout.WEST);
        toolbar.add(hintLabel, BorderLayout.EAST);
        composer.add(toolbar, BorderLayout.NORTH);

        input.setLineWrap(true);
        input.setWrapStyleWord(true);
        input.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 14));
        input.setBorder(new EmptyBorder(4, 14, 8, 14));
        JScrollPane inputScroll = new JScrollPane(input);
        inputScroll.setBorder(null);
        composer.add(inputScroll, BorderLayout.CENTER);

        JPanel sendFooter = new JPanel(new FlowLayout(FlowLayout.RIGHT, 12, 8));
        sendFooter.setBackground(BG_WHITE);
        sendText.setPreferredSize(new Dimension(88, 32));
        sendText.setFocusPainted(false);
        sendFooter.add(sendText);
        composer.add(sendFooter, BorderLayout.SOUTH);

        rightPanel.add(composer, BorderLayout.SOUTH);
        root.add(rightPanel, BorderLayout.CENTER);
    }

    private void bindEvents() {
        connectButton.addActionListener(e -> { if (connected) disconnect(); else connect(); });
        createGroupButton.addActionListener(e -> showCreateGroupDialog());
        groupMembersButton.addActionListener(e -> showGroupMembersDialog());

        conversationList.addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                Conversation selected = conversationList.getSelectedValue();
                switchConversation(selected != null ? selected.key : null);
            }
        });

        sendText.addActionListener(e -> sendCurrentText());
        sendImage.addActionListener(e -> chooseAndSend("IMAGE"));
        sendFile.addActionListener(e -> chooseAndSend("FILE"));

        input.addKeyListener(new KeyAdapter() {
            @Override public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    if (e.isShiftDown()) {
                        e.consume();
                        input.replaceSelection("\n");
                    } else {
                        e.consume();
                        sendCurrentText();
                    }
                }
            }
        });
    }

    private void switchConversation(String newKey) {
        if (Objects.equals(activeKey, newKey)) {
            updateHeaderAndControls();
            return;
        }
        if (activeKey != null) {
            Conversation prev = conversations.get(activeKey);
            if (prev != null) prev.draft = input.getText();
        }
        activeKey = newKey;
        Conversation next = activeKey != null ? conversations.get(activeKey) : null;
        if (next != null) {
            next.unread = 0;
            chatPane.setStyledDocument(next.doc);
            input.setText(next.draft);
            scrollChatToBottom();
            conversationList.repaint();
        } else {
            chatPane.setStyledDocument(emptyDoc);
            input.setText("");
        }
        updateHeaderAndControls();
    }

    private Conversation activeConversation() {
        return activeKey != null ? conversations.get(activeKey) : null;
    }

    private void updateHeaderAndControls() {
        Conversation conv = activeConversation();
        if (conv == null) {
            chatTitleLabel.setText(connected ? "选择一个会话开始聊天" : "未连接");
            chatSubtitleLabel.setText(connected
                    ? "点击左侧联系人开始一对一私聊，或点击「+ 建群」创建群聊"
                    : "请在顶部填写服务器地址与昵称后点击「连接」");
            groupMembersButton.setVisible(false);
        } else if (conv.isGroup) {
            chatTitleLabel.setText("[群聊] " + conv.title);
            chatSubtitleLabel.setText("群成员（" + conv.members.size() + "人）：" + formatMembers(conv.members.values()));
            groupMembersButton.setVisible(true);
        } else {
            chatTitleLabel.setText(conv.title);
            chatSubtitleLabel.setText(conv.online ? ("一对一私聊 · 在线 (#" + conv.peerId + ")") : ("一对一私聊 · 已离线 (#" + conv.peerId + ")"));
            groupMembersButton.setVisible(false);
        }
        updateControls();
    }

    private void updateControls() {
        Conversation conv = activeConversation();
        boolean canSend = connected && conv != null && (conv.isGroup || conv.online);
        sendText.setEnabled(canSend);
        sendImage.setEnabled(canSend && !transferring.get());
        sendFile.setEnabled(canSend && !transferring.get());
        createGroupButton.setEnabled(connected);
        connectButton.setText(connected ? "断开" : "连接");
        connectButton.setEnabled(true);
        serverField.setEnabled(!connected);
        nameField.setEnabled(!connected);
        sidebarTitle.setText("会话 (" + conversationModel.size() + ")");
    }

    private void connect() {
        String host = serverField.getText().trim(), name = nameField.getText().trim();
        if (host.isEmpty()) { JOptionPane.showMessageDialog(this, "请输入服务器地址"); return; }
        if (name.isEmpty()) { JOptionPane.showMessageDialog(this, "请输入昵称"); return; }
        selfName = name;
        setTitle("多人聊天系统 — " + name + " — 计算机网络实验四");
        connectButton.setEnabled(false);
        statusLabel.setText("正在连接...");
        statusLabel.setForeground(TEXT_MUTED);
        new Thread(() -> {
            try {
                Socket s = new Socket(host, ChatServerMain.DEFAULT_PORT);
                s.setTcpNoDelay(true);
                DataOutputStream writer = new DataOutputStream(new BufferedOutputStream(s.getOutputStream()));
                write(writer, Protocol.JOIN, p -> Protocol.text(p, name));
                socket = s;
                out = writer;
                connected = true;
                onEdt(() -> {
                    statusLabel.setText("● 已连接 " + s.getRemoteSocketAddress());
                    statusLabel.setForeground(ACCENT_GREEN.darker());
                    updateHeaderAndControls();
                });
                new Thread(() -> {
                    try {
                        readLoop(new DataInputStream(new BufferedInputStream(s.getInputStream())));
                    } catch (Throwable ex) {
                        if (connected) {
                            onEdt(() -> {
                                disconnect();
                                statusLabel.setText("○ 连接已断开：" + ex.getMessage());
                                statusLabel.setForeground(UNREAD_RED);
                            });
                        }
                    }
                }, "chat-reader").start();
            } catch (Exception ex) {
                onEdt(() -> {
                    statusLabel.setText("○ 连接失败：" + ex.getMessage());
                    statusLabel.setForeground(UNREAD_RED);
                    connectButton.setEnabled(true);
                });
            }
        }, "chat-connector").start();
    }

    void disconnect() {
        boolean wasConnected = connected;
        connected = false;
        try { if (socket != null) socket.close(); } catch (IOException ignored) { }
        out = null;
        socket = null;
        incoming.clear();
        onEdt(() -> {
            onlinePeers.clear();
            conversations.clear();
            conversationModel.clear();
            activeKey = null;
            chatPane.setStyledDocument(emptyDoc);
            input.setText("");
            if (wasConnected || !statusLabel.getText().startsWith("○ 连接")) {
                statusLabel.setText("○ 未连接");
                statusLabel.setForeground(TEXT_MUTED);
            }
            updateHeaderAndControls();
        });
    }

    private void showCreateGroupDialog() {
        if (!connected) return;
        List<Map.Entry<Integer, String>> candidates = new ArrayList<>();
        for (Map.Entry<Integer, String> entry : onlinePeers.entrySet()) {
            if (entry.getKey() != clientId) candidates.add(entry);
        }
        if (candidates.isEmpty()) {
            JOptionPane.showMessageDialog(this, "当前没有其他在线成员，至少需要 1 名其他在线成员才能建群。");
            return;
        }

        JDialog dialog = new JDialog(this, "新建群聊", true);
        dialog.setSize(360, 420);
        dialog.setLocationRelativeTo(this);
        dialog.setLayout(new BorderLayout(8, 8));

        JPanel top = new JPanel(new BorderLayout(6, 6));
        top.setBorder(new EmptyBorder(12, 12, 4, 12));
        top.add(new JLabel("群聊名称（留空则自动生成）："), BorderLayout.NORTH);
        JTextField groupNameField = new JTextField();
        top.add(groupNameField, BorderLayout.CENTER);
        dialog.add(top, BorderLayout.NORTH);

        JPanel listPanel = new JPanel();
        listPanel.setLayout(new BoxLayout(listPanel, BoxLayout.Y_AXIS));
        listPanel.setBackground(BG_WHITE);
        List<JCheckBox> checks = new ArrayList<>();
        List<Integer> checkIds = new ArrayList<>();
        for (Map.Entry<Integer, String> entry : candidates) {
            JCheckBox box = new JCheckBox(entry.getValue() + " (#" + entry.getKey() + ")");
            box.setBackground(BG_WHITE);
            box.setBorder(new EmptyBorder(6, 8, 6, 8));
            checks.add(box);
            checkIds.add(entry.getKey());
            listPanel.add(box);
        }
        JScrollPane scroll = new JScrollPane(listPanel);
        scroll.setBorder(BorderFactory.createTitledBorder("选择群成员"));
        JPanel centerWrap = new JPanel(new BorderLayout());
        centerWrap.setBorder(new EmptyBorder(0, 12, 0, 12));
        centerWrap.add(scroll, BorderLayout.CENTER);
        dialog.add(centerWrap, BorderLayout.CENTER);

        JPanel footer = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 10));
        JButton cancel = new JButton("取消");
        JButton ok = new JButton("创建群聊");
        cancel.addActionListener(e -> dialog.dispose());
        ok.addActionListener(e -> {
            List<Integer> selected = new ArrayList<>();
            for (int i = 0; i < checks.size(); i++) {
                if (checks.get(i).isSelected()) selected.add(checkIds.get(i));
            }
            if (selected.isEmpty()) {
                JOptionPane.showMessageDialog(dialog, "请至少勾选 1 名群成员");
                return;
            }
            String groupName = groupNameField.getText().trim();
            selectNextGroup = true;
            DataOutputStream writer = out;
            new Thread(() -> {
                try {
                    write(writer, Protocol.GROUP_CREATE, p -> {
                        Protocol.text(p, groupName);
                        Protocol.targets(p, selected);
                    });
                } catch (RuntimeException ex) {
                    onEdt(() -> JOptionPane.showMessageDialog(this, "创建群聊失败：" + ex.getMessage()));
                }
            }, "chat-group-create").start();
            dialog.dispose();
        });
        footer.add(cancel);
        footer.add(ok);
        dialog.add(footer, BorderLayout.SOUTH);
        dialog.setVisible(true);
    }

    private void showGroupMembersDialog() {
        Conversation conv = activeConversation();
        if (conv == null || !conv.isGroup) return;
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<Integer, String> entry : conv.members.entrySet()) {
            sb.append("• ").append(entry.getValue()).append(" (#").append(entry.getKey()).append(")");
            if (entry.getKey() == clientId) sb.append("  [我]");
            sb.append("\n");
        }
        JOptionPane.showMessageDialog(this, sb.toString(), "群成员（" + conv.members.size() + "人）", JOptionPane.INFORMATION_MESSAGE);
    }

    private static void write(DataOutputStream writer, int type, Protocol.PacketWriter body) {
        try { synchronized (writer) { Protocol.write(writer, type, body); } }
        catch (IOException e) { throw new RuntimeException(e); }
    }

    private void sendCurrentText() {
        Conversation conv = activeConversation();
        if (!connected || conv == null) return;
        String text = input.getText();
        if (text == null || text.trim().isEmpty()) return;
        if (!conv.isGroup && !conv.online) {
            JOptionPane.showMessageDialog(this, "对方已离线，无法发送消息");
            return;
        }
        DataOutputStream writer = out;
        if (conv.isGroup) {
            final String groupId = conv.groupId;
            new Thread(() -> {
                try { write(writer, Protocol.GROUP_TEXT, p -> { Protocol.text(p, groupId); Protocol.text(p, text); }); }
                catch (RuntimeException ex) { onEdt(() -> statusLabel.setText("发送失败：" + ex.getMessage())); }
            }, "chat-text-send").start();
        } else {
            final List<Integer> ids = Collections.singletonList(conv.peerId);
            new Thread(() -> {
                try { write(writer, Protocol.TEXT, p -> { Protocol.targets(p, ids); Protocol.text(p, text); }); }
                catch (RuntimeException ex) { onEdt(() -> statusLabel.setText("发送失败：" + ex.getMessage())); }
            }, "chat-text-send").start();
        }
        input.setText("");
        conv.draft = "";
        appendMessage(conv, clientId, "我", text, true);
    }

    /** 兼容旧测试调用：向指定名称列表发送文本。 */
    void sendTextNow(String text, List<String> names) {
        if (!connected) { JOptionPane.showMessageDialog(this, "请先连接服务器"); return; }
        if (text == null || text.trim().isEmpty()) { JOptionPane.showMessageDialog(this, "请输入文字"); return; }
        List<Integer> ids = resolvePeerIds(names);
        DataOutputStream writer = out;
        new Thread(() -> {
            try { write(writer, Protocol.TEXT, p -> { Protocol.targets(p, ids); Protocol.text(p, text); }); }
            catch (RuntimeException ex) { onEdt(() -> statusLabel.setText("发送失败：" + ex.getMessage())); }
        }).start();
        if (ids.size() == 1) {
            Conversation conv = ensurePrivateConversation(ids.get(0), onlinePeers.get(ids.get(0)), true);
            appendMessage(conv, clientId, "我", text, true);
        }
    }

    private List<Integer> resolvePeerIds(List<String> names) {
        List<Integer> ids = new ArrayList<>();
        for (String name : names) {
            Integer found = null;
            for (Map.Entry<Integer, String> e : onlinePeers.entrySet()) {
                if (e.getValue().equals(name)) { found = e.getKey(); break; }
            }
            if (found == null) throw new IllegalArgumentException("接收者已离线: " + name);
            ids.add(found);
        }
        if (ids.isEmpty()) throw new IllegalArgumentException("请先选择接收者");
        return ids;
    }

    private void chooseAndSend(String kind) {
        Conversation conv = activeConversation();
        if (!connected || conv == null) { JOptionPane.showMessageDialog(this, "请先选择会话"); return; }
        if (!conv.isGroup && !conv.online) { JOptionPane.showMessageDialog(this, "对方已离线"); return; }
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle(kind.equals("IMAGE") ? "选择图片" : "选择文件");
        if (kind.equals("IMAGE")) chooser.setFileFilter(new FileNameExtensionFilter("图片文件", "jpg", "jpeg", "png", "gif", "bmp"));
        if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) return;
        sendFileToConversation(chooser.getSelectedFile().toPath(), conv, kind);
    }

    /** 兼容旧测试调用：向指定名称列表发送文件。 */
    void sendFileNow(Path path, List<String> names, String kind) {
        if (!connected) { JOptionPane.showMessageDialog(this, "请先连接服务器"); return; }
        if (!transferring.compareAndSet(false, true)) { JOptionPane.showMessageDialog(this, "当前已有文件正在发送"); return; }
        try {
            List<Integer> ids = resolvePeerIds(names);
            updateControls();
            Conversation conv = ids.size() == 1 ? ensurePrivateConversation(ids.get(0), onlinePeers.get(ids.get(0)), true) : null;
            new Thread(() -> sendFileWorker(path, conv, ids, null, kind), "chat-sender").start();
        } catch (IllegalArgumentException ex) {
            transferring.set(false); updateControls(); JOptionPane.showMessageDialog(this, ex.getMessage());
        }
    }

    private void sendFileToConversation(Path path, Conversation conv, String kind) {
        if (!transferring.compareAndSet(false, true)) {
            JOptionPane.showMessageDialog(this, "当前已有文件正在发送");
            return;
        }
        updateControls();
        if (conv.isGroup) {
            new Thread(() -> sendFileWorker(path, conv, null, conv.groupId, kind), "chat-sender").start();
        } else {
            List<Integer> ids = Collections.singletonList(conv.peerId);
            new Thread(() -> sendFileWorker(path, conv, ids, null, kind), "chat-sender").start();
        }
    }

    private void sendFileWorker(Path path, Conversation conv, List<Integer> targetIds, String groupId, String kind) {
        ProgressMonitor monitor = null;
        try {
            final long size = Files.size(path);
            if (size > Protocol.MAX_FILE_SIZE || (kind.equals("IMAGE") && size > 20L * 1024 * 1024)) throw new IOException("文件大小超限");
            int chunks = (int) ((size + Protocol.CHUNK_SIZE - 1) / Protocol.CHUNK_SIZE);
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            try (InputStream in = Files.newInputStream(path)) {
                byte[] buffer = new byte[Protocol.CHUNK_SIZE]; int read;
                while ((read = in.read(buffer)) != -1) digest.update(buffer, 0, read);
            }
            String sha = hex(digest.digest());
            String transferId = UUID.randomUUID().toString();
            final ProgressMonitor[] holder = new ProgressMonitor[1];
            onEdt(() -> {
                holder[0] = new ProgressMonitor(this, "正在发送 " + path.getFileName(), "0%", 0, (int) size);
                holder[0].setMillisToDecideToPopup(0); holder[0].setMillisToPopup(0); holder[0].setProgress(0);
            });
            final ProgressMonitor currentMonitor = waitMonitor(holder);
            monitor = currentMonitor;
            DataOutputStream writer = out;
            if (groupId != null) {
                write(writer, Protocol.GROUP_FILE_HEADER, p -> {
                    Protocol.text(p, groupId); Protocol.text(p, transferId); Protocol.text(p, kind);
                    Protocol.text(p, path.getFileName().toString()); p.writeLong(size); p.writeInt(chunks); Protocol.text(p, sha);
                });
            } else {
                write(writer, Protocol.FILE_HEADER, p -> {
                    Protocol.text(p, transferId); Protocol.targets(p, targetIds); Protocol.text(p, kind);
                    Protocol.text(p, path.getFileName().toString()); p.writeLong(size); p.writeInt(chunks); Protocol.text(p, sha);
                });
            }
            try (InputStream in = Files.newInputStream(path)) {
                byte[] buffer = new byte[Protocol.CHUNK_SIZE]; long sent = 0; int seq = 0, read;
                while ((read = in.read(buffer)) != -1) {
                    byte[] data = Arrays.copyOf(buffer, read);
                    final int currentSeq = seq;
                    write(writer, Protocol.FILE_CHUNK, p -> { Protocol.text(p, transferId); p.writeInt(currentSeq); Protocol.bytes(p, data); });
                    sent += read; seq++;
                    final long current = sent;
                    onEdt(() -> updateMonitor(currentMonitor, (int) current));
                    long delay = Long.getLong("chat.chunkDelayMs", 0L);
                    if (delay > 0) Thread.sleep(delay);
                }
            }
            write(writer, Protocol.FILE_END, p -> Protocol.text(p, transferId));
            onEdt(() -> {
                currentMonitor.setProgress((int) size);
                currentMonitor.close();
                if (conv != null) {
                    if (kind.equals("IMAGE")) {
                        appendOutgoingImage(conv, path);
                    } else {
                        appendSystem(conv, "已发送文件：" + path.getFileName() + "（" + size + " 字节）", true);
                    }
                }
            });
        } catch (Exception ex) {
            final ProgressMonitor failed = monitor;
            onEdt(() -> {
                if (failed != null) failed.close();
                statusLabel.setText("发送失败：" + ex.getMessage());
            });
        } finally {
            transferring.set(false);
            onEdt(this::updateControls);
        }
    }

    private static ProgressMonitor waitMonitor(ProgressMonitor[] holder) throws Exception {
        long deadline = System.currentTimeMillis() + 3000;
        while (holder[0] == null && System.currentTimeMillis() < deadline) Thread.sleep(20);
        if (holder[0] == null) throw new IOException("进度窗口创建失败");
        return holder[0];
    }

    private void readLoop(DataInputStream in) throws IOException {
        while (connected) {
            Protocol.Frame frame = Protocol.read(in);
            switch (frame.type()) {
                case Protocol.WELCOME: {
                    clientId = frame.fields().readInt();
                    onEdt(() -> statusLabel.setText("● 已连接 · 我是 " + selfName + " (#" + clientId + ")"));
                    break;
                }
                case Protocol.PRESENCE: {
                    int count = frame.fields().readInt();
                    if (count < 0 || count > 50) throw new IOException("在线人数非法");
                    Map<Integer, String> update = new LinkedHashMap<>();
                    for (int i = 0; i < count; i++) {
                        int id = frame.fields().readInt();
                        update.put(id, Protocol.text(frame.fields()));
                    }
                    onEdt(() -> applyPresence(update));
                    break;
                }
                case Protocol.GROUP_INFO: {
                    String groupId = Protocol.text(frame.fields());
                    String groupName = Protocol.text(frame.fields());
                    int count = frame.fields().readInt();
                    if (count < 0 || count > 50) throw new IOException("群成员数量非法");
                    LinkedHashMap<Integer, String> members = new LinkedHashMap<>();
                    for (int i = 0; i < count; i++) {
                        int mid = frame.fields().readInt();
                        members.put(mid, Protocol.text(frame.fields()));
                    }
                    onEdt(() -> applyGroupInfo(groupId, groupName, members));
                    break;
                }
                case Protocol.DELIVER_TEXT: {
                    int senderId = frame.fields().readInt();
                    String sender = Protocol.text(frame.fields());
                    String text = Protocol.text(frame.fields());
                    onEdt(() -> {
                        Conversation conv = ensurePrivateConversation(senderId, stripId(sender), true);
                        appendMessage(conv, senderId, sender, text, false);
                    });
                    break;
                }
                case Protocol.DELIVER_GROUP_TEXT: {
                    String groupId = Protocol.text(frame.fields());
                    int senderId = frame.fields().readInt();
                    String sender = Protocol.text(frame.fields());
                    String text = Protocol.text(frame.fields());
                    onEdt(() -> {
                        Conversation conv = ensureGroupConversation(groupId, "群聊 " + groupId);
                        appendMessage(conv, senderId, sender, text, false);
                    });
                    break;
                }
                case Protocol.DELIVER_FILE_HEADER:
                    handleFileHeader(frame.fields(), false);
                    break;
                case Protocol.DELIVER_GROUP_FILE_HEADER:
                    handleFileHeader(frame.fields(), true);
                    break;
                case Protocol.DELIVER_FILE_CHUNK:
                    handleFileChunk(frame.fields());
                    break;
                case Protocol.DELIVER_FILE_END:
                    handleFileEnd(frame.fields());
                    break;
                case Protocol.ERROR: {
                    String message = Protocol.text(frame.fields());
                    onEdt(() -> JOptionPane.showMessageDialog(this, message));
                    break;
                }
                default:
                    throw new IOException("未知服务器报文");
            }
        }
    }

    private void applyPresence(Map<Integer, String> update) {
        onlinePeers.clear();
        onlinePeers.putAll(update);

        for (Map.Entry<Integer, String> entry : update.entrySet()) {
            int pid = entry.getKey();
            if (pid == clientId) continue;
            ensurePrivateConversation(pid, entry.getValue(), true);
        }
        Iterator<Map.Entry<String, Conversation>> it = conversations.entrySet().iterator();
        while (it.hasNext()) {
            Conversation conv = it.next().getValue();
            if (!conv.isGroup && !update.containsKey(conv.peerId)) {
                if (conv.hasMessages) {
                    conv.online = false;
                    if (!conv.lastPreview.startsWith("[已离线]")) {
                        conv.lastPreview = "[已离线] " + conv.lastPreview;
                    }
                } else {
                    if (Objects.equals(activeKey, conv.key)) switchConversation(null);
                    it.remove();
                }
            }
        }
        refreshConversationList();
        updateHeaderAndControls();
    }

    private void applyGroupInfo(String groupId, String groupName, LinkedHashMap<Integer, String> members) {
        String key = "group:" + groupId;
        boolean brandNew = !conversations.containsKey(key);
        Conversation conv = ensureGroupConversation(groupId, groupName);
        conv.title = groupName;
        conv.members.clear();
        conv.members.putAll(members);
        if (brandNew) {
            conv.lastActivity = System.currentTimeMillis();
            appendSystem(conv, "群聊「" + groupName + "」已创建（" + members.size() + "人：" + formatMembers(members.values()) + "）", false);
        }
        refreshConversationList();
        if (brandNew && selectNextGroup) {
            selectNextGroup = false;
            conversationList.setSelectedValue(conv, true);
            switchConversation(conv.key);
        } else {
            updateHeaderAndControls();
        }
    }

    private Conversation ensurePrivateConversation(int peerId, String peerName, boolean isOnline) {
        String key = "user:" + peerId;
        Conversation conv = conversations.get(key);
        if (conv == null) {
            conv = new Conversation(key, false, peerId, null, peerName != null ? peerName : ("成员#" + peerId));
            conv.online = isOnline;
            conv.lastPreview = isOnline ? ("在线 · #" + peerId) : "已离线";
            conversations.put(key, conv);
            refreshConversationList();
        } else {
            if (peerName != null && !peerName.isEmpty()) conv.title = peerName;
            conv.online = isOnline;
            if (!conv.hasMessages) conv.lastPreview = isOnline ? ("在线 · #" + peerId) : "已离线";
        }
        return conv;
    }

    private Conversation ensureGroupConversation(String groupId, String groupName) {
        String key = "group:" + groupId;
        Conversation conv = conversations.get(key);
        if (conv == null) {
            conv = new Conversation(key, true, -1, groupId, groupName);
            conv.lastPreview = "群聊已就绪";
            conversations.put(key, conv);
            refreshConversationList();
        }
        return conv;
    }

    private void refreshConversationList() {
        List<Conversation> ordered = new ArrayList<>(conversations.values());
        ordered.sort((a, b) -> {
            if (a.lastActivity != b.lastActivity) return Long.compare(b.lastActivity, a.lastActivity);
            if (a.isGroup != b.isGroup) return a.isGroup ? -1 : 1;
            return Integer.compare(a.peerId, b.peerId);
        });
        Conversation current = activeConversation();
        conversationModel.clear();
        for (Conversation c : ordered) conversationModel.addElement(c);
        if (current != null && conversations.containsKey(current.key)) {
            conversationList.setSelectedValue(current, true);
        }
        sidebarTitle.setText("会话 (" + conversationModel.size() + ")");
    }

    private void handleFileHeader(DataInputStream in, boolean isGroup) throws IOException {
        String groupId = isGroup ? Protocol.text(in) : null;
        int senderId = in.readInt(); String sender = Protocol.text(in); String transferId = Protocol.text(in);
        String kind = Protocol.text(in); String filename = Protocol.text(in); long size = in.readLong();
        int chunks = in.readInt(); String sha = Protocol.text(in);
        Path dir = Paths.get("received-files", "client-" + clientId).toAbsolutePath(); Files.createDirectories(dir);
        String safe = Paths.get(filename).getFileName().toString().replaceAll("[^0-9A-Za-z._\\-\\u4e00-\\u9fff]", "_");
        if (safe.trim().isEmpty()) safe = "file";
        Path part = dir.resolve(safe + "." + transferId + ".part");
        final long fileSize = size;
        final String safeName = safe;
        final String convKey = isGroup ? ("group:" + groupId) : ("user:" + senderId);
        Incoming receive = new Incoming(convKey, isGroup, groupId, senderId, sender, kind, safe, size, chunks, sha, part,
                Files.newOutputStream(part, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING), sha256());
        ProgressMonitor[] holder = new ProgressMonitor[1];
        onEdt(() -> {
            Conversation conv = isGroup
                    ? ensureGroupConversation(groupId, "群聊 " + groupId)
                    : ensurePrivateConversation(senderId, stripId(sender), true);
            holder[0] = new ProgressMonitor(this, "正在接收 " + safeName, "0%", 0, (int) fileSize);
            holder[0].setMillisToDecideToPopup(0); holder[0].setMillisToPopup(0); holder[0].setProgress(0);
            appendSystem(conv, sender + " 发来" + (kind.equals("IMAGE") ? "图片" : "文件") + "：" + safeName + "（" + fileSize + " 字节）", false);
        });
        receive.monitor = waitMonitorQuiet(holder);
        incoming.put(transferId, receive);
    }

    private void handleFileChunk(DataInputStream in) throws IOException {
        String transferId = Protocol.text(in); int seq = in.readInt(); byte[] data = Protocol.bytes(in);
        Incoming receive = incoming.get(transferId);
        if (receive == null) throw new IOException("未知接收会话");
        receive.out.write(data); receive.digest.update(data); receive.received += data.length;
        if (seq != receive.nextSeq) throw new IOException("分块顺序错误");
        receive.nextSeq++;
        final int value = (int) receive.received;
        onEdt(() -> updateMonitor(receive.monitor, value));
    }

    private void handleFileEnd(DataInputStream in) throws IOException {
        String transferId = Protocol.text(in); Incoming receive = incoming.remove(transferId);
        if (receive == null) throw new IOException("未知接收会话");
        receive.out.close();
        String actual = hex(receive.digest.digest());
        if (!actual.equalsIgnoreCase(receive.sha)) throw new IOException("文件 SHA-256 校验失败");
        Path dir = receive.part.getParent(); Path target = dir.resolve(receive.filename);
        int n = 1; while (Files.exists(target)) target = dir.resolve(n++ + "_" + receive.filename);
        final Path saved = target;
        Files.move(receive.part, target, StandardCopyOption.REPLACE_EXISTING);
        onEdt(() -> {
            receive.monitor.setProgress((int) receive.size);
            receive.monitor.close();
            Conversation conv = receive.isGroup
                    ? ensureGroupConversation(receive.groupId, "群聊 " + receive.groupId)
                    : ensurePrivateConversation(receive.senderId, stripId(receive.sender), true);
            if (receive.kind.equals("IMAGE")) {
                appendIncomingImage(conv, receive.sender, saved);
            } else {
                appendSystem(conv, receive.sender + " 发来文件已保存：" + saved, false);
                conv.lastPreview = (conv.isGroup ? receive.sender + ": " : "") + "[文件] " + saved.getFileName();
                onConversationActivity(conv, false);
            }
        });
    }

    private void appendMessage(Conversation conv, int senderId, String senderName, String text, boolean isSelf) {
        String time = java.time.LocalTime.now().withNano(0).toString();
        StyledDocument doc = conv.doc;
        try {
            SimpleAttributeSet headerAttr = new SimpleAttributeSet();
            StyleConstants.setBold(headerAttr, true);
            StyleConstants.setFontSize(headerAttr, 12);
            StyleConstants.setForeground(headerAttr, isSelf ? ACCENT_GREEN.darker() : ACCENT_BLUE);

            SimpleAttributeSet bodyAttr = new SimpleAttributeSet();
            StyleConstants.setFontSize(bodyAttr, 14);
            StyleConstants.setForeground(bodyAttr, TEXT_PRIMARY);

            String label = isSelf ? ("我  " + time + "\n") : (senderName + "  " + time + "\n");
            doc.insertString(doc.getLength(), label, headerAttr);
            doc.insertString(doc.getLength(), text + "\n\n", bodyAttr);
        } catch (BadLocationException ignored) { }
        conv.lastPreview = (isSelf ? "我: " : (conv.isGroup ? stripId(senderName) + ": " : "")) + text.replace('\n', ' ');
        onConversationActivity(conv, isSelf);
    }

    private void appendSystem(Conversation conv, String text, boolean isSelf) {
        StyledDocument doc = conv.doc;
        SimpleAttributeSet attr = new SimpleAttributeSet();
        StyleConstants.setFontSize(attr, 12);
        StyleConstants.setForeground(attr, TEXT_MUTED);
        try {
            doc.insertString(doc.getLength(), "[系统 " + java.time.LocalTime.now().withNano(0) + "] " + text + "\n\n", attr);
        } catch (BadLocationException ignored) { }
        conv.lastPreview = text;
        onConversationActivity(conv, isSelf);
    }

    private void appendIncomingImage(Conversation conv, String sender, Path path) {
        appendImageIntoDoc(conv, sender + "  " + java.time.LocalTime.now().withNano(0) + "  发送图片：" + path.getFileName(), path, false);
    }

    private void appendOutgoingImage(Conversation conv, Path path) {
        appendImageIntoDoc(conv, "我  " + java.time.LocalTime.now().withNano(0) + "  发送图片：" + path.getFileName(), path, true);
    }

    private void appendImageIntoDoc(Conversation conv, String headerText, Path path, boolean isSelf) {
        try {
            BufferedImage image = ImageIO.read(path.toFile());
            if (image == null) throw new IOException("无法解码图片");
            int width = Math.min(240, image.getWidth());
            int height = Math.max(1, Math.round((float) width * image.getHeight() / image.getWidth()));
            ImageIcon icon = new ImageIcon(image.getScaledInstance(width, height, Image.SCALE_SMOOTH));
            StyledDocument doc = conv.doc;
            SimpleAttributeSet headerAttr = new SimpleAttributeSet();
            StyleConstants.setBold(headerAttr, true);
            StyleConstants.setFontSize(headerAttr, 12);
            StyleConstants.setForeground(headerAttr, isSelf ? ACCENT_GREEN.darker() : ACCENT_BLUE);
            doc.insertString(doc.getLength(), headerText + "\n", headerAttr);

            SimpleAttributeSet iconAttr = new SimpleAttributeSet();
            StyleConstants.setIcon(iconAttr, icon);
            doc.insertString(doc.getLength(), " ", iconAttr);
            doc.insertString(doc.getLength(), "\n\n", null);
            conv.lastPreview = (isSelf ? "我: " : "") + "[图片] " + path.getFileName();
            onConversationActivity(conv, isSelf);
        } catch (Exception ex) {
            appendSystem(conv, "图片显示失败：" + ex.getMessage(), isSelf);
        }
    }

    private void onConversationActivity(Conversation conv, boolean isSelf) {
        conv.hasMessages = true;
        conv.lastActivity = System.currentTimeMillis();
        if (Objects.equals(activeKey, conv.key)) {
            conv.unread = 0;
            scrollChatToBottom();
        } else if (!isSelf) {
            conv.unread++;
        }
        refreshConversationList();
    }

    private void scrollChatToBottom() {
        SwingUtilities.invokeLater(() -> {
            StyledDocument doc = chatPane.getStyledDocument();
            chatPane.setCaretPosition(doc.getLength());
        });
    }

    private static String stripId(String display) {
        if (display == null) return "";
        int idx = display.lastIndexOf('#');
        return idx > 0 ? display.substring(0, idx) : display;
    }

    private static String formatMembers(Collection<String> names) {
        StringBuilder sb = new StringBuilder();
        for (String n : names) {
            if (sb.length() > 0) sb.append("、");
            sb.append(n);
        }
        return sb.toString();
    }

    private static MessageDigest sha256() throws IOException {
        try { return MessageDigest.getInstance("SHA-256"); }
        catch (java.security.NoSuchAlgorithmException ex) { throw new IOException(ex); }
    }
    private static ProgressMonitor waitMonitorQuiet(ProgressMonitor[] holder) {
        try { return waitMonitor(holder); } catch (Exception e) { throw new RuntimeException(e); }
    }
    private static void updateMonitor(ProgressMonitor monitor, int value) {
        if (monitor != null) {
            int percent = monitor.getMaximum() == 0 ? 100 : (int) (value * 100L / monitor.getMaximum());
            monitor.setNote(percent + "%"); monitor.setProgress(value);
        }
    }
    private static String hex(byte[] bytes) { StringBuilder b = new StringBuilder(); for (byte x : bytes) b.append(String.format("%02x", x)); return b.toString(); }
    private static void onEdt(Runnable r) { SwingUtilities.invokeLater(r); }

    private static final class Conversation {
        final String key;
        final boolean isGroup;
        final int peerId;
        final String groupId;
        String title;
        boolean online;
        final LinkedHashMap<Integer, String> members = new LinkedHashMap<>();
        final DefaultStyledDocument doc = new DefaultStyledDocument();
        String lastPreview = "";
        String draft = "";
        int unread;
        boolean hasMessages;
        long lastActivity;

        Conversation(String key, boolean isGroup, int peerId, String groupId, String title) {
            this.key = key; this.isGroup = isGroup; this.peerId = peerId; this.groupId = groupId; this.title = title;
        }
        @Override public String toString() { return title; }
    }

    private static final class ConversationRenderer extends JPanel implements ListCellRenderer<Conversation> {
        private final AvatarBadge avatar = new AvatarBadge();
        private final JLabel titleLabel = new JLabel();
        private final JLabel previewLabel = new JLabel();
        private final JLabel unreadLabel = new JLabel();

        ConversationRenderer() {
            setLayout(new BorderLayout(10, 0));
            setBorder(new EmptyBorder(8, 12, 8, 12));
            JPanel textPanel = new JPanel(new GridLayout(2, 1, 0, 3));
            textPanel.setOpaque(false);
            titleLabel.setFont(titleLabel.getFont().deriveFont(Font.BOLD, 13.5f));
            previewLabel.setFont(previewLabel.getFont().deriveFont(11.5f));
            textPanel.add(titleLabel);
            textPanel.add(previewLabel);

            unreadLabel.setOpaque(true);
            unreadLabel.setBackground(UNREAD_RED);
            unreadLabel.setForeground(Color.WHITE);
            unreadLabel.setFont(unreadLabel.getFont().deriveFont(Font.BOLD, 11f));
            unreadLabel.setBorder(new EmptyBorder(2, 7, 2, 7));
            unreadLabel.setHorizontalAlignment(SwingConstants.CENTER);

            JPanel rightWrap = new JPanel(new GridBagLayout());
            rightWrap.setOpaque(false);
            rightWrap.add(unreadLabel);

            add(avatar, BorderLayout.WEST);
            add(textPanel, BorderLayout.CENTER);
            add(rightWrap, BorderLayout.EAST);
        }

        @Override
        public Component getListCellRendererComponent(JList<? extends Conversation> list, Conversation value,
                                                      int index, boolean isSelected, boolean cellHasFocus) {
            setBackground(isSelected ? BG_SELECTED : BG_SIDEBAR);
            avatar.configure(value);
            titleLabel.setText(value.isGroup ? ("[群] " + value.title + " (" + value.members.size() + ")") : value.title);
            titleLabel.setForeground(TEXT_PRIMARY);
            previewLabel.setText(value.lastPreview);
            previewLabel.setForeground(TEXT_MUTED);
            unreadLabel.setVisible(value.unread > 0);
            if (value.unread > 0) unreadLabel.setText(value.unread > 99 ? "99+" : String.valueOf(value.unread));
            return this;
        }
    }

    private static final class AvatarBadge extends JComponent {
        private Color bg = ACCENT_BLUE;
        private String letter = "?";

        AvatarBadge() { setPreferredSize(new Dimension(38, 38)); }

        void configure(Conversation conv) {
            if (conv.isGroup) {
                bg = ACCENT_GREEN;
                letter = "群";
            } else {
                bg = conv.online ? ACCENT_BLUE : new Color(156, 163, 175);
                String t = conv.title != null ? conv.title.trim() : "";
                letter = t.isEmpty() ? "?" : t.substring(0, 1).toUpperCase();
            }
        }

        @Override protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(bg);
            g2.fillRoundRect(0, 2, 36, 36, 10, 10);
            g2.setColor(Color.WHITE);
            g2.setFont(getFont().deriveFont(Font.BOLD, 15f));
            FontMetrics fm = g2.getFontMetrics();
            int x = (36 - fm.stringWidth(letter)) / 2;
            int y = 2 + (36 - fm.getHeight()) / 2 + fm.getAscent();
            g2.drawString(letter, x, y);
            g2.dispose();
        }
    }

    private static class Incoming {
        final String convKey; final boolean isGroup; final String groupId;
        final int senderId; final String sender, kind, filename, sha; final long size; final int chunks;
        final Path part; final OutputStream out; final MessageDigest digest; ProgressMonitor monitor;
        long received; int nextSeq;
        Incoming(String convKey, boolean isGroup, String groupId, int senderId, String sender, String kind,
                 String filename, long size, int chunks, String sha, Path part, OutputStream out, MessageDigest digest) {
            this.convKey=convKey; this.isGroup=isGroup; this.groupId=groupId;
            this.senderId=senderId; this.sender=sender; this.kind=kind; this.filename=filename; this.size=size;
            this.chunks=chunks; this.sha=sha; this.part=part; this.out=out; this.digest=digest;
        }
    }

    public static void main(String[] args) {
        try { UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName()); } catch (Exception ignored) { }
        String host = args.length > 0 ? args[0] : "127.0.0.1", name = args.length > 1 ? args[1] : "成员";
        SwingUtilities.invokeLater(() -> new ChatClient(host, name).setVisible(true));
    }
}
