package com.cqu.gradeboot.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.ThreadPoolExecutor;

/**
 * 异步线程池装配（审计旁路 + 任务执行，M2.1）。
 *
 * <p>两个独立线程池实现资源隔离：</p>
 * <ul>
 *   <li>{@code auditExecutor}：审计事件落库（core1/max2/queue1000）——审计是旁路，
 *       低频且必须与业务线程隔离，队列缓冲防突发；规模固定不配置化（来源：
 *       implement.md M2.1 的既定规格，审计单线程落库足够，洪峰靠 CallerRuns 降级）；</li>
 *   <li>{@code taskExecutor}：Excel 导入等长任务（core/max=core*2/queue100，
 *       core 从 {@code gradeboot.task.pool-size} 读取，默认 2）——
 *       队列满时 CallerRuns 反压（提交线程自己执行，不丢任务不抛异常）。</li>
 * </ul>
 *
 * <p>两个池均使用 {@link ThreadPoolExecutor.CallerRunsPolicy}：
 * 审计洪峰（如低权限脚本批量刷 403 鉴权失败审计）时降级为提交线程同步落库，
 * 而非默认 AbortPolicy 抛 RejectedExecutionException 打穿业务线程
 * （附录A 坑 27）；任务池同理保任务不丢。</p>
 *
 * <p>{@code @Async("auditExecutor")} / {@code @Async("taskExecutor")} 按名字引用；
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
}
