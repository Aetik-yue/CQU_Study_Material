package com.cqu.webgrade.domain.dto;

import java.util.List;

/**
 * 分页结果封装（泛型）。
 *
 * @param <T> 行数据类型
 */
public class PageVO<T> {

    private int pageNo;
    private int pageSize;
    private long total;
    private List<T> rows;

    public PageVO(int pageNo, int pageSize, long total, List<T> rows) {
        this.pageNo = pageNo;
        this.pageSize = pageSize;
        this.total = total;
        this.rows = rows;
    }

    /** 总页数（至少 1） */
    public int getPages() {
        return (int) Math.max(1, (total + pageSize - 1) / pageSize);
    }

    public int getPageNo() { return pageNo; }
    public int getPageSize() { return pageSize; }
    public long getTotal() { return total; }
    public List<T> getRows() { return rows; }
}
