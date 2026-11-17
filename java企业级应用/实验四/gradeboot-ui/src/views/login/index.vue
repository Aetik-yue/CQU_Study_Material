<script setup>
import { reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'

// M0 登录表单壳:仅静态布局与占位交互。
// M2 扩展点:验证码图(GET /api/auth/captcha,点击刷新) + 调 POST /api/auth/login
// + 登录失败提示(423 显示锁定剩余分钟)。
const loading = ref(false)
const form = reactive({
  username: '',
  password: ''
})

// 模拟后端延迟(毫秒):让按钮 loading 态可见,M2 接真实接口后删除
const MOCK_LATENCY_MS = 300

const handleLogin = async () => {
  // TODO(M2): 走 api/request.js 调 POST /api/auth/login,成功后 token 写入 stores/auth 并跳转首页;
  // 真实接口请在 try/catch/finally 中处理,保证异常路径也复位 loading
  loading.value = true
  // 300ms 模拟后端响应,演示 loading 的真实异步复位
  await new Promise((resolve) => setTimeout(resolve, MOCK_LATENCY_MS))
  loading.value = false
  ElMessage.info('演示提示:登录接口将在 M2 阶段接入,当前为 M0 表单壳。')
}
</script>

<template>
  <div class="login-container">
    <el-card class="login-card" shadow="always">
      <template #header>
        <h2 class="login-title">学生成绩管理系统</h2>
      </template>
      <el-form :model="form" label-width="60px" @submit.prevent>
        <el-form-item label="用户名">
          <el-input v-model="form.username" placeholder="请输入用户名" clearable />
        </el-form-item>
        <el-form-item label="密码">
          <el-input v-model="form.password" type="password" placeholder="请输入密码" show-password />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" class="login-btn" :loading="loading" @click="handleLogin">
            登 录
          </el-button>
        </el-form-item>
      </el-form>
    </el-card>
  </div>
</template>

<style scoped>
.login-container {
  display: flex;
  align-items: center;
  justify-content: center;
  height: 100vh;
  background: linear-gradient(135deg, #1f3b73 0%, #2f5fac 100%);
}

.login-card {
  width: 380px;
}

.login-title {
  margin: 0;
  text-align: center;
  font-size: 20px;
  font-weight: 600;
  color: #303133;
}

.login-btn {
  width: 100%;
}
</style>
