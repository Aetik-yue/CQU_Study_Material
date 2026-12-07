<script setup>
import { reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import CrudTable from '@/components/CrudTable.vue'
import { listStudents, createStudent, updateStudent, deleteStudent } from '@/api/biz'

/**
 * 业务管理-学生页(M4):搜索/分页走 CrudTable 统一骨架。
 * 新增抽屉含可选"绑定登录账号"折叠区(bindUsername/bindPassword——后端自动建
 * sys_user 并回填 user_id,implement.md M4);sno 唯一冲突由后端 409 返回
 * message 统一展示,冲突后刷新列表保持视图一致。
 * 按钮级权限码:student:create/:update/:delete(plan §5.1,双登记见 api/biz.js 清单;
 * 列表加载 student:list 由菜单级+URL 级控制)。
 */

// ---------- 表格列与搜索项 ----------
const columns = [
  { prop: 'id', label: 'ID', width: 72, align: 'center' },
  { prop: 'sno', label: '学号', minWidth: 130 },
  { prop: 'name', label: '姓名', minWidth: 100 },
  { prop: 'gender', label: '性别', width: 80, align: 'center', slot: true },
  { prop: 'major', label: '专业', minWidth: 130, showOverflowTooltip: true },
  { prop: 'adminClass', label: '行政班', width: 110, align: 'center' },
  { prop: 'phone', label: '手机', width: 130 },
  { prop: 'status', label: '状态', width: 88, align: 'center', slot: true },
  { prop: 'userId', label: '绑定账号', width: 96, align: 'center', slot: true }
]
const searches = [
  { key: 'keyword', label: '关键字', placeholder: '学号 / 姓名' },
  {
    key: 'status',
    label: '状态',
    type: 'select',
    options: [
      { value: 1, label: '在册' },
      { value: 0, label: '注销' }
    ]
  }
]

const tableRef = ref(null)
const fetchPage = (params) => listStudents(params)

// 性别 tag:后端口径 1 男 / 0 女(评审整改 A3 对齐,防御未知值原样展示)
const GENDER_TEXT = { 1: { text: '男', type: 'primary' }, 0: { text: '女', type: 'warning' } }
const genderTag = (row) => {
  const hit = GENDER_TEXT[Number(row?.gender)]
  return hit || { text: row?.gender == null ? '-' : String(row.gender), type: 'info' }
}

// 状态文案对齐后端口径(评审整改 A3):1 在册 / 0 注销
const STATUS_TAG = { 1: { text: '在册', type: 'success' }, 0: { text: '注销', type: 'info' } }
const statusTag = (row) => STATUS_TAG[Number(row?.status)] || { text: String(row?.status ?? '-'), type: 'info' }

/** 绑定账号有无:userId 非空即已绑定 sys_user */
const hasBoundUser = (row) => row?.userId != null && row.userId !== ''

// ---------- 新增/编辑抽屉 ----------
const drawerVisible = ref(false)
const isEdit = ref(false)
const submitting = ref(false)
const formRef = ref(null)
const editingId = ref(null)

const initForm = () => ({
  sno: '',
  name: '',
  gender: 1,
  major: '',
  adminClass: '',
  phone: '',
  status: 1,
  bindAccount: false,
  bindUsername: '',
  bindPassword: ''
})
const form = reactive(initForm())

// 绑定账号折叠区校验:勾选"绑定账号"后两个字段必填(仅新增态生效)
const bindValidator = (key) => (rule, value, callback) => {
  if (form.bindAccount && !value) return callback(new Error('已勾选绑定账号,该项必填'))
  callback()
}

const rules = {
  sno: [
    { required: true, message: '请输入学号', trigger: 'blur' },
    // 与后端 StudentSaveDTO @Pattern 对齐（M34 收尾清理）：4-20 位字母/数字
    { pattern: /^[A-Za-z0-9]{4,20}$/, message: '4-20 位字母/数字(唯一,冲突由后端提示)', trigger: 'blur' }
  ],
  name: [{ required: true, message: '请输入姓名', trigger: 'blur' }],
  gender: [{ required: true, message: '请选择性别', trigger: 'change' }],
  phone: [{ pattern: /^1[3-9]\d{9}$/, message: '手机号格式不正确', trigger: 'blur' }],
  bindUsername: [{ validator: bindValidator('bindUsername'), trigger: 'blur' }],
  bindPassword: [
    { validator: bindValidator('bindPassword'), trigger: 'blur' },
    {
      validator: (rule, value, callback) => {
        if (value && value.length < 6) return callback(new Error('密码至少 6 位'))
        callback()
      },
      trigger: 'blur'
    }
  ]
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
    sno: row.sno || '',
    name: row.name || '',
    gender: Number(row.gender) || 1,
    major: row.major || '',
    adminClass: row.adminClass || '',
    phone: row.phone || '',
    status: Number(row.status) === 0 ? 0 : 1,
    // 编辑态不提供绑定账号折叠区(绑定关系变更属用户管理范畴)
    bindAccount: false,
    bindUsername: '',
    bindPassword: ''
  })
  drawerVisible.value = true
}

