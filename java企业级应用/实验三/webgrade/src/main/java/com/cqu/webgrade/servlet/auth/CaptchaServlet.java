package com.cqu.webgrade.servlet.auth;

import com.cqu.webgrade.config.AppConstants;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.security.SecureRandom;
import java.util.Random;

/**
 * 图形验证码 Servlet（P0 安全特色，Java2D 自绘无第三方）。
 * <p>
 * 4 位字符（剔除 0O1lI 易混淆），随机旋转/干扰弧线/噪点；
 * 字符串存 session，登录时校验；响应禁缓存。
 */
@WebServlet(name = "CaptchaServlet", urlPatterns = "/captcha")
public class CaptchaServlet extends HttpServlet {

    private static final String CHARS = "abcdefghjkmnpqrstuvwxyz23456789";
    private static final Random RANDOM = new SecureRandom();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        int width = 110, height = 40;
        BufferedImage img = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        // 背景：深藏青（与登录页紫青深色面板同族，不再是深色页上唯一的浅色块）
        g.setColor(new Color(16, 27, 56));
        g.fillRect(0, 0, width, height);
        // 顶部淡淡品牌光晕（呼应左栏蓝色渐变）
        g.setColor(new Color(79, 141, 255, 26));
        g.fillRect(0, 0, width, height / 2);

        // 4 位随机字符 + 轻微旋转（浅色字保证深底可读）
        StringBuilder code = new StringBuilder();
        g.setFont(new Font("Arial", Font.BOLD, 26));
        for (int i = 0; i < 4; i++) {
            char ch = CHARS.charAt(RANDOM.nextInt(CHARS.length()));
            code.append(ch);
            g.setColor(new Color(125 + RANDOM.nextInt(90), 165 + RANDOM.nextInt(70), 255));
            double theta = (RANDOM.nextInt(50) - 25) * Math.PI / 180.0;
            int x = 12 + i * 24;
            int y = 30 + RANDOM.nextInt(6) - 3;
            g.rotate(theta, x, y);
            g.drawString(String.valueOf(ch), x, y);
            g.rotate(-theta, x, y);
        }

        // 干扰弧线（蓝紫同族低透明度）
        for (int i = 0; i < 3; i++) {
            g.setColor(new Color(120 + RANDOM.nextInt(60), 140 + RANDOM.nextInt(60), 220 + RANDOM.nextInt(35), 130));
            g.setStroke(new BasicStroke(1.4f));
            g.drawArc(RANDOM.nextInt(60), RANDOM.nextInt(20), 60 + RANDOM.nextInt(60), 30 + RANDOM.nextInt(30),
                    RANDOM.nextInt(360), RANDOM.nextInt(360));
        }
        // 噪点（浅色微光点）
        for (int i = 0; i < 40; i++) {
            g.setColor(new Color(170 + RANDOM.nextInt(85), 190 + RANDOM.nextInt(65), 255, 90));
            g.fillRect(RANDOM.nextInt(width), RANDOM.nextInt(height), 1, 1);
        }
        g.dispose();

        // 存 session（小写比较，忽略大小写）
        req.getSession().setAttribute(AppConstants.SESSION_CAPTCHA, code.toString());

        resp.setContentType("image/jpeg");
        resp.setHeader("Cache-Control", "no-store, no-cache, must-revalidate");
        resp.setHeader("Pragma", "no-cache");
        resp.setDateHeader("Expires", 0);
        javax.imageio.ImageIO.write(img, "jpeg", resp.getOutputStream());
    }
}
