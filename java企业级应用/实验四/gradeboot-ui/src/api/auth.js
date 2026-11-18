import request from '@/api/request'

/**
 * 认证模块 API(M2):
 * 全部经由 api/request.js 实例发起(全局约定 10,禁止裸 axios)。
 * login/captcha/refresh 属"免鉴权"接口:请求配置打 _authFree 标记,
 * 响应拦截器对其 401/423 不做单飞刷新与通用提示,由调用方自行处理
 * (登录页展示错误、单飞刷新流程兜底强制重登),防止刷新循环。
 */

/** 免鉴权接口标记:下划线字段仅存在于 axios 配置层,不会作为 HTTP 头发送 */
const authFreeConfig = () => ({ _authFree: true })

/**
 * 获取图形验证码(GET /api/auth/captcha,implement.md M2.1 允许 GET/POST 两种)。
 * @returns Promise<{enabled:boolean, cid?:string, image?:string}>
 *          enabled=false 表示后端已关闭验证码开关,前端隐藏验证码行
 */
export function captcha() {
  return request.get('/auth/captcha', authFreeConfig())
}

/**
 * 登录
 * @param {{username:string,password:string,cid?:string,code?:string}} data
 * @returns Promise<{accessToken:string, refreshToken:string, expiresInMinutes:number}>
 *          失败:code 401(用户名/密码/验证码错误)、423(锁定,message 含剩余分钟)
 */
export function login(data) {
  return request.post('/auth/login', data, authFreeConfig())
}

/**
 * 刷新令牌:旧 refresh 旋转作废并签发新对;旧 refresh 重放 → 423。
 * @param {string} refreshToken
 * @returns Promise<{accessToken:string, refreshToken:string, expiresInMinutes:number}>
 */
export function refresh(refreshToken) {
  return request.post('/auth/refresh', { refreshToken }, authFreeConfig())
}

/**
 * 退出登录:吊销 refreshToken(需 Bearer,由请求拦截器注入 access token)。
 * @param {string} refreshToken
 * @returns Promise<null>
 */
export function logout(refreshToken) {
  return request.post('/auth/logout', { refreshToken })
}

/**
 * 当前登录用户信息:用户快照 + 权限码 + MENU 权限树。
 * @returns Promise<{user:{id,username,realName,roles,dataScope}, permissions:string[], menus:Array}>
 */
export function me() {
  return request.get('/auth/me')
}

/**
 * 签发 SSE 专用短时 token(GET /api/auth/sse-token,需登录态,M7 SSE 通道鉴权)。
 *
 * 背景:EventSource 无法携带 Authorization 头,SSE token 只能走 URL query
 * (?access_token=),进入 URL 即有被访问日志/代理日志留痕的风险——故该通道
 * 用 5 分钟短 TTL 专用 token(后端 AuthController.sseToken,四参重载签发),
 * 把 URL 暴露面从常规 access 的 2h 收敛到 5min。
 *
 * 调用方(stores/notify.js connectSse):每次建立/重连 SSE 前都重新取一次;
 * 3s 重连间隔内 5min token 不会过期,极端过期场景由"下次重连重新取"自然修复。
 * 取号失败时调用方兜底用 auth store 的常规 accessToken(旧行为,不阻塞连接)。
 *
 * @returns Promise<{token:string, expiresInMinutes:number}> 短时 access token
 *          失败:code 401(未登录/token 失效,由请求层单飞刷新或强制重登处理)
 */
export function getSseToken() {
  return request.get('/auth/sse-token')
}
