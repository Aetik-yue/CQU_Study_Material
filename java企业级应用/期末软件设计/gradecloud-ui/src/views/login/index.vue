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
  <!-- 学籍公文登录(M11,概念稿 concept-c):藏青底 + 金线证书内框 + 角标
       + 米色学籍卡(校徽圆章 + 下划线输入)。深浅主题下均为公文夜/日面,
       不随 html.dark 切换,保证观感稳定。 -->
  <div class="gate">
    <div class="inner">
      <span class="corner c1">REGISTRAR</span>
      <span class="corner c2">EST. 1929</span>
      <span class="corner c3">学生学籍 · 成绩档案</span>
      <span class="corner c4">二〇二五</span>

      <main class="card">
        <div class="emblem"><span>成</span></div>
        <div class="uni">重 庆 大 学</div>
        <h1 class="gb-serif">学生成绩管理系统</h1>
        <div class="sub">GRADECLOUD · SPRING CLOUD MICROSERVICES · 2026</div>

        <el-input
          v-model="form.username"
          class="frow"
          placeholder="请输入用户名"
          size="large"
          clearable
          autocomplete="username"
          @keyup.enter="handleLogin"
        />
        <el-input
          v-model="form.password"
          class="frow"
          type="password"
          placeholder="请输入密码"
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
          登 录
        </el-button>

        <transition name="error-pop">
          <div v-if="errorMsg" class="form-error">{{ errorMsg }}</div>
        </transition>

        <div class="note">
          成绩数据经 <b>三级鉴权</b> 保护 · 越权访问将被审计留痕
        </div>
      </main>
    </div>
  </div>
</template>

<style scoped>
.gate {
  min-height: 100vh;
  padding: 22px;
  background: linear-gradient(180deg, #16233c 0%, #1d2e4f 100%);
}

/* 证书内框:双金线(外 1px 实线 + 内 inset 1px 淡线),四角公文角标 */
.inner {
  position: relative;
  min-height: calc(100vh - 44px);
  border: 1px solid rgba(200, 174, 103, 0.55);
  display: flex;
  align-items: center;
  justify-content: center;
}

.inner::before {
  content: '';
  position: absolute;
  inset: 6px;
  border: 1px solid rgba(200, 174, 103, 0.28);
  pointer-events: none;
}

.corner {
  position: absolute;
  font-size: 11px;
  letter-spacing: 0.3em;
  color: #c8ae67;
  font-family: var(--gb-serif);
}

.c1 { top: 16px; left: 22px; }
.c2 { top: 16px; right: 22px; }
.c3 { bottom: 14px; left: 22px; }
.c4 { bottom: 14px; right: 22px; }

/* 米色学籍卡(全站唯一允许的投影,证书浮起感) */
.card {
  width: 460px;
  max-width: calc(100vw - 48px);
  background: #fffdf7;
  border: 1px solid #e2d9bc;
  padding: 36px 44px 30px;
  text-align: center;
  box-shadow: 0 24px 60px -20px rgba(0, 0, 0, 0.55);
  position: relative;
  animation: gb-fade-up 0.4s var(--gb-ease) both;
}

.card::before {
  content: '';
  position: absolute;
  inset: 8px;
  border: 1px solid #e4dcc4;
  pointer-events: none;
}

/* 校徽圆章:双圈 + "成" */
.emblem {
  width: 72px;
  height: 72px;
  margin: 0 auto 14px;
  border-radius: 50%;
  border: 2px solid #16233c;
  display: flex;
  align-items: center;
  justify-content: center;
  position: relative;
  animation: gb-pop 0.5s var(--gb-ease) both;
}

.emblem::before {
  content: '';
  position: absolute;
  inset: 4px;
  border-radius: 50%;
  border: 1px solid #a98b2f;
}

.emblem span {
  font-family: var(--gb-serif);
  font-size: 26px;
  font-weight: 900;
  color: #16233c;
}

.uni {
  font-size: 12px;
  letter-spacing: 0.5em;
  text-indent: 0.5em;
  color: #a98b2f;
  font-weight: 700;
}

h1 {
  font-size: 24px;
  font-weight: 900;
  letter-spacing: 0.14em;
  color: #16233c;
  margin: 8px 0 4px;
}

.sub {
  font-size: 11.5px;
  color: #7c7a6e;
  letter-spacing: 0.18em;
  margin-bottom: 26px;
}

/* 输入:下划线式(公文填写口径),聚焦转金线 */
.frow {
  margin-bottom: 18px;
}

.card :deep(.el-input__wrapper) {
  background: transparent;
  box-shadow: 0 0 0 0 #d8d0b8 inset;
  border-bottom: 1px solid #d8d0b8;
  border-radius: 0;
  padding-left: 2px;
}

.card :deep(.el-input__wrapper.is-focus) {
  box-shadow: 0 1px 0 0 #a98b2f inset;
}

.card :deep(.el-input__inner) {
  color: #22262e;
  font-size: 15px;
}

/* 验证码行(契约类 captcha-img 保留) */
.captcha-row {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 18px;
}

.captcha-row .captcha-input {
  flex: 1;
}

.captcha-img {
  height: 40px;
  border: 1px solid #d8d0b8;
  border-radius: 0;
  cursor: pointer;
  transition: transform 0.2s var(--gb-ease);
}

.captcha-img:hover {
  transform: scale(1.03);
}

/* 登录按钮:藏青底米金字(全局实心 primary 之上再定尺寸) */
.login-btn {
  width: 100%;
  height: 46px;
  margin-top: 10px;
  font-size: 15px;
}

/* 错误提示:朱砂纸条 */
.form-error {
  margin-top: 14px;
  padding: 8px 12px;
  border: 1px solid rgba(162, 53, 44, 0.4);
  background: rgba(162, 53, 44, 0.06);
  color: #a2352c;
  font-size: 13px;
}

.error-pop-enter-active {
  animation: gb-fade-up 0.22s ease both;
}

.error-pop-leave-active {
  transition: opacity 0.14s ease;
}

.error-pop-leave-to {
  opacity: 0;
}

.note {
  margin-top: 16px;
  font-size: 11px;
  color: #7c7a6e;
}

.note b {
  color: #a2352c;
  font-weight: 600;
}
</style>
