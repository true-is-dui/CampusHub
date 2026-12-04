<template>
  <el-container class="layout-container">
    <AppHeader :notification-drawer-visible="notificationDrawerVisible"
               @login="openAuthDialog('login')"
               @notifications="notificationDrawerVisible = !notificationDrawerVisible"
               @logged-out="authLoginSucceeded = false" />
    <div v-if="showProfilePerspectiveFilter" class="profile-perspective-bar">
      <span class="profile-perspective-label">视角</span>
      <el-segmented
          v-model="profilePerspective"
          class="profile-perspective-switch"
          :options="profilePerspectiveOptions"
      />
    </div>
    <el-main class="layout-main">
      <router-view v-if="canRenderRoute" :key="`${userStore.sessionVersion}:${$route.fullPath}`" />
    </el-main>
    <el-drawer
        v-model="notificationDrawerVisible"
        direction="rtl"
        size="420px"
        :with-header="false"
        destroy-on-close
        append-to-body
        class="notification-drawer"
        modal-class="notification-drawer-overlay"
    >
      <NotificationList v-if="notificationDrawerVisible && userStore.isLoggedIn"
                        :key="userStore.sessionVersion" @navigate="notificationDrawerVisible = false" />
    </el-drawer>
    <AuthDialog
        v-model="authDialogVisible"
        :initial-mode="authDialogMode"
        :redirect-to="authRedirectTo"
        @success="authLoginSucceeded = true"
    />
  </el-container>
</template>

<script setup lang="ts">
import { computed, ref, watch, onUnmounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useUserStore } from '@/store/user'
import { useNotificationStore } from '@/store/notification'
import AppHeader from '@/components/layout/AppHeader.vue'
import NotificationList from '@/views/notification/NotificationList.vue'
import AuthDialog from '@/views/auth/AuthDialog.vue'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()
const notificationStore = useNotificationStore()
const canRenderRoute = computed(() => !route.meta?.auth
  || (userStore.isLoggedIn && !!userStore.userInfo && (!route.meta.admin || userStore.isAdmin)))
const notificationDrawerVisible = ref(false)
const authDialogVisible = ref(false)
const authDialogMode = ref<'login' | 'register'>('login')
const authLoginSucceeded = ref(false)

watch(() => userStore.sessionVersion, () => {
  notificationDrawerVisible.value = false
  notificationStore.stop()
  if (userStore.isLoggedIn) notificationStore.connect()
}, { immediate: true })

watch(() => userStore.userInfo?.userId, () => {
  void userStore.loadAvatar()
  void userStore.fetchPointStatus().catch(() => {})
}, { immediate: true })
onUnmounted(() => notificationStore.stop())

const authRedirectTo = computed(() => {
  return typeof route.query.redirect === 'string' && route.query.redirect
      ? route.query.redirect
      : '/hall'
})
const showProfilePerspectiveFilter = computed(() => route.path === '/profile')
const profilePerspectiveOptions = [
  { label: '我自己', value: 'self' },
  { label: '访客', value: 'visitor' }
]
const profilePerspective = computed({
  get() {
    return route.query.perspective === 'visitor' ? 'visitor' : 'self'
  },
  set(value) {
    const query = { ...route.query }
    if (value === 'visitor') {
      query.perspective = 'visitor'
    } else {
      delete query.perspective
    }
    router.replace({ path: route.path, query })
  }
})

watch(
  () => [route.path, route.query.auth, userStore.isLoggedIn, userStore.userInfo?.userId],
  () => {
    if (userStore.isLoggedIn && userStore.userInfo && authDialogVisible.value) {
      authLoginSucceeded.value = true
      authDialogVisible.value = false
    }
    if (userStore.isLoggedIn || route.path !== '/hall') return
    if (route.query.auth === 'login' || route.query.auth === 'register') {
      authDialogMode.value = route.query.auth
      authLoginSucceeded.value = false
      authDialogVisible.value = true
    }
  },
  { immediate: true }
)

watch(authDialogVisible, (visible) => {
  if (visible || authLoginSucceeded.value || route.path !== '/hall' || !route.query.auth) return
  const query = { ...route.query }
  delete query.auth
  delete query.redirect
  router.replace({ path: '/hall', query })
})

function openAuthDialog(mode: 'login' | 'register') {
  authDialogMode.value = mode
  authLoginSucceeded.value = false
  if (route.path !== '/hall') {
    router.push({ path: '/hall', query: { auth: mode } })
    return
  }
  authDialogVisible.value = true
}

</script>

<style scoped>

.layout-container {
  min-height: 100vh;
  position: relative;
}

.layout-main {
  max-width: 1200px;
  margin: 0 auto;
  width: 100%;
  padding: 84px 20px 20px;
  box-sizing: border-box;
}

.profile-perspective-bar {
  position: absolute;
  top: 84px;
  right: max(16px, calc((100vw - 1120px) / 2 + 16px));
  z-index: 20;
  display: inline-flex;
  align-items: center;
  gap: 10px;
}

.profile-perspective-label {
  color: var(--el-text-color-regular);
  font-size: 14px;
  font-weight: 700;
}

.profile-perspective-switch {
  --el-segmented-item-selected-bg-color: var(--el-color-primary);
  --el-segmented-item-selected-color: #fff;
  --el-segmented-bg-color: var(--el-fill-color-light);
  padding: 3px;
  border-radius: 8px;
  box-shadow: var(--app-shadow);
}

.profile-perspective-switch :deep(.el-segmented__item) {
  min-width: 54px;
  height: 30px;
  border-radius: 6px;
  font-weight: 700;
}

.profile-perspective-switch :deep(.el-segmented__item-selected) {
  box-shadow: var(--app-shadow);
}

:global(.notification-drawer) {
  max-width: min(420px, 92vw);
}

:global(.notification-drawer-overlay) {
  top: 64px;
  height: calc(100% - 64px);
}

:global(.notification-drawer .el-drawer__body) {
  padding: 18px 18px 16px;
  overflow: hidden;
  display: flex;
  flex-direction: column;
  min-height: 0;
}
</style>
