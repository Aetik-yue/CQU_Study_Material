import { createApp } from 'vue'
import { createPinia } from 'pinia'
import ElementPlus from 'element-plus'
import 'element-plus/dist/index.css'
// Element Plus 深色主题变量(评审整改 B3,implement.md M2.2 头部"深浅切换"+ R12 全站主题一致):
// 引入后向 html 加 .dark class 即整体切换,配合 MainLayout 的主题切换按钮
import 'element-plus/theme-chalk/dark/css-vars.css'
// 全局设计系统(M10 视觉升级,ui-beautify.md):设计令牌 + EP 变量覆盖 + 组件精修
// + 动效。必须在本行(dark css-vars)之后引入,令牌覆盖才能压过 EP 预计算变量
import '@/styles/index.css'
import * as ElementPlusIconsVue from '@element-plus/icons-vue'

import App from './App.vue'
import router from './router'
import vPermission from './directives/permission'
// gb_theme 属非 JSON 裸字符串场景,走 raw 系存取(评审整改第 2 轮 #4:不再裸调 localStorage)
import { readRaw } from './utils/storage'

// ---- 深浅主题初始判定(mount 前执行,防首屏闪烁) ----
// 优先读用户显式偏好 gb_theme('dark'/'light',raw 系原义字符串);未设置过则跟随系统
// prefers-color-scheme(MainLayout 的切换按钮会把选择写回 gb_theme)
const THEME_KEY = 'gb_theme'
const savedTheme = readRaw(THEME_KEY)
const preferDark = savedTheme
  ? savedTheme === 'dark'
  : window.matchMedia('(prefers-color-scheme: dark)').matches
if (preferDark) {
  document.documentElement.classList.add('dark')
}

const app = createApp(App)

// Element Plus 图标全量注册,模板内可直接使用 <Xxx /> (M2 菜单 icon 依赖此注册)
for (const [key, component] of Object.entries(ElementPlusIconsVue)) {
  app.component(key, component)
}

app.use(createPinia())
app.use(router)
app.use(ElementPlus)

// 按钮/元素级权限指令(plan §5.2 三级鉴权前端侧第三级):v-permission="'score:edit'"
app.directive('permission', vPermission)

app.mount('#app')
