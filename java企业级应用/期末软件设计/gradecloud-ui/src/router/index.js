import { createRouter, createWebHistory } from 'vue-router'
import { useAuthStore } from '@/stores/auth'
import { usePermissionStore } from '@/stores/permission'

/**
 * 静态路由:仅 /login、布局壳(/)、404 兜底。
 * 业务页面路由由 stores/permission.js 的 ensureRoutes 按 MENU 树动态挂载为 Layout children。
 */
const routes = [
  {
    path: '/login',
    name: 'Login',
    component: () => import('@/views/login/index.vue')
  },
  {
    // 班级对比大屏(M5):静态路由,不入 MENU(种子 MENU 无此 path,不进 ROUTE_MAP);
    // 守卫仅校验登录态,数据权限由 GET /api/stats/bigscreen 的 stats:view 后端裁剪
    // (无权账号直进为空态)。独立全屏页不经 MainLayout,页面自带深色背景与
    // "退出大屏"按钮返回 /stats/analysis。
    path: '/stats/bigscreen',
    name: 'StatsBigscreen',
    component: () => import('@/views/stats/bigscreen/index.vue'),
    meta: { title: '班级对比大屏' }
  },
  {
    path: '/',
    name: 'Layout',
    component: () => import('@/layout/MainLayout.vue'),
    // 动态路由挂载点(ensureRoutes → router.addRoute('Layout', route))
    children: [],
    // '/' 重定向首屏:用户有 /dashboard MENU 则进仪表盘,否则取其第一个菜单
    // (管理员/教师/学生首屏差异化);无任何菜单时兜底 /dashboard,由 404 页承接
    redirect: () => {
      const permission = usePermissionStore()
      const paths = collectMenuPaths(permission.menus)
      if (paths.includes('/dashboard')) return '/dashboard'
      return paths[0] || '/dashboard'
    }
  },
  {
    // 404 兜底:手输不存在/无权路由落到此页(动态路由注册后匹配优先级高于通配)
    path: '/:pathMatch(.*)*',
    name: 'NotFound',
    component: () => import('@/views/Placeholder.vue'),
    props: { title: '页面不存在或暂无访问权限' }
  }
]

/** 收集 MENU 树全部可用 path(深度优先,扁平) */
function collectMenuPaths(menus) {
  const paths = []
  const walk = (nodes) => {
    for (const menu of nodes || []) {
      if (menu.path) paths.push(menu.path)
      if (Array.isArray(menu.children) && menu.children.length) walk(menu.children)
    }
  }
  walk(menus)
  return paths
}

const router = createRouter({
  history: createWebHistory(),
  routes
})

/**
 * 全局守卫(守卫内不异步拉取 /api/auth/me——登录态/菜单由 localStorage 同步水合,
 * 最新权限在 MainLayout 挂载后静默刷新,见 MainLayout.vue):
 * 1) 已登录访问 /login → 回首屏(Layout redirect 按角色差异化);
 * 2) 未登录访问受保护页 → /login(携带 redirect,登录后回跳);
 * 3) 已登录且动态路由未生成 → ensureRoutes 生成后按原始 URL(fullPath)重进一次,
 *    否则 matched 为空、刷新白屏(附录A 坑 15)。注意必须按 path 重解析:
 *    守卫收到的 to 携带旧路由表的 name/matched,原样回传会按旧 name 再匹配到
 *    404 兜底页(截图实测缺陷 2)。
 */
router.beforeEach((to) => {
  const auth = useAuthStore()
  const permission = usePermissionStore()

  // 已登录不再看登录页
  if (to.path === '/login') {
    return auth.isLoggedIn ? { path: '/' } : true
  }
  // 未登录一律回登录页并记录来路
  if (!auth.isLoggedIn) {
    return { path: '/login', query: { redirect: to.fullPath } }
  }
  // 动态路由未生成:生成后重进一次,使新注册路由参与匹配(坑 15)
  if (!permission.routesReady) {
    permission.ensureRoutes(router)
    // 截图实测缺陷 2(登录 redirect 6/6 落 404)根因修复:
    // 不能把守卫收到的 to 对象原样 {...to, replace:true} 回传——该 to 是按
    // "旧路由表"(尚未 addRoute 动态路由)解析出来的,携带 name='NotFound'、
    // matched=[404 记录]、params.pathMatch 等残留;而 vue-router 的
    // matcher.resolve 以 name 优先(vue-router.mjs:709),重定向会按旧 name
    // 再匹配一次,稳定落 404 占位页。
    // 改用原始 URL(fullPath)按"路径"重新解析:此时动态路由已注册,
    // /score/center、/rbac/users 等命中 Layout children 真实页面;
    // query/hash 显式携带(对象 location 的 path 串内嵌查询串会被 parseURL 剥掉,
    // 必须单独传 query 字段),replace:true 保持不留历史冗余条目。
    return { path: to.fullPath, query: to.query, hash: to.hash, replace: true }
  }
  return true
})

export default router
