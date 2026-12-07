<script setup>
import { computed, nextTick, onMounted, onUnmounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { Warning } from '@element-plus/icons-vue'
import echarts from '@/utils/echarts'
import CountUp from '@/components/CountUp.vue'
import { chartTextColor, watchThemeChange } from '@/utils/chartTheme'
import { useAuthStore } from '@/stores/auth'
import { dashboardStats } from '@/api/score'
import { myWarnings } from '@/api/warn'
import { typeTag, levelTag, statusTag } from '@/utils/tags'

/**
 * 仪表盘(M7,implement.md M7.3):GET /api/dashboard/stats 按角色裁剪
 * (ADMIN 全库计数+今日审计+任务脉动;TEACHER 任教班计数+待发布;
 * STUDENT 选课数+GPA+未读)——角色口径全在后端,前端只消费 cards/trend7d。
 * - 公文头卡(M11,概念稿 concept-c):藏青横卡 + 衬线问候 + 金色 EN 行 + 日期,
 *   替代 M10 的品牌渐变横幅(去 AI 味:零渐变/零芯片/零光晕);
 * - 统计卡(M11):金顶线学籍卡 + 衬线大数字 + CountUp 滚动,交错入场;
 * - 近 7 日趋势(M11):藏青描线 + 极淡藏青面积,文字色主题感知重绘;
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

/** 时段问候语:按本地小时切换(公文称谓口径) */
const greeting = computed(() => {
  const hour = new Date().getHours()
  if (hour < 6) return '夜深了'
  if (hour < 9) return '早上好'
  if (hour < 12) return '上午好'
  if (hour < 14) return '中午好'
  if (hour < 18) return '下午好'
  return '晚上好'
})

/** 公文日期行:二〇二六年十一月二十日 · 星期五(全中文数字) */
const dateLine = computed(() => {
  const now = new Date()
  const digits = '〇一二三四五六七八九'
  const cn = (n) => String(n).split('').map((d) => digits[Number(d)]).join('')
  const year = cn(now.getFullYear())
  const cnMonth = (m) => (m === 10 ? '十' : m === 11 ? '十一' : m === 12 ? '十二' : digits[m])
  const cnDay = (d) => {
    if (d <= 10) return d === 10 ? '十' : digits[d]
    if (d < 20) return '十' + digits[d - 10]
    if (d === 20) return '二十'
    if (d < 30) return '二十' + digits[d - 20]
    if (d === 30) return '三十'
    return '三十' + digits[d - 30]
  }
  const week = '日一二三四五六'[now.getDay()]
  return `${year}年${cnMonth(now.getMonth() + 1)}月${cnDay(now.getDate())}日 · 星期${week}`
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
        axisLine: { lineStyle: { color: 'rgba(169, 139, 47, 0.35)' } }
      },
      yAxis: {
        type: 'value',
        minInterval: 1,
        axisLabel: { color: axisColor },
        splitLine: { lineStyle: { color: 'rgba(169, 139, 47, 0.18)' } }
      },
      series: [
        {
          name: '数量',
          type: 'line',
          smooth: true,
          symbolSize: 6,
          itemStyle: { color: '#a2352c' },
          lineStyle: { width: 2, color: '#16233c' },
          areaStyle: { color: 'rgba(22, 35, 60, 0.07)' },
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
    <!-- 公文头卡(M11):藏青横卡 + 衬线问候 + 日期行 -->
    <el-card shadow="never" class="welcome-banner">
      <div class="welcome-body">
        <div class="welcome-date gb-serif">{{ dateLine }}</div>
        <h2 class="welcome-title gb-serif">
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

    <!-- 统计卡:金顶线学籍卡 + 衬线大数字,交错入场 -->
    <el-row v-if="cards.length" :gutter="14" class="stat-cards gb-stagger">
      <el-col v-for="card in cards" :key="card.key" :span="cardSpan" :xs="12" :sm="12" :md="cardSpan">
        <el-card shadow="never" class="stat-card gb-goldtop">
          <div class="stat-item">
            <span class="stat-label">{{ card.label }}</span>
            <span class="stat-value gb-serif"><CountUp :value="cardText(card)" /></span>
          </div>
        </el-card>
      </el-col>
    </el-row>

    <!-- 近 7 日趋势折线:stats 就绪后渲染,失败给空态 -->
    <el-card shadow="never" class="panel-card">
      <template #header><span class="gb-serif">近 7 日趋势</span></template>
      <div v-if="stats" ref="trendEl" class="chart-box chart-trend"></div>
      <el-empty v-else description="暂无趋势数据" :image-size="80" />
    </el-card>

    <!-- TEACHER/ADMIN:待处理预警入口 -->
    <el-card v-if="showWarnEntry" shadow="never" class="panel-card entry-card">
      <div class="warn-entry">
        <div class="warn-entry-text">
          <div class="warn-entry-title gb-serif">
            <el-icon class="warn-entry-icon" :size="17"><Warning /></el-icon>
            学业预警
          </div>
          <div class="warn-entry-tip">成绩发布触发的不及格 / 绩点预警,支持按级别、类型、状态筛选与流转处理</div>
        </div>
        <el-button type="warning" plain @click="gotoWarnings">进入预警中心</el-button>
      </div>
    </el-card>

    <!-- STUDENT:我的学业预警简列 -->
    <el-card v-if="isStudent" shadow="never" class="panel-card">
      <template #header><span class="gb-serif">我的学业预警</span></template>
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
/* 公文头卡(M11):藏青底 + 金线下缘,替代 M10 渐变横幅 */
.welcome-banner {
  margin-bottom: 16px;
  background: var(--gb-navy);
  border: 1px solid var(--gb-navy);
}

html.dark .welcome-banner {
  background: var(--gb-navy-2);
  border-color: var(--gb-line);
}

.welcome-banner::before {
  content: '';
  display: block;
}

.welcome-banner :deep(.el-card__body) {
  position: relative;
  padding: 22px 28px 20px;
}

.welcome-date {
  font-size: 12px;
  letter-spacing: 0.24em;
  color: rgba(200, 174, 103, 0.9);
}

.welcome-title {
  margin: 8px 0 10px;
  font-size: 21px;
  font-weight: 700;
  letter-spacing: 0.08em;
  color: #f2ecda;
}

.welcome-meta {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

/* 角色 tag:白描公文样式 */
.welcome-banner :deep(.role-tag) {
  background: rgba(200, 174, 103, 0.14);
  border-color: rgba(200, 174, 103, 0.5);
  color: #e6d9ad;
}

.welcome-tip {
  font-size: 12.5px;
  color: rgba(242, 236, 218, 0.55);
}

.stat-cards {
  margin-bottom: 16px;
}

/* 统计卡(M11):金顶线学籍卡 + 衬线大数字 */
.stat-item {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.stat-label {
  font-size: 12px;
  color: var(--gb-dim);
  letter-spacing: 0.22em;
}

.stat-value {
  font-size: 34px;
  font-weight: 700;
  line-height: 1.1;
  color: var(--gb-navy);
}

html.dark .stat-value {
  color: var(--gb-ink);
}

.panel-card {
  margin-bottom: 16px;
}

.chart-trend {
  height: 320px;
}

/* 待处理预警入口卡:朱砂左条(公文批注口径) */
.entry-card {
  position: relative;
}

.entry-card::before {
  content: '';
  position: absolute;
  left: 0;
  top: 0;
  bottom: 0;
  width: 3px;
  background: var(--gb-seal);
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
  font-weight: 700;
  color: var(--gb-navy);
}

html.dark .warn-entry-title {
  color: var(--gb-ink);
}

.warn-entry-icon {
  color: var(--gb-seal);
}

.warn-entry-tip {
  margin-top: 4px;
  font-size: 13px;
  color: var(--gb-dim);
}
</style>
