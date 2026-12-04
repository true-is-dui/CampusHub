<template>
    <el-header class="layout-header">
      <div class="header-content">
        <div class="header-left">
          <router-link class="brand-mark" to="/hall" aria-label="返回代取大厅">
            <img class="brand-logo-img" :src="brandLogo" alt="CampusHub" />
          </router-link>
          <el-menu
              ref="navMenuRef"
              :default-active="activeMenu"
              mode="horizontal"
              :ellipsis="false"
              router
              class="nav-menu"
          >
            <el-menu-item v-for="item in menuItems" :key="item.path" :index="item.path">
              <span class="nav-item-content">
                <el-icon class="nav-item-icon"><component :is="item.icon" /></el-icon>
                <span>{{ item.label }}</span>
              </span>
            </el-menu-item>
          </el-menu>
        </div>
        <div class="header-right">
          <UserMenu @login="emit('login')" @logged-out="emit('loggedOut')" />
          <button
              class="header-icon-entry checkin-entry"
              :class="{ done: userStore.isLoggedIn && checkedIn }"
              type="button"
              :disabled="userStore.isLoggedIn && (checkedIn || checkInLoading)"
              @click="handleCheckInClick"
              aria-label="每日签到"
          >
            <el-badge is-dot :hidden="!userStore.isLoggedIn || !checkInStatusLoaded || checkedIn">
              <span class="checkin-icon-shell" :class="{ checked: userStore.isLoggedIn && checkedIn }">
                <span v-if="userStore.isLoggedIn && checkedIn" class="checked-calendar-icon" aria-hidden="true"></span>
                <el-icon v-else class="header-action-icon"><Calendar /></el-icon>
              </span>
            </el-badge>
            <span class="header-icon-label">{{ userStore.isLoggedIn && checkedIn ? '已签' : '签到' }}</span>
          </button>
          <button
              class="message-entry"
              type="button"
              @click="handleMessageClick"
              aria-label="消息通知"
              :aria-expanded="userStore.isLoggedIn && props.notificationDrawerVisible"
          >
            <el-badge :value="unreadCount > 99 ? '99+' : unreadCount" :hidden="!userStore.isLoggedIn || unreadCount <= 0">
              <el-icon class="message-icon"><Message /></el-icon>
            </el-badge>
            <span class="message-label">消息</span>
          </button>
          <el-button class="header-publish-button" type="primary" @click="router.push('/publish')">
            <el-icon><Upload /></el-icon>
            <span>发布</span>
          </el-button>
        </div>
      </div>
    </el-header>
</template>

<script setup lang="ts">
import { Calendar, Coin, Comment, House, Message, Setting, Tickets, Upload } from '@element-plus/icons-vue'

