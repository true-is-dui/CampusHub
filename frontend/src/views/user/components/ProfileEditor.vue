<template>
  <div>
  <el-dialog
      v-model="isEditing"
      class="profile-edit-dialog"
      title="编辑资料"
      width="min(560px, calc(100vw - 32px))"
      :close-on-click-modal="!saving"
      :close-on-press-escape="!saving"
      :show-close="!saving"
      @closed="handleEditClosed"
  >
    <el-form
        ref="editFormRef"
        :model="editForm"
        :rules="editRules"
        class="profile-edit-form"
        label-width="80px"
    >
      <el-form-item label="昵称" prop="nickname">
        <el-input v-model="editForm.nickname" placeholder="请输入昵称（1-20字符）">
          <template #suffix>
            <el-text size="small" type="info">{{ nameLength(editForm.nickname) }} / 20</el-text>
          </template>
        </el-input>
      </el-form-item>
      <el-form-item label="学院" prop="college">
        <el-input v-model="editForm.college" placeholder="请输入学院（最多50字符）" maxlength="50" show-word-limit />
      </el-form-item>
      <el-form-item label="联系方式" prop="contact">
        <el-input v-model="editForm.contact" placeholder="请输入联系方式（最多100字符）" maxlength="100" show-word-limit />
      </el-form-item>
    </el-form>
    <template #footer>
      <div class="edit-dialog-actions">
        <el-button size="large" :disabled="saving" @click="isEditing = false">取消</el-button>
        <el-button type="primary" size="large" :loading="saving" @click="handleSave">保存</el-button>
      </div>
    </template>
  </el-dialog>

  </div>
</template>

<script setup lang="ts">
import { nameLength, namePattern } from '@/utils/text'
import type { Schema, FormBody } from '@/api/types'
import type { FormInstance, FormRules } from 'element-plus'
import { computed, ref, reactive, watch, nextTick } from 'vue'
import { ElMessage } from 'element-plus'
import { errorMessage } from '@/api/error'
import { updateProfile } from '@/api/user'
import { useUserStore } from '@/store/user'
const userStore = useUserStore()
const userInfo = computed(() => userStore.userInfo)

const isEditing = defineModel<boolean>({ required: true })
const saving = ref(false)
const editFormRef = ref<FormInstance>()

const editForm = reactive({
  nickname: '',
  college: '',
  contact: ''
})

// 保存原始值（可能为 null），用于对比是否修改
const original = reactive<Pick<Schema<'UserMeResponse'>, 'nickname' | 'college' | 'contact'>>({
  nickname: '',
  college: null,
  contact: null
})

const editRules: FormRules = {
  nickname: [
    { pattern: namePattern, message: '昵称首尾不能有空白，内容不能含控制字符', trigger: 'blur' },
    { min: 1, max: 20, message: '昵称长度为 1-20 字符', trigger: 'blur' }
  ],
  college: [
    { max: 50, message: '学院名称不能超过 50 字符', trigger: 'blur' }
  ],
  contact: [
    { max: 100, message: '联系方式不能超过 100 字符', trigger: 'blur' }
  ]
}

function openProfileEditor() {
  const cur = userInfo.value
  if (!cur) return
  editForm.nickname = cur.nickname || ''
  editForm.college = cur.college || ''
  editForm.contact = cur.contact || ''
  // 保存原始值（保留 null）
  original.nickname = editForm.nickname
  original.college = cur.college  // 可能为 null
  original.contact = cur.contact  // 可能为 null
  nextTick(() => {
    editFormRef.value?.clearValidate()
  })
}

function handleEditClosed() {
  if (saving.value) return
  editFormRef.value?.clearValidate()
}

function isValueChanged(field: keyof typeof editForm) {
  const current = editForm[field]
  const prev = original[field]
  const normalize = (v: string | null) => (v === null || v === '' ? '' : v)
  return normalize(current) !== normalize(prev)
}

function showProfileSaveError(error: unknown) {
  ElMessage.error(errorMessage(error))
}

async function handleSave() {
  editForm.nickname = editForm.nickname.trim()
  const valid = await editFormRef.value?.validate().catch(() => false)
  if (!valid) return

  // 额外校验：昵称部分更新时不能清空（API 昵称 minLength=1）
  if (isValueChanged('nickname') && !editForm.nickname) {
    ElMessage.warning('昵称不能为空')
    return
  }

  const data: FormBody<'updateProfile', 'avatar'> = {}
  for (const field of ['nickname', 'college', 'contact'] as const) {
    if (isValueChanged(field)) data[field] = editForm[field]
  }

  if (!Object.keys(data).length) {
    isEditing.value = false
    return
  }

  saving.value = true
  try {
    await updateProfile(data, { silentError: true })
    await userStore.fetchUserInfo()

    ElMessage.success('保存成功')
    isEditing.value = false
  } catch (error) {
    showProfileSaveError(error)
  } finally {
    saving.value = false
  }
}

watch(isEditing, visible => { if (visible) openProfileEditor() })
</script>

<style scoped>
.profile-edit-form {
  padding-right: 4px;
}

:deep(.profile-edit-dialog) {
  border-radius: 8px;
}

:deep(.profile-edit-dialog .el-dialog__header) {
  padding: 20px 24px 12px;
  margin-right: 0;
}

:deep(.profile-edit-dialog .el-dialog__title) {
  color: var(--el-text-color-primary);
  font-size: 18px;
  font-weight: 700;
}

:deep(.profile-edit-dialog .el-dialog__body) {
  padding: 12px 24px 6px;
}

:deep(.profile-edit-dialog .el-dialog__footer) {
  padding: 14px 24px 22px;
}

.edit-dialog-actions {
  display: flex;
  justify-content: flex-end;
  gap: 12px;
}

</style>
