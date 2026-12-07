package com.cqu.gradecloud.biz;

/**
 * 成绩状态枚举（biz_score.status 字典收口，评审整改 B4）。
 *
 * <p>选课与成绩共用 biz_score 行：选课即建草稿行，发布后学生可见并锁定退课。
 * 数据库存 int，实体字段保持 Integer——业务代码中的 status 字面量 0/1
 * 一律改用 {@code ScoreStatus.DRAFT.getCode()} / {@code ScoreStatus.PUBLISHED.getCode()}，
 * 消除魔法数字（附录A 坑 26 的"值域口径"延伸：状态语义单一事实源）。</p>
 *
 * @author 20240395严浩睿
 */
public enum ScoreStatus {

    /** 草稿（已选课/已录入分项未发布，学生不可见、可退课） */
    DRAFT(0),

    /** 已发布（学生可见成绩与名次，禁退课） */
    PUBLISHED(1);

    /** 数据库存值（biz_score.status 列，TINYINT） */
    private final int code;

    /**
     * 构造。
     *
     * @param code 数据库存值
     */
    ScoreStatus(int code) {
        this.code = code;
    }

    /**
     * 获取数据库存值。
     *
     * @return 0 草稿 / 1 已发布
     */
    public int getCode() {
        return code;
    }
}
