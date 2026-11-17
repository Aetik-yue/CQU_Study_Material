<script setup>
// M0 主布局壳:el-container 三段结构(aside 菜单 / header 顶栏 / main 路由出口)。
// M2 扩展点:aside 由 stores/permission.js 的 menuTree 动态渲染(含 icon);
// header 增加通知红点 badge、深浅主题切换、用户下拉(个人中心/退出)。
</script>

<template>
  <el-container class="main-layout">
    <el-aside width="220px" class="layout-aside">
      <el-menu default-active="dashboard" class="layout-menu">
        <!-- TODO(M2): 删除占位项,按 menuTree 递归渲染真实菜单 -->
        <el-menu-item index="dashboard">
          <el-icon><HomeFilled /></el-icon>
          <span>首页(占位)</span>
        </el-menu-item>
      </el-menu>
    </el-aside>
    <el-container>
      <el-header class="layout-header">
        <span class="header-title">学生成绩管理系统</span>
        <span class="header-tip">M0 骨架:顶栏占位</span>
      </el-header>
      <el-main class="layout-main">
        <router-view />
      </el-main>
    </el-container>
  </el-container>
</template>

<style scoped>
.main-layout {
  height: 100vh;
}

.layout-aside {
  background-color: #001529;
}

.layout-menu {
  border-right: none;
  background-color: #001529;
}

.layout-menu :deep(.el-menu-item) {
  color: rgba(255, 255, 255, 0.65);
}

.layout-menu :deep(.el-menu-item.is-active) {
  color: #409eff;
}

.layout-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  border-bottom: 1px solid #e4e7ed;
  background-color: #ffffff;
}

.header-title {
  font-size: 16px;
  font-weight: 600;
  color: #303133;
}

.header-tip {
  font-size: 12px;
  color: #909399;
}

.layout-main {
  background-color: #f5f7fa;
}
</style>
