package com.cqu.gradeboot.config;

import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.core.handlers.MetaObjectHandler;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import com.cqu.gradeboot.common.PageQuery;
import org.apache.ibatis.reflection.MetaObject;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.LocalDateTime;

/**
 * MyBatis-Plus 配置类。
 *
 * <p>两件事（M1.3）：</p>
 * <ul>
 *   <li>注册分页插件 {@link PaginationInnerInterceptor}（DbType.MYSQL）——
 *       分页插件<strong>必须手动注册</strong>，否则 Page 参数静默失效返回全量
 *       （附录A 坑 2）；MP 3.5.9 起该类拆分至 mybatis-plus-jsqlparser 构件，
 *       pom 已显式引入同版本依赖。</li>
 *   <li>注册公共字段自动填充 {@link MetaObjectHandler}：insert 填 createdAt，
 *       insert/update 填 updatedAt（配合实体的 @TableField(fill=...)）。</li>
 * </ul>
 *
 * @author 20240395严浩睿
 */
@Configuration
public class MybatisPlusConfig {

    /**
     * MyBatis-Plus 拦截器链：目前只挂分页内部拦截器。
     *
     * <p>后续如需乐观锁/防全表更新等能力，继续 addInnerInterceptor 追加
     * （注意多个内部拦截器的添加顺序，分页插件一般放最后）。</p>
     *
     * @return 拦截器链实例
     */
    @Bean
    public MybatisPlusInterceptor mybatisPlusInterceptor() {
        MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();
        // 分页内部拦截器：指定 MySQL 方言，COUNT 优化与分页改写才能生效
        PaginationInnerInterceptor pagination = new PaginationInnerInterceptor(DbType.MYSQL);
        // 单页大小硬上限：与 common/PageQuery.MAX_SIZE 引用同一个常量（同源），
        // 形成双层防护且数值永不漂移——PageQuery 在应用层钳制业务入参，maxLimit
        // 在插件层兜底（绕过 PageQuery 直接 new Page 传超大 size 的代码路径
        // 也会被截断为 100，防大分页拖库）
        pagination.setMaxLimit((long) PageQuery.MAX_SIZE);
        interceptor.addInnerInterceptor(pagination);
        return interceptor;
    }

    /**
     * 公共字段自动填充处理器（配合实体 @TableField(fill=...)）。
     *
     * <p>insert 填 createdAt 与 updatedAt；update 只刷 updatedAt。
     * 使用 strictXxxFill：仅当实体字段为 null 且声明了 fill 时才填充，
     * 不会覆盖业务代码显式赋的值（如种子/导入场景手工指定的时间）。</p>
     *
     * @return 自动填充处理器实例
     */
    @Bean
    public MetaObjectHandler auditMetaObjectHandler() {
        return new AuditFillHandler();
    }

    /**
     * 自动填充处理器的静态内部实现（无状态，纯字段填充逻辑）。
     *
     * @author 20240395严浩睿
     */
    static class AuditFillHandler implements MetaObjectHandler {

        /**
         * 插入填充：createdAt 与 updatedAt 一律取当前时间。
         *
         * @param metaObject MP 反射元对象（待填充的实体）
         */
        @Override
        public void insertFill(MetaObject metaObject) {
            LocalDateTime now = LocalDateTime.now();
            // strictInsertFill：字段已有值时不覆盖
            this.strictInsertFill(metaObject, "createdAt", LocalDateTime.class, now);
            this.strictInsertFill(metaObject, "updatedAt", LocalDateTime.class, now);
        }

        /**
         * 更新填充：只刷新 updatedAt。
         *
         * @param metaObject MP 反射元对象（待填充的实体）
         */
        @Override
        public void updateFill(MetaObject metaObject) {
            this.strictUpdateFill(metaObject, "updatedAt", LocalDateTime.class, LocalDateTime.now());
        }
    }
}
