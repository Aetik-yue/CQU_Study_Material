import request from '@/api/request'

/**
 * 通知中心 API(M7,implement.md M7.2):
 * 全部经由 api/request.js 实例发起(全局约定 10,禁止裸 axios);base 已是 /api。
 *
 * ===== 契约(与 M7 后端工程师钉死) =====
 *   GET  /api/notifications?page&size        → PageResult{records,total,size,current}
 *   GET  /api/notifications/unread-count     → data:Integer 数值(坑 25:计数类
 *        语义字段保持 JSON 数值,后端用 Integer 而非 Long——全局 Long→String
 *        序列化会把 Long 字符串化,前端徽点 +1 变字符串拼接)
 *   PUT  /api/notifications/{id}/read        → 单条已读
 *   PUT  /api/notifications/read-all         → 全部已读
 *   GET  /api/notifications/stream?access_token=<5min短token>  SSE(event "notify",
 *        data JSON {title,content,type})——EventSource 无法携带 Authorization 头,
 *        故走后参 token;连接/重连生命周期封装在 stores/notify.js,不在本模块。
 *        token 由 GET /api/auth/sse-token 现取(5 分钟短 TTL,URL 暴露面收敛)。
 *
 * 记录字段:{id,title,content,type(SCORE/TASK/WARN/SYSTEM),isRead(0/1),readAt,createdAt}。
 * 未读数红点/列表/SSE 状态收口 stores/notify.js(唯一权威值,页面不各自持有)。
 */

/**
 * 通知分页列表
 * @param {{page?:number,size?:number}} params
 * @returns Promise<{records:Array,total:number,size:number,current:number}>
 */
export const getNotifications = (params) => request.get('/notifications', { params })

/**
 * 未读数量(铃铛 Badge 数据源)
 * @returns Promise<number> Result.data 直接为数值
 */
export const getUnreadCount = () => request.get('/notifications/unread-count')

/**
 * 单条标记已读
 * @param {number|string} id 通知 id
 */
export const markNotificationRead = (id) => request.put(`/notifications/${id}/read`)

/** 全部标记已读 */
export const markAllNotificationsRead = () => request.put('/notifications/read-all')
