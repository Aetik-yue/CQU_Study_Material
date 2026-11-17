<script setup>
import { computed } from 'vue'
import { useAuthStore } from '@/stores/auth'

// TODO(M7): Dashboard 将按 implement.md M7.3 重做——GET /api/dashboard/stats 按角色裁剪
// (ADMIN:全库计数+今日审计+任务脉动;TEACHER:任教班计数+待发布;STUDENT:选课数+GPA+未读),
// 页面加 ECharts 近 7 日审计折线。M2 为欢迎占位页:仅展示用户/角色/未读数(0 占位)。
const auth = useAuthStore()

const roleTags = computed(() => (Array.isArray(auth.user?.roles) ? auth.user.roles : []))

const SCOPE_TEXT = { ALL: '全部数据', SELF: '仅本人数据', NONE: '无数据权限' }
const scopeText = computed(() => SCOPE_TEXT[auth.user?.dataScope] || auth.user?.dataScope || '-')
</script>

<template>
  <div class="dashboard-page">
    <el-card shadow="never" class="welcome-card">
      <h2 class="welcome-title">
        欢迎回来，{{ auth.user?.realName || auth.user?.username || '同学' }}
      </h2>
      <p class="welcome-tip">M2 欢迎占位页：认证与动态路由已就绪，数据卡片将在 M7 按角色重做。</p>
    </el-card>
    <el-row :gutter="16">
      <el-col :span="8">
        <el-card shadow="hover">
          <div class="stat-item">
            <span class="stat-label">未读通知</span>
            <!-- TODO(M7): 接 SSE 后替换为 notify store 未读数(附录A 坑 16) -->
            <span class="stat-value">0</span>
          </div>
        </el-card>
      </el-col>
      <el-col :span="8">
        <el-card shadow="hover">
          <div class="stat-item">
            <span class="stat-label">当前角色</span>
            <div class="stat-tags">
              <el-tag v-for="role in roleTags" :key="role" size="small">{{ role }}</el-tag>
              <span v-if="!roleTags.length" class="stat-empty">-</span>
            </div>
          </div>
        </el-card>
      </el-col>
      <el-col :span="8">
        <el-card shadow="hover">
          <div class="stat-item">
            <span class="stat-label">数据范围</span>
            <span class="stat-text">{{ scopeText }}</span>
          </div>
        </el-card>
      </el-col>
    </el-row>
  </div>
</template>

<style scoped>
.welcome-card {
  margin-bottom: 16px;
}

.welcome-title {
  margin: 0 0 8px;
  font-size: 20px;
  color: #303133;
}

.welcome-tip {
  margin: 0;
  font-size: 13px;
  color: #909399;
}

.stat-item {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.stat-label {
  font-size: 13px;
  color: #909399;
}

.stat-value {
  font-size: 28px;
  font-weight: 600;
  color: #303133;
}

.stat-text {
  font-size: 16px;
  color: #303133;
}

.stat-tags {
  display: flex;
  align-items: center;
  gap: 6px;
  min-height: 24px;
}

.stat-empty {
  color: #c0c4cc;
}
</style>
