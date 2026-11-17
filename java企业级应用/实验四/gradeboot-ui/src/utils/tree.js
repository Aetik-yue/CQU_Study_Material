/**
 * 树结构工具(M3 RBAC 管理页共用):平铺列表 ↔ 树形结构互转。
 * 使用方:roles 页权限树勾选、permissions 页树形表格——后端列表接口返回的
 * 数据可能是平铺(带 parentId)或已组装的树(带 children),统一先经
 * normalizeTree 兜底,前端不依赖后端树组装细节(防御性渲染约定)。
 */

/**
 * 平铺列表转树:按 parentKey 分组挂载,parentId 为 0/null/undefined 的为根节点。
 * 同级顺序保持原数组顺序(后端按 sort 升序返回时结果即有序)。
 * @param {Array<{id:number|string}>} list 平铺节点列表
 * @param {{idKey?:string,parentKey?:string,childrenKey?:string}} options 字段名映射
 * @returns {Array} 树形数组(每个根节点挂 childrenKey 子数组,叶子 children 为空数组)
 */
export function toTree(list, options = {}) {
  const idKey = options.idKey || 'id'
  const parentKey = options.parentKey || 'parentId'
  const childrenKey = options.childrenKey || 'children'
  const nodes = Array.isArray(list) ? list : []
  const byId = new Map()
  const roots = []
  for (const node of nodes) {
    byId.set(node[idKey], { ...node, [childrenKey]: [] })
  }
  for (const node of nodes) {
    const built = byId.get(node[idKey])
    const parent = byId.get(node[parentKey])
    if (parent && parent !== built) {
      parent[childrenKey].push(built)
    } else {
      roots.push(built)
    }
  }
  return roots
}

/**
 * 树数据规范化兜底:入参已是树(节点带非空 children)则原样返回;
 * 否则视为平铺列表按 toTree 组装。供"后端返回结构不确定"的防御性场景。
 * @param {Array} data 树或平铺列表
 * @param {object} options 同 toTree
 * @returns {Array} 树形数组
 */
export function normalizeTree(data, options = {}) {
  if (!Array.isArray(data) || data.length === 0) return []
  const childrenKey = options.childrenKey || 'children'
  const hasChildren = data.some(
    (node) => Array.isArray(node?.[childrenKey]) && node[childrenKey].length > 0
  )
  return hasChildren ? data : toTree(data, options)
}

/**
 * 收集树中全部叶子节点(无子节点)的 key:权限树回显只勾叶子,
 * 父级由 el-tree 的级联(check-strictly=false)自动置半选。
 * @param {Array} tree 树形数组
 * @param {{idKey?:string,childrenKey?:string}} options 字段名映射
 * @returns {Array<number|string>} 叶子节点 key 列表
 */
export function collectLeafKeys(tree, options = {}) {
  const idKey = options.idKey || 'id'
  const childrenKey = options.childrenKey || 'children'
  const leaves = []
  const walk = (nodes) => {
    for (const node of nodes || []) {
      const children = node[childrenKey]
      if (Array.isArray(children) && children.length > 0) {
        walk(children)
      } else {
        leaves.push(node[idKey])
      }
    }
  }
  walk(tree)
  return leaves
}
