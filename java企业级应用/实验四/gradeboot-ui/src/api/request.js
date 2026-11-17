import axios from 'axios'

// 全局请求超时时间(毫秒):抽为具名常量统一收口,避免魔法数字散落各处;
// 后续如需按接口差异化超时,以本常量为基准放宽/收紧
const REQUEST_TIMEOUT = 10_000

// 全局唯一 axios 实例:全部业务请求必须经由本实例发起,禁止裸 axios(implement.md 0-约定10)。
const request = axios.create({
  baseURL: '/api',
  timeout: REQUEST_TIMEOUT
})

// 请求拦截器:M0 暂为透传。
// TODO(M2): 从 stores/auth.js 取 token,注入 `Authorization: Bearer <access>`。
request.interceptors.request.use(
  (config) => config,
  (error) => Promise.reject(error)
)

// 响应拦截器:M0 暂为透传。
// TODO(M2): 统一解包 Result{code,message,data};
// code==401 时走"单飞"刷新(pending promise 队列,附录A 坑 8)→ 换新 token 对重放原请求;
// 刷新失败清 store 并跳转 /login;其余 code 统一 ElMessage 错误提示。
request.interceptors.response.use(
  (response) => response,
  (error) => Promise.reject(error)
)

export default request
