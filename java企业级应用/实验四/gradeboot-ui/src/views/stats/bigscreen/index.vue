<script setup>
import { computed, nextTick, onMounted, onUnmounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import echarts from '@/utils/echarts'
import { bigscreenStats } from '@/api/score'

/**
 * 班级对比大屏(M5):静态路由 /stats/bigscreen(router/index.js,不入 MENU,
 * 守卫仅校验登录态;数据权限由 GET /api/stats/bigscreen 的 stats:view 后端裁剪,
 * 无权账号直进为空态)。独立深色全屏容器(不经 MainLayout,App.vue 直出 router-view)。
 * 内容:各班平均分柱状图、及格率/优秀率横向条形图、Top10 表格轮播(CSS 过渡动画);
 * 每 10s 自动轮换高亮班级(setInterval,onUnmounted 清理);右上角"退出大屏"返回
 * /stats/analysis。ECharts 实例 onUnmounted dispose,resize 监听同步移除。
 *
 * 比率口径备注:passRate/excellentRate 按后端百分数数值(0-100)消费,拼接 % 展示
 * (与 stats/analysis 页同口径,留评审确认)。
 */

const ROTATE_INTERVAL_MS = 10_000

const router = useRouter()

const classList = ref([])
const activeIndex = ref(0)
const loading = ref(false)

const activeClass = computed(() => classList.value[activeIndex.value] || null)

// ---------- 图表实例与轮播定时器(非响应式) ----------
let avgChart = null
let rateChart = null
let rotateTimer = null

const avgEl = ref(null)
const rateEl = ref(null)

const stopRotate = () => {
  if (rotateTimer) {
    window.clearInterval(rotateTimer)
    rotateTimer = null
  }
}

const startRotate = () => {
  stopRotate()
  if (classList.value.length > 1) {
    rotateTimer = window.setInterval(() => {
      activeIndex.value = (activeIndex.value + 1) % classList.value.length
    }, ROTATE_INTERVAL_MS)
  }
}

/** 轮换/手动切换高亮班级:重渲染两图高亮态 + Top10 面板(transition CSS 动画) */
watch(activeIndex, () => {
  renderCharts()
})

const AXIS_TEXT = '#8ea6c9'
const SPLIT_LINE = 'rgba(142, 166, 201, 0.18)'

const buildAvgOption = () => ({
  backgroundColor: 'transparent',
  tooltip: { trigger: 'axis' },
  grid: { left: 56, right: 28, top: 40, bottom: 42 },
  xAxis: {
    type: 'category',
    data: classList.value.map((item) => item.className),
    axisLabel: { color: AXIS_TEXT, interval: 0, rotate: classList.value.length > 6 ? 20 : 0 },
    axisLine: { lineStyle: { color: SPLIT_LINE } }
  },
  yAxis: {
    type: 'value',
    max: 100,
    axisLabel: { color: AXIS_TEXT },
    splitLine: { lineStyle: { color: SPLIT_LINE } }
  },
  series: [
    {
      name: '平均分',
      type: 'bar',
      barWidth: '46%',
      data: classList.value.map((item, index) => ({
        value: Number(item.avg) || 0,
        itemStyle: {
          // 高亮班级用金色,其余蓝色降饱和
          color: index === activeIndex.value ? '#f5c542' : '#2f7bff',
          opacity: index === activeIndex.value ? 1 : 0.72,
          borderRadius: [4, 4, 0, 0]
        }
      })),
      label: {
        show: true,
        position: 'top',
        color: '#dfeaff',
        formatter: ({ value }) => Number(value).toFixed(1)
      }
    }
  ]
})

const buildRateOption = () => ({
  backgroundColor: 'transparent',
  tooltip: { trigger: 'axis' },
  legend: {
    data: ['及格率', '优秀率'],
    top: 6,
    textStyle: { color: '#c9d8f0' }
  },
  grid: { left: 120, right: 56, top: 44, bottom: 24 },
  yAxis: {
    type: 'category',
    data: classList.value.map((item) => item.className),
    inverse: true,
    axisLabel: { color: AXIS_TEXT },
    axisLine: { lineStyle: { color: SPLIT_LINE } }
  },
  xAxis: {
    type: 'value',
    max: 100,
    axisLabel: { color: AXIS_TEXT, formatter: '{value}%' },
    splitLine: { lineStyle: { color: SPLIT_LINE } }
  },
  series: [
    {
      name: '及格率',
      type: 'bar',
      barWidth: 10,
      itemStyle: { color: '#38b26f', borderRadius: [0, 5, 5, 0] },
      label: { show: true, position: 'right', color: '#c9d8f0', formatter: '{c}%' },
      data: classList.value.map((item) => Number(item.passRate) || 0)
    },
    {
      name: '优秀率',
      type: 'bar',
      barWidth: 10,
      itemStyle: { color: '#f5a623', borderRadius: [0, 5, 5, 0] },
      label: { show: true, position: 'right', color: '#c9d8f0', formatter: '{c}%' },
      data: classList.value.map((item) => Number(item.excellentRate) || 0)
    }
  ]
})

const renderCharts = () => {
  if (avgEl.value) {
    if (!avgChart) avgChart = echarts.init(avgEl.value)
    avgChart.setOption(buildAvgOption(), true)
  }
  if (rateEl.value) {
    if (!rateChart) rateChart = echarts.init(rateEl.value)
    rateChart.setOption(buildRateOption(), true)
  }
}

const loadStats = async () => {
  loading.value = true
  try {
    const data = await bigscreenStats()
    classList.value = Array.isArray(data) ? data : []
    activeIndex.value = 0
    await nextTick() // 等图表容器随 v-if(classList.length) 挂载
    renderCharts()
    startRotate()
  } catch (e) {
    classList.value = [] // 提示由请求层统一处理(如学生 403)
  } finally {
    loading.value = false
  }
}

const handleResize = () => {
  avgChart?.resize()
  rateChart?.resize()
}

onMounted(() => {
  loadStats()
  window.addEventListener('resize', handleResize)
})

onUnmounted(() => {
  // 定时器与实例必须成对清理(任务口径:setInterval 清理 + dispose)
  stopRotate()
  window.removeEventListener('resize', handleResize)
  avgChart?.dispose()
  avgChart = null
  rateChart?.dispose()
  rateChart = null
})

/** 退出大屏:返回统计分析页 */
const exitBigscreen = () => {
  router.push('/stats/analysis')
}

/** Top10 名次序号(下标即名次) */
const top10 = computed(() => activeClass.value?.top10 || [])
</script>

<template>
  <div class="bigscreen-page">
    <!-- 顶栏:标题 + 退出大屏(右上角) -->
    <header class="screen-header">
      <div class="screen-title">
        <span class="title-main">成绩班级对比大屏</span>
        <span class="title-sub">GRADES COMPARISON · 每 10 秒轮换高亮班级</span>
      </div>
      <el-button class="exit-btn" plain size="small" @click="exitBigscreen">退出大屏</el-button>
    </header>

    <div v-loading="loading" class="screen-body" element-loading-background="rgba(5, 12, 30, 0.8)">
      <template v-if="classList.length">
        <div class="screen-grid">
          <!-- 左:各班平均分柱状 -->
          <section class="panel panel-left">
            <h3 class="panel-title">各班平均分</h3>
            <div ref="avgEl" class="chart chart-avg"></div>
          </section>

          <!-- 右上:及格率/优秀率横向条形 -->
          <section class="panel panel-right-top">
            <h3 class="panel-title">及格率 / 优秀率</h3>
            <div ref="rateEl" class="chart chart-rate"></div>
          </section>

          <!-- 右下:高亮班级 Top10 表格轮播(transition CSS 动画) -->
          <section class="panel panel-right-bottom">
            <h3 class="panel-title">
              {{ activeClass.className }} · Top10
              <span class="panel-badge">{{ activeClass.courseName }} · {{ activeClass.teacherName }}</span>
            </h3>
            <div class="top10-wrap">
              <transition name="slide-fade" mode="out-in">
                <table :key="activeClass.classId" class="top10-table">
                  <thead>
                    <tr>
                      <th class="col-rank">名次</th>
                      <th>学生</th>
                      <th class="col-total">总分</th>
                    </tr>
                  </thead>
                  <tbody>
                    <tr v-for="(item, index) in top10" :key="index">
                      <td class="col-rank">
                        <span class="rank-badge" :class="{ 'rank-top3': index < 3 }">{{ index + 1 }}</span>
                      </td>
                      <td>{{ item.studentName }}</td>
                      <td class="col-total">{{ (Number(item.total) || 0).toFixed(1) }}</td>
                    </tr>
                  </tbody>
                </table>
              </transition>
            </div>
          </section>
        </div>
      </template>

      <div v-else-if="!loading" class="screen-empty">
        <el-empty description="暂无大屏数据（需要 stats:view 权限且已有成绩数据）" :image-size="100" />
      </div>
    </div>
  </div>
</template>

<style scoped>
/* 独立深色全屏容器:不经 MainLayout,自带背景与排版(不依赖 html.dark) */
.bigscreen-page {
  min-height: 100vh;
  display: flex;
  flex-direction: column;
  background:
    radial-gradient(1200px 500px at 20% -10%, rgba(47, 123, 255, 0.18), transparent 60%),
    radial-gradient(900px 420px at 90% 110%, rgba(56, 178, 111, 0.12), transparent 60%),
    #071026;
  color: #dfeaff;
}

.screen-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 18px 28px 12px;
  border-bottom: 1px solid rgba(142, 166, 201, 0.18);
}

