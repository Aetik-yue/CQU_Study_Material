import request from '@/api/request'
import { saveBlobResponse } from '@/utils/download'

/**
 * 成绩/排名/统计模块 API(M5)——全部经由 api/request.js 实例发起(全局约定 10,
 * 禁止裸 axios);base 已是 /api。字段与 M5 后端契约钉死,消费方一字不差。
 *
 * ===== 端点与权限码对照(§5.1 + 附录A 坑 30 双登记纪律前端侧登记) =====
 *   GET  /api/classes/{id}/scores    score:list(仅任教教师/ADMIN)  → List<ScoreEntryVO>
 *   PUT  /api/scores/{scoreId}       score:edit                     → 分项部分更新(数字或省略)
 *   POST /api/scores/generate        score:generate                 → 模拟生成全班分项(保持草稿)
 *   POST /api/scores/publish         score:publish                  → 发布(缺分项 400:还有 N 名学生成绩未录完)
 *   GET  /api/scores/export          score:list                     → xlsx 二进制(blob 下载)
 *   GET  /api/scores/template        score:import(M6)               → xlsx 模板二进制(blob 下载)
 *   POST /api/scores/import          score:import(M6)               → multipart(file+classId)→{taskNo,totalRows}
 *   GET  /api/rank/class/{id}        rank:view(教师/ADMIN)         → List<RankVO>
 *   GET  /api/my/scores              my:score(STUDENT;URL 规则特例,坑 30) → List<MyScoreVO>
 *   GET  /api/rank/gpa               my:score(学生本人 GPA 排名;rank:view 仅教师/ADMIN 查班级排名,
 *                                     学生防 URL 级越权走 my:score——坑 30 规则表特例) → GpaRankVO
 *   GET  /api/my/radar               my:score(M5 契约补齐:学生本人雷达专用端点,studentId 由后端
 *                                     从登录态解析;stats/radar/{id} 挂 stats:view 学生会被拦) → RadarVO
 *   GET  /api/stats/radar/{sid}      stats:view                     → RadarVO(教师/ADMIN analysis 页查指定学生)
 *   GET  /api/stats/class/{id}       stats:view                     → ClassStatsVO
 *   GET  /api/stats/bigscreen        stats:view                     → List<ClassCompareVO>
 *
 * 班级下拉数据源:GET /api/classes(教师任教班列表,数据权限已过滤)与 api/biz.js
 * 的 listClasses 为同一端点,复用之,不在此重复封装(避免双处维护)。
 *
 * ===== 契约备注(评审留痕) =====
 * 1) 分项字段名固定 ordinary/midTerm/experiment/finalExam(注意不是 midTermExam/finalExam);
 * 2) rank/totalCount/enrolledCount 等计数字段后端已按坑 25 字段级豁免序列化为 JSON 数值,
 *    可直接参与运算,前端仅做 Number() 防御兜底;
 * 3) MyScoreVO.studentId 为 M5 契约新增字段(后端已落地:RankService.myScores 组装时
 *    按登录态回填本人档案 id,全局 Long→字符串序列化);学生端"我的雷达"已改走
 *    GET /api/my/radar(M5 契约补齐,studentId 由后端解析,不依赖前端拼路径),
 *    GET /api/stats/radar/{studentId} 仅教师/ADMIN analysis 页使用(stats:view)。
 *
 * ===== M6 模板导入链路(与 M6 后端工程师钉死) =====
 *   下载模板 GET /api/scores/template → 上传 POST /api/scores/import(multipart)
 *   → 立即建 biz_task(QUEUED) 返回 taskNo → 前端轮询 GET /api/tasks/{taskNo}
 *   → 终态(SUCCESS/FAILED/CANCELLED)停轮询。任务查询/取消端点(/api/tasks)按
 *   implement.md 定界口径归属 rbac 模块,封装在 api/rbac.js(getTask/cancelTask),
 *   本文件不重复封装(避免双处维护,见文件头班级下拉同例)。
 */

// ==================== 成绩录入(/api/classes/{id}/scores、/api/scores) ====================

/**
 * 班级成绩表(score:list,仅任教教师/ADMIN)
 * @param {number|string} classId 教学班 ID
 * @returns Promise<Array<{scoreId,studentId,studentName,sno,ordinary,midTerm,experiment,
 *          finalExam,total,grade,status,publishedAt}>> ScoreEntryVO 全量 list(非分页)
 */
