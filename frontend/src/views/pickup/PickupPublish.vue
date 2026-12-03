<template>
  <div class="pickup-publish">
    <div class="publish-topbar">
      <el-page-header @back="$router.back()">
        <template #content>
          <span>发布代取</span>
        </template>
      </el-page-header>
      <el-button
          class="publish-submit-button"
          type="primary"
          :loading="loading"
          @click="handleSubmit"
      >
        发布代取
      </el-button>
    </div>

    <div class="publish-grid">
      <div class="publish-main">
        <!-- 基本信息 -->
        <el-card class="form-card basic-card" shadow="never">
          <template #header><span>基本信息</span></template>
          <el-form ref="formRef" :model="form" :rules="rules" label-width="90px" label-position="left">
            <el-form-item label="校区" prop="campus">
              <el-select v-model="form.campus" placeholder="请选择校区" style="width: 100%">
                <el-option label="鼓楼校区" value="GULOU" />
                <el-option label="仙林校区" value="XIANLIN" />
                <el-option label="苏州校区" value="SUZHOU" />
                <el-option label="浦口校区" value="PUKOU" />
              </el-select>
            </el-form-item>
            <el-form-item label="取件地点" prop="pickupLocation">
              <el-input v-model="form.pickupLocation" placeholder="请输入取件地点" maxlength="100" show-word-limit />
            </el-form-item>
            <el-form-item label="送达地点" prop="deliveryLocation">
              <el-input v-model="form.deliveryLocation" placeholder="请输入送达地点" maxlength="100" show-word-limit />
            </el-form-item>
            <el-form-item label="物品描述" prop="itemDescription">
              <el-input
                  v-model="form.itemDescription"
                  type="textarea"
                  :rows="6"
                  placeholder="请描述需要代取的物品，越详细越好"
                  maxlength="500"
                  show-word-limit
              />
            </el-form-item>
          </el-form>
        </el-card>

      </div>

      <div class="deadline-column">
        <!-- 接单截止 -->
        <el-card class="form-card compact-card deadline-card" shadow="never">
          <template #header><span><span class="required-mark">*</span>接单截止</span></template>
          <el-form :model="form">
            <el-form-item prop="acceptDeadline">
              <PickupDeadlinePicker v-model="form.acceptDeadline" />
            </el-form-item>
          </el-form>
        </el-card>
      </div>

      <div class="publish-side">
        <!-- 报酬 -->
        <el-card class="form-card compact-card reward-card" shadow="never">
          <template #header><span><span class="required-mark">*</span>报酬</span></template>
          <div class="reward-compact">
            <div class="reward-row">
              <span class="reward-label">报酬类型</span>
              <el-radio-group v-model="form.rewardType" class="reward-switch">
                <el-radio-button value="PAID">有报酬</el-radio-button>
                <el-radio-button value="UNPAID">无报酬</el-radio-button>
              </el-radio-group>
            </div>
            <div class="reward-row">
              <span class="reward-label">报酬金额</span>
              <div class="reward-amount">
                <el-input-number
                    :model-value="form.rewardType === 'PAID' ? form.rewardAmount : 0"
                    :disabled="form.rewardType === 'UNPAID'"
                    :min="form.rewardType === 'PAID' ? 1 : 0"
                    :max="200"
                    :precision="0"
                    :step="1"
                    @update:model-value="form.rewardAmount = $event"
                />
                <span class="unit-text">积分</span>
              </div>
            </div>
          </div>
        </el-card>

        <!-- 取件凭证 -->
        <el-card class="form-card compact-card" shadow="never">
          <template #header><span><span class="required-mark">*</span>取件凭证</span></template>
          <el-form ref="credentialFormRef" :model="form" :rules="rules" class="credential-form">
            <el-form-item prop="pickupCredential">
              <el-upload
                  ref="uploadRef"
                  class="credential-upload"
                  :class="{ 'credential-upload--filled': credentialFileList.length > 0 }"
                  :auto-upload="false"
                  :limit="1"
                  accept="image/jpeg,image/png"
                  list-type="picture-card"
                  :on-change="onFileChange"
                  :on-remove="onFileRemove"
                  :file-list="credentialFileList"
              >
                <el-icon v-if="credentialFileList.length === 0"><Plus /></el-icon>
              </el-upload>
            </el-form-item>
          </el-form>
          <div class="upload-tip">JPG/PNG，不超过5MB，最多一张</div>
        </el-card>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import type { Campus, FormBody } from '@/api/types'
import type { FormInstance, FormRules, FormItemRule, UploadInstance, UploadFile, UploadUserFile } from 'element-plus'
import { ref, reactive } from 'vue'
import { useRouter } from 'vue-router'
import PickupDeadlinePicker from './components/PickupDeadlinePicker.vue'
import { createPickup } from '@/api/pickup'
import { showErrorMessage, showSuccessMessage } from '@/utils/message'

