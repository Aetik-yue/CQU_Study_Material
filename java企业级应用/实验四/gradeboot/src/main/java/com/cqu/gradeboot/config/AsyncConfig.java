package com.cqu.gradeboot.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.ThreadPoolExecutor;

/**
 * 异步线程池装配（审计旁路 + 任务执行 + 发布通知 + 学业预警，M2.1 / M5.2 / M7.1）。
 *
 * <p>四个独立线程池实现资源隔离：</p>
 * <ul>
 *   <li>{@code auditExecutor}：审计事件落库（core1/max2/queue1000）——审计是旁路，
 *       低频且必须与业务线程隔离，队列缓冲防突发；规模固定不配置化（来源：
 *       implement.md M2.1 的既定规格，审计单线程落库足够，洪峰靠 CallerRuns 降级）；</li>
 *   <li>{@code taskExecutor}：Excel 导入等长任务（core/max=core*2/queue100，
 *       core 从 {@code gradeboot.task.pool-size} 读取，默认 2）——
 *       队列满时 CallerRuns 反压（提交线程自己执行，不丢任务不抛异常）；</li>
 *   <li>{@code notifyExecutor}：成绩发布通知落库（core1/max2/queue1000，
 *       M5.2 评审整改新增）——通知与审计/导入三池隔离：发布高峰期的逐生写通知
 *       不会占满 taskExecutor 的 queue100（M6 大批量导入），也不会与审计抢
 *       auditExecutor；队列 1000 吸收批量发布洪峰，满时 CallerRuns 降级。</li>
 *   <li>{@code warnExecutor}：学业预警评估落库（core1/max2/queue1000，M7.1 新增）——
 *       预警评估由成绩发布事件触发（{@code WarningEvaluator}），与发布通知同属
 *       AFTER_COMMIT 后的业务承诺链但<strong>独立成池</strong>：预警评估含 upsert
 *       写（比纯通知 insert 重），独立小池保证通知写不被预警 upsert 拖慢、预警也不被
 *       通知/导入挤占；队列 1000 吸收批量发布洪峰，满时 CallerRuns 降级
 *       （与另三池同口径，附录A 坑 27）。</li>
 * </ul>
 *
 * <p>四个池均使用 {@link ThreadPoolExecutor.CallerRunsPolicy}：
 * 审计洪峰（如低权限脚本批量刷 403 鉴权失败审计）时降级为提交线程同步落库，
 * 而非默认 AbortPolicy 抛 RejectedExecutionException 打穿业务线程
 * （附录A 坑 27）；任务池同理保任务不丢；通知/预警池同理保业务承诺不丢
 * （但注意：AFTER_COMMIT 阶段降级由提交线程执行，见监听器 Javadoc）。</p>
 *
 * <p>{@code @Async("auditExecutor")} / {@code @Async("taskExecutor")} /
 * {@code @Async("notifyExecutor")} / {@code @Async("warnExecutor")} 按名字引用；
 * 监听方法必须 public 且经代理调用（附录A 坑 6：同类自调用不走代理）。</p>
 *
 * @author 20240395严浩睿
 */
@Configuration
@EnableAsync
public class AsyncConfig {

    /** 任务池核心线程数（gradeboot.task.pool-size，application.yml 已有同名配置项，读取以消除 yml 死配置与硬编码漂移） */
    @Value("${gradeboot.task.pool-size:2}")
    private int taskPoolSize;

    /**
     * 审计事件线程池：core1/max2/queue1000（低频旁路，够用且不与业务抢资源）。
     *
     * <p>CallerRunsPolicy：队列满（审计洪峰）时由提交线程同步落库而非拒绝——
     * 审计降级变慢可以接受，但绝不允许 RejectedExecutionException 打穿业务。</p>
     *
     * @return auditExecutor
     */
    @Bean("auditExecutor")
    public ThreadPoolTaskExecutor auditExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(1);
        executor.setMaxPoolSize(2);
        executor.setQueueCapacity(1000);
        executor.setThreadNamePrefix("audit-");
        // 审计洪峰时降级为同步落库而非打穿业务（附录A 坑 27，与 taskExecutor 口径一致）
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
        return executor;
    }

    /**
     * 异步任务线程池：core=gradeboot.task.pool-size（默认 2）、max=core*2、queue100，
     * 队列满时 CallerRuns 反压。
     *
     * <p>CallerRuns：任务队列满时由提交线程（Tomcat 工作线程）直接执行，
     * 天然形成背压——宁可请求变慢也不丢导入任务、不抛 RejectedExecutionException。</p>
     *
     * @return taskExecutor
     */
    @Bean("taskExecutor")
    public ThreadPoolTaskExecutor taskExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(taskPoolSize);
        executor.setMaxPoolSize(taskPoolSize * 2);
        executor.setQueueCapacity(100);
        executor.setThreadNamePrefix("task-");
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
        return executor;
    }

    /**
     * 发布通知线程池：core1/max2/queue1000（M5.2 评审整改，通知与审计/导入三池隔离）。
     *
     * <p>隔离动机：成绩发布是"一次发布、N 条通知"的写放大场景，若复用
     * taskExecutor（queue 仅 100）会被导入任务挤占，复用 auditExecutor
     * 又会把通知降级成审计旁路语义（通知失败必须 error 暴露，与审计 warn 不同）。
     * 独立小池 + 大队列：M6 大批量导入跑在 taskExecutor 时，发布通知不阻塞、
     * 不被拒。</p>
     *
     * <p>CallerRunsPolicy：队列满（极端批量发布）时由提交线程同步落库而非拒绝——
     * 通知是对学生的业务承诺，宁可发布请求慢一步也不丢通知、不抛
     * RejectedExecutionException 打穿发布链路（与另两池同口径）。</p>
     *
     * @return notifyExecutor
     */
    @Bean("notifyExecutor")
    public ThreadPoolTaskExecutor notifyExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(1);
        executor.setMaxPoolSize(2);
        executor.setQueueCapacity(1000);
        executor.setThreadNamePrefix("notify-");
        // 通知洪峰时降级为同步落库而非打穿发布链路（附录A 坑 27，三池同口径）
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
        return executor;
    }

    /**
     * 学业预警评估线程池：core1/max2/queue1000（M7.1 新增，第四池）。
     *
     * <p>隔离动机：{@code WarningEvaluator} 监听 {@code ScorePublishedEvent}
     * （AFTER_COMMIT + warnExecutor），做"单科不及格 upsert + 行政班 GPA upsert"
     * 两类写（含查询-判断-更新，比 notifyExecutor 的纯 insert 重）。若与通知共用
     * notifyExecutor，批量发布时预警 upsert 会拖慢逐生通知写；若与导入共用
     * taskExecutor（queue 仅 100），大批量导入场景下预警评估可能被拒。
     * 独立小池 + 大队列：预警评估不阻塞通知、不被导入挤占。</p>
     *
     * <p>CallerRunsPolicy：队列满（极端批量发布）时由提交线程同步执行而非拒绝——
     * 预警是业务承诺（implement.md M7.1），宁可发布请求慢一步也不丢预警、
     * 不抛 RejectedExecutionException 打穿发布链路（与另三池同口径，附录A 坑 27）。</p>
     *
     * @return warnExecutor
     */
    @Bean("warnExecutor")
    public ThreadPoolTaskExecutor warnExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(1);
        executor.setMaxPoolSize(2);
        executor.setQueueCapacity(1000);
        executor.setThreadNamePrefix("warn-");
        // 预警洪峰时降级为同步评估而非打穿发布链路（附录A 坑 27，四池同口径）
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
        return executor;
    }
}
