package com.cqu.gradecloud.outbox;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cqu.gradecloud.api.client.AuthInternalClient;
import com.cqu.gradecloud.api.dto.NotificationPushReq;
import com.cqu.gradecloud.common.Result;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * 本地事务消息表（Outbox）落库与定时补偿投递器。
 *
 * @author 20240395严浩睿
 */
@Service
public class OutboxRelayService {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelayService.class);
    private static final int MAX_RETRIES = 6;

    private final BizOutboxEventMapper outboxMapper;
    private final AuthInternalClient authClient;
    private final ObjectMapper objectMapper;

    public OutboxRelayService(BizOutboxEventMapper outboxMapper,
                              AuthInternalClient authClient,
                              ObjectMapper objectMapper) {
        this.outboxMapper = outboxMapper;
        this.authClient = authClient;
        this.objectMapper = objectMapper;
    }

    /**
     * 在当前业务事务中登记一条待投递通知事件。
     */
    public void enqueueNotification(Long userId, String title, String content, String type) {
        if (userId == null) {
            return;
        }
        String eventNo = "EVT-" + UUID.randomUUID().toString().replace("-", "").substring(0, 20);
        NotificationPushReq payload = new NotificationPushReq();
        payload.setEventNo(eventNo);
        payload.setUserId(userId);
        payload.setTitle(title);
        payload.setContent(content);
        payload.setType(type);

        BizOutboxEvent ev = new BizOutboxEvent();
        ev.setEventNo(eventNo);
        ev.setEventType("NOTIFICATION");
        try {
            ev.setPayloadJson(objectMapper.writeValueAsString(payload));
        } catch (Exception e) {
            throw new IllegalStateException("序列化 Outbox 事件失败", e);
        }
        ev.setStatus("PENDING");
        ev.setRetryCount(0);
        ev.setNextRetryAt(LocalDateTime.now());
        ev.setCreatedAt(LocalDateTime.now());
        outboxMapper.insert(ev);
    }

    /**
     * 立即尝试投递（事务提交后由监听器触发，降低端到端推送延迟；失败由定时补偿器接管）。
     */
    public void flushPendingNow() {
        LocalDateTime now = LocalDateTime.now();
        List<BizOutboxEvent> list = outboxMapper.selectList(
                new LambdaQueryWrapper<BizOutboxEvent>()
                        .eq(BizOutboxEvent::getStatus, "PENDING")
                        .le(BizOutboxEvent::getNextRetryAt, now)
                        .orderByAsc(BizOutboxEvent::getId)
                        .last("LIMIT 50"));
        for (BizOutboxEvent ev : list) {
            dispatchOne(ev);
        }
    }

    @Scheduled(fixedDelay = 5000)
    public void scheduledRelay() {
        flushPendingNow();
    }

    private void dispatchOne(BizOutboxEvent ev) {
        try {
            NotificationPushReq req = objectMapper.readValue(ev.getPayloadJson(), NotificationPushReq.class);
            Result<Void> r = authClient.pushNotification(req);
            if (r != null && r.getCode() == 0) {
                ev.setStatus("SENT");
                ev.setSentAt(LocalDateTime.now());
                outboxMapper.updateById(ev);
                return;
            }
            markRetry(ev, r == null ? "null response" : r.getMessage());
        } catch (Exception ex) {
            markRetry(ev, ex.getMessage());
        }
    }

    private void markRetry(BizOutboxEvent ev, String reason) {
        int next = (ev.getRetryCount() == null ? 0 : ev.getRetryCount()) + 1;
        ev.setRetryCount(next);
        if (next >= MAX_RETRIES) {
            ev.setStatus("DEAD");
            log.error("[Outbox] event {} exhausted retries -> DEAD: {}", ev.getEventNo(), reason);
        } else {
            long delaySec = (long) Math.pow(2, next);
            ev.setNextRetryAt(LocalDateTime.now().plusSeconds(delaySec));
            log.warn("[Outbox] event {} delivery failed (retry={}), next in {}s: {}",
                    ev.getEventNo(), next, delaySec, reason);
        }
        outboxMapper.updateById(ev);
    }
}
