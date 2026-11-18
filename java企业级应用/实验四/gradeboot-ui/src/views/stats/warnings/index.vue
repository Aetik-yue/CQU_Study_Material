<script setup>
import { ref } from 'vue'
import { ElMessage } from 'element-plus'
import CrudTable from '@/components/CrudTable.vue'
import { listWarnings, handleWarning as handleWarningApi } from '@/api/warn'
import { formatDateTime } from '@/utils/datetime'
import { typeTag, levelTag, statusTag } from '@/utils/tags'

/**
 * 学业预警中心(M7,implement.md M7.1,warn:view):
 * 成绩发布触发 WarningEvaluator 生成的预警快照列表 + 状态流转处理。
 * - 筛选:级别(HIGH/MID/LOW)/类型(COURSE_FAIL/GPA_LOW)/状态(NEW/READ/RESOLVED);
 * - 数据范围由后端按 LoginUser 裁剪(TEACHER 任教班 / ADMIN 全部),
 *   前端不做二次裁剪;学生账号 MENU 无 /stats/warnings,路由级不可达
 *   (学生本人预警走 Dashboard「我的学业预警」区,GET /api/my/warnings);
 * - 处理:NEW→READ(标记已读)→RESOLVED(标记已处理),PUT /api/warnings/{id}/handle,
 *   按钮级权限 warn:handle(v-permission 移除 DOM,比隐藏彻底);
 * - 写成功后刷新当前页:状态是筛选维度,行内流转会影响当前筛选结果集。
 */

// ---------- 表格列与搜索项 ----------
const columns = [
  { prop: 'studentName', label: '学生', minWidth: 100 },
  { prop: 'sno', label: '学号', width: 130 },
  // className 是教学班名(biz_class.name,COURSE_FAIL 的教学班维度);
  // GPA_LOW 的 class_id 为 NULL(行政班粒度不对应教学班),该列显示 '-'
  { prop: 'className', label: '教学班', width: 110, align: 'center' },
  { prop: 'courseName', label: '课程', minWidth: 130, showOverflowTooltip: true, slot: true },
  { prop: 'warningType', label: '类型', width: 110, align: 'center', slot: true },
  { prop: 'level', label: '级别', width: 90, align: 'center', slot: true },
  { prop: 'content', label: '内容', minWidth: 220, showOverflowTooltip: true },
  { prop: 'status', label: '状态', width: 96, align: 'center', slot: true },
  { prop: 'createdAt', label: '创建时间', width: 150, align: 'center', slot: true }
]

const searches = [
  {
    key: 'level',
    label: '级别',
    type: 'select',
    width: '140px',
    options: [
      { value: 'HIGH', label: '高(HIGH)' },
      { value: 'MID', label: '中(MID)' },
      { value: 'LOW', label: '低(LOW)' }
    ]
  },
  {
    key: 'type',
    label: '类型',
    type: 'select',
    width: '180px',
    options: [
      { value: 'COURSE_FAIL', label: '单科不及格' },
      { value: 'GPA_LOW', label: '绩点过低' }
    ]
  },
  {
    key: 'status',
    label: '状态',
    type: 'select',
    width: '140px',
    options: [
      { value: 'NEW', label: '未处理' },
      { value: 'READ', label: '已读' },
      { value: 'RESOLVED', label: '已解决' }
    ]
  }
]

const tableRef = ref(null)
const fetchPage = (params) => listWarnings(params)

/** 未选筛选值剥离:el-select clearable 清空后为 '',不发空串给后端(按需过滤语义) */
const transformQuery = (params) => {
  const { level, type, status, ...rest } = params
  if (level) rest.level = level
  if (type) rest.type = type
  if (status) rest.status = status
  return rest
}

// ---------- 枚举呈现(收敛 utils/tags.js:与 Dashboard 学生简列共用单一事实源) ----------
// 类型:COURSE_FAIL 单科不及格(红)/ GPA_LOW 绩点过低(橙)
// 级别:HIGH 红 / MID 黄 / LOW 灰(M7 契约钉死色系)
// 状态:NEW 未处理(红,待办)/ READ 已读(蓝)/ RESOLVED 已解决(绿)
// typeTag/levelTag/statusTag 由 utils/tags.js 提供,本页不再本地定义

// ---------- 处理动作(NEW→READ→RESOLVED) ----------
const handlingId = ref(null)

/**
 * 流转预警状态:按钮按当前状态分级展示(NEW 才可"标记已读";非 RESOLVED 才可
 * "标记已处理");成功后刷新当前页保持筛选口径一致。
 */
const handleWarning = async (row, status) => {
  handlingId.value = row.id
  try {
    await handleWarningApi(row.id, status)
    ElMessage.success(status === 'READ' ? '已标记为已读' : '已标记为已处理')
  } catch (e) {
    // 失败(预警不存在/越权 403 等)由请求层统一展示后端 message
  } finally {
    handlingId.value = null
    tableRef.value?.refresh()
  }
}
</script>

<template>
  <div class="warnings-page">
    <CrudTable
      ref="tableRef"
      :columns="columns"
      :searches="searches"
      :fetch="fetchPage"
      :transform-query="transformQuery"
      action-width="200"
    >
      <template #col-courseName="{ row }">
        {{ row.courseName || '-' }}
      </template>

      <template #col-warningType="{ row }">
        <el-tag :type="typeTag(row).type" size="small">{{ typeTag(row).text }}</el-tag>
      </template>

      <template #col-level="{ row }">
        <el-tag :type="levelTag(row).type" size="small">{{ levelTag(row).text }}</el-tag>
      </template>

      <template #col-status="{ row }">
        <el-tag :type="statusTag(row).type" size="small">{{ statusTag(row).text }}</el-tag>
      </template>

      <template #col-createdAt="{ row }">
        {{ formatDateTime(row.createdAt) }}
      </template>

      <template #actions="{ row }">
        <!-- NEW→READ:仅未处理行可标记已读 -->
        <el-button
          v-if="row.status === 'NEW'"
          v-permission="'warn:handle'"
          link
          type="primary"
          :loading="handlingId === row.id"
          @click="handleWarning(row, 'READ')"
        >
          标记已读
        </el-button>
        <!-- NEW/READ→RESOLVED:已解决行不再展示 -->
        <el-button
          v-if="row.status !== 'RESOLVED'"
          v-permission="'warn:handle'"
          link
          type="success"
          :loading="handlingId === row.id"
          @click="handleWarning(row, 'RESOLVED')"
        >
          标记已处理
        </el-button>
        <span v-if="row.status === 'RESOLVED'" class="done-text">已完结</span>
      </template>
    </CrudTable>
  </div>
</template>

<style scoped>
.done-text {
  font-size: 13px;
  color: var(--el-text-color-secondary);
}
</style>
