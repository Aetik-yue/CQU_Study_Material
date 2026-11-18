<script setup>
import { onMounted, reactive, ref } from 'vue'
import { RefreshLeft, Search } from '@element-plus/icons-vue'

/**
 * CrudTable 列表页公共封装(M3+M4 管理页统一骨架):
 * 搜索栏(el-form inline)+ 工具条插槽 + el-table(stripe/border)+ el-pagination,
 * 收敛 11 个管理页的"搜索状态与分页联动"口径:查询/重置一律回到第 1 页。
 *
 * 用法:
 *   <CrudTable ref="table" :columns :fetch :searches action-width="260">
 *     <template #toolbar>...新增按钮(v-permission)...</template>
 *     <template #col-status="{ row }">...</template>   自定义列渲染
 *     <template #actions="{ row }">...</template>      操作列
 *     <template #search-append>...</template>          搜索栏附加项(如日期快捷按钮)
 *   </CrudTable>
 *
 * 暴露:refresh()(重载当前页,写操作成功后调用)、search()(回第 1 页重载,
 * 快捷筛选变更后调用)、query(搜索响应式对象,页面可直改后调 search())。
 *
 * 初始加载口径(截图实测缺陷 4 修复):进列表页即自动加载一次(lazy=false 默认)——
 * 原实现只等用户手点"查询",任何列表页首屏都是"暂无数据"。
 * lazy=true 供个别确需"手动触发才请求"的页面显式关闭(当前全仓无页面依赖)。
 */
const props = defineProps({
  /** 列配置:[{prop,label,width?,minWidth?,align?,showOverflowTooltip?,slot?}],slot=true 用 #col-<prop> 插槽渲染 */
  columns: { type: Array, default: () => [] },
  /** 列表请求函数:(query) => Promise<{records,total}>,query 已合并 page/size 与业务参数 */
  fetch: { type: Function, required: true },
  /** 搜索项:[{key,label,type:'input'|'select'|'daterange',options?,placeholder?,defaultValue?,multiple?}] */
  searches: { type: Array, default: () => [] },
  /** 固定业务查询参数(随每次请求合并,如 classId) */
  initQuery: { type: Object, default: () => ({}) },
  /** 请求前参数变换:(query) => query(如 audits 页把 range 拆为 startDate/endDate) */
  transformQuery: { type: Function, default: null },
  /** 行 key(el-table row-key) */
  rowKey: { type: String, default: 'id' },
  /** 树表格配置(如权限页 {children:'children'});null 为普通平铺表格 */
  treeProps: { type: Object, default: null },
  /** 树表格默认展开全部层级 */
  defaultExpandAll: { type: Boolean, default: false },
  /** 操作列标题 */
  actionLabel: { type: String, default: '操作' },
  /** 操作列宽度(数字或"260px") */
  actionWidth: { type: [Number, String], default: 220 },
  /** 操作列是否固定右侧 */
  actionFixed: { type: Boolean, default: true },
  /** 是否显示分页器(树表格等全量场景可关) */
  showPager: { type: Boolean, default: true },
  /** 每页条数默认值 */
  pageSize: { type: Number, default: 10 },
  /** 分页器可选每页条数 */
  pageSizes: { type: Array, default: () => [10, 20, 50] },
  /** 延迟初始加载:true 时挂载不自动请求,由页面显式调 search();默认 false(进页即加载) */
  lazy: { type: Boolean, default: false }
})

// ---------- 搜索/分页状态 ----------
// 搜索项初始值快照:重置时恢复(查询/重置后分页一律回第 1 页)
const buildInitSearch = () => {
  const init = {}
  for (const item of props.searches || []) {
    init[item.key] = item.defaultValue !== undefined
      ? item.defaultValue
      : (item.type === 'daterange' || item.multiple ? [] : '')
  }
  return init
}
const initSearch = buildInitSearch()
const query = reactive({ ...initSearch, ...props.initQuery })

const page = ref(1)
const size = ref(props.pageSize)
const total = ref(0)
const records = ref([])
const loading = ref(false)

/** 组装请求参数:搜索值 + 固定参数 + 分页,经 transformQuery 收口 */
const buildParams = () => {
  const params = { ...query, page: page.value, size: size.value }
  return props.transformQuery ? props.transformQuery(params) : params
}

/** 加载当前页:code!=0/网络异常已由 api/request.js 统一提示,此处静默保持原列表 */
const load = async () => {
  loading.value = true
  try {
    const data = (await props.fetch(buildParams())) || {}
    records.value = Array.isArray(data.records) ? data.records : []
    // 坑 25:后端已豁免数值语义字段(Long→String),total 可直接用;Number 再兜一层防御
    total.value = Number(data.total) || 0
  } catch (e) {
    // 保持原列表与提示由请求层负责
  } finally {
    loading.value = false
  }
}

/** 查询:重置回第 1 页后加载(搜索状态与分页联动约定) */
const search = () => {
  page.value = 1
  load()
}

/** 重置:恢复搜索项初始值后查询;并清掉 initSearch 快照之外的动态键(如 audits 页
 * 直改注入的 preset),否则重置后旧筛选条件会"复活"(M34 收尾清理) */
