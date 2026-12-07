import { defineStore } from 'pinia'
import { readJson, writeJson, removeJson } from '@/utils/storage'

// localStorage 持久化 key(权限码集合 / MENU 树,与 auth store 一同保证守卫同步判定)
const PERMS_KEY = 'gb_perms'
const MENUS_KEY = 'gb_menus'

/**
 * ROUTE_MAP:MENU path → 页面组件懒加载器。
 * 构建期静态映射表(implement.md M2.2 动态路由映射约定,禁止运行时拼接 import 路径),
 * key 集合与后端 MENU path 集合(20 个)一一对应。
 * M3/M4 已替换 11 项为真实管理页(/biz/* 五页 + /rbac/* 六页);
 * M5 已替换 4 项:/score/center、/stats/analysis、/rank/gpa、/mine/scores;
 * M7 已替换 2 项:/stats/warnings(预警中心,warn:view)、/notify/center(通知中心,notify:view);
 * M8 学生选课旅程打通:/mine/select(我要选课,STUDENT 专属菜单)复用选课管理组件
 * views/biz/selects/index.vue 的学生视图分支——一组件两路由注册,至此 20 个 MENU
 * 全部指向真实页面,权限/菜单链路无需改动。
 * 注:/stats/bigscreen 为 M5 新增静态路由(router/index.js),不入 MENU,不进本表。
 */
const Placeholder = () => import('@/views/Placeholder.vue')
const ROUTE_MAP = {
  '/dashboard': () => import('@/views/dashboard/index.vue'),
  '/biz/students': () => import('@/views/biz/students/index.vue'),
  '/biz/teachers': () => import('@/views/biz/teachers/index.vue'),
  '/biz/courses': () => import('@/views/biz/courses/index.vue'),
  '/biz/classes': () => import('@/views/biz/classes/index.vue'),
  '/biz/selects': () => import('@/views/biz/selects/index.vue'),
  '/score/center': () => import('@/views/score/center/index.vue'),
  '/stats/analysis': () => import('@/views/stats/analysis/index.vue'),
  '/stats/warnings': () => import('@/views/stats/warnings/index.vue'),
  '/rank/gpa': () => import('@/views/rank/gpa/index.vue'),
  '/notify/center': () => import('@/views/notify/center/index.vue'),
  '/mine/scores': () => import('@/views/mine/scores/index.vue'),
  // 学生选课菜单复用选课管理组件的学生视图分支(ROUTE_MAP 一组件两路由注册:
  // 组件按 LoginUser 角色渲染——纯 STUDENT 走可选班级卡片+已选+选/退课,ADMIN/TEACHER 走记录表格)
  '/mine/select': () => import('@/views/biz/selects/index.vue'),
  '/profile': () => import('@/views/profile/index.vue'),
  '/rbac/users': () => import('@/views/rbac/users/index.vue'),
  '/rbac/roles': () => import('@/views/rbac/roles/index.vue'),
  '/rbac/permissions': () => import('@/views/rbac/permissions/index.vue'),
  '/rbac/resources': () => import('@/views/rbac/resources/index.vue'),
  '/rbac/audits': () => import('@/views/rbac/audits/index.vue'),
  '/rbac/tasks': () => import('@/views/rbac/tasks/index.vue'),
  '/ops/governance': () => import('@/views/ops/governance/index.vue')
}

// 拥有专属页面的 path:生成动态路由时不透传 title prop(仅 Placeholder 需要标题 prop)。
// 从 ROUTE_MAP 派生(评审整改 C7:值 !== Placeholder 即专属页,消除双处维护——
// M5-M7 替换 Placeholder 时这里自动跟随,无需再改)
const OWN_PAGE_PATHS = new Set(
  Object.entries(ROUTE_MAP)
    .filter(([, loader]) => loader !== Placeholder)
    .map(([path]) => path)
)

/** 宽容读取:确保水合值为数组(readJson 由 utils/storage.js 统一收口,评审整改 B2) */
const toArr = (value) => (Array.isArray(value) ? value : [])

