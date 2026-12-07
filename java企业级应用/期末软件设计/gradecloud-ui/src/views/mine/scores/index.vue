<script setup>
import { computed, nextTick, onMounted, onUnmounted, ref } from 'vue'
import { disposeRadar, renderRadar, resizeRadar } from '@/utils/radar'
import { myScores, studentRadar } from '@/api/score'
import { diagnoseStudent } from '@/api/ai'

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

// ---------- AI 智能学业诊断抽屉 ----------
const aiVisible = ref(false)
const aiLoading = ref(false)
const aiReport = ref(null)
const targetGpa = ref(3.5)
const plannedCredits = ref(15)

const loadAiDiagnosis = async () => {
  aiLoading.value = true
  try {
    aiReport.value = await diagnoseStudent({
      targetGpa: targetGpa.value,
      plannedCredits: plannedCredits.value
    })
  } catch (e) {
    aiReport.value = null
  } finally {
    aiLoading.value = false
  }
}

const openAiDiagnosis = () => {
  aiVisible.value = true
  loadAiDiagnosis()
}

const riskTagMeta = (risk) => {
  if (risk === 'HIGH') return { text: '高风险预警', type: 'danger' }
  if (risk === 'MEDIUM') return { text: '中度关注', type: 'warning' }
  return { text: '学业稳健', type: 'success' }
}
</script>

<template>
  <div class="mine-scores-page">
    <!-- 我的成绩单 -->
    <el-card shadow="never" class="table-card">
      <template #header>
        <div class="card-head-flex">
          <span>我的成绩单</span>
          <el-button type="primary" size="small" @click="openAiDiagnosis">
            AI 智能学业诊断
          </el-button>
        </div>
      </template>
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

    <!-- AI 智能学业诊断与目标 GPA 推演抽屉 -->
    <el-drawer v-model="aiVisible" title="AI 智能学业诊断与目标 GPA 推演" size="560px">
      <div v-loading="aiLoading" class="ai-drawer-body">
        <template v-if="aiReport">
          <div class="ai-meta-bar">
            <el-tag size="small" effect="plain">{{ aiReport.engineMode }}</el-tag>
            <el-tag :type="riskTagMeta(aiReport.riskLevel).type" size="small">
              {{ riskTagMeta(aiReport.riskLevel).text }}
            </el-tag>
          </div>

          <el-descriptions :column="2" border size="small" class="ai-desc">
            <el-descriptions-item label="当前加权 GPA">{{ aiReport.currentGpa }}</el-descriptions-item>
            <el-descriptions-item label="已修总学分">{{ aiReport.totalCredits }}</el-descriptions-item>
            <el-descriptions-item label="加权/算术均分">{{ aiReport.avgScore }}</el-descriptions-item>
            <el-descriptions-item label="成绩波动标准差">{{ aiReport.scoreStdDev }}</el-descriptions-item>
            <el-descriptions-item label="优势维度">{{ aiReport.strongestDimension }}</el-descriptions-item>
            <el-descriptions-item label="短板维度">{{ aiReport.weakestDimension }}</el-descriptions-item>
          </el-descriptions>

          <el-card shadow="never" class="ai-sim-card">
            <template #header>目标 GPA 动态推演模拟器</template>
            <div class="sim-controls">
              <div class="sim-item">
                <span>目标 GPA：</span>
                <el-input-number v-model="targetGpa" :min="1.5" :max="4.0" :step="0.1" :precision="2" size="small" />
              </div>
              <div class="sim-item">
                <span>下学期学分：</span>
                <el-input-number v-model="plannedCredits" :min="2" :max="35" :step="1" size="small" />
              </div>
              <el-button type="primary" size="small" @click="loadAiDiagnosis">重新推演</el-button>
            </div>
            <el-alert
              :type="aiReport.targetAchievable ? 'success' : 'warning'"
              show-icon
              :closable="false"
              class="sim-alert"
            >
              <template #title>
                <span v-if="aiReport.targetAchievable">
                  达成目标 GPA {{ aiReport.targetGpa }}：下学期需取得平均绩点 <b>{{ aiReport.requiredNextGpa }}</b>（约合百分制 <b>{{ aiReport.requiredNextAvgScore }}</b> 分）
                </span>
                <span v-else>
                  理论所需下学期绩点 {{ aiReport.requiredNextGpa }} 超出 4.00 上限，建议分阶段稳步提升
                </span>
              </template>
            </el-alert>
          </el-card>

          <div class="ai-section-title">AI 学业画像综述</div>
          <p class="ai-narrative">{{ aiReport.summaryNarrative }}</p>

          <div class="ai-section-title">分课程 Z-Score 相对位次分析</div>
          <el-table :data="aiReport.courseInsights || []" stripe border size="small">
            <el-table-column prop="courseName" label="课程" min-width="120" show-overflow-tooltip />
            <el-table-column prop="score" label="成绩" width="65" align="center" />
            <el-table-column prop="classMean" label="班均" width="65" align="center" />
            <el-table-column prop="zScore" label="Z-Score" width="80" align="center" />
            <el-table-column prop="tag" label="诊断标签" width="90" align="center" />
          </el-table>

          <div class="ai-section-title">个性化提升建议</div>
          <ul class="ai-suggest-list">
            <li v-for="(s, idx) in aiReport.actionSuggestions || []" :key="idx">{{ s }}</li>
          </ul>
        </template>
      </div>
    </el-drawer>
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

/* 名次高亮(M11 学籍公文):朱砂双线章,呼应 GPA 排名页章口径 */
.rank-highlight {
  display: inline-block;
  padding: 2px 10px;
  border-radius: 0;
  font-weight: 600;
  font-size: 12px;
  letter-spacing: 0.04em;
  color: var(--gb-seal);
  background: transparent;
  border: 1.5px solid var(--gb-seal);
}

html.dark .rank-highlight {
  color: #c26156;
  border-color: #c26156;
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

.card-head-flex {
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.ai-drawer-body {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.ai-meta-bar {
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.ai-sim-card {
  margin-top: 4px;
}

.sim-controls {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 10px;
}

.sim-item {
  display: flex;
  align-items: center;
  gap: 4px;
  font-size: 13px;
}

.sim-alert {
  margin-top: 10px;
}

.ai-section-title {
  font-weight: 600;
  font-size: 14px;
  color: var(--gb-navy);
  margin-top: 4px;
}

html.dark .ai-section-title {
  color: var(--gb-gold);
}

.ai-narrative {
  margin: 0;
  font-size: 13.5px;
  line-height: 1.7;
  color: var(--el-text-color-regular);
}

.ai-suggest-list {
  margin: 0;
  padding-left: 18px;
  font-size: 13px;
  line-height: 1.7;
  color: var(--el-text-color-regular);
}
</style>
