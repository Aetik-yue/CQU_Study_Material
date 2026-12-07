import request from '@/api/request'

/**
 * RBAC 管理模块 API(M3,plan §5.1 权威表)——users/roles/permissions/resources/audits/tasks
 * 全部端点封装。全部经由 api/request.js 实例发起(全局约定 10,禁止裸 axios);
 * base 已是 /api,此处路径均为相对路径。
 *
 * ===== 权限码清单(plan §5.1,/api/rbac/* 全部 CRUD 与动作共用模块级码) =====
 *   rbac:user   /api/rbac/users      列表/新增/修改/删除/启停/分配角色/重置密码
 *   rbac:role   /api/rbac/roles      列表/新增/修改/删除/分配权限
 *   rbac:perm   /api/rbac/permissions 列表/新增/修改/删除
 *   rbac:res    /api/rbac/resources  列表/新增/修改/删除
 *   rbac:audit  /api/rbac/audits     审计查询(只读)
 *   rbac:task   /api/tasks           任务列表/详情/取消(详情只读;M6 增加取消动作,
 *                                     注意非 /rbac/tasks;查询/取消均挂 rbac:task)
 * v-permission 按钮级指令与上述码一一对应(双登记纪律前端侧,M8 反射断言兜底)。
 */

// ==================== 用户(/api/rbac/users) ====================

/**
 * 用户分页列表
 * @param {{page:number,size:number,keyword?:string,status?:number|string}} params
 * @returns Promise<{records,total,size,current}> 记录含 roleNames 角色名数组
 *          (角色列 tag 组渲染)与 roleIds 角色 id 数组(分配角色对话框回显,评审整改 A3)
 */
export const listUsers = (params) => request.get('/rbac/users', { params })

/**
 * 新增用户(password 必填:users 页创建的即登录账号本身,UserCreateDTO.password @NotBlank)
 * @param {{username:string,password:string,realName?:string,email?:string,phone?:string,status?:number}} data
 */
export const createUser = (data) => request.post('/rbac/users', data)

/** 修改用户基础信息(username 禁改,后端拦截) */
export const updateUser = (id, data) => request.put(`/rbac/users/${id}`, data)

/** 删除用户(admin/当前登录用户自身由后端 409/400 拦截,message 统一展示) */
export const deleteUser = (id) => request.delete(`/rbac/users/${id}`)

/** 启用/禁用用户(body={status},1 启用 0 禁用;禁用自己后端拦截) */
export const updateUserStatus = (id, status) => request.put(`/rbac/users/${id}/status`, { status })

/**
 * 分配角色(body={roleIds:[...]} 包装对象,后端 UserRoleAssignDTO 期待 roleIds 字段;
 * 后端分配后 evictUser 权限缓存闭环——评审整改 A3 契约修复,裸数组会 400)
 * @param {number|string} id 用户 ID
 * @param {Array<number|string>} roleIds 角色 ID 数组
 */
export const assignUserRoles = (id, roleIds) =>
  request.put(`/rbac/users/${id}/roles`, { roleIds })

/** 重置密码(body={password},重置同时解锁 LoginGuard) */
export const resetUserPassword = (id, password) =>
  request.put(`/rbac/users/${id}/password`, { password })

// ==================== 角色(/api/rbac/roles) ====================

/**
 * 角色分页列表
 * @param {{page:number,size:number,keyword?:string}} params
 * @returns Promise<{records,total,size,current}> 记录含 userCount/permCount 计数
 *          (后端 RoleVO 字段名 permCount,评审整改 A3 前端对齐)
 */
export const listRoles = (params) => request.get('/rbac/roles', { params })

/** 新增角色 */
export const createRole = (data) => request.post('/rbac/roles', data)

/** 修改角色(内置角色 ADMIN/TEACHER/STUDENT code 禁改,后端拦截) */
export const updateRole = (id, data) => request.put(`/rbac/roles/${id}`, data)

/** 删除角色(内置角色/被用户绑定/有子角色由后端 409 拦截) */
export const deleteRole = (id) => request.delete(`/rbac/roles/${id}`)

/**
 * 角色已授权限(回显用):后端返回权限 id 数组(评审整改 A4:整改前返回权限码字符串,
 * 前端树叶子按 id 勾选恒不命中导致回显错位);Long 全局序列化为字符串防 JS 精度丢失,
 * 与权限树节点 id 同口径,调用方保留防御性归一。
 * @returns Promise<Array<number|string>> 权限 id 数组(升序去重)
 */
