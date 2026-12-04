<template>
  <div v-loading="loading" class="user-public-profile-panel">
    <template v-if="user">
      <div class="public-profile-grid">
        <el-card class="profile-section-card identity-card visitor-identity-card" shadow="never">
          <div class="identity-shell">
            <div class="identity-content">
              <el-avatar :size="104" :src="avatarSrc" :icon="UserFilled" class="profile-avatar" />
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
          v-model:page="pagination.page"
          :evaluations="evaluations"
          :loading="evalLoading"
          :page-size="pagination.pageSize"
          :total="pagination.total"
      />

    </template>
  </div>
</template>

<script setup lang="ts">
import { UserFilled } from '@element-plus/icons-vue'
import { usePagedList } from '@/composables/usePagedList'
import { useObjectUrl } from '@/composables/useObjectUrl'
import RatingOverview from '@/components/RatingOverview.vue'
import type { Schema } from '@/api/types'

import { computed, ref, watch } from 'vue'
import { getUserAvatar, getUserEvaluations, getUserProfile } from '@/api/user'
import EvaluationHistory from '@/components/EvaluationHistory.vue'

const props = defineProps<{ userId: string }>()

const loading = ref(true)
const user = ref<Schema<'UserPublicProfile'> | null>(null)
const ratingSummary = ref<Schema<'RatingSummary'> | null>(null)
const { url: avatarSrc, load: loadAvatar, clear: clearAvatar } = useObjectUrl()
const { list: evaluations, loading: evalLoading, pagination, resetPage } = usePagedList(page =>
  getUserEvaluations(props.userId, page)
)

const authStatusLabel = computed(() => user.value?.verified ? '已认证' : '未认证')
const authStatusClass = computed(() => user.value?.verified
  ? 'auth-status-pill--approved'
  : 'auth-status-pill--unverified')

watch(() => props.userId, async (userId, _previous, onCleanup) => {
  let active = true
  onCleanup(() => { active = false })
  user.value = null
  ratingSummary.value = null
  evaluations.value = []
  pagination.total = 0
  clearAvatar()
  if (!userId) return
  resetPage()
  void loadAvatar(() => getUserAvatar(userId)).catch(() => {})
  loading.value = true
  try {
    const profile = await getUserProfile(userId, true)
    if (!active) return
    user.value = profile
    ratingSummary.value = profile.ratingSummary
  } catch {
    // The API client presents request errors.
  } finally {
    if (active) loading.value = false
  }
}, { immediate: true })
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
  border-color: var(--el-color-primary-light-8);
  background: var(--app-surface-tinted);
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
  box-shadow: var(--app-shadow-raised);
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
  color: var(--el-color-primary-dark-2);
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
  color: var(--el-text-color-secondary);
  font-size: 15px;
  font-weight: 700;
}

.visitor-public-row .info-value {
  min-width: 0;
  flex: 1;
  color: var(--el-text-color-primary);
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
  background: var(--el-color-warning);
  box-shadow: var(--app-shadow);
}

.auth-status-pill--approved {
  background: var(--el-color-success);
  box-shadow: var(--app-shadow);
}

.auth-status-pill--unverified {
  background: var(--el-text-color-secondary);
  box-shadow: var(--app-shadow);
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
