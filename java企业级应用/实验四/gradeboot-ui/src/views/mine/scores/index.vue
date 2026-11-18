<script setup>
import { computed, nextTick, onMounted, onUnmounted, ref } from 'vue'
import { disposeRadar, renderRadar, resizeRadar } from '@/utils/radar'
import { myScores, studentRadar } from '@/api/score'

/**
 * 我的成绩(M5,STUDENT,my:score):GET /api/my/scores 成绩单
 * - 列:课程/教师/学分/四分项/总分/等级/名次/状态;
 * - 名次列高亮显示"第 N 名 / 共 M 人"(发布后才可见;草稿行 rank=null 显示"—"并打草稿 tag);
 * - 四分项雷达:走 GET /api/my/radar(M5 契约补齐,学生本人专用端点,studentId
 *   由后端从登录态解析);消费字段与教师 analysis 页同一 RadarVO
 *   (indicators/student/classAvg),页面消费不变;
 *   MyScoreVO.studentId 已由后端回填(api/score.js 备注 3),用于雷达接力触发的就绪判定;
 * - 雷达渲染走 utils/radar.js 统一入口(M5 评审整改:与 analysis 页消重,
 *   含 dispose/resize),页面不再各自持有 radarChart 实例。
 */

const scores = ref([])
const scoresLoading = ref(false)

const loadScores = async () => {
  scoresLoading.value = true
  try {
    const data = await myScores()
    scores.value = Array.isArray(data) ? data : []
  } catch (e) {
    scores.value = []
  } finally {
    scoresLoading.value = false
  }
  // 雷达接力触发:以成绩单(含回填 studentId)就绪为信号再拉雷达,保持既有加载时序不变
  if (selfStudentId.value) {
    await loadRadar()
  } else {
    renderRadar(radarEl, null)
  }
}

/** 本人 studentId:取成绩单中首个携带 studentId 的行(后端已回填,见文件头) */
const selfStudentId = computed(
  () => scores.value.find((row) => row.studentId !== null && row.studentId !== undefined)?.studentId ?? null
)

const isPublished = (row) => Number(row.status) === 1

const statusTag = (row) =>
  isPublished(row) ? { text: '已发布', type: 'success' } : { text: '草稿', type: 'warning' }

/** 名次展示:已发布且有排名 → "第 N 名 / 共 M 人"(高亮);草稿/无排名 → "—" */
const rankText = (row) => {
  if (!isPublished(row) || row.rank == null || row.totalCount == null) return '—'
  return `第 ${row.rank} 名 / 共 ${row.totalCount} 人`
}
const rankKnown = (row) => rankText(row) !== '—'

const GRADE_TAG = { A: 'success', B: '', C: 'warning', D: 'danger', F: 'danger' }
const gradeTagType = (grade) => GRADE_TAG[grade] ?? 'info'
const formatScore = (value) => (value === null || value === undefined ? '-' : value)

// ---------- 四分项雷达(本人 vs 班级均值,渲染收口 utils/radar.js) ----------
const radarVo = ref(null)
const radarLoading = ref(false)
const radarEl = ref(null)

const loadRadar = async () => {
  if (!selfStudentId.value) {
    // 防御分支:成绩单无 studentId 行(如暂无选课记录)时不发雷达请求
    radarVo.value = null
    renderRadar(radarEl, null)
    return
  }
  radarLoading.value = true
  try {
    // 学生本人雷达专用端点 /api/my/radar(M5 契约补齐):studentId 由后端解析,无需传参
    radarVo.value = (await studentRadar()) || null
  } catch (e) {
    radarVo.value = null
  } finally {
    radarLoading.value = false
  }
  await nextTick()
  renderRadar(radarEl, radarVo.value)
}

const handleResize = () => {
  resizeRadar(radarEl)
}

onMounted(() => {
  // 成绩单与雷达存在依赖(studentId 取自成绩单),只发起 loadScores,
  // 雷达由 loadScores 尾部按 studentId 就绪与否接力触发
  loadScores()
  window.addEventListener('resize', handleResize)
})

