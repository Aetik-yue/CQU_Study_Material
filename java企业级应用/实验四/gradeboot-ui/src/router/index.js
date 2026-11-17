import { createRouter, createWebHistory } from 'vue-router'

// M0 静态路由:仅登录页。
// M2 扩展点:router.beforeEach 全局守卫——无 token 跳 /login;
// 有 token 且动态路由未生成时先 GET /api/auth/me 按 MENU 树 addRoute,
// 并以 next({ ...to, replace: true }) 重进一次(否则刷新白屏,implement.md 附录A 坑 15)。
const routes = [
  {
    path: '/login',
    name: 'Login',
    component: () => import('@/views/login/index.vue')
  }
]

const router = createRouter({
  history: createWebHistory(),
  routes
})

export default router
