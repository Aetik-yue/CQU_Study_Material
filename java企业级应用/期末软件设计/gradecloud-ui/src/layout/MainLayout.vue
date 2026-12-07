<script setup>
import { computed, onMounted, onUnmounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import * as ElementPlusIconsVue from '@element-plus/icons-vue'
import { useAuthStore } from '@/stores/auth'
import { usePermissionStore } from '@/stores/permission'
import { useNotifyStore } from '@/stores/notify'
import { me as meApi } from '@/api/auth'
import { formatShort } from '@/utils/datetime'
// gb_theme 属非 JSON 裸字符串场景,写偏好走 raw 系(评审整改第 2 轮 #4:不再裸调 localStorage)
import { writeRaw } from '@/utils/storage'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const permission = usePermissionStore()
const notify = useNotifyStore()

// 铃铛下拉最多展示的最近未读条数(store 的 recent 已滤未读,此处截断展示量)
const RECENT_MAX = 5

// 侧边栏折叠态(el-menu :collapse 支持)
const isCollapse = ref(false)

// 深浅主题态(评审整改 B3,implement.md M2.2 头部"深浅切换"+ R12 回归依赖):
// 初始值与 main.js 的 mount 前判定同口径(读 gb_theme,未设置跟随系统)
const THEME_KEY = 'gb_theme'
const isDark = ref(document.documentElement.classList.contains('dark'))

/** 切换深浅主题:html.dark class 驱动 Element Plus 全套 dark 变量,显式偏好写回 gb_theme(raw 系) */
const toggleTheme = () => {
  isDark.value = !isDark.value
  document.documentElement.classList.toggle('dark', isDark.value)
  // 偏好写失败(隐私模式)由 writeRaw 内部静默兜底:本轮会话内主题仍切换成功
  writeRaw(THEME_KEY, isDark.value ? 'dark' : 'light')
}

/** 菜单 icon 解析:menu.icon 为 ElementPlus 图标名,未知名兜底 Menu 图标 */
const resolveIcon = (icon) => ElementPlusIconsVue[icon] || ElementPlusIconsVue.Menu

/** path 前缀 → 菜单分组标题(其余前缀归"总览") */
const GROUP_BY_PREFIX = [
  { prefix: '/biz', title: '业务管理' },
  { prefix: '/score', title: '成绩中心' },
  { prefix: '/stats', title: '统计分析' },
  { prefix: '/notify', title: '通知中心' },
  { prefix: '/rbac', title: '系统管理' },
  { prefix: '/ops', title: '集群治理' },
  { prefix: '/mine', title: '个人事务' },
  { prefix: '/rank', title: '排名查询' }
]
const groupTitleOf = (path) => {
  const hit = GROUP_BY_PREFIX.find((group) => path.startsWith(group.prefix))
  return hit ? hit.title : '总览'
}

/** 展平 MENU 树(深度优先,同级按 sort 升序) */
const flatMenus = computed(() => {
  const list = []
  const walk = (nodes) => {
    const sorted = [...(nodes || [])].sort((a, b) => (a.sort || 0) - (b.sort || 0))
    for (const menu of sorted) {
      if (menu.path) list.push(menu)
      if (Array.isArray(menu.children) && menu.children.length) walk(menu.children)
    }
  }
  walk(permission.menus)
  return list
})

/** 分组菜单结构:[{title, items}],分组按首次出现顺序(尊重后端 sort) */
const menuGroups = computed(() => {
  const groups = []
  const indexOfTitle = new Map()
  for (const menu of flatMenus.value) {
    const title = groupTitleOf(menu.path)
    if (!indexOfTitle.has(title)) {
      indexOfTitle.set(title, groups.length)
      groups.push({ title, items: [] })
    }
    groups[indexOfTitle.get(title)].items.push(menu)
  }
  return groups
})

/** 当前路由对应菜单名(面包屑用),无匹配时回退路由 meta.title */
const currentMenuName = computed(() => {
  const hit = flatMenus.value.find((menu) => menu.path === route.path)
  return hit?.name || route.meta?.title || ''
})

/** 头像占位字符 */
const avatarText = computed(() => (auth.user?.realName || auth.user?.username || '?').slice(0, 1))

/**
 * 挂载后:
 * 1) 静默刷新最新用户/权限/菜单(fire-and-forget)。登录流程内已拉取过一次 me;
 *    此处再拉用于覆盖"刷新页面/长期驻留"场景。口径:权限集合若变化,侧边菜单
 *    (响应式)立即更新;动态路由表在下次重新登录(或刷新页面重建路由)时全量
 *    生效——会话中不做路由热替换,权限变更重新登录全生效。
 * 2) 通知三件套接线(M7):拉一次未读数 + 建 SSE 流。connectSse 内部已判登录态,
 *    并同时启动 60s 未读兜底轮询(SSE 断开时红点不冻结,见 store 注释)。
 */
onMounted(() => {
  meApi()
    .then((data) => {
      auth.setUser(data?.user)
      permission.setFromMe(data || {})
    })
    .catch(() => {
      // 静默:401 已由请求层统一处理(单飞续期或强制重登)
    })
  if (auth.isLoggedIn) {
    notify.fetchUnread()
    notify.connectSse()
  }
})

// 组件卸载(登出跳转 /login 会卸载本布局):SSE 必须成对关闭(坑 16),
// 摆动定时器同步清理
onUnmounted(() => {
  notify.closeSse()
  clearTimeout(bellSwingTimer)
})

/**
 * 退出登录:先关 SSE(吊销/清 token 期间不再收推送,坑 16)→ 吊销 refresh +
 * 清本地 → 移除动态路由并复位标志 → 回登录页。顺序即坑 16 口径:
 * 登出必须吊销 refresh + 清 store + 关通知流,缺一不可。
 */
const handleLogout = async () => {
  notify.closeSse()
  await auth.logout()
  permission.resetRoutes()
  router.push('/login')
}

/** 用户下拉命令分发 */
const handleUserCommand = (command) => {
  if (command === 'profile') {
    router.push('/profile')
  } else if (command === 'logout') {
    handleLogout()
  }
}

// ---------- 通知铃铛(M7):Badge 未读数 + 下拉最近未读 ----------
const bellVisible = ref(false)

// 下拉开合驱动 store 拉取/停拉"最近未读"快照(recent 与通知中心 list 隔离)
watch(bellVisible, (visible) => {
  notify.setRecentOpen(visible)
})

// 铃铛摆动(M10 视觉升级):未读数增加时摆动一下提醒(定时器成对清理,坑 15 口径)
const bellSwing = ref(false)
let bellSwingTimer = null

watch(
  () => notify.unread,
  (now, before) => {
    if (Number(now) > Number(before || 0)) {
      bellSwing.value = true
      clearTimeout(bellSwingTimer)
      bellSwingTimer = setTimeout(() => {
        bellSwing.value = false
      }, 1200)
    }
  }
)

/** 查看全部:关下拉 → 通知中心页 */
const gotoNotifyCenter = () => {
  bellVisible.value = false
  router.push('/notify/center')
}
</script>

<template>
  <el-container class="main-layout">
    <el-aside :width="isCollapse ? '64px' : '220px'" class="layout-aside">
      <div class="aside-brand" :class="{ 'is-collapse': isCollapse }">
        <span class="brand-mark"><span>成</span></span>
        <span v-show="!isCollapse" class="brand-title">成绩管理系统</span>
      </div>
      <el-scrollbar class="aside-scroll">
        <el-menu
          class="layout-menu"
          :default-active="route.path"
          :collapse="isCollapse"
          :collapse-transition="false"
          router
        >
          <el-menu-item-group v-for="group in menuGroups" :key="group.title">
            <template #title>
              <span v-if="!isCollapse" class="group-title">{{ group.title }}</span>
            </template>
            <el-menu-item v-for="item in group.items" :key="item.code || item.path" :index="item.path">
              <el-icon><component :is="resolveIcon(item.icon)" /></el-icon>
              <template #title>{{ item.name }}</template>
            </el-menu-item>
          </el-menu-item-group>
        </el-menu>
      </el-scrollbar>
    </el-aside>
    <el-container>
      <el-header class="layout-header">
        <div class="header-left">
          <el-icon class="collapse-btn" :size="18" @click="isCollapse = !isCollapse">
            <Expand v-if="isCollapse" />
            <Fold v-else />
          </el-icon>
          <el-breadcrumb separator="/">
            <el-breadcrumb-item :to="{ path: '/' }">首页</el-breadcrumb-item>
            <el-breadcrumb-item v-if="currentMenuName">{{ currentMenuName }}</el-breadcrumb-item>
          </el-breadcrumb>
        </div>
        <div class="header-right">
          <!-- 通知铃铛(M7):el-badge 未读数(0 时隐藏)+ 点击下拉最近 RECENT_MAX 条未读 -->
          <el-popover
            v-model:visible="bellVisible"
            placement="bottom-end"
            :width="320"
            trigger="click"
            :offset="8"
          >
            <template #reference>
              <span class="notify-bell" :class="{ 'is-swing': bellSwing }" title="通知中心">
                <el-badge :value="notify.unread" :hidden="notify.unread <= 0">
                  <el-icon :size="18"><Bell /></el-icon>
                </el-badge>
              </span>
            </template>
            <!-- 下拉面板:最近未读(标题 + 紧凑时间)+ 查看全部入口 -->
            <div class="bell-panel">
              <div class="bell-panel-header">未读通知</div>
              <div v-if="notify.recent.length" class="bell-list">
                <div v-for="item in notify.recent.slice(0, RECENT_MAX)" :key="item.id" class="bell-item">
                  <span class="bell-item-dot" />
                  <div class="bell-item-body">
                    <div class="bell-item-title">{{ item.title || '新通知' }}</div>
                    <div class="bell-item-time">{{ formatShort(item.createdAt) }}</div>
                  </div>
                </div>
              </div>
              <el-empty v-else description="暂无未读通知" :image-size="60" />
              <div class="bell-panel-footer">
                <el-button link type="primary" @click="gotoNotifyCenter">查看全部</el-button>
              </div>
            </div>
          </el-popover>
          <!-- 深浅主题切换(M2.2 头部"深浅切换",R12 回归依赖):Sun/Moon 图标互斥 -->
          <el-tooltip :content="isDark ? '切换为浅色主题' : '切换为深色主题'" placement="bottom">
            <span class="theme-toggle" @click="toggleTheme">
              <el-icon :size="18"><Moon v-if="!isDark" /><Sunny v-else /></el-icon>
            </span>
          </el-tooltip>
          <el-dropdown trigger="click" @command="handleUserCommand">
            <span class="user-entry">
              <el-avatar :size="28" class="user-avatar">{{ avatarText }}</el-avatar>
              <span class="user-name">{{ auth.user?.realName || auth.user?.username || '未登录' }}</span>
              <el-icon :size="12"><ArrowDown /></el-icon>
            </span>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item command="profile">个人中心</el-dropdown-item>
                <el-dropdown-item command="logout" divided>退出登录</el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </div>
      </el-header>
      <el-main class="layout-main">
        <!-- 路由过渡(M10):fade-up 进入 + 淡出离开;key 取 path(query 变化不重挂,
             保证 /score/center?classId= 深链切换不丢页面状态) -->
        <router-view v-slot="{ Component }">
          <transition name="gb-page" mode="out-in">
            <component :is="Component" :key="route.path" />
          </transition>
        </router-view>
      </el-main>
    </el-container>
  </el-container>
</template>

<style scoped>
.main-layout {
  height: 100vh;
}

.layout-aside {
  display: flex;
  flex-direction: column;
  /* 学籍公文(M11):米色索引栏(目录纸),右缘金线;深色为夜航蓝纸 */
  background: var(--gb-parch-2);
  border-right: 1px solid var(--gb-line);
  transition: width 0.28s var(--gb-ease);
  overflow: hidden;
}

.aside-brand {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 10px;
  height: 60px;
  color: var(--gb-navy);
  flex-shrink: 0;
}

html.dark .aside-brand {
  color: var(--gb-ink);
}

.aside-brand.is-collapse {
  flex-direction: column;
  gap: 2px;
}

/* 校徽圆章:双圈"成"字(与登录页同源) */
.brand-mark {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 36px;
  height: 36px;
  border-radius: 50%;
  border: 2px solid var(--gb-navy);
  position: relative;
  flex-shrink: 0;
}

.brand-mark::before {
  content: '';
  position: absolute;
  inset: 3px;
  border-radius: 50%;
  border: 1px solid var(--gb-gold);
}

.brand-mark span {
  font-family: var(--gb-serif);
  font-size: 17px;
  font-weight: 900;
  color: var(--gb-navy);
}

html.dark .brand-mark {
  border-color: var(--gb-gold);
}

html.dark .brand-mark span {
  color: var(--gb-gold);
}

.brand-title {
  font-family: var(--gb-serif);
  font-size: 14.5px;
  font-weight: 700;
  letter-spacing: 2px;
  white-space: nowrap;
  color: var(--gb-navy);
}

html.dark .brand-title {
  color: var(--gb-ink);
}

.aside-scroll {
  flex: 1;
}

.layout-menu {
  border-right: none;
  background: transparent;
  --el-menu-bg-color: transparent;
  --el-menu-text-color: var(--gb-ink);
  --el-menu-active-color: var(--gb-navy);
  --el-menu-hover-bg-color: rgba(169, 139, 47, 0.08);
}

/* 菜单项:公文目录口径——活动项白纸卡 + 朱砂左条,无圆角海无渐变 */
.layout-menu :deep(.el-menu-item) {
  height: 42px;
  margin: 3px 12px;
  border-radius: 0;
  border-left: 3px solid transparent;
  transition:
    background-color 0.18s var(--gb-ease),
    border-color 0.18s var(--gb-ease);
}

.layout-menu :deep(.el-menu-item:hover) {
  background-color: rgba(169, 139, 47, 0.09);
}

.layout-menu :deep(.el-menu-item.is-active) {
  color: var(--gb-navy);
  font-weight: 700;
  background: var(--gb-card);
  border-left-color: var(--gb-seal);
}

html.dark .layout-menu :deep(.el-menu-item.is-active) {
  color: var(--gb-gold);
  background: var(--gb-card);
}

/* 折叠态:窄栏内边距收窄,图标居中 */
.layout-menu.el-menu--collapse :deep(.el-menu-item) {
  margin: 3px 8px;
}

.layout-menu :deep(.el-menu-item-group__title) {
  color: var(--gb-gold);
  padding: 14px 20px 4px;
  font-size: 11px;
  letter-spacing: 0.3em;
  font-weight: 700;
}

/* 折叠态隐藏分组标题,保持窄栏整洁 */
.layout-menu.el-menu--collapse :deep(.el-menu-item-group__title) {
  display: none;
}

.group-title {
  font-size: 12px;
}

.layout-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  /* 学籍公文(M11):头部为藏青横带(白/米字),替代 M10 的毛玻璃——
     R12 全站主题一致口径不变:深色模式下横带用夜航蓝,变量自动跟随(评审整改 B3) */
  background: var(--gb-navy);
  border-bottom: 1px solid var(--gb-line);
}

