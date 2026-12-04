<template>
  <div>
  <el-dialog
      v-model="verificationVisible"
      class="verification-dialog"
      title="实名认证"
      width="min(600px, calc(100vw - 32px))"
      :close-on-click-modal="!verificationSubmitting"
      :close-on-press-escape="!verificationSubmitting"
      :show-close="!verificationSubmitting"
      @closed="handleVerificationClosed"
  >
    <el-form
        ref="verificationFormRef"
        :model="verificationForm"
        :rules="verificationRules"
        class="verification-form"
        label-width="100px"
    >
      <el-form-item label="真实姓名" prop="realName">
        <el-input v-model="verificationForm.realName" placeholder="请输入真实姓名（2-20字符）">
          <template #suffix>
            <el-text size="small" type="info">{{ nameLength(verificationForm.realName) }} / 20</el-text>
          </template>
        </el-input>
      </el-form-item>
      <el-form-item label="学号" prop="studentId">
        <el-input v-model="verificationForm.studentId" placeholder="请输入学号（6-20位数字）" maxlength="20" show-word-limit />
      </el-form-item>
      <el-form-item label="认证图片" prop="verificationImage" required>
        <el-upload
            ref="verificationUploadRef"
            :class="{ 'verification-upload--filled': verificationFileList.length > 0 }"
            :auto-upload="false"
            :limit="1"
            accept="image/jpeg,image/png"
            list-type="picture-card"
            :file-list="verificationFileList"
            :on-change="handleVerificationFileChange"
            :on-remove="handleVerificationFileRemove"
        >
          <el-icon v-if="verificationFileList.length === 0"><Plus /></el-icon>
        </el-upload>
        <div class="verification-upload-tip">请上传学生证或校园卡照片，JPG/PNG，不超过5MB，最多上传一张</div>
      </el-form-item>
    </el-form>

    <template #footer>
      <div class="verification-dialog-actions">
        <el-button size="large" :disabled="verificationSubmitting" @click="verificationVisible = false">取消</el-button>
        <el-button
            type="primary"
            size="large"
            :loading="verificationSubmitting"
            @click="handleVerificationSubmit"
        >
          {{ userInfo?.authStatus === 'REJECTED' ? '重新提交' : '提交认证' }}
        </el-button>
      </div>
    </template>
  </el-dialog>

  </div>
</template>

<script setup lang="ts">
import { nameLength, namePattern } from '@/utils/text'
import { Plus } from '@element-plus/icons-vue'
import type { FormBody } from '@/api/types'
import type { FormInstance, FormRules, UploadInstance, UploadFile, UploadUserFile } from 'element-plus'
import { computed, ref, reactive, watch, nextTick } from 'vue'
import { ElMessage } from 'element-plus'
import { submitVerification } from '@/api/user'
import { useUserStore } from '@/store/user'
const userStore = useUserStore()
const userInfo = computed(() => userStore.userInfo)

const verificationVisible = defineModel<boolean>({ required: true })
const canStartVerification = computed(() => userInfo.value?.authStatus === 'UNVERIFIED' || userInfo.value?.authStatus === 'REJECTED')
const verificationSubmitting = ref(false)
const verificationFormRef = ref<FormInstance>()
const verificationUploadRef = ref<UploadInstance>()
const verificationFileList = ref<UploadUserFile[]>([])

const verificationForm = reactive<Omit<FormBody<'submitVerification', 'verificationImage'>, 'verificationImage'> & { verificationImage: File | null }>({
  realName: '',
  studentId: '',
  verificationImage: null
})

