<script setup>
import { computed, reactive } from 'vue'
import { useAuthStore } from '@/stores/auth'

// TODO(M7): 个人中心实装(implement.md M7.3)——资料修改 + 修改密码
// (旧密码校验,改密后吊销全部 refresh 强制下线——安全设计点)。
// M2 仅占位:用户信息卡片 + 修改密码表单禁用态。
const auth = useAuthStore()

const user = computed(() => auth.user || {})
const roleTags = computed(() => (Array.isArray(user.value.roles) ? user.value.roles : []))

// 禁用态占位表单(M7 接 PUT 修改密码接口后启用)
const pwdForm = reactive({
  oldPassword: '',
  newPassword: '',
  confirmPassword: ''
})
</script>

<template>
  <div class="profile-page">
    <el-card shadow="never" class="profile-card">
      <template #header>
        <span>个人信息</span>
      </template>
      <div class="profile-body">
        <el-avatar :size="64" class="profile-avatar">
          {{ (user.realName || user.username || '?').slice(0, 1) }}
        </el-avatar>
        <el-descriptions :column="2" border class="profile-desc">
          <el-descriptions-item label="用户名">{{ user.username || '-' }}</el-descriptions-item>
          <el-descriptions-item label="姓名">{{ user.realName || '-' }}</el-descriptions-item>
          <el-descriptions-item label="角色">
            <el-tag v-for="role in roleTags" :key="role" size="small" class="role-tag">{{ role }}</el-tag>
            <span v-if="!roleTags.length">-</span>
          </el-descriptions-item>
          <el-descriptions-item label="数据范围">{{ user.dataScope || '-' }}</el-descriptions-item>
        </el-descriptions>
      </div>
    </el-card>
    <el-card shadow="never" class="profile-card">
      <template #header>
        <span>修改密码</span>
        <el-tag size="small" type="info" class="soon-tag">M7 实装</el-tag>
      </template>
      <!-- 占位禁用态:M7 实装(旧密码校验 + 改密后吊销全部 refresh 强制下线) -->
      <el-form :model="pwdForm" label-width="90px" disabled class="pwd-form">
        <el-form-item label="原密码">
          <el-input v-model="pwdForm.oldPassword" type="password" show-password placeholder="请输入原密码" />
        </el-form-item>
        <el-form-item label="新密码">
          <el-input v-model="pwdForm.newPassword" type="password" show-password placeholder="请输入新密码" />
        </el-form-item>
        <el-form-item label="确认新密码">
          <el-input v-model="pwdForm.confirmPassword" type="password" show-password placeholder="请再次输入新密码" />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" disabled>保存修改</el-button>
        </el-form-item>
      </el-form>
    </el-card>
  </div>
</template>

<style scoped>
.profile-card {
  margin-bottom: 16px;
}

.profile-card :deep(.el-card__header) {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.profile-body {
  display: flex;
  align-items: center;
  gap: 24px;
}

.profile-avatar {
  background-color: #409eff;
  color: #ffffff;
  font-size: 24px;
  flex-shrink: 0;
}

.profile-desc {
  flex: 1;
}

.role-tag {
  margin-right: 6px;
}

.soon-tag {
  margin-left: 8px;
}

.pwd-form {
  max-width: 420px;
}
</style>
