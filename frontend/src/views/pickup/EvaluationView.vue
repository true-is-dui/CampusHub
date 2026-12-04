<template>
  <div v-loading="loading" class="evaluation-page">
    <el-page-header @back="$router.back()">
      <template #content>
        <span>{{ pageTitle }}</span>
      </template>
    </el-page-header>

    <template v-if="receivedMode">
      <el-card v-if="receivedEvaluation" class="evaluation-card" shadow="never">
        <div class="reviewee-info">
          <div class="reviewee-identity">
            <el-avatar :size="48" :src="avatarUrl" :icon="UserFilled" />
            <div class="reviewee-text">
              <span class="reviewee-name">{{ receivedEvaluation.reviewer?.nickname || '匿名用户' }}</span>
              <span
                  v-if="receivedEvaluation.revieweeRoleInBusiness"
                  :class="['role-pill', rolePillClass(getReviewerRole(receivedEvaluation.revieweeRoleInBusiness))]"
              >
                {{ roleLabel(getReviewerRole(receivedEvaluation.revieweeRoleInBusiness)) }}
              </span>
            </div>
          </div>
          <RatingTag :level="receivedEvaluation.ratingLevel" size="large" class="eval-rating-tag" />
        </div>
        <div class="eval-display">
          <p class="eval-content">{{ receivedEvaluation.content || '对方未填写评价内容' }}</p>
          <p class="eval-time">{{ formatTime(receivedEvaluation.createdAt) }}</p>
          <el-button type="primary" plain @click="goPickupDetail">
            查看代取服务
          </el-button>
        </div>
      </el-card>
      <el-card v-else-if="!loading" class="evaluation-card" shadow="never">
        <el-result
            icon="info"
            title="暂无评价"
            sub-title="未找到该代取服务中您收到的评价"
        />
      </el-card>
    </template>

    <template v-else-if="eligibility">
      <!-- 可以评价 -->
      <el-card v-if="eligibility.canEvaluate" class="evaluation-card" shadow="never">
        <div class="reviewee-info">
          <el-avatar :size="48" :src="avatarUrl" :icon="UserFilled" />
          <div class="reviewee-text">
            <span class="reviewee-label">评价对象</span>
            <span class="reviewee-name">{{ eligibility.reviewee?.nickname || '匿名用户' }}</span>
          </div>
        </div>

        <el-divider />

        <PickupEvaluationForm :pickup-id="route.params.pickupId as string"
                              @submitted="goPickupDetail" @cancel="router.back()" />
      </el-card>

      <!-- 不可评价 -->
      <el-card v-else class="evaluation-card" shadow="never">
        <el-result
            icon="info"
            title="暂不可评价"
            :sub-title="reasonLabel"
        />
      </el-card>
    </template>
  </div>
</template>

<script setup lang="ts">
import { UserFilled } from '@element-plus/icons-vue'
import { useObjectUrl } from '@/composables/useObjectUrl'
import { formatDateTime } from '@/utils/date'
import type { Schema, ParticipantRole } from '@/api/types'

