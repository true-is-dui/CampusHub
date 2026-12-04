<template>
  <div class="profile-view">
    <el-page-header @back="$router.back()">
      <template #content>
        <span>个人中心</span>
      </template>
    </el-page-header>

    <template v-if="profilePerspective === 'visitor'">
      <UserPublicProfilePanel
          v-if="userInfo?.userId"
          :user-id="userInfo.userId"
      />
    </template>

    <template v-else>
      <div class="profile-dashboard-grid">
        <el-card class="profile-section-card identity-card" shadow="never">
          <div class="identity-shell">
            <div class="identity-content">
              <ProfileAvatar />
              <div class="identity-text">
                <div class="identity-name">{{ userInfo?.nickname || '未设置' }}</div>
                <div class="identity-username">
                  <span>用户名</span>
                  <strong>{{ userInfo?.username }}</strong>
                </div>
                <el-tag v-if="userInfo?.role === 'ADMIN'" class="admin-role-tag" size="small">管理员</el-tag>
              </div>
            </div>
            <div class="identity-tip">{{ identityGreeting }}</div>
          </div>
        </el-card>

        <el-card class="profile-section-card points-card" shadow="never" @click="$router.push('/points')">
          <div class="points-shell">
            <div class="points-content">
              <span class="points-icon" aria-hidden="true">
                <el-icon><Money /></el-icon>
              </span>
              <div class="points-copy">
                <span class="points-title">积分余额</span>
                <div class="point-value">{{ pointBalance }}</div>
              </div>
            </div>
            <div class="points-tip">{{ pointsTip }}</div>
          </div>
        </el-card>

        <el-card class="profile-section-card public-info-card" shadow="never">
          <button class="public-edit-badge" type="button" aria-label="编辑公开资料" @click="isEditing = true">
            <el-icon><EditPen /></el-icon>
            <span>编辑</span>
          </button>
          <div class="public-info-shell">
            <div class="public-info-content">
              <span class="public-info-icon" aria-hidden="true">
                <el-icon><Postcard /></el-icon>
              </span>
              <div class="public-info-copy">
                <div class="public-info-list">
                  <div class="info-item public-info-row">
                    <span class="info-label">昵称</span>
                    <span class="info-value">{{ userInfo?.nickname || '未设置' }}</span>
                  </div>
                  <div class="info-item public-info-row">
                    <span class="info-label">学院</span>
                    <span class="info-value">{{ userInfo?.college || '未设置' }}</span>
                  </div>
                  <div class="info-item public-info-row">
                    <span class="info-label">联系方式</span>
                    <span class="info-value">{{ userInfo?.contact || '未设置' }}</span>
                  </div>
                </div>
              </div>
            </div>
            <div class="public-tip">这些信息会在访客视角和公开主页中展示。</div>
          </div>
        </el-card>

        <el-card class="profile-section-card auth-card" shadow="never">
          <button
              class="auth-verify-badge"
              type="button"
              :disabled="!canStartVerification"
              aria-label="去认证"
              @click="verificationVisible = true"
          >
            <el-icon><Stamp /></el-icon>
            <span>去认证</span>
          </button>
          <div class="auth-info-shell">
            <div class="auth-info-content">
              <span class="auth-info-icon" aria-hidden="true">
                <el-icon><UserFilled /></el-icon>
              </span>
              <div class="auth-info-copy">
                <div class="auth-info-list">
                  <div class="info-item auth-info-row">
                    <span class="info-label">状态</span>
                    <span :class="['auth-status-pill', authStatusClass]">{{ authStatusLabel }}</span>
                  </div>
                  <div class="info-item auth-info-row">
                    <span class="info-label">姓名</span>
                    <span class="info-value">{{ authRealNameDisplay }}</span>
                  </div>
                  <div class="info-item auth-info-row">
                    <span class="info-label">学号</span>
                    <span class="info-value">{{ authStudentIdDisplay }}</span>
                  </div>
                </div>
              </div>
            </div>
            <div class="auth-tip">认证通过才可参与互助，这些信息不会对外展示。</div>
          </div>
        </el-card>

        <RatingOverview role="publisher" :rating-summary="ratingSummary" interactive @click="$router.push('/my-evaluations')" />
        <RatingOverview role="acceptor" :rating-summary="ratingSummary" interactive @click="$router.push('/my-evaluations')" />

      </div>

      <ProfileEditor v-model="isEditing" />

      <VerificationDialog v-model="verificationVisible" />

    </template>
  </div>
</template>

