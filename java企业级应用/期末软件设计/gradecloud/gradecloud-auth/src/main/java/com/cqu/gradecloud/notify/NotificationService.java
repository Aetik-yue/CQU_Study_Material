package com.cqu.gradecloud.notify;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.cqu.gradecloud.common.BizException;
import com.cqu.gradecloud.common.ErrorCode;
import com.cqu.gradecloud.common.PageResult;
import com.cqu.gradecloud.rbac.entity.SysNotification;
import com.cqu.gradecloud.rbac.mapper.SysNotificationMapper;
import com.cqu.gradecloud.security.LoginUser;
import com.cqu.gradecloud.security.UserContext;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 站内通知 Service（通知中心查询/已读侧，M7.2）。
 *
 * <p><strong>本人强制口径</strong>：四个方法（列表/未读数/单条已读/全部已读）的
 * user_id 一律取 {@link UserContext#getRequired()} 当前登录账号，<strong>不信任
 * 任何请求参数</strong>——单条已读对非本人通知 404（不存在）/403（越权），
 * 与 TaskService.detail 的单行判定模式一致（不存在 404 + 越权 403）。</p>
 *
 * <p>分页走 MyBatis-Plus {@link Page}（PaginationInnerInterceptor 已在
 * MybatisPlusConfig 注册，附录A 坑 2），排序 created_at 降序 + id 降序
 * （同秒批量插入按 id 稳定倒序）。</p>
 *
 * <p><strong>为什么不审计</strong>：通知已读是个人轻量操作（不涉及他人数据与
 * 权限判定），与全局约定"查询/导出不审计"同口径；通知的<strong>产生</strong>侧
 * （成绩发布/任务完成/预警生成）已由各自业务埋点与通知事件链覆盖。</p>
 *
 * @author 20240395严浩睿
 */
@Service
public class NotificationService {

    /** 通知 Mapper */
    private final SysNotificationMapper sysNotificationMapper;

    /**
     * 构造注入。
     *
     * @param sysNotificationMapper 通知 Mapper
     */
    public NotificationService(SysNotificationMapper sysNotificationMapper) {
        this.sysNotificationMapper = sysNotificationMapper;
    }

    /**
     * 分页查询本人通知（created_at/id 倒序，最新在前）。
     *
     * @param query 分页参数（page/size；user_id 由登录态强制，不接受入参）
     * @return 通知分页
     */
    public PageResult<NotificationVO> page(NotificationPageQuery query) {
        Long userId = UserContext.getRequired().getUserId();
        Page<SysNotification> page = new Page<>(query.getPage(), query.getSize());
        LambdaQueryWrapper<SysNotification> wrapper = new LambdaQueryWrapper<SysNotification>()
                .eq(SysNotification::getUserId, userId)
                .orderByDesc(SysNotification::getCreatedAt)
                .orderByDesc(SysNotification::getId);
        Page<SysNotification> result = sysNotificationMapper.selectPage(page, wrapper);
        List<NotificationVO> records = result.getRecords().stream()
                .map(NotificationService::toVO)
                .toList();
        return PageResult.of(records, result.getTotal(), result.getSize(), result.getCurrent());
    }

    /**
     * 查询本人未读数（红点 badge 数据源，命中 (user_id, is_read) 联合索引）。
     *
     * @return 未读通知条数
     */
    public long unreadCount() {
        Long userId = UserContext.getRequired().getUserId();
        Long count = sysNotificationMapper.selectCount(new LambdaQueryWrapper<SysNotification>()
                .eq(SysNotification::getUserId, userId)
                .eq(SysNotification::getIsRead, 0));
        return count == null ? 0L : count;
    }

    /**
     * 单条通知置已读（本人强制）。
     *
     * <p>口径：行不存在 404；非本人 403；已读则幂等返回（不刷新 readAt——
     * readAt 记录<strong>首次</strong>已读时刻，重复点击不覆盖）；未读才写
     * is_read=1 + read_at=now。</p>
     *
     * @param id 通知 id
     * @throws BizException 404 不存在 / 403 非本人
     */
    public void markRead(Long id) {
        LoginUser user = UserContext.getRequired();
        SysNotification row = sysNotificationMapper.selectById(id);
        if (row == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "通知不存在：id=" + id);
        }
        if (!user.getUserId().equals(row.getUserId())) {
            throw new BizException(ErrorCode.FORBIDDEN, "只能操作本人通知");
        }
        if (row.getIsRead() != null && row.getIsRead() == 1) {
            return; // 幂等：已读不重复写 readAt
        }
        sysNotificationMapper.update(null, new LambdaUpdateWrapper<SysNotification>()
                .eq(SysNotification::getId, id)
                .eq(SysNotification::getUserId, user.getUserId())
                .eq(SysNotification::getIsRead, 0)
                .set(SysNotification::getIsRead, 1)
                .set(SysNotification::getReadAt, LocalDateTime.now()));
    }

    /**
     * 本人全部通知置已读（一键已读，红点清零）。
     *
     * <p>条件更新 {@code user_id=me AND is_read=0}：只动未读行，已读行的
     * readAt 保持首次已读时刻不被刷新；无未读时影响 0 行（幂等）。</p>
     */
    public void markAllRead() {
        Long userId = UserContext.getRequired().getUserId();
        sysNotificationMapper.update(null, new LambdaUpdateWrapper<SysNotification>()
                .eq(SysNotification::getUserId, userId)
                .eq(SysNotification::getIsRead, 0)
                .set(SysNotification::getIsRead, 1)
                .set(SysNotification::getReadAt, LocalDateTime.now()));
    }

    /**
     * 实体转 VO（isRead 0/1 -> Boolean 语义映射）。
     *
     * @param row 通知实体
     * @return 通知 VO
     */
    private static NotificationVO toVO(SysNotification row) {
        NotificationVO vo = new NotificationVO();
        vo.setId(row.getId());
        vo.setTitle(row.getTitle());
        vo.setContent(row.getContent());
        vo.setType(row.getType());
        vo.setIsRead(row.getIsRead() != null && row.getIsRead() == 1);
        vo.setReadAt(row.getReadAt());
        vo.setCreatedAt(row.getCreatedAt());
        return vo;
    }
}
