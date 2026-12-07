import { defineStore } from 'pinia'
import { login as loginApi, refresh as refreshApi, logout as logoutApi, me as meApi } from '@/api/auth'
import { usePermissionStore } from '@/stores/permission'
import { readJson, writeJson, removeJson } from '@/utils/storage'

// localStorage 持久化 key(附录A 坑 16:token 对 + 用户信息本地持久化,刷新页面不丢会话)
const TOKEN_PAIR_KEY = 'gb_token_pair'
const USER_KEY = 'gb_user'
// permission store 的持久化 key(storage 事件跨标签页同步需要,评审整改 B1)
const PERMS_KEY = 'gb_perms'
const MENUS_KEY = 'gb_menus'

/**
 * 认证 store:双 token 对 + 当前用户。
 * state 初始化函数直接从 localStorage 同步水合——路由守卫不异步拉取 /api/auth/me,
 * 刷新页面后守卫可立即同步判定登录态与可用菜单(plan §5.2 菜单级鉴权前置条件)。
 * token 失效不在此判定,由 401 单飞刷新 / 强制重登兜底(api/request.js)。
 */
export const useAuthStore = defineStore('auth', {
  state: () => {
    // 同步水合:gb_token_pair 存 {accessToken, refreshToken},gb_user 存用户快照
    const pair = readJson(TOKEN_PAIR_KEY) || {}
    return {
      accessToken: pair.accessToken || '',
      refreshToken: pair.refreshToken || '',
      user: readJson(USER_KEY)
    }
  },
  getters: {
    /** 是否已登录:以本地持有 accessToken 为准 */
    isLoggedIn: (state) => Boolean(state.accessToken)
  },
  actions: {
    /** 保存并持久化 token 对(写 localStorage 触发其他标签页 storage 事件同步) */
    savePair(pair) {
      this.accessToken = pair?.accessToken || ''
      this.refreshToken = pair?.refreshToken || ''
      writeJson(
        TOKEN_PAIR_KEY,
        { accessToken: this.accessToken, refreshToken: this.refreshToken }
      )
    },

    /** 记录当前用户并持久化 */
    setUser(user) {
      this.user = user || null
      if (this.user) {
        writeJson(USER_KEY, this.user)
      } else {
        removeJson(USER_KEY)
      }
    },

    /**
     * 登录:login → 保存 token 对 → 立即拉取 me 填充用户/权限/菜单。
     * 说明:登录响应不含用户信息,而动态路由生成依赖守卫"同步"可用的菜单,
     * 故 me 拉取收敛在本动作内完成;返回 me 数据供登录页展示欢迎语。
     * @param {{username:string,password:string,cid?:string,code?:string}} payload
     * @returns Promise<{user,permissions,menus}>
     */
    async login(payload) {
      const pair = await loginApi(payload)
      this.savePair(pair)
      try {
        const meData = await meApi()
        this.setUser(meData?.user)
        usePermissionStore().setFromMe(meData || {})
        return meData
      } catch (e) {
        // me 拉取失败:回滚本地 token,避免留下"有 token 无菜单"的半登录态
        this.clear()
        throw e
      }
    },

    /**
     * 刷新 token 对(仅由 api/request.js 的单飞流程调用):成功保存新对,失败抛出。
     * refresh 接口已在 api/auth.js 标记 _authFree,其自身 401/423 绝不会再触发刷新(防循环)。
     *
     * 多标签页口径(评审整改 B1,与后端 A2 幂等窗口配套):执行刷新前必须
     * 重读 localStorage 取最新 refreshToken——内存里的可能是旧值:A 页先刷新
     * 轮换后已把新对写进 gb_token_pair,若 B 页仍用内存旧值去请求,后端会按
     * "60 秒窗口内复用"幂等返回(B 页靠此拿到 A 页轮换出的新对,服务端 CAS
     * 正常通过或幂等命中,不触发重放全吊销)。重读后优先取本地最新值。
     */
    async doRefresh() {
      const latest = readJson(TOKEN_PAIR_KEY) || {}
      const token = latest.refreshToken || this.refreshToken
      if (!token) {
        throw new Error('本地无 refreshToken，无法续期')
      }
      const pair = await refreshApi(token)
      this.savePair(pair)
      return pair
    },

    /**
     * 退出登录:尽力吊销后端 refreshToken(挂载请求的 Bearer 由请求拦截器注入)→ 清本地。
     * 吊销失败(token 已失效/网络异常)不阻塞本地登出。
     */
    async logout() {
      try {
        if (this.refreshToken) await logoutApi(this.refreshToken)
      } catch (e) {
        // 静默:无论后端吊销结果如何,本地登出必须完成
      }
      this.clear()
    },

    /** 清空登录态与持久化(手动登出/会话失效共用;动态路由与权限由 permission.resetRoutes 清理) */
    clear() {
      this.accessToken = ''
      this.refreshToken = ''
      this.user = null
      removeJson(TOKEN_PAIR_KEY)
      removeJson(USER_KEY)
    }
  }
})

