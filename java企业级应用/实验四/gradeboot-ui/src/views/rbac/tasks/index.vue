<script setup>
import { reactive, ref } from 'vue'
import CrudTable from '@/components/CrudTable.vue'
import { listTasks, getTask } from '@/api/rbac'

/**
 * RBAC 异步任务页(M3,只读):M6 Excel 导入等异步任务列表 + 详情抽屉。
 * 状态机 QUEUED→RUNNING→SUCCESS/FAILED;进度 el-progress;
 * 操作人显示 operatorName(VO 未定字段时回退 operatorId)。
 * 按钮级权限码:rbac:task(plan §5.1,页面访问由菜单级+URL 级控制)。
 *
 * TODO(M6): 进行中任务(RUNNING/QUEUED)接入 1.5s 轮询——
 *   定时器对可见页的进行中任务逐个调 getTask(taskNo) 更新行,
 *   终态(SUCCESS/FAILED)停轮询并 refresh;组件卸载 clearInterval 防泄漏。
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
      { value: 'FAILED', label: '失败' }
    ]
  }
]

const tableRef = ref(null)
const fetchPage = (params) => listTasks(params)

// 任务状态 tag:排队 info / 执行中 primary / 成功 success / 失败 danger
const STATUS_TAG = {
  QUEUED: { text: '排队中', type: 'info' },
  RUNNING: { text: '执行中', type: 'primary' },
  SUCCESS: { text: '成功', type: 'success' },
  FAILED: { text: '失败', type: 'danger' }
}
const statusTag = (row) => STATUS_TAG[row?.status] || { text: row?.status || '-', type: 'info' }

// 任务类型 tag 文案(任务类型集合以 M6 实际为准,未知原样展示)
const TYPE_TEXT = { SCORE_IMPORT: '成绩导入', EXCEL_IMPORT: 'Excel 导入' }
const typeText = (row) => TYPE_TEXT[row?.taskType] || row?.taskType || '-'

const countText = (value) => {
  const num = Number(value)
  return Number.isNaN(num) ? '-' : String(num)
}

// 进度条百分比防御:0-100 裁剪,非法值回退状态推断(失败 100,未知 0)
const progressOf = (row) => {
  const num = Number(row?.progress)
  if (Number.isNaN(num)) return row?.status === 'SUCCESS' ? 100 : 0
  return Math.min(100, Math.max(0, num))
}
const progressStatus = (row) => {
  if (row?.status === 'FAILED') return 'exception'
  if (row?.status === 'SUCCESS') return 'success'
  return undefined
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
      action-width="90"
    >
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
          :stroke-width="10"
          class="task-progress"
        />
      </template>

      <template #col-total="{ row }">{{ countText(row.total) }}</template>
      <template #col-successCount="{ row }">{{ countText(row.successCount) }}</template>
      <template #col-failedCount="{ row }">{{ countText(row.failedCount) }}</template>

      <template #col-operatorName="{ row }">{{ operatorOf(row) }}</template>

      <template #actions="{ row }">
        <el-button link type="primary" @click="openDetail(row)">详情</el-button>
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

.summary-text {
  white-space: pre-wrap;
  word-break: break-all;
  color: var(--el-text-color-regular);
}
</style>
