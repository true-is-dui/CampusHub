<template>
  <div v-loading="loading" class="user-public-profile-panel">
    <template v-if="user">
      <div class="public-profile-grid">
        <el-card class="profile-section-card identity-card visitor-identity-card" shadow="never">
          <div class="identity-shell">
            <div class="identity-content">
              <el-avatar :size="104" :src="avatarSrc" icon="UserFilled" class="profile-avatar" />
              <div class="identity-text">
                <div class="visitor-name-row">
                  <div class="identity-name">{{ user.nickname || '匿名用户' }}</div>
                  <span :class="['auth-status-pill', authStatusClass]">{{ authStatusLabel }}</span>
                </div>
                <div class="visitor-public-list">
                  <div class="info-item visitor-public-row">
                    <span class="info-label">学院</span>
                    <span class="info-value">{{ user.college || '未设置' }}</span>
                  </div>
                  <div class="info-item visitor-public-row">
                    <span class="info-label">联系方式</span>
                    <span class="info-value">{{ user.contact || '未设置' }}</span>
                  </div>
                </div>
              </div>
            </div>
          </div>
        </el-card>

        <RatingOverview role="publisher" :rating-summary="ratingSummary" />
        <RatingOverview role="acceptor" :rating-summary="ratingSummary" />

      </div>

      <EvaluationHistory
          v-model:page="evalPage"
          :evaluations="evaluations"
          :loading="evalLoading"
          :page-size="evalPageSize"
          :total="evalTotal"
          @change="loadEvaluations"
      />

    </template>
  </div>
</template>

<script setup lang="ts">
import RatingOverview from '@/components/RatingOverview.vue'
import type { Schema } from '@/api/types'

import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { getUserAvatar, getUserEvaluations, getUserProfile } from '@/api/user'
import EvaluationHistory from '@/components/EvaluationHistory.vue'

const props = defineProps<{ userId: string }>()

const loading = ref(true)
const evalLoading = ref(false)
const user = ref<Schema<'UserPublicProfile'> | null>(null)
const ratingSummary = ref<Schema<'RatingSummary'> | null>(null)
const evaluations = ref<Schema<'EvaluationHistorySummary'>[]>([])
const evalPage = ref(1)
const evalPageSize = 20
const evalTotal = ref(0)
const avatarSrc = ref('')

const authStatusLabel = computed(() => user.value?.verified ? '已认证' : '未认证')
const authStatusClass = computed(() => user.value?.verified
  ? 'auth-status-pill--approved'
  : 'auth-status-pill--unverified')

function revokeAvatar() {
  if (avatarSrc.value) {
    URL.revokeObjectURL(avatarSrc.value)
    avatarSrc.value = ''
  }
}

async function loadAvatar() {
  if (!props.userId) return
  try {
    const blob = await getUserAvatar(props.userId)
    revokeAvatar()
    avatarSrc.value = URL.createObjectURL(blob)
  } catch {
    revokeAvatar()
  }
}

async function loadUser() {
  if (!props.userId) return
  loading.value = true
  try {
    const profileRes = await getUserProfile(props.userId, true)
    user.value = profileRes
    ratingSummary.value = profileRes?.ratingSummary || null
  } catch {
    // error handled by interceptor
  } finally {
    loading.value = false
  }
}

async function loadEvaluations() {
  if (!props.userId) return
  evalLoading.value = true
  try {
    const res = await getUserEvaluations(props.userId, {
      page: evalPage.value,
      pageSize: evalPageSize
    })
    evaluations.value = res?.list || []
    evalTotal.value = res?.total || 0
  } catch {
    // error handled by interceptor
  } finally {
    evalLoading.value = false
  }
}

watch(() => props.userId, () => {
  if (!props.userId) return
  evalPage.value = 1
  loadUser()
  loadEvaluations()
  loadAvatar()
}, { immediate: true })

onBeforeUnmount(() => {
  revokeAvatar()
})
</script>

<style scoped>
.user-public-profile-panel {
  width: 100%;
}

.public-profile-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  grid-template-areas:
    "identity identity"
    "publisher acceptor";
  gap: 18px;
  margin-top: 24px;
  align-items: stretch;
}

.profile-section-card {
  display: flex;
  flex-direction: column;
  min-height: 232px;
  border-radius: 8px;
}

.identity-card {
  grid-area: identity;
  border-color: #d8ebff;
  background: linear-gradient(135deg, #eef7ff 0%, #f8fbff 100%);
}

.identity-card :deep(.el-card__body) {
  flex: 1;
  box-sizing: border-box;
  padding: 22px 24px;
}

.identity-shell {
  height: 100%;
}

.identity-content {
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: flex-start;
  gap: 20px;
}

.profile-avatar {
  flex: 0 0 auto;
  box-shadow: 0 12px 28px rgba(64, 158, 255, 0.16);
}

.profile-avatar :deep(.el-icon) {
  font-size: 46px;
}

.identity-text {
  min-width: 0;
  display: flex;
  flex-direction: column;
  justify-content: center;
  gap: 14px;
}

.visitor-name-row {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
}

.identity-name {
  color: #1f5f9f;
  font-size: 28px;
  line-height: 34px;
  font-weight: 800;
  letter-spacing: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.visitor-public-list {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.info-item {
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.visitor-public-row {
  flex-direction: row;
  align-items: baseline;
  gap: 12px;
}

.visitor-public-row .info-label {
  width: 64px;
  flex: 0 0 auto;
  color: #5d7f9f;
  font-size: 15px;
  font-weight: 700;
}

.visitor-public-row .info-value {
  min-width: 0;
  flex: 1;
  color: #2b3a4a;
  font-size: 18px;
  line-height: 24px;
  font-weight: 700;
  word-break: break-word;
}

.auth-status-pill {
  min-width: 68px;
  height: 24px;
  padding: 0 14px;
  border-radius: 999px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  box-sizing: border-box;
  color: #fff;
  border: 0;
  font-size: 14px;
  line-height: 1;
  font-weight: 700;
}

.auth-status-pill--reviewing {
  background: #e8c56c;
  box-shadow: 0 4px 10px rgba(232, 197, 108, 0.22);
}

.auth-status-pill--approved {
  background: #ff6f9f;
  box-shadow: 0 4px 10px rgba(255, 111, 159, 0.22);
}

.auth-status-pill--unverified {
  background: #909399;
  box-shadow: 0 4px 10px rgba(144, 147, 153, 0.18);
}

@media (max-width: 640px) {
  .public-profile-grid {
    grid-template-columns: 1fr;
    grid-template-areas:
      "identity"
      "publisher"
      "acceptor";
  }

  .identity-content {
    flex-direction: column;
    align-items: flex-start;
  }

  .visitor-name-row {
    align-items: flex-start;
    flex-direction: column;
    gap: 8px;
  }
}
</style>