const submitForm = async () => {
  await formRef.value?.validate()
  submitting.value = true
  try {
    if (isEdit.value) {
      const { bindAccount, bindUsername, bindPassword, ...body } = form
      await updateStudent(editingId.value, body)
      ElMessage.success('修改成功')
    } else {
      const body = {
        sno: form.sno,
        name: form.name,
        gender: form.gender,
        major: form.major,
        adminClass: form.adminClass,
        phone: form.phone,
        status: form.status
      }
      // 可选绑定账号:勾选折叠区才携带 bindUsername/bindPassword(后端建 sys_user 回填 user_id)
      if (form.bindAccount && form.bindUsername) {
        body.bindUsername = form.bindUsername
        body.bindPassword = form.bindPassword
      }
      await createStudent(body)
      ElMessage.success('新增成功')
    }
    drawerVisible.value = false
    tableRef.value?.refresh()
  } catch (e) {
    // sno 唯一冲突(409)等由请求层统一展示 message;刷新保持列表最新
    tableRef.value?.refresh()
  } finally {
    submitting.value = false
  }
}

const removeStudent = async (row) => {
  try {
    await deleteStudent(row.id)
    ElMessage.success('删除成功')
  } catch (e) {
    // 被选课/成绩引用由后端拦截
  } finally {
    tableRef.value?.refresh()
  }
}
</script>

<template>
  <div class="students-page">
    <CrudTable
      ref="tableRef"
      :columns="columns"
      :searches="searches"
      :fetch="fetchPage"
      action-width="160"
    >
      <template #toolbar>
        <!-- 按钮级权限码:student:create(plan §5.1) -->
        <el-button v-permission="'student:create'" type="primary" @click="openCreate">新增学生</el-button>
      </template>

      <template #col-gender="{ row }">
        <el-tag :type="genderTag(row).type" size="small">{{ genderTag(row).text }}</el-tag>
      </template>

      <template #col-status="{ row }">
        <el-tag :type="statusTag(row).type" size="small">{{ statusTag(row).text }}</el-tag>
      </template>

      <template #col-userId="{ row }">
        <el-tag v-if="hasBoundUser(row)" type="success" size="small">已绑定</el-tag>
        <el-tag v-else type="info" size="small">未绑定</el-tag>
      </template>

      <template #actions="{ row }">
        <!-- 本页写操作按钮:student:update / student:delete -->
        <el-button v-permission="'student:update'" link type="primary" @click="openEdit(row)">编辑</el-button>
        <el-popconfirm
          title="确认删除该学生？"
          confirm-button-text="删除"
          cancel-button-text="取消"
          confirm-button-type="danger"
          @confirm="removeStudent(row)"
        >
          <template #reference>
            <el-button v-permission="'student:delete'" link type="danger">删除</el-button>
          </template>
        </el-popconfirm>
      </template>
    </CrudTable>

    <!-- 新增/编辑抽屉:新增含可选绑定账号折叠区 -->
    <el-drawer
      v-model="drawerVisible"
      :title="isEdit ? '编辑学生' : '新增学生'"
      size="440px"
      :close-on-click-modal="false"
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-width="88px">
        <el-form-item label="学号" prop="sno">
          <el-input v-model="form.sno" placeholder="唯一(冲突由后端提示)" />
        </el-form-item>
        <el-form-item label="姓名" prop="name">
          <el-input v-model="form.name" />
        </el-form-item>
        <el-form-item label="性别" prop="gender">
          <el-radio-group v-model="form.gender">
            <el-radio :value="1">男</el-radio>
            <el-radio :value="0">女</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="专业" prop="major">
          <el-input v-model="form.major" placeholder="如 计算机科学与技术" />
        </el-form-item>
        <el-form-item label="行政班" prop="adminClass">
          <el-input v-model="form.adminClass" placeholder="如 计算机2401" />
        </el-form-item>
        <el-form-item label="手机" prop="phone">
          <el-input v-model="form.phone" placeholder="选填" />
        </el-form-item>
        <el-form-item label="状态" prop="status">
          <el-radio-group v-model="form.status">
            <el-radio :value="1">在册</el-radio>
            <el-radio :value="0">注销</el-radio>
          </el-radio-group>
        </el-form-item>

        <!-- 可选绑定登录账号折叠区(仅新增态;勾选后两字段必填) -->
        <el-form-item v-if="!isEdit" label="绑定账号" prop="bindUsername">
          <div class="bind-block">
            <el-checkbox v-model="form.bindAccount">
              同时创建登录账号(自动建 STUDENT 账号并绑定)
            </el-checkbox>
            <template v-if="form.bindAccount">
              <el-input
                v-model="form.bindUsername"
                placeholder="登录用户名,如 s031"
                class="bind-input"
              />
              <el-input
                v-model="form.bindPassword"
                type="password"
                show-password
                placeholder="初始密码,至少 6 位"
                class="bind-input"
              />
            </template>
          </div>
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
.bind-block {
  width: 100%;
}

.bind-input {
  margin-top: 8px;
}
</style>
