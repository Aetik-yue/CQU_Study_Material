/**
 * 预警枚举呈现映射(TYPE/LEVEL/STATUS tag 单一事实源,M7 评审整改)。
 *
 * 收敛对象:views/dashboard(学生"我的学业预警"简列)与 views/stats/warnings
 * (预警中心)两页此前各拷一份相同映射,口径漂移风险高(改一处漏一处);
 * 现统一收口本模块,两页 import 使用,不再本地定义。
 *
 * 口径来源:与后端 BizWarning 实体注释、WarningVO 字段值严格一致——
 * warningType: COURSE_FAIL 单科不及格(红) / GPA_LOW 绩点过低(橙);
 * level:       HIGH 高(红) / MID 中(黄) / LOW 低(灰);
 * status:      NEW 未处理(红,待办) / READ 已读(蓝) / RESOLVED 已解决(绿)。
 * 未知值兜底 info 灰 + 原值展示(防御脏数据,不静默吞)。
 */

/** 预警类型 → tag 呈现 */
export const TYPE_TAG = {
  COURSE_FAIL: { text: '单科不及格', type: 'danger' },
  GPA_LOW: { text: '绩点过低', type: 'warning' }
}

/** 预警级别 → tag 呈现 */
export const LEVEL_TAG = {
  HIGH: { text: '高', type: 'danger' },
  MID: { text: '中', type: 'warning' },
  LOW: { text: '低', type: 'info' }
}

/** 预警状态 → tag 呈现 */
export const STATUS_TAG = {
  NEW: { text: '未处理', type: 'danger' },
  READ: { text: '已读', type: 'primary' },
  RESOLVED: { text: '已解决', type: 'success' }
}

/** 行 → 类型 tag(未知类型兜底原值 + info 色) */
export const typeTag = (row) => TYPE_TAG[row?.warningType] || { text: row?.warningType || '-', type: 'info' }

/** 行 → 级别 tag(未知级别兜底原值 + info 色) */
export const levelTag = (row) => LEVEL_TAG[row?.level] || { text: row?.level || '-', type: 'info' }

/** 行 → 状态 tag(未知状态兜底原值 + info 色) */
export const statusTag = (row) => STATUS_TAG[row?.status] || { text: row?.status || '-', type: 'info' }
