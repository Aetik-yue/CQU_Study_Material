package com.cqu.gradeboot;

import com.cqu.gradeboot.biz.mapper.BizClassMapper;
import com.cqu.gradeboot.biz.mapper.BizScoreMapper;
import com.cqu.gradeboot.biz.mapper.BizWarningMapper;
import com.cqu.gradeboot.rbac.mapper.SysLoginTokenMapper;
import com.cqu.gradeboot.rbac.mapper.SysNotificationMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.context.junit.jupiter.SpringExtension;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.test.web.servlet.MockMvc;

/**
 * MockMvc 集成测试基类（M8 收口）：真实 Spring 上下文 + 真实 MySQL。
 *
 * <p><strong>选型理由（为什么不用 H2/@WebMvcTest）</strong>：</p>
 * <ul>
 *   <li><strong>真实 MySQL</strong>：工程多处依赖 MySQL 8 专有语义——班级排名/
 *       GPA 名次的 {@code RANK() OVER} 窗口函数（BizScoreMapper 注解 SQL）、
 *       {@code SELECT ... FOR UPDATE} 行锁（成绩发布/录入 CAS）、utf8mb4 排序。
 *       H2 的 MySQL 兼容模式对窗口函数与锁语义支持不全，换库等于换被测对象，
 *       违背"冒烟同环境"口径（冒烟脚本连的就是这台 MySQL）；</li>
 *   <li><strong>@SpringBootTest + MockMvc 而非 @WebMvcTest</strong>：被测链路是
 *       三级鉴权链（JwtAuthInterceptor → PermissionInterceptor → PermissionAspect）
 *       + LoginGuard + RefreshTokenService + MyBatis 全链路，@WebMvcTest 只加载
 *       Web 层，鉴权链与数据层都要 mock，"401/403/423 状态码口径"这个最核心的
 *       回归目标反而测不到；</li>
 *   <li><strong>MOCK webEnvironment（不占 8080）</strong>：MockMvc 走完整
 *       DispatcherServlet 链（拦截器/参数解析/异常处理全真），但不起真实
 *       Tomcat 端口，可与冒烟脚本并行不冲突；</li>
 *   <li><strong>captcha 关闭</strong>：{@code gradeboot.login.captcha-enabled=false}
 *       仅测试 JVM 生效（与冒烟脚本 -D 开关同口径），不影响生产默认 true。</li>
 * </ul>
 *
 * <p><strong>数据清理策略（严禁污染种子）</strong>：种子口径为 sys_user=3 /
 * student=30 / score published=85 / class=6 / warning=3 / notification=3。
 * 本基类 @AfterAll 清空 sys_login_token（种子无 token 行，全删即恢复种子态）；
 * 其余清理（动态教学班及其成绩/通知/预警）由子类 @AfterAll 显式执行，
 * 口径与 smoke-m7 cleanup 一致（notifications/warnings 保留 id 1-3 种子行）。
 * sys_audit_log 不清理——审计表按设计持续累积，冒烟本身也写审计，且自检
 * 清单不含该表；各测试类 Javadoc 均注明自身副作用。</p>
 *
 * <p>异步时序注意：成绩发布触发 AFTER_COMMIT 异步监听器（notifyExecutor/
 * warnExecutor）写通知与预警，子类清理前必须等待其落库完成（见
 * ScorePublishMockMvcTest 的等待逻辑），否则"清理先于插入"会留下残留行。</p>
 *
 * @author 20240395严浩睿
 */
@SpringBootTest(properties = "gradeboot.login.captcha-enabled=false")
@AutoConfigureMockMvc
@ExtendWith(SpringExtension.class)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
public abstract class AbstractMockMvcIntegrationTest {

    /** MockMvc（完整 DispatcherServlet 链，含三级鉴权拦截器） */
    @Autowired
    protected MockMvc mockMvc;

    /** 登录令牌 Mapper（登录/刷新副作用清理） */
    @Autowired
    protected SysLoginTokenMapper sysLoginTokenMapper;

    /** 通知 Mapper（发布通知清理） */
    @Autowired
    protected SysNotificationMapper sysNotificationMapper;

    /** 预警 Mapper（预警 upsert 清理） */
    @Autowired
    protected BizWarningMapper bizWarningMapper;

    /** 成绩 Mapper（动态班成绩行清理） */
    @Autowired
    protected BizScoreMapper bizScoreMapper;

    /** 教学班 Mapper（动态班清理） */
    @Autowired
    protected BizClassMapper bizClassMapper;

    /**
     * 收尾：清空 sys_login_token（种子表无 token 行，全删即恢复种子态）。
     *
     * <p>登录/刷新/登出全链路会在 sys_login_token 留行（含 revoked 行），
     * 本清理保证测试不向该表泄漏会话痕迹。</p>
     */
    @AfterAll
    void cleanLoginTokens() {
        sysLoginTokenMapper.delete(null);
    }
}
