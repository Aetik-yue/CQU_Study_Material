import request from '@/api/request'

/**
 * AI 智能学业诊断与评语生成引擎 API（/api/ai/diagnosis/**）
 */

/**
 * 学生个人学业诊断与目标 GPA 推演
 * @param {{ studentId?: number|string, targetGpa?: number, plannedCredits?: number }} params
 */
export const diagnoseStudent = (params = {}) =>
  request.get('/ai/diagnosis/student', { params })

/**
 * 教学班 AI 学情诊断与教师个性化评语生成
 * @param {number|string} classId 教学班 ID
 */
export const diagnoseClass = (classId) =>
  request.get(`/ai/diagnosis/class/${classId}`)
