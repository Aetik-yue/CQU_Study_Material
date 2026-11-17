package com.cqu.gradeboot.event;

import com.cqu.gradeboot.rbac.entity.SysAuditLog;
import com.cqu.gradeboot.rbac.mapper.SysAuditLogMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

/**
 * 审计事件监听器（@Async 异步消费，落库 sys_audit_log，M2.1）。
 *
 * <p>要点（附录A 坑 6）：{@code @Async} 方法必须 public 且由 Spring 事件机制
 * 经代理调用——本监听方法由 ApplicationEventMulticaster 直接调起容器中的代理对象，
 * 不存在同类自调用，可安全走 auditExecutor 线程池。</p>
 *
 * <p>失败策略：落库异常仅 log.error，绝不外抛——审计是旁路，不能拖垮业务主流程
 * （任务线程抛出的异常会进入 @Async 的 UncaughtExceptionHandler，不会传播给发布方，
 * 此处再兜一层保证 Mapper 级失败也不刷屏堆栈）。</p>
 *
 * @author 20240395严浩睿
 */
@Component
public class AuditEventListener {

    /** 日志记录器 */
    private static final Logger log = LoggerFactory.getLogger(AuditEventListener.class);

    /** 审计日志 Mapper */
    private final SysAuditLogMapper sysAuditLogMapper;

    /**
     * 构造注入。
     *
     * @param sysAuditLogMapper 审计日志 Mapper
     */
    public AuditEventListener(SysAuditLogMapper sysAuditLogMapper) {
        this.sysAuditLogMapper = sysAuditLogMapper;
    }

    /**
     * 消费审计事件并异步落库（auditExecutor：core1/max2/queue1000）。
     *
     * @param event 审计事件（由 AuditPublisher 发布）
     */
    @Async("auditExecutor")
    @EventListener(AuditEvent.class)
    public void onAuditEvent(AuditEvent event) {
        try {
            SysAuditLog row = new SysAuditLog();
            row.setUserId(event.getUserId());
            row.setUsername(event.getUsername());
            row.setModule(event.getModule());
            row.setOperation(event.getOperation());
            row.setTarget(event.getTarget());
            row.setResult(event.getResult());
            row.setErrorMsg(event.getErrorMsg());
            row.setIp(event.getIp());
            row.setDurationMs(event.getDurationMs());
            sysAuditLogMapper.insert(row);
        } catch (Exception e) {
            // 审计失败不拖垮业务：只记错误日志，不外抛
            log.error("[audit] failed to persist audit event: module={} operation={}",
                    event.getModule(), event.getOperation(), e);
        }
    }
}