const router = useRouter()
const formRef = ref<FormInstance>()
const credentialFormRef = ref<FormInstance>()
const uploadRef = ref<UploadInstance>()
const loading = ref(false)
// 用于控制上传按钮显示的文件列表
const credentialFileList = ref<UploadUserFile[]>([])

type PublishForm = Omit<FormBody<'publish', 'pickupCredential'>, 'campus' | 'rewardAmount' | 'pickupCredential'> & {
  campus: Campus | ''
  rewardAmount: number
  pickupCredential: File | null
}
const form = reactive<PublishForm>({
  campus: '',
  pickupLocation: '',
  deliveryLocation: '',
  itemDescription: '',
  rewardType: 'UNPAID',
  rewardAmount: 5,
  acceptDeadline: '',
  pickupCredential: null
})
const validateRewardAmount: NonNullable<FormItemRule['validator']> = (_rule, value, callback) => {
  if (form.rewardType === 'PAID' && (!value || value < 1 || value > 200)) {
    callback(new Error('报酬金额为1-200积分'))
  } else {
    callback()
  }
}

const validateCredential: NonNullable<FormItemRule['validator']> = (_rule, _value, callback) => {
  if (!form.pickupCredential) {
    callback(new Error('请上传取件凭证图片'))
  } else {
    callback()
  }
}

const validateDeadline: NonNullable<FormItemRule['validator']> = (_rule, value, callback) => {
  if (!value) {
    callback(new Error('请选择接单截止时间'))
  } else if (new Date(value) <= new Date()) {
    callback(new Error('接单截止时间必须晚于当前时间'))
  } else {
    callback()
  }
}

const rules: FormRules = {
  campus: [{ required: true, message: '请选择校区', trigger: 'change' }],
  pickupLocation: [
    { required: true, message: '请输入取件地点', trigger: 'blur' },
    { min: 1, max: 100, message: '取件地点长度为1-100个字符', trigger: 'blur' }
  ],
  deliveryLocation: [
    { required: true, message: '请输入送达地点', trigger: 'blur' },
    { min: 1, max: 100, message: '送达地点长度为1-100个字符', trigger: 'blur' }
  ],
  itemDescription: [
    { required: true, message: '请输入物品描述', trigger: 'blur' },
    { min: 1, max: 500, message: '物品描述长度为1-500个字符', trigger: 'blur' }
  ],
  rewardType: [{ required: true, message: '请选择报酬类型', trigger: 'change' }],
  rewardAmount: [{ validator: validateRewardAmount, trigger: 'change' }],
  acceptDeadline: [
    { required: true, message: '请选择接单截止时间', trigger: 'change' },
    { validator: validateDeadline, trigger: 'change' }
  ],
  pickupCredential: [
    { required: true, message: '请上传取件凭证图片', trigger: 'change' },
    { validator: validateCredential, trigger: 'change' }
  ]
}

function onFileChange(file: UploadFile) {
  if (file.raw && file.raw.size > 5 * 1024 * 1024) {
    showErrorMessage('取件凭证图片不能超过5MB')
    // 使用公开方法清除文件列表，同时清空文件引用和文件列表
    uploadRef.value?.clearFiles()
    form.pickupCredential = null
    credentialFileList.value = []
    credentialFormRef.value?.validateField('pickupCredential')
    return
  }
  form.pickupCredential = file.raw ?? null
  // 更新文件列表，控制按钮显隐（只保留当前文件）
  credentialFileList.value = [file]
  credentialFormRef.value?.validateField('pickupCredential')
}

function onFileRemove() {
  form.pickupCredential = null
  credentialFileList.value = []
  credentialFormRef.value?.validateField('pickupCredential')
}

async function handleSubmit(event?: Event) {
  if (event?.currentTarget instanceof HTMLElement) event.currentTarget.blur()
  if (loading.value) return
  loading.value = true
  try {
    const [basicValid, credentialValid] = await Promise.all([
      formRef.value?.validate().catch(() => false),
      credentialFormRef.value?.validate().catch(() => false)
    ])
    if (!basicValid || !credentialValid) return
    if (form.rewardType === 'PAID' && (!form.rewardAmount || form.rewardAmount < 1 || form.rewardAmount > 200)) {
      showErrorMessage('报酬金额为1-200积分')
      return
    }
    if (!form.acceptDeadline || new Date(form.acceptDeadline) <= new Date()) {
      showErrorMessage('请选择晚于当前时间的接单截止时间')
      return
    }
    if (!form.pickupCredential) {
      showErrorMessage('请上传取件凭证图片')
      return
    }

    if (!form.campus) return
    const data: FormBody<'publish', 'pickupCredential'> = {
      campus: form.campus,
      pickupLocation: form.pickupLocation,
      deliveryLocation: form.deliveryLocation,
      itemDescription: form.itemDescription,
      rewardType: form.rewardType,
      acceptDeadline: form.acceptDeadline,
      pickupCredential: form.pickupCredential
    }
    if (form.rewardType === 'PAID') data.rewardAmount = form.rewardAmount
    const res = await createPickup(data)
    showSuccessMessage('发布成功')
    router.push(res?.pickupId ? '/pickup/' + res.pickupId : '/hall')
  } catch {
    // error handled by interceptor (409 = 积分不足)
  } finally {
    loading.value = false
  }
}

