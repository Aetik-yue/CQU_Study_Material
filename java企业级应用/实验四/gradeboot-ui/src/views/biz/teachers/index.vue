<script setup>
import { reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import CrudTable from '@/components/CrudTable.vue'
import { listTeachers, createTeacher, updateTeacher, deleteTeacher } from '@/api/biz'

/**
 * 业务管理-教师页(M4):与 students 页同构(通用 CRUD + 可选绑定账号折叠区)。
 * 按钮级权限码:teacher:create/:update/:delete(plan §5.1,双登记见 api/biz.js 清单)。
 */

// ---------- 表格列与搜索项 ----------
const columns = [
  { prop: 'id', label: 'ID', width: 72, align: 'center' },
  { prop: 'tno', label: '工号', minWidth: 120 },
  { prop: 'name', label: '姓名', minWidth: 110 },
  { prop: 'title', label: '职称', width: 120, align: 'center' },
  { prop: 'dept', label: '院系', minWidth: 140, showOverflowTooltip: true },
  { prop: 'userId', label: '绑定账号', width: 96, align: 'center', slot: true }
]
const searches = [
  { key: 'keyword', label: '关键字', placeholder: '工号 / 姓名' },
  { key: 'dept', label: '院系', placeholder: '按院系筛选' }
]

const tableRef = ref(null)
const fetchPage = (params) => listTeachers(params)

/** 绑定账号有无:userId 非空即已绑定 sys_user */
const hasBoundUser = (row) => row?.userId != null && row.userId !== ''

// ---------- 新增/编辑抽屉 ----------
const drawerVisible = ref(false)
const isEdit = ref(false)
const submitting = ref(false)
const formRef = ref(null)
const editingId = ref(null)

const initForm = () => ({
  tno: '',
  name: '',
  title: '',
  dept: '',
  bindAccount: false,
  bindUsername: '',
  bindPassword: ''
})
const form = reactive(initForm())

const bindValidator = () => (rule, value, callback) => {
  if (form.bindAccount && !value) return callback(new Error('已勾选绑定账号,该项必填'))
  callback()
}

const rules = {
  tno: [
    { required: true, message: '请输入工号', trigger: 'blur' },
    // 与后端 TeacherSaveDTO @Pattern 对齐（M34 收尾清理）：4-20 位字母/数字
    { pattern: /^[A-Za-z0-9]{4,20}$/, message: '4-20 位字母/数字(唯一)', trigger: 'blur' }
  ],
  name: [{ required: true, message: '请输入姓名', trigger: 'blur' }],
  bindUsername: [{ validator: bindValidator(), trigger: 'blur' }],
  bindPassword: [
    { validator: bindValidator(), trigger: 'blur' },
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
    tno: row.tno || '',
    name: row.name || '',
    title: row.title || '',
    dept: row.dept || '',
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
      await updateTeacher(editingId.value, body)
      ElMessage.success('修改成功')
    } else {
      const body = { tno: form.tno, name: form.name, title: form.title, dept: form.dept }
      if (form.bindAccount && form.bindUsername) {
        body.bindUsername = form.bindUsername
        body.bindPassword = form.bindPassword
      }
      await createTeacher(body)
      ElMessage.success('新增成功')
    }
    drawerVisible.value = false
    tableRef.value?.refresh()
  } catch (e) {
    // 工号唯一冲突(409)由请求层统一展示;刷新保持列表最新
    tableRef.value?.refresh()
  } finally {
    submitting.value = false
  }
}

const removeTeacher = async (row) => {
  try {
    await deleteTeacher(row.id)
    ElMessage.success('删除成功')
  } catch (e) {
    // 被教学班引用由后端拦截
  } finally {
    tableRef.value?.refresh()
  }
}
</script>

<template>
  <div class="teachers-page">
    <CrudTable
      ref="tableRef"
      :columns="columns"
      :searches="searches"
      :fetch="fetchPage"
      action-width="160"
    >
      <template #toolbar>
        <!-- 按钮级权限码:teacher:create(plan §5.1) -->
        <el-button v-permission="'teacher:create'" type="primary" @click="openCreate">新增教师</el-button>
      </template>

      <template #col-userId="{ row }">
        <el-tag v-if="hasBoundUser(row)" type="success" size="small">已绑定</el-tag>
        <el-tag v-else type="info" size="small">未绑定</el-tag>
      </template>

      <template #actions="{ row }">
        <!-- 本页写操作按钮:teacher:update / teacher:delete -->
        <el-button v-permission="'teacher:update'" link type="primary" @click="openEdit(row)">编辑</el-button>
        <el-popconfirm
          title="确认删除该教师？"
          confirm-button-text="删除"
          cancel-button-text="取消"
          confirm-button-type="danger"
          @confirm="removeTeacher(row)"
        >
          <template #reference>
            <el-button v-permission="'teacher:delete'" link type="danger">删除</el-button>
          </template>
        </el-popconfirm>
      </template>
    </CrudTable>

    <!-- 新增/编辑抽屉:新增含可选绑定账号折叠区 -->
    <el-drawer
      v-model="drawerVisible"
      :title="isEdit ? '编辑教师' : '新增教师'"
      size="440px"
      :close-on-click-modal="false"
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-width="88px">
        <el-form-item label="工号" prop="tno">
          <el-input v-model="form.tno" placeholder="唯一,如 t003" />
        </el-form-item>
        <el-form-item label="姓名" prop="name">
          <el-input v-model="form.name" />
        </el-form-item>
        <el-form-item label="职称" prop="title">
          <el-input v-model="form.title" placeholder="如 副教授" />
        </el-form-item>
        <el-form-item label="院系" prop="dept">
          <el-input v-model="form.dept" placeholder="如 计算机学院" />
        </el-form-item>

        <!-- 可选绑定登录账号折叠区(仅新增态) -->
        <el-form-item v-if="!isEdit" label="绑定账号" prop="bindUsername">
          <div class="bind-block">
            <el-checkbox v-model="form.bindAccount">
              同时创建登录账号(自动建 TEACHER 账号并绑定)
            </el-checkbox>
            <template v-if="form.bindAccount">
              <el-input v-model="form.bindUsername" placeholder="登录用户名" class="bind-input" />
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
