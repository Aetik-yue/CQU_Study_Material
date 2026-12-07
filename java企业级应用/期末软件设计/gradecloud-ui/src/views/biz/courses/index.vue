<script setup>
import { reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import CrudTable from '@/components/CrudTable.vue'
import { listCourses, createCourse, updateCourse, deleteCourse } from '@/api/biz'

/**
 * 业务管理-课程页(M4):通用 CRUD。
 * course_type 口径:REQUIRED 必修 / ELECTIVE 选修 / EXPERIMENT 实验
 * (实验课成绩策略 15/15/30/40,M5 策略工厂按此切换——显示层语义色)。
 * 按钮级权限码:course:create/:update/:delete(plan §5.1,双登记见 api/biz.js 清单)。
 */

// ---------- 表格列与搜索项 ----------
const columns = [
  { prop: 'id', label: 'ID', width: 72, align: 'center' },
  { prop: 'cno', label: '课程号', minWidth: 120 },
  { prop: 'name', label: '课程名称', minWidth: 160, showOverflowTooltip: true },
  { prop: 'credit', label: '学分', width: 90, align: 'center', slot: true },
  { prop: 'hours', label: '学时', width: 90, align: 'center', slot: true },
  { prop: 'courseType', label: '类型', width: 104, align: 'center', slot: true }
]
const searches = [
  { key: 'keyword', label: '关键字', placeholder: '课程号 / 名称' },
  {
    key: 'courseType',
    label: '类型',
    type: 'select',
    options: [
      { value: 'REQUIRED', label: '必修' },
      { value: 'ELECTIVE', label: '选修' },
      { value: 'EXPERIMENT', label: '实验' }
    ]
  }
]

const tableRef = ref(null)
const fetchPage = (params) => listCourses(params)

// 课程类型 tag:必修 primary / 选修 success / 实验 warning(未知原样展示)
const TYPE_TAG = {
  REQUIRED: { text: '必修', type: 'primary' },
  ELECTIVE: { text: '选修', type: 'success' },
  EXPERIMENT: { text: '实验', type: 'warning' }
}
const typeTag = (row) => TYPE_TAG[row?.courseType] || { text: row?.courseType || '-', type: 'info' }

const numText = (value) => {
  if (value === null || value === undefined || value === '') return '-'
  const num = Number(value)
  return Number.isNaN(num) ? String(value) : String(num)
}

// ---------- 新增/编辑抽屉 ----------
const drawerVisible = ref(false)
const isEdit = ref(false)
const submitting = ref(false)
const formRef = ref(null)
const editingId = ref(null)

const initForm = () => ({ cno: '', name: '', credit: 2.0, hours: 32, courseType: 'REQUIRED' })
const form = reactive(initForm())

const rules = {
  cno: [
    { required: true, message: '请输入课程号', trigger: 'blur' },
    // 与后端 CourseSaveDTO @Pattern 对齐（M34 收尾清理）：4-20 位字母/数字（不再放行连字符）
    { pattern: /^[A-Za-z0-9]{4,20}$/, message: '4-20 位字母/数字(唯一)', trigger: 'blur' }
  ],
  name: [{ required: true, message: '请输入课程名称', trigger: 'blur' }],
  courseType: [{ required: true, message: '请选择课程类型', trigger: 'change' }]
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
    cno: row.cno || '',
    name: row.name || '',
    credit: row.credit != null ? Number(row.credit) : 2.0,
    hours: row.hours != null ? Number(row.hours) : 32,
    courseType: row.courseType || 'REQUIRED'
  })
  drawerVisible.value = true
}

const submitForm = async () => {
  await formRef.value?.validate()
  submitting.value = true
  try {
    const body = { ...form }
    if (isEdit.value) {
      await updateCourse(editingId.value, body)
      ElMessage.success('修改成功')
    } else {
      await createCourse(body)
      ElMessage.success('新增成功')
    }
    drawerVisible.value = false
    tableRef.value?.refresh()
  } catch (e) {
    // 课程号唯一冲突(409)由请求层统一展示
    tableRef.value?.refresh()
  } finally {
    submitting.value = false
  }
}

const removeCourse = async (row) => {
  try {
    await deleteCourse(row.id)
    ElMessage.success('删除成功')
  } catch (e) {
    // 被教学班引用由后端 409 拦截
  } finally {
    tableRef.value?.refresh()
  }
}
</script>

<template>
  <div class="courses-page">
    <CrudTable
      ref="tableRef"
      :columns="columns"
      :searches="searches"
      :fetch="fetchPage"
      action-width="160"
    >
      <template #toolbar>
        <!-- 按钮级权限码:course:create(plan §5.1) -->
        <el-button v-permission="'course:create'" type="primary" @click="openCreate">新增课程</el-button>
      </template>

      <template #col-credit="{ row }">{{ numText(row.credit) }}</template>
      <template #col-hours="{ row }">{{ numText(row.hours) }}</template>

      <template #col-courseType="{ row }">
        <el-tag :type="typeTag(row).type" size="small">{{ typeTag(row).text }}</el-tag>
      </template>

      <template #actions="{ row }">
        <!-- 本页写操作按钮:course:update / course:delete -->
        <el-button v-permission="'course:update'" link type="primary" @click="openEdit(row)">编辑</el-button>
        <el-popconfirm
          title="确认删除该课程？"
          confirm-button-text="删除"
          cancel-button-text="取消"
          confirm-button-type="danger"
          @confirm="removeCourse(row)"
        >
          <template #reference>
            <el-button v-permission="'course:delete'" link type="danger">删除</el-button>
          </template>
        </el-popconfirm>
      </template>
    </CrudTable>

    <!-- 新增/编辑抽屉 -->
    <el-drawer
      v-model="drawerVisible"
      :title="isEdit ? '编辑课程' : '新增课程'"
      size="440px"
      :close-on-click-modal="false"
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-width="88px">
        <el-form-item label="课程号" prop="cno">
          <el-input v-model="form.cno" placeholder="唯一,如 CS101" />
        </el-form-item>
        <el-form-item label="课程名称" prop="name">
          <el-input v-model="form.name" />
        </el-form-item>
        <el-form-item label="学分" prop="credit">
          <el-input-number v-model="form.credit" :min="0.5" :max="10" :step="0.5" :precision="1" />
        </el-form-item>
        <el-form-item label="学时" prop="hours">
          <el-input-number v-model="form.hours" :min="8" :max="200" :step="8" :precision="0" />
        </el-form-item>
        <el-form-item label="课程类型" prop="courseType">
          <el-select v-model="form.courseType" style="width: 100%">
            <el-option label="必修" value="REQUIRED" />
            <el-option label="选修" value="ELECTIVE" />
            <el-option label="实验" value="EXPERIMENT" />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="drawerVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitForm">保存</el-button>
      </template>
    </el-drawer>
  </div>
</template>
