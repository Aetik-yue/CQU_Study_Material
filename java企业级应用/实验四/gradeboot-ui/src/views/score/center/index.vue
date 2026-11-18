<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import { usePermissionStore } from '@/stores/permission'
import { listClasses } from '@/api/biz'
import {
  listClassScores,
  updateScoreItem,
  generateScores,
  publishScores,
  exportScores
} from '@/api/score'

/**
 * 成绩中心(M5):教师按教学班录入/模拟生成/发布/导出成绩。
 * - 行内编辑:el-input-number 0-100 分项单元格,blur 且值变化才 PUT 单项(节流口径);
 *   PUT 成功用响应里的成绩行就地替换本地行(总分/等级由后端重算后随响应回显,
 *   M5 评审整改:不再全班重拉),PUT 失败才回退全班刷新;
 *   已发布行(status===1)只读置灰,总分/等级/状态只读(均由后端计算);
 * - 写权限 score:edit 缺失时整表降级只读(经 permission.has 判断,与 v-permission 同码;
 *   因需要"只读降级渲染"而非移除 DOM,故用 store 判断替代指令,见 cells 渲染分支);
 * - 类内小结行:平均分/及格率由前端按当前已加载行计算,口径与表格所见严格一致——
 *   total 为 null/空串(未录齐的草稿行)显示"-"且不计入小结,先判原值再 Number
 *   (Number(null)=0 会把未录行当 0 分,M5 评审必修);含草稿行实时反馈;
 *   备选 GET /api/stats/class/{id} 的口径(是否含草稿)由后端实现决定,
 *   未发布阶段两者可能不一致,故选前端口径;
 * - 发布缺分项时后端 400 message("还有 N 名学生成绩未录完")由请求层统一弹出展示;
 *   发布成功原样展示后端 message:全已发布班幂等短路 message="成绩已全部发布，无变更"
 *   透传(不再谎报"发布成功"),常规发布 message 为通用占位则回退默认文案
 *   (publishScores 走 _keepEnvelope 信封通道,见 api/score.js);
 * 工具条按钮权限码:score:generate / score:publish / score:list(导出) /
 * score:import(导入占位,M6 上线,当前 disabled)。
 */

const route = useRoute()
const permission = usePermissionStore()

/** 行内编辑权限(score:edit):与 v-permission 同码,以只读降级替代 DOM 移除 */
const canEdit = computed(() => permission.has('score:edit'))

// ---------- 班次选择(教师任教班,来自 GET /api/classes,数据权限已过滤) ----------
const classOptions = ref([])
const classId = ref(null)
const classLoading = ref(false)

const loadClasses = async () => {
  classLoading.value = true
  try {
    const data = await listClasses({ page: 1, size: 200 })
    classOptions.value = Array.isArray(data?.records) ? data.records : []
    applyQueryClassId()
    // 无 URL 预选参数时默认选中第一个班,减少一步操作
    if (!classId.value && classOptions.value.length) {
      classId.value = classOptions.value[0].id
    }
  } catch (e) {
    // 提示由请求层统一处理
  } finally {
    classLoading.value = false
  }
}

/** classes 页"查看"跳转携带 ?classId= 预选;不在任教班列表内的非法 ID 忽略 */
const applyQueryClassId = () => {
  const queryId = Number(route.query.classId)
  if (queryId && classOptions.value.some((item) => Number(item.id) === queryId)) {
    classId.value = queryId
  }
}
watch(() => route.query.classId, applyQueryClassId)

// ---------- 成绩表 ----------
const SCORE_FIELDS = [
  { key: 'ordinary', label: '平时' },
  { key: 'midTerm', label: '期中' },
  { key: 'experiment', label: '实验' },
  { key: 'finalExam', label: '期末' }
]

const scores = ref([])
const scoresLoading = ref(false)

const loadScores = async () => {
  if (!classId.value) {
    scores.value = []
    return
  }
  scoresLoading.value = true
  try {
    const data = await listClassScores(classId.value)
    scores.value = Array.isArray(data) ? data : []
  } catch (e) {
    scores.value = []
  } finally {
    scoresLoading.value = false
  }
}

watch(classId, loadScores)
onMounted(loadClasses)

// ---------- 行内编辑(节流:focus 快照 + blur 比对,值变化才发 PUT) ----------
// 焦点快照:key `${scoreId}:${field}` -> 进入编辑时的原值;blur 时与当前值比对,
// 相同则不发请求(严格"值变化才发"口径);清空(非数字)按契约不支持,blur 回读还原。
const focusSnapshots = new Map()

const onCellFocus = (row, field) => {
  focusSnapshots.set(`${row.scoreId}:${field}`, row[field])
}

const onCellInput = (row, field, value) => {
  row[field] = value // 就地更新使受控显示跟随输入;保存与否由 blur 比对快照决定
}

