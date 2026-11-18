import axios from 'axios'
import { ElMessage } from 'element-plus'
import router from '@/router'
import { useAuthStore } from '@/stores/auth'
import { usePermissionStore } from '@/stores/permission'

// 全局请求超时时间(毫秒):抽为具名常量统一收口
const REQUEST_TIMEOUT = 10_000

// ---------- 401 单飞刷新模块级状态(附录A 坑 8) ----------
// 进行中的刷新 Promise:首个 401 创建,并发 401 共享同一 Promise。
// 若并发各刷各的,后端 refresh 轮换机制会把后续请求判为重放而返回 423。
// Promise settle 后置 null,下次过期重新发起。
let refreshPromise = null
// 强制重登互斥锁:并发刷新全部失败时,只弹一次"登录已过期"、只跳转一次登录页
let reloginLock = false

// 全局唯一 axios 实例:全部业务请求必须经由本实例发起,禁止裸 axios(全局约定 10)
const request = axios.create({
  baseURL: '/api',
  timeout: REQUEST_TIMEOUT
})

/** 构造携带业务码的错误对象:调用方可据 err.code 分支(如登录页区分 401/423) */
function bizError(code, message) {
  const err = new Error(message || `请求失败(${code})`)
  err.code = code
  return err
}

// 请求拦截器:注入 `Authorization: Bearer <accessToken>`
request.interceptors.request.use(
  (config) => {
    // 在函数体内取 store:模块加载期 pinia 尚未安装,且规避 request↔store 的循环引用初始化问题
    const auth = useAuthStore()
    if (auth.accessToken) {
      config.headers = config.headers || {}
      config.headers.Authorization = `Bearer ${auth.accessToken}`
    }
    // 自定义标记说明:_authFree(免鉴权接口)与 _retried(已重放过)挂在 axios 配置层,
    // 均为下划线开头的非 headers 字段,axios 不会将其发送为真实 HTTP 头
    return config
  },
  (error) => Promise.reject(error)
)

/**
 * 单飞入口:确保同一时刻只有一个刷新请求在途,返回共享的刷新 Promise。
 * 首个 401 发起 auth.doRefresh(),并发 401 共享同一 Promise(坑 8);
 * doRefresh 失败会抛出,由各调用方统一走强制重登。
 */
function ensureRefreshed() {
  if (!refreshPromise) {
    const auth = useAuthStore()
    refreshPromise = auth
      .doRefresh()
      .finally(() => {
        refreshPromise = null
      })
  }
  return refreshPromise
}

/**
 * 会话失效兜底:本地登出(auth.clear,不再调后端——token 已失效)+
 * 移除动态路由 + 回登录页;提示与跳转用互斥锁去重,并发失败只触发一次。
 */
function forceRelogin() {
  const auth = useAuthStore()
  const permission = usePermissionStore()
  auth.clear()
  permission.resetRoutes()
  if (reloginLock) return
  reloginLock = true
  ElMessage.warning('登录已过期，请重新登录')
  const push =
    router.currentRoute.value.path === '/login' ? Promise.resolve() : router.push('/login')
  Promise.resolve(push)
    .catch(() => {})
    .finally(() => {
      reloginLock = false
    })
}

/**
 * 401 统一处理:单飞刷新成功 → 用新 token 重放原请求;失败 → 强制重登。
 * @param {object} config 原请求的 axios 配置
 */
async function handleUnauthorized(config) {
  if (!config) return Promise.reject(bizError(401, '登录已过期'))
  // 已重放过一次仍 401:终止重放(防二次刷新风暴),直接强制重登
  if (config._retried) {
    forceRelogin()
    return Promise.reject(bizError(401, '登录已过期'))
  }
  config._retried = true
  try {
    await ensureRefreshed()
    // 刷新成功:重放原请求(请求拦截器会用 store 中的新 token 覆盖旧 Authorization)
    return request(config)
  } catch (e) {
    // 刷新失败(refresh 失效/被吊销/重放 423/网络异常):清 store 跳 /login
    forceRelogin()
    return Promise.reject(e)
  }
}

// 响应拦截器:统一解包 Result{code,message,data} + 401 单飞刷新重放 + 统一错误提示
request.interceptors.response.use(
  (response) => {
    const config = response.config || {}
    const body = response.data

    // 调用方要求原始响应 / 非 Result 统一返回体(文件流等二进制响应):原样透传完整 response
    // 已落地:成绩导出(api/score.js exportScores,M5)走此通道;M6 模板下载沿用
    if (config._rawResponse) return response
    if (!body || typeof body !== 'object' || typeof body.code === 'undefined') return response

    const code = body.code
    const message = body.message

    // 成功:统一解包,调用方直接拿到 Result.data
    // _keepEnvelope:调用方需要完整信封{code,message,data}——如成绩发布接口
    // (api/score.js publishScores,M5.2 第 2 轮评审整改):全已发布班幂等短路的
    // message="成绩已全部发布，无变更"必须让前端原样展示,而默认解包只给 data,
    // 该结论随解包丢失,故发布接口走信封通道(仅成功时保留信封,失败仍走
    // 下方统一错误提示 + reject 分支,不得旁路)
    if (code === 0) return config._keepEnvelope ? body : body.data

    // 401 未登录/过期 → 单飞刷新后重放(坑 8)
    if (code === 401) {
      if (config._authFree) {
        // login/refresh 等免鉴权接口:401 是业务结果(密码错误/refresh 失效),交调用方自行处理
        return Promise.reject(bizError(401, message))
      }
      return handleUnauthorized(config)
    }

    // 423 锁定:直接展示后端 message(含剩余分钟),不做通用包装;免鉴权接口由调用方展示
    if (code === 423) {
      if (!config._authFree) ElMessage.error(message || '账号已被锁定，请稍后再试')
      return Promise.reject(bizError(423, message))
    }

    // 其余非 0 业务码(400/403/404/409/500...):统一提示后端 message 并拒绝
    ElMessage.error(message || `请求失败(${code})`)
    return Promise.reject(bizError(code, message))
  },
  (error) => {
    const config = error.config || {}
    const response = error.response
    const body = response && response.data
    const hasResult = Boolean(body) && typeof body === 'object' && typeof body.code !== 'undefined'
    const message = (hasResult && body.message) || (response && response.statusText) || '请求失败'

    // 无 HTTP 响应:超时/断网/请求被取消
    if (!response) {
      ElMessage.error('网络异常，请稍后重试')
      return Promise.reject(bizError(-1, '网络异常'))
    }

    // HTTP 401:与 body code===401 同口径(单飞刷新/重放/强制重登)
    if (response.status === 401) {
      if (config._authFree) return Promise.reject(bizError(401, message))
      return handleUnauthorized(config)
    }

    // HTTP 423:与 body code===423 同口径
    if (response.status === 423) {
      if (!config._authFree) ElMessage.error(message)
      return Promise.reject(bizError(423, message))
    }

    // 其余 HTTP 错误:有 Result body 用其 message,否则通用提示
    ElMessage.error(hasResult ? message : `请求失败(HTTP ${response.status})`)
    return Promise.reject(bizError(hasResult ? body.code : response.status, message))
  }
)

export default request
