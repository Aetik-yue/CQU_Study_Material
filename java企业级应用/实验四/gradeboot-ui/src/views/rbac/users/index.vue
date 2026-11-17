<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import CrudTable from '@/components/CrudTable.vue'
import {
  listUsers,
  createUser,
  updateUser,
  deleteUser,
  updateUserStatus,
  assignUserRoles,
  resetUserPassword,
  listRoles
} from '@/api/rbac'

/**
 * RBAC 用户管理页(M3):搜索/分页走 CrudTable 统一骨架。
 * 操作:新增(username+登录密码必填——users 页创建的即登录账号本身,
 * 后端 UserCreateDTO.password @NotBlank)/编辑(username 禁改,无密码字段,
 * 密码修改走"重置密码"动作)/分配角色(多选,回显读 row.roleIds,评审整改 A3)/
 * 重置密码(气泡确认→密码对话框)/启停用/删除(禁删 admin 与自己由后端 409/400 拦截)。
 * 角色列读 row.roleNames(后端 UserVO 字段,不再读 row.roles)。
 * 按钮级权限码:rbac:user(plan §5.1,双登记见 api/rbac.js 清单)。
 */

// ---------- 表格列与搜索项 ----------
const columns = [
  { prop: 'id', label: 'ID', width: 72, align: 'center' },
  { prop: 'username', label: '用户名', minWidth: 120 },
  { prop: 'realName', label: '姓名', minWidth: 100 },
  { prop: 'email', label: '邮箱', minWidth: 160, showOverflowTooltip: true },
  { prop: 'status', label: '状态', width: 88, align: 'center', slot: true },
  { prop: 'roleNames', label: '角色', minWidth: 150, slot: true },
  { prop: 'createdAt', label: '创建时间', width: 168, align: 'center' }
]
const searches = [
  { key: 'keyword', label: '关键字', placeholder: '用户名 / 姓名' },
  {
    key: 'status',
    label: '状态',
    type: 'select',
    options: [
      { value: 1, label: '启用' },
      { value: 0, label: '禁用' }
    ]
  }
]

const tableRef = ref(null)
const fetchPage = (params) => listUsers(params)

// 状态 tag 映射:1 启用 success / 0 禁用 info(其余原样展示)
const STATUS_TAG = { 1: { text: '启用', type: 'success' }, 0: { text: '禁用', type: 'info' } }
const statusTag = (row) => STATUS_TAG[Number(row?.status)] || { text: String(row?.status ?? '-'), type: 'info' }

/** 角色名防御性归一:后端 UserVO.roleNames 为字符串数组(防御对象/异常元素) */
const roleLabel = (role) => {
  if (typeof role === 'string') return role
  return role?.name || role?.code || String(role ?? '-')
}
const roleTags = (row) => (Array.isArray(row?.roleNames) ? row.roleNames : [])

// ---------- 新增/编辑抽屉 ----------
const drawerVisible = ref(false)
const isEdit = ref(false)
const submitting = ref(false)
const formRef = ref(null)
const editingId = ref(null)

// 新增表单初始快照(重置用):新增态登录密码为必填项(users 页创建的就是登录账号本身)
const initForm = () => ({
  username: '',
  password: '',
  realName: '',
  email: '',
  phone: '',
  status: 1
})
const form = reactive(initForm())

const rules = {
  username: [
    { required: true, message: '请输入用户名', trigger: 'blur' },
    { pattern: /^[A-Za-z0-9_]{2,32}$/, message: '2-32 位字母/数字/下划线', trigger: 'blur' }
  ],
  password: [
    { required: true, message: '请输入登录密码', trigger: 'blur' },
    { min: 6, max: 64, message: '密码长度 6-64 位', trigger: 'blur' }
  ],
  email: [{ type: 'email', message: '邮箱格式不正确', trigger: 'blur' }],
  phone: [{ pattern: /^1[3-9]\d{9}$/, message: '手机号格式不正确', trigger: 'blur' }]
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
    username: row.username || '',
    realName: row.realName || '',
    email: row.email || '',
    phone: row.phone || '',
    status: Number(row.status) === 0 ? 0 : 1,
    // 编辑态不提供密码字段(密码修改走"重置密码"动作)
    password: ''
  })
  drawerVisible.value = true
}