onUnmounted(() => {
  window.removeEventListener('resize', handleResize)
  // 雷达实例生命周期收口在 utils/radar.js(按 DOM 惰性 init + disposeRadar 回收)
  disposeRadar(radarEl)
})
</script>

<template>
  <div class="mine-scores-page">
    <!-- 我的成绩单 -->
    <el-card shadow="never" class="table-card">
      <template #header>我的成绩单</template>
      <el-table v-loading="scoresLoading" :data="scores" stripe border>
        <el-table-column prop="courseName" label="课程" min-width="150" show-overflow-tooltip />
        <el-table-column prop="teacherName" label="教师" width="100" />
        <el-table-column prop="credit" label="学分" width="70" align="center" />
        <el-table-column prop="ordinary" label="平时" width="80" align="center">
          <template #default="{ row }">{{ formatScore(row.ordinary) }}</template>
        </el-table-column>
        <el-table-column prop="midTerm" label="期中" width="80" align="center">
          <template #default="{ row }">{{ formatScore(row.midTerm) }}</template>
        </el-table-column>
        <el-table-column prop="experiment" label="实验" width="80" align="center">
          <template #default="{ row }">{{ formatScore(row.experiment) }}</template>
        </el-table-column>
        <el-table-column prop="finalExam" label="期末" width="80" align="center">
          <template #default="{ row }">{{ formatScore(row.finalExam) }}</template>
        </el-table-column>
        <el-table-column prop="total" label="总分" width="86" align="center">
          <template #default="{ row }">
            <span class="total-text">{{ formatScore(row.total) }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="grade" label="等级" width="78" align="center">
          <template #default="{ row }">
            <el-tag v-if="row.grade" :type="gradeTagType(row.grade)" size="small">{{ row.grade }}</el-tag>
            <span v-else>-</span>
          </template>
        </el-table-column>
        <!-- 名次列:高亮"第 N 名 / 共 M 人";草稿行 rank=null 显示"—" -->
        <el-table-column label="名次" width="160" align="center">
          <template #default="{ row }">
            <span v-if="rankKnown(row)" class="rank-highlight">{{ rankText(row) }}</span>
            <span v-else class="rank-none">—</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="90" align="center">
          <template #default="{ row }">
            <el-tag :type="statusTag(row).type" size="small">{{ statusTag(row).text }}</el-tag>
          </template>
        </el-table-column>
        <template #empty>
          <el-empty description="暂无成绩记录（选课并等教师发布成绩后可见）" :image-size="80" />
        </template>
      </el-table>
    </el-card>

    <!-- 我的四分项雷达 -->
    <el-card shadow="never" class="radar-card">
      <template #header>我的四分项雷达（vs 班级均值）</template>
      <div v-loading="radarLoading" class="chart-box">
        <div ref="radarEl" class="chart-inner"></div>
        <div v-if="!radarVo && !radarLoading" class="radar-empty">
          <el-empty
            :description="
              selfStudentId
                ? '暂无雷达数据：需已有成绩发布后可查看'
                : '暂无成绩单记录，暂不能展示本人雷达'
            "
            :image-size="72"
          />
        </div>
      </div>
    </el-card>
  </div>
</template>

<style scoped>
.table-card {
  margin-bottom: 16px;
}

.total-text {
  font-weight: 600;
  color: var(--el-color-primary);
}

/* 名次高亮(M10):琥珀渐变胶囊徽章,呼应 GPA 排名页奖牌口径 */
.rank-highlight {
  display: inline-block;
  padding: 3px 12px;
  border-radius: 999px;
  font-weight: 700;
  font-size: 12px;
  color: #92610a;
  background: linear-gradient(135deg, rgba(251, 191, 36, 0.18), rgba(245, 158, 11, 0.14));
  border: 1px solid rgba(245, 158, 11, 0.4);
}

html.dark .rank-highlight {
  color: #fbbf24;
}

.rank-none {
  color: var(--el-text-color-secondary);
}

.chart-box {
  position: relative;
  height: 340px;
}

.chart-inner {
  width: 100%;
  height: 100%;
}

/* 空态覆盖层:雷达容器常驻挂载保证 init 尺寸 */
.radar-empty {
  position: absolute;
  inset: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  background-color: var(--el-bg-color);
}
</style>
