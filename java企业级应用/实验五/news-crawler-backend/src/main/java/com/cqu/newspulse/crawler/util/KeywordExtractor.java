package com.cqu.newspulse.crawler.util;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 文本处理与摘要工具类：
 * 1. 计算 URL 的 SHA-256 哈希，用于幂等去重；
 * 2. 自动生成 120 字新闻摘要；
 * 3. 基于词频统计与停用词过滤提取校园新闻高频关键词。
 */
public final class KeywordExtractor {

    private static final Pattern TOKEN_PATTERN = Pattern.compile("[\\u4e00-\\u9fa5]{2,6}|[A-Za-z][A-Za-z0-9+_-]{2,15}");
    private static final Set<String> STOP_WORDS = Set.of(
            "重庆大学", "表示", "指出", "强调", "举行", "召开", "开展", "进行", "推进", "深入",
            "学校", "学院", "工作", "发展", "建设", "会议", "活动", "相关", "通过", "进一步",
            "不断", "全面", "加强", "提升", "学习", "贯彻", "落实", "精神", "重要", "现场",
            "人员", "部门", "参加", "出席", "以及", "同时", "其中", "作为", "成为", "具有"
    );

    private KeywordExtractor() {}

    public static String sha256(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] hash = md.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(hash.length * 2);
            for (byte b : hash) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 计算失败", e);
        }
    }

    public static String buildSummary(String contentText, int maxLen) {
        if (contentText == null || contentText.isBlank()) {
            return "";
        }
        String clean = contentText.replaceAll("\\s+", " ").trim();
        if (clean.length() <= maxLen) {
            return clean;
        }
        return clean.substring(0, maxLen) + "...";
    }

    public static String extractTopKeywords(String title, String contentText, int limit) {
        String combined = (title == null ? "" : title + " " + title + " ") + (contentText == null ? "" : contentText);
        Map<String, Integer> freq = new HashMap<>();
        Matcher matcher = TOKEN_PATTERN.matcher(combined);
        while (matcher.find()) {
            String token = matcher.group();
            if (STOP_WORDS.contains(token)) {
                continue;
            }
            freq.merge(token, 1, Integer::sum);
        }
        return freq.entrySet().stream()
                .sorted((a, b) -> Integer.compare(b.getValue(), a.getValue()))
                .limit(limit)
                .map(Map.Entry::getKey)
                .reduce((a, b) -> a + "," + b)
                .orElse("校园资讯");
    }
}