/* 横带内文字统一米/金色系 */
.layout-header :deep(.el-breadcrumb__inner),
.layout-header :deep(.el-breadcrumb__inner a),
.layout-header :deep(.el-breadcrumb__inner.is-link) {
  color: rgba(242, 236, 218, 0.75);
  font-weight: 500;
}

.layout-header :deep(.el-breadcrumb__inner a:hover),
.layout-header :deep(.el-breadcrumb__inner.is-link:hover) {
  color: var(--gb-gold-2);
}

/* 头部图标钮:统一悬浮芯片反馈(折叠/铃铛/主题) */
.collapse-btn,
.notify-bell,
.theme-toggle {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 34px;
  height: 34px;
  border-radius: 3px;
  cursor: pointer;
  color: rgba(242, 236, 218, 0.8);
  transition:
    background-color 0.2s var(--gb-ease),
    color 0.2s var(--gb-ease);
}

.collapse-btn:hover,
.notify-bell:hover,
.theme-toggle:hover {
  background: rgba(200, 174, 103, 0.16);
  color: var(--gb-gold-2);
}

/* 铃铛摆动:新通知到达时触发一次(M10) */
.notify-bell.is-swing {
  animation: gb-swing 1.1s ease;
  transform-origin: top center;
}

.header-left {
  display: flex;
  align-items: center;
  gap: 14px;
}

