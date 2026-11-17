import { fileURLToPath, URL } from 'node:url'

import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

// https://vite.dev/config/
export default defineConfig({
  plugins: [vue()],
  server: {
    port: 5173,
    proxy: {
      // 业务接口代理到后端 8080(M2 起后端提供 /api/**)
      '/api': 'http://localhost:8080',
      // springdoc OpenAPI 文档(/v3/api-docs)代理,便于本地联调
      '/v3': 'http://localhost:8080'
    }
  },
  resolve: {
    alias: {
      '@': fileURLToPath(new URL('./src', import.meta.url))
    }
  }
})