<script setup lang="ts">
import { EditPen, Money, Postcard, Stamp, UserFilled } from '@element-plus/icons-vue'
import ProfileAvatar from './components/ProfileAvatar.vue'
import ProfileEditor from './components/ProfileEditor.vue'
import VerificationDialog from './components/VerificationDialog.vue'
import RatingOverview from '@/components/RatingOverview.vue'
import type { Schema } from '@/api/types'
import { ref, computed, onMounted, watch } from 'vue'
import { useRoute } from 'vue-router'
import { useUserStore } from '@/store/user'
import { getUserProfile } from '@/api/user'
import UserPublicProfilePanel from './components/UserPublicProfilePanel.vue'

const route = useRoute()
const userStore = useUserStore()
const isEditing = ref(false)
const verificationVisible = ref(false)
const pointBalance = computed(() => userStore.userInfo?.pointBalance ?? 0)
const ratingSummary = ref<Schema<'RatingSummary'> | null>(null)

const userInfo = computed(() => userStore.userInfo)
const profilePerspective = computed(() => route.query.perspective === 'visitor' ? 'visitor' : 'self')
const pointsTips = [
  '通过实名认证可获得100积分。',
  '每日签到可获得5积分。',
  '完成接单可获取积分。',
  '给帮助你的同学赏点积分吧。'
]
const identityGreetingTemplates = [
  (name: string) => `${name}，今天也欢迎回到 CampusHub。`,
  (name: string) => `${name}，愿你的校园互助一路顺手。`,
  (name: string) => `${name}，看看今天有什么可以帮上忙的。`,
  (name: string) => `${name}，你的个人资料已准备就绪。`
]
const pointsTipIndex = ref(Math.floor(Math.random() * pointsTips.length))
const identityGreetingIndex = ref(Math.floor(Math.random() * identityGreetingTemplates.length))
const pointsTip = computed(() => pointsTips[pointsTipIndex.value])
const identityGreeting = computed(() => {
  const name = userInfo.value?.nickname || userInfo.value?.username || '同学'
  return identityGreetingTemplates[identityGreetingIndex.value]!(name)
})

watch(profilePerspective, (value) => {
  if (value === 'visitor') {
    isEditing.value = false
    verificationVisible.value = false
  }
})

const authStatusMap = {
  UNVERIFIED: '未认证',
  REVIEWING: '审核中',
  APPROVED: '已认证',
  REJECTED: '认证失败'
}

const authStatusLabel = computed(() => {
  if (userInfo.value?.role === 'ADMIN') return '管理员'
  return userInfo.value ? authStatusMap[userInfo.value.authStatus] : '未知'
})
const canStartVerification = computed(() => userInfo.value?.authStatus === 'UNVERIFIED' || userInfo.value?.authStatus === 'REJECTED')
const isVerificationReviewing = computed(() => userInfo.value?.authStatus === 'REVIEWING')
const authRealNameDisplay = computed(() => isVerificationReviewing.value ? '**' : (userInfo.value?.realName || '未认证'))
const authStudentIdDisplay = computed(() => isVerificationReviewing.value ? '********' : (userInfo.value?.studentIdMasked || '未认证'))

const authStatusClass = computed(() => {
  if (userInfo.value?.role === 'ADMIN') return 'auth-status-pill--approved'
  const map = {
    UNVERIFIED: 'auth-status-pill--unverified',
    REVIEWING: 'auth-status-pill--reviewing',
    APPROVED: 'auth-status-pill--approved',
    REJECTED: 'auth-status-pill--unverified'
  }
  return userInfo.value ? map[userInfo.value.authStatus] : 'auth-status-pill--unverified'
})

async function loadPointStatus() {
  try {
    await userStore.fetchPointStatus()
  } catch {
    // error handled by interceptor
  }
}

async function loadRatingSummary() {
  const userId = userStore.userInfo?.userId
  if (!userId) return
  try {
    const res = await getUserProfile(userId, true)
    ratingSummary.value = res?.ratingSummary || null
  } catch {
    // error handled by interceptor
  }
}

onMounted(async () => {
  if (!userStore.userInfo) {
    await userStore.fetchUserInfo()
  }
  // 如果 Store 中还没有头像，则加载
  if (!userStore.avatarUrl && userStore.userInfo?.userId) {
    await userStore.loadAvatar()
  }
  await loadPointStatus()
  await loadRatingSummary()
})
</script>

<style scoped>
.profile-view {
  width: min(calc(100% - 32px), 1120px);
  margin-left: max(16px, calc((100% - 1120px) / 2 - 16px));
  margin-right: auto;
  padding-bottom: 24px;
}

