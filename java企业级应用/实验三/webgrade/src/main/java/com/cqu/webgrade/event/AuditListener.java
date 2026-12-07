package com.cqu.webgrade.event;

import com.cqu.webgrade.dao.AuditLogDao;
import com.cqu.webgrade.domain.entity.AuditLog;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 审计监听者：把 AuditEvent 异步写入 sys_audit_log（观察者模式落点之一）。
 * <p>
 * 在事件总线单工作线程中执行，绝不阻塞业务线程；写库失败仅记日志不外抛。
 */
public class AuditListener implements AppEventListener<AuditEvent> {

    private static final Logger log = LoggerFactory.getLogger(AuditListener.class);

    private final AuditLogDao auditLogDao;

    public AuditListener(AuditLogDao auditLogDao) {
        this.auditLogDao = auditLogDao;
    }

    @Override
    public Class<AuditEvent> eventType() {
        return AuditEvent.class;
    }

    @Override
    public void onEvent(AuditEvent e) {
        try {
            AuditLog a = new AuditLog();
            a.setUserId(e.userId());
            a.setUsername(e.username());
            a.setModule(e.module());
            a.setOperation(e.operation());
            a.setTargetObject(e.targetObject());
            a.setDetail(e.detail());
            a.setResult(e.result());
            a.setDurationMs(e.durationMs());
            a.setErrorMessage(e.errorMessage());
            a.setClient(e.client());
            auditLogDao.insert(a);
        } catch (Exception ex) {
            log.error("审计落库失败: {}", e, ex);
        }
    }
}
