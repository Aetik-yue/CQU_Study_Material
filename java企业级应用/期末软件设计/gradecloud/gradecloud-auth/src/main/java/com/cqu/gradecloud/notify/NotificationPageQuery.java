package com.cqu.gradecloud.notify;

import com.cqu.gradecloud.common.PageQuery;

/**
 * 通知分页查询参数（GET /api/notifications，M7.2）。
 *
 * <p>继承 {@link PageQuery}（page/size/keyword 分页三件套，含 size 上限钳制）。
 * 列表<strong>本人强制</strong>：user_id 一律取 {@code UserContext} 当前账号，
 * 本查询对象<strong>不接受任何用户标识参数</strong>（防越权遍历他人通知）。</p>
 *
 * @author 20240395严浩睿
 */
public class NotificationPageQuery extends PageQuery {
}
