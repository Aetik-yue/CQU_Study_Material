<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useAuthStore } from '@/stores/auth'
import { usePermissionStore } from '@/stores/permission'
import { useNotifyStore } from '@/stores/notify'
import { getProfile, updatePassword, updateProfile } from '@/api/profile'

/**
 * 个人中心(M7,implement.md M7.3):资料修改 + 修改密码。
 * - 资料:GET /api/profile 为权威源(比 auth store 的 me 快照新),表单
 *   realName/email/phone 可编辑,username 后端只读(禁用态),保存后同步
 *   auth store 快照使头部问候语即时刷新,不重新拉 me;
 * - 改密:对话框(旧密码/新密码/确认新密码),前端校验必填 + 一致 + 6-64 位;
 *   PUT /api/profile/password 旧密码错误 400 message 由请求层统一展示;
 * - 安全设计点(implement.md M7.3):后端改密成功即 revokeAllByUser 吊销
 *   全部 refresh + removeByUser 驱逐该账号 SSE 连接——前端收到成功后
 *   必须先显式 closeSse 关通知流(坑 16 前端半边,与后端驱逐双保险),
 *   再本地登出(清 store + 移除动态路由)回登录页,绝不继续用旧会话发请求
 *   (旧 refresh 已失效,再用必 401 走强制重登,体验断裂)。
 */

const router = useRouter()
const auth = useAuthStore()
const permission = usePermissionStore()
const notify = useNotifyStore()

// ---------- 个人资料 ----------
const profile = ref({})
const profileLoading = ref(false)
const saving = ref(false)
const formRef = ref(null)

const form = reactive({
  realName: '',
  email: '',
  phone: ''
})

const roleTags = computed(() => {
  const roles = profile.value?.roles || auth.user?.roles
  return Array.isArray(roles) ? roles : []
})

const loadProfile = async () => {
  profileLoading.value = true
  try {
    const data = (await getProfile()) || {}
    profile.value = data
    form.realName = data.realName || ''
    form.email = data.email || ''
    form.phone = data.phone || ''
  } catch (e) {
    // 拉取失败:回退 auth 快照保证表单有值可编辑(提示由请求层统一处理)
    profile.value = {}
    form.realName = auth.user?.realName || ''
    form.email = auth.user?.email || ''
    form.phone = auth.user?.phone || ''
  } finally {
    profileLoading.value = false
  }
}

const rules = {
  realName: [{ required: true, message: '请输入姓名', trigger: 'blur' }],
  email: [
    { pattern: /^[^\s@]+@[^\s@]+\.[^\s@]+$/, message: '邮箱格式不正确', trigger: 'blur' }
  ],
  phone: [{ pattern: /^1[3-9]\d{9}$/, message: '手机号格式不正确', trigger: 'blur' }]
}

const handleProfileSave = async () => {
  await formRef.value?.validate()
  saving.value = true
  try {
    await updateProfile({
      realName: form.realName,
      email: form.email,
      phone: form.phone
    })
    // 同步 auth store 快照(持久化):头部问候语/本页角色区即时刷新,无需重拉 me
    auth.setUser({
      ...(auth.user || {}),
      realName: form.realName,
      email: form.email,
      phone: form.phone
    })
    ElMessage.success('资料已保存')
  } catch (e) {
    // 失败(如邮箱被占用 409)由请求层统一展示后端 message
  } finally {
    saving.value = false
  }
}

// ---------- 修改密码 ----------
const pwdVisible = ref(false)
const pwdSubmitting = ref(false)
const pwdFormRef = ref(null)

const pwdForm = reactive({
  oldPassword: '',
  newPassword: '',
  confirmPassword: ''
})

const pwdRules = {
  oldPassword: [{ required: true, message: '请输入原密码', trigger: 'blur' }],
  newPassword: [
    { required: true, message: '请输入新密码', trigger: 'blur' },
    { min: 6, max: 64, message: '新密码长度需为 6-64 位', trigger: 'blur' }
  ],
  confirmPassword: [
    { required: true, message: '请再次输入新密码', trigger: 'blur' },
    {
      validator: (rule, value, callback) => {
        if (value !== pwdForm.newPassword) return callback(new Error('两次输入的新密码不一致'))
        callback()
      },
      trigger: 'blur'
    }
  ]
}