</script>

<style scoped>
.pickup-publish {
  max-width: 1200px;
  margin: 0 auto;
  padding-bottom: 24px;
}

.publish-topbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
}

.publish-submit-button {
  height: 36px;
  min-width: 92px;
  border-radius: 7px;
  border: 0;
  font-size: 15px;
  font-weight: 700;
  background: linear-gradient(135deg, #ff6f9f 0%, #ff9fbd 58%, #ffc0cf 100%);
  box-shadow: 0 8px 18px rgba(255, 111, 159, 0.18);
}

.publish-submit-button:hover,
.publish-submit-button:focus {
  background: linear-gradient(135deg, #ff5f95 0%, #ff8fb4 58%, #ffb7ca 100%);
  box-shadow: 0 8px 18px rgba(255, 111, 159, 0.2);
}

.publish-submit-button:active,
.publish-submit-button.is-loading {
  background: linear-gradient(135deg, #ff6f9f 0%, #ff9fbd 58%, #ffc0cf 100%);
  box-shadow: 0 6px 14px rgba(255, 111, 159, 0.16);
}

.publish-grid {
  display: grid;
  grid-template-columns: minmax(440px, 1.25fr) minmax(320px, 0.9fr) minmax(230px, 0.6fr);
  gap: 18px;
  align-items: start;
  margin-top: 16px;
}

.publish-main,
.deadline-column,
.publish-side {
  min-width: 0;
}

.publish-main {
  display: flex;
  flex-direction: column;
}

.publish-side {
  display: flex;
  flex-direction: column;
  gap: 18px;
}

.deadline-column {
  display: flex;
  min-width: 0;
}

.basic-card,
.deadline-card {
  width: 100%;
}

.required-mark {
  margin-right: 4px;
  color: #f56c6c;
}

.deadline-card :deep(.el-card__body) {
  padding: 14px 16px 12px;
}

.deadline-card :deep(.el-form-item) {
  margin-bottom: 0;
}

.deadline-card :deep(.el-form-item__content) {
  display: block;
}

.form-card {
  border-radius: 8px;
}

.compact-card :deep(.el-card__body) {
  padding-bottom: 8px;
}

.reward-card :deep(.el-card__header) {
  padding: 14px 16px;
}

.reward-card :deep(.el-card__body) {
  padding: 14px 16px 16px;
}

.reward-compact {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.reward-row {
  display: grid;
  grid-template-columns: 56px minmax(0, 1fr);
  align-items: center;
  column-gap: 8px;
}

.reward-label {
  color: #606266;
  font-size: 12px;
  font-weight: 500;
  white-space: nowrap;
}

.reward-switch {
  display: grid;
  grid-template-columns: 1fr 1fr;
  width: 132px;
  max-width: 100%;
}

.reward-switch :deep(.el-radio-button__inner) {
  width: 66px;
  padding-left: 0;
  padding-right: 0;
  text-align: center;
  font-size: 13px;
  white-space: nowrap;
}

.reward-amount {
  display: flex;
  align-items: center;
  min-width: 0;
}

.reward-amount :deep(.el-input-number) {
  width: 118px;
}

.reward-amount :deep(.el-input-number .el-input__wrapper) {
  padding-left: 24px;
  padding-right: 24px;
}

.reward-amount :deep(.el-input-number__increase),
.reward-amount :deep(.el-input-number__decrease) {
  width: 24px;
}

.basic-card :deep(.el-card__body) {
  padding-bottom: 18px;
}

.unit-text {
  margin-left: 6px;
  color: #606266;
  font-size: 13px;
  white-space: nowrap;
}

.upload-tip {
  font-size: 12px;
  color: #909399;
  margin-top: 8px;
  text-align: center;
}

.publish-side :deep(.el-upload--picture-card),
.publish-side :deep(.el-upload-list--picture-card .el-upload-list__item) {
  width: 112px;
  height: 112px;
}

.credential-upload {
  display: flex;
  justify-content: center;
  min-height: 112px;
  line-height: 0;
}

.credential-upload :deep(.el-upload-list--picture-card) {
  display: grid;
  grid-template-columns: 112px;
  justify-content: center;
  margin: 0;
  line-height: 0;
}

.credential-upload :deep(.el-upload-list--picture-card .el-upload-list__item) {
  margin: 0;
}

.credential-upload--filled :deep(.el-upload--picture-card) {
  display: none;
}

@media (max-width: 900px) {
  .pickup-publish {
    max-width: 700px;
  }

  .publish-grid {
    grid-template-columns: 1fr;
  }

  .basic-card {
    min-height: auto;
  }

}
</style>
