<script setup>
import { nextTick, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import CrudTable from '@/components/CrudTable.vue'
import {
  listRoles,
  createRole,
  updateRole,
  deleteRole,
  listPermissions,
  listRolePermissionIds,
  assignRolePermissions
} from '@/api/rbac'
import { normalizeTree, collectLeafKeys } from '@/utils/tree'

/**
 * RBAC 角色管理页(M3):内置角色(ADMIN/TEACHER/STUDENT)禁编辑禁删除
 * (前端禁用按钮 + 后端 409 双保险);分配权限走 el-tree(check-strictly=false 级联):
 * 回显只勾叶子(父级自动半选),提交 checked+halfChecked 全量数组,
 * 后端授权后 @CacheEvict userPerms——改权无需重登立即生效(M3 验收演示点)。
 * 按钮级权限码:rbac:role(plan §5.1,双登记见 api/rbac.js 清单)。
 */

// 内置三角色:code 命中即视为内置(禁编辑/删除按钮)
const BUILTIN_CODES = new Set(['ADMIN', 'TEACHER', 'STUDENT'])
const isBuiltin = (row) => BUILTIN_CODES.has(String(row?.code || '').toUpperCase())

// ---------- 表格列与搜索项 ----------
const columns = [
  { prop: 'id', label: 'ID', width: 72, align: 'center' },
  { prop: 'code', label: '角色编码', minWidth: 120 },
  { prop: 'name', label: '角色名称', minWidth: 120 },
  { prop: 'dataScope', label: '数据范围', width: 110, align: 'center', slot: true },
  { prop: 'userCount', label: '用户数', width: 88, align: 'center', slot: true },
  { prop: 'permCount', label: '权限数', width: 88, align: 'center', slot: true },
  { prop: 'remark', label: '备注', minWidth: 120, showOverflowTooltip: true }
]
const searches = [{ key: 'keyword', label: '关键字', placeholder: '编码 / 名称' }]

const tableRef = ref(null)
const fetchPage = (params) => listRoles(params)

// 数据范围 tag:ALL=全部数据(primary)/SELF=仅本人(success)/NONE=无(info)
const SCOPE_TAG = {
  ALL: { text: '全部数据', type: 'primary' },
  SELF: { text: '仅本人', type: 'success' },
  NONE: { text: '无权限', type: 'info' }
}
const scopeTag = (row) => SCOPE_TAG[row?.dataScope] || { text: row?.dataScope || '-', type: 'info' }

const countText = (value) => {
  const num = Number(value)
  return Number.isNaN(num) ? '-' : String(num)
}

// ---------- 新增/编辑抽屉 ----------
const drawerVisible = ref(false)
const isEdit = ref(false)
const submitting = ref(false)
const formRef = ref(null)
const editingId = ref(null)

const initForm = () => ({ code: '', name: '', dataScope: 'SELF', remark: '' })
const form = reactive(initForm())

const rules = {
  code: [
    { required: true, message: '请输入角色编码', trigger: 'blur' },
    { pattern: /^[A-Z0-9_]{2,32}$/, message: '2-32 位大写字母/数字/下划线', trigger: 'blur' }
  ],
  name: [{ required: true, message: '请输入角色名称', trigger: 'blur' }]
}

const openCreate = () => {
  isEdit.value = false
  editingId.value = null
  Object.assign(form, initForm())
  drawerVisible.value = true
}

const openEdit = (row) => {
  isEdit.value = true
  editingId.value = row.id
  Object.assign(form, initForm(), {
    code: row.code || '',
    name: row.name || '',
    dataScope: row.dataScope || 'SELF',
    remark: row.remark || ''
  })
  drawerVisible.value = true
}

const submitForm = async () => {
  await formRef.value?.validate()
  submitting.value = true
  try {
    if (isEdit.value) {
      await updateRole(editingId.value, { ...form })
      ElMessage.success('修改成功')
    } else {
      await createRole({ ...form })
      ElMessage.success('新增成功')
    }
    drawerVisible.value = false
    tableRef.value?.refresh()
  } catch (e) {
    // 编码冲突(409)等由请求层统一展示
  } finally {
    submitting.value = false
  }
}

const removeRole = async (row) => {
  try {
    await deleteRole(row.id)
    ElMessage.success('删除成功')
  } catch (e) {
    // 内置角色/被绑定/有子角色:后端 409 message 已展示
  } finally {
    tableRef.value?.refresh()
  }
}

// ---------- 分配权限(el-tree 级联勾选) ----------
const permDialogVisible = ref(false)
const permSubmitting = ref(false)
const permTarget = ref(null)
const permTreeRef = ref(null)
const permTreeData = ref([])
const permLoading = ref(false)
// 回显加载失败守卫(评审整改 A4):回显错位时误保存即清空授权,失败禁提交
const permLoadFailed = ref(false)

const TREE_PROPS = { label: 'name', children: 'children' }

/** 已选权限 ID 防御性归一:兼容 [{id,code}] 对象数组与 [id] 数组
 * (评审整改 A4 后端已返回 id 数组,归一仅保留防御,正常路径直通) */
const normalizePermIds = (list) =>
  (Array.isArray(list) ? list : [])
    .map((item) => (typeof item === 'object' && item !== null ? item.id : item))
    .filter((v) => v !== null && v !== undefined)

const openPermDialog = async (row) => {
  permTarget.value = row
  permDialogVisible.value = true
  permLoading.value = true
  permLoadFailed.value = false
  try {
    // 权限树与角色已选权限并行加载;树结构防御性归一(平铺则前端组装)
    const [treeData, grantedIds] = await Promise.all([
      listPermissions({ page: 1, size: 500 }),
      listRolePermissionIds(row.id)
    ])
    permTreeData.value = normalizeTree(treeData?.records || treeData)
    await nextTick()
    // 回显只勾叶子:父级由级联(check-strictly=false)自动半选,避免勾父带全子
    const leafKeys = collectLeafKeys(permTreeData.value).filter((key) =>
      normalizePermIds(grantedIds).includes(key)
    )
    permTreeRef.value?.setCheckedKeys(leafKeys)
  } catch (e) {
    // 回显失败禁止提交空数组:授权是高危操作,保存禁用 + 明确提示
    permLoadFailed.value = true
    ElMessage.warning('权限回显加载失败,为防误清空授权已禁用保存,请关闭后重试')
  } finally {
    permLoading.value = false
  }
}

const submitPerms = async () => {
  if (!permTarget.value) return
  if (permLoadFailed.value || permLoading.value) {
    ElMessage.warning('已授权限回显未就绪,禁止提交,请重新打开对话框')
    return
  }
  permSubmitting.value = true
  try {
    // 提交勾选 + 半选全量数组(半选父级也是被授权的 MENU 级节点)
    const checked = permTreeRef.value?.getCheckedKeys() || []
    const halfChecked = permTreeRef.value?.getHalfCheckedKeys() || []
    await assignRolePermissions(permTarget.value.id, [...checked, ...halfChecked])
    ElMessage.success('权限已更新,相关用户即时生效(无需重新登录)')
    permDialogVisible.value = false
    tableRef.value?.refresh()
  } catch (e) {
    // 提示由请求层统一处理
  } finally {
    permSubmitting.value = false
  }
}
</script>

<template>
  <div class="roles-page">
    <CrudTable
      ref="tableRef"
      :columns="columns"
      :searches="searches"
      :fetch="fetchPage"
      action-width="230"
    >
      <template #toolbar>
        <!-- 按钮级权限码:rbac:role(plan §5.1) -->
        <el-button v-permission="'rbac:role'" type="primary" @click="openCreate">新增角色</el-button>
      </template>

      <template #col-dataScope="{ row }">
        <el-tag :type="scopeTag(row).type" size="small">{{ scopeTag(row).text }}</el-tag>
      </template>

      <template #col-userCount="{ row }">{{ countText(row.userCount) }}</template>
      <template #col-permCount="{ row }">{{ countText(row.permCount) }}</template>

      <template #actions="{ row }">
        <!-- 本页全部写操作按钮:rbac:role;内置三角色禁编辑/删除(后端 409 双保险) -->
        <el-button
          v-permission="'rbac:role'"
          link
          type="primary"
          :disabled="isBuiltin(row)"
          @click="openEdit(row)"
        >编辑</el-button>
        <el-button v-permission="'rbac:role'" link type="primary" @click="openPermDialog(row)">分配权限</el-button>
        <el-popconfirm
          title="确认删除该角色？"
          confirm-button-text="删除"
          cancel-button-text="取消"
          confirm-button-type="danger"
          @confirm="removeRole(row)"
        >
          <template #reference>
            <el-button v-permission="'rbac:role'" link type="danger" :disabled="isBuiltin(row)">删除</el-button>
          </template>
        </el-popconfirm>
      </template>
    </CrudTable>

    <!-- 新增/编辑抽屉 -->
    <el-drawer
      v-model="drawerVisible"
      :title="isEdit ? '编辑角色' : '新增角色'"
      size="440px"
      :close-on-click-modal="false"
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-width="88px">
        <el-form-item label="角色编码" prop="code">
          <el-input v-model="form.code" placeholder="如 AUDIT_VIEWER" />
        </el-form-item>
        <el-form-item label="角色名称" prop="name">
          <el-input v-model="form.name" placeholder="如 审计查看员" />
        </el-form-item>
        <el-form-item label="数据范围" prop="dataScope">
          <el-select v-model="form.dataScope" style="width: 100%">
            <el-option label="全部数据(ALL)" value="ALL" />
            <el-option label="仅本人(SELF)" value="SELF" />
            <el-option label="无权限(NONE)" value="NONE" />
          </el-select>
        </el-form-item>
        <el-form-item label="备注" prop="remark">
          <el-input v-model="form.remark" type="textarea" :rows="3" placeholder="选填" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="drawerVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitForm">保存</el-button>
      </template>
    </el-drawer>

    <!-- 分配权限对话框:el-tree 级联勾选(check-strictly=false) -->
    <el-dialog
      v-model="permDialogVisible"
      :title="`分配权限 - ${permTarget?.name || permTarget?.code || ''}`"
      width="520px"
    >
      <div v-loading="permLoading" class="perm-tree-wrap">
        <el-tree
          ref="permTreeRef"
          :data="permTreeData"
          :props="TREE_PROPS"
          node-key="id"
          show-checkbox
          default-expand-all
        />
        <el-empty v-if="!permLoading && !permTreeData.length" description="暂无权限数据" :image-size="72" />
      </div>
      <template #footer>
        <el-button @click="permDialogVisible = false">取消</el-button>
        <el-button
          type="primary"
          :loading="permSubmitting"
          :disabled="permLoadFailed || permLoading"
          @click="submitPerms"
        >保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.perm-tree-wrap {
  max-height: 420px;
  overflow: auto;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 4px;
  padding: 8px;
}
</style>
