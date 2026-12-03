<template>
  <div v-loading="loading" class="pickup-detail">
    <el-page-header @back="$router.back()">
      <template #content>
        <span>代取详情</span>
      </template>
    </el-page-header>

    <template v-if="detail">
      <div class="detail-body">
        <PickupOverview :detail="detail" />

        <div class="detail-main">
          <div class="summary-cards">
            <!-- 物品描述 -->
            <el-card class="desc-card" shadow="never">
              <div class="desc-label">物品描述</div>
              <div class="desc-text">{{ detail.itemDescription || '无' }}</div>
            </el-card>
          </div>

          <!-- 参与者 -->
          <div class="participants">
            <div class="participant-column">
              <PickupParticipantCard :participant="detail.publisher" role="PUBLISHER"
                  :avatar-url="publisherAvatarUrl" :evaluation="publisherEvaluation"
                  :show-evaluation="detail.status === 'COMPLETED'"
                  :can-evaluate="shouldShowEvalFormForRole('PUBLISHER')"
                  :empty-text="getNoEvaluationText('PUBLISHER')" :pickup-id="detail.pickupId"
                  @evaluated="loadDetail">
                <template #actions>
                  <el-button v-if="isPublisher && detail.status === 'WAITING_ACCEPT'" type="danger"
                      size="small" :loading="actionLoading" @click.stop="handleCancel">取消订单</el-button>
                </template>
              </PickupParticipantCard>
              <el-card class="proof-card proof-card--publisher" shadow="never">
                <div class="proof-title">取件凭证</div>
                <el-image
                    v-if="credentialUrl"
                    :src="credentialUrl"
                    :preview-src-list="[credentialUrl]"
                    hide-on-click-modal
                    fit="contain"
                    class="proof-image"
                />
                <el-empty v-else :description="credentialEmptyText" :image-size="70" />
              </el-card>
            </div>
            <div class="participant-column">
              <PickupParticipantCard :participant="detail.acceptor" role="ACCEPTOR"
                  :avatar-url="acceptorAvatarUrl" :evaluation="acceptorEvaluation"
                  :show-evaluation="!!detail.acceptor && detail.status === 'COMPLETED'"
                  :can-evaluate="shouldShowEvalFormForRole('ACCEPTOR')"
                  :empty-text="getNoEvaluationText('ACCEPTOR')" :pickup-id="detail.pickupId"
                  @evaluated="loadDetail">
                <template #actions>
                  <el-button v-if="!isPublisher && userStore.isApproved && detail.status === 'WAITING_ACCEPT'"
                      type="primary" size="small" :loading="actionLoading" @click="handleAccept">接单</el-button>
                </template>
              </PickupParticipantCard>
              <el-card class="proof-card proof-card--acceptor" shadow="never">
                <div class="proof-title">完成凭证</div>
                <el-image
                    v-if="completionProofUrl"
                    :src="completionProofUrl"
                    :preview-src-list="[completionProofUrl]"
                    hide-on-click-modal
                    fit="contain"
                    class="proof-image"
                />
                <div
                    v-else-if="isAcceptor && detail.status === 'IN_PROGRESS'"
                    v-loading="actionLoading"
                    class="proof-upload-panel"
                >
                  <el-upload
                      ref="proofUploadRef"
                      class="completion-proof-upload"
                      :class="{ 'completion-proof-upload--filled': proofFileList.length > 0 }"
                      :auto-upload="false"
                      :limit="1"
                      accept="image/jpeg,image/png"
                      list-type="picture-card"
                      :disabled="actionLoading"
                      :file-list="proofFileList"
                      :on-change="onProofChange"
                      :on-remove="onProofRemove"
                  >
                    <el-icon v-if="proofFileList.length === 0"><Plus /></el-icon>
                  </el-upload>
                  <div class="upload-tip">JPG/PNG，不超过5MB，最多一张</div>
                  <el-button
                      class="proof-upload-confirm"
                      type="primary"
                      :loading="actionLoading"
                      :disabled="!proofFile"
                      @click="handleUploadProof"
                  >
                    确定上传
                  </el-button>
                </div>
                <el-empty
                    v-else
                    :description="completionProofLoadFailed ? '无法加载完成凭证' : '等待上传完成凭证'"
                    :image-size="70"
                />
              </el-card>
            </div>
          </div>

          <!-- 操作按钮 -->
          <div v-if="shouldShowBottomActions" class="actions">
            <template v-if="isPublisher && detail.status === 'IN_PROGRESS' && completionProofUrl">
              <el-button type="primary" size="large" :loading="actionLoading" @click="handleConfirm">确认完成</el-button>
            </template>
          </div>
        </div>
      </div>

    </template>
  </div>
