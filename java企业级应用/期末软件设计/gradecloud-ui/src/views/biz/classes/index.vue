<script setup>
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import CrudTable from '@/components/CrudTable.vue'
import { listClasses, createClass, updateClass, deleteClass, listCourses, listTeachers } from '@/api/biz'

/**
 * 业务管理-教学班页(M4):列表 VO 含课程/教师/已选人数关联列(Service 层组装,
 * 禁止前端循环请求——implement.md M4)。编辑表单的课程/教师下拉选项来自
 * courses/teachers 列表接口(一次拉取缓存复用)。
 * "查看"跳转成绩中心(M5 已落地):成绩录入按班级维度在 /score/center 展开,
 * 携带 ?classId= 供成绩中心预选班次。
 * 按钮级权限码:class:create/:update/:delete(plan §5.1,双登记见 api/biz.js 清单)。
 */

const router = useRouter()

// ---------- 表格列与搜索项 ----------
const columns = [
  { prop: 'id', label: 'ID', width: 72, align: 'center' },
  { prop: 'classNo', label: '教学班号', minWidth: 120 },
  { prop: 'name', label: '教学班名称', minWidth: 140, showOverflowTooltip: true },
  { prop: 'courseName', label: '课程', minWidth: 140, showOverflowTooltip: true },
  { prop: 'teacherName', label: '教师', width: 100 },
  { prop: 'enrolledCount', label: '已选/容量', width: 110, align: 'center', slot: true },
  { prop: 'term', label: '学期', width: 120, align: 'center' },
  { prop: 'status', label: '状态', width: 88, align: 'center', slot: true }
]
const searches = [
  { key: 'keyword', label: '关键字', placeholder: '班号 / 名称 / 课程' },
  { key: 'term', label: '学期', placeholder: '如 2025-2026-1' },
  {
    key: 'status',
    label: '状态',
    type: 'select',
    options: [
      { value: 1, label: '开课中' },
      { value: 0, label: '已结课' }
    ]
  }
]

const tableRef = ref(null)
const fetchPage = (params) => listClasses(params)

// 已选人数(Long)与容量(int)均已是数值(坑 25 字段级豁免):数值运算安全,再 Number 兜底
const seatText = (row) => {
  const selected = Number(row?.enrolledCount)
  const capacity = Number(row?.capacity)
  if (Number.isNaN(selected) || Number.isNaN(capacity)) return '-'
  return `${selected}/${capacity}`
}
const seatFull = (row) => {
  const selected = Number(row?.enrolledCount)
  const capacity = Number(row?.capacity)
  return !Number.isNaN(selected) && !Number.isNaN(capacity) && selected >= capacity
}

// 状态文案对齐后端口径(评审整改 A3):1 开课中 / 0 已结课
const STATUS_TAG = { 1: { text: '开课中', type: 'success' }, 0: { text: '已结课', type: 'info' } }
const statusTag = (row) => STATUS_TAG[Number(row?.status)] || { text: String(row?.status ?? '-'), type: 'info' }

// ---------- 课程/教师下拉选项(编辑抽屉,一次拉取缓存) ----------
const courseOptions = ref([])
const teacherOptions = ref([])

const loadOptions = async () => {
  try {
    const [courses, teachers] = await Promise.all([
      listCourses({ page: 1, size: 200 }),
      listTeachers({ page: 1, size: 200 })
    ])
    courseOptions.value = Array.isArray(courses?.records) ? courses.records : []
    teacherOptions.value = Array.isArray(teachers?.records) ? teachers.records : []
  } catch (e) {
    // 提示由请求层统一处理
  }
}
onMounted(loadOptions)

// ---------- 新增/编辑抽屉 ----------
const drawerVisible = ref(false)
const isEdit = ref(false)
const submitting = ref(false)
const formRef = ref(null)
const editingId = ref(null)

const initForm = () => ({
  classNo: '',
  name: '',
  courseId: null,
  teacherId: null,
  term: '',
  capacity: 50,
  status: 1
})
const form = reactive(initForm())

const rules = {
  classNo: [{ required: true, message: '请输入教学班号', trigger: 'blur' }],
  name: [{ required: true, message: '请输入教学班名称', trigger: 'blur' }],
  courseId: [{ required: true, message: '请选择课程', trigger: 'change' }],
  teacherId: [{ required: true, message: '请选择教师', trigger: 'change' }],
  capacity: [{ required: true, message: '请输入容量', trigger: 'change' }]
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
    classNo: row.classNo || '',
    name: row.name || '',
    courseId: row.courseId ?? null,
    teacherId: row.teacherId ?? null,
    term: row.term || '',
    capacity: row.capacity != null ? Number(row.capacity) : 50,
    status: Number(row.status) === 0 ? 0 : 1
  })
  drawerVisible.value = true
}