import { ref, computed, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { getEvaluationEligibility, getReceivedEvaluation, getReceivedEvaluationById } from '@/api/pickup'
import { getUserAvatar } from '@/api/user'
import PickupEvaluationForm from './components/PickupEvaluationForm.vue'
import RatingTag from '@/components/RatingTag.vue'

const route = useRoute()
const router = useRouter()
const loading = ref(true)
const eligibility = ref<Schema<'EvaluationEligibility'> | null>(null)
const receivedEvaluation = ref<Schema<'ReceivedEvaluationDetail'> | null>(null)
const { url: avatarUrl, load: loadAvatarImage, clear: clearAvatar } = useObjectUrl()

const receivedMode = computed(() => !!route.params.evaluationId || route.query.mode === 'received')
const pageTitle = computed(() => receivedMode.value ? '收到的评价' : '评价')


const formatTime = (value: string | null | undefined) => formatDateTime(value, { seconds: true })

function goPickupDetail() {
  router.push(`/pickup/${receivedEvaluation.value?.pickupId ?? route.params.pickupId}`)
}

function roleLabel(role: ParticipantRole) {
  const map = { PUBLISHER: '发布者', ACCEPTOR: '接单者' }
  return map[role] || role
}

function getReviewerRole(revieweeRole: ParticipantRole) {
  if (revieweeRole === 'PUBLISHER') return 'ACCEPTOR'
  if (revieweeRole === 'ACCEPTOR') return 'PUBLISHER'
  return revieweeRole
}

function rolePillClass(role: ParticipantRole) {
  return role === 'PUBLISHER' ? 'role-pill--publisher' : 'role-pill--acceptor'
}

// [新增] 不可评价原因映射
const reasonMap = {
  NOT_COMPLETED: '代取服务尚未完成，完成后才能评价',
  NOT_PARTICIPANT: '您不是该代取服务的参与者，无法评价',
  ALREADY_EVALUATED: '您已经评价过该服务',

}
const reasonLabel = computed(() => {
  return eligibility.value?.reason ? reasonMap[eligibility.value.reason] : '无法评价'
})

async function loadAvatar(userId: string | undefined) {
  clearAvatar()
  if (!userId) return
  try { await loadAvatarImage(() => getUserAvatar(userId)) } catch { /* No avatar. */ }
}

async function loadReceivedEvaluation() {
  loading.value = true
  try {
    const res = route.params.evaluationId
      ? await getReceivedEvaluationById(route.params.evaluationId as string)
      : await getReceivedEvaluation(route.params.pickupId as string)
    receivedEvaluation.value = res
    await loadAvatar(res?.reviewer?.userId)
  } catch {
    // error handled by interceptor
  } finally {
    loading.value = false
  }
}

async function loadEligibility() {
  loading.value = true
  try {
    const pickupId = route.params.pickupId as string
    const res = await getEvaluationEligibility(pickupId)
    eligibility.value = res

    // 加载被评价人头像
    await loadAvatar(res?.reviewee?.userId)
  } catch {
    // error handled by interceptor
  } finally {
    loading.value = false
  }
}

onMounted(() => {
  if (receivedMode.value) {
    loadReceivedEvaluation()
  } else {
    loadEligibility()
  }
})

</script>

<style scoped>
.evaluation-page {
  max-width: 600px;
  margin: 0 auto;
}

.evaluation-card {
  margin-top: 20px;
}

.reviewee-info {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  min-width: 0;
}

.reviewee-identity {
  display: flex;
  align-items: center;
  gap: 16px;
  min-width: 0;
}

.reviewee-text {
  display: flex;
  flex-direction: column;
  gap: 6px;
  min-width: 0;
}

.reviewee-label {
  font-size: 13px;
  color: var(--el-text-color-secondary);
}

.reviewee-name {
  font-size: 16px;
  font-weight: 500;
  color: var(--el-text-color-primary);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.role-pill {
  align-self: flex-start;
  display: inline-flex;
  align-items: center;
  height: 22px;
  padding: 0 10px;
  border-radius: 999px;
  color: #fff;
  font-size: 12px;
  font-weight: 600;
  line-height: 22px;
  white-space: nowrap;
}

.role-pill--publisher {
  background: var(--el-color-primary);
}

.role-pill--acceptor {
  background: var(--app-secondary);
}

.eval-rating-tag {
  flex: 0 0 auto;
}

.eval-rating-tag :deep(.rating-level-icon) {
  width: 18px;
  height: 18px;
}

.eval-display {
  display: flex;
  flex-direction: column;
  gap: 12px;
  margin-top: 16px;
  padding-top: 16px;
  border-top: 1px solid var(--el-border-color-light);
}

.eval-content {
  white-space: pre-wrap;
  color: var(--el-text-color-primary);
  font-size: 15px;
  line-height: 1.6;
  margin: 0;
  word-break: break-word;
}

.eval-time {
  color: var(--el-text-color-secondary);
  font-size: 13px;
  margin: 0;
}
</style>