</template>

<script setup lang="ts">
import type { Schema, ParticipantRole } from '@/api/types'
import type { UploadInstance, UploadFile, UploadUserFile } from 'element-plus'
import { ApiError } from '@/api/error'
import { ref, computed, onMounted, onUnmounted } from 'vue'
import { onBeforeRouteLeave, useRoute } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { useUserStore } from '@/store/user'
import {
  getPickupDetail,
  getPickupCredential,
  getCompletionProof,
  acceptPickup,
  uploadCompletionProof,
  confirmComplete,
  cancelPickup,
  getPickupEvaluations,
  getEvaluationEligibility
} from '@/api/pickup'
import { getUserAvatar } from '@/api/user'
import PickupOverview from './components/PickupOverview.vue'
import PickupParticipantCard from './components/PickupParticipantCard.vue'

const route = useRoute()
const userStore = useUserStore()
const loading = ref(true)
const actionLoading = ref(false)
const detail = ref<Schema<'PickupRequestDetail'> | null>(null)
const proofFile = ref<File | null>(null)
const proofFileList = ref<UploadUserFile[]>([])
const evaluations = ref<Schema<'PickupEvaluationItem'>[]>([])
const canEvaluate = ref(false)
const proofUploadRef = ref<UploadInstance>()

const credentialUrl = ref('')
const completionProofUrl = ref('')
const publisherAvatarUrl = ref('')
const acceptorAvatarUrl = ref('')
const credentialLoadFailed = ref(false)
const completionProofLoadFailed = ref(false)
const myPickupsReturnStateKey = 'campushub:my-pickups:return-state'

const isPublisher = computed(() => {
  return userStore.userInfo?.userId && detail.value && userStore.userInfo.userId === detail.value.publisher?.userId
})

const isAcceptor = computed(() => {
  return userStore.userInfo?.userId && detail.value && userStore.userInfo.userId === detail.value.acceptor?.userId
})

const shouldShowBottomActions = computed(() => {
  if (!detail.value) return false
  return isPublisher.value && detail.value.status === 'IN_PROGRESS' && completionProofUrl.value
})

const credentialEmptyText = computed(() => {
  if (credentialLoadFailed.value) return '无法加载取件凭证'
  if (isPublisher.value || isAcceptor.value) return '等待加载取件凭证'
  return '接单后可查看取件凭证'
})


function getCurrentUserRole() {
  if (isPublisher.value) return 'PUBLISHER'
  if (isAcceptor.value) return 'ACCEPTOR'
  return null
}

function getEvaluationTargetRole() {
  if (isPublisher.value) return 'ACCEPTOR'
  if (isAcceptor.value) return 'PUBLISHER'
  return null
}

const publisherEvaluation = computed(() => evaluations.value.find(item => item.revieweeRoleInBusiness === 'PUBLISHER'))
const acceptorEvaluation = computed(() => evaluations.value.find(item => item.revieweeRoleInBusiness === 'ACCEPTOR'))

function shouldShowEvalFormForRole(role: ParticipantRole) {
  return canEvaluate.value && getEvaluationTargetRole() === role
}

function getNoEvaluationText(role: ParticipantRole) {
  if (getCurrentUserRole() === role) {
    return '对方暂未评价'
  }
  return '暂未评价'
}

function revokeBlobURL(url: string) {
  if (url) URL.revokeObjectURL(url)
}

function isMissingResourceError(error: unknown) {
  return error instanceof ApiError && error.code === 'RESOURCE_NOT_FOUND'
}