.title-main {
  font-size: 22px;
  font-weight: 700;
  letter-spacing: 2px;
  color: #ffffff;
}

.title-sub {
  margin-left: 14px;
  font-size: 12px;
  letter-spacing: 1px;
  color: rgba(201, 216, 240, 0.55);
}

.exit-btn {
  background: transparent;
  border-color: rgba(142, 166, 201, 0.4);
  color: #c9d8f0;
}

.exit-btn:hover {
  border-color: #f5c542;
  color: #f5c542;
}

.screen-body {
  flex: 1;
  padding: 20px 28px 24px;
}

.screen-grid {
  display: grid;
  grid-template-columns: 3fr 2fr;
  grid-template-rows: 1fr 1fr;
  gap: 18px;
  min-height: calc(100vh - 140px);
}

.panel {
  background: rgba(12, 24, 48, 0.72);
  border: 1px solid rgba(142, 166, 201, 0.18);
  border-radius: 10px;
  padding: 14px 18px 16px;
}

.panel-left {
  grid-row: 1 / span 2;
}

.panel-title {
  margin: 0 0 10px;
  font-size: 15px;
  font-weight: 600;
  color: #ffffff;
}

.panel-badge {
  margin-left: 10px;
  font-size: 12px;
  font-weight: 400;
  color: rgba(201, 216, 240, 0.6);
}