export const listClassScores = (classId) => request.get(`/classes/${classId}/scores`)

/**
 * 分项录入(PUT /api/scores/{scoreId},score:edit):部分更新,body 仅携带变更项,
 * 后端自动重算 total/grade(总分/等级一律以后端为准,前端不本地推算)。
 * @param {number|string} scoreId 成绩行 ID
 * @param {{ordinary?:number,midTerm?:number,experiment?:number,finalExam?:number}} data
 */
export const updateScoreItem = (scoreId, data) => request.put(`/scores/${scoreId}`, data)

/**
 * 模拟生成(score:generate):按 SimulateStrategy 正态分布生成全班四分项,status 保持草稿
 * @param {number|string} classId 教学班 ID
 */
export const generateScores = (classId) => request.post('/scores/generate', { classId })

/**
 * 发布成绩(score:publish):全部分项齐→重算→status=1→published_at→通知/SSE 事件;
 * 缺分项后端 400,message "还有 N 名学生成绩未录完"(由请求层直接展示)。
 * 全已发布班幂等短路时 message="成绩已全部发布，无变更"(data 为 null)——该结论
 * 必须让调用方原样展示,故走 _keepEnvelope 信封通道(默认解包只给 data 会丢失它)。
 * @param {number|string} classId 教学班 ID
 * @returns Promise<{code:number,message:string,data:number|null}> 完整 Result 信封
 */
export const publishScores = (classId) =>
  request.post('/scores/publish', { classId }, { _keepEnvelope: true })

/**
 * 导出成绩 xlsx(score:list):SXSSF 带样式导出;blob 下载走 _rawResponse 原始响应通道,
 * 文件名从 Content-Disposition(filename*=UTF-8'')解析,失败兜底 classId 命名。
 * @param {number|string} classId 教学班 ID
 * @param {string} [fallbackName] 兜底文件名(默认 scores-class-{classId}.xlsx)
 * @returns Promise<string> 实际保存的文件名
 */
export async function exportScores(classId, fallbackName) {
  const response = await request.get('/scores/export', {
    params: { classId },
    responseType: 'blob',
    _rawResponse: true
  })
  return saveBlobResponse(response, fallbackName || `scores-class-${classId}.xlsx`)
}

// ==================== Excel 模板导入(M6,/api/scores/template、/api/scores/import) ====================

/**
 * 下载成绩导入模板(GET /api/scores/template,score:import):
 * XSSF 模板(表头 学号|平时|期中|实验|期末 + 示例行 + 填写说明 sheet)。
 * 坑 12 口径:后端响应头 Content-Disposition: attachment; filename*=UTF-8''<urlencoded>
 * (支持中文文件名),由 utils/download.js saveBlobResponse 解析;解析失败兜底
 * "成绩导入模板.xlsx"。blob 走 _rawResponse 原始响应通道,与 exportScores 同一口径。
 * @returns Promise<string> 实际保存的文件名
 */
export async function downloadTemplate() {
  const response = await request.get('/scores/template', {
    responseType: 'blob',
    _rawResponse: true
  })
  return saveBlobResponse(response, '成绩导入模板.xlsx')
}

/**
 * 上传成绩 Excel(POST /api/scores/import,score:import):
 * multipart(file + classId)。后端落 biz_task(QUEUED) 后立即返回任务号,
 * 解析/逐行校验/upsert 草稿在 taskExecutor 异步执行,前端凭 taskNo 轮询
 * GET /api/tasks/{taskNo}(api/rbac.js getTask)跟踪进度,终态停轮询。
 *
 * <p><strong>FormData 边界口径</strong>:axios 检测到 data 为 FormData 时会自动设置
 * multipart/form-data 并带上 boundary,故此处<strong>严禁手设 Content-Type</strong>
 * (手设会丢 boundary,后端 MultipartFile 直接取不到 file)。</p>
 *
 * @param {number|string} classId 目标教学班 ID
 * @param {File} file .xlsx 文件(调用方已校验扩展名)
 * @returns Promise<{taskNo:string,totalRows:number}> Result.data:任务号与总行数
 */
export const importScores = (classId, file) => {
  const form = new FormData()
  form.append('file', file)
  form.append('classId', classId)
  return request.post('/scores/import', form)
}

