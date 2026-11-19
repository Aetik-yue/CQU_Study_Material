<script setup>
import { computed, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { useAuthStore } from '@/stores/auth'
import CrudTable from '@/components/CrudTable.vue'
import { listSelects, mySelects, listAvailableClasses, selectClass, dropClass } from '@/api/biz'

/**
 * 业务管理-选课页(M4,双视图按角色切换):
 * - STUDENT 视图:可选教学班卡片(el-card 网格,余量 badge)+ 本人已选列表(退课按钮)。
 *   数据源 GET /api/selects/available(字段与后端 AvailableClassVO 对齐,评审整改 A2/A3:
 *   余量 = capacity - enrolledCount,两字段均已是数值,坑 25,数值运算安全);
 *   已选列表 GET /api/selects/mine(SelectVO);
 *   选课/退课按钮 v-permission="select:select / select:drop"(按钮级双登记)。
 * - ADMIN/TEACHER 视图:选课记录表格(学生/课程/教学班/时间,只读分页;
 *   学号列读 SelectVO.studentSno,评审整改 A3 对齐)。
 *   页面访问由菜单级 + URL 级 select:list 控制;记录表格无写按钮故不挂 v-permission。
 * 容量满/重复选课/退课成绩已发布:后端 409 统一 message 展示,catch 后刷新两个视图
 * 保持余量与已选列表一致(冲突后刷新列表纪律)。
 */

const auth = useAuthStore()

// 角色判定:纯 STUDENT(不含 ADMIN/TEACHER)走学生视图;其余走管理视图
// (管理员兼任学生角色时以管理能力优先)
const roles = computed(() => (Array.isArray(auth.user?.roles) ? auth.user.roles.map(String) : []))
const isStudentView = computed(
  () =>
    roles.value.includes('STUDENT') &&
    !roles.value.includes('ADMIN') &&
    !roles.value.includes('TEACHER')
)

// ==================== STUDENT 视图:班级卡片 + 已选列表 ====================
const cardLoading = ref(false)
const selectedLoading = ref(false)
const availableClasses = ref([])
const mySelectList = ref([])
/** 本人已选的 classId 集合:卡片"已选"态判断(防御字段口径 classId/id) */
const selectedClassIds = computed(() => {
  const ids = new Set()
  for (const item of mySelectList.value) {
    const id = item?.classId ?? item?.id
    if (id != null) ids.add(String(id))
  }
  return ids
})
const isSelected = (cls) => selectedClassIds.value.has(String(cls?.id))

/** 余量 = 容量 - 已选人数(数值运算安全,负数裁 0;字段对齐后端 enrolledCount) */
const remainOf = (cls) => {
  const remain = Number(cls?.capacity) - Number(cls?.enrolledCount)
  return Number.isNaN(remain) ? null : Math.max(0, remain)
}

/** 余量 badge 语义色:无余量 danger / 紧张(<=5) warning / 充足 success */
const remainTag = (cls) => {
  const remain = remainOf(cls)
  if (remain === null) return { text: '余量未知', type: 'info' }
  if (remain === 0) return { text: '已满员', type: 'danger' }
  if (remain <= 5) return { text: `余量 ${remain}`, type: 'warning' }
  return { text: `余量 ${remain}`, type: 'success' }
}

/** 容量进度条百分比(M10):enrolledCount/capacity,容量非法时 0(与余量同数值口径) */
const percentOf = (cls) => {
  const capacity = Number(cls?.capacity)
  if (!capacity || capacity <= 0) return 0
  return Math.min(100, Math.round((Number(cls?.enrolledCount) / capacity) * 100))
}

/** 进度条颜色随余量语义(M11 公文色):满员朱砂 / 紧张金 / 充足藏青 */
const progressColorOf = (cls) => {
  const remain = remainOf(cls)
  if (remain === 0) return '#a2352c'
  if (remain != null && remain <= 5) return '#a98b2f'
  return '#16233c'
}

/** 刷新学生视图两个数据源(选课/退课/冲突后统一走此收口) */
const loadStudentView = async () => {
  cardLoading.value = true
  selectedLoading.value = true
  const jobs = [
    listAvailableClasses()
      .then((data) => {
        availableClasses.value = Array.isArray(data) ? data : data?.records || []
      })
      .catch(() => {}),
    mySelects()
      .then((data) => {
        mySelectList.value = Array.isArray(data) ? data : data?.records || []
      })
      .catch(() => {})
  ]
  await Promise.all(jobs)
  cardLoading.value = false
  selectedLoading.value = false
}

const doSelect = async (cls) => {
  try {
    await selectClass(cls.id)
    ElMessage.success('选课成功')
  } catch (e) {
    // 容量满/重复选课(409):message 已统一展示
  } finally {
    loadStudentView()
  }
}

const doDrop = async (item) => {
  const classId = item?.classId ?? item?.id
  try {
    await dropClass(classId)
    ElMessage.success('退课成功')
  } catch (e) {
    // 该班成绩已发布等业务拦截(409):message 已统一展示
  } finally {
    loadStudentView()
  }
}

// ==================== ADMIN/TEACHER 视图:选课记录表格 ====================
const columns = [
  { prop: 'id', label: 'ID', width: 72, align: 'center' },
  { prop: 'studentName', label: '学生', minWidth: 110 },
  { prop: 'studentSno', label: '学号', minWidth: 130 },
  { prop: 'courseName', label: '课程', minWidth: 150, showOverflowTooltip: true },
  { prop: 'classNo', label: '教学班号', minWidth: 120 },
  { prop: 'className', label: '教学班', minWidth: 130, showOverflowTooltip: true },
  { prop: 'createdAt', label: '选课时间', width: 168, align: 'center' }
]
const searches = [{ key: 'keyword', label: '关键字', placeholder: '学生 / 课程 / 教学班' }]
const tableRef = ref(null)
const fetchPage = (params) => listSelects(params)

// 学生视图挂载即加载;管理视图由 CrudTable 自行加载
onMounted(() => {
  if (isStudentView.value) loadStudentView()
})
</script>

<template>
  <div class="selects-page">
    <!-- ==================== STUDENT 视图 ==================== -->
    <template v-if="isStudentView">
      <!-- 可选教学班卡片网格 -->
      <el-card shadow="never" class="select-card-block" v-loading="cardLoading">
        <template #header>
          <div class="block-header">
            <span>可选教学班</span>
            <el-button link type="primary" @click="loadStudentView">刷新</el-button>
          </div>
        </template>
        <el-row :gutter="14">
          <el-col v-for="cls in availableClasses" :key="cls.id" :xs="24" :sm="12" :md="8" :lg="6">
            <el-card shadow="hover" class="class-card">
              <div class="class-card__title">{{ cls.courseName || cls.name || '-' }}</div>
              <!-- 容量进度条(M10):颜色随余量语义(满员红/紧张琥珀/充足品牌色) -->
              <el-progress
                class="card-progress"
                :percentage="percentOf(cls)"
                :show-text="false"
                :stroke-width="6"
                :color="progressColorOf(cls)"
              />
              <div class="class-card__row">教学班:{{ cls.name || cls.classNo || '-' }}</div>
              <div class="class-card__row">教师:{{ cls.teacherName || '-' }}</div>
              <div class="class-card__row">
                学期:{{ cls.term || '-' }}
                <span class="class-card__seat">已选 {{ cls.enrolledCount ?? '-' }}/{{ cls.capacity ?? '-' }}</span>
              </div>
              <div class="class-card__foot">
                <el-badge :is-dot="false" class="remain-badge">
                  <el-tag :type="remainTag(cls).type" size="small">{{ remainTag(cls).text }}</el-tag>
                </el-badge>
                <!-- 选课按钮:select:select(plan §5.1);已选/满员禁用 -->
                <el-button
                  v-permission="'select:select'"
                  type="primary"
                  size="small"
                  :disabled="isSelected(cls) || remainOf(cls) === 0"
                  @click="doSelect(cls)"
                >
                  {{ isSelected(cls) ? '已选' : '选课' }}
                </el-button>
              </div>
            </el-card>
          </el-col>
        </el-row>
        <el-empty v-if="!cardLoading && !availableClasses.length" description="暂无可选教学班" :image-size="80" />
      </el-card>

      <!-- 本人已选列表 -->
      <el-card shadow="never" class="select-card-block" v-loading="selectedLoading">
        <template #header>
          <span>我的已选课程</span>
        </template>
        <el-table :data="mySelectList" stripe border>
          <el-table-column prop="courseName" label="课程" min-width="150" />
          <el-table-column prop="classNo" label="教学班号" min-width="120" />
          <el-table-column prop="className" label="教学班" min-width="130" />
          <el-table-column prop="teacherName" label="教师" width="100" />
          <el-table-column prop="createdAt" label="选课时间" width="168" align="center" />
          <el-table-column label="操作" width="100" align="center">
            <template #default="{ row }">
              <el-popconfirm
                title="确认退选该课程？(成绩已发布的教学班不可退)"
                confirm-button-text="退课"
                cancel-button-text="取消"
                confirm-button-type="danger"
                @confirm="doDrop(row)"
              >
                <template #reference>
                  <el-button v-permission="'select:drop'" link type="danger">退课</el-button>
                </template>
              </el-popconfirm>
            </template>
          </el-table-column>
          <template #empty>
            <el-empty description="暂无选课记录" :image-size="80" />
          </template>
        </el-table>
      </el-card>
    </template>

    <!-- ==================== ADMIN/TEACHER 视图:选课记录表格 ==================== -->
    <template v-else>
      <CrudTable ref="tableRef" :columns="columns" :searches="searches" :fetch="fetchPage" />
    </template>
  </div>
</template>

<style scoped>
.select-card-block {
  margin-bottom: 16px;
}

.block-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.class-card {
  position: relative;
  margin-bottom: 14px;
  overflow: hidden;
}

/* 卡片顶部金色线(M11 学籍公文) */
.class-card::before {
  content: '';
  position: absolute;
  left: 0;
  top: 0;
  right: 0;
  height: 3px;
  background: var(--gb-gold);
}

.class-card__title {
  margin-bottom: 8px;
  font-size: 15px;
  font-weight: 600;
  color: var(--el-text-color-primary);
}

.card-progress {
  margin-bottom: 10px;
}

.card-progress :deep(.el-progress-bar__outer) {
  border-radius: 999px;
}

.class-card__row {
  margin-bottom: 4px;
  font-size: 13px;
  color: var(--el-text-color-regular);
}

.class-card__seat {
  float: right;
  color: var(--el-text-color-secondary);
}

.class-card__foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-top: 10px;
}

.remain-badge {
  display: inline-flex;
}
</style>
