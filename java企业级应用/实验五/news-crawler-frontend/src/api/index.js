import axios from 'axios'

/**
 * Axios 实例配置，自动注入管理员令牌 X-Admin-Token 并统一解包 ApiResponse。
 */
const http = axios.create({
  baseURL: '/api',
  timeout: 60000
})

http.interceptors.request.use((config) => {
  const token = localStorage.getItem('cqu_admin_token') || ''
  if (token) {
    config.headers['X-Admin-Token'] = token
  }
  return config
})

http.interceptors.response.use(
  (res) => {
    if (res.config.responseType === 'blob') {
      return res.data
    }
    const payload = res.data
    if (payload && typeof payload.code === 'number' && payload.code !== 200) {
      return Promise.reject(new Error(payload.message || '请求失败'))
    }
    return payload?.data
  },
  (err) => {
    const msg = err.response?.data?.message || err.message || '网络异常'
    return Promise.reject(new Error(msg))
  }
)

export const newsApi = {
  list: (params) => http.get('/news', { params }),
  detail: (id) => http.get(`/news/${id}`),
  like: (id) => http.post(`/news/${id}/like`),
  toggleStar: (id) => http.post(`/news/${id}/star`),
  remove: (id) => http.delete(`/news/${id}`),
  hot: () => http.get('/news/hot'),
  stats: () => http.get('/news/stats'),
  exportCsv: (params) => http.get('/news/export', { params, responseType: 'blob' })
}

export const crawlerApi = {
  status: () => http.get('/crawler/status'),
  sources: () => http.get('/crawler/sources'),
  addSource: (data) => http.post('/crawler/sources', data),
  toggleSource: (code) => http.patch(`/crawler/sources/${code}/toggle`),
  runAll: () => http.post('/crawler/run'),
  runSingle: (code) => http.post(`/crawler/run/${code}`),
  logs: () => http.get('/crawler/logs')
}