const submitForm = async () => {
  await formRef.value?.validate()
  submitting.value = true
  try {
    if (isEdit.value) {
      // username 禁改:编辑体不含 username/password
      const { username, password, ...body } = form
      await updateUser(editingId.value, body)
      ElMessage.success('修改成功')
    } else {
      // 新增即创建登录账号:password 必填随体提交
      const body = {
        username: form.username,
        password: form.password,
        realName: form.realName,
        email: form.email,
        phone: form.phone,
        status: form.status
      }
      await createUser(body)
      ElMessage.success('新增成功')
    }
    drawerVisible.value = false
    tableRef.value?.refresh()
  } catch (e) {
    // 参数错/冲突等由 request.js 统一展示 message
  } finally {
    submitting.value = false
  }
}

// ---------- 分配角色(对话框多选) ----------
const roleDialogVisible = ref(false)
const roleSubmitting = ref(false)
const roleOptions = ref([])
const roleTarget = ref(null)
const selectedRoleIds = ref([])

/** 角色选项 value 统一取 id:兼容选项对象 {id,code,name} */
const openAssignRoles = async (row) => {
  roleTarget.value = row
  // 已选回显:读 row.roleIds(后端 UserVO 角色 id 数组,评审整改 A3;
  // id 经全局 Long→String 序列化为字符串,与 el-option :value="role.id" 同口径)
  selectedRoleIds.value = Array.isArray(row?.roleIds)
    ? row.roleIds.filter((v) => v !== null && v !== undefined)
    : []
  roleDialogVisible.value = true
  if (!roleOptions.value.length) {
    try {
      const data = (await listRoles({ page: 1, size: 100 })) || {}
      roleOptions.value = Array.isArray(data.records) ? data.records : []
    } catch (e) {
      // 提示已由请求层统一处理
    }
  }
}

const submitRoles = async () => {
  if (!roleTarget.value) return
  roleSubmitting.value = true
  try {
    await assignUserRoles(roleTarget.value.id, selectedRoleIds.value)
    ElMessage.success('分配角色成功')
    roleDialogVisible.value = false
    tableRef.value?.refresh()
  } catch (e) {
    // 冲突/越权由请求层统一提示
  } finally {
    roleSubmitting.value = false
  }
}

// ---------- 重置密码(气泡确认 → 密码对话框) ----------
const pwdDialogVisible = ref(false)
const pwdSubmitting = ref(false)
const pwdTarget = ref(null)
const pwdFormRef = ref(null)
const pwdForm = reactive({ password: '' })
const pwdRules = {
  password: [
    { required: true, message: '请输入新密码', trigger: 'blur' },
    { min: 6, max: 32, message: '6-32 位', trigger: 'blur' }
  ]
}

const openResetPwd = (row) => {
  pwdTarget.value = row
  pwdForm.password = ''
  pwdDialogVisible.value = true
}

const submitPwd = async () => {
  await pwdFormRef.value?.validate()
  pwdSubmitting.value = true
  try {
    await resetUserPassword(pwdTarget.value.id, pwdForm.password)
    ElMessage.success('密码已重置(账号锁定状态同步解除)')
    pwdDialogVisible.value = false
  } catch (e) {
    // 提示由请求层统一处理
  } finally {
    pwdSubmitting.value = false
  }
}

// ---------- 启停用 / 删除 ----------
const toggleStatus = async (row) => {
  const next = Number(row.status) === 1 ? 0 : 1
  try {
    await updateUserStatus(row.id, next)
    ElMessage.success(next === 1 ? '已启用' : '已禁用')
  } catch (e) {
    // 禁用自己等由后端拦截
  } finally {
    tableRef.value?.refresh()
  }
}

const removeUser = async (row) => {
  try {
    await deleteUser(row.id)
    ElMessage.success('删除成功')
  } catch (e) {
    // 禁删 admin/自己:后端 409/400 message 已统一展示
  } finally {
    tableRef.value?.refresh()
  }
}

// 加载即拉一次角色选项(分配角色对话框免首开等待)
onMounted(() => {
  listRoles({ page: 1, size: 100 })
    .then((data) => {
      roleOptions.value = Array.isArray(data?.records) ? data.records : []
    })
    .catch(() => {})
})
</script>