import { computed, nextTick, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { storeToRefs } from 'pinia'
import type { MenuInstance } from 'element-plus'
import { useUserStore } from '@/store/user'
import { useNotificationStore } from '@/store/notification'
import { useCheckIn } from '@/composables/useCheckIn'
import UserMenu from './UserMenu.vue'
import brandLogo from '@/assets/brand-logo.svg'

const props = defineProps<{ notificationDrawerVisible: boolean }>()
const emit = defineEmits<{ login: []; notifications: []; loggedOut: [] }>()
const route = useRoute()
const router = useRouter()
const userStore = useUserStore()
const { unreadCount } = storeToRefs(useNotificationStore())
const { checkedIn, checkInStatusLoaded, checkInLoading } = storeToRefs(userStore)
const navMenuRef = ref<MenuInstance>()
const MY_PICKUPS_RETURN_STATE_KEY = 'campushub:my-pickups:return-state'
const handleCheckIn = useCheckIn()

const activeMenu = computed(() => {
  const path = route.path
  if (path === '/hall' || path === '/publish') return '/hall'
  if (path === '/my-pickups') return '/my-pickups'
  if (path.startsWith('/pickup/')) {
    return hasMyPickupsReturnState() ? '/my-pickups' : '/hall'
  }
  if (path === '/points' || path.startsWith('/payment/')) return '/points'
  if (path === '/my-evaluations' || path.startsWith('/evaluation/')) return '/my-evaluations'
  if (path.startsWith('/admin/')) return '/admin/verification'
  if (path === '/profile' || path.startsWith('/user/')) return '/hall'
  return ''
})
function hasMyPickupsReturnState() {
  try {
    return Boolean(sessionStorage.getItem(MY_PICKUPS_RETURN_STATE_KEY))
  } catch {
    return false
  }
}

function syncNavMenuActive(index = activeMenu.value) {
  nextTick(() => {
    navMenuRef.value?.updateActiveIndex(index)
    const focusedElement = document.activeElement
    if (focusedElement instanceof HTMLElement && focusedElement.closest('.nav-menu')) {
      focusedElement.blur()
    }
  })
}

watch(() => route.fullPath, () => syncNavMenuActive(), { immediate: true, flush: 'post' })

function handleCheckInClick() {
  if (userStore.isLoggedIn) void handleCheckIn()
  else emit('login')
}

function handleMessageClick() {
  if (userStore.isLoggedIn) emit('notifications')
  else emit('login')
}

const menuItems = computed(() => [
  { path: '/hall', label: '大厅', icon: House },
  { path: '/my-pickups', label: '历史订单', icon: Tickets },
  { path: '/points', label: '积分', icon: Coin },
  { path: '/my-evaluations', label: '历史评价', icon: Comment },
  ...(userStore.isAdmin ? [{ path: '/admin/verification', label: '管理后台', icon: Setting }] : [])
])
</script>

<style scoped>
.layout-header {
  background: #fff;
  height: 64px;
  border-bottom: 1px solid var(--el-border-color);
  padding: 0 20px;
  display: flex;
  align-items: center;
  box-shadow: var(--app-shadow);
  position: fixed;
  top: 0;
  left: 0;
  right: 0;
  z-index: 3001;
}

.header-content {
  display: flex;
  align-items: center;
  justify-content: space-between;
  width: 100%;
  max-width: 1200px;
  margin: 0 auto;
}

.header-left {
  display: flex;
  align-items: center;
  gap: 16px;
}

.brand-mark {
  display: inline-flex;
  align-items: center;
  width: 172px;
  height: 50px;
  text-decoration: none;
  cursor: pointer;
}

.brand-mark:focus-visible {
  outline: 2px solid var(--el-color-primary);
  outline-offset: 3px;
  border-radius: 4px;
}

.brand-logo-img {
  width: 172px;
  height: auto;
  display: block;
}

.nav-menu {
  border-bottom: none;
  margin-left: 36px;
}

.nav-menu :deep(.el-menu-item) {
  padding: 0 20px;
  font-size: 16px;
  font-weight: 600;
}

.nav-item-content {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  line-height: 1;
}

.nav-item-icon {
  width: 19px;
  font-size: 19px;
  flex: 0 0 19px;
}

.header-right {
  display: flex;
  align-items: center;
  gap: 12px;
}

.header-icon-entry,
.message-entry {
  border: none;
  background: transparent;
  width: 42px;
  min-height: 42px;
  padding: 3px 2px;
  color: var(--el-text-color-regular);
  cursor: pointer;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 3px;
  line-height: 1;
}

.header-icon-entry:disabled {
  cursor: not-allowed;
}

.header-icon-entry:not(:disabled):hover,
.message-entry:hover {
  color: var(--el-color-primary);
}

.header-icon-entry :deep(.el-badge),
.message-entry :deep(.el-badge) {
  width: 26px;
  height: 26px;
  display: flex;
  align-items: center;
  justify-content: center;
}

.message-entry :deep(.el-badge__content) {
  min-width: 16px;
  width: 16px;
  height: 16px;
  line-height: 16px;
  padding: 0;
  font-size: 10px;
  border-radius: 50%;
}

.message-entry :deep(.el-badge__content.is-fixed) {
  transform: translateY(-40%) translateX(100%);
}

.message-entry :deep(.el-badge__content:not(.is-dot)) {
  box-sizing: border-box;
}

.header-action-icon,
.message-icon {
  font-size: 22px;
}

.checkin-icon-shell {
  width: 26px;
  height: 26px;
  color: inherit;
  display: flex;
  align-items: center;
  justify-content: center;
  transition: color 0.18s ease;
}

.checkin-icon-shell.checked {
  color: var(--el-color-success);
}

.checked-calendar-icon {
  width: 18px;
  height: 18px;
  border: 2px solid currentColor;
  border-radius: 4px;
  box-sizing: border-box;
  position: relative;
}

.checked-calendar-icon::before {
  content: '';
  position: absolute;
  left: 3px;
  right: 3px;
  top: 5px;
  border-top: 2px solid currentColor;
}

.checked-calendar-icon::after {
  content: '';
  position: absolute;
  left: 5px;
  top: 8px;
  width: 8px;
  height: 5px;
  border-left: 2px solid currentColor;
  border-bottom: 2px solid currentColor;
  transform: rotate(-45deg);
}

.header-icon-label,
.message-label {
  font-size: 12px;
  line-height: 14px;
  color: inherit;
}

.checkin-entry.done {
  color: var(--el-text-color-regular);
  opacity: 1;
}

.header-publish-button {
  height: 36px;
  min-width: 92px;
  border-radius: 7px;
  margin-left: 8px;
  font-size: 15px;
  font-weight: 700;
  box-shadow: var(--app-shadow-raised);
}

.header-publish-button :deep(.el-icon) {
  font-size: 19px;
}

</style>
