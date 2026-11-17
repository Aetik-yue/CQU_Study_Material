<script setup>
import { computed, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import CrudTable from '@/components/CrudTable.vue'
import { listPermissions, createPermission, updatePermission, deletePermission } from '@/api/rbac'
import { normalizeTree } from '@/utils/tree'

/**
 * RBAC 权限管理页(M3):el-table tree-prop 树表格(MENU/OP 两级层级),
 * 数据一次拉全(size=500,种子约 60 条;返回平铺时由 normalizeTree 前端组装兜底),
 * 关闭分页器。操作:新增根节点/新增子项(parentId 预置)/编辑/删除
 * (有子权限/被角色引用由后端 409 拦截);type=MENU 必填 path(前后端双校验)。
 * 按钮级权限码:rbac:perm(plan §5.1,双登记见 api/rbac.js 清单)。
 */

// ---------- 表格列与搜索项(树表格关分页) ----------
const columns = [
  { prop: 'name', label: '名称', minWidth: 180 },
  { prop: 'code', label: '权限码', minWidth: 180, showOverflowTooltip: true },
  { prop: 'type', label: '类型', width: 92, align: 'center', slot: true },
  { prop: 'path', label: '路由/路径', minWidth: 150, showOverflowTooltip: true },
  { prop: 'icon', label: '图标', width: 100 },
  { prop: 'sort', label: '排序', width: 76, align: 'center' },
  { prop: 'status', label: '状态', width: 88, align: 'center', slot: true },
  { prop: 'createdAt', label: '创建时间', width: 168, align: 'center' }
]
const searches = [{ key: 'keyword', label: '关键字', placeholder: '名称 / 权限码' }]

const tableRef = ref(null)
const fetchPage = (params) => listPermissions(params)

const TYPE_TAG = { MENU: { text: '菜单', type: 'primary' }, OP: { text: '操作', type: 'success' } }
const typeTag = (row) => TYPE_TAG[row?.type] || { text: row?.type || '-', type: 'info' }

const STATUS_TAG = { 1: { text: '启用', type: 'success' }, 0: { text: '禁用', type: 'info' } }
const statusTag = (row) => STATUS_TAG[Number(row?.status)] || { text: String(row?.status ?? '-'), type: 'info' }

// ---------- 新增/编辑抽屉 ----------
const drawerVisible = ref(false)
const isEdit = ref(false)
const submitting = ref(false)
const formRef = ref(null)
const editingId = ref(null)

const initForm = () => ({
  parentId: 0,
  parentName: '',
  type: 'MENU',
  code: '',
  name: '',
  path: '',
  icon: '',
  sort: 0,
  status: 1
})
const form = reactive(initForm())

// MENU 必填 path(前后端双校验):OP 无需
const rules = computed(() => ({
  type: [{ required: true, message: '请选择类型', trigger: 'change' }],
  code: [
    { required: true, message: '请输入权限码', trigger: 'blur' },
    { pattern: /^[A-Za-z0-9:_/-]{2,64}$/, message: '权限码格式:模块:操作 或菜单路径码', trigger: 'blur' }
  ],
  name: [{ required: true, message: '请输入名称', trigger: 'blur' }],
  path: form.type === 'MENU'
    ? [{ required: true, message: 'MENU 类型必填路由路径(如 /rbac/users)', trigger: 'blur' }]
    : []
}))

const openCreate = (parentRow = null) => {
  isEdit.value = false
  editingId.value = null
  Object.assign(form, initForm(), {
    // 新增子项:预置父级;根节点 parentId=0;子项类型默认 OP
    parentId: parentRow ? parentRow.id : 0,
    parentName: parentRow ? `${parentRow.name || parentRow.code}` : '(根节点)',
    type: parentRow ? 'OP' : 'MENU'
  })
  drawerVisible.value = true
}

const openEdit = (row) => {
  isEdit.value = true
  editingId.value = row.id
  Object.assign(form, initForm(), {
    parentId: row.parentId ?? 0,
    parentName: row.parentId ? '(父级不变)' : '(根节点)',
    type: row.type || 'MENU',
    code: row.code || '',
    name: row.name || '',
    path: row.path || '',
    icon: row.icon || '',
    sort: Number(row.sort) || 0,
    status: Number(row.status) === 0 ? 0 : 1
  })
  drawerVisible.value = true
}

const submitForm = async () => {
  await formRef.value?.validate()
  submitting.value = true
  try {
    const body = { ...form, parentId: form.parentId ?? 0 }
    delete body.parentName
    if (isEdit.value) {
      await updatePermission(editingId.value, body)
      ElMessage.success('修改成功')
    } else {
      await createPermission(body)
      ElMessage.success('新增成功')
    }
    drawerVisible.value = false
    tableRef.value?.refresh()
  } catch (e) {
    // 权限码冲突(409)等由请求层统一展示
  } finally {
    submitting.value = false
  }
}

const removePermission = async (row) => {
  try {
    await deletePermission(row.id)
    ElMessage.success('删除成功')
  } catch (e) {
    // 有子权限/被角色引用:后端 409 message 已展示,刷新保持树最新
  } finally {
    tableRef.value?.refresh()
  }
}
</script>

<template>
  <div class="permissions-page">
    <CrudTable
      ref="tableRef"
      :columns="columns"
      :searches="searches"
      :fetch="fetchPage"
      row-key="id"
      :tree-props="{ children: 'children' }"
      default-expand-all
      :show-pager="false"
      action-width="230"
    >
      <template #toolbar>
        <!-- 按钮级权限码:rbac:perm(plan §5.1) -->
        <el-button v-permission="'rbac:perm'" type="primary" @click="openCreate(null)">
          新增根菜单
        </el-button>
      </template>

      <template #col-type="{ row }">
        <el-tag :type="typeTag(row).type" size="small">{{ typeTag(row).text }}</el-tag>
      </template>

      <template #col-status="{ row }">
        <el-tag :type="statusTag(row).type" size="small">{{ statusTag(row).text }}</el-tag>
      </template>

      <template #actions="{ row }">
        <!-- 本页全部写操作按钮:rbac:perm -->
        <el-button v-permission="'rbac:perm'" link type="primary" @click="openCreate(row)">新增子项</el-button>
        <el-button v-permission="'rbac:perm'" link type="primary" @click="openEdit(row)">编辑</el-button>
        <el-popconfirm
          title="确认删除该权限？(有子权限/被引用将失败)"
          confirm-button-text="删除"
          cancel-button-text="取消"
          confirm-button-type="danger"
          @confirm="removePermission(row)"
        >
          <template #reference>
            <el-button v-permission="'rbac:perm'" link type="danger">删除</el-button>
          </template>
        </el-popconfirm>
      </template>
    </CrudTable>

    <!-- 新增/编辑抽屉:type MENU/OP 单选,MENU 必填 path -->
    <el-drawer
      v-model="drawerVisible"
      :title="isEdit ? '编辑权限' : '新增权限'"
      size="440px"
      :close-on-click-modal="false"
    >
      <el-alert
        :title="`父级节点:${form.parentName}`"
        type="info"
        :closable="false"
        class="parent-banner"
      />
      <el-form ref="formRef" :model="form" :rules="rules" label-width="88px">
        <el-form-item label="类型" prop="type">
          <el-radio-group v-model="form.type">
            <el-radio value="MENU">菜单(MENU)</el-radio>
            <el-radio value="OP">操作(OP)</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="权限码" prop="code">
          <el-input v-model="form.code" placeholder="如 student:create 或 /biz/students" />
        </el-form-item>
        <el-form-item label="名称" prop="name">
          <el-input v-model="form.name" placeholder="显示名称" />
        </el-form-item>
        <el-form-item v-if="form.type === 'MENU'" label="路由路径" prop="path">
          <el-input v-model="form.path" placeholder="如 /rbac/users" />
        </el-form-item>
        <el-form-item label="图标" prop="icon">
          <el-input v-model="form.icon" placeholder="Element Plus 图标名,选填" />
        </el-form-item>
        <el-form-item label="排序" prop="sort">
          <el-input-number v-model="form.sort" :min="0" :max="999" />
        </el-form-item>
        <el-form-item label="状态" prop="status">
          <el-radio-group v-model="form.status">
            <el-radio :value="1">启用</el-radio>
            <el-radio :value="0">禁用</el-radio>
          </el-radio-group>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="drawerVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitForm">保存</el-button>
      </template>
    </el-drawer>
  </div>
</template>

<style scoped>
.parent-banner {
  margin-bottom: 16px;
}
</style>
