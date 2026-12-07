package com.cqu.rbac.service;

import com.cqu.rbac.domain.dto.BizTaskSubmitDTO;
import com.cqu.rbac.domain.entity.BizTask;

import java.util.List;

/**
 * 虚拟业务系统服务：报表生成等长时任务的提交、查询、取消与结果读取。
 * <p>权限注解 / 审计注解标注在实现类方法上。</p>
 */
public interface BizTaskService {

    /** 提交报表任务（立即返回，后台线程异步执行） */
    BizTask submit(BizTaskSubmitDTO dto);

    /** 查询当前用户可见的任务（按数据权限过滤） */
    List<BizTask> list(int limit);

    /** 查看任务详情（校验数据权限） */
    BizTask get(Long id);

    /** 取消任务（仅排队中/执行中） */
    void cancel(Long id);

    /** 读取成功任务的结果摘要 + 文件预览 */
    String readResult(Long id);

    /** 当前用户可见的进行中任务数（仪表盘用） */
    long countRunning();

    /** 当前用户可见的今日完成任务数（仪表盘用） */
    long countCompletedToday();
}
