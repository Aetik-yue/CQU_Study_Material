import { defineStore } from 'pinia'
import { ElMessage, ElNotification } from 'element-plus'
import router from '@/router'
import { useAuthStore } from '@/stores/auth'
import { getSseToken } from '@/api/auth'
import {
  getNotifications,
  getUnreadCount,
  markAllNotificationsRead,
  markNotificationRead
} from '@/api/notify'

/**
 * 通知 store(M7,M2 规划三件套补全):未读数 + 通知列表 + SSE 实时推送。
 *
 * 数据源分工:
 * - unread:未读红点唯一权威值。SSE 到达即 ++,已读操作后 --,
 *   另有 60s 兜底轮询向服务端对账(见 startPolling 注释);
 * - list/total/page/size:通知中心分页列表(fetchPage);
 * - recent:页铃铛下拉"最近未读"快照(fetchRecent,与 list 隔离,
 *   避免下拉刷新冲掉通知中心当前页);
 * - sse:EventSource 实例(closeSse 成对清理,坑 16)。
 *
 * SSE 口径(implement.md M7.2 + 与后端钉死契约):
 * - 先 GET /api/auth/sse-token 取 *5 分钟短时 token*(M7 整改:SSE token 只能走
 *   URL query,有被访问/代理日志留痕的面,后端把该通道暴露面从常规 access 的
 *   2h 收敛到 5min),再 GET /api/notifications/stream?access_token=<短token>,
 *   event "notify",data JSON {title, content, type}(type 由后端三个调用方
 *   分别传 SCORE/TASK/WARN,映射下方 NOTIFY_TYPE_MAP);
 * - 每次连接/重连都重新取短 token:connectSse 是唯一建流入口,onerror 的
 *   重连也走同一入口(handleSseError -> 3s 定时器 -> connectSse),天然满足
 *   "每次重连重新取";3s 重连间隔内 5min token 不会过期,极端过期场景由
 *   "下次重连重新取"自然修复;取号失败兜底用 auth store 常规 accessToken
 *   (短 token 端点异常不阻塞通知流建立,保留旧行为);
 * - 重连上限 10 次,超限停并提示,之后由 60s 轮询兜底红点;
 * - onopen 成功即清零重连计数;登出/卸载必须 closeSse(坑 16:
 *   "退出后通知还推"事故根因——前端 closeSse + 后端 removeByUser 驱逐双保险)。
 */

/** SSE 重连间隔(ms)与重连上限:超限停连并提示,转 60s 轮询兜底 */
const SSE_RECONNECT_DELAY_MS = 3000
const SSE_MAX_RECONNECT = 10
/** 未读数兜底轮询间隔(ms):SSE 断开/静默丢失时与服务端对账 */
const POLL_INTERVAL_MS = 60_000

/** 通知类型 → ElNotification 语义色(SSE toast 与列表 tag 共用) */
const NOTIFY_TYPE_MAP = {
  SCORE: { text: '成绩', type: 'success' },
  TASK: { text: '任务', type: 'primary' },
  WARN: { text: '预警', type: 'warning' },
  SYSTEM: { text: '系统', type: 'info' }
}
const notifyTypeMeta = (type) =>
  NOTIFY_TYPE_MAP[type] || { text: type || '系统', type: 'info' }

// 模块级运行时状态(非响应式、不入 state,与 stores/permission.js 同口径):
// 重连计数/重连定时器/轮询定时器/铃铛下展开合/建流中标志。store 为全局单例,
// 模块级变量随其唯一实例存活,closeSse 成对清理。
let reconnectCount = 0
let reconnectTimer = null
let pollTimer = null
let recentOpen = false
// 建流中标志:connectSse 取短 token 是异步的,防止挂载与重连定时器
// 在 await 期间重复进入造成双连接(见 connectSse 并发守卫)
let connecting = false