const reset = () => {
  Object.assign(query, initSearch)
  for (const key of Object.keys(query)) {
    if (!(key in initSearch)) delete query[key]
  }
  search()
}

/** 重载当前页(写操作成功后调用,不改变当前页码) */
const refresh = () => load()

/** 分页事件:页码变更直接加载;每页条数变更回到第 1 页 */
const onPageChange = () => load()
const onSizeChange = () => {
  page.value = 1
  load()
}

// 初始加载(缺陷 4 修复):进页即拉一次,与"查询"同一入口(search 回第 1 页);
// lazy=true 的页面(确需手动触发)跳过。挂载时机在 DOM 就绪后,el-table 可直接消费。
onMounted(() => {
  if (!props.lazy) search()
})

// 空值统一显示占位符(0/false 等合法值不受影响)
const formatCell = (row, prop) => {
  const value = row?.[prop]
  return value === null || value === undefined || value === '' ? '-' : value
}

defineExpose({ refresh, search, query, loading, records, load })
</script>

<template>
  <el-card shadow="never" class="crud-card">
    <!-- 搜索栏:input/select/daterange 三类,附加项走 #search-append 插槽 -->
    <el-form inline class="crud-search" @submit.prevent>
      <template v-for="item in searches" :key="item.key">
        <el-form-item :label="item.label">
          <el-select
            v-if="item.type === 'select'"
            v-model="query[item.key]"
            :placeholder="item.placeholder || '请选择'"
            :multiple="item.multiple"
            :clearable="item.clearable !== false"
            :style="{ width: item.width || '180px' }"
          >
            <el-option
              v-for="opt in item.options || []"
              :key="String(opt.value)"
              :label="opt.label"
              :value="opt.value"
            />
          </el-select>
          <el-date-picker
            v-else-if="item.type === 'daterange'"
            v-model="query[item.key]"
            type="daterange"
            range-separator="至"
            start-placeholder="开始日期"
            end-placeholder="结束日期"
            value-format="YYYY-MM-DD"
            :style="{ width: item.width || '260px' }"
          />
          <el-input
            v-else
            v-model="query[item.key]"
            :placeholder="item.placeholder || '请输入'"
            :clearable="item.clearable !== false"
            :style="{ width: item.width || '200px' }"
            @keyup.enter="search"
          />
        </el-form-item>
      </template>
      <slot name="search-append" />
      <el-form-item>
        <el-button type="primary" :icon="Search" @click="search">查询</el-button>
        <el-button :icon="RefreshLeft" @click="reset">重置</el-button>
      </el-form-item>
    </el-form>

    <!-- 工具条:左侧页面自定义按钮(新增等,写操作一律 v-permission) -->
    <div v-if="$slots.toolbar" class="crud-toolbar">
      <slot name="toolbar" />
    </div>

    <!-- 表格:stripe/border 全站统一;自定义列走 #col-<prop> 插槽 -->
    <el-table
      v-loading="loading"
      :data="records"
      :row-key="rowKey"
      :tree-props="treeProps || undefined"
      :default-expand-all="defaultExpandAll"
      stripe
      border
      class="crud-table"
    >
      <el-table-column type="index" label="#" width="56" align="center" :index="(i) => (page - 1) * size + i + 1" />
      <el-table-column
        v-for="col in columns"
        :key="col.prop"
        :prop="col.prop"
        :label="col.label"
        :width="col.width"
        :min-width="col.minWidth"
        :align="col.align || 'left'"
        :show-overflow-tooltip="col.showOverflowTooltip"
      >
        <template v-if="col.slot" #default="scope">
          <slot
            :name="`col-${col.prop}`"
            :row="scope.row"
            :value="scope.row?.[col.prop]"
            :index="scope.$index"
          />
        </template>
        <template v-else #default="scope">{{ formatCell(scope.row, col.prop) }}</template>
      </el-table-column>
      <el-table-column
        v-if="$slots.actions"
        :label="actionLabel"
        :width="actionWidth"
        :fixed="actionFixed ? 'right' : false"
        align="center"
      >
        <template #default="scope">
          <slot name="actions" :row="scope.row" :index="scope.$index" />
        </template>
      </el-table-column>
      <template #empty>
        <el-empty description="暂无数据" :image-size="72" />
      </template>
    </el-table>

    <!-- 分页器:total 直接取后端返回(坑 25 已豁免数值语义字段) -->
    <div v-if="showPager" class="crud-pager">
      <el-pagination
        v-model:current-page="page"
        v-model:page-size="size"
        :total="total"
        :page-sizes="pageSizes"
        layout="total, sizes, prev, pager, next, jumper"
        background
        @current-change="onPageChange"
        @size-change="onSizeChange"
      />
    </div>
  </el-card>
</template>

<style scoped>
.crud-card {
  --el-card-padding: 16px;
}

.crud-search {
  margin-bottom: 4px;
}

.crud-search :deep(.el-form-item) {
  margin-right: 16px;
  margin-bottom: 12px;
}

.crud-toolbar {
  display: flex;
  align-items: center;
  margin-bottom: 12px;
}

.crud-table {
  width: 100%;
}

.crud-pager {
  display: flex;
  justify-content: flex-end;
  margin-top: 14px;
}
</style>
