package com.cqu.gradecloud.rbac.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.cqu.gradecloud.api.client.AuthInternalClient;
import com.cqu.gradecloud.biz.TaskStatus;
import com.cqu.gradecloud.biz.entity.BizTask;
import com.cqu.gradecloud.biz.mapper.BizTaskMapper;
import com.cqu.gradecloud.common.BizException;
import com.cqu.gradecloud.common.ErrorCode;
import com.cqu.gradecloud.common.PageResult;
import com.cqu.gradecloud.common.Result;
import com.cqu.gradecloud.rbac.dto.TaskPageQuery;
import com.cqu.gradecloud.rbac.vo.TaskDetailVO;
import com.cqu.gradecloud.rbac.vo.TaskVO;
import com.cqu.gradecloud.security.DataScope;
import com.cqu.gradecloud.security.LoginUser;
import com.cqu.gradecloud.security.UserContext;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

/**
 * 异步任务读侧查询 Service（{@code gradecloud-score}，经 {@link AuthInternalClient} 批量解析发起人姓名）。
 *
 * @author 20240395严浩睿
 */
@Service
public class TaskService {

    private final BizTaskMapper bizTaskMapper;
    private final AuthInternalClient authInternalClient;

    public TaskService(BizTaskMapper bizTaskMapper, AuthInternalClient authInternalClient) {
        this.bizTaskMapper = bizTaskMapper;
        this.authInternalClient = authInternalClient;
    }

    /**
     * 分页查询异步任务（ADMIN 全部，其余仅本人发起）。
     */
    public PageResult<TaskVO> page(TaskPageQuery query) {
        LambdaQueryWrapper<BizTask> wrapper = new LambdaQueryWrapper<>();
        LoginUser user = UserContext.getRequired();
        if (user.getDataScope() != DataScope.ALL) {
            wrapper.eq(BizTask::getOperatorId, user.getUserId());
        }
        if (query.getKeyword() != null && !query.getKeyword().isBlank()) {
            String kw = query.getKeyword().trim();
            wrapper.and(w -> w.like(BizTask::getTaskNo, kw).or().like(BizTask::getTaskType, kw));
        }
        if (query.getStatus() != null && !query.getStatus().isBlank()) {
            TaskStatus status = TaskStatus.fromName(query.getStatus());
            if (status == null) {
                StringBuilder names = new StringBuilder();
                for (TaskStatus ts : TaskStatus.values()) {
                    names.append(names.length() == 0 ? "" : "/").append(ts.name());
                }
                throw new BizException(ErrorCode.BAD_REQUEST, "status 仅支持 " + names);
            }
            wrapper.eq(BizTask::getStatus, status.name());
        }
        wrapper.orderByDesc(BizTask::getId);
        Page<BizTask> page = bizTaskMapper.selectPage(new Page<>(query.getPage(), query.getSize()), wrapper);
        Map<Long, String> operatorNames = resolveOperatorNames(page.getRecords());
        List<TaskVO> records = page.getRecords().stream()
                .map(task -> toVO(task, operatorNames.get(task.getOperatorId())))
                .collect(Collectors.toList());
        return PageResult.of(records, page.getTotal(), page.getSize(), page.getCurrent());
    }

    /**
     * 按任务编号查询详情（本人或 ADMIN）。
     */
    public TaskDetailVO detail(String taskNo) {
        LoginUser user = UserContext.getRequired();
        BizTask task = bizTaskMapper.selectOne(
                new LambdaQueryWrapper<BizTask>().eq(BizTask::getTaskNo, taskNo));
        if (task == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "任务不存在：" + taskNo);
        }
        if (user.getDataScope() != DataScope.ALL && !user.getUserId().equals(task.getOperatorId())) {
            throw new BizException(ErrorCode.FORBIDDEN, "只能查看本人发起的任务");
        }
        return toVO(task, resolveOperatorNames(List.of(task)).get(task.getOperatorId()));
    }

    private Map<Long, String> resolveOperatorNames(List<BizTask> tasks) {
        List<Long> operatorIds = tasks.stream()
                .map(BizTask::getOperatorId)
                .filter(id -> id != null && id != 0L)
                .distinct()
                .collect(Collectors.toList());
        if (operatorIds.isEmpty()) {
            return Collections.emptyMap();
        }
        try {
            Result<Map<Long, String>> res = authInternalClient.getUserNames(operatorIds);
            return res != null && res.getCode() == 0 && res.getData() != null
                    ? res.getData() : Collections.emptyMap();
        } catch (Exception e) {
            return Collections.emptyMap();
        }
    }

    private TaskDetailVO toVO(BizTask task, String operatorName) {
        TaskDetailVO vo = new TaskDetailVO();
        vo.setId(task.getId());
        vo.setTaskNo(task.getTaskNo());
        vo.setTaskType(task.getTaskType());
        vo.setStatus(task.getStatus());
        vo.setProgress(task.getProgress());
        vo.setTotal(task.getTotal());
        vo.setSuccessCount(task.getSuccessCount());
        vo.setFailedCount(task.getFailedCount());
        vo.setResultSummary(task.getResultSummary());
        vo.setOperatorId(task.getOperatorId());
        vo.setOperatorName(operatorName);
        vo.setCreatedAt(task.getCreatedAt());
        vo.setFinishedAt(task.getFinishedAt());
        return vo;
    }
}