async function loadDetail() {
  loading.value = true
  try {
    // 释放旧的 Blob URL
    revokeBlobURL(credentialUrl.value)
    revokeBlobURL(completionProofUrl.value)
    revokeBlobURL(publisherAvatarUrl.value)
    revokeBlobURL(acceptorAvatarUrl.value)
    credentialUrl.value = ''
    completionProofUrl.value = ''
    publisherAvatarUrl.value = ''
    acceptorAvatarUrl.value = ''
    credentialLoadFailed.value = false
    completionProofLoadFailed.value = false
    proofFile.value = null
    proofFileList.value = []
    evaluations.value = []

    const res = await getPickupDetail((route.params.id as string))
    detail.value = res

    const currentUserId = userStore.userInfo?.userId
    const isParticipant = currentUserId && (
        currentUserId === detail.value.publisher?.userId ||
        currentUserId === detail.value.acceptor?.userId
    )

    if (isParticipant) {
      if (detail.value.pickupId) {
        try {
          const credBlob = await getPickupCredential(detail.value.pickupId)
          credentialUrl.value = URL.createObjectURL(credBlob)
        } catch (error) {
          credentialLoadFailed.value = isMissingResourceError(error)
        }
        if (detail.value.status === 'IN_PROGRESS' || detail.value.status === 'COMPLETED') {
          try {
            const proofConfig: import('axios').AxiosRequestConfig = detail.value.status === 'IN_PROGRESS'
                ? { silentCodes: ['COMPLETION_PROOF_NOT_AVAILABLE'] }
                : {}
            const proofBlob = await getCompletionProof(detail.value.pickupId, proofConfig)
            completionProofUrl.value = URL.createObjectURL(proofBlob)
          } catch (error) {
            completionProofLoadFailed.value = isMissingResourceError(error)
          }
        }
      }
    }

    if (detail.value.publisher?.userId) {
      try {
        const blob = await getUserAvatar(detail.value.publisher.userId)
        publisherAvatarUrl.value = URL.createObjectURL(blob)
      } catch { /* ignore */ }
    }
    if (detail.value.acceptor?.userId) {
      try {
        const blob = await getUserAvatar(detail.value.acceptor.userId)
        acceptorAvatarUrl.value = URL.createObjectURL(blob)
      } catch { /* ignore */ }
    }

    if (detail.value.status === 'COMPLETED' && userStore.isLoggedIn) {
      try {
        evaluations.value = await getPickupEvaluations((route.params.id as string))
      } catch { /* ignore */ }
      try {
        const evalRes = await getEvaluationEligibility((route.params.id as string))
        canEvaluate.value = evalRes?.canEvaluate || false
      } catch { /* ignore */ }
    } else if (detail.value.status === 'COMPLETED') {
      try {
        evaluations.value = await getPickupEvaluations((route.params.id as string))
      } catch { /* ignore */ }
      canEvaluate.value = false
    } else {
      canEvaluate.value = false
    }
  } catch {
    // error handled by interceptor
  } finally {
    loading.value = false
  }
}

async function handleAccept() {
  try {
    await ElMessageBox.confirm('确定要接单吗？', '确认接单', { type: 'info' })
    actionLoading.value = true
    await acceptPickup(route.params.id as string)
    ElMessage.success('接单成功')
    loadDetail()
  } catch (e) {
    if (e !== 'cancel') {
      // error handled by interceptor
    }
  } finally {
    actionLoading.value = false
  }
}

function onProofChange(file: UploadFile) {
  if (file.raw && file.raw.size > 5 * 1024 * 1024) {
    ElMessage.error('完成凭证图片不能超过5MB')
    proofUploadRef.value?.clearFiles()
    proofFile.value = null
    proofFileList.value = []
    return
  }
  proofFile.value = file.raw ?? null
  proofFileList.value = [file]
}

function onProofRemove() {
  proofFile.value = null
  proofFileList.value = []
}

async function handleUploadProof() {
  if (!proofFile.value) {
    ElMessage.warning('请选择完成凭证图片')
    return
  }
  actionLoading.value = true
  try {
    await uploadCompletionProof((route.params.id as string), { proofImage: proofFile.value })
    ElMessage.success('上传成功')
    proofFile.value = null
    proofFileList.value = []
    proofUploadRef.value?.clearFiles()
    loadDetail()
  } catch {
    proofFile.value = null
    proofFileList.value = []
    proofUploadRef.value?.clearFiles()
    // error handled by interceptor
  } finally {
    actionLoading.value = false
  }
}

async function handleConfirm() {
  try {
    await ElMessageBox.confirm('确认代取已完成？', '确认完成', { type: 'info' })
    actionLoading.value = true
    await confirmComplete(route.params.id as string)
    ElMessage.success('已确认完成')
    loadDetail()
  } catch (e) {
    if (e !== 'cancel') {
      // error handled by interceptor
    }
  } finally {
    actionLoading.value = false
  }
}