// ==================== 排名查询(/api/rank、/api/my) ====================

/**
 * 班级排名(rank:view,仅 status=1 已发布成绩参与)
 * @param {number|string} classId 教学班 ID
 * @returns Promise<Array<{studentId,studentName,sno,total,rank,totalCount}>> RankVO list
 *          rank/totalCount 为 JSON 数值(坑 25 豁免),可直接运算
 */
export const classRank = (classId) => request.get(`/rank/class/${classId}`)

/**
 * 本人成绩单(my:score,STUDENT):每门课附 rank/totalCount(发布后才可见,草稿返回 null);
 * VO 含契约字段 studentId(后端按登录态回填本人档案 id,见文件头备注 3,
 * 供学生端雷达取本人档案 id 与路径口径核对)。
 * @returns Promise<Array<{studentId,classId,className,courseName,credit,teacherName,
 *          ordinary,midTerm,experiment,finalExam,total,grade,status,publishedAt,
 *          rank,totalCount}>>
 */
export const myScores = () => request.get('/my/scores')

/**
 * 行政班 GPA 排名(my:score,STUDENT 本人;逐课绩点×学分加权):
 * @returns Promise<{adminClass,gpa,rank,totalCount,
 *          neighbors:Array<{position,nameMasked,gpa}>,publishedCourseCount}>
 *          neighbors 为前后一名(姓名脱敏如"张*"),均为 JSON 数值
 */
export const gpaRank = () => request.get('/rank/gpa')

// ==================== 统计(/api/my/radar、/api/stats) ====================

/**
 * 学生本人四分项雷达(my:score,STUDENT 本人专用,M5 契约补齐):
 * GET /api/my/radar——studentId 由后端从登录态(UserContext)反查本人档案解析,
 * 不信任前端参数;不再拼 /api/stats/radar/{studentId}(stats:view 仅教师/ADMIN,
 * 学生调用 URL 级 403)。
 * @returns Promise<{indicators:string[],student:Array<number|null>,classAvg:number[]}>
 *          student 未录分项为 null,前端图表按 0 占位渲染(表格口径仍显示"-")
 */
export const studentRadar = () => request.get('/my/radar')

/**
 * 指定学生四分项雷达(stats:view,教师/ADMIN analysis 页专用):
 * GET /api/stats/radar/{studentId};学生本人雷达勿用本函数(见 studentRadar)。
 * @param {number|string} studentId 学生 ID
 * @returns Promise<{indicators:string[],student:Array<number|null>,classAvg:number[]}>
 */
export const studentRadarById = (studentId) => request.get(`/stats/radar/${studentId}`)

/**
 * 班级统计(stats:view):直方图分箱 + 均值/及格率/优秀率
 * @param {number|string} classId 教学班 ID
 * @returns Promise<{avg,max,min,passRate,excellentRate,bins:Array<{label,count}>}>
 *          分箱口径 0-59/60-69/70-79/80-89/90-100;比率类为百分数数值
 */
export const classStats = (classId) => request.get(`/stats/class/${classId}`)

/**
 * 多班对比大屏数据(stats:view,深色大屏数据源)
 * @returns Promise<Array<{classId,className,courseName,teacherName,avg,passRate,
 *          excellentRate,top10:Array<{studentName,total}>}>> ClassCompareVO list
 */
export const bigscreenStats = () => request.get('/stats/bigscreen')

/**
 * 仪表盘统计(GET /api/dashboard/stats,M7):按登录角色由后端裁剪返回,
 * 前端不自行按角色拼口径,只消费 cards/trend7d。
 * @returns Promise<{role:string,cards:Array<{key,label,value}>,trend7d:Array<{date,count}>}>
 *          role: ADMIN/TEACHER/STUDENT(服务端按 LoginUser 判定);
 *          cards: 角色裁剪后的指标卡(ADMIN 全库计数+今日审计+任务脉动;
 *                 TEACHER 任教班计数+待发布;STUDENT 选课数+GPA+未读);
 *          trend7d: 近 7 日审计折线(date 'MM-dd'——后端 DashboardService
 *                   TREND_LABEL 已格式化,前端原样渲染横轴;count 数值)
 */
export const dashboardStats = () => request.get('/dashboard/stats')
