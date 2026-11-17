import { usePermissionStore } from '@/stores/permission'

/**
 * v-permission 按钮/元素级权限指令(plan §5.2 三级鉴权前端侧第三级)。
 * 用法:
 *   v-permission="'score:edit'"                          单权限码
 *   v-permission="['score:edit', 'score:publish']"       数组=任一命中即渲染
 * 无权限时直接从 DOM 移除元素(el.parentNode.removeChild),比 v-if 隐藏更彻底。
 * 说明:会话期权限集不变更(变更口径=重新登录全生效,见 MainLayout.vue 注释),
 * 故仅在 mounted 校验一次,不做 updated 恢复(元素一旦移除无法原位找回)。
 */
export default {
  name: 'permission',
  mounted(el, binding) {
    const value = binding.value
    // 未传值 / 空值视为不做限制
    if (value === undefined || value === null || value === '') return
    if (Array.isArray(value) && value.length === 0) return
    const permission = usePermissionStore()
    if (!permission.has(value)) {
      el.parentNode?.removeChild(el)
    }
  }
}
