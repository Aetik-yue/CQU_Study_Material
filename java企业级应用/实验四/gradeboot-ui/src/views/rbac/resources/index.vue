<script setup>
import { reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import CrudTable from '@/components/CrudTable.vue'
import { listResources, createResource, updateResource, deleteResource } from '@/api/rbac'

/**
 * RBAC 资源管理页(M3):sys_resource 标准 CRUD 表(code/name/url/method/status)。
 * 口径(plan §5.1 注):资源表仅用于资源管理功能演示与资源级校验,
 * 不承载 URL → 权限码映射(映射以 PermissionInterceptor 规则表为单一事实源)。
 * 按钮级权限码:rbac:res(plan §5.1,双登记见 api/rbac.js 清单)。
 */

// ---------- 表格列与搜索项 ----------
const columns = [
  { prop: 'id', label: 'ID', width: 72, align: 'center' },
  { prop: 'code', label: '资源编码', minWidth: 140, showOverflowTooltip: true },
  { prop: 'name', label: '资源名称', minWidth: 130 },
  { prop: 'url', label: 'URL', minWidth: 200, showOverflowTooltip: true },
  { prop: 'method', label: '方法', width: 96, align: 'center', slot: true },
  { prop: 'status', label: '状态', width: 88, align: 'center', slot: true },
  { prop: 'createdAt', label: '创建时间', width: 168, align: 'center' }
]
const searches = [
  { key: 'keyword', label: '关键字', placeholder: '编码 / 名称 / URL' }
]

const tableRef = ref(null)
const fetchPage = (params) => listResources(params)

// HTTP 方法语义色:GET primary / POST success / PUT warning / DELETE danger
const METHOD_TAG = {
  GET: 'primary',
  POST: 'success',
  PUT: 'warning',
  DELETE: 'danger'
}
const methodTag = (row) => METHOD_TAG[String(row?.method || '').toUpperCase()] || 'info'

const STATUS_TAG = { 1: { text: '启用', type: 'success' }, 0: { text: '禁用', type: 'info' } }
const statusTag = (row) => STATUS_TAG[Number(row?.status)] || { text: String(row?.status ?? '-'), type: 'info' }

// ---------- 新增/编辑抽屉 ----------
const drawerVisible = ref(false)
const isEdit = ref(false)
const submitting = ref(false)
const formRef = ref(null)
const editingId = ref(null)

const initForm = () => ({ code: '', name: '', url: '', method: 'GET', status: 1 })
const form = reactive(initForm())

const rules = {
  code: [{ required: true, message: '请输入资源编码', trigger: 'blur' }],
  name: [{ required: true, message: '请输入资源名称', trigger: 'blur' }],
  url: [
    { required: true, message: '请输入 URL', trigger: 'blur' },
    { pattern: /^\/[^\s]*$/, message: '以 / 开头的接口路径,如 /api/students', trigger: 'blur' }
  ],
  method: [{ required: true, message: '请选择 HTTP 方法', trigger: 'change' }]
}

const openCreate = () => {
  isEdit.value = false
  editingId.value = null
  Object.assign(form, initForm())
  drawerVisible.value = true
}

const openEdit = (row) => {
  isEdit.value = true
  editingId.value = row.id
  Object.assign(form, initForm(), {
    code: row.code || '',
    name: row.name || '',
    url: row.url || '',
    method: String(row.method || 'GET').toUpperCase(),
    status: Number(row.status) === 0 ? 0 : 1
  })
  drawerVisible.value = true
}

const submitForm = async () => {
  await formRef.value?.validate()
  submitting.value = true
  try {
    if (isEdit.value) {
      await updateResource(editingId.value, { ...form })
      ElMessage.success('修改成功')
    } else {
      await createResource({ ...form })
      ElMessage.success('新增成功')
    }
    drawerVisible.value = false
    tableRef.value?.refresh()
  } catch (e) {
    // 编码唯一冲突(409)由请求层统一展示
  } finally {
    submitting.value = false
  }
}

const removeResource = async (row) => {
  try {
    await deleteResource(row.id)
    ElMessage.success('删除成功')
  } catch (e) {
    // 冲突由请求层统一提示
  } finally {
    tableRef.value?.refresh()
  }
}
</script>

<template>
  <div class="resources-page">
    <CrudTable
      ref="tableRef"
      :columns="columns"
      :searches="searches"
      :fetch="fetchPage"
      action-width="160"
    >
      <template #toolbar>
        <!-- 按钮级权限码:rbac:res(plan §5.1) -->
        <el-button v-permission="'rbac:res'" type="primary" @click="openCreate">新增资源</el-button>
      </template>

      <template #col-method="{ row }">
        <el-tag :type="methodTag(row)" size="small" effect="plain">{{ row.method || '-' }}</el-tag>
      </template>

      <template #col-status="{ row }">
        <el-tag :type="statusTag(row).type" size="small">{{ statusTag(row).text }}</el-tag>
      </template>

      <template #actions="{ row }">
        <!-- 本页全部写操作按钮:rbac:res -->
        <el-button v-permission="'rbac:res'" link type="primary" @click="openEdit(row)">编辑</el-button>
        <el-popconfirm
          title="确认删除该资源？"
          confirm-button-text="删除"
          cancel-button-text="取消"
          confirm-button-type="danger"
          @confirm="removeResource(row)"
        >
          <template #reference>
            <el-button v-permission="'rbac:res'" link type="danger">删除</el-button>
          </template>
        </el-popconfirm>
      </template>
    </CrudTable>

    <!-- 新增/编辑抽屉 -->
    <el-drawer
      v-model="drawerVisible"
      :title="isEdit ? '编辑资源' : '新增资源'"
      size="440px"
      :close-on-click-modal="false"
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-width="88px">
        <el-form-item label="资源编码" prop="code">
          <el-input v-model="form.code" placeholder="唯一编码,如 student:list" />
        </el-form-item>
        <el-form-item label="资源名称" prop="name">
          <el-input v-model="form.name" placeholder="如 学生列表接口" />
        </el-form-item>
        <el-form-item label="URL" prop="url">
          <el-input v-model="form.url" placeholder="如 /api/students" />
        </el-form-item>
        <el-form-item label="方法" prop="method">
          <el-select v-model="form.method" style="width: 100%">
            <el-option label="GET" value="GET" />
            <el-option label="POST" value="POST" />
            <el-option label="PUT" value="PUT" />
            <el-option label="DELETE" value="DELETE" />
          </el-select>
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
