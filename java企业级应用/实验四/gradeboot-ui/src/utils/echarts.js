/**
 * ECharts 按需注册统一入口(M5):统计分析/对比大屏/M7 Dashboard 等全部图表
 * 必须经由本模块引入 echarts 核心(默认导出),禁止在页面直接 `import * as echarts
 * from 'echarts'`(全量引入约 1MB 级,按需注册显著减小主包体积)。
 *
 * main.js 现状核对:M2 未曾引入/注册 echarts,本文件即全站唯一入口,
 * 无需改动 main.js;后续 M7 Dashboard 折线图沿用本入口。
 *
 * 已注册图表:BarChart(直方图/横向条形)、LineChart(M7 审计折线预留)、
 * PieChart(M7 预警占比预留)、RadarChart(四分项对比雷达,自带 radar 坐标系);
 * 组件:Grid/Tooltip/Legend/Title;渲染器:CanvasRenderer。
 */
import * as echarts from 'echarts/core'
import { BarChart, LineChart, PieChart, RadarChart } from 'echarts/charts'
import {
  GridComponent,
  LegendComponent,
  TitleComponent,
  TooltipComponent
} from 'echarts/components'
import { CanvasRenderer } from 'echarts/renderers'

echarts.use([
  BarChart,
  LineChart,
  PieChart,
  RadarChart,
  GridComponent,
  LegendComponent,
  TitleComponent,
  TooltipComponent,
  CanvasRenderer
])

export default echarts
