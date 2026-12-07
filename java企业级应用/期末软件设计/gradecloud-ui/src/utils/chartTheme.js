/**
 * ECharts 主题与配色统一口径(M10 视觉升级)。
 *
 * canvas 的 fillStyle 不解析 CSS var(),ECharts 文字色必须取 html 上
 * EP 变量的计算值(stats/analysis 页 chartTextColor 口径的统一化收口);
 * 主题切换(html.dark class)不会触发 ECharts 重绘,watchThemeChange 返回
 * 解绑函数供页面 onUnmounted 成对清理(坑 15 同类:监听必须成对清理)。
 * 渐变统一走 echarts.graphic.LinearGradient(仅主题色系,深浅主题共用)。
 */
import echarts from '@/utils/echarts'

/** 取 EP 文本次要色计算值(变量缺失退回中性灰,深浅卡片底均可读) */
export function chartTextColor() {
  const value = getComputedStyle(document.documentElement)
    .getPropertyValue('--el-text-color-secondary')
    .trim()
  return value || '#909399'
}

/** 藏青渐变(垂直,柱状/面积通用,公文同色系深浅——非跨色相的 AI 渐变) */
export function brandGradient(alphaTop = 1, alphaBottom = 1) {
  return new echarts.graphic.LinearGradient(0, 0, 0, 1, [
    { offset: 0, color: `rgba(29, 46, 79, ${alphaTop})` },
    { offset: 1, color: `rgba(61, 76, 107, ${alphaBottom})` }
  ])
}

/** 金色渐变(第二系列/横向条形) */
export function accentGradient(alphaTop = 1, alphaBottom = 1) {
  return new echarts.graphic.LinearGradient(0, 0, 0, 1, [
    { offset: 0, color: `rgba(169, 139, 47, ${alphaTop})` },
    { offset: 1, color: `rgba(200, 174, 103, ${alphaBottom})` }
  ])
}

/**
 * 监听 html.dark class 变化(主题切换)并回调;返回解绑函数。
 * ECharts 实例本身不随 CSS 变量自动刷新,需要页面按新主题重设 option。
 */
export function watchThemeChange(callback) {
  const observer = new MutationObserver(callback)
  observer.observe(document.documentElement, {
    attributes: true,
    attributeFilter: ['class']
  })
  return () => observer.disconnect()
}
