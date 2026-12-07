package com.cqu.gradecloud.rbac.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cqu.gradecloud.rbac.entity.SysNotification;
import org.apache.ibatis.annotations.Mapper;

/**
 * 站内通知 Mapper（继承 MyBatis-Plus BaseMapper，基础 CRUD 开箱即用）。
 *
 * <p>未读数与列表查询命中联合索引 (user_id, is_read)；分页能力由
 * PaginationInnerInterceptor 提供（必须手动注册，附录A 坑 2）。</p>
 *
 * @author 20240395严浩睿
 */
@Mapper
public interface SysNotificationMapper extends BaseMapper<SysNotification> {
}
