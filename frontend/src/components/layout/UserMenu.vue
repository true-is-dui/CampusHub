<template>
<div class="avatar-popover-anchor">
            <el-popover
                v-if="userStore.isLoggedIn"
                v-model:visible="userPopoverVisible"
                placement="bottom"
                trigger="hover"
                :show-after="0"
                :hide-after="140"
                :width="240"
                :offset="16"
                popper-class="user-popover"
            >
              <template #reference>
                <button
                    class="avatar-entry"
                    :class="{ active: userPopoverVisible }"
                    type="button"
                    @click="goProfileFromCard"
                    aria-label="个人中心"
                >
                  <el-avatar :size="38" :src="userStore.avatarUrl" :icon="UserFilled" class="nav-avatar" />
                </button>
              </template>
              <div class="user-card">
                <div class="profile-card-link" @click="goProfileFromCard">
                  <el-avatar :size="92" :src="userStore.avatarUrl" :icon="UserFilled" class="card-avatar" />
                  <div class="card-name">{{ userStore.userInfo?.nickname || userStore.userInfo?.username }}</div>
                </div>
                <div class="card-meta">
                  <el-tag :type="authTagType" size="small" :class="{ 'approved-auth-tag': userStore.userInfo?.authStatus === 'APPROVED' || userStore.userInfo?.role === 'ADMIN' }">
                    {{ authStatusLabel }}
                  </el-tag>
                </div>
                <div class="card-points">
                  <span>积分余额</span>
                  <strong>{{ userStore.userInfo?.pointBalance ?? 0 }}</strong>
                </div>
                <div class="card-actions">
                  <button class="logout-action" type="button" @click="handleLogout">
                    <el-icon><SwitchButton /></el-icon>
                    <span>退出登录</span>
                  </button>
                </div>
              </div>
            </el-popover>
            <button
                v-else
                class="header-login-button"
                type="button"
                @click="emit('login')"
            >
              登录
            </button>
          </div>
</template>

<script setup lang="ts">
import { SwitchButton, UserFilled } from '@element-plus/icons-vue'
import { computed, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import type { TagProps } from 'element-plus'
import type { Schema } from '@/api/types'
import { useUserStore } from '@/store/user'
import { logout } from '@/api/auth'
import { showErrorMessage } from '@/utils/message'

const emit = defineEmits<{ login: []; loggedOut: [] }>()
const userStore = useUserStore()
const router = useRouter()
const userPopoverVisible = ref(false)
const authStatusLabel = computed(() => {
  if (userStore.userInfo?.role === 'ADMIN') return '管理员'
  const map = {
    UNVERIFIED: '未认证',
    REVIEWING: '审核中',
    APPROVED: '已认证',
    REJECTED: '认证失败'
  }
  return userStore.userInfo ? map[userStore.userInfo.authStatus] : '未知'
})

const authTagType = computed(() => {
  if (userStore.userInfo?.role === 'ADMIN') return ''
  const map: Record<Schema<'UserMeResponse'>['authStatus'], TagProps['type']> = {
    UNVERIFIED: 'info',
    REVIEWING: 'warning',
    APPROVED: 'primary',
    REJECTED: 'danger'
  }
  return userStore.userInfo ? map[userStore.userInfo.authStatus] : 'info'
})

watch(() => userStore.sessionVersion, () => { userPopoverVisible.value = false })

function goProfileFromCard() {
  userPopoverVisible.value = false
  router.push('/profile')
}

async function handleLogout() {
  try { await logout() } catch { showErrorMessage('退出失败，请稍后重试'); return }
  emit('loggedOut')
  router.push({ path: '/hall', query: { auth: 'login' } })
}
</script>

<style scoped>
.avatar-popover-anchor {
  margin-right: 16px;
  display: flex;
  align-items: center;
  min-width: 38px;
  min-height: 38px;
}

.avatar-entry {
  border: none;
  background: transparent;
  padding: 0;
  cursor: pointer;
  display: flex;
  align-items: center;
  position: relative;
  z-index: 3002;
}

.nav-avatar {
  transform-origin: center center;
  transition: transform 0.18s ease;
}

.avatar-entry.active .nav-avatar {
  transform: scale(2.30) translateY(13px);
}

.header-login-button {
  width: 38px;
  height: 38px;
  border: 0;
  border-radius: 50%;
  color: #fff;
  background: var(--app-accent);
  cursor: pointer;
  padding: 0;
  font-size: 13px;
  font-weight: 700;
  line-height: 38px;
  text-align: center;
  box-shadow: var(--app-shadow-raised);
}

.header-login-button:hover,
.header-login-button:focus {
  color: #fff;
  background: var(--app-accent-hover);
}

.nav-avatar :deep(.el-icon) {
  font-size: 22px;
}

.user-card {
  padding: 40px 4px 4px;
  display: flex;
  flex-direction: column;
  align-items: center;
}

.profile-card-link {
  width: 100%;
  cursor: pointer;
  display: flex;
  flex-direction: column;
  align-items: center;
}

.card-avatar {
  margin-top: -106px;
  opacity: 0;
  pointer-events: none;
}

.card-avatar :deep(.el-icon) {
  font-size: 38px;
}

.card-name {
  margin-top: 10px;
  font-size: 22px;
  font-weight: 700;
  color: var(--el-color-primary);
}

.card-meta {
  display: flex;
  gap: 8px;
  margin-top: 8px;
}

.card-points {
  min-width: 118px;
  display: grid;
  grid-template-columns: auto minmax(42px, 1fr);
  align-items: center;
  column-gap: 10px;
  margin-top: 14px;
  color: var(--el-color-warning);
  font-size: 14px;
  font-weight: 600;
}

.card-points strong {
  color: var(--el-color-warning);
  font-size: 21px;
  line-height: 1;
  text-align: right;
  font-variant-numeric: tabular-nums;
}

.card-actions {
  width: 100%;
  margin-top: 14px;
  padding-top: 12px;
  border-top: 1px solid var(--el-border-color-light);
}

.approved-auth-tag {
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

.logout-action {
  width: 100%;
  min-height: 46px;
  border: none;
  background: transparent;
  color: var(--el-color-danger);
  cursor: pointer;
  padding: 0 8px;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 14px;
  font-size: 18px;
  font-weight: 700;
  text-align: center;
}

.logout-action:hover {
  background: var(--el-color-danger-light-9);
  border-radius: 6px;
}

.logout-action .el-icon {
  font-size: 24px;
}

</style>