// 模块级运行时状态(非响应式、不持久化):
// 已挂载的动态路由名列表 + ensureRoutes 绑定的 router 实例(resetRoutes 移除路由时复用)
let addedRouteNames = []
let boundRouter = null

/**
 * 权限 store:权限码集合 + MENU 树 + 动态路由生成(plan §5.2 三级鉴权前端侧:菜单级)。
 * 菜单级:动态路由由本 store 按后端 MENU 树生成——无权限的页面在路由表中根本不存在,
 * 直输 URL 也无路由可跳(落到 404 兜底)。
 */
export const usePermissionStore = defineStore('permission', {
  state: () => ({
    // 权限码集合:me 返回数组转 Set,localStorage 同步水合
    permissions: new Set(toArr(readJson(PERMS_KEY))),
    // MENU 权限树(后端已按角色裁剪),localStorage 同步水合
    menus: toArr(readJson(MENUS_KEY)),
    // 动态路由是否已生成(会话内幂等标志;刷新页面归 false,由守卫重建——附录A 坑 15)
    routesReady: false
  }),
  getters: {
    /**
     * 是否拥有权限码:支持单码或数组(数组=任一命中即视为有权限)
     * @returns (code: string|string[]) => boolean
     */
    has: (state) => (code) => {
      if (!code) return true
      if (Array.isArray(code)) {
        return code.some((item) => state.permissions.has(item))
      }
      return state.permissions.has(code)
    }
  },
  actions: {
    /**
     * 用 GET /api/auth/me 的结果填充权限与菜单并持久化。
     * 口径:此处只更新数据、不做路由热替换——动态路由在下次重新登录(或刷新页面重建)
     * 时全量生效;侧边菜单响应式读取 menus,显示层面立即刷新。
     */
    setFromMe(meData) {
      const perms = toArr(meData?.permissions)
      this.permissions = new Set(perms)
      this.menus = toArr(meData?.menus)
      writeJson(PERMS_KEY, perms)
      writeJson(MENUS_KEY, this.menus)
    },

    /**
     * 按 MENU 树生成动态路由(幂等,已生成直接返回):
     * 每条 MENU 挂为 Layout 的 children——addRoute('Layout', {path,name:code,component,meta})。
     * @param {object} router vue-router 实例(守卫传入)
     */
    ensureRoutes(router) {
      if (this.routesReady) return
      boundRouter = router
      addedRouteNames = []
      // 深度优先遍历 MENU 树(M2 种子数据为扁平 20 项,兼容树形 children)
      const walk = (nodes) => {
        for (const menu of nodes || []) {
          const loader = menu.path ? ROUTE_MAP[menu.path] : null
          if (loader && menu.code) {
            const route = {
              path: menu.path,
              name: menu.code,
              component: loader,
              meta: { codes: [menu.code], title: menu.name }
            }
            if (!OWN_PAGE_PATHS.has(menu.path)) {
              // Placeholder 建设中页透传菜单名作标题;专属页面无需
              route.props = { title: menu.name }
            }
            router.addRoute('Layout', route)
            addedRouteNames.push(route.name)
          }
          if (Array.isArray(menu.children) && menu.children.length) walk(menu.children)
        }
      }
      walk(this.menus)
      this.routesReady = true
    },

    /**
     * 登出清理:移除全部动态路由并复位生成标志;同时清空权限/菜单及 localStorage,
     * 防止同浏览器更换账号登录读到残留权限(手动登出与 401 强制重登共用本方法)。
     */
    resetRoutes() {
      if (boundRouter) {
        for (const name of addedRouteNames) {
          try {
            boundRouter.removeRoute(name)
          } catch (e) {
            // 路由可能已被移除,忽略
          }
        }
      }
      addedRouteNames = []
      this.routesReady = false
      this.permissions = new Set()
      this.menus = []
      removeJson(PERMS_KEY)
      removeJson(MENUS_KEY)
    }
  }
})
