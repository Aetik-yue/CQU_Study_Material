import request from '@/api/request'

/**
 * 个人中心 API(M7,implement.md M7.3):
 * 全部经由 api/request.js 实例发起(全局约定 10,禁止裸 axios);base 已是 /api。
 *
 * ===== 契约(与 M7 后端工程师钉死) =====
 *   GET  /api/profile           → data:{id,username,realName,email,phone,roles}
 *   PUT  /api/profile           → body {realName,email,phone}
 *   PUT  /api/profile/password  → body {oldPassword,newPassword}(校验失败 400 message)
 *
 * 安全口径(implement.md M7.3 安全设计点):改密成功后端 revokeAllByUser
 * 吊销全部 refresh token——前端收到成功即提示"请重新登录"并走 auth.logout()
 * 回登录页(不继续用旧会话发请求,旧 refresh 已被后端全吊销必然 401)。
 */

/**
 * 获取当前登录用户资料(以 /api/profile 为权威源,比 auth store 的 me 快照更新)
 * @returns Promise<{id,username,realName,email,phone,roles}> roles 为角色码数组
 */
export const getProfile = () => request.get('/profile')

/**
 * 更新资料(realName/email/phone;username 后端只读,前端表单同步禁用)
 * @param {{realName:string,email?:string,phone?:string}} data
 */
export const updateProfile = (data) => request.put('/profile', data)

/**
 * 修改密码:旧密码校验,成功后后端吊销全部 refresh(踢线口径)。
 * @param {{oldPassword:string,newPassword:string}} data
 *        失败 400(旧密码错误/新密码不合规)message 由请求层统一展示
 */
export const updatePassword = (data) => request.put('/profile/password', data)