const onCellBlur = async (row, field) => {
  const snapshotKey = `${row.scoreId}:${field}`
  const original = focusSnapshots.get(snapshotKey)
  focusSnapshots.delete(snapshotKey)
  const value = row[field]
  if (value === original) return // 值未变化:不发请求(节流口径)
  if (typeof value !== 'number') {
    // 清空语义 PUT 契约不支持(仅"数字或省略"):回读该行还原显示
    await reloadRow(row.scoreId)
    return
  }
  try {
    // PUT 响应即更新后的成绩行(ScoreEntryVO;api/request.js 默认解包 Result.data):
    // 就地替换本地行,后端重算的 total/grade 随响应即时回显——
    // M5 评审整改:原实现 finally 里 reloadRow 全班重拉,协作编辑/大班场景
    // 每次 blur 都多一次全表 GET,且会冲掉其他行的焦点编辑快照;
    // 现在成功路径零额外请求,失败才回退全班刷新(见 catch)
    const fresh = await updateScoreItem(row.scoreId, { [field]: value })
    const index = scores.value.findIndex((item) => item.scoreId === row.scoreId)
    if (fresh && index >= 0) scores.value.splice(index, 1, fresh)
    // 成功不逐格弹 toast(高频操作噪音)
  } catch (e) {
    // 失败提示由请求层统一弹出后端 message;回退全班刷新还原显示值
    // (本地行可能已被 onCellInput 改脏,必须整表重拉才能回到后端真实口径)
    await loadScores()
  }
}

/**
 * 单行刷新:重拉全班成绩并按 scoreId 对位替换(总分/等级由后端重算,前端不推算)。
 *
 * <p>M5 评审整改后,行内编辑的成功路径改用 PUT 响应行就地替换(不再走本方法),
 * 本方法保留给两类场景:清空输入(非数字)时还原该行显示;以及发布/生成后
 * 需要按行对位刷新时复用其"全班重拉 + 对位替换"能力(整表变化仍走 loadScores)。</p>
 */
const reloadRow = async (scoreId) => {
  try {
    const data = await listClassScores(classId.value)
    const fresh = (Array.isArray(data) ? data : []).find((item) => item.scoreId === scoreId)
    const index = scores.value.findIndex((item) => item.scoreId === scoreId)
    if (fresh && index >= 0) scores.value.splice(index, 1, fresh)
  } catch (e) {
    // 提示由请求层统一处理
  }
}

const isPublished = (row) => Number(row.status) === 1
const cellEditable = (row) => canEdit.value && !isPublished(row)
const formatScore = (value) => (value === null || value === undefined ? '-' : value)

// 等级语义色:A 优 / B 良 / C 中 / D 及格边缘 / F 不及格(B 用默认蓝,兼容各 EP 小版本)
const GRADE_TAG = { A: 'success', B: '', C: 'warning', D: 'danger', F: 'danger' }
const gradeTagType = (grade) => GRADE_TAG[grade] ?? 'info'

const statusTag = (row) =>
  isPublished(row) ? { text: '已发布', type: 'success' } : { text: '草稿', type: 'warning' }

// ---------- 类内小结行(前端由当前行计算,选型说明见文件头) ----------
// 口径与表格所见严格一致:total 为 null/空串(未录齐的草稿行,表格显示 "-")不计入统计,
// 先判原值再 Number——直接 Number(null) 会得 0,把未录行当成 0 分拉低平均分/及格率(M5 评审必修)
const summaryMethod = ({ columns, data }) => {
  const totals = data
    .map((row) => (row.total != null && row.total !== '' ? Number(row.total) : null))
    .filter((value) => value !== null && !Number.isNaN(value))
  const avg = totals.length ? totals.reduce((sum, v) => sum + v, 0) / totals.length : null
  const pass = totals.filter((v) => v >= 60).length
  return columns.map((column, index) => {
    if (index === 0) return '小结'
    if (column.property === 'total') return avg === null ? '-' : `平均 ${avg.toFixed(1)}`
    if (column.property === 'grade') return totals.length ? `及格率 ${Math.round((pass / totals.length) * 100)}%` : '-'
    return ''
  })
}

// ---------- 工具条动作 ----------
const handleGenerate = async () => {
  try {
    await generateScores(classId.value)
    ElMessage.success('模拟生成完成，成绩保持草稿状态')
  } catch (e) {
    return // 提示由请求层统一处理
  }
  await loadScores()
}

const handlePublish = async () => {
  try {
    // 原样展示后端 message(第 2 轮评审整改:全已发布班幂等短路的
    // message="成绩已全部发布，无变更"必须透传,不能再谎报"发布成功")；
    // M5 评审整改后 Controller 统一映射 message:常规发布为
    // "成绩发布成功，共发布 N 条"，仍走本分支原样展示;
    // 万一 message 为契约通用占位 "success",回退前端默认文案
    const res = await publishScores(classId.value)
    const message = res?.message && res.message !== 'success' ? res.message : ''
    ElMessage.success(message || '发布成功，学生端已可见成绩与名次')
  } catch (e) {
    return // 缺分项 400("还有 N 名学生成绩未录完")由请求层直接展示后端 message
  }
  await loadScores()
}

const exporting = ref(false)

