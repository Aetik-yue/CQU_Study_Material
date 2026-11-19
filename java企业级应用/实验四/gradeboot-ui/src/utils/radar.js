/**
 * 四分项雷达统一渲染（M5 架构评审整改：analysis 页与 mine/scores 页渲染重复）。
 *
 * 两个页面（stats/analysis 教师端查指定学生、mine/scores 学生端本人雷达）
 * 原先各自复制同一段 ECharts radar 配置（本人/班级均值双系列、null→0 占位、
 * legend bottom、radius 62%），改一处口径要改两处。现收口到本模块：
 * 页面只负责"取数 + 调 renderRadar"，图表配置与实例生命周期（init/clear/
 * resize/dispose）单一事实源在此。
 *
 * 实例管理：按 DOM 元素（WeakMap）惰性 init——容器因 v-if 重新挂载时
 * 自动拿到新实例（避免旧实现里实例变量跨 DOM 重建复用、画到已分离节点
 * 上的隐患）；onUnmounted 必须调 disposeRadar 回收（ECharts 内存纪律）。
 *
 * 数据口径（RadarVO，前后端契约）：
 *   indicators: string[]          维度名（平时/期中/实验/期末）
 *   student:    Array<number|null> 本人分项（未录为 null，图形按 0 占位）
 *   classAvg:   number[]          班级均值
 */

import echarts from '@/utils/echarts'
import { brandGradient, chartTextColor } from '@/utils/chartTheme'

/** dom -> echarts 实例（按 DOM 惰性 init，WeakMap 随 DOM 回收自动清理） */
const radarInstances = new WeakMap()

/** 解析容器入参：兼容 Vue ref 对象（.value）与裸 DOM 元素 */
const resolveDom = (domRef) => {
  if (!domRef) return null
  if (typeof domRef === 'object' && 'value' in domRef) return domRef.value || null
  return domRef
}

/**
 * 渲染四分项雷达（本人 vs 班级均值 双系列）。
 *
 * <p>口径（与原两页实现逐字一致，抽离不改行为）：未录分项 null 按 0 占位
 * （仅图形口径，表格/卡片仍显示 "-"）；legend 底部；radar 半径 62%；
 * setOption 第二参 true（notMerge，切学生/切班次时全量替换不留旧系列）。</p>
 *
 * @param {import('vue').Ref<HTMLElement|null>|HTMLElement|null} domRef 雷达容器（Vue ref 或裸 DOM）
 * @param {{indicators?:string[],student?:Array<number|null>,classAvg?:number[]}|null} radarVo
 *        RadarVO；传 null = 无数据：清空旧图（空态覆盖层接管），容器常驻不 dispose
 * @returns {import('echarts').ECharts|null} 当前实例（无容器或无数据时可能为 null）
 */
export function renderRadar(domRef, radarVo) {
  const dom = resolveDom(domRef)
  if (!dom) return null
  const existing = radarInstances.get(dom)
  if (!radarVo) {
    // 无数据：清空旧图但保留实例（容器常驻挂载，空态覆盖层呈现）
    existing?.clear()
    return existing || null
  }
  let chart = existing
  if (!chart) {
    chart = echarts.init(dom)
    radarInstances.set(dom, chart)
  }
  const indicators = (radarVo.indicators || []).map((name) => ({ name, max: 100 }))
  // 未录分项 null 按 0 占位渲染（仅图形口径；表格/卡片保留 "-" 原值）
  const studentValue = (radarVo.student || []).map((v) => (v == null ? 0 : Number(v)))
  const classAvgValue = (radarVo.classAvg || []).map((v) => Number(v) || 0)
  // M11:文字色主题感知(canvas 不解析 CSS 变量,取 EP 变量计算值) + 藏青/金双系列
  const textColor = chartTextColor()
  chart.setOption(
    {
      tooltip: {},
      legend: { data: ['本人', '班级均值'], bottom: 0, textStyle: { color: textColor } },
      radar: {
        indicator: indicators,
        radius: '62%',
        axisName: { color: textColor },
        splitLine: { lineStyle: { color: 'rgba(169, 139, 47, 0.28)' } },
        splitArea: { areaStyle: { color: ['rgba(169, 139, 47, 0.05)', 'transparent'] } }
      },
      series: [
        {
          type: 'radar',
          data: [
            {
              name: '本人',
              value: studentValue,
              lineStyle: { width: 2.5, color: '#16233c' },
              itemStyle: { color: '#16233c' },
              symbolSize: 5,
              areaStyle: { color: brandGradient(0.34, 0.06) }
            },
            {
              name: '班级均值',
              value: classAvgValue,
              lineStyle: { width: 2, color: '#a98b2f', type: 'dashed' },
              itemStyle: { color: '#a98b2f' },
              areaStyle: { color: 'rgba(169, 139, 47, 0.1)' }
            }
          ]
        }
      ]
    },
    true
  )
  return chart
}

/**
 * 雷达容器尺寸变化时 resize（页面 window resize 监听调用）。
 *
 * @param {import('vue').Ref<HTMLElement|null>|HTMLElement|null} domRef 雷达容器
 */
export function resizeRadar(domRef) {
  const dom = resolveDom(domRef)
  if (dom) {
    radarInstances.get(dom)?.resize()
  }
}

/**
 * 卸载雷达实例（页面 onUnmounted 调用）——ECharts 实例必须 dispose，
 * 否则 canvas 与事件监听随组件卸载泄漏（内存纪律）。
 *
 * @param {import('vue').Ref<HTMLElement|null>|HTMLElement|null} domRef 雷达容器
 */
export function disposeRadar(domRef) {
  const dom = resolveDom(domRef)
  if (!dom) return
  const chart = radarInstances.get(dom)
  if (chart) {
    chart.dispose()
    radarInstances.delete(dom)
  }
}
