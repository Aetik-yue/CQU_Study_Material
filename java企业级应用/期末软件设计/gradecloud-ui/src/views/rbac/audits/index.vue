<script setup>
import { ref } from 'vue'
import CrudTable from '@/components/CrudTable.vue'
import { listAudits } from '@/api/rbac'

/**
 * RBAC 审计日志页(M3,只读):多条件筛选(用户名/模块/结果/日期范围)+
 * 今天/昨天/近7天快捷预设(点击后回到第 1 页查询)。
 * 查询走 CrudTable 统一骨架;无写操作按钮,故页面不含 v-permission
 * (页面访问本身由菜单级 MENU + URL 级 rbac:audit 控制,plan §5.1)。
 * 契约(评审整改 A3,前端对齐后端 AuditPageQuery):
 * - daterange 拆为 from/to(YYYY-MM-DD,后端解析含当天);
 * - 快捷按钮发 preset=today/yesterday/week(week=近 7 天,后端语义,
 *   preset 优先于 from/to——不在前端本地拼日期/算周一);
 * - 用户名筛选传 username(后端 AuditQueryDTO.username 字段,无 keyword 消费)。
 */

// ---------- 表格列与搜索项 ----------
const columns = [
  { prop: 'createdAt', label: '时间', width: 168, align: 'center' },
  { prop: 'username', label: '用户名', minWidth: 110 },
  { prop: 'module', label: '模块', width: 110 },
  { prop: 'operation', label: '操作', minWidth: 130, showOverflowTooltip: true },
  { prop: 'target', label: '对象', minWidth: 110, showOverflowTooltip: true },
  { prop: 'result', label: '结果', width: 84, align: 'center', slot: true },
  { prop: 'ip', label: 'IP', width: 130 },
  { prop: 'durationMs', label: '耗时(ms)', width: 100, align: 'center', slot: true },
  { prop: 'errorMsg', label: '错误摘要', minWidth: 180, showOverflowTooltip: true }
]
const searches = [
  { key: 'username', label: '用户名', placeholder: '如 admin' },
  { key: 'module', label: '模块', placeholder: '如 student / score' },
  {
    key: 'result',
    label: '结果',
    type: 'select',
    options: [
      { value: 1, label: '成功' },
      { value: 0, label: '失败' }
    ]
  },
  { key: 'range', label: '日期范围', type: 'daterange' }
]

const tableRef = ref(null)
const fetchPage = (params) => listAudits(params)

/** 请求前变换:daterange 拆为 from/to;日期范围与快捷预设互斥(手动选日期优先) */
const transformQuery = (params) => {
  const { range, preset, ...rest } = params
  if (Array.isArray(range) && range.length === 2 && range[0] && range[1]) {
    // 手动设置了日期范围:优先发 from/to,不发 preset(后端 preset 优先,须避免覆盖)
    rest.from = range[0]
    rest.to = range[1]
    quickActive.value = ''
    // 同步清掉 CrudTable query 里的旧预设(M34 收尾清理):否则之后清空日期,
    // else 分支会把残留的旧 preset 再次发出,已取消的预设"复活"
    if (tableRef.value?.query) delete tableRef.value.query.preset
  } else if (preset) {
    rest.preset = preset
  }
  return rest
}

// 审计结果 tag:result TINYINT 1 成功 success / 0 失败 danger
const RESULT_TAG = { 1: { text: '成功', type: 'success' }, 0: { text: '失败', type: 'danger' } }
const resultTag = (row) => RESULT_TAG[Number(row?.result)] || { text: String(row?.result ?? '-'), type: 'info' }

const durationText = (row) => {
  const num = Number(row?.durationMs)
  return Number.isNaN(num) ? '-' : String(num)
}

// ---------- 日期快捷预设:今天/昨天/近7天(发 preset 参数,后端语义) ----------
const quickActive = ref('')
const QUICK_OPTIONS = [
  { key: 'today', label: '今天' },
  { key: 'yesterday', label: '昨天' },
  { key: 'week', label: '近7天' }
]

const applyQuick = (key) => {
  if (tableRef.value?.query) tableRef.value.query.range = []
  if (quickActive.value === key) {
    // 再次点击同一预设取消其筛选
    quickActive.value = ''
    delete tableRef.value?.query?.preset
  } else {
    quickActive.value = key
    if (tableRef.value?.query) tableRef.value.query.preset = key
  }
  tableRef.value?.search()
}
</script>

<template>
  <div class="audits-page">
    <CrudTable
      ref="tableRef"
      :columns="columns"
      :searches="searches"
      :fetch="fetchPage"
      :transform-query="transformQuery"
    >
      <!-- 日期快捷预设按钮组(搜索栏附加项):点击回第 1 页查询 -->
      <template #search-append>
        <el-form-item label="快捷">
          <el-button-group>
            <el-button
              v-for="opt in QUICK_OPTIONS"
              :key="opt.key"
              :type="quickActive === opt.key ? 'primary' : ''"
              size="small"
              @click="applyQuick(opt.key)"
            >
              {{ opt.label }}
            </el-button>
          </el-button-group>
        </el-form-item>
      </template>

      <template #col-result="{ row }">
        <el-tag :type="resultTag(row).type" size="small">{{ resultTag(row).text }}</el-tag>
      </template>

      <template #col-durationMs="{ row }">{{ durationText(row) }}</template>
    </CrudTable>
  </div>
</template>