const openPwdDialog = () => {
  pwdForm.oldPassword = ''
  pwdForm.newPassword = ''
  pwdForm.confirmPassword = ''
  pwdFormRef.value?.clearValidate()
  pwdVisible.value = true
}

const handlePwdSubmit = async () => {
  await pwdFormRef.value?.validate()
  pwdSubmitting.value = true
  try {
    await updatePassword({
      oldPassword: pwdForm.oldPassword,
      newPassword: pwdForm.newPassword
    })
    pwdVisible.value = false
    // 成功提示(ElMessage 挂 document.body,跨路由跳转仍可见,登录页上可读到)
    ElMessage.success('密码已修改，请重新登录')
    // 后端已 revokeAllByUser 吊销全部 refresh + removeByUser 驱逐 SSE:
    // 先显式关通知流(坑 16:改密后旧 SSE 连接不得继续收推送),再本地登出
    // + 清动态路由,回登录页
    notify.closeSse()
    await auth.logout()
    permission.resetRoutes()
    router.push('/login')
  } catch (e) {
    // 旧密码错误/新密码不合规 400 message 由请求层统一展示
  } finally {
    pwdSubmitting.value = false
  }
}

onMounted(loadProfile)
</script>

<template>
  <div class="profile-page" v-loading="profileLoading">
    <!-- 个人资料卡 -->
    <el-card shadow="never" class="profile-card">
      <template #header>
        <div class="card-header">
          <span>个人资料</span>
          <div class="role-tags">
            <el-tag v-for="role in roleTags" :key="role" size="small" type="primary" effect="plain">
              {{ role }}
            </el-tag>
          </div>
        </div>
      </template>
      <el-form ref="formRef" :model="form" :rules="rules" label-width="90px" class="profile-form">
        <el-form-item label="用户名">
          <!-- username 后端只读:禁用态展示,不随资料保存提交 -->
          <el-input :model-value="profile.username || auth.user?.username || '-'" disabled />
        </el-form-item>
        <el-form-item label="姓名" prop="realName">
          <el-input v-model="form.realName" maxlength="50" placeholder="请输入姓名" />
        </el-form-item>
        <el-form-item label="邮箱" prop="email">
          <el-input v-model="form.email" maxlength="100" placeholder="请输入邮箱（选填）" />
        </el-form-item>
        <el-form-item label="手机" prop="phone">
          <el-input v-model="form.phone" maxlength="11" placeholder="请输入手机号（选填）" />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :loading="saving" @click="handleProfileSave">保存资料</el-button>
          <el-button class="pwd-entry" type="warning" plain @click="openPwdDialog">修改密码</el-button>
        </el-form-item>
      </el-form>
    </el-card>

    <!-- 修改密码对话框 -->
    <el-dialog v-model="pwdVisible" title="修改密码" width="460px">
      <el-alert
        type="warning"
        :closable="false"
        show-icon
        title="修改成功后，所有设备的登录状态将失效，需重新登录"
        class="pwd-alert"
      />
      <el-form ref="pwdFormRef" :model="pwdForm" :rules="pwdRules" label-width="100px">
        <el-form-item label="原密码" prop="oldPassword">
          <el-input v-model="pwdForm.oldPassword" type="password" show-password placeholder="请输入原密码" />
        </el-form-item>
        <el-form-item label="新密码" prop="newPassword">
          <el-input v-model="pwdForm.newPassword" type="password" show-password placeholder="请输入新密码（6-64 位）" />
        </el-form-item>
        <el-form-item label="确认新密码" prop="confirmPassword">
          <el-input v-model="pwdForm.confirmPassword" type="password" show-password placeholder="请再次输入新密码" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="pwdVisible = false">取消</el-button>
        <el-button type="primary" :loading="pwdSubmitting" @click="handlePwdSubmit">确认修改</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.profile-card {
  max-width: 640px;
}

.card-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
}

.role-tags {
  display: flex;
  align-items: center;
  gap: 6px;
}

.profile-form {
  max-width: 420px;
}

.pwd-entry {
  margin-left: 12px;
}

.pwd-alert {
  margin-bottom: 8px;
}
</style>
