<script setup>
import { computed, nextTick, onMounted, onUnmounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import echarts from '@/utils/echarts'
import { disposeRadar, renderRadar, resizeRadar } from '@/utils/radar'
import { brandGradient, chartTextColor, watchThemeChange } from '@/utils/chartTheme'
import { listClasses } from '@/api/biz'
import { classStats, listClassScores, studentRadarById } from '@/api/score'

/**
 * 统计分析(M5,stats:view):班次选择 + 统计卡片(平均/最高/最低/及格率/优秀率)
 * + 分数段直方图(ECharts bar,bins)+ 分数段人数表 + 四分项雷达
 * (选择学生 → GET /api/stats/radar/{studentId},本人 vs 班级均值双系列)。
 * 「进入班级对比大屏」按钮跳静态路由 /stats/bigscreen(守卫仅查登录,数据权限
 * 由后端 stats:view 裁剪)。直方图实例 onUnmounted dispose,resize 监听同步移除;
 * 雷达渲染走 utils/radar.js 统一入口(M5 评审整改:与 mine/scores 页消重,
 * 含 dispose/resize),页面不再各自持有 radarChart 实例。
 *
 * 比率口径备注:passRate/excellentRate 按后端百分数数值(0-100,如 86.7)消费,
 * 展示拼接 %;若后端实测返回 0-1 小数,需在此统一换算(留评审确认)。
 */

const router = useRouter()

// ---------- 班次选择 ----------
const classOptions = ref([])
const classId = ref(null)
const classLoading = ref(false)

const loadClasses = async () => {
  classLoading.value = true
  try {
    const data = await listClasses({ page: 1, size: 200 })
    classOptions.value = Array.isArray(data?.records) ? data.records : []
    if (!classId.value && classOptions.value.length) {
      classId.value = classOptions.value[0].id
    }
  } catch (e) {
    // 提示由请求层统一处理
  } finally {
    classLoading.value = false
  }
}
onMounted(loadClasses)

// ---------- 班级统计(ClassStatsVO) ----------
const stats = ref(null)
const statsLoading = ref(false)

const loadStats = async () => {
  if (!classId.value) {
    stats.value = null
    return
  }
  statsLoading.value = true
  try {
    stats.value = (await classStats(classId.value)) || null
  } catch (e) {
    stats.value = null
  } finally {
    statsLoading.value = false
  }
  // stats 卡片区 v-if 渲染后雷达/直方图容器才存在:若学生雷达先于 stats 返回,此处补渲染
  await nextTick()
  renderRadar(radarEl, radarVo.value)
  renderBarChart()
}

const fmtRate = (value) => {
  const num = Number(value)
  return Number.isNaN(num) ? '-' : `${num.toFixed(1)}%`
}

// 分箱总人数(占比分母):bins 计数为 JSON 数值可直接求和
const binsTotal = computed(() =>
  (stats.value?.bins || []).reduce((sum, bin) => sum + (Number(bin.count) || 0), 0)
)

// ---------- 分数段直方图(ECharts bar) ----------
const barEl = ref(null)
let barChart = null

/**
 * ECharts 文字色跟随 Element Plus 深浅主题(截图实测缺陷 3 整改):
 * canvas 的 fillStyle 不解析 CSS var(),取 html 上 EP 变量的计算值——
 * M10 收口到 utils/chartTheme.js(与仪表盘/雷达共用同一口径)。
 */

/**
 * 渲染分数段直方图。
 *
 * <p>缺陷 3 修复:本函数原已定义但 loadStats 从未调用(构建期被 tree-shake 消除),
 * 页面直方图区域恒空白。现由 loadStats 拿到 bins 后(与雷达同点)调用。</p>
 *
 * <p>实例纪律:① 复用同一实例 + setOption(_, true) notMerge 全量替换(切班次不留旧系列);
 * ② 容器在 v-if="stats" 下可能重新挂载(stats 置 null 再恢复),旧实例绑定已分离节点,
 * 按 getDom() 比对不符先 dispose 再 init——与 utils/radar.js 的 WeakMap 惰性 init 同口径;
 * ③ onUnmounted dispose + resize 监听成对清理。</p>
 */
const renderBarChart = () => {
  if (!barEl.value) return
  // 容器重新挂载:旧实例画在已分离节点上,先回收再按新 DOM init
  if (barChart && barChart.getDom() !== barEl.value) {
    barChart.dispose()
    barChart = null
  }
  if (!barChart) barChart = echarts.init(barEl.value)
  const bins = stats.value?.bins || []
  const axisColor = chartTextColor()
  barChart.setOption(
    {
      tooltip: { trigger: 'axis' },
      grid: { left: 44, right: 20, top: 32, bottom: 28 },
      xAxis: {
        type: 'category',
        data: bins.map((bin) => bin.label),
        axisLabel: { color: axisColor, interval: 0 }
      },
      yAxis: { type: 'value', minInterval: 1, axisLabel: { color: axisColor } },
      series: [
        {
          name: '人数',
          type: 'bar',
          barWidth: '55%',
          itemStyle: {
            // M10:垂直渐变柱(indigo→violet)+ 顶部圆角
            color: brandGradient(1, 0.55),
            borderRadius: [6, 6, 0, 0]
          },
          label: { show: true, position: 'top', color: chartTextColor() },
          data: bins.map((bin) => Number(bin.count) || 0)
        }
      ]
    },
    true
  )
}

// ---------- 学生雷达(studentRadarById,stats:view 教师查指定学生) ----------
const students = ref([])
const studentsLoading = ref(false)
const studentId = ref(null)
const radarVo = ref(null)
const radarLoading = ref(false)

const radarEl = ref(null)

/** 学生下拉数据源:班级成绩表(score:list,教师/ADMIN 均可用) */
const loadStudents = async () => {
  if (!classId.value) {
    students.value = []
    return
  }
  studentsLoading.value = true
  try {
    const data = await listClassScores(classId.value)
    students.value = Array.isArray(data) ? data : []
    // 默认选中第一名学生,雷达区开箱即有对比图
    studentId.value = students.value.length ? students.value[0].studentId : null
  } catch (e) {
    students.value = []
    studentId.value = null
  } finally {
    studentsLoading.value = false
  }
}

const loadRadar = async () => {
  if (!studentId.value) {
    radarVo.value = null
    renderRadar(radarEl, null)
    return
  }
  radarLoading.value = true
  try {
    radarVo.value = (await studentRadarById(studentId.value)) || null
  } catch (e) {
    radarVo.value = null
  } finally {
    radarLoading.value = false
  }
  // 等雷达容器随 v-if(stats) 挂载后再渲染,避免隐藏/未挂载态下初始化出 0 尺寸图
  await nextTick()
  renderRadar(radarEl, radarVo.value)
}

// ---------- 班次切换:统计 + 学生下拉联动重载 ----------
watch(classId, () => {
  loadStats()
  loadStudents()
})

watch(studentId, loadRadar)

// ---------- ECharts 生命周期:resize 监听 + dispose(内存纪律) ----------
// 雷达实例生命周期收口在 utils/radar.js(按 DOM 惰性 init + disposeRadar 回收)
const handleResize = () => {
  barChart?.resize()
  resizeRadar(radarEl)
}

// 主题切换(html.dark class)后重绘直方图与雷达:ECharts 文字色取的是 EP CSS 变量
// 计算值,不会随 class 切换自动刷新;监听 class 变化按新主题重设
// (M10:雷达渐变/文字色同样主题感知,改为两者都重绘;解绑函数成对清理)
let unwatchTheme = null

onMounted(() => {
  window.addEventListener('resize', handleResize)
  unwatchTheme = watchThemeChange(() => {
    renderBarChart()
    renderRadar(radarEl, radarVo.value)
  })
})

onUnmounted(() => {
  window.removeEventListener('resize', handleResize)
  if (unwatchTheme) unwatchTheme()
  barChart?.dispose()
  barChart = null
  disposeRadar(radarEl)
})

/** 进入班级对比大屏(静态路由 /stats/bigscreen) */
const gotoBigscreen = () => {
  router.push('/stats/bigscreen')
}
</script>

<template>
  <div class="stats-analysis-page">
    <el-card shadow="never" class="toolbar-card">
      <div class="analysis-toolbar">
        <el-select
          v-model="classId"
          class="class-select"
          filterable
          placeholder="选择教学班"
          :loading="classLoading"
        >
          <el-option
            v-for="item in classOptions"
            :key="item.id"
            :label="`${item.name}（${item.courseName}·${item.term}）`"
            :value="item.id"
          />
        </el-select>
        <el-button type="primary" plain @click="gotoBigscreen">进入班级对比大屏</el-button>
      </div>
    </el-card>

    <template v-if="stats">
      <!-- 统计卡片:平均/最高/最低/及格率/优秀率 -->
      <el-row :gutter="16" v-loading="statsLoading" class="stat-cards">
        <el-col :span="4" :xs="12">
          <el-card shadow="hover" class="stat-card">
            <el-statistic title="平均分" :value="Number(stats.avg) || 0" :precision="1" />
          </el-card>
        </el-col>
        <el-col :span="4" :xs="12">
          <el-card shadow="hover" class="stat-card">
            <el-statistic title="最高分" :value="Number(stats.max) || 0" :precision="1" />
          </el-card>
        </el-col>
        <el-col :span="4" :xs="12">
          <el-card shadow="hover" class="stat-card">
            <el-statistic title="最低分" :value="Number(stats.min) || 0" :precision="1" />
          </el-card>
        </el-col>
        <el-col :span="6" :xs="12">
          <el-card shadow="hover" class="stat-card">
            <el-statistic title="及格率" :value="Number(stats.passRate) || 0" :precision="1" suffix="%" />
          </el-card>
        </el-col>
        <el-col :span="6" :xs="12">
          <el-card shadow="hover" class="stat-card">
            <el-statistic title="优秀率" :value="Number(stats.excellentRate) || 0" :precision="1" suffix="%" />
          </el-card>
        </el-col>
      </el-row>

      <el-row :gutter="16" class="chart-row">
        <!-- 直方图 + 分数段人数表 -->
        <el-col :span="14" :xs="24">
          <el-card shadow="never" class="panel-card">
            <template #header>分数段分布直方图</template>
            <div ref="barEl" class="chart-box chart-bar"></div>
          </el-card>
        </el-col>
        <el-col :span="10" :xs="24">
          <el-card shadow="never" class="panel-card">
            <template #header>分数段人数</template>
            <el-table :data="stats.bins || []" stripe size="small" max-height="320">
              <el-table-column prop="label" label="分数段" />
              <el-table-column prop="count" label="人数" width="90" align="center" />
              <el-table-column label="占比" width="110" align="center">
                <template #default="{ row }">
                  {{ binsTotal ? ((Number(row.count) / binsTotal) * 100).toFixed(1) : '0.0' }}%
                </template>
              </el-table-column>
            </el-table>
          </el-card>
        </el-col>
      </el-row>

      <!-- 四分项雷达:本人 vs 班级均值 -->
      <el-card shadow="never" class="panel-card radar-card">
        <template #header>
          <div class="radar-header">
            <span>四分项雷达（本人 vs 班级均值）</span>
            <el-select
              v-model="studentId"
              class="student-select"
              filterable
              clearable
              placeholder="选择学生"
              :loading="studentsLoading"
            >
              <el-option
                v-for="student in students"
                :key="student.studentId"
                :label="`${student.studentName}（${student.sno}）`"
                :value="student.studentId"
              />
            </el-select>
          </div>
        </template>
        <div v-loading="radarLoading" class="chart-box chart-radar">
          <!-- 容器常驻挂载:保证 echarts.init 拿到有效尺寸;空态用覆盖层呈现 -->
          <div ref="radarEl" class="chart-inner"></div>
          <div v-if="!radarVo && !radarLoading" class="radar-empty">
            <el-empty description="请选择学生查看雷达对比" :image-size="72" />
          </div>
        </div>
      </el-card>
    </template>

    <el-card v-else shadow="never">
      <el-empty v-loading="statsLoading" description="暂无统计数据：请先选择教学班（成绩发布后统计口径以已发布成绩为准）" :image-size="90" />
    </el-card>
  </div>
</template>

<style scoped>
.toolbar-card {
  margin-bottom: 16px;
}

.analysis-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  flex-wrap: wrap;
}

.class-select {
  width: 320px;
}

.stat-cards {
  margin-bottom: 16px;
}

.stat-card :deep(.el-statistic__head) {
  font-size: 13px;
}

.chart-row {
  margin-bottom: 16px;
}

.panel-card {
  height: 100%;
}

.chart-box {
  position: relative;
}

.chart-bar {
  height: 320px;
}

.chart-radar {
  height: 360px;
  display: flex;
  align-items: center;
  justify-content: center;
}

.chart-inner {
  width: 100%;
  height: 100%;
}

/* 空态覆盖层:雷达容器常驻挂载,未选学生时盖住画布 */
.radar-empty {
  position: absolute;
  inset: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  background-color: var(--el-bg-color);
}

.radar-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  flex-wrap: wrap;
}

.student-select {
  width: 240px;
}
</style>
