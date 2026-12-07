package com.cqu.webgrade.event;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 事件总线（单例 + 观察者模式）。
 * <p>
 * 发布/订阅解耦：业务方只管 {@link #post(Object)}，监听者（审计落库、站内通知、
 * 成绩预警、WebSocket 推送）各自独立响应，互不影响业务主流程。
 * 所有事件由单工作线程异步消费——保证监听者逻辑不阻塞 HTTP 线程。
 */
public final class EventBus {

    private static final Logger log = LoggerFactory.getLogger(EventBus.class);

    private static final EventBus INSTANCE = new EventBus();

    private final List<AppEventListener<?>> listeners = new CopyOnWriteArrayList<>();
    private final ExecutorService worker;
    private final AtomicInteger posted = new AtomicInteger();
    private final AtomicInteger dropped = new AtomicInteger();

    private EventBus() {
        worker = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "event-bus-worker");
            t.setDaemon(true);
            return t;
        });
    }

    public static EventBus getInstance() {
        return INSTANCE;
    }

    /** 注册监听者（线程安全，可在任意时刻注册） */
    public void register(AppEventListener<?> listener) {
        listeners.add(listener);
        log.info("事件监听者注册: {} (共{}个)", listener.getClass().getSimpleName(), listeners.size());
    }

    /**
     * 异步发布事件：提交到事件工作线程，由匹配类型的监听者处理。
     * 事件对象应视为不可变；发布后业务方不得再修改。
     */
    public void post(Object event) {
        posted.incrementAndGet();
        worker.execute(() -> {
            for (AppEventListener<?> l : listeners) {
                if (l.eventType().isInstance(event)) {
                    try {
                        dispatch(l, event);
                    } catch (Exception e) {
                        log.error("事件监听者处理失败: {} <- {}", l.getClass().getSimpleName(), event, e);
                    }
                }
            }
        });
    }

    /** 匹配后调用（捕获泛型通配） */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private void dispatch(AppEventListener listener, Object event) {
        listener.onEvent(event);
    }

    /** 监听者数量（监控页展示） */
    public int listenerCount() {
        return listeners.size();
    }

    /** 已发布事件总数 */
    public int postedCount() {
        return posted.get();
    }

    /** 销毁（容器关闭时调用）：停止接收新事件并等待在途事件完成 */
    public void shutdown() {
        worker.shutdown();
    }
}