export const listRolePermissionIds = (id) => request.get(`/rbac/roles/${id}/permissions`)

/**
 * 分配角色权限(body={permissionIds:[...]} 包装对象,后端 RolePermissionAssignDTO
 * 期待 permissionIds 字段,评审整改 A3 契约修复,裸数组会 400;含 checked+halfChecked 父级;
 * 后端授权后 evictAllUsers,改权无需重登立即生效——M3 验收演示点)
 * @param {number|string} id 角色 ID
 * @param {Array<number|string>} permissionIds 权限 ID 数组
 */
export const assignRolePermissions = (id, permissionIds) =>
  request.put(`/rbac/roles/${id}/permissions`, { permissionIds })

// ==================== 权限(/api/rbac/permissions) ====================

/**
 * 权限列表(MENU/OP 树,树表格与角色授权树共用数据源):
 * size 传大值一次拉全(种子约 60 条);返回平铺或树均可,前端 utils/tree.js normalizeTree 兜底。
 * @param {{page?:number,size?:number,keyword?:string,type?:string}} params
 */
export const listPermissions = (params) => request.get('/rbac/permissions', { params })

/** 新增权限(type MENU 必填 path,后端校验;新增子项时 body 携带 parentId) */
export const createPermission = (data) => request.post('/rbac/permissions', data)

/** 修改权限(有子权限/被角色引用时禁删由后端 409 拦截) */
export const updatePermission = (id, data) => request.put(`/rbac/permissions/${id}`, data)

/** 删除权限(有子权限/被引用由后端 409 拦截) */
export const deletePermission = (id) => request.delete(`/rbac/permissions/${id}`)

// ==================== 资源(/api/rbac/resources) ====================

/**
 * 资源分页列表(sys_resource 仅 M3 资源管理演示与资源级校验,不承载 URL 映射——plan §5.1 注)
 * @param {{page:number,size:number,keyword?:string,method?:string,status?:number|string}} params
 */
export const listResources = (params) => request.get('/rbac/resources', { params })

/** 新增资源(code/name/url/method/status) */
export const createResource = (data) => request.post('/rbac/resources', data)

/** 修改资源 */
export const updateResource = (id, data) => request.put(`/rbac/resources/${id}`, data)

/** 删除资源 */
export const deleteResource = (id) => request.delete(`/rbac/resources/${id}`)

// ==================== 审计(/api/rbac/audits,只读) ====================

/**
 * 审计日志分页查询(多条件:用户名/模块/结果/时间段+快捷预设)
 * @param {{page:number,size:number,username?:string,module?:string,
 *          result?:number|string,from?:string,to?:string,preset?:string}} params
 *          result 1 成功 0 失败;from/to 为 YYYY-MM-DD(含当天,后端解析);
 *          preset=today/yesterday/week(week=近 7 天,后端语义,preset 优先于 from/to)
 */
export const listAudits = (params) => request.get('/rbac/audits', { params })

// ==================== 任务(/api/tasks;评审整改 A3:后端 TaskController
// 基路径为 /api/tasks,原 /rbac/tasks 路径不存在;M6 增加取消动作) ====================

/**
 * 任务分页列表(M6 异步任务:Excel 导入等;状态机 QUEUED→RUNNING→SUCCESS/FAILED,
 * M6 增加人工取消终态 CANCELLED)
 * @param {{page:number,size:number,keyword?:string,status?:string}} params
 */
export const listTasks = (params) => request.get('/tasks', { params })

/**
 * 任务详情(implement.md M6 轮询口径:按任务号查询 GET /api/tasks/{no};
 * plan §5.1 表写作 {id},以后端实际路由为准——若后端按 id 出参,调用方仅需换实参)。
 * 消费方:rbac/tasks 页详情抽屉与列表轮询、score/center 导入进度面板(1.5s)。
 * @param {string|number} taskNo 任务号(biz_task.task_no)
 */
export const getTask = (taskNo) => request.get(`/tasks/${taskNo}`)

/**
 * 取消任务(POST /api/tasks/{taskNo}/cancel,rbac:task,M6):
 * 仅 QUEUED/RUNNING 可取消,终态后端 400(message 由请求层统一展示);
 * 取消成功后任务转 CANCELLED(终态),轮询自然停止。
 * @param {string|number} taskNo 任务号(biz_task.task_no)
 */
export const cancelTask = (taskNo) => request.post(`/tasks/${taskNo}/cancel`)
