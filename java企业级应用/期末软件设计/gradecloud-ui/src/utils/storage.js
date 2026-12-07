/**
 * localStorage 读写收口工具（评审整改 B2：auth/permission 两 store 此前
 * 各自复制一份 readJson 实现，统一抽到本模块，读写删三函数全覆盖异常兜底）。
 *
 * 全局约定：前端本地持久化一律经由本模块操作 localStorage，禁止散落裸调
 * （key 常量仍由各调用方自持：gb_token_pair / gb_user / gb_perms / gb_menus / gb_theme）。
 *
 * 两族口径（评审整改第 2 轮 #4）：
 *  - JSON 系 readJson / writeJson / removeJson：值经 JSON.stringify/parse 往返，
 *    适用于对象/数组等结构化值（token 对、用户、权限码集合、菜单树）；
 *  - raw 系 readRaw / writeRaw：字符串原义存取（不做 JSON 序列化、不套引号），
 *    适用于 gb_theme 等非 JSON 裸字符串场景——main.js 与 MainLayout.vue 对
 *    gb_theme 的历史裸 localStorage 调用已改走 raw 系，是"禁止裸调"约定的
 *    唯一登记例外（收口后同样必须经本模块，不允许绕过）。
 */

/**
 * 从 localStorage 读 JSON。
 * 解析失败（手动篡改/脏数据/隐私模式写入失败）安全兜底 null，
 * 并顺手清除脏数据防反复解析失败。
 * @param {string} key localStorage 键名
 * @returns {any} 解析结果；不存在或解析失败返回 null
 */
export function readJson(key) {
  try {
    const raw = localStorage.getItem(key)
    if (!raw) return null
    return JSON.parse(raw)
  } catch (e) {
    try {
      localStorage.removeItem(key)
    } catch (e2) {
      // 隐私模式等极端场景 removeItem 也可能失败，静默兜底
    }
    return null
  }
}

/**
 * 向 localStorage 写 JSON（值先 JSON.stringify；null/undefined 语义为删除该键）。
 * @param {string} key localStorage 键名
 * @param {any} value 任意可 JSON 序列化值（null/undefined 执行 removeJson 语义）
 */
export function writeJson(key, value) {
  if (value === null || typeof value === 'undefined') {
    removeJson(key)
    return
  }
  try {
    localStorage.setItem(key, JSON.stringify(value))
  } catch (e) {
    // 写失败（隐私模式/容量满）静默兜底：本地持久化失败不应打断业务，
    // 内存态（Pinia store）仍在本轮会话内有效
  }
}

/**
 * 从 localStorage 删除键（不存在时静默）。
 * @param {string} key localStorage 键名
 */
export function removeJson(key) {
  try {
    localStorage.removeItem(key)
  } catch (e) {
    // 同 writeJson：静默兜底
  }
}

/**
 * 从 localStorage 读原始字符串（raw 系，不 JSON.parse，读到的即当初写入的
 * 原义字符串）。gb_theme 等非 JSON 场景专用——若走 readJson，'dark' 会被
 * JSON 引号包裹成 '"dark"'，原义口径被破坏。
 * @param {string} key localStorage 键名
 * @returns {string|null} 原义字符串；键不存在或读取失败返回 null
 */
export function readRaw(key) {
  try {
    return localStorage.getItem(key)
  } catch (e) {
    // 隐私模式等极端场景 getItem 也可能失败，静默兜底
    return null
  }
}

/**
 * 向 localStorage 写原始字符串（raw 系，不做 JSON.stringify，字符串原义落库）。
 * gb_theme 等非 JSON 场景专用；null/undefined 语义为删除该键（与 writeJson 口径一致，
 * 删除复用 removeJson——同为 removeItem 收口，键不存在静默）。
 * @param {string} key localStorage 键名
 * @param {string|null} value 原义字符串（null/undefined 执行 removeJson 语义）
 */
export function writeRaw(key, value) {
  if (value === null || typeof value === 'undefined') {
    removeJson(key)
    return
  }
  try {
    localStorage.setItem(key, value)
  } catch (e) {
    // 写失败（隐私模式/容量满）静默兜底，同 writeJson：本地持久化失败不应打断业务
  }
}