const verificationRules: FormRules = {
  realName: [
    { pattern: namePattern, message: '真实姓名首尾不能有空白，内容不能含控制字符', trigger: 'blur' },
    { required: true, message: '请输入真实姓名', trigger: 'blur' },
    { min: 2, max: 20, message: '真实姓名长度为2-20个字符', trigger: 'blur' }
  ],
  studentId: [
    { required: true, message: '请输入学号', trigger: 'blur' },
    { min: 6, max: 20, message: '学号长度为6-20位', trigger: 'blur' },
    { pattern: /^\d+$/, message: '学号只能包含数字', trigger: 'blur' }
  ],
  verificationImage: [
    {
      validator: (_rule, _value, callback) => {
        if (!verificationForm.verificationImage) {
          callback(new Error('请上传认证图片'))
        } else {
          callback()
        }
      },
      trigger: 'change'
    }
  ]
}

function openVerificationDialog() {
  if (!canStartVerification.value) return
  verificationForm.realName = userInfo.value?.realName || ''
  verificationForm.studentId = ''
  verificationForm.verificationImage = null
  verificationFileList.value = []
  nextTick(() => {
    verificationFormRef.value?.clearValidate()
    verificationUploadRef.value?.clearFiles()
  })
}

function handleVerificationClosed() {
  if (verificationSubmitting.value) return
  verificationForm.realName = ''
  verificationForm.studentId = ''
  verificationForm.verificationImage = null
  verificationFileList.value = []
  verificationFormRef.value?.clearValidate()
  verificationUploadRef.value?.clearFiles()
}

function validateVerificationFile(file: File) {
  if (!['image/jpeg', 'image/png'].includes(file.type)) {
    ElMessage.error('认证图片仅支持 JPG/PNG 格式')
    return false
  }

  if (file.size > 5 * 1024 * 1024) {
    ElMessage.error('认证图片不能超过5MB')
    return false
  }

  return true
}

function handleVerificationFileChange(file: UploadFile) {
  if (!file.raw || !validateVerificationFile(file.raw)) {
    verificationForm.verificationImage = null
    verificationFileList.value = []
    verificationUploadRef.value?.clearFiles()
    verificationFormRef.value?.validateField('verificationImage').catch(() => {})
    return
  }
  verificationForm.verificationImage = file.raw
  verificationFileList.value = [file]
  verificationFormRef.value?.validateField('verificationImage').catch(() => {})
}

function handleVerificationFileRemove() {
  verificationForm.verificationImage = null
  verificationFileList.value = []
  verificationFormRef.value?.validateField('verificationImage').catch(() => {})
}

async function handleVerificationSubmit() {
  verificationForm.realName = verificationForm.realName.trim()
  const valid = await verificationFormRef.value?.validate().catch(() => false)
  if (!valid || !verificationForm.verificationImage) return

  const data: FormBody<'submitVerification', 'verificationImage'> = {
    realName: verificationForm.realName, studentId: verificationForm.studentId,
    verificationImage: verificationForm.verificationImage
  }

  verificationSubmitting.value = true
  try {
    await submitVerification(data)
    await userStore.fetchUserInfo()
    ElMessage.success('认证提交成功，请等待审核')
    verificationVisible.value = false
  } catch {
    // error handled by interceptor
  } finally {
    verificationSubmitting.value = false
  }
}

watch(verificationVisible, visible => { if (visible) openVerificationDialog() })
</script>

<style scoped>
:deep(.verification-dialog) {
  border-radius: 8px;
}

:deep(.verification-dialog .el-dialog__header) {
  padding: 20px 24px 12px;
  margin-right: 0;
}

:deep(.verification-dialog .el-dialog__title) {
  color: var(--el-text-color-primary);
  font-size: 18px;
  font-weight: 700;
}

:deep(.verification-dialog .el-dialog__body) {
  padding: 12px 24px 6px;
}

:deep(.verification-dialog .el-dialog__footer) {
  padding: 14px 24px 22px;
}

.verification-form {
  padding-right: 4px;
}

.verification-form :deep(.verification-upload--filled .el-upload--picture-card) {
  display: none;
}

.verification-upload-tip {
  margin-top: 8px;
  color: var(--el-text-color-secondary);
  font-size: 12px;
  line-height: 18px;
}

.verification-dialog-actions {
  display: flex;
  justify-content: flex-end;
  gap: 12px;
}

</style>
