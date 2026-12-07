<script setup>
import { useRouter } from 'vue-router'

// 历史占位页:M3-M7 已逐项替换,当前无 MENU 指向本页(保留作通用 404/占位):
// 1) 404 兜底页(router/index.js 的 NotFound 通配路由,"页面不存在或暂无访问权限");
// 2) 通用占位——ROUTE_MAP 20 个 MENU 已全部指向真实页面(/mine/select 复用选课管理
//    组件学生视图分支,见 stores/permission.js),本页不再被任何 MENU 引用。
defineProps({
  title: { type: String, default: '建设中' }
})

const router = useRouter()

/** 返回上一页:无历史记录(如直达刷新)时回首页 */
const goBack = () => {
  if (window.history.length > 1) {
    router.back()
  } else {
    router.push('/')
  }
}
</script>

<template>
  <div class="placeholder-page">
    <el-card shadow="never" class="placeholder-card">
      <el-empty :description="title">
        <p class="placeholder-tip">该功能模块正在建设中，或当前账号暂无访问权限</p>
        <el-button type="primary" plain @click="goBack">返回上一页</el-button>
      </el-empty>
    </el-card>
  </div>
</template>

<style scoped>
.placeholder-page {
  display: flex;
  align-items: center;
  justify-content: center;
  min-height: 60vh;
}

.placeholder-card {
  width: 480px;
  border: none;
}

.placeholder-tip {
  margin: 0 0 16px;
  font-size: 13px;
  color: #909399;
}
</style>
