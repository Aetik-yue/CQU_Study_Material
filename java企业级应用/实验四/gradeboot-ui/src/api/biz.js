import request from '@/api/request'

/**
 * 业务管理模块 API(M4,plan §5.1 权威表)——students/teachers/courses/classes/selects
 * 全部经由 api/request.js 实例发起(全局约定 10,禁止裸 axios);base 已是 /api。
 *
 * ===== 权限码清单(plan §5.1,各模块 CRUD/动作按模块:操作分码) =====
 *   student:list/:create/:update/:delete   /api/students(ADMIN,TEACHER 仅 :list)
 *   teacher:list/:create/:update/:delete   /api/teachers(ADMIN,TEACHER 仅 :list)
 *   course:list/:create/:update/:delete    /api/courses(ADMIN,TEACHER 仅 :list)
 *   class:list/:create/:update/:delete     /api/classes(ADMIN,TEACHER 仅 :list)
 *   select:list/:select/:drop              /api/selects(ADMIN、STUDENT 本人)
 * v-permission 按钮级指令与上述码一一对应(双登记纪律前端侧)。
 * 数据权限口径:List 查询按 LoginUser.dataScope 强制过滤(TEACHER→teacher_id、
 * STUDENT→student_id),越权单查 403,前端不做二次裁剪只做防御性渲染。
 */

// ==================== 学生(/api/students) ====================

/**
 * 学生分页列表
 * @param {{page:number,size:number,keyword?:string,status?:number|string,adminClass?:string}} params
 * @returns Promise<{records,total,size,current}> 记录含 user_id 绑定账号有无判断
 */
export const listStudents = (params) => request.get('/students', { params })

/**
 * 新增学生(可选绑定新 STUDENT 账号:bindUsername/bindPassword 携带时后端
 * 自动建 sys_user 并回填 user_id;sno 唯一冲突后端 409,message 统一展示)
 * @param {{sno:string,name:string,gender?:number,major?:string,adminClass?:string,
 *          phone?:string,status?:number,bindUsername?:string,bindPassword?:string}} data
 */
export const createStudent = (data) => request.post('/students', data)

/** 修改学生(sno 修改唯一冲突后端 409) */
export const updateStudent = (id, data) => request.put(`/students/${id}`, data)

/** 删除学生(已被选课/成绩引用由后端按业务拦截) */
export const deleteStudent = (id) => request.delete(`/students/${id}`)

// ==================== 教师(/api/teachers) ====================

/**
 * 教师分页列表
 * @param {{page:number,size:number,keyword?:string,dept?:string}} params
 */
export const listTeachers = (params) => request.get('/teachers', { params })

/** 新增教师(可选绑定账号 bindUsername/bindPassword,同学生口径) */
export const createTeacher = (data) => request.post('/teachers', data)

/** 修改教师 */
export const updateTeacher = (id, data) => request.put(`/teachers/${id}`, data)

/** 删除教师 */
export const deleteTeacher = (id) => request.delete(`/teachers/${id}`)

// ==================== 课程(/api/courses) ====================

/**
 * 课程分页列表
 * @param {{page:number,size:number,keyword?:string,courseType?:string}} params
 *          courseType REQUIRED 必修 / ELECTIVE 选修 / EXPERIMENT 实验
 */
export const listCourses = (params) => request.get('/courses', { params })

/** 新增课程(credit DECIMAL(3,1)、hours INT) */
export const createCourse = (data) => request.post('/courses', data)

/** 修改课程 */
export const updateCourse = (id, data) => request.put(`/courses/${id}`, data)

/** 删除课程(被教学班引用由后端 409 拦截) */
export const deleteCourse = (id) => request.delete(`/courses/${id}`)

// ==================== 教学班(/api/classes) ====================

/**
 * 教学班分页列表(VO 组装含 courseName/teacherName/enrolledCount 关联列,
 * implement.md M4:Service 层组装禁止前端循环请求;enrolledCount 为后端
 * ClassVO 字段名,评审整改 A3 前端对齐)
 * @param {{page:number,size:number,keyword?:string,term?:string,status?:number|string}} params
 * @returns Promise<{records,total,size,current}> 记录含 courseName/teacherName/enrolledCount/capacity
 */
export const listClasses = (params) => request.get('/classes', { params })

/** 新增教学班(body 含 courseId/teacherId/term/capacity) */
export const createClass = (data) => request.post('/classes', data)

/** 修改教学班(classNo 修改唯一冲突后端 409) */
export const updateClass = (id, data) => request.put(`/classes/${id}`, data)

/** 删除教学班(已有选课/成绩由后端 409 拦截) */
export const deleteClass = (id) => request.delete(`/classes/${id}`)

// ==================== 选课(/api/selects) ====================

/**
 * 选课记录分页列表(select:list;ADMIN 全部、STUDENT 强制本人数据范围)
 * @param {{page:number,size:number,keyword?:string,classId?:number}} params
 * @returns Promise<{records,total,size,current}>
 *          记录含 studentName/sno/courseName/classNo/className/createdAt(以实际返回为准)
 */
export const listSelects = (params) => request.get('/selects', { params })

/**
 * 学生本人已选列表(学生视图"已选列表"数据源;后端已落地,评审整改 A2)。
 * GET /api/selects/mine(select:list 码,Service 强制 student_id=本人,
 * TEACHER/ADMIN 调用 403——仅 STUDENT 语义)。
 * @returns Promise<Array<{id,classId,studentName,studentSno,courseName,teacherName,
 *          classNo,className,term,status,createdAt}>> SelectVO 全量 list
 */
export const mySelects = () => request.get('/selects/mine')

/**
 * 学生可选教学班列表(学生视图班级卡片数据源;后端已落地,评审整改 A2)。
 * GET /api/selects/available(select:list 码,Service 强制 STUDENT 语义):
 * 仅返回 status=1、本人未选、余量 = capacity - enrolledCount > 0 的教学班
 * (已选班级不出现在卡片中,"我的已选课程"由 mySelects 提供)。
 * @returns Promise<Array<{id,classNo,name,courseName,teacherName,term,capacity,enrolledCount}>>
 *          enrolledCount 已是数值(坑 25 字段级豁免)
 */
export const listAvailableClasses = () => request.get('/selects/available')

/**
 * 选课(POST /api/selects/{classId};容量满/重复选课后端 409,message 统一展示,
 * 调用方 catch 后刷新列表保持视图一致)
 * @param {number|string} classId 教学班 ID
 */
export const selectClass = (classId) => request.post(`/selects/${classId}`)

/**
 * 退课(DELETE /api/selects/{classId};退课仅限未发布成绩的班级,后端 409 拦截)
 * @param {number|string} classId 教学班 ID
 */
export const dropClass = (classId) => request.delete(`/selects/${classId}`)
