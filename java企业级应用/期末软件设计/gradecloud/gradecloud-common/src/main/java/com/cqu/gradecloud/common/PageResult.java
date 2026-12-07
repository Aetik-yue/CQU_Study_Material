package com.cqu.gradecloud.common;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;

import java.util.List;

/**
 * 统一分页响应结构（records/total/size/current）。
 *
 * <p>所有分页列表接口统一返回该结构，与统一返回体 {@link Result}
 * 配套使用（Result.data 即本对象）。</p>
 *
 * <p><strong>序列化契约</strong>：全局 Jackson 配置（JacksonConfig）把 Long/long
 * 一律序列化为字符串——这是针对主键 id 超 JS Number 2^53 安全整数范围防精度丢失的
 * 设计；但本类的 total/size/current 是分页计数，值恒为小整数且前端
 * el-pagination 等组件要求<strong>数值型</strong>才能正常算页，因此这三个字段
 * 用字段级 {@code @JsonSerialize(using = NumberRawSerializer.class)} 覆盖全局
 * 类型序列化，保持 JSON 数值输出。即：id 走字符串防精度丢失、分页计数保持数值。</p>
 *
 * <p>坑 25 落地口径（M3 修复）：豁免序列化器不用 jackson 自带 NumberSerializer——
 * Spring 环境下 @JsonSerialize 声明的序列化器由 SpringHandlerInstantiator 经容器
 * createBean 实例化，NumberSerializer 需要构造器注入 {@code Class&lt;Number&gt;}
 * 参数会直接装配失败（500）；本工程 {@link NumberRawSerializer} 无参构造可被
 * 容器安全实例化，行为等价（详见其类 Javadoc）。</p>
 *
 * @param <T> 记录类型
 * @author 20240395严浩睿
 */
public class PageResult<T> {

    /** 当前页记录列表 */
    private List<T> records;

    /**
     * 总记录数。
     * <p>字段级 NumberRawSerializer 覆盖全局 Long-&gt;String 序列化，保持数值
     * （前端 el-pagination 的 total 期望 number，字符串会导致分页组件失效）。</p>
     */
    @JsonSerialize(using = NumberRawSerializer.class)
    private long total;

    /**
     * 每页大小。
     * <p>同 {@link #total}：保持 JSON 数值输出，不走全局 Long-&gt;String。</p>
     */
    @JsonSerialize(using = NumberRawSerializer.class)
    private long size;

    /**
     * 当前页码（从 1 开始）。
     * <p>同 {@link #total}：保持 JSON 数值输出，不走全局 Long-&gt;String。</p>
     */
    @JsonSerialize(using = NumberRawSerializer.class)
    private long current;

    /**
     * 仅供反序列化使用的无参构造。
     */
    public PageResult() {
    }

    /**
     * 构造分页响应。
     *
     * @param records 当前页记录列表
     * @param total   总记录数
     * @param size    每页大小
     * @param current 当前页码
     */
    public PageResult(List<T> records, long total, long size, long current) {
        this.records = records;
        this.total = total;
        this.size = size;
        this.current = current;
    }

    /**
     * 便捷静态工厂：按字段顺序构造分页响应。
     *
     * @param records 当前页记录列表
     * @param total   总记录数
     * @param size    每页大小
     * @param current 当前页码
     * @param <T>     记录类型
     * @return 分页响应对象
     */
    public static <T> PageResult<T> of(List<T> records, long total, long size, long current) {
        return new PageResult<>(records, total, size, current);
    }

    /**
     * 获取当前页记录列表。
     *
     * @return 记录列表
     */
    public List<T> getRecords() {
        return records;
    }

    /**
     * 设置当前页记录列表。
     *
     * @param records 记录列表
     */
    public void setRecords(List<T> records) {
        this.records = records;
    }

    /**
     * 获取总记录数。
     *
     * @return 总记录数
     */
    public long getTotal() {
        return total;
    }

    /**
     * 设置总记录数。
     *
     * @param total 总记录数
     */
    public void setTotal(long total) {
        this.total = total;
    }

    /**
     * 获取每页大小。
     *
     * @return 每页大小
     */
    public long getSize() {
        return size;
    }

    /**
     * 设置每页大小。
     *
     * @param size 每页大小
     */
    public void setSize(long size) {
        this.size = size;
    }

    /**
     * 获取当前页码。
     *
     * @return 当前页码（从 1 开始）
     */
    public long getCurrent() {
        return current;
    }

    /**
     * 设置当前页码。
     *
     * @param current 当前页码
     */
    public void setCurrent(long current) {
        this.current = current;
    }
}
