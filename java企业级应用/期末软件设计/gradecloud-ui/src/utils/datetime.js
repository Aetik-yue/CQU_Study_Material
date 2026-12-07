/**
 * 时间格式化工具(M7):后端 DATETIME 序列化为 'YYYY-MM-DD HH:mm:ss' 字符串
 * (Jackson 默认口径,与 audits 等页直接透传一致),本模块统一收口裁剪,
 * 避免通知中心/预警中心/Dashboard 各页散落字符串切片。
 *
 * 三族口径:
 * - formatDateTime:完整 'YYYY-MM-DD HH:mm'(表格列,秒级噪音裁剪);
 * - formatShort:   'MM-DD HH:mm'(铃铛下拉等紧凑场景);
 * - formatDate:    'YYYY-MM-DD'(Dashboard 近 7 日趋势横轴)。
 *
 * 防御:null/undefined/空串/非法值一律返回 '-';兼容 ISO 'T' 分隔
 * (本地 new Date().toISOString() 裁剪场景,如已读操作本地回填)。
 */

const EMPTY_TEXT = '-'

/** 取字符串前 16 位('YYYY-MM-DD HH:mm')或前 10 位(仅日期);非法值兜底 '-' */
const sliceSafe = (value, length) => {
  if (value === null || value === undefined) return EMPTY_TEXT
  const text = String(value).trim()
  if (!text) return EMPTY_TEXT
  // ISO 分隔符归一为空格后再裁,保证 'T' 形态同样得到 'YYYY-MM-DD HH:mm'
  return text.replace('T', ' ').slice(0, length)
}

/** '2025-01-15 18:05:00' → '2025-01-15 18:05';空值/非法 → '-' */
export const formatDateTime = (value) => sliceSafe(value, 16)

/** '2025-01-15 18:05:00' → '01-15 18:05';空值/非法 → '-' */
export const formatShort = (value) => {
  const full = sliceSafe(value, 16)
  return full === EMPTY_TEXT ? full : full.slice(5)
}

/** '2025-01-15' / '2025-01-15 18:05:00' → '2025-01-15';空值/非法 → '-' */
export const formatDate = (value) => sliceSafe(value, 10)
