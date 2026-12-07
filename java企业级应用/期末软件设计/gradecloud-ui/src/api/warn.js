import request from '@/api/request'

/**
 * 学业预警 API(M7,implement.md M7.1):
 * 全部经由 api/request.js 实例发起(全局约定 10,禁止裸 axios);base 已是 /api。
 *
 * ===== 契约(与 M7 后端工程师钉死) =====
 *   GET  /api/warnings?page&size&level&type&status → PageResult{records,total,...}
 *        (TEACHER 任教班 / ADMIN 全部;学生菜单无 /stats/warnings,路由层已挡)
 *   GET  /api/my/warnings                          → data:List[WarningVO](学生本人)
 *   PUT  /api/warnings/{id}/handle                 → body {status:"READ"|"RESOLVED"}
 *
 * WarningVO:{id,studentId,studentName,sno,className,courseName,warningType,
 *            level,content,status,handledAt,createdAt}
 * 枚举口径(与 BizWarning 实体注释一致):
 *   warningType: COURSE_FAIL 单科不及格 / GPA_LOW 绩点过低
 *   level:       HIGH / MID / LOW
 *   status:      NEW 未处理 / READ 已读 / RESOLVED 已解决
 *
 * 权限码:v-permission 'warn:view'(页面)/'warn:handle'(处理按钮),
 * 与 data.sql 种子 (2027 warn:view / 2028 warn:handle) 双登记对齐。
 */

/**
 * 预警分页列表(教师任教班 / ADMIN 全部,数据权限由后端按 LoginUser 裁剪)
 * @param {{page?:number,size?:number,level?:string,type?:string,status?:string}} params
 *        level HIGH/MID/LOW;type COURSE_FAIL/GPA_LOW;status NEW/READ/RESOLVED
 * @returns Promise<{records:Array,total:number,size:number,current:number}>
 */
export const listWarnings = (params) => request.get('/warnings', { params })

/**
 * 学生本人预警列表(不分页,GET /api/my/warnings;Dashboard 学生区数据源)
 * @returns Promise<Array> WarningVO 全量 list
 */
export const myWarnings = () => request.get('/my/warnings')

/**
 * 处理预警:状态流转 NEW→READ→RESOLVED
 * @param {number|string} id 预警 id
 * @param {'READ'|'RESOLVED'} status 目标状态(后端记录 handledAt)
 */
export const handleWarning = (id, status) => request.put(`/warnings/${id}/handle`, { status })
