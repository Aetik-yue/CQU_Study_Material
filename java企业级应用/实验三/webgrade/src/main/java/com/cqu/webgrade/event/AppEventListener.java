package com.cqu.webgrade.event;

/**
 * 应用事件监听者接口（观察者模式）。
 * <p>
 * 泛型参数声明感兴趣的事件类型，EventBus 按 {@link #eventType()} 匹配分发。
 * 实现者如 NotificationListener（站内通知）、AuditListener（审计）等。
 *
 * @param <E> 事件类型
 */
public interface AppEventListener<E> {

    /** 声明监听的事件类型（用于总线分发匹配） */
    Class<E> eventType();

    /** 处理事件（在事件总线的工作线程中执行，允许落库等耗时操作） */
    void onEvent(E event);
}
