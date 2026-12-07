package com.cqu.whiteboard;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.io.Serializable;

/** 一个可重放的画板操作；不保存客户端坐标或 GUI 状态，便于新成员同步。 */
public record DrawOp(int kind, double x1, double y1, double x2, double y2,
                     int color, float width, String text, int fontSize) implements Serializable {
    public static final int LINE = 0, RECT = 1, OVAL = 2, TEXT = 3;

    public static DrawOp line(double x1, double y1, double x2, double y2, Color color, float width) {
        return new DrawOp(LINE, x1, y1, x2, y2, color.getRGB(), width, "", 18);
    }

    public static DrawOp shape(int kind, double x1, double y1, double x2, double y2, Color color, float width) {
        return new DrawOp(kind, x1, y1, x2, y2, color.getRGB(), width, "", 18);
    }

    public static DrawOp text(double x, double y, String text, Color color, int fontSize) {
        return new DrawOp(TEXT, x, y, x, y, color.getRGB(), 2f, text, fontSize);
    }

    public void paint(Graphics2D g) {
        g.setColor(new Color(color, true));
        g.setStroke(new BasicStroke(width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        int x = (int) Math.round(Math.min(x1, x2)), y = (int) Math.round(Math.min(y1, y2));
        int w = (int) Math.round(Math.abs(x2 - x1)), h = (int) Math.round(Math.abs(y2 - y1));
        switch (kind) {
            case LINE -> g.drawLine((int) Math.round(x1), (int) Math.round(y1), (int) Math.round(x2), (int) Math.round(y2));
            case RECT -> g.drawRect(x, y, w, h);
            case OVAL -> g.drawOval(x, y, w, h);
            case TEXT -> {
                g.setFont(new Font("微软雅黑", Font.PLAIN, fontSize));
                g.drawString(text == null ? "" : text, (int) Math.round(x1), (int) Math.round(y1));
            }
            default -> throw new IllegalArgumentException("未知绘图类型: " + kind);
        }
    }
}
