package com.cqu.gradeboot.rbac.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.cqu.gradeboot.biz.TaskStatus;
import com.cqu.gradeboot.common.BizException;
import com.cqu.gradeboot.common.ErrorCode;
import com.cqu.gradeboot.common.PageResult;
import com.cqu.gradeboot.biz.entity.BizTask;
import com.cqu.gradeboot.biz.mapper.BizTaskMapper;
import com.cqu.gradeboot.rbac.dto.TaskPageQuery;
import com.cqu.gradeboot.rbac.entity.SysUser;
import com.cqu.gradeboot.rbac.mapper.SysUserMapper;
import com.cqu.gradeboot.rbac.vo.TaskDetailVO;
import com.cqu.gradeboot.rbac.vo.TaskVO;
import com.cqu.gradeboot.security.DataScope;
import com.cqu.gradeboot.security.LoginUser;
import com.cqu.gradeboot.security.UserContext;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 异步任务<strong>查询</strong> Service（M3，/api/tasks，权限码 rbac:task）。
 *
 * <p><strong>读写边界定界（评审整改 B3）</strong>：查询 API 留在 rbac 包
 * （本类 + TaskController，权限码 rbac:task，plan §5.1 权威表口径）；
 * M6 写侧状态机（Excel 导入任务 QUEUED→RUNNING→SUCCESS/FAILED 的状态流转写库）
 * 放 task/ 包并复用 {@link TaskStatus} 枚举——查询与写侧共用
 * biz_task.status 字面量为唯一事实源，两侧不得各自发明状态字符串
 * （该口径同步登记 implement.md M6 小节）。</p>
 *
 * <p>任务行由 M6（Excel 成绩导入）写入，M3 先保证查询接口可用。</p>
 *
 * <p>数据权限（plan §5.1：/api/tasks 归 rbac:task 但 TEACHER 仅本人任务可见）：
 * Service 内按 {@code LoginUser.dataScope} 判定——ADMIN（ALL）看全部；
 * 其余角色一律强制 {@code operator_id = 当前用户}（SELF/NONE 均只看本人发起，
 * 即便教师持有他人任务 id 也拿不到数据）。</p>
 *
 * @author 20240395严浩睿
 */
@Service
public class TaskService {

    /** 任务 Mapper（biz_task） */
    private final BizTaskMapper bizTaskMapper;

    /** 用户 Mapper（发起人姓名批量组装） */
    private final SysUserMapper sysUserMapper;

    /**
     * 构造注入。
     *
     * @param bizTaskMapper 任务 Mapper
     * @param sysUserMapper 用户 Mapper
     */
    public TaskService(BizTaskMapper bizTaskMapper, SysUserMapper sysUserMapper) {
        this.bizTaskMapper = bizTaskMapper;
        this.sysUserMapper = sysUserMapper;
    }

    /**
     * 分页查询任务列表（数据权限：ADMIN 全部，其余仅本人发起）。
     *
     * @param query 分页查询参数
     * @return 任务分页
     * @throws BizException status 过滤值不是合法 TaskStatus 枚举名（400）
     */
    public PageResult<TaskVO> page(TaskPageQuery query) {
        LambdaQueryWrapper<BizTask> wrapper = new LambdaQueryWrapper<>();
        LoginUser user = UserContext.getRequired();
        // 数据权限：ALL 放行；SELF/NONE 仅本人发起的任务（operator_id 强制过滤）
        if (user.getDataScope() != DataScope.ALL) {
            wrapper.eq(BizTask::getOperatorId, user.getUserId());
        }
        if (query.getKeyword() != null && !query.getKeyword().isBlank()) {
            String kw = query.getKeyword().trim();
            wrapper.and(w -> w.like(BizTask::getTaskNo, kw).or().like(BizTask::getTaskType, kw));
        }
        if (query.getStatus() != null && !query.getStatus().isBlank()) {
            // 状态过滤改用枚举名匹配（评审整改 B3）：非法状态名直接 400，不再静默空结果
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
        // 发起人姓名批量组装（M34 收尾清理）：一次 selectBatchIds，禁止逐行点查
        Map<Long, String> operatorNames = resolveOperatorNames(page.getRecords());
        List<TaskVO> records = page.getRecords().stream()
                .map(task -> toVO(task, operatorNames.get(task.getOperatorId())))
                .collect(Collectors.toList());
        return PageResult.of(records, page.getTotal(), page.getSize(), page.getCurrent());
    }

    /**
     * 按任务编号查详情（本人或 ADMIN，越权 403）。
     *
     * <p>返回类型 {@link TaskDetailVO}（M6 契约钉死的详情端点签名）——
     * 与 {@link TaskVO} 字段完全一致（前者继承后者，无新增字段），
     * 字段事实源唯一，见 TaskDetailVO 类 Javadoc 的兼容性决策。</p>
     *
     * @param taskNo 任务编号
     * @return 任务详情 VO
     * @throws BizException 任务不存在 404 / 越权 403
     */
    public TaskDetailVO detail(String taskNo) {
        LoginUser user = UserContext.getRequired();
        BizTask task = bizTaskMapper.selectOne(
                new LambdaQueryWrapper<BizTask>().eq(BizTask::getTaskNo, taskNo));
        if (task == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "任务不存在：" + taskNo);
        }
        // 单查越权判定：非 ADMIN 只能查看本人发起的任务（实体 operator_id 关联判断）
        if (user.getDataScope() != DataScope.ALL
                && !user.getUserId().equals(task.getOperatorId())) {
            throw new BizException(ErrorCode.FORBIDDEN, "只能查看本人发起的任务");
        }
        return toVO(task, resolveOperatorNames(List.of(task)).get(task.getOperatorId()));
    }

    /**
     * 批量解析发起人姓名（operator_id -&gt; sys_user.realName，空则兜底 username）。
     *
     * <p>M34 收尾清理：page/detail 的 VO 一并携带 operatorName，前端任务页
     * 操作人列直接消费；收集 operator_id 后一次 selectBatchIds，禁止逐行点查。</p>
     *
     * @param tasks 任务实体列表
     * @return operator_id -&gt; 展示名（realName 优先，兜底 username）
     */
    private Map<Long, String> resolveOperatorNames(List<BizTask> tasks) {
        Set<Long> operatorIds = tasks.stream().map(BizTask::getOperatorId)
                .filter(id -> id != null && id != 0L).collect(Collectors.toSet());
        if (operatorIds.isEmpty()) {
            return Map.of();
        }
        return sysUserMapper.selectBatchIds(operatorIds).stream()
                .collect(Collectors.toMap(SysUser::getId,
                        user -> user.getRealName() == null || user.getRealName().isBlank()
                                ? user.getUsername() : user.getRealName(),
                        (a, b) -> a));
    }

    /**
     * 实体转 VO（operatorName 由调用方批量解析后传入）。
     *
     * <p>产出 {@link TaskDetailVO}（继承 {@link TaskVO} 无新增字段）——
     * page 的 {@code List<TaskVO>} 与 detail 的 {@code TaskDetailVO}
     * 共用同一组装实现，列表/详情字段口径永不漂移（M6 兼容性决策）。</p>
     *
     * @param task         任务实体
     * @param operatorName 发起人姓名（realName 兜底 username，可为 null）
     * @return 任务详情 VO（IS-A TaskVO）
     */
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
