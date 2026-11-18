package com.cqu.gradeboot;

import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.apache.ibatis.session.Configuration;

/**
 * MyBatis-Plus lambda 缓存测试初始化工具（M8 收口）。
 *
 * <p><strong>为什么需要它</strong>：LambdaQueryWrapper/LambdaUpdateWrapper 的
 * {@code .eq(BizScore::getClassId, ...)} 在解析方法引用时要查
 * {@link TableInfoHelper} 的实体元数据缓存（列名映射等）。生产环境该缓存由
 * mybatis-plus-spring-boot3-starter 的自动装配在 Mapper 注册时统一初始化；
 * <strong>纯单元测试（Mockito mock Mapper）不起 Spring 容器</strong>，
 * 直接构建 lambda wrapper 会抛
 * {@code MybatisPlusException: can not find lambda cache for this entity}。</p>
 *
 * <p><strong>JVM 全局缓存的覆盖守卫（重要，实测教训）</strong>：
 * {@link TableInfoHelper} 的 {@code TABLE_INFO_CACHE} 是<strong>静态
 * Map</strong>（按实体类缓存），且 {@code initTableInfo} 是<strong>无条件
 * put</strong>——若单元测试在 Spring 上下文已启动后用本工具重新初始化同一
 * 实体，会用"裸 Configuration（无 map-underscore-to-camel-case）"的 TableInfo
 * <strong>覆盖</strong>上下文里正确的元数据，导致该实体后续 lambda 查询生成
 * {@code WHERE (userId = ?)} 这类驼峰列名 SQL（MySQL 报 Unknown column，
 * 表现为 500）。全量 {@code mvn test}（单测与 @SpringBootTest 共用同一 JVM）
 * 实测复现过该污染，故本方法对"已初始化的实体一律跳过"：</p>
 * <ul>
 *   <li>Spring 上下文已启动（缓存有条目）→ 跳过，绝不覆盖正确元数据；</li>
 *   <li>纯单元测试独立运行（缓存无条目）→ 初始化，wrapper 构建可用；</li>
 *   <li>单元测试先于上下文运行 → 先初始化，上下文启动时 MP 的 Mapper 扫描会
 *       再次 initTableInfo（无条件 put）以正确元数据<strong>自然覆盖</strong>，
 *       两个方向都安全。</li>
 * </ul>
 *
 * @author 20240395严浩睿
 */
public final class MybatisLambdaCacheInitializer {

    /** 工具类禁止实例化 */
    private MybatisLambdaCacheInitializer() {
    }

    /**
     * 初始化指定实体类的 MP lambda 缓存（幂等 + 非破坏：已初始化的实体跳过）。
     *
     * @param entities 需要在 lambda wrapper 中使用的实体类
     */
    public static void init(Class<?>... entities) {
        for (Class<?> entity : entities) {
            if (TableInfoHelper.getTableInfo(entity) != null) {
                // 已被 Spring 上下文（或本 JVM 内更早的用例）初始化：
                // TABLE_INFO_CACHE 是 JVM 全局静态缓存，重复初始化会用裸
                // Configuration 的元数据覆盖正确条目——严禁覆盖，直接跳过
                continue;
            }
            TableInfoHelper.initTableInfo(
                    new MapperBuilderAssistant(new Configuration(), ""), entity);
        }
    }
}