<template>
  <div class="users-page">
    <CrudTable
      ref="tableRef"
      :columns="columns"
      :searches="searches"
      :fetch="fetchPage"
      action-width="300"
    >
      <template #toolbar>
        <!-- 按钮级权限码:rbac:user(plan §5.1) -->
        <el-button v-permission="'rbac:user'" type="primary" @click="openCreate">新增用户</el-button>
      </template>

      <template #col-status="{ row }">
        <el-tag :type="statusTag(row).type" size="small">{{ statusTag(row).text }}</el-tag>
      </template>

      <template #col-roles="{ row }">
        <template v-if="roleTags(row).length">
          <el-tag v-for="(role, i) in roleTags(row)" :key="i" size="small" class="role-tag">
            {{ roleLabel(role) }}
          </el-tag>
        </template>
        <span v-else>-</span>
      </template>

      <template #actions="{ row }">
        <!-- 本页全部写操作按钮:rbac:user -->
        <el-button v-permission="'rbac:user'" link type="primary" @click="openEdit(row)">编辑</el-button>
        <el-button v-permission="'rbac:user'" link type="primary" @click="openAssignRoles(row)">分配角色</el-button>
        <el-popconfirm
          title="确认重置该用户密码？"
          confirm-button-text="重置"
          cancel-button-text="取消"
          @confirm="openResetPwd(row)"
        >
          <template #reference>
            <el-button v-permission="'rbac:user'" link type="warning">重置密码</el-button>
          </template>
        </el-popconfirm>
        <el-popconfirm
          :title="`确认${Number(row.status) === 1 ? '禁用' : '启用'}该用户？`"
          confirm-button-text="确认"
          cancel-button-text="取消"
          @confirm="toggleStatus(row)"
        >
          <template #reference>
            <el-button v-permission="'rbac:user'" link :type="Number(row.status) === 1 ? 'danger' : 'success'">
              {{ Number(row.status) === 1 ? '停用' : '启用' }}
            </el-button>
          </template>
        </el-popconfirm>
        <el-popconfirm
          title="确认删除该用户？"
          confirm-button-text="删除"
          cancel-button-text="取消"
          confirm-button-type="danger"
          @confirm="removeUser(row)"
        >
          <template #reference>
            <el-button v-permission="'rbac:user'" link type="danger">删除</el-button>
          </template>
        </el-popconfirm>
      </template>
    </CrudTable>

    <!-- 新增/编辑抽屉:编辑态 username 禁改、无密码字段 -->
    <el-drawer
      v-model="drawerVisible"
      :title="isEdit ? '编辑用户' : '新增用户'"
      size="440px"
      :close-on-click-modal="false"
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-width="88px">
        <el-form-item label="用户名" prop="username">
          <el-input v-model="form.username" :disabled="isEdit" placeholder="登录账号(唯一)" />
        </el-form-item>
        <el-form-item label="姓名" prop="realName">
          <el-input v-model="form.realName" placeholder="真实姓名" />
        </el-form-item>
        <el-form-item label="邮箱" prop="email">
          <el-input v-model="form.email" placeholder="选填" />
        </el-form-item>
        <el-form-item label="手机号" prop="phone">
          <el-input v-model="form.phone" placeholder="选填" />
        </el-form-item>
        <el-form-item label="状态" prop="status">
          <el-radio-group v-model="form.status">
            <el-radio :value="1">启用</el-radio>
            <el-radio :value="0">禁用</el-radio>
          </el-radio-group>
        </el-form-item>

        <!-- 登录密码:仅新增态显示,必填(users 页创建的即登录账号本身) -->
        <el-form-item v-if="!isEdit" label="登录密码" prop="password">
          <el-input
            v-model="form.password"
            type="password"
            show-password
            placeholder="登录密码,至少 6 位"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="drawerVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitForm">保存</el-button>
      </template>
    </el-drawer>

    <!-- 分配角色对话框:多选,选项来自角色列表接口 -->
    <el-dialog v-model="roleDialogVisible" title="分配角色" width="420px">
      <div class="assign-tip">用户:{{ roleTarget?.username || '-' }}({{ roleTarget?.realName || '-' }})</div>
      <el-select
        v-model="selectedRoleIds"
        multiple
        placeholder="请选择角色"
        style="width: 100%"
      >
        <el-option
          v-for="role in roleOptions"
          :key="role.id"
          :label="role.name || role.code"
          :value="role.id"
        />
      </el-select>
      <template #footer>
        <el-button @click="roleDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="roleSubmitting" @click="submitRoles">保存</el-button>
      </template>
    </el-dialog>

    <!-- 重置密码对话框(popconfirm 确认后弹出) -->
    <el-dialog v-model="pwdDialogVisible" title="重置密码" width="400px">
      <div class="assign-tip">用户:{{ pwdTarget?.username || '-' }}</div>
      <el-form ref="pwdFormRef" :model="pwdForm" :rules="pwdRules" label-width="80px">
        <el-form-item label="新密码" prop="password">
          <el-input v-model="pwdForm.password" type="password" show-password placeholder="6-32 位" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="pwdDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="pwdSubmitting" @click="submitPwd">确认重置</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.role-tag {
  margin-right: 6px;
  margin-bottom: 2px;
}

.assign-tip {
  margin-bottom: 12px;
  font-size: 13px;
  color: var(--el-text-color-secondary);
}
</style>
