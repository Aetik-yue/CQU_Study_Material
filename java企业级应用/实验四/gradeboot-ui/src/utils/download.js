/**
 * 文件下载收口工具(M5):所有二进制下载(成绩导出 xlsx、M6 模板下载)统一走本模块,
 * 禁止业务代码散落 URL.createObjectURL 逻辑。配套 api 层约定:
 *   request.get(url, { responseType: 'blob', _rawResponse: true })
 * _rawResponse 走 api/request.js 的原始响应通道(拿到完整 response,含 headers),
 * 再交由 saveBlobResponse 完成"解析文件名 → ObjectURL → 隐形 a[download] 点击 → revoke"。
 */

/**
 * 从 Content-Disposition 响应头解析文件名。
 * 后端口径(implement.md 坑 12):attachment; filename*=UTF-8''<urlencoded>,
 * 优先解析 RFC 5987 形式(支持中文文件名),回退 filename="x" / filename=x;
 * 解析失败返回 null,由调用方以 classId 等口径兜底命名。
 * @param {string} header Content-Disposition 原始字符串
 * @returns {string|null} 文件名;无法解析返回 null
 */
export function parseFilenameFromDisposition(header) {
  if (!header || typeof header !== 'string') return null
  // RFC 5987:filename*=UTF-8''%E6%88%90%E7%BB%A9.xlsx(允许带引号包裹的变体)
  const rfc5987 = header.match(/filename\*\s*=\s*(?:UTF-8|utf-8)''([^;]+)/)
  if (rfc5987 && rfc5987[1]) {
    try {
      return decodeURIComponent(rfc5987[1].trim().replace(/^["']|["']$/g, ''))
    } catch (e) {
      // 百分号编码不合法:继续尝试普通 filename 形式
    }
  }
  // 普通形式:filename="scores.xlsx" / filename=scores.xlsx
  const plain = header.match(/filename\s*=\s*"?([^";]+)"?/)
  if (plain && plain[1]) {
    const name = plain[1].trim()
    try {
      return decodeURIComponent(name)
    } catch (e) {
      return name // 已是明文,原样返回
    }
  }
  return null
}

/**
 * 保存 blob 响应为浏览器下载。
 * @param {object} response axios 完整响应(经 _rawResponse:true 通道),data 须为 Blob
 * @param {string} fallbackName Content-Disposition 解析失败时的兜底文件名
 * @returns {string} 实际使用的文件名(调用方可用于成功提示)
 */
export function saveBlobResponse(response, fallbackName) {
  const blob = response && response.data
  if (!(blob instanceof Blob)) {
    throw new Error('下载响应不是二进制流,已放弃保存')
  }
  const filename =
    parseFilenameFromDisposition(response.headers && response.headers['content-disposition']) ||
    fallbackName ||
    'download'
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = filename
  link.style.display = 'none'
  document.body.appendChild(link)
  link.click()
  document.body.removeChild(link)
  // 延迟释放:立即 revoke 在部分浏览器(下载任务尚未接管)会中断下载,延迟 1s 兜稳
  window.setTimeout(() => URL.revokeObjectURL(url), 1000)
  return filename
}
