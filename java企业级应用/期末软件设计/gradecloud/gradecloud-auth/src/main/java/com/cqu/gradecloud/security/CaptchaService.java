package com.cqu.gradecloud.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.imageio.ImageIO;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.time.Duration;
import java.util.Base64;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;

/**
 * 图形验证码服务（Java2D 4 位验证码 + Caffeine 一次性存储，M2.1）。
 *
 * <p>流程：{@link #generate()} 生成 4 位随机码（剔除 0/O/1/l/I 等易混淆字符），
 * PNG 绘制后转 base64 dataURL 返回前端，验证码明文仅存 Caffeine
 * （cid&rarr;code，2 分钟 TTL）；{@link #verify(String, String)} 校验成功与否
 * 均立即删除缓存条目（一次性），防重放穷举。</p>
 *
 * <p><strong>开关 {@code gradeboot.login.captcha-enabled}</strong>（默认 true）：
 * 供自动化冒烟（test/smoke-auth.bat 以 {@code -Dgradeboot.login.captcha-enabled=false}
 * 启动）与本地联调关闭验证码；关闭时 {@link #verify} 恒返回 true、
 * GET /api/auth/captcha 返回 {@code {enabled:false}} 提示前端隐藏验证码框。
 * 该开关仅降低演示摩擦，生产环境必须开启。</p>
 *
 * @author 20240395严浩睿
 */
@Service
public class CaptchaService {

    /** 验证码字符表（剔除易混淆的 0/O/1/l/I） */
    private static final String CHARS = "23456789abcdefghjkmnpqrstuvwxyzABCDEFGHJKMNPQRSTUVWXYZ";

    /** 验证码位数 */
    private static final int CODE_LENGTH = 4;

    /** 图片宽（像素） */
    private static final int WIDTH = 130;

    /** 图片高（像素） */
    private static final int HEIGHT = 44;

    /** 验证码是否启用（gradeboot.login.captcha-enabled，默认 true） */
    private final boolean captchaEnabled;

    /** cid 到验证码明文的 Caffeine 缓存（2 分钟过期，一次性消费） */
    private final Cache<String, String> store = Caffeine.newBuilder()
            .expireAfterWrite(Duration.ofMinutes(2))
            .maximumSize(2000)
            .build();

    /**
     * 构造注入开关配置。
     *
     * @param captchaEnabled gradeboot.login.captcha-enabled 配置值
     */
    public CaptchaService(@Value("${gradeboot.login.captcha-enabled:true}") boolean captchaEnabled) {
        this.captchaEnabled = captchaEnabled;
    }

    /**
     * 生成验证码：随机 4 位码 &rarr; Java2D 绘制 PNG（干扰线 + 轻微字符错位）
     * &rarr; base64 dataURL，明文入缓存等校验。
     *
     * @return 验证码图片载体（cid 与 image）
     */
    public CaptchaImage generate() {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        StringBuilder code = new StringBuilder(CODE_LENGTH);
        for (int i = 0; i < CODE_LENGTH; i++) {
            code.append(CHARS.charAt(random.nextInt(CHARS.length())));
        }
        String cid = UUID.randomUUID().toString().replace("-", "");
        store.put(cid, code.toString());
        String image = drawPngAsDataUrl(code.toString(), random);
        return new CaptchaImage(cid, image);
    }

    /**
     * 校验验证码（一次性：无论成败立即删除缓存条目）。
     *
     * <p>开关关闭（gradeboot.login.captcha-enabled=false）时恒返回 true，
     * 供自动化冒烟与本地联调（见类 Javadoc 说明）。</p>
     *
     * @param cid  验证码批次 id（generate 返回）
     * @param code 用户输入的验证码（忽略大小写）
     * @return true 表示校验通过
     */
    public boolean verify(String cid, String code) {
        if (!captchaEnabled) {
            return true;
        }
        if (cid == null || cid.isBlank() || code == null || code.isBlank()) {
            return false;
        }
        String expected = store.asMap().remove(cid);
        if (expected == null) {
            return false;
        }
        return expected.equalsIgnoreCase(code.trim());
    }

    /**
     * 查询验证码开关状态（AuthController 决定返回 {enabled:false} 让前端隐藏验证码框）。
     *
     * @return true 表示验证码启用
     */
    public boolean isEnabled() {
        return captchaEnabled;
    }

    /**
     * 绘制验证码 PNG 并转 base64 dataURL。
     *
     * @param code   验证码明文
     * @param random 随机源
     * @return 形如 {@code data:image/png;base64,....} 的图片地址
     */
    private String drawPngAsDataUrl(String code, Random random) {
        BufferedImage image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        try {
            // 白色底 + 抗锯齿
            g.setColor(Color.WHITE);
            g.fillRect(0, 0, WIDTH, HEIGHT);
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            // 干扰线 5 条（浅灰随机斜线）
            for (int i = 0; i < 5; i++) {
                g.setColor(new Color(200 + random.nextInt(40), 200 + random.nextInt(40), 200 + random.nextInt(40)));
                g.setStroke(new BasicStroke(1.2f));
                g.drawLine(random.nextInt(WIDTH), random.nextInt(HEIGHT),
                        random.nextInt(WIDTH), random.nextInt(HEIGHT));
            }
            // 逐字符绘制（随机深色 + 轻微上下错位）
            Font font = new Font(Font.SANS_SERIF, Font.BOLD, 30);
            g.setFont(font);
            for (int i = 0; i < code.length(); i++) {
                g.setColor(new Color(random.nextInt(120), random.nextInt(120), random.nextInt(160)));
                int x = 12 + i * (WIDTH - 24) / code.length();
                int y = 30 + random.nextInt(7) - 3;
                g.drawString(String.valueOf(code.charAt(i)), x, y);
            }
        } finally {
            g.dispose();
        }
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            ImageIO.write(image, "png", out);
            return "data:image/png;base64," + Base64.getEncoder().encodeToString(out.toByteArray());
        } catch (Exception e) {
            // ImageIO 对内置 PNG writer 不会失败；万一失败按运行时异常上抛（登录页退化重试）
            throw new IllegalStateException("captcha image encode failed", e);
        }
    }

    /**
     * 验证码图片载体（不可变）。
     *
     * @author 20240395严浩睿
     */
    public static final class CaptchaImage {

        /** 验证码批次 id（校验时原样回传） */
        private final String cid;

        /** PNG 图片的 base64 dataURL */
        private final String image;

        /**
         * 构造验证码载体。
         *
         * @param cid   批次 id
         * @param image base64 dataURL
         */
        public CaptchaImage(String cid, String image) {
            this.cid = cid;
            this.image = image;
        }

        /**
         * 获取批次 id。
         *
         * @return 批次 id
         */
        public String getCid() {
            return cid;
        }

        /**
         * 获取图片 dataURL。
         *
         * @return base64 图片地址
         */
        public String getImage() {
            return image;
        }
    }
}
