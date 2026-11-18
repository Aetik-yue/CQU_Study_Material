<script setup>
import { onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useAuthStore } from '@/stores/auth'
import { usePermissionStore } from '@/stores/permission'
import { captcha as captchaApi } from '@/api/auth'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()

const loading = ref(false)
// 表单下方红色错误提示(401 用户名/密码/验证码错误等;423 走 ElMessage 弹锁定分钟)
const errorMsg = ref('')
// 验证码开关与图形(base64 dataURL):后端返回 enabled:false 时隐藏验证码行
const captchaEnabled = ref(false)
const captchaImage = ref('')

const form = reactive({
  username: '',
  password: '',
  cid: '',
  code: ''
})

/** 拉取/刷新验证码(GET /api/auth/captcha);失败时静默降级为无验证码模式 */
const loadCaptcha = async () => {
  try {
    const data = await captchaApi()
    captchaEnabled.value = Boolean(data?.enabled)
    captchaImage.value = data?.image || ''
    form.cid = data?.cid || ''
    form.code = ''
  } catch (e) {
    // 验证码服务不可用:隐藏验证码行,登录时由后端判定
    captchaEnabled.value = false
    captchaImage.value = ''
  }
}

/** 提交登录 */
const handleLogin = async () => {
  errorMsg.value = ''
  if (!form.username.trim() || !form.password) {
    errorMsg.value = '请输入用户名和密码'
    return
  }
  if (captchaEnabled.value && !form.code) {
    errorMsg.value = '请输入验证码'
    return
  }
  loading.value = true
  try {
    const payload = { username: form.username.trim(), password: form.password }
    if (captchaEnabled.value) {
      payload.cid = form.cid
      payload.code = form.code
    }
    const meData = await auth.login(payload)
    // 截图实测缺陷 2 防御层:login 动作内已同步拉取 me(菜单水合完成),
    // 此处先确保动态路由生成(ensureRoutes 幂等且同步,返回即就绪)再 push——
    // 登录主路径不依赖守卫的"生成路由→重定向"补偿,redirect 回跳直达真实页面。
    // (auth store 内不静态引用 router:auth store <-> router 循环依赖,
    //  见 stores/auth.js 跨标签同步的惰性 import 说明;登录页本就用 router,故收在此)
    usePermissionStore().ensureRoutes(router)
    ElMessage.success('欢迎回来，' + (meData?.user?.realName || payload.username))
    // 登录后首屏:携带 redirect 回跳;否则走 '/' 的角色差异化重定向
    // (有 /dashboard 菜单进仪表盘,否则进用户第一个菜单)
    const redirect = route.query.redirect
    const target = typeof redirect === 'string' && redirect.startsWith('/') ? redirect : '/'
    router.push(target)
  } catch (e) {
    if (e?.code === 423) {
      // 锁定:message 含剩余分钟,直接弹出
      ElMessage.error(e?.message || '账号已被锁定，请稍后再试')
      loadCaptcha()
    } else {
      // 401(用户名/密码/验证码错误)等:表单下方红色提示;验证码错误自动刷新验证码
      errorMsg.value = e?.message || '登录失败，请稍后重试'
      loadCaptcha()
    }
  } finally {
    loading.value = false
  }
}

onMounted(loadCaptcha)
</script>

<template>
  <div class="login-container">
    <el-card class="login-card" shadow="always">
      <template #header>
        <h2 class="login-title">学生成绩管理系统</h2>
      </template>
      <el-form :model="form" label-width="60px" @submit.prevent>
        <el-form-item label="用户名">
          <el-input v-model="form.username" placeholder="请输入用户名" clearable @keyup.enter="handleLogin" />
        </el-form-item>
        <el-form-item label="密码">
          <el-input v-model="form.password" type="password" placeholder="请输入密码" show-password @keyup.enter="handleLogin" />
        </el-form-item>
        <el-form-item v-if="captchaEnabled" label="验证码">
          <div class="captcha-row">
            <el-input v-model="form.code" placeholder="请输入验证码" maxlength="4" clearable @keyup.enter="handleLogin" />
            <img
              v-if="captchaImage"
              :src="captchaImage"
              class="captcha-img"
              alt="验证码"
              title="点击刷新验证码"
              @click="loadCaptcha"
            />
          </div>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" class="login-btn" :loading="loading" @click="handleLogin">
            登 录
          </el-button>
        </el-form-item>
      </el-form>
      <!-- 401 等业务错误:表单下方红色提示 -->
      <div v-if="errorMsg" class="form-error">{{ errorMsg }}</div>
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
  width: 400px;
}

.login-title {
  margin: 0;
  text-align: center;
  font-size: 20px;
  font-weight: 600;
  color: #303133;
}

.captcha-row {
  display: flex;
  align-items: center;
  gap: 10px;
  width: 100%;
}

.captcha-row .el-input {
  flex: 1;
}

.captcha-img {
  height: 32px;
  border-radius: 4px;
  border: 1px solid #dcdfe6;
  cursor: pointer;
}

.login-btn {
  width: 100%;
}

.form-error {
  margin-top: -6px;
  padding-bottom: 6px;
  color: #f56c6c;
  font-size: 13px;
  text-align: center;
}
</style>