export const useNotifyStore = defineStore('notify', {
  state: () => ({
    /** 未读数:铃铛 Badge / 通知中心标题的唯一权威值 */
    unread: 0,
    /** 通知中心分页列表(records) */
    list: [],
    total: 0,
    page: 1,
    size: 10,
    /** 铃铛下拉"最近未读"快照(与 list 隔离,互不冲滚) */
    recent: [],
    /** EventSource 实例;null=未连接(含主动关闭) */
    sse: null
  }),

  getters: {
    /** 类型呈现映射(toast / 列表 tag 共用) */
    typeMeta: () => notifyTypeMeta
  },

  actions: {
    // ---------- 未读数 ----------

    /** 拉取服务端未读数:MainLayout onMounted + 60s 兜底轮询调用 */
    async fetchUnread() {
      try {
        const data = await getUnreadCount()
        this.unread = Number(data) || 0
      } catch (e) {
        // 提示由请求层统一处理;失败保持原值,下次轮询再对账
      }
    },

    // ---------- 通知中心分页列表 ----------

    /**
     * 分页拉取通知列表(GET /api/notifications?page&size)。
     * @param {{page?:number,size?:number}} params
     * @returns Promise<{records,total,size,current}> 供页面防御性渲染
     */
    async fetchPage(params) {
      const query = { page: this.page, size: this.size, ...(params || {}) }
      const data = (await getNotifications(query)) || {}
      this.list = Array.isArray(data.records) ? data.records : []
      this.total = Number(data.total) || 0
      this.page = Number(data.current) || query.page || 1
      this.size = Number(data.size) || query.size || 10
      return data
    },

    // ---------- 铃铛下拉:最近未读快照 ----------

    /**
     * 拉铃铛下拉数据源:取最近一页(多取一倍再滤未读),展示最近 5 条未读。
     * 只写 recent,不碰 list——通知中心当前页不受下拉刷新影响。
     */
    async fetchRecent() {
      try {
        const data = (await getNotifications({ page: 1, size: 10 })) || {}
        const records = Array.isArray(data.records) ? data.records : []
        this.recent = records.filter((item) => Number(item.isRead) !== 1)
      } catch (e) {
        this.recent = []
      }
    },

    // ---------- 已读操作 ----------

    /**
     * 单条已读(PUT /api/notifications/{id}/read):本地行即时置已读,
     * 未读数 --(服务端值以 60s 轮询对账兜底)。
     */
    async markRead(id) {
      await markNotificationRead(id)
      const target = this.list.find((item) => String(item.id) === String(id))
      if (target && Number(target.isRead) !== 1) {
        target.isRead = 1
        target.readAt = new Date().toISOString().slice(0, 19)
      }
      this.recent = this.recent.filter((item) => String(item.id) !== String(id))
      this.unread = Math.max(0, this.unread - 1)
    },

    /** 全部已读(PUT /api/notifications/read-all):本地已加载行全置已读,未读清零 */
    async markAllRead() {
      await markAllNotificationsRead()
      for (const item of this.list) {
        item.isRead = 1
        if (!item.readAt) item.readAt = new Date().toISOString().slice(0, 19)
      }
      this.recent = []
      this.unread = 0
    },

    // ---------- SSE 连接生命周期 ----------

    /**
     * 建立 SSE 连接(幂等:已连接/建流中直接返回)。token 在*调用时*现取:
     * 先 GET /api/auth/sse-token 拿 5 分钟短时 token(SSE token 走 URL query,
     * 暴露面最短),失败兜底 auth store 常规 accessToken——重连场景下 401 单飞
     * 刷新可能已轮换 token,故一律现取不用闭包旧值。
     * 同时启动 60s 未读兜底轮询(见 startPolling)。
     *
     * 本方法是唯一建流入口:首次连接(MainLayout onMounted)与断线重连
     * (handleSseError 的 3s 定时器)都走这里,"每次重连重新取短 token"由
     * 入口唯一性天然保证(重连间隔 3s < 短 token 5min,间隔内不会过期;
     * 极端过期场景下次重连重新取即修复)。
     */
    async connectSse() {
      // 并发守卫:取号是异步的,await 期间重复进入会建出双连接
      if (this.sse || connecting) return
      connecting = true
      try {
        const auth = useAuthStore()
        // 未登录(含已登出)不建流
        if (!auth.isLoggedIn) return
        // 现取 5 分钟短时 token;取号失败兜底常规 access token(旧行为不阻塞)
        let token = ''
        try {
          const data = await getSseToken()
          token = data?.token || ''
        } catch (e) {
          // 提示由请求层统一处理;兜底走常规 access token
          token = ''
        }
        if (!token) token = auth.accessToken
        // 取号期间(毫秒级)可能已登出/卸载:二次确认,避免泄漏一条无人关闭的连接
        if (!auth.isLoggedIn) return

        const es = new EventSource(`/api/notifications/stream?access_token=${encodeURIComponent(token)}`)
        this.sse = es

      // 连接建立成功:清零重连计数(此前连续失败的计数作废)
      es.onopen = () => {
        reconnectCount = 0
      }

      es.addEventListener('notify', (event) => {
        let payload = {}
        try {
          payload = JSON.parse(event.data) || {}
        } catch (e) {
          // 非法 JSON:按无标题兜底,不中断后续推送
        }
        this.unread += 1
        // 页内 toast:标题取后端 title,内容取 content,类型按 type 映射
        ElNotification({
          title: payload.title || '新通知',
          message: payload.content || '',
          type: notifyTypeMeta(payload.type).type,
          position: 'bottom-right',
          duration: 6000
        })
        // 停留在通知中心时:刷新列表首页,新通知即时可见(离开该页则不打扰)
        if (router.currentRoute.value.path === '/notify/center') {
          this.fetchPage({ page: 1 }).catch(() => {})
        }
        // 铃铛下拉打开中:同步最近未读快照
        if (recentOpen) {
          this.fetchRecent()
        }
      })

      es.onerror = () => {
        this.handleSseError()
      }

      this.startPolling()
      } finally {
        // 建流流程结束(成功或提前返回都走这里):释放并发守卫
        connecting = false
      }
    },

    /**
     * 主动关闭 SSE:登出/卸载调用。成对清理 EventSource + 重连定时器 +
     * 轮询定时器(坑 16;setInterval/EventSource 全成对,约束纪律)。
     */
    closeSse() {
      this.stopReconnect()
      this.stopPolling()
      // 主动关闭=一次会话意图的终点(登出/卸载):重连预算复位,
      // 下次 connectSse(重新登录/重新挂载)拿满 10 次;
      // 错误驱动的关闭走 handleSseError(不经过本方法),预算保留累计。
      reconnectCount = 0
      if (this.sse) {
        this.sse.close()
        this.sse = null
      }
    },

    /**
     * SSE 错误(断连/服务端关闭/短 token 过期 401):关当前流 → 未超限则 3s 后
     * 走 connectSse 同一建流入口重连——重连内现取 5 分钟短 token,过期场景由
     * "重新取"自然修复(无需专门处理过期分支);已登出(isLoggedIn=false)不再
     * 重连;超 10 次停连提示,红点转轮询兜底。
     */
    handleSseError() {
      // 主动关闭后 onerror 不再触发(close() 不触发 error),双保险判空
      if (!this.sse) return
      this.sse.close()
      this.sse = null
      if (reconnectCount >= SSE_MAX_RECONNECT) {
        ElMessage.warning('通知推送连接失败，请刷新页面重试（未读数将每分钟自动同步）')
        return
      }
      reconnectCount += 1
      reconnectTimer = window.setTimeout(() => {
        reconnectTimer = null
        const auth = useAuthStore()
        if (!auth.isLoggedIn) return
        // 重建连接走唯一建流入口 connectSse(内部现取 5 分钟短 token +
        // 登录态二次确认);若期间 token 已被 401 单飞流程轮换,这里自然也
        // 不会用到闭包旧值——connectSse 调用时才读 store
        this.connectSse()
      }, SSE_RECONNECT_DELAY_MS)
    },

    // ---------- 未读兜底轮询(60s) ----------
    // 简单口径:连接期间始终轮询,SSE 增量与轮询对账并存——
    // SSE 活着时轮询值与 ++ 一致(无副作用);SSE 断开(重连中/超限停连)时
    // 轮询是红点的唯一对账通道,避免"流断了红点冻结"。

    startPolling() {
      this.stopPolling()
      pollTimer = window.setInterval(() => {
        this.fetchUnread()
      }, POLL_INTERVAL_MS)
    },

    stopPolling() {
      if (pollTimer) {
        window.clearInterval(pollTimer)
        pollTimer = null
      }
    },

    stopReconnect() {
      if (reconnectTimer) {
        window.clearTimeout(reconnectTimer)
        reconnectTimer = null
      }
    },

    /** 铃铛下拉开合:打开时拉最近未读快照(供下拉即时刷新) */
    setRecentOpen(open) {
      recentOpen = open
      if (open) this.fetchRecent()
    }
  }
})