.profile-dashboard-grid {
  display: grid;
  grid-template-columns: minmax(260px, 0.9fr) minmax(320px, 1.08fr) minmax(270px, 0.95fr);
  grid-template-areas:
    "identity public publisher"
    "points auth acceptor";
  gap: 18px;
  margin-top: 24px;
  align-items: stretch;
}

.admin-role-tag {
  --el-tag-bg-color: var(--app-accent);
  --el-tag-border-color: var(--app-accent);
  --el-tag-text-color: #fff;
  height: 24px;
  padding: 0 14px;
  border-radius: 999px;
  font-size: 14px;
  font-weight: 700;
  box-shadow: var(--app-shadow);
}

.profile-section-card {
  display: flex;
  flex-direction: column;
  border-radius: 8px;
  min-height: 232px;
}

.profile-section-card :deep(.el-card__body) {
  flex: 1;
  box-sizing: border-box;
  padding: 24px;
}

.profile-section-card :deep(.el-card__header) {
  padding: 16px 24px;
  font-size: 18px;
  font-weight: 700;
}

.identity-card {
  grid-area: identity;
  border-color: var(--el-color-primary-light-8);
  background: var(--app-surface-tinted);
}

.identity-card :deep(.el-card__body),
.points-card :deep(.el-card__body) {
  padding: 22px 24px;
}

.identity-shell,
.points-shell {
  height: 100%;
  display: flex;
  flex-direction: column;
  justify-content: space-between;
  gap: 14px;
}

.identity-content {
  flex: 1;
  min-height: 0;
  display: flex;
  align-items: center;
  justify-content: flex-start;
  gap: 20px;
}

.identity-text {
  min-width: 0;
  display: flex;
  flex-direction: column;
  justify-content: center;
  gap: 14px;
}

