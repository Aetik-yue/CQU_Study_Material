<script setup>
import { useRouter } from 'vue-router'

// 通用"建设中"占位页:
// 1) M2 动态路由的统一落点——ROUTE_MAP 中 18 个待实装 MENU 指向本页(M3-M7 逐个替换);
// 2) 404 兜底页(router/index.js 的 NotFound 通配路由)。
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
