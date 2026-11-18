<script setup>
import { computed, nextTick, onMounted, onUnmounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import {
  Avatar,
  Bell,
  Collection,
  DataLine,
  Document,
  List,
  Medal,
  Notebook,
  Odometer,
  Reading,
  School,
  User,
  Warning
} from '@element-plus/icons-vue'
import echarts from '@/utils/echarts'
import CountUp from '@/components/CountUp.vue'
import { brandGradient, chartTextColor, watchThemeChange } from '@/utils/chartTheme'
import { useAuthStore } from '@/stores/auth'
import { dashboardStats } from '@/api/score'
import { myWarnings } from '@/api/warn'
import { typeTag, levelTag, statusTag } from '@/utils/tags'

/**
 * 仪表盘(M7,implement.md M7.3):GET /api/dashboard/stats 按角色裁剪
 * (ADMIN 全库计数+今日审计+任务脉动;TEACHER 任教班计数+待发布;
 * STUDENT 选课数+GPA+未读)——角色口径全在后端,前端只消费 cards/trend7d。
 * - 欢迎横幅(M10):品牌渐变底 + 时段问候 + 装饰圆,角色 tag 白描样式;
 * - 统计卡片行(M10):图标芯片 + CountUp 数字滚动,卡片交错入场(gb-stagger);
 * - 近 7 日趋势(M10):品牌渐变面积 + 文字色主题感知(watchThemeChange 重绘);
 * - STUDENT 追加区:我的学业预警(GET /api/my/warnings,el-table 简列,空态文案);
 * - TEACHER/ADMIN 追加区:待处理预警入口按钮(→ /stats/warnings 预警中心)。
 */

const router = useRouter()
const auth = useAuthStore()

// ---------- 仪表盘统计 ----------
const stats = ref(null)
const statsLoading = ref(false)

const loadStats = async () => {
  statsLoading.value = true
  try {
    stats.value = (await dashboardStats()) || null
  } catch (e) {
    stats.value = null
  } finally {
    statsLoading.value = false
  }
  // 卡片区 v-if 渲染后趋势容器才存在:数据返回后再渲染折线(避免 0 尺寸初始化)
  await renderTrend()
}

/** 时段问候语(M10 欢迎横幅):按本地小时切换 */
const greeting = computed(() => {
  const hour = new Date().getHours()
  if (hour < 6) return '夜深了'
  if (hour < 9) return '早上好'
  if (hour < 12) return '上午好'
  if (hour < 14) return '中午好'
  if (hour < 18) return '下午好'
  return '晚上好'
})

/**
 * 角色码集合:响应 role(后端按 LoginUser 判定,权威)与 me 快照 roles 合并,
 * 取并集——stats 未返回时(加载中/失败)也能凭登录快照先行判定学生区加载时机。
 */
const allRoles = computed(() => {
  const set = new Set()
  if (stats.value?.role) set.add(stats.value.role)
  for (const role of auth.user?.roles || []) set.add(role)
  return [...set]
})
const roleTags = computed(() => allRoles.value)
const isStudent = computed(() => allRoles.value.includes('STUDENT'))
/** 教师/ADMIN:显示待处理预警入口(学生 MENU 无 /stats/warnings,不展示) */
const showWarnEntry = computed(
  () => allRoles.value.includes('TEACHER') || allRoles.value.includes('ADMIN')
)

const cards = computed(() => (Array.isArray(stats.value?.cards) ? stats.value.cards : []))

/** 卡片列宽:≤4 张均分整行,>4 张每行 4 张(span 6) */
const cardSpan = computed(() => {
  const count = Math.max(1, cards.value.length)
  return count <= 4 ? 24 / count : 6
})

const cardText = (card) => (card?.value === null || card?.value === undefined || card?.value === '' ? '-' : card.value)

// ---------- 统计卡图标芯片(M10):label 关键词 → EP 图标,未命中回退仪表盘图标 ----------
const ICON_RULES = [
  { match: '用户', icon: User },
  { match: '教师', icon: Avatar },
  { match: '学生', icon: User },
  { match: '班级', icon: School },
  { match: '课程', icon: Reading },
  { match: '选课', icon: Notebook },
  { match: '任务', icon: List },
  { match: '审计', icon: Document },
  { match: '通知', icon: Bell },
  { match: '未读', icon: Bell },
  { match: '预警', icon: Warning },
  { match: '绩点', icon: Medal },
  { match: 'GPA', icon: Medal },
  { match: '成绩', icon: DataLine }
]
const iconFor = (label) => {
  const text = String(label || '')
  const hit = ICON_RULES.find((rule) => text.includes(rule.match))
  return hit ? hit.icon : Odometer
}

/** 芯片四色轮换:indigo / cyan / emerald / amber(逐卡错开,避免整行同色单调) */
const chipClassOf = (index) => `chip-${index % 4}`

// ---------- 近 7 日趋势折线(trend7d) ----------
const trendEl = ref(null)
let trendChart = null

const renderTrend = async () => {
  if (!stats.value) return // 统计拉取失败:不渲染空图表,由页面其余区兜底
  // 等 DOM 更新:v-if="stats" 的图表容器随 stats 赋值后的渲染帧挂载,
  // 未挂载时 echarts.init 会拿到 0 尺寸(analysis 页同口径 nextTick)
  await nextTick()
  if (!trendEl.value) return
  if (!trendChart) trendChart = echarts.init(trendEl.value)
  const trend = Array.isArray(stats.value?.trend7d) ? stats.value.trend7d : []
  const axisColor = chartTextColor()
  // M10:横线渐变描线 + 垂直渐变面积(canvas 不解析 CSS 变量,渐变为固定色值)
  const lineGradient = new echarts.graphic.LinearGradient(0, 0, 1, 0, [
    { offset: 0, color: '#6d70f3' },
    { offset: 1, color: '#9d70f8' }
  ])
  trendChart.setOption(
    {
      tooltip: {
        trigger: 'axis',
        formatter: (params) => {
          const point = params[0]
          const label = trend[point.dataIndex]?.date || point.name
          return `${label}<br/>数量：${point.value}`
        }
      },
      grid: { left: 44, right: 20, top: 32, bottom: 28 },
      xAxis: {
        type: 'category',
        boundaryGap: false,
        data: trend.map((item) => item.date || ''),
        axisLabel: { color: axisColor },
        axisLine: { lineStyle: { color: 'rgba(148, 163, 184, 0.25)' } }
      },
      yAxis: {
        type: 'value',
        minInterval: 1,
        axisLabel: { color: axisColor },
        splitLine: { lineStyle: { color: 'rgba(148, 163, 184, 0.18)' } }
      },
      series: [
        {
          name: '数量',
          type: 'line',
          smooth: true,
          symbolSize: 7,
          itemStyle: { color: '#6d70f3', shadowBlur: 8, shadowColor: 'rgba(99, 102, 241, 0.55)' },
          lineStyle: { width: 3, color: lineGradient },
          areaStyle: { color: brandGradient(0.26, 0.02) },
          data: trend.map((item) => Number(item.count) || 0)
        }
      ]
    },
    true
  )
}

// 主题切换重绘:文字色取的是 EP 变量计算值,不随 html.dark 自动刷新(analysis 页同口径)
let unwatchTheme = null

// ---------- STUDENT:我的学业预警(GET /api/my/warnings 不分页) ----------
const myWarnList = ref([])
const myWarnLoading = ref(false)

const loadMyWarnings = async () => {
  myWarnLoading.value = true
  try {
    const data = await myWarnings()
    myWarnList.value = Array.isArray(data) ? data : []
  } catch (e) {
    myWarnList.value = []
  } finally {
    myWarnLoading.value = false
  }
}

// 类型/级别/状态呈现映射收敛 utils/tags.js(仪表盘与预警中心共用同一单一
// 事实源,避免两页各拷一份口径漂移);typeTag/levelTag/statusTag 直接解构使用

/**
 * 学生预警加载(幂等):stats 响应到达后若才判定出 STUDENT(me 快照缺失时),
 * watch 兜底触发一次;onMounted 已加载过则不再重复。
 */
let myWarnLoaded = false
const ensureMyWarnings = () => {
  if (myWarnLoaded || !isStudent.value) return
  myWarnLoaded = true
  loadMyWarnings()
}

/** 进入预警中心(TEACHER/ADMIN 入口) */
const gotoWarnings = () => {
  router.push('/stats/warnings')
}

// ---------- ECharts 生命周期:resize 监听 + dispose(内存纪律,analysis 页同口径) ----------
const handleResize = () => {
  trendChart?.resize()
}

onMounted(() => {
  loadStats()
  ensureMyWarnings()
  window.addEventListener('resize', handleResize)
  unwatchTheme = watchThemeChange(() => renderTrend())
})

watch(stats, ensureMyWarnings)

onUnmounted(() => {
  window.removeEventListener('resize', handleResize)
  if (unwatchTheme) unwatchTheme()
  trendChart?.dispose()
  trendChart = null
})
</script>

<template>
  <div class="dashboard-page" v-loading="statsLoading">
    <!-- 欢迎横幅(M10):品牌渐变底 + 时段问候 + 装饰圆 -->
    <el-card shadow="never" class="welcome-banner">
      <div class="welcome-body">
        <h2 class="welcome-title">
          {{ greeting }}，{{ auth.user?.realName || auth.user?.username || '同学' }}
        </h2>
        <div class="welcome-meta">
          <el-tag v-for="role in roleTags" :key="role" size="small" class="role-tag">
            {{ role }}
          </el-tag>
          <span class="welcome-tip">数据看板按角色由服务端裁剪展示</span>
        </div>
      </div>
    </el-card>

    <!-- 统计卡片行:图标芯片 + 数字滚动,交错入场 -->
    <el-row v-if="cards.length" :gutter="16" class="stat-cards gb-stagger">
      <el-col v-for="(card, index) in cards" :key="card.key" :span="cardSpan" :xs="12" :sm="12" :md="cardSpan">
        <el-card shadow="hover" class="stat-card">
          <div class="stat-item">
            <span class="stat-chip" :class="chipClassOf(index)">
              <el-icon :size="18"><component :is="iconFor(card.label)" /></el-icon>
            </span>
            <div class="stat-texts">
              <span class="stat-label">{{ card.label }}</span>
              <span class="stat-value"><CountUp :value="cardText(card)" /></span>
            </div>
          </div>
        </el-card>
      </el-col>
    </el-row>

    <!-- 近 7 日趋势折线:stats 就绪后渲染,失败给空态 -->
    <el-card shadow="never" class="panel-card">
      <template #header>近 7 日趋势</template>
      <div v-if="stats" ref="trendEl" class="chart-box chart-trend"></div>
      <el-empty v-else description="暂无趋势数据" :image-size="80" />
    </el-card>

    <!-- TEACHER/ADMIN:待处理预警入口 -->
    <el-card v-if="showWarnEntry" shadow="never" class="panel-card entry-card">
      <div class="warn-entry">
        <div class="warn-entry-text">
          <div class="warn-entry-title">
            <el-icon class="warn-entry-icon" :size="18"><Warning /></el-icon>
            学业预警
          </div>
          <div class="warn-entry-tip">成绩发布触发的不及格 / 绩点预警,支持按级别、类型、状态筛选与流转处理</div>
        </div>
        <el-button type="warning" plain @click="gotoWarnings">进入预警中心</el-button>
      </div>
    </el-card>

    <!-- STUDENT:我的学业预警简列 -->
    <el-card v-if="isStudent" shadow="never" class="panel-card">
      <template #header>我的学业预警</template>
      <el-table v-loading="myWarnLoading" :data="myWarnList" stripe border>
        <el-table-column prop="courseName" label="课程" min-width="150" show-overflow-tooltip>
          <template #default="{ row }">{{ row.courseName || '-' }}</template>
        </el-table-column>
        <el-table-column label="类型" width="120" align="center">
          <template #default="{ row }">
            <el-tag :type="typeTag(row).type" size="small">{{ typeTag(row).text }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="级别" width="90" align="center">
          <template #default="{ row }">
            <el-tag :type="levelTag(row).type" size="small">{{ levelTag(row).text }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="content" label="内容" min-width="260" show-overflow-tooltip />
        <el-table-column label="状态" width="100" align="center">
          <template #default="{ row }">
            <el-tag :type="statusTag(row).type" size="small">{{ statusTag(row).text }}</el-tag>
          </template>
        </el-table-column>
        <template #empty>
          <el-empty description="暂无学业预警,请保持学习状态" :image-size="80" />
        </template>
      </el-table>
    </el-card>
  </div>
</template>

<style scoped>
/* 欢迎横幅(M10):品牌渐变底 + 双装饰圆(右上大圆/左下小圆,超出裁切) */
.welcome-banner {
  margin-bottom: 16px;
  background: var(--gb-grad-brand);
  border: none;
  overflow: hidden;
}

.welcome-banner :deep(.el-card__body) {
  position: relative;
  padding: 26px 28px;
}

.welcome-banner::before,
.welcome-banner::after {
  content: '';
  position: absolute;
  border-radius: 50%;
  background: rgba(255, 255, 255, 0.12);
  pointer-events: none;
}

.welcome-banner::before {
  width: 220px;
  height: 220px;
  right: -60px;
  top: -90px;
}

.welcome-banner::after {
  width: 120px;
  height: 120px;
  right: 150px;
  bottom: -70px;
  background: rgba(255, 255, 255, 0.08);
}

.welcome-body {
  position: relative;
  z-index: 1;
}

.welcome-title {
  margin: 0 0 10px;
  font-size: 22px;
  font-weight: 700;
  letter-spacing: 0.5px;
  color: #ffffff;
}

.welcome-meta {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

/* 角色 tag:白描玻璃样式(覆盖 EP 默认配色,融入渐变底) */
.welcome-banner :deep(.role-tag) {
  background: rgba(255, 255, 255, 0.16);
  border-color: rgba(255, 255, 255, 0.4);
  color: #ffffff;
}

.welcome-tip {
  font-size: 13px;
  color: rgba(255, 255, 255, 0.78);
}

.stat-cards {
  margin-bottom: 16px;
}

/* 统计卡(M10):图标芯片 + 数值列 */
.stat-item {
  display: flex;
  align-items: center;
  gap: 14px;
}

.stat-chip {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 46px;
  height: 46px;
  border-radius: 13px;
  color: #ffffff;
  flex-shrink: 0;
}

/* 四色轮换芯片 */
.chip-0 {
  background: linear-gradient(135deg, #6366f1, #8b5cf6);
  box-shadow: 0 6px 16px -6px rgba(99, 102, 241, 0.6);
}

.chip-1 {
  background: linear-gradient(135deg, #22d3ee, #3b82f6);
  box-shadow: 0 6px 16px -6px rgba(34, 211, 238, 0.55);
}

.chip-2 {
  background: linear-gradient(135deg, #10b981, #34d399);
  box-shadow: 0 6px 16px -6px rgba(16, 185, 129, 0.55);
}

.chip-3 {
  background: linear-gradient(135deg, #f59e0b, #fbbf24);
  box-shadow: 0 6px 16px -6px rgba(245, 158, 11, 0.55);
}

.stat-texts {
  display: flex;
  flex-direction: column;
  gap: 4px;
  min-width: 0;
}

.stat-label {
  font-size: 13px;
  color: var(--el-text-color-secondary);
}

.stat-value {
  font-size: 28px;
  font-weight: 700;
  line-height: 1.1;
  color: var(--el-text-color-primary);
}

.panel-card {
  margin-bottom: 16px;
}

.chart-trend {
  height: 320px;
}

/* 待处理预警入口卡:左侧琥珀色渐变条提示(M10) */
.entry-card {
  position: relative;
  overflow: hidden;
}

.entry-card::before {
  content: '';
  position: absolute;
  left: 0;
  top: 0;
  bottom: 0;
  width: 4px;
  background: linear-gradient(180deg, #f59e0b, #fbbf24);
}

.warn-entry {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  flex-wrap: wrap;
}

.warn-entry-title {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 15px;
  font-weight: 600;
  color: var(--el-text-color-primary);
}

.warn-entry-icon {
  color: var(--el-color-warning);
}

.warn-entry-tip {
  margin-top: 4px;
  font-size: 13px;
  color: var(--el-text-color-secondary);
}
</style>