/**
 * 跨标签页同步监听(评审整改 B1):其他标签页修改 gb_token_pair/gb_user/gb_perms/
 * gb_menus 时,本标签页的内存 state 立即跟随——多标签页共享同一登录会话的一致口径。
 * 典型场景:A 页登录/登出/续期后,B 页无需刷新页面即可获得最新 token 对与权限;
 * B 页此前持有的旧 token 也不再被误用(doRefresh 已重读 localStorage 双保险)。
 *
 * 登出同步(终审必修):仅同步 state 不够——本标签页若正停留在业务页,已注册的
 * 动态路由与页面渲染都会残留,出现"侧边菜单已空但页面还在"的半登出态。故确认
 * 进入未登录态时,额外执行 permission.resetRoutes()(移除动态路由并复位
 * routesReady,下次登录按新账号重建)并在非 /login 页时跳回登录页。
 *
 * 说明:auth store 为 Pinia 全局单例(应用生命周期内只创建一次),
 * 监听器随之常驻,无需卸载——若未来改为按路由动态加载 store,再补 removeEventListener。
 * key 为 null(整页 clear())或命中持久化 key 之一才处理,忽略无关键变化。
 */
window.addEventListener('storage', async (event) => {
  const key = event.key
  if (key !== null && key !== TOKEN_PAIR_KEY && key !== USER_KEY
      && key !== PERMS_KEY && key !== MENUS_KEY) {
    return
  }
  const auth = useAuthStore()
  const permission = usePermissionStore()
  if (key === null || key === TOKEN_PAIR_KEY) {
    // key 为 null 表示另一标签页 localStorage.clear():整体清空本地态(跟随登出)
    const pair = key === null ? null : readJson(TOKEN_PAIR_KEY)
    auth.accessToken = pair?.accessToken || ''
    auth.refreshToken = pair?.refreshToken || ''
  }
  if (key === null || key === USER_KEY) {
    auth.user = key === null ? null : readJson(USER_KEY)
  }
  if (key === null || key === PERMS_KEY) {
    const perms = key === null ? [] : readJson(PERMS_KEY)
    permission.permissions = new Set(Array.isArray(perms) ? perms : [])
  }
  if (key === null || key === MENUS_KEY) {
    const menus = key === null ? [] : readJson(MENUS_KEY)
    permission.menus = Array.isArray(menus) ? menus : []
  }
  // ===== 跨标签登出的 UI 同步(终审必修 5) =====
  // 触发面:另一标签页登出(removeJson gb_token_pair/gb_user)或整页 clear()
  // ——上述同步后本标签页已进入未登录态;登录/续期事件(写回新 token 对)不满足
  // 该条件,自动跳过,不会误跳登录页。
  // 依赖方式说明:router/index.js 静态引用本 store(全局守卫要用两个 store),
  // 此处若静态 import('@/router') 会构成 auth store <-> router 循环依赖;
  // 故在事件回调内动态 import 惰性获取(事件触发时模块早已求值完毕,无初始化
  // 时序坑),逻辑与其余 storage 同步口径同收在本文件,不分散到 App.vue。
  if (!auth.isLoggedIn) {
    permission.resetRoutes()
    const router = (await import('@/router')).default
    if (router.currentRoute.value.path !== '/login') {
      router.replace('/login')
    }
  }
})
