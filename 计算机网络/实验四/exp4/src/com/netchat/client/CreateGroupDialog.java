package com.netchat.client;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.border.EmptyBorder;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.util.ArrayList;
import java.util.List;

/**
 * 创建群组对话框：强制要求从在线列表中勾选至少 2 位其他成员（满足组通信规范，杜绝全员广播）。
 */
public final class CreateGroupDialog extends JDialog {
    private final JTextField nameField = new JTextField();
    private final List<JCheckBox> checkBoxes = new ArrayList<>();
    private final JLabel countHint = new JLabel("已选择 0 位其他成员（组通信至少需选择 2 位）");
    private final JButton confirmBtn = UiTheme.primaryButton("确认创建群组");

    private boolean confirmed = false;
    private String groupName;
    private List<String> selectedMembers = new ArrayList<>();

    public CreateGroupDialog(JFrame owner, String currentUser, List<String> onlineOthers) {
        super(owner, "发起群组通信 — 选择在线成员", true);
        setSize(420, 400);
        setLocationRelativeTo(owner);
        getContentPane().setBackground(Color.WHITE);
        setLayout(new BorderLayout(0, 10));

        JPanel top = new JPanel(new BorderLayout(0, 6));
        top.setBackground(UiTheme.HEADER_DARK);
        top.setBorder(new EmptyBorder(12, 16, 12, 16));
        JLabel title = new JLabel("创建专属多人群组");
        title.setFont(UiTheme.FONT_SUBTITLE);
        title.setForeground(Color.WHITE);
        JLabel desc = new JLabel("创建者：" + currentUser + "  |  仅群内成员可收发本群文字、图片与文件");
        desc.setFont(UiTheme.FONT_SMALL);
        desc.setForeground(new Color(0xCB, 0xD5, 0xE1));
        top.add(title, BorderLayout.NORTH);
        top.add(desc, BorderLayout.SOUTH);
        add(top, BorderLayout.NORTH);

        JPanel center = new JPanel(new BorderLayout(0, 10));
        center.setBackground(Color.WHITE);
        center.setBorder(new EmptyBorder(6, 16, 6, 16));

        JPanel nameRow = new JPanel(new BorderLayout(8, 0));
        nameRow.setOpaque(false);
        JLabel nameLbl = new JLabel("群组名称:");
        nameLbl.setFont(UiTheme.FONT_BOLD);
        nameField.setFont(UiTheme.FONT_BODY);
        nameField.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(UiTheme.BORDER),
                new EmptyBorder(6, 8, 6, 8)));
        nameRow.add(nameLbl, BorderLayout.WEST);
        nameRow.add(nameField, BorderLayout.CENTER);
        center.add(nameRow, BorderLayout.NORTH);

        JPanel listPanel = new JPanel();
        listPanel.setBackground(Color.WHITE);
        listPanel.setLayout(new BoxLayout(listPanel, BoxLayout.Y_AXIS));
        listPanel.setBorder(new EmptyBorder(6, 8, 6, 8));

        if (onlineOthers.isEmpty()) {
            JLabel empty = new JLabel("当前暂无其他在线用户");
            empty.setFont(UiTheme.FONT_BODY);
            empty.setForeground(UiTheme.TEXT_MUTED);
            listPanel.add(empty);
        } else {
            for (String peer : onlineOthers) {
                JCheckBox cb = new JCheckBox("●  " + peer + "（在线）");
                cb.setActionCommand(peer);
                cb.setFont(UiTheme.FONT_BODY);
                cb.setBackground(Color.WHITE);
                cb.setForeground(UiTheme.TEXT_PRIMARY);
                cb.setBorder(new EmptyBorder(4, 2, 4, 2));
                cb.addActionListener(e -> refreshState());
                checkBoxes.add(cb);
                listPanel.add(cb);
                listPanel.add(Box.createVerticalStrut(2));
            }
        }
        JScrollPane scroll = new JScrollPane(listPanel);
        scroll.setBorder(BorderFactory.createTitledBorder(
                BorderFactory.createLineBorder(UiTheme.BORDER),
                "在线客户列表（请勾选至少 2 人）"));
        scroll.setPreferredSize(new Dimension(360, 180));
        center.add(scroll, BorderLayout.CENTER);

        countHint.setFont(UiTheme.FONT_SMALL);
        countHint.setForeground(UiTheme.WARN_AMBER);
        center.add(countHint, BorderLayout.SOUTH);
        add(center, BorderLayout.CENTER);

        JPanel footer = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 10));
        footer.setBackground(UiTheme.BG_SIDEBAR);
        footer.setBorder(BorderFactory.createMatteBorder(1, 0, 0, 0, UiTheme.BORDER));
        JButton cancelBtn = UiTheme.secondaryButton("取消");
        cancelBtn.addActionListener(e -> dispose());
        confirmBtn.addActionListener(e -> {
            groupName = nameField.getText().trim();
            selectedMembers = checkBoxes.stream()
                    .filter(JCheckBox::isSelected)
                    .map(JCheckBox::getActionCommand)
                    .toList();
            confirmed = true;
            dispose();
        });
        nameField.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
            public void insertUpdate(javax.swing.event.DocumentEvent e) { refreshState(); }
            public void removeUpdate(javax.swing.event.DocumentEvent e) { refreshState(); }
            public void changedUpdate(javax.swing.event.DocumentEvent e) { refreshState(); }
        });
        footer.add(cancelBtn);
        footer.add(confirmBtn);
        add(footer, BorderLayout.SOUTH);

        refreshState();
    }

    private void refreshState() {
        long selected = checkBoxes.stream().filter(JCheckBox::isSelected).count();
        boolean nameOk = !nameField.getText().trim().isEmpty();
        boolean valid = selected >= 2 && nameOk;
        confirmBtn.setEnabled(valid);
        confirmBtn.setBackground(valid ? UiTheme.GROUP_TEAL : new Color(0x94, 0xA3, 0xB8));
        if (selected >= 2) {
            countHint.setText("已选择 " + selected + " 位其他成员（总计 " + (selected + 1) + " 人群聊，满足组通信条件）");
            countHint.setForeground(UiTheme.ONLINE_GREEN);
        } else {
            countHint.setText("已选择 " + selected + " 位其他成员（至少需选择 2 位在线成员）");
            countHint.setForeground(UiTheme.WARN_AMBER);
        }
    }

    public void prefillForDemo(String name, List<String> toSelect) {
        nameField.setText(name);
        for (JCheckBox cb : checkBoxes) {
            cb.setSelected(toSelect.contains(cb.getActionCommand()));
        }
        refreshState();
    }

    public boolean isConfirmed() {
        return confirmed;
    }

    public String getGroupName() {
        return groupName;
    }

    public List<String> getSelectedMembers() {
        return selectedMembers;
    }
}
