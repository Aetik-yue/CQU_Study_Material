package com.netchat.client;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.UIManager;
import javax.swing.border.EmptyBorder;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Font;

public final class UiTheme {
    public static final Color HEADER_DARK = new Color(0x1E, 0x29, 0x3B);
    public static final Color PRIMARY = new Color(0x25, 0x63, 0xEB);
    public static final Color PRIMARY_LIGHT = new Color(0xDB, 0xEA, 0xFE);
    public static final Color GROUP_TEAL = new Color(0x0D, 0x94, 0x88);
    public static final Color GROUP_TEAL_LIGHT = new Color(0xCC, 0xFB, 0xF1);
    public static final Color ONLINE_GREEN = new Color(0x16, 0xA3, 0x4A);
    public static final Color WARN_AMBER = new Color(0xD9, 0x77, 0x06);
    public static final Color DANGER_RED = new Color(0xDC, 0x26, 0x26);

    public static final Color BG_CANVAS = new Color(0xF1, 0xF5, 0xF9);
    public static final Color BG_SIDEBAR = new Color(0xF8, 0xFA, 0xFC);
    public static final Color BORDER = new Color(0xCB, 0xD5, 0xE1);
    public static final Color TEXT_PRIMARY = new Color(0x0F, 0x17, 0x2A);
    public static final Color TEXT_SECONDARY = new Color(0x47, 0x55, 0x69);
    public static final Color TEXT_MUTED = new Color(0x64, 0x74, 0x8B);

    public static final Font FONT_TITLE = new Font("Microsoft YaHei UI", Font.BOLD, 16);
    public static final Font FONT_SUBTITLE = new Font("Microsoft YaHei UI", Font.BOLD, 14);
    public static final Font FONT_BOLD = new Font("Microsoft YaHei UI", Font.BOLD, 12);
    public static final Font FONT_BODY = new Font("Microsoft YaHei UI", Font.PLAIN, 13);
    public static final Font FONT_SMALL = new Font("Microsoft YaHei UI", Font.PLAIN, 11);

    private UiTheme() {
    }

    public static void installLookAndFeel() {
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception ignored) {
        }
        UIManager.put("OptionPane.messageFont", FONT_BODY);
        UIManager.put("OptionPane.buttonFont", FONT_BODY);
    }

    public static JButton primaryButton(String text) {
        JButton btn = new JButton(text);
        btn.setFont(FONT_BOLD);
        btn.setForeground(Color.WHITE);
        btn.setBackground(PRIMARY);
        btn.setOpaque(true);
        btn.setContentAreaFilled(true);
        btn.setBorderPainted(false);
        btn.setFocusPainted(false);
        btn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        btn.setBorder(new EmptyBorder(6, 14, 6, 14));
        return btn;
    }

    public static JButton secondaryButton(String text) {
        JButton btn = new JButton(text);
        btn.setFont(FONT_BOLD);
        btn.setForeground(TEXT_PRIMARY);
        btn.setBackground(Color.WHITE);
        btn.setOpaque(true);
        btn.setContentAreaFilled(true);
        btn.setFocusPainted(false);
        btn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        btn.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER),
                new EmptyBorder(5, 11, 5, 11)));
        return btn;
    }
}