async function handleCancel() {
  try {
    const { value: reason } = await ElMessageBox.prompt('请输入取消原因', '取消订单', {
      confirmButtonText: '确定取消',
      cancelButtonText: '返回',
      inputPlaceholder: '取消原因',
      type: 'warning',
      inputValidator: (val) => {
        if (!val || !val.trim()) {
          return '取消原因不能为空'
        }
        return true
      }
    })
    actionLoading.value = true
    await cancelPickup(route.params.id as string, { reason: reason?.trim() })
    ElMessage.success('订单已取消')
    loadDetail()
  } catch (e) {
    if (e !== 'cancel') {
      // error handled by interceptor
    }
  } finally {
    actionLoading.value = false
  }
}


onUnmounted(() => {
  revokeBlobURL(credentialUrl.value)
  revokeBlobURL(completionProofUrl.value)
  revokeBlobURL(publisherAvatarUrl.value)
  revokeBlobURL(acceptorAvatarUrl.value)
})

onBeforeRouteLeave((to) => {
  if (to.path !== '/my-pickups') {
    try {
      sessionStorage.removeItem(myPickupsReturnStateKey)
    } catch {
      // Storage failure should not block navigation.
    }
  }
})

onMounted(() => {
  loadDetail()
})
</script>

<style scoped>
.pickup-detail {
  max-width: 800px;
  margin: 0 auto;
  padding-bottom: 24px;
}

.detail-body {
  display: block;
  margin-top: 16px;
}

.detail-main {
  min-width: 0;
}

.summary-cards {
  display: block;
}

.summary-cards > .el-card {
  min-width: 0;
}

.summary-cards :deep(.el-card__body) {
  height: 100%;
}

.desc-card {
  margin-top: 0;
}

.desc-label {
  font-size: 13px;
  color: #909399;
  margin-bottom: 8px;
}

.desc-text {
  font-size: 15px;
  color: #303133;
  line-height: 1.8;
  white-space: pre-wrap;
  word-break: break-word;
}

.participants {
  display: grid;
  grid-template-columns: 1fr 1fr;
  grid-template-areas:
    "publisher acceptor"
    "publisher-proof acceptor-proof";
  align-items: stretch;
  gap: 12px;
  margin-top: 16px;
}

.participant-column {
  display: contents;
}

.participant-card--publisher { grid-area: publisher; }

.participant-card--acceptor { grid-area: acceptor; }

.proof-card--publisher { grid-area: publisher-proof; }

.proof-card--acceptor { grid-area: acceptor-proof; }

.proof-card {
  min-width: 0;
  overflow-x: hidden;
}

.proof-card :deep(.el-card__body) {
  min-width: 0;
  overflow-x: hidden;
  box-sizing: border-box;
  padding: 16px;
}

.proof-title {
  margin-bottom: 10px;
  color: #303133;
  font-size: 14px;
  font-weight: 600;
}

.proof-image {
  display: block;
  width: 100%;
  max-width: 100%;
  max-height: 360px;
  box-sizing: border-box;
  border-radius: 8px;
  border: 1px solid #ebeef5;
  overflow: hidden;
}

.proof-image :deep(.el-image__inner) {
  max-width: 100%;
}

.proof-upload-panel {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  min-height: 176px;
}

.completion-proof-upload {
  display: flex;
  justify-content: center;
  min-height: 112px;
  line-height: 0;
}

.completion-proof-upload :deep(.el-upload--picture-card),
.completion-proof-upload :deep(.el-upload-list--picture-card .el-upload-list__item) {
  width: 112px;
  height: 112px;
}

.completion-proof-upload :deep(.el-upload-list--picture-card) {
  display: grid;
  grid-template-columns: 112px;
  justify-content: center;
  margin: 0;
  line-height: 0;
}

.completion-proof-upload :deep(.el-upload-list--picture-card .el-upload-list__item) {
  margin: 0;
}

.completion-proof-upload--filled :deep(.el-upload--picture-card) {
  display: none;
}

.proof-upload-confirm {
  margin-top: 12px;
}

.actions {
  display: flex;
  gap: 12px;
  flex-wrap: wrap;
  margin-top: 20px;
  padding: 20px;
  background: #fff;
  border: 1px solid #ebeef5;
  border-radius: 8px;
}

.upload-tip {
  font-size: 12px;
  color: #909399;
  margin-top: 8px;
  text-align: center;
}

@media (max-width: 640px) {
.summary-cards,
  .participants {
    grid-template-columns: 1fr;
  }

.participants {
    grid-template-areas:
      "publisher"
      "publisher-proof"
      "acceptor"
      "acceptor-proof";
  }
}
</style>
