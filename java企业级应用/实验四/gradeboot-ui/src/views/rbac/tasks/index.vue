<script setup>
import { onUnmounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { RefreshLeft } from '@element-plus/icons-vue'
import CrudTable from '@/components/CrudTable.vue'
import { listTasks, getTask, cancelTask } from '@/api/rbac'

/**
 * RBAC 异步任务页(M3 只读 + M6 轮询增强):M6 Excel 导入等异步任务列表 + 详情抽屉。
 * 状态机 QUEUED→RUNNING→SUCCESS/FAILED,M6 增加人工取消终态 CANCELLED;
 * 进度列 el-progress 细条 + 百分比文字;操作人显示 operatorName(回退 operatorId)。
 * 按钮级权限码:rbac:task(页面访问由菜单级+URL 级控制)。
 *
 * M6 增强(替换原 TODO(M6) 占位):
 *   1) 列表自动刷新——当前页存在 QUEUED/RUNNING 行时每 5s 刷新列表,
 *      无进行中任务即停(与 score/center 导入对话框的 1.5s 单任务轮询互补:
 *      那里盯单个导入任务进度,这里盯全量任务态);手动"刷新"按钮保留;
 *   2) 操作列"取消任务"(QUEUED/RUNNING + v-permission rbac:task,popconfirm 二次确认);
 *   3) 进度列百分比文字(细进度条,与 score/center 进度面板同口径:progress 即百分数)。
 *   4) 列表轮询失败熔断:连续刷新失败 3 次停轮询并提示(与 score/center 单任务轮询对称)。
 * 定时器纪律:setInterval 在轮询启停与 onUnmounted 成对 clearInterval(坑 15 同类)。
 *
 * TODO(M7): 通知中心 SSE 上线后,导入完成等事件可由服务端推送触发刷新,
 * 轮询降级为兜底通道(SSE 断线时启用)。
 */

// ---------- 表格列与搜索项 ----------
const columns = [
  { prop: 'taskNo', label: '任务号', minWidth: 150, showOverflowTooltip: true },
  { prop: 'taskType', label: '类型', width: 110, align: 'center', slot: true },
  { prop: 'status', label: '状态', width: 104, align: 'center', slot: true },
  { prop: 'progress', label: '进度', width: 150, slot: true },
  { prop: 'total', label: '总数', width: 84, align: 'center', slot: true },
  { prop: 'successCount', label: '成功', width: 84, align: 'center', slot: true },
  { prop: 'failedCount', label: '失败', width: 84, align: 'center', slot: true },
  { prop: 'operatorName', label: '操作人', width: 110 },
  { prop: 'createdAt', label: '创建时间', width: 168, align: 'center' }
]
const searches = [
  { key: 'keyword', label: '关键字', placeholder: '任务号 / 类型' },
  {
    key: 'status',
    label: '状态',
    type: 'select',
    options: [
      { value: 'QUEUED', label: '排队中' },
      { value: 'RUNNING', label: '执行中' },
      { value: 'SUCCESS', label: '成功' },
      { value: 'FAILED', label: '失败' },
      { value: 'CANCELLED', label: '已取消' }
    ]
  }
]

const tableRef = ref(null)

/**
 * 列表请求:包一层探测"当前页是否存在进行中任务",据此决定列表轮询启停。
 * CrudTable 每次加载(首屏/查询/重置/分页/refresh)都会经由此处,状态判定不漏。
 */
const runningInPage = ref(false)

const fetchPage = async (params) => {
  let data
  try {
    data = await listTasks(params)
  } catch (e) {
    // 单次失败不中断(瞬时网络抖动/会话刷新);提示由请求层负责,此处只做熔断:
    // 连续失败超上限停轮询并提示(与 score/center 导入轮询对称),异常交还 CrudTable
    // (其 load 内已 catch,保持原列表);下次手动刷新成功即自动复位并重启轮询
    listPollFailCount += 1
    if (listPollFailCount >= LIST_POLL_MAX_FAIL) {
      stopListPolling()
      ElMessage.warning('任务列表刷新失败，请稍后手动刷新重试')
    }
    throw e
  }
  listPollFailCount = 0
  const records = Array.isArray(data?.records) ? data.records : []
  runningInPage.value = records.some((row) => row?.status === 'QUEUED' || row?.status === 'RUNNING')
  syncListPolling()
  return data
}

// ---------- 列表自动轮询(M6:5s,仅当前页有进行中任务时启用) ----------
const LIST_POLL_INTERVAL_MS = 5000
// 连续刷新失败熔断上限(与 score/center 导入对话框的单任务轮询对称):瞬时抖动
// 不中断,连续失败超上限则停轮询并提示,避免后端异常时仍无脑重打列表接口
const LIST_POLL_MAX_FAIL = 3
let listPollTimer = null
let listPollFailCount = 0

const stopListPolling = () => {
  if (listPollTimer) {
    window.clearInterval(listPollTimer)
    listPollTimer = null
  }
  listPollFailCount = 0
}

const syncListPolling = () => {
  if (runningInPage.value) {
    // 幂等:已在轮询则不重复建定时器
    if (!listPollTimer) {
      listPollTimer = window.setInterval(() => tableRef.value?.refresh(), LIST_POLL_INTERVAL_MS)
    }
  } else {
    stopListPolling()
  }
}

// 组件卸载(路由切换等)必须清理:离开页面后不得继续打列表接口(坑 15 同类)
onUnmounted(stopListPolling)

// 任务状态 tag:排队 info / 执行中 primary / 成功 success / 失败 danger / 已取消 warning
const STATUS_TAG = {
  QUEUED: { text: '排队中', type: 'info' },
  RUNNING: { text: '执行中', type: 'primary' },
  SUCCESS: { text: '成功', type: 'success' },
  FAILED: { text: '失败', type: 'danger' },
  CANCELLED: { text: '已取消', type: 'warning' }
}
const statusTag = (row) => STATUS_TAG[row?.status] || { text: row?.status || '-', type: 'info' }

// 任务类型 tag 文案(任务类型集合以 M6 实际为准,未知原样展示)
const TYPE_TEXT = { SCORE_IMPORT: '成绩导入', EXCEL_IMPORT: 'Excel 导入' }
const typeText = (row) => TYPE_TEXT[row?.taskType] || row?.taskType || '-'

const countText = (value) => {
  const num = Number(value)
  return Number.isNaN(num) ? '-' : String(num)
}

/**
 * 进度百分比(与 score/center 导入进度面板同口径):后端口径即百分数
 * (task/TaskService#progress:progress = processed*100/total,收尾 flush 到 100;
 * 协作式取消时冻结在取消点),直接裁剪 0-100 消费;非法值回退状态推断(成功 100,其余 0)。
 */
const progressOf = (row) => {
  const num = Number(row?.progress)
  if (Number.isNaN(num)) return row?.status === 'SUCCESS' ? 100 : 0
  return Math.min(100, Math.max(0, Math.round(num)))
}

// el-progress status 枚举仅 ''/success/exception/warning(EP 2.x 校验值);RUNNING 不传即蓝色活动条
const progressStatus = (row) => {
  if (row?.status === 'FAILED') return 'exception'
  if (row?.status === 'SUCCESS') return 'success'
  if (row?.status === 'CANCELLED') return 'warning'
  return undefined
}

// ---------- 取消任务(M6:QUEUED/RUNNING 可取消,rbac:task) ----------
const canCancel = (row) => row?.status === 'QUEUED' || row?.status === 'RUNNING'

const handleCancelTask = async (row) => {
  const taskNo = row?.taskNo ?? row?.id
  try {
    await cancelTask(taskNo)
    ElMessage.success('任务已取消')
  } catch (e) {
    // 提示由请求层统一处理(如任务已结束 400,后端 message 直出)
  }
  // 刷新列表:取消后状态转 CANCELLED;若已无进行中任务,轮询随之自动停止
  await tableRef.value?.refresh()
}

// ---------- 详情抽屉 ----------
const detailVisible = ref(false)
const detailLoading = ref(false)
const detail = reactive({ row: null, summary: '' })

/** 操作人防御渲染:VO 可能给 operatorName 或仅 operatorId */
const operatorOf = (row) => row?.operatorName || (row?.operatorId != null ? `#${row.operatorId}` : '-')

const openDetail = async (row) => {
  detail.row = row
  detail.summary = row?.resultSummary || row?.result_summary || ''
  detailVisible.value = true
  // 详情以按任务号查询为准(implement.md M6 轮询口径 GET /api/tasks/{no}),失败静默保留行数据
  if (row?.taskNo != null || row?.id != null) {
    detailLoading.value = true
    try {
      const data = await getTask(row.taskNo ?? row.id)
      if (data) {
        detail.row = { ...row, ...data }
        detail.summary = data.resultSummary || data.result_summary || detail.summary
      }
    } catch (e) {
      // 保留列表行数据兜底展示
    } finally {
      detailLoading.value = false
    }
  }
}
</script>

<template>
  <div class="tasks-page">
    <CrudTable
      ref="tableRef"
      :columns="columns"
      :searches="searches"
      :fetch="fetchPage"
      action-width="150"
    >
      <!-- 工具条:手动刷新 + 自动刷新状态提示(有进行中任务时 5s 轮询) -->
      <template #toolbar>
        <el-button :icon="RefreshLeft" @click="tableRef?.refresh()">刷新</el-button>
        <el-tag v-if="runningInPage" type="warning" size="small" effect="plain" class="auto-refresh-tag">
          自动刷新中（5s）
        </el-tag>
      </template>

      <template #col-taskType="{ row }">
        <el-tag size="small" effect="plain">{{ typeText(row) }}</el-tag>
      </template>

      <template #col-status="{ row }">
        <el-tag :type="statusTag(row).type" size="small">{{ statusTag(row).text }}</el-tag>
      </template>

      <template #col-progress="{ row }">
        <el-progress
          :percentage="progressOf(row)"
          :status="progressStatus(row)"
          :stroke-width="8"
          class="task-progress"
        />
      </template>

      <template #col-total="{ row }">{{ countText(row.total) }}</template>
      <template #col-successCount="{ row }">{{ countText(row.successCount) }}</template>
      <template #col-failedCount="{ row }">{{ countText(row.failedCount) }}</template>

      <template #col-operatorName="{ row }">{{ operatorOf(row) }}</template>

      <template #actions="{ row }">
        <el-button link type="primary" @click="openDetail(row)">详情</el-button>
        <!-- 取消任务:仅 QUEUED/RUNNING 显示;无 rbac:task 权限时指令移除按钮 -->
        <el-popconfirm
          v-if="canCancel(row)"
          title="取消后任务将停止处理，确认取消该任务？"
          confirm-button-text="取消任务"
          confirm-button-type="danger"
          @confirm="handleCancelTask(row)"
        >
          <template #reference>
            <el-button v-permission="'rbac:task'" link type="danger">取消任务</el-button>
          </template>
        </el-popconfirm>
      </template>
    </CrudTable>

    <!-- 详情抽屉:全字段描述 + result_summary(含失败明细前 5 条) -->
    <el-drawer v-model="detailVisible" title="任务详情" size="480px">
      <div v-loading="detailLoading">
        <el-descriptions v-if="detail.row" :column="1" border size="small">
          <el-descriptions-item label="任务号">{{ detail.row.taskNo || '-' }}</el-descriptions-item>
          <el-descriptions-item label="类型">{{ typeText(detail.row) }}</el-descriptions-item>
          <el-descriptions-item label="状态">
            <el-tag :type="statusTag(detail.row).type" size="small">{{ statusTag(detail.row).text }}</el-tag>
          </el-descriptions-item>
          <el-descriptions-item label="进度">{{ progressOf(detail.row) }}%</el-descriptions-item>
          <el-descriptions-item label="总数">{{ countText(detail.row.total) }}</el-descriptions-item>
          <el-descriptions-item label="成功">{{ countText(detail.row.successCount) }}</el-descriptions-item>
          <el-descriptions-item label="失败">{{ countText(detail.row.failedCount) }}</el-descriptions-item>
          <el-descriptions-item label="操作人">{{ operatorOf(detail.row) }}</el-descriptions-item>
          <el-descriptions-item label="创建时间">{{ detail.row.createdAt || '-' }}</el-descriptions-item>
          <el-descriptions-item label="完成时间">{{ detail.row.finishedAt || '-' }}</el-descriptions-item>
          <el-descriptions-item label="结果摘要">
            <span v-if="detail.summary" class="summary-text">{{ detail.summary }}</span>
            <span v-else>-</span>
          </el-descriptions-item>
        </el-descriptions>
      </div>
    </el-drawer>
  </div>
</template>

<style scoped>
.task-progress {
  width: 110px;
}

.auto-refresh-tag {
  margin-left: 10px;
}

.summary-text {
  white-space: pre-wrap;
  word-break: break-all;
  color: var(--el-text-color-regular);
}
</style>
