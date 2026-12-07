package com.cqu.webgrade.util;

import java.util.concurrent.ThreadLocalRandom;

/**
 * 随机数据工具（实验一 RandomUtil 迁移）：演示种子数据生成。
 */
public final class RandomUtil {

    private RandomUtil() {}

    /** [min, max] 随机整数（含两端） */
    public static int randomInt(int min, int max) {
        return ThreadLocalRandom.current().nextInt(min, max + 1);
    }

    /** [min, max] 随机小数（一位小数） */
    public static java.math.BigDecimal randomScore(int min, int max) {
        double v = ThreadLocalRandom.current().nextDouble(min, max + 0.99);
        return java.math.BigDecimal.valueOf(Math.round(v * 10) / 10.0);
    }

    private static final String[] SURNAMES = {
            "王", "李", "张", "刘", "陈", "杨", "赵", "黄", "周", "吴",
            "徐", "孙", "胡", "朱", "高", "林", "何", "郭", "马", "罗"
    };
    private static final String[] GIVEN_NAMES = {
            "伟", "芳", "娜", "敏", "静", "丽", "强", "磊", "军", "洋",
            "勇", "艳", "杰", "娟", "涛", "明", "超", "秀英", "霞", "平",
            "刚", "桂英", "文轩", "子涵", "雨萱", "浩然", "欣怡", "宇轩"
    };

    /** 随机中文姓名 */
    public static String randomName() {
        return SURNAMES[randomInt(0, SURNAMES.length - 1)]
                + GIVEN_NAMES[randomInt(0, GIVEN_NAMES.length - 1)];
    }

    /** 随机性别 */
    public static String randomGender() {
        return randomInt(0, 1) == 0 ? "男" : "女";
    }
}
