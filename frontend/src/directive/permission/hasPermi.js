 /**
 * v-hasPermi 操作权限处理
 * Copyright (c) 2019 ruoyi
 */
import useUserStore from '@/store/modules/user'

// VPP-MODULE: 演示模式（只读）下统一隐藏删除类按钮，
// 判定规则与后端 PermissionService#blockedInDemo 保持一致
const DEMO_BLOCKED_SUFFIX = [':remove', ':delete', ':clean', ':truncate', ':empty']

export default {
  mounted(el, binding, vnode) {
    const { value } = binding
    const all_permission = "*:*:*"
    const store = useUserStore()
    const permissions = store.demoReadOnly
      ? (store.permissions || []).filter(p => !DEMO_BLOCKED_SUFFIX.some(s => String(p).endsWith(s)))
      : (store.permissions || [])

    if (value && value instanceof Array && value.length > 0) {
      const permissionFlag = value

      const hasPermissions = permissions.some(permission => {
        return all_permission === permission || permissionFlag.includes(permission)
      })

      if (!hasPermissions) {
        el.parentNode && el.parentNode.removeChild(el)
      }
    } else {
      throw new Error(`请设置操作权限标签值`)
    }
  }
}