.info-label {
  color: var(--el-text-color-secondary);
  font-size: 15px;
  font-weight: 700;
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

.identity-username {
  display: flex;
  align-items: center;
  gap: 10px;
  color: var(--el-text-color-secondary);
  font-size: 15px;
  line-height: 22px;
  font-weight: 600;
}

.identity-username strong {
  color: var(--el-text-color-primary);
  font-size: 17px;
  font-weight: 800;
}

.identity-tip {
  color: var(--el-text-color-secondary);
  font-size: 13px;
  line-height: 18px;
}

.info-item {
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.info-value {
  color: var(--el-text-color-primary);
  font-size: 18px;
  line-height: 24px;
  font-weight: 700;
  word-break: break-word;
}

.public-tip {
  color: var(--el-text-color-secondary);
  font-size: 13px;
  line-height: 18px;
}

.points-card {
  grid-area: points;
  border-color: var(--el-color-warning-light-7);
  background: var(--el-color-warning-light-9);
  cursor: pointer;
  transition: transform 0.18s ease, box-shadow 0.18s ease;
}

.points-card:hover {
  transform: translateY(-2px);
  box-shadow: var(--app-shadow-raised);
}

.points-content {
  flex: 1;
  min-height: 0;
  display: flex;
  align-items: center;
  justify-content: flex-start;
  gap: 20px;
  text-align: left;
}

.points-icon {
  width: 96px;
  height: 96px;
  border-radius: 24px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex: 0 0 auto;
  color: var(--el-color-warning);
  background: rgba(255, 255, 255, 0.82);
  box-shadow: var(--app-shadow-raised);
}

.points-icon .el-icon {
  font-size: 56px;
}

.points-copy {
  min-width: 0;
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 10px;
}

.points-title {
  color: var(--el-color-warning);
  font-size: 20px;
  line-height: 26px;
  font-weight: 700;
}

.point-value {
  color: var(--el-color-warning);
  font-size: 46px;
  line-height: 1;
  font-weight: 800;
  font-variant-numeric: tabular-nums;
}

.points-tip {
  color: var(--el-color-warning);
  font-size: 13px;
  line-height: 18px;
}

.public-info-card {
  grid-area: public;
  border-color: var(--el-border-color);
  background: var(--app-surface-tinted);
}

.public-info-card :deep(.el-card__body) {
  position: relative;
  padding: 22px 24px;
}

.public-edit-badge {
  position: absolute;
  top: 22px;
  right: 24px;
  z-index: 2;
  min-width: 68px;
  height: 30px;
  padding: 0 11px;
  border: 1px solid var(--el-color-primary-light-7);
  border-radius: 999px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 5px;
  color: var(--el-color-primary);
  background: rgba(255, 255, 255, 0.64);
  box-sizing: border-box;
  font-size: 13px;
  font-weight: 700;
  line-height: 1;
  cursor: pointer;
  box-shadow: none;
  backdrop-filter: blur(6px);
  transition: transform 0.18s ease, background-color 0.18s ease, box-shadow 0.18s ease;
}

.public-edit-badge:hover {
  transform: translateY(-1px);
  border-color: var(--el-color-primary-light-7);
  background: var(--el-color-primary-light-9);
  box-shadow: var(--app-shadow);
}

.public-edit-badge .el-icon {
  font-size: 15px;
}

.public-info-shell,
.auth-info-shell {
  height: 100%;
  display: flex;
  flex-direction: column;
  justify-content: space-between;
  gap: 14px;
}

.public-info-content,
.auth-info-content {
  display: flex;
  align-items: center;
  justify-content: flex-start;
  gap: 20px;
  padding-top: 57px;
}

.public-info-icon {
  width: 108px;
  height: 108px;
  border-radius: 28px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex: 0 0 auto;
  color: var(--el-color-primary);
  background: rgba(255, 255, 255, 0.84);
  box-shadow: var(--app-shadow-raised);
}

.public-info-icon .el-icon {
  font-size: 64px;
}

.public-info-copy,
.auth-info-copy {
  min-width: 0;
  flex: 1;
}

.public-info-list,
.auth-info-list {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.public-info-row {
  flex-direction: row;
  align-items: baseline;
  gap: 12px;
}

.public-info-row .info-label {
  width: 64px;
  flex: 0 0 auto;
  color: var(--el-text-color-secondary);
}

.public-info-row .info-value {
  min-width: 0;
  flex: 1;
  color: var(--el-text-color-primary);
}

.auth-card {
  grid-area: auth;
  border-color: var(--app-accent-border);
  background: var(--app-accent-soft);
}

.auth-card :deep(.el-card__body) {
  position: relative;
  padding: 22px 24px;
}

.auth-verify-badge {
  position: absolute;
  top: 22px;
  right: 24px;
  z-index: 2;
  min-width: 82px;
  height: 30px;
  padding: 0 11px;
  border: 1px solid var(--app-accent-border);
  border-radius: 999px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 5px;
  color: var(--app-accent);
  background: rgba(255, 255, 255, 0.64);
  box-sizing: border-box;
  font-size: 13px;
  font-weight: 700;
  line-height: 1;
  cursor: pointer;
  box-shadow: none;
  backdrop-filter: blur(6px);
  transition: border-color 0.18s ease, background-color 0.18s ease, color 0.18s ease;
}

.auth-verify-badge:hover:not(:disabled) {
  transform: translateY(-1px);
  border-color: var(--app-accent-border);
  background: var(--app-accent-soft);
  box-shadow: var(--app-shadow);
}

.auth-verify-badge:disabled {
  color: var(--el-text-color-disabled);
  border-color: rgba(169, 163, 184, 0.18);
  background: rgba(255, 255, 255, 0.42);
  cursor: not-allowed;
}

.auth-verify-badge .el-icon {
  font-size: 15px;
}

.auth-info-icon {
  width: 108px;
  height: 108px;
  border-radius: 28px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex: 0 0 auto;
  color: var(--app-accent);
  background: rgba(255, 255, 255, 0.78);
}

.auth-info-icon .el-icon {
  font-size: 64px;
}

.auth-info-row {
  flex-direction: row;
  align-items: center;
  gap: 12px;
  min-height: 28px;
}

.auth-info-row .info-label {
  width: 72px;
  flex: 0 0 auto;
  color: var(--el-text-color-secondary);
}

.auth-info-row .info-value {
  min-width: 0;
  flex: 1;
  color: var(--el-text-color-primary);
}

.auth-status-pill {
  margin-left: -7px;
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

.auth-tip {
  color: var(--el-text-color-secondary);
  font-size: 13px;
  line-height: 18px;
}

@media (max-width: 1080px) {
  .profile-view {
    width: calc(100% - 32px);
    margin-left: 16px;
  }

  .profile-dashboard-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
    grid-template-areas:
      "identity public"
      "points auth"
      "publisher acceptor";
  }

}

@media (max-width: 640px) {
  .profile-dashboard-grid {
    grid-template-columns: 1fr;
    grid-template-areas:
      "identity"
      "points"
      "public"
      "auth"
      "publisher"
      "acceptor";
  }

  .identity-content {
    flex-direction: column;
    align-items: flex-start;
  }

  .identity-name {
    font-size: 26px;
    line-height: 32px;
  }

}
</style>