.chart {
  width: 100%;
}

.chart-avg {
  height: calc(100% - 34px);
  min-height: 320px;
}

.chart-rate {
  height: 100%;
  min-height: 150px;
}

/* Top10 表格:原生 table 深色样式 + transition 动画(任务口径 CSS 动画即可) */
.top10-wrap {
  overflow: hidden;
}

.top10-table {
  width: 100%;
  border-collapse: collapse;
  font-size: 13px;
}

.top10-table th,
.top10-table td {
  padding: 7px 10px;
  text-align: left;
  border-bottom: 1px solid rgba(142, 166, 201, 0.14);
}

.top10-table th {
  color: rgba(201, 216, 240, 0.6);
  font-weight: 500;
}

.top10-table tbody tr:hover {
  background: rgba(47, 123, 255, 0.12);
}

.col-rank {
  width: 64px;
  text-align: center;
}

.col-total {
  width: 90px;
  text-align: right;
  color: #f5c542;
  font-weight: 600;
}

.rank-badge {
  display: inline-block;
  min-width: 22px;
  padding: 1px 6px;
  border-radius: 10px;
  text-align: center;
  color: #c9d8f0;
  background: rgba(142, 166, 201, 0.18);
}

.rank-top3 {
  color: #071026;
  background: #f5c542;
  font-weight: 700;
}

/* 轮播过渡:上滑淡入 / 上滑淡出(mode out-in,classId 作 key 触发) */
.slide-fade-enter-active {
  transition: all 0.5s ease-out;
}

.slide-fade-leave-active {
  transition: all 0.28s ease-in;
}

.slide-fade-enter-from {
  opacity: 0;
  transform: translateY(16px);
}

.slide-fade-leave-to {
  opacity: 0;
  transform: translateY(-12px);
}

.screen-empty {
  display: flex;
  align-items: center;
  justify-content: center;
  min-height: 60vh;
}
</style>
