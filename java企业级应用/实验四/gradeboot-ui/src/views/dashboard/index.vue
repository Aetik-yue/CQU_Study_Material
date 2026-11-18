<script setup>
import { computed, nextTick, onMounted, onUnmounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import echarts from '@/utils/echarts'
import { useAuthStore } from '@/stores/auth'
import { dashboardStats } from '@/api/score'
import { myWarnings } from '@/api/warn'
import { typeTag, levelTag, statusTag } from '@/utils/tags'

/**
 * 仪表盘(M7,implement.md M7.3):GET /api/dashboard/stats 按角色裁剪
 * (ADMIN 全库计数+今日审计+任务脉动;TEACHER 任教班计数+待发布;
 * STUDENT 选课数+GPA+未读)——角色口径全在后端,前端只消费 cards/trend7d。
 * - 欢迎头:realName + 角色 tag(角色码取响应 role,回退 auth.user.roles);
 * - 统计卡片行:el-row/el-col 动态渲染 cards,value 数值原样直出(不套精度格式化);
 * - 近 7 日趋势:ECharts 折线(trend7d,utils/echarts.js 按需入口,analysis 页同口径);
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
  // 横轴标签:后端 DashboardService 已按 MM-dd 格式化直接下发(TREND_LABEL),
  // 前端原样使用(M7 整改:旧实现对 'MM-dd' 再 slice(5) 切成空串,横轴全空);
  // tooltip 内同样直接展示该标签(trend 点仅含 MM-dd 日期与计数)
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
      xAxis: { type: 'category', boundaryGap: false, data: trend.map((item) => item.date || '') },
      yAxis: { type: 'value', minInterval: 1 },
      series: [
        {
          name: '数量',
          type: 'line',
          smooth: true,
          symbolSize: 7,
          itemStyle: { color: '#409eff' },
          lineStyle: { width: 2, color: '#409eff' },
          areaStyle: { color: 'rgba(64, 158, 255, 0.12)' },
          data: trend.map((item) => Number(item.count) || 0)
        }
      ]
    },
    true
  )
}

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
})

watch(stats, ensureMyWarnings)

onUnmounted(() => {
  window.removeEventListener('resize', handleResize)
  trendChart?.dispose()
  trendChart = null
})
</script>

<template>
  <div class="dashboard-page" v-loading="statsLoading">
    <!-- 欢迎头:realName + 角色 tag -->
    <el-card shadow="never" class="welcome-card">
      <h2 class="welcome-title">
        欢迎回来，{{ auth.user?.realName || auth.user?.username || '同学' }}
      </h2>
      <div class="welcome-meta">
        <el-tag v-for="role in roleTags" :key="role" size="small" type="primary" effect="dark">
          {{ role }}
        </el-tag>
        <span class="welcome-tip">数据看板按角色由服务端裁剪展示</span>
      </div>
    </el-card>

    <!-- 统计卡片行:cards 动态渲染,value 数值原样直出 -->
    <el-row v-if="cards.length" :gutter="16" class="stat-cards">
      <el-col v-for="card in cards" :key="card.key" :span="cardSpan" :xs="12" :sm="12" :md="cardSpan">
        <el-card shadow="hover" class="stat-card">
          <div class="stat-item">
            <span class="stat-label">{{ card.label }}</span>
            <span class="stat-value">{{ cardText(card) }}</span>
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
          <div class="warn-entry-title">学业预警</div>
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
.welcome-card {
  margin-bottom: 16px;
}

.welcome-title {
  margin: 0 0 8px;
  font-size: 20px;
  color: var(--el-text-color-primary);
}

.welcome-meta {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

.welcome-tip {
  font-size: 13px;
  color: var(--el-text-color-secondary);
}

.stat-cards {
  margin-bottom: 16px;
}

.stat-item {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.stat-label {
  font-size: 13px;
  color: var(--el-text-color-secondary);
}

.stat-value {
  font-size: 28px;
  font-weight: 600;
  color: var(--el-text-color-primary);
}

.panel-card {
  margin-bottom: 16px;
}

.chart-trend {
  height: 320px;
}

/* 待处理预警入口卡 */
.warn-entry {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  flex-wrap: wrap;
}

.warn-entry-title {
  font-size: 15px;
  font-weight: 600;
  color: var(--el-text-color-primary);
}

.warn-entry-tip {
  margin-top: 4px;
  font-size: 13px;
  color: var(--el-text-color-secondary);
}
</style>
