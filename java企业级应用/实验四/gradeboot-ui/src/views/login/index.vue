<script setup>
import { onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { Lock, Picture, User } from '@element-plus/icons-vue'
import { useAuthStore } from '@/stores/auth'
import { usePermissionStore } from '@/stores/permission'
import { captcha as captchaApi } from '@/api/auth'
import ParticleField from '@/components/ParticleField.vue'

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
    <!-- 极光背景:三层渐变光斑漂移 + 粒子网络(纯装饰层,pointer-events 均不拦截) -->
    <div class="aurora aurora-1" />
    <div class="aurora aurora-2" />
    <div class="aurora aurora-3" />
    <ParticleField />

    <main class="login-glass">
      <!-- 品牌:渐变徽标 + 标题 + 英文副题 -->
      <div class="brand">
        <div class="brand-mark">🎓</div>
        <h1 class="brand-title">学生成绩管理系统</h1>
        <p class="brand-sub">GRADEBOOK · SPRINGBOOT + VUE3 前后端分离</p>
      </div>

      <el-input
        v-model="form.username"
        class="login-input"
        placeholder="请输入用户名"
        :prefix-icon="User"
        size="large"
        clearable
        autocomplete="username"
        @keyup.enter="handleLogin"
      />
      <el-input
        v-model="form.password"
        class="login-input"
        type="password"
        placeholder="请输入密码"
        :prefix-icon="Lock"
        size="large"
        show-password
        autocomplete="current-password"
        @keyup.enter="handleLogin"
      />
      <div v-if="captchaEnabled" class="captcha-row">
        <el-input
          v-model="form.code"
          class="captcha-input"
          placeholder="请输入验证码"
          :prefix-icon="Picture"
          size="large"
          maxlength="4"
          clearable
          @keyup.enter="handleLogin"
        />
        <img
          v-if="captchaImage"
          :src="captchaImage"
          class="captcha-img"
          alt="验证码"
          title="点击刷新验证码"
          @click="loadCaptcha"
        />
      </div>

      <el-button type="primary" class="login-btn" size="large" :loading="loading" @click="handleLogin">
        <span class="btn-shine" aria-hidden="true" />
        <span class="btn-label">登 录</span>
      </el-button>

      <!-- 401 等业务错误:表单下方红色提示(动画滑入) -->
      <transition name="error-pop">
        <div v-if="errorMsg" class="form-error">{{ errorMsg }}</div>
      </transition>

      <!-- 特性胶囊:呼应系统三大特色,纯展示 -->
      <div class="feature-row">
        <span class="feature-pill">三级鉴权 RBAC</span>
        <span class="feature-pill">SSE 实时通知</span>
        <span class="feature-pill">Excel 导入导出</span>
      </div>
    </main>

    <footer class="login-footer">Java 企业级应用 · 实验四 · 20240395 严浩睿</footer>
  </div>
</template>

<style scoped>
/* 自持深色舞台:不随 html.dark 切换(登录页固定夜景,保证观感稳定) */
.login-container {
  position: relative;
  display: flex;
  align-items: center;
  justify-content: center;
  height: 100vh;
  overflow: hidden;
  background:
    radial-gradient(1200px 560px at 78% 8%, rgba(99, 102, 241, 0.22), transparent 60%),
    radial-gradient(900px 480px at 12% 82%, rgba(34, 211, 238, 0.12), transparent 58%),
    linear-gradient(160deg, #0b1226 0%, #101a35 52%, #0a1122 100%);
}

/* 极光光斑:大尺寸模糊渐变,gb-float 漂移(周期错开) */
.aurora {
  position: absolute;
  border-radius: 50%;
  filter: blur(90px);
  opacity: 0.55;
  pointer-events: none;
  animation: gb-float 14s ease-in-out infinite;
}

.aurora-1 {
  width: 460px;
  height: 460px;
  top: -120px;
  right: -80px;
  background: radial-gradient(circle, rgba(99, 102, 241, 0.55), transparent 68%);
}

.aurora-2 {
  width: 380px;
  height: 380px;
  bottom: -110px;
  left: -70px;
  background: radial-gradient(circle, rgba(34, 211, 238, 0.4), transparent 66%);
  animation-duration: 18s;
  animation-delay: -6s;
}

.aurora-3 {
  width: 300px;
  height: 300px;
  top: 46%;
  left: 58%;
  background: radial-gradient(circle, rgba(139, 92, 246, 0.4), transparent 66%);
  animation-duration: 16s;
  animation-delay: -11s;
}

/* 玻璃拟态卡片:半透明 + 背景模糊 + 细描边 */
.login-glass {
  position: relative;
  z-index: 2;
  width: 400px;
  max-width: calc(100vw - 32px);
  padding: 34px 32px 26px;
  border-radius: 20px;
  background: rgba(13, 22, 45, 0.58);
  border: 1px solid rgba(148, 163, 184, 0.22);
  box-shadow:
    0 24px 70px -18px rgba(2, 6, 23, 0.85),
    inset 0 1px 0 rgba(255, 255, 255, 0.08);
  backdrop-filter: blur(18px) saturate(150%);
  -webkit-backdrop-filter: blur(18px) saturate(150%);
  animation: gb-fade-up 0.5s var(--gb-ease) both;
}

.brand {
  margin-bottom: 24px;
  text-align: center;
}

.brand-mark {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 56px;
  height: 56px;
  margin-bottom: 12px;
  border-radius: 18px;
  font-size: 28px;
  background: var(--gb-grad-brand);
  box-shadow: 0 10px 28px -6px rgba(99, 102, 241, 0.6);
  animation: gb-pop 0.55s var(--gb-ease) both;
}

.brand-title {
  margin: 0;
  font-size: 22px;
  font-weight: 700;
  letter-spacing: 1px;
  color: #f8fafc;
}

.brand-sub {
  margin: 8px 0 0;
  font-size: 11px;
  letter-spacing: 2.5px;
  color: rgba(148, 163, 184, 0.75);
}

/* 输入:半透明底 + 品牌聚焦光晕(全局光晕之上再调底色) */
.login-input {
  margin-bottom: 6px;
}

.login-glass :deep(.el-input__wrapper) {
  background: rgba(30, 41, 59, 0.55);
  box-shadow: 0 0 0 1px rgba(148, 163, 184, 0.2) inset;
  border-radius: 10px;
}

.login-glass :deep(.el-input__wrapper.is-focus) {
  box-shadow:
    0 0 0 1px #7b7df3 inset,
    0 0 0 3px rgba(123, 125, 243, 0.18);
}

.login-glass :deep(.el-input__inner) {
  color: #e2e8f0;
}

.login-glass :deep(.el-input__inner::placeholder) {
  color: rgba(148, 163, 184, 0.6);
}

.login-glass :deep(.el-input__prefix),
.login-glass :deep(.el-input__suffix) {
  color: rgba(148, 163, 184, 0.75);
}

/* 验证码行:输入 + 右侧图(契约类 captcha-img 保留) */
.captcha-row {
  display: flex;
  align-items: center;
  gap: 10px;
  width: 100%;
  margin-top: 4px;
}

.captcha-row .captcha-input {
  flex: 1;
}

.captcha-img {
  height: 40px;
  border-radius: 8px;
  border: 1px solid rgba(148, 163, 184, 0.28);
  cursor: pointer;
  transition: transform 0.2s var(--gb-ease);
}

.captcha-img:hover {
  transform: scale(1.03);
}

/* 登录按钮:全局品牌渐变之上加扫光与箭头 */
.login-btn {
  position: relative;
  width: 100%;
  height: 44px;
  margin-top: 16px;
  font-size: 15px;
  letter-spacing: 6px;
  overflow: hidden;
}

.btn-label {
  margin-left: -6px; /* 抵消 letter-spacing 尾部空隙,视觉居中 */
}

.btn-shine {
  position: absolute;
  top: 0;
  bottom: 0;
  width: 40%;
  background: linear-gradient(
    90deg,
    transparent,
    rgba(255, 255, 255, 0.28),
    transparent
  );
  animation: gb-shine 3.2s ease-in-out infinite;
  pointer-events: none;
}

/* 错误提示滑入 */
.form-error {
  margin-top: 12px;
  padding: 8px 12px;
  color: #fca5a5;
  font-size: 13px;
  text-align: center;
  border-radius: 8px;
  background: rgba(239, 68, 68, 0.12);
  border: 1px solid rgba(239, 68, 68, 0.3);
}

.error-pop-enter-active {
  animation: gb-fade-up 0.25s ease both;
}

.error-pop-leave-active {
  transition: opacity 0.15s ease;
}

.error-pop-leave-to {
  opacity: 0;
}

/* 特性胶囊 */
.feature-row {
  display: flex;
  justify-content: center;
  gap: 8px;
  margin-top: 20px;
  flex-wrap: wrap;
}

.feature-pill {
  padding: 4px 12px;
  border-radius: 999px;
  font-size: 12px;
  color: rgba(199, 210, 254, 0.85);
  background: rgba(99, 102, 241, 0.14);
  border: 1px solid rgba(99, 102, 241, 0.32);
}

/* 页脚落款 */
.login-footer {
  position: absolute;
  bottom: 18px;
  left: 0;
  right: 0;
  z-index: 2;
  text-align: center;
  font-size: 12px;
  letter-spacing: 1px;
  color: rgba(148, 163, 184, 0.5);
}
</style>
