package com.cqu.rbac.common.enums;

import com.cqu.rbac.common.exception.BusinessException;

/**
 * 数据权限范围（行级数据权限）。
 * <p>与菜单/操作/资源权限互补：同样的操作权限下，不同角色能看到的数据行范围不同。</p>
 * <ul>
 *   <li>NONE：看不到任何业务数据</li>
 *   <li>SELF：仅能看到本人提交的数据</li>
 *   <li>ALL：能看到全部数据</li>
 * </ul>
 * <p>用户拥有多个角色（含继承链）时，取最宽的范围（ALL &gt; SELF &gt; NONE）。</p>
 */
public enum DataScope {

    NONE("无数据", 0),
    SELF("仅本人", 1),
    ALL("全部数据", 2);

    private final String description;
    private final int rank;

    DataScope(String description, int rank) {
        this.description = description;
        this.rank = rank;
    }

    public String getDescription() {
        return description;
    }

    /** 与另一个范围合并：取更宽的一个（null 视为 NONE） */
    public DataScope widen(DataScope other) {
        if (other == null) {
            return this;
        }
        return other.rank > this.rank ? other : this;
    }

    /** 是否可查看全部数据 */
    public boolean seesAll() {
        return this == ALL;
    }

    /** 是否至少能查看本人数据 */
    public boolean seesSelf() {
        return this != NONE;
    }

    /**
     * 宽松解析（用于读取历史数据）：空值/未知值回退为 ALL，避免老库升级后数据不可见。
     */
    public static DataScope of(String name) {
        if (name == null || name.trim().isEmpty()) {
            return ALL;
        }
        for (DataScope scope : values()) {
            if (scope.name().equalsIgnoreCase(name.trim())) {
                return scope;
            }
        }
        return ALL;
    }

    /**
     * 严格解析（用于界面设置）：非法值抛业务异常。
     */
    public static DataScope parse(String name) {
        if (name != null) {
            for (DataScope scope : values()) {
                if (scope.name().equalsIgnoreCase(name.trim())) {
                    return scope;
                }
            }
        }
        throw new BusinessException("E1201", "数据范围只能是 ALL / SELF / NONE");
    }
}
