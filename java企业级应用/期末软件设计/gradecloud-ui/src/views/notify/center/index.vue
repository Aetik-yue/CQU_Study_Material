<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { useNotifyStore } from '@/stores/notify'
import { formatDateTime } from '@/utils/datetime'

/**
 * 通知中心(M7,implement.md M7.2,notify:view):
 * 站内通知列表(分页)+ 单条已读 / 全部已读 + 未读数标题 + 空态。
 * - 数据与未读红点唯一权威值在 stores/notify.js:本页只驱动分页参数,
 *   列表/未读数/已读操作全部走 store,不另持请求(SSE 到达时 store 会
 *   自动刷新列表首页,见 store connectSse 内路由判定);
 * - 未读行加粗 + 标题左侧圆点(row-class-name + 标题插槽),已读正常字重;
 * - 单条已读:store 内本地行即时置已读 + 未读 --;全部已读二次确认后清零。
 */

const notify = useNotifyStore()

// ---------- 分页(本地页码驱动 store.fetchPage;store.page 回写同步) ----------
// SSE 推送到达时 store 会自动 fetchPage({page:1}),store.page 回写经 watch
// 同步到本地页码,避免"列表已是第 1 页、分页器仍停在第 N 页"的观感错位。
const page = ref(notify.page)
const size = ref(notify.size)
const loading = ref(false)

watch(
  () => notify.page,
  (value) => {
    page.value = value
  }
)

const load = async () => {
  loading.value = true
  try {
    await notify.fetchPage({ page: page.value, size: size.value })
  } catch (e) {
    // 失败提示由请求层统一处理;保持原列表
  } finally {
    loading.value = false
  }
}

const onPageChange = () => load()
const onSizeChange = () => {
  page.value = 1
  load()
}

onMounted(load)

// ---------- 已读操作 ----------
const markingId = ref(null)
const markingAll = ref(false)

/** 单条已读:store 本地置已读 + 未读 --(服务端值由 60s 轮询对账兜底) */
const handleMarkRead = async (row) => {
  if (Number(row.isRead) === 1) return
  markingId.value = row.id
  try {
    await notify.markRead(row.id)
  } catch (e) {
    // 失败提示由请求层统一处理
  } finally {
    markingId.value = null
  }
}

/** 全部已读:二次确认(不可逆批量操作),成功后未读清零、列表行即时置已读 */
const handleMarkAllRead = async () => {
  try {
    await ElMessageBox.confirm('将把本账号全部通知标记为已读，确认？', '全部已读', {
      type: 'warning',
      confirmButtonText: '全部已读',
      cancelButtonText: '取消'
    })
  } catch (e) {
    return // 取消
  }
  markingAll.value = true
  try {
    await notify.markAllRead()
    ElMessage.success('已全部标记为已读')
  } catch (e) {
    // 失败提示由请求层统一处理
  } finally {
    markingAll.value = false
  }
}

// ---------- 呈现 ----------
const isUnread = (row) => Number(row?.isRead) !== 1

/** 未读行加粗(el-table row-class-name,作用于整行 td,字重继承) */
const rowClassName = ({ row }) => (isUnread(row) ? 'is-unread' : '')

/** 类型 tag:SCORE 成绩 / TASK 任务 / WARN 预警 / SYSTEM 系统(与 store toast 映射同源) */
const typeTag = (row) => notify.typeMeta(row?.type)

const unreadCount = computed(() => notify.unread)
</script>

<template>
  <div class="notify-center-page">
    <el-card shadow="never">
      <!-- 标题行:未读数 + 全部已读(无未读时禁用) -->
      <div class="notify-header">
        <div class="notify-title">
          <span class="title-text">通知中心</span>
          <el-tag v-if="unreadCount > 0" type="danger" size="small" effect="dark" round>
            {{ unreadCount }} 条未读
          </el-tag>
          <span v-else class="all-read-text">全部已读</span>
        </div>
        <el-button
          type="primary"
          plain
          size="small"
          :disabled="unreadCount === 0"
          :loading="markingAll"
          @click="handleMarkAllRead"
        >
          全部已读
        </el-button>
      </div>

      <!-- 通知列表:未读加粗 + 标题左点;SSE 到达时 store 自动刷新首页 -->
      <el-table
        v-loading="loading"
        :data="notify.list"
        :row-class-name="rowClassName"
        stripe
        border
      >
        <el-table-column label="标题" min-width="220" show-overflow-tooltip>
          <template #default="{ row }">
            <span class="title-cell">
              <i v-if="isUnread(row)" class="unread-dot" />
              <span class="title-label">{{ row.title || '-' }}</span>
            </span>
          </template>
        </el-table-column>
        <el-table-column prop="content" label="内容" min-width="280" show-overflow-tooltip />
        <el-table-column label="类型" width="96" align="center">
          <template #default="{ row }">
            <el-tag :type="typeTag(row).type" size="small">{{ typeTag(row).text }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="96" align="center">
          <template #default="{ row }">
            <el-tag v-if="isUnread(row)" type="danger" size="small" effect="plain">未读</el-tag>
            <el-tag v-else type="info" size="small" effect="plain">已读</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="时间" width="150" align="center">
          <template #default="{ row }">{{ formatDateTime(row.createdAt) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="110" align="center" fixed="right">
          <template #default="{ row }">
            <el-button
              v-if="isUnread(row)"
              link
              type="primary"
              :loading="markingId === row.id"
              @click="handleMarkRead(row)"
            >
              标记已读
            </el-button>
            <span v-else class="read-text">—</span>
          </template>
        </el-table-column>
        <template #empty>
          <el-empty description="暂无通知" :image-size="80" />
        </template>
      </el-table>

      <!-- 分页器:total 取 store(后端 PageResult.total) -->
      <div class="notify-pager">
        <el-pagination
          v-model:current-page="page"
          v-model:page-size="size"
          :total="notify.total"
          :page-sizes="[10, 20, 50]"
          layout="total, sizes, prev, pager, next, jumper"
          background
          @current-change="onPageChange"
          @size-change="onSizeChange"
        />
      </div>
    </el-card>
  </div>
</template>

<style scoped>
.notify-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 14px;
}

.notify-title {
  display: flex;
  align-items: center;
  gap: 10px;
}

.title-text {
  font-size: 16px;
  font-weight: 600;
  color: var(--el-text-color-primary);
}

.all-read-text {
  font-size: 13px;
  color: var(--el-text-color-secondary);
}

/* 未读行:整行加粗(el-table row-class-name,字重经 td 继承) */
.notify-center-page :deep(.is-unread td) {
  font-weight: 600;
}

.title-cell {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
}

/* 未读左点(标题行内,不占列宽;M10:红色脉冲呼吸) */
.unread-dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background-color: var(--el-color-danger);
  flex-shrink: 0;
  animation: gb-pulse 2s ease-out infinite;
}

.title-label {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.read-text {
  color: var(--el-text-color-placeholder);
}

.notify-pager {
  display: flex;
  justify-content: flex-end;
  margin-top: 14px;
}
</style>