.collapse-btn {
  cursor: pointer;
  color: #606266;
}

.header-right {
  display: flex;
  align-items: center;
  gap: 22px;
}

.notify-bell {
  display: inline-flex;
  cursor: pointer;
  color: #606266;
}

/* 铃铛下拉面板(M7):标题行 + 最近未读列表 + 查看全部页脚 */
.bell-panel {
  display: flex;
  flex-direction: column;
}

.bell-panel-header {
  padding-bottom: 8px;
  border-bottom: 1px solid var(--el-border-color-lighter);
  font-size: 14px;
  font-weight: 600;
  color: var(--el-text-color-primary);
}

.bell-list {
  display: flex;
  flex-direction: column;
  max-height: 280px;
  overflow-y: auto;
}

.bell-item {
  display: flex;
  align-items: flex-start;
  gap: 8px;
  padding: 10px 0;
  border-bottom: 1px solid var(--el-border-color-lighter);
}

.bell-item:last-child {
  border-bottom: none;
}

/* 未读左点:与通知中心列表同口径(服务端未读语义色) */
.bell-item-dot {
  width: 7px;
  height: 7px;
  margin-top: 6px;
  border-radius: 50%;
  background-color: var(--el-color-danger);
  flex-shrink: 0;
}

.bell-item-body {
  min-width: 0;
  flex: 1;
}

.bell-item-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--el-text-color-primary);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.bell-item-time {
  margin-top: 2px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.bell-panel-footer {
  padding-top: 8px;
  border-top: 1px solid var(--el-border-color-lighter);
  text-align: center;
}

.theme-toggle {
  outline: none;
}

/* 横带内用户名/姓名为米白字(浅深主题横带同为藏青系,无需分写) */
.user-entry {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  cursor: pointer;
  color: rgba(242, 236, 218, 0.9);
  outline: none;
  padding: 4px 10px;
  border-radius: 3px;
  transition: background-color 0.2s var(--gb-ease);
}

.user-entry:hover {
  background: rgba(200, 174, 103, 0.14);
}

/* 头像:金圈圆章(字母) */
.user-avatar {
  background: transparent;
  border: 1.5px solid var(--gb-gold-2);
  color: var(--gb-gold-2);
  font-family: var(--gb-serif);
  font-weight: 700;
  font-size: 13px;
}

.user-name {
  font-size: 13.5px;
}

.layout-main {
  /* M11:主区透出米色纸面(令牌层 body 底色),无极光 */
  background: transparent;
  padding: 18px;
}
</style>
