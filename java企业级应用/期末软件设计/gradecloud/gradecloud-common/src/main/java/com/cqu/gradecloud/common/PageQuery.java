package com.cqu.gradecloud.common;

/**
 * 通用分页查询参数基类。
 *
 * <p>列表接口的查询参数对象继承本类即可获得统一的分页参数
 * （page/size/keyword），配合 {@link PageResult} 形成分页契约。
 * getter 对空值/非法值做了兜底，并对 size 做上限钳制
 * （防大分页拖库），避免下游拼分页时越界。</p>
 *
 * @author 20240395严浩睿
 */
public class PageQuery {

    /** 默认页码 */
    public static final int DEFAULT_PAGE = 1;

    /** 默认每页大小 */
    public static final int DEFAULT_SIZE = 10;

    /** 每页大小上限，超过一律钳制为该值，防止大分页一次拉全表拖垮数据库 */
    public static final int MAX_SIZE = 100;

    /** 页码，从 1 开始 */
    private Integer page = DEFAULT_PAGE;

    /** 每页大小 */
    private Integer size = DEFAULT_SIZE;

    /** 模糊搜索关键字（可选，按各业务模块语义匹配） */
    private String keyword;

    /**
     * 获取页码（空值或小于 1 时兜底为默认页码）。
     *
     * @return 页码，至少为 1
     */
    public Integer getPage() {
        return page == null || page < 1 ? DEFAULT_PAGE : page;
    }

    /**
     * 设置页码。
     *
     * @param page 页码
     */
    public void setPage(Integer page) {
        this.page = page;
    }

    /**
     * 获取每页大小（空值或小于 1 时兜底为默认大小；
     * 超过上限 {@link #MAX_SIZE} 时钳制为上限，防止大分页拖库）。
     *
     * @return 每页大小，介于 1 与 {@link #MAX_SIZE} 之间
     */
    public Integer getSize() {
        if (size == null || size < 1) {
            return DEFAULT_SIZE;
        }
        // 钳制分页上限：恶意传 size=999999 会导致一次查询拉全表
        return Math.min(size, MAX_SIZE);
    }

    /**
     * 设置每页大小。
     *
     * @param size 每页大小
     */
    public void setSize(Integer size) {
        this.size = size;
    }

    /**
     * 获取模糊搜索关键字。
     *
     * @return 关键字，可为 null
     */
    public String getKeyword() {
        return keyword;
    }

    /**
     * 设置模糊搜索关键字。
     *
     * @param keyword 关键字
     */
    public void setKeyword(String keyword) {
        this.keyword = keyword;
    }
}
