/**
 * 设计令牌：山城雾色 · 嘉陵墨 · 重大蓝 · 银杏黄
 * 栏目色在列表、图表、数据源表中保持一致，用颜色编码“新闻来自哪个栏目”。
 */
export const CATEGORY_COLORS = {
  重大要闻: '#1F4FA3',
  校园新闻: '#3F7A62',
  媒体重大: '#7A4E8C',
  科研教学: '#1F7A8C',
  院部动态: '#B0701A'
}

export const INK = '#13232F'
export const CQU_BLUE = '#1F4FA3'
export const GINKGO = '#E0A21B'
export const FOG = '#EDF0F2'

export const catColor = (name) => CATEGORY_COLORS[name] || '#5B6B76'

const WEEK = ['周日', '周一', '周二', '周三', '周四', '周五', '周六']

/** '2026-11-27' -> { day: '27', month: '11月', week: '周五' } */
export const splitDate = (iso) => {
  if (!iso) return { day: '--', month: '', week: '' }
  const [y, m, d] = String(iso).split('-').map(Number)
  const dt = new Date(y, m - 1, d)
  return { day: String(d).padStart(2, '0'), month: `${m}月`, week: WEEK[dt.getDay()] }
}

export const todayLabel = () => {
  const now = new Date()
  return `${now.getFullYear()}年${now.getMonth() + 1}月${now.getDate()}日 ${WEEK[now.getDay()]}`
}

export const splitKeywords = (kws) =>
  kws ? kws.split(',').map((s) => s.trim()).filter(Boolean) : []
