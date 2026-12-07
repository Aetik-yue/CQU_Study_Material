package com.cqu.gradecloud.security;

/**
 * 数据权限范围枚举（M2.1，评审整改 A8：消除全工程裸字符串 "ALL"/"SELF"/"NONE" 比较）。
 *
 * <p>取值与 sys_role.data_scope 列（VARCHAR）同口径：数据库存枚举名字符串，
 * 由 {@code AuthorizationFacade} 在聚合时映射为本枚举（未知值兜底 {@link #NONE}
 * 并告警），业务代码（M4 数据权限过滤等）一律持枚举比较，杜绝拼写漂移。</p>
 *
 * <p>宽度语义：{@link #ALL}(rank=3) &gt; {@link #SELF}(rank=2) &gt; {@link #NONE}(rank=1)。
 * 角色继承链聚合取"最宽"：用 {@link #widerThan(DataScope)} 逐级比较。</p>
 *
 * @author 20240395严浩睿
 */
public enum DataScope {

    /** 全部数据（ADMIN，如全校学生/成绩） */
    ALL(3),

    /** 仅本人相关数据（TEACHER 任教班 / STUDENT 本人，按业务列强制过滤） */
    SELF(2),

    /** 仅登录、无任何业务数据可见范围（兜底值：无角色/未知 data_scope） */
    NONE(1);

    /** 宽度秩：数值越大范围越宽（ALL=3 &gt; SELF=2 &gt; NONE=1） */
    private final int rank;

    /**
     * 构造（枚举内私有语义，外部无需显式传秩）。
     *
     * @param rank 宽度秩
     */
    DataScope(int rank) {
        this.rank = rank;
    }

    /**
     * 获取宽度秩。
     *
     * @return 秩（ALL=3 / SELF=2 / NONE=1）
     */
    public int getRank() {
        return rank;
    }

    /**
     * 判断本范围是否比另一个更宽（严格大于，秩相等返回 false）。
     *
     * @param other 另一个数据范围（可为 null，null 视为 NONE）
     * @return true 表示本枚举更宽
     */
    public boolean widerThan(DataScope other) {
        return rank > (other == null ? NONE.rank : other.rank);
    }
}
