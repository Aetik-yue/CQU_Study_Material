<script setup>
import { computed, onMounted, onUnmounted, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import { Document } from '@element-plus/icons-vue'
import confetti from 'canvas-confetti'
import { usePermissionStore } from '@/stores/permission'
import { listClasses } from '@/api/biz'
import {
  listClassScores,
  updateScoreItem,
  generateScores,
  publishScores,
  exportScores,
  downloadTemplate,
  importScores
} from '@/api/score'
import { getTask, cancelTask } from '@/api/rbac'
import { diagnoseClass } from '@/api/ai'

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
 * score:import(导入,M6:el-upload 手动上传 + 异步任务进度面板,见文件末尾)。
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

/**
 * classes 页"查看"跳转携带 ?classId= 预选;不在任教班列表内的非法 ID 忽略。
 *
 * 截图实测缺陷 5 修复:URL ?classId=6 时下拉显示裸 "6"。根因是类型口径不一致——
 * el-option 的 value 取 item.id,后端 Long→String 全局序列化(坑 25)使其为字符串 "6",
 * 而原实现把 Number(queryId) 直接赋给 v-model:number 6 与字符串 "6" 不匹配,
 * el-select 找不到对应 option 只能回显模型原值(裸 id)。
 * 现统一转 String(与默认选中 classOptions[0].id 的口径一致),选中项正确显示班名。
 */
const applyQueryClassId = () => {
  const queryId = Number(route.query.classId)
  if (queryId && classOptions.value.some((item) => Number(item.id) === queryId)) {
    classId.value = String(queryId)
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
    // 发布成功彩带(M10):幂等短路(无变更)不撒;reduced-motion 时不撒
    const isNoChange = Boolean(res?.message && res.message.includes('无变更'))
    if (!isNoChange && !window.matchMedia('(prefers-reduced-motion: reduce)').matches) {
      confetti({
        particleCount: 90,
        spread: 72,
        origin: { y: 0.68 },
        colors: ['#16233C', '#A98B2F', '#A2352C', '#4C8C6C']
      })
    }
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

// ---------- M6 Excel 模板导入(对话框:上传态 → 进度面板态) ----------
// 契约(与 M6 后端工程师钉死):
//   GET  /api/scores/template        score:import → xlsx blob(坑 12:filename*=UTF-8'')
//   POST /api/scores/import          score:import → multipart(file+classId) → {taskNo,totalRows}
//   GET  /api/tasks/{taskNo}         rbac:task    → 任务详情(进度轮询源,1.5s)
//   POST /api/tasks/{taskNo}/cancel  rbac:task    → 取消(QUEUED/RUNNING)
// 任务查询/取消封装在 api/rbac.js(/api/tasks 归属 rbac 模块,见 api/score.js 文件头备注)。
//
// TODO(M7): 后端已完成导入即发布 TaskCompletedEvent(task/TaskService.publishCompletion),
// 通知中心 SSE 上线后,进度面板可改由服务端推送接收终态结论,轮询降级为兜底通道。

/** 轮询间隔(ms)与终态集合:终态一到立即 clearInterval(定时器必须成对清理,坑 15 同类) */
const TASK_POLL_INTERVAL_MS = 1500
const TASK_TERMINAL_STATUS = ['SUCCESS', 'FAILED', 'CANCELLED']
/** 连续轮询失败熔断上限:超过则停轮询并提示,避免网络故障时定时器空转 */
const TASK_POLL_MAX_FAIL = 3

const importVisible = ref(false)
/** 对话框内两态:select=上传态 / progress=进度面板态 */
const importStage = ref('select')
const selectedFile = ref(null)
const importing = ref(false)
const cancelling = ref(false)
const templateLoading = ref(false)
const uploadRef = ref(null)
const taskNo = ref(null)
const task = ref({})
let taskPollTimer = null
let taskPollFailCount = 0

const isTaskTerminal = (status) => TASK_TERMINAL_STATUS.includes(status)
const isTaskRunning = (status) => status === 'QUEUED' || status === 'RUNNING'

/**
 * 任务状态呈现映射。注意 el-progress 的 status 枚举只有
 * ''/success/exception/warning(EP 2.x 校验值),不存在 'active'——
 * RUNNING 传 '' 即默认蓝色活动条,与任务口径一致。
 */
const TASK_STATUS_MAP = {
  QUEUED: { text: '排队中', tag: 'info', progress: '' },
  RUNNING: { text: '执行中', tag: 'primary', progress: '' },
  SUCCESS: { text: '成功', tag: 'success', progress: 'success' },
  FAILED: { text: '失败', tag: 'danger', progress: 'exception' },
  CANCELLED: { text: '已取消', tag: 'warning', progress: 'warning' }
}
const taskStatusMeta = (status) =>
  TASK_STATUS_MAP[status] || { text: status || '-', tag: 'info', progress: '' }

/**
 * 进度百分比:后端口径即百分数(task/TaskService#progress:
 * progress = processed*100/total,收尾 flush 到 100;协作式取消时冻结在取消点),
 * 前端直接裁剪 0-100 消费,不做二次折算。防御:SUCCESS 终态兜底 100
 * (极端时序下 progress 可能未随终态落库),非法值按 0 处理。
 */
const taskPercent = (row) => {
  if (row?.status === 'SUCCESS') return 100
  const num = Number(row?.progress)
  if (!Number.isFinite(num)) return 0
  return Math.min(100, Math.max(0, Math.round(num)))
}

/** 任务统计数字防御渲染:null/非法值显示 0(导入首帧后端可能未回填计数) */
const taskCount = (value) => {
  const num = Number(value)
  return Number.isFinite(num) ? num : 0
}

/** 文件大小人类可读(B/KB/MB),用于已选文件提示 */
const formatFileSize = (bytes) => {
  const size = Number(bytes)
  if (!Number.isFinite(size) || size <= 0) return '0 B'
  if (size < 1024) return `${size} B`
  if (size < 1024 * 1024) return `${(size / 1024).toFixed(1)} KB`
  return `${(size / 1024 / 1024).toFixed(2)} MB`
}

/**
 * 接管 el-upload 给出的文件:单选口径只保留最新一个。
 * el-upload 内部文件列表已隐藏(:show-file-list=false),展示与状态由本组件自管,
 * 避免 limit 替换时内部列表与自管状态不同步。
 */
const adoptFile = (file) => {
  // change 事件给的是 UploadFile(带 .raw),exceed 事件给的是裸 File,两者都兼容
  const raw = file?.raw || file
  if (!raw) {
    selectedFile.value = null
    return
  }
  if (!/\.xlsx$/i.test(raw.name || '')) {
    ElMessage.warning('仅支持 .xlsx 文件，请先下载模板填写后上传')
    selectedFile.value = null
    uploadRef.value?.clearFiles()
    return
  }
  selectedFile.value = raw
}

const handleUploadChange = (file) => adoptFile(file)

/** limit=1 再次选择:EP 走 exceed 且不自动入列,手动接管新文件实现"替换" */
const handleUploadExceed = (files) => adoptFile(Array.isArray(files) ? files[0] : files)

const clearSelectedFile = () => {
  selectedFile.value = null
  uploadRef.value?.clearFiles()
}

const openImportDialog = () => {
  if (!classId.value) return // 无班次时按钮已禁用,双保险
  resetImportState()
  importVisible.value = true
}

/** 复位上传态与进度态(打开对话框前 / 关闭动画结束后共用) */
const resetImportState = () => {
  importStage.value = 'select'
  clearSelectedFile()
  taskNo.value = null
  task.value = {}
  importing.value = false
  cancelling.value = false
  taskPollFailCount = 0
}

/**
 * 对话框关闭(含 ESC/遮罩点击/@closed 动画结束):必须停轮询并复位,
 * 否则定时器会跨对话框存活持续打接口(坑 15 同类:setInterval 全清理)。
 */
const handleImportClosed = () => {
  stopTaskPolling()
  // 任务仍在后台执行时给出指引(终态或未开始则不必打扰)
  if (taskNo.value && isTaskRunning(task.value?.status)) {
    ElMessage.info('导入任务仍在后台执行，可在任务管理页查看进度')
  }
  resetImportState()
}

const stopTaskPolling = () => {
  if (taskPollTimer) {
    window.clearInterval(taskPollTimer)
    taskPollTimer = null
  }
  taskPollFailCount = 0
}

/** 单次轮询:拉任务详情 → 终态停轮询;连续失败超上限熔断停并提示 */
const refreshTaskOnce = async () => {
  if (!taskNo.value) return
  try {
    const data = await getTask(taskNo.value)
    taskPollFailCount = 0
    if (data) task.value = data
    if (isTaskTerminal(task.value?.status)) stopTaskPolling()
  } catch (e) {
    // 单次失败不中断(瞬时网络抖动);提示由请求层负责,此处只做熔断
    taskPollFailCount += 1
    if (taskPollFailCount >= TASK_POLL_MAX_FAIL) {
      stopTaskPolling()
      ElMessage.warning('任务进度刷新失败，请关闭后前往任务管理页查看')
    }
  }
}

const startTaskPolling = () => {
  stopTaskPolling()
  refreshTaskOnce() // 立即拉一次真实状态,不必等一个间隔
  taskPollTimer = window.setInterval(refreshTaskOnce, TASK_POLL_INTERVAL_MS)
}

// 组件卸载(路由切换等):定时器必须清理,防止离开页面后仍在轮询
onUnmounted(stopTaskPolling)

const handleDownloadTemplate = async () => {
  templateLoading.value = true
  try {
    const filename = await downloadTemplate()
    ElMessage.success(`模板已下载：${filename}`)
  } catch (e) {
    // 失败提示由请求层统一处理
  } finally {
    templateLoading.value = false
  }
}

const handleStartImport = async () => {
  if (!classId.value) {
    ElMessage.warning('请先选择教学班')
    return
  }
  if (!selectedFile.value) {
    ElMessage.warning('请先选择 .xlsx 文件')
    return
  }
  importing.value = true
  try {
    // FormData 交给 axios 自动设置 multipart boundary(importScores 内不手设 Content-Type)
    const data = await importScores(classId.value, selectedFile.value)
    // 请求在途期间用户可能已关闭对话框(ESC/遮罩):状态已复位,不再切入进度态起轮询,
    // 仅提示任务已在后台创建(任务页可见)
    if (!importVisible.value) {
      ElMessage.info('导入任务已创建，可在任务管理页查看进度')
      return
    }
    taskNo.value = data?.taskNo ?? null
    // 首帧用接口返回的 taskNo/totalRows 兜底渲染,真实状态由随后的首次轮询覆盖
    task.value = {
      taskNo: taskNo.value,
      total: data?.totalRows,
      progress: 0,
      successCount: 0,
      failedCount: 0,
      status: 'QUEUED'
    }
    importStage.value = 'progress'
    startTaskPolling()
  } catch (e) {
    // 4xx(非 xlsx/班级无学生等):请求层已统一展示后端 message,不重复弹;
    // 5xx/网络异常:补一条可操作提示(重试)
    const code = Number(e?.code)
    if (code >= 500 || code === -1) {
      ElMessage.error('导入任务创建失败，请稍后重试')
    }
  } finally {
    importing.value = false
  }
}

const handleCancelTask = async () => {
  if (!taskNo.value) return
  cancelling.value = true
  try {
    await cancelTask(taskNo.value)
    ElMessage.success('任务已取消')
  } catch (e) {
    // 提示由请求层统一处理(如任务已结束 400,message 直出)
  } finally {
    cancelling.value = false
  }
  // 取消后同步一次真实状态:CANCELLED 为终态,轮询随之停止;
  // 若取消失败(任务已自行结束),本次同步也会把终态带回来
  await refreshTaskOnce()
}

/** 完成:关闭对话框并刷新成绩表(导入 upsert 的是草稿行,可能改变 published/draft 分布) */
const finishImport = () => {
  stopTaskPolling()
  importVisible.value = false
  loadScores()
}

// ---------- AI 教学班学情诊断与评语生成抽屉 ----------
const aiClassVisible = ref(false)
const aiClassLoading = ref(false)
const aiClassReport = ref(null)

const openClassAiDiagnosis = async () => {
  if (!classId.value) return
  aiClassVisible.value = true
  aiClassLoading.value = true
  try {
    aiClassReport.value = await diagnoseClass(classId.value)
  } catch (e) {
    aiClassReport.value = null
  } finally {
    aiClassLoading.value = false
  }
}

const riskTagColor = (tag) => {
  if (tag === 'HIGH_RISK') return 'danger'
  if (tag === 'BORDERLINE') return 'warning'
  if (tag === 'EXCELLENT') return 'success'
  return 'info'
}

const copyAllComments = async () => {
  const list = aiClassReport.value?.studentComments || []
  if (!list.length) return
  const text = list.map((i) => `${i.sno} ${i.studentName}（${i.total}分）：${i.aiComment}`).join('\n')
  try {
    await navigator.clipboard.writeText(text)
    ElMessage.success('已复制全班 AI 个性化评语')
  } catch {
    ElMessage.info('请手动选中评语内容复制')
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

          <!-- 导入 Excel(score:import):M6 模板导入,对话框内上传 + 异步任务进度面板 -->
          <el-button
            v-permission="'score:import'"
            class="import-btn"
            type="primary"
            plain
            :disabled="!classId"
            @click="openImportDialog"
          >
            导入 Excel
          </el-button>

          <el-button
            v-permission="'stats:view'"
            class="import-btn"
            type="success"
            plain
            :disabled="!classId"
            @click="openClassAiDiagnosis"
          >
            AI 学情诊断与评语
          </el-button>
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

    <!-- M6 导入对话框:上传态(模板提示 + 拖拽单选 .xlsx)与进度面板态(1.5s 轮询)同屏切换 -->
    <el-dialog
      v-model="importVisible"
      title="导入 Excel 成绩"
      width="560px"
      @closed="handleImportClosed"
    >
      <!-- 上传态:格式提示 + 下载模板 + 拖拽选文件 + 手动开始导入 -->
      <template v-if="importStage === 'select'">
        <el-alert type="info" :closable="false" show-icon class="import-tip">
          <template #title>
            <span>请先下载模板按格式填写（学号|平时|期中|实验|期末）</span>
            <el-button
              link
              type="primary"
              size="small"
              :loading="templateLoading"
              @click="handleDownloadTemplate"
            >
              下载模板
            </el-button>
          </template>
        </el-alert>

        <!-- drag 单文件:auto-upload=false 手动触发;limit=1 重复选择走 exceed 替换 -->
        <el-upload
          ref="uploadRef"
          drag
          class="import-uploader"
          accept=".xlsx"
          :limit="1"
          :auto-upload="false"
          :show-file-list="false"
          @change="handleUploadChange"
          @exceed="handleUploadExceed"
        >
          <div class="uploader-inner">
            <el-icon class="uploader-icon"><Document /></el-icon>
            <div class="uploader-text">将 .xlsx 文件拖到此处，或 <em>点击选择</em></div>
          </div>
        </el-upload>

        <!-- 已选文件:文件名 + 大小(可移除重选) -->
        <div v-if="selectedFile" class="selected-file">
          <el-icon class="selected-icon"><Document /></el-icon>
          <span class="selected-name" :title="selectedFile.name">{{ selectedFile.name }}</span>
          <span class="selected-size">（{{ formatFileSize(selectedFile.size) }}）</span>
          <el-button link type="danger" size="small" @click="clearSelectedFile">移除</el-button>
        </div>
      </template>

      <!-- 进度面板态:进度条 + 状态 + 成功/失败/总数 + 结果摘要 + 取消/完成 -->
      <div v-else class="progress-panel">
        <el-progress
          :percentage="taskPercent(task)"
          :status="taskStatusMeta(task.status).progress"
          :stroke-width="16"
        />
        <div class="progress-meta">
          <el-tag :type="taskStatusMeta(task.status).tag" size="small">
            {{ taskStatusMeta(task.status).text }}
          </el-tag>
          <span class="task-no">任务号：{{ task.taskNo || '-' }}</span>
        </div>
        <div class="progress-counts">
          <span>成功 <b>{{ taskCount(task.successCount) }}</b></span>
          <span>失败 <b>{{ taskCount(task.failedCount) }}</b></span>
          <span>总数 <b>{{ taskCount(task.total) }}</b></span>
        </div>
        <el-alert
          v-if="task.resultSummary"
          :type="task.status === 'FAILED' ? 'warning' : 'info'"
          :closable="false"
          show-icon
          class="summary-alert"
        >
          <span class="summary-text">{{ task.resultSummary }}</span>
        </el-alert>
      </div>

      <template #footer>
        <template v-if="importStage === 'select'">
          <el-button @click="importVisible = false">取消</el-button>
          <el-button type="primary" :loading="importing" :disabled="!selectedFile" @click="handleStartImport">
            开始导入
          </el-button>
        </template>
        <template v-else>
          <!-- 取消任务:仅 QUEUED/RUNNING 可取消,popconfirm 二次确认 -->
          <el-popconfirm
            v-if="isTaskRunning(task.status)"
            title="取消后任务将停止处理，确认取消该导入任务？"
            confirm-button-text="取消任务"
            confirm-button-type="danger"
            @confirm="handleCancelTask"
          >
            <template #reference>
              <el-button :loading="cancelling">取消任务</el-button>
            </template>
          </el-popconfirm>
          <!-- 完成:终态(SUCCESS/FAILED/CANCELLED)关闭对话框并刷新成绩表 -->
          <el-button v-if="isTaskTerminal(task.status)" type="primary" @click="finishImport">
            完成
          </el-button>
        </template>
      </template>
    </el-dialog>

    <!-- AI 教学班学情诊断与评语抽屉 -->
    <el-drawer v-model="aiClassVisible" title="AI 教学班学情诊断与教师评语生成" size="640px">
      <div v-loading="aiClassLoading" class="ai-class-drawer">
        <template v-if="aiClassReport">
          <div class="ai-class-head">
            <el-tag size="small" effect="plain">{{ aiClassReport.engineMode }}</el-tag>
            <el-button size="small" type="primary" plain @click="copyAllComments">一键复制全班评语</el-button>
          </div>
          <el-descriptions :column="3" border size="small">
            <el-descriptions-item label="样本人数">{{ aiClassReport.sampleCount }}</el-descriptions-item>
            <el-descriptions-item label="班级均分">{{ aiClassReport.meanScore }}</el-descriptions-item>
            <el-descriptions-item label="中位数">{{ aiClassReport.medianScore }}</el-descriptions-item>
            <el-descriptions-item label="标准差">{{ aiClassReport.stdDev }}</el-descriptions-item>
            <el-descriptions-item label="及格率">{{ aiClassReport.passRate }}%</el-descriptions-item>
            <el-descriptions-item label="优秀率">{{ aiClassReport.excellentRate }}%</el-descriptions-item>
          </el-descriptions>
          <el-alert :title="aiClassReport.classDiagnosisSummary" type="info" show-icon :closable="false" />
          <div class="ai-class-recs" v-if="aiClassReport.teachingRecommendations?.length">
            <div class="ai-rec-title">教学反思与大纲改进建议：</div>
            <ul>
              <li v-for="(r, idx) in aiClassReport.teachingRecommendations" :key="idx">{{ r }}</li>
            </ul>
          </div>
          <el-table :data="aiClassReport.studentComments || []" stripe border size="small" max-height="420">
            <el-table-column prop="sno" label="学号" width="108" />
            <el-table-column prop="studentName" label="姓名" width="76" />
            <el-table-column prop="total" label="总分" width="64" align="center" />
            <el-table-column label="标签" width="96" align="center">
              <template #default="{ row }">
                <el-tag :type="riskTagColor(row.riskTag)" size="small">{{ row.riskTag }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="aiComment" label="AI 教师评语建议" min-width="220" />
          </el-table>
        </template>
      </div>
    </el-drawer>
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

/* 导入按钮与左侧工具按钮保持同一左侧间距(M6 前由 el-tooltip 包裹层承担) */
.import-btn {
  margin-left: 12px;
}

/* ---------- M6 导入对话框 ---------- */
.import-tip :deep(.el-alert__title) {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.import-uploader {
  width: 100%;
  margin-top: 14px;
}

.uploader-inner {
  padding: 12px 0;
}

.uploader-icon {
  font-size: 42px;
  color: var(--el-color-primary);
}

.uploader-text {
  margin-top: 8px;
  font-size: 14px;
  color: var(--el-text-color-regular);
}

.selected-file {
  display: flex;
  align-items: center;
  gap: 6px;
  margin-top: 12px;
  padding: 8px 12px;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 4px;
  background: var(--el-fill-color-light);
}

.selected-icon {
  color: var(--el-color-primary);
}

.selected-name {
  flex: 1;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.selected-size {
  color: var(--el-text-color-secondary);
  font-size: 13px;
}

.progress-panel {
  padding: 4px 0;
}

.progress-meta {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-top: 14px;
}

.task-no {
  font-size: 13px;
  color: var(--el-text-color-secondary);
}

.progress-counts {
  display: flex;
  gap: 24px;
  margin-top: 10px;
  font-size: 14px;
  color: var(--el-text-color-regular);
}

.summary-alert {
  margin-top: 14px;
}

.summary-text {
  white-space: pre-wrap;
  word-break: break-all;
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

.ai-class-drawer {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.ai-class-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.ai-rec-title {
  font-weight: 600;
  font-size: 13.5px;
  margin-bottom: 4px;
}

.ai-class-recs ul {
  margin: 0;
  padding-left: 18px;
  font-size: 13px;
  line-height: 1.6;
}
</style>