const submitForm = async () => {
  await formRef.value?.validate()
  submitting.value = true
  try {
    if (isEdit.value) {
      await updateClass(editingId.value, { ...form })
      ElMessage.success('修改成功')
    } else {
      await createClass({ ...form })
      ElMessage.success('新增成功')
    }
    drawerVisible.value = false
    tableRef.value?.refresh()
  } catch (e) {
    // 班号唯一冲突(409)由请求层统一展示
  } finally {
    submitting.value = false
  }
}

const removeClass = async (row) => {
  try {
    await deleteClass(row.id)
    ElMessage.success('删除成功')
  } catch (e) {
    // 已有选课/成绩由后端 409 拦截
  } finally {
    tableRef.value?.refresh()
  }
}

/** "查看"跳转成绩中心(带 classId query,M5 成绩录入按班级展开) */
const gotoScores = (row) => {
  router.push({ path: '/score/center', query: { classId: row.id } })
}
</script>

<template>
  <div class="classes-page">
    <CrudTable
      ref="tableRef"
      :columns="columns"
      :searches="searches"
      :fetch="fetchPage"
      action-width="210"
    >
      <template #toolbar>
        <!-- 按钮级权限码:class:create(plan §5.1) -->
        <el-button v-permission="'class:create'" type="primary" @click="openCreate">新增教学班</el-button>
      </template>

      <template #col-enrolledCount="{ row }">
        <span :class="{ 'seat-full': seatFull(row) }">{{ seatText(row) }}</span>
      </template>

      <template #col-status="{ row }">
        <el-tag :type="statusTag(row).type" size="small">{{ statusTag(row).text }}</el-tag>
      </template>

      <template #actions="{ row }">
        <!-- 本页写操作按钮:class:update / class:delete;查看免写码(导航) -->
        <el-button link type="primary" @click="gotoScores(row)">查看</el-button>
        <el-button v-permission="'class:update'" link type="primary" @click="openEdit(row)">编辑</el-button>
        <el-popconfirm
          title="确认删除该教学班？"
          confirm-button-text="删除"
          cancel-button-text="取消"
          confirm-button-type="danger"
          @confirm="removeClass(row)"
        >
          <template #reference>
            <el-button v-permission="'class:delete'" link type="danger">删除</el-button>
          </template>
        </el-popconfirm>
      </template>
    </CrudTable>

    <!-- 新增/编辑抽屉:课程/教师下拉(选项来自列表接口) -->
    <el-drawer
      v-model="drawerVisible"
      :title="isEdit ? '编辑教学班' : '新增教学班'"
      size="440px"
      :close-on-click-modal="false"
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-width="88px">
        <el-form-item label="教学班号" prop="classNo">
          <el-input v-model="form.classNo" placeholder="唯一,如 CLASS001" />
        </el-form-item>
        <el-form-item label="教学班名称" prop="name">
          <el-input v-model="form.name" placeholder="如 CS101-01 班" />
        </el-form-item>
        <el-form-item label="课程" prop="courseId">
          <el-select v-model="form.courseId" filterable placeholder="请选择课程" style="width: 100%">
            <el-option
              v-for="course in courseOptions"
              :key="course.id"
              :label="`${course.name}(${course.cno || course.id})`"
              :value="course.id"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="教师" prop="teacherId">
          <el-select v-model="form.teacherId" filterable placeholder="请选择教师" style="width: 100%">
            <el-option
              v-for="teacher in teacherOptions"
              :key="teacher.id"
              :label="`${teacher.name}(${teacher.tno || teacher.id})`"
              :value="teacher.id"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="学期" prop="term">
          <el-input v-model="form.term" placeholder="如 2025-2026-1" />
        </el-form-item>
        <el-form-item label="容量" prop="capacity">
          <el-input-number v-model="form.capacity" :min="1" :max="500" :precision="0" />
        </el-form-item>
        <el-form-item label="状态" prop="status">
          <el-radio-group v-model="form.status">
            <el-radio :value="1">开课中</el-radio>
            <el-radio :value="0">已结课</el-radio>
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
/* 满员行提示色:用语义变量兼容深浅主题 */
.seat-full {
  color: var(--el-color-danger);
  font-weight: 600;
}
</style>