const handleExport = async () => {
  exporting.value = true
  try {
    const filename = await exportScores(classId.value)
    ElMessage.success(`已导出：${filename}`)
  } catch (e) {
    // 失败提示由请求层统一处理
  } finally {
    exporting.value = false
  }
}
</script>

<template>
  <div class="score-center-page">
    <el-card shadow="never">
      <!-- 顶部班次选择 + 工具条 -->
      <div class="center-toolbar">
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

        <div class="toolbar-actions">
          <!-- 模拟生成:二次确认(score:generate) -->
          <el-popconfirm
            title="将按正态分布模拟生成全班四项成绩（保持草稿），确认？"
            confirm-button-text="生成"
            cancel-button-text="取消"
            @confirm="handleGenerate"
          >
            <template #reference>
              <el-button v-permission="'score:generate'" type="warning" plain :disabled="!classId">
                模拟生成
              </el-button>
            </template>
          </el-popconfirm>

          <!-- 发布成绩:二次确认(score:publish);缺分项 400 message 由请求层展示 -->
          <el-popconfirm
            title="发布后学生即可见成绩与名次，确认发布该班全部成绩？"
            confirm-button-text="发布"
            cancel-button-text="取消"
            confirm-button-type="danger"
            @confirm="handlePublish"
          >
            <template #reference>
              <el-button v-permission="'score:publish'" type="danger" plain :disabled="!classId">
                发布成绩
              </el-button>
            </template>
          </el-popconfirm>

          <!-- 导出 Excel(score:list):blob 下载,文件名取 Content-Disposition -->
          <el-button
            v-permission="'score:list'"
            type="primary"
            plain
            :disabled="!classId"
            :loading="exporting"
            @click="handleExport"
          >
            导出 Excel
          </el-button>

          <!-- 导入 Excel(score:import):M6 模板导入上线前占位禁用 -->
          <el-tooltip content="Excel 模板导入将于 M6 上线" placement="top">
            <span class="import-holder">
              <el-button v-permission="'score:import'" type="primary" plain disabled>
                导入 Excel
              </el-button>
            </span>
          </el-tooltip>
        </div>
      </div>

      <!-- 成绩表:行=学生,列=四分项(行内编辑)+总分/等级/状态(只读);底部小结行 -->
      <el-table
        v-loading="scoresLoading"
        :data="scores"
        stripe
        border
        show-summary
        :summary-method="summaryMethod"
        class="score-table"
      >
        <el-table-column type="index" label="#" width="52" align="center" />
        <el-table-column prop="sno" label="学号" width="130" />
        <el-table-column prop="studentName" label="姓名" width="110" />
        <el-table-column
          v-for="field in SCORE_FIELDS"
          :key="field.key"
          :prop="field.key"
          :label="field.label"
          width="140"
          align="center"
        >
          <template #default="{ row }">
            <el-input-number
              v-if="cellEditable(row)"
              class="score-input"
              :model-value="row[field.key]"
              :min="0"
              :max="100"
              :precision="1"
              :step="1"
              :controls="false"
              size="small"
              @update:model-value="(v) => onCellInput(row, field.key, v)"
              @focus="() => onCellFocus(row, field.key)"
              @blur="() => onCellBlur(row, field.key)"
            />
            <!-- 只读展示:已发布行置灰;无 score:edit 权限同样只读 -->
            <span
              v-else
              class="score-readonly"
              :class="{ 'is-published': isPublished(row) }"
            >
              {{ formatScore(row[field.key]) }}
            </span>
          </template>
        </el-table-column>
        <el-table-column prop="total" label="总分" width="90" align="center">
          <template #default="{ row }">{{ formatScore(row.total) }}</template>
        </el-table-column>
        <el-table-column prop="grade" label="等级" width="84" align="center">
          <template #default="{ row }">
            <el-tag v-if="row.grade" :type="gradeTagType(row.grade)" size="small">{{ row.grade }}</el-tag>
            <span v-else>-</span>
          </template>
        </el-table-column>
        <el-table-column prop="status" label="状态" width="92" align="center">
          <template #default="{ row }">
            <el-tag :type="statusTag(row).type" size="small">{{ statusTag(row).text }}</el-tag>
          </template>
        </el-table-column>
        <template #empty>
          <el-empty description="该班暂无成绩记录，可先点击「模拟生成」" :image-size="80" />
        </template>
      </el-table>
    </el-card>
  </div>
</template>

<style scoped>
.center-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  flex-wrap: wrap;
  margin-bottom: 14px;
}

.class-select {
  width: 320px;
}

.toolbar-actions {
  display: flex;
  align-items: center;
  gap: 0;
}

/* el-tooltip 包裹禁用按钮:disabled 元素不触发事件,需套一层 span 承载 tooltip */
.import-holder {
  display: inline-flex;
  margin-left: 12px;
}

.score-table {
  width: 100%;
}

.score-input {
  width: 110px;
}

.score-input :deep(.el-input__inner) {
  text-align: center;
}

.score-readonly {
  color: var(--el-text-color-regular);
}

/* 已发布行只读置灰(任务口径) */
.score-readonly.is-published {
  color: var(--el-text-color-secondary);
}
</style>
