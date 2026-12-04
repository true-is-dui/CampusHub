<template>
  <div class="notification-list">
    <div class="notification-toolbar">
      <div>
        <div class="notification-heading">消息通知</div>
        <div class="notification-subtitle">{{ total }} 条通知{{ connectionLabels[feed.status] }}</div>
      </div>
      <el-button :loading="loading" circle @click="refreshNotifications" aria-label="刷新消息通知">
        <el-icon><Refresh /></el-icon>
      </el-button>
    </div>

    <div v-loading="loading" class="notification-content">
      <el-empty v-if="!loading && notifications.length === 0" description="暂无通知" />
      <div
          v-for="item in notifications"
          :key="item.notificationId"
          class="notification-item"
          :class="{ unread: item.readStatus === 'UNREAD' }"
          @click="handleRead(item)"
      >
        <div class="notification-header">
          <div class="notification-type">
            <el-badge :is-dot="item.readStatus === 'UNREAD'" type="danger">
              <el-tag
                  class="notification-type-tag"
                  :class="`notification-type-tag--${String(item.type || 'default').toLowerCase()}`"
                  size="small"
              >
                {{ getTypeLabel(item.type) }}
              </el-tag>
            </el-badge>
          </div>
          <span class="notification-time">{{ formatTime(item.createdAt) }}</span>
        </div>
        <div class="notification-title">{{ item.title }}</div>
        <div class="notification-body">{{ item.content }}</div>
      </div>
    </div>

    <NotificationRecordDialog v-if="detail" :key="detail.id + detail.type" :id="detail.id" :type="detail.type"
                              @close="detail = null" @pickup="goPickup" />

    <div class="pagination-wrapper">
      <el-pagination
          v-model:current-page="pagination.page"
          v-model:page-size="pagination.pageSize"
          :total="total"
          :pager-count="5"
          size="small"
          layout="prev, pager, next"
      />
    </div>
  </div>
</template>

<script setup lang="ts">
import NotificationRecordDialog from './NotificationRecordDialog.vue'
import { Refresh } from '@element-plus/icons-vue'
import { formatRelativeTime } from '@/utils/date'
import type { Schema } from '@/api/types'

import { ref, reactive, watch, onUnmounted } from 'vue'
import { useRouter } from 'vue-router'
import { getNotifications, markRead } from '@/api/notification'
import { useNotificationStore } from '@/store/notification'
import { useUserStore } from '@/store/user'

const emit = defineEmits(['navigate'])
const router = useRouter()
const loading = ref(false)
const feed = useNotificationStore()
const connectionLabels = { connecting: ' · 正在连接', connected: '', disconnected: ' · 连接已断开' }
const user = useUserStore()
const notifications = ref<Schema<'NotificationItem'>[]>([])
const total = ref(0)
const detail = ref<{ id: string; type: 'POINT_TRANSACTION' | 'VERIFICATION_REVIEW' } | null>(null)
let requestVersion = 0

const pagination = reactive({
  page: 1,
  pageSize: 10
})

const typeLabelMap = {
  PICKUP: '代取相关',
  PAYMENT: '支付相关',
  SYSTEM: '系统通知',
  VERIFICATION: '认证通知',
  EVALUATION: '评价通知'
}

function getTypeLabel(type: Schema<'NotificationItem'>['type']) {
  return typeLabelMap[type] || type || '通知'
}

const formatTime = (value: string | null | undefined) => formatRelativeTime(value)

async function loadNotifications() {
  const request = ++requestVersion
  const session = user.sessionVersion
  const revision = feed.revision
  if (!user.isLoggedIn) {
    notifications.value = []
    total.value = 0
    loading.value = false
    return
  }
  loading.value = true
  try {
    const res = await getNotifications({
      page: pagination.page,
      pageSize: pagination.pageSize
    })
    if (request === requestVersion && session === user.sessionVersion) {
      if (revision !== feed.revision) {
        void loadNotifications()
        return
      }
      notifications.value = res.list
      total.value = res.total
    }
  } catch {
    // error handled by interceptor
  } finally {
    if (request === requestVersion) loading.value = false
  }
}

function refreshNotifications() {
  void loadNotifications()
  void feed.refreshUnreadCount()
}

async function handleRead(item: Schema<'NotificationItem'>) {
  openRecord(item)
  if (item.readStatus === 'UNREAD') {
    try {
      await markRead(item.notificationId)
      item.readStatus = 'READ'
      void feed.refreshUnreadCount()
    } catch {
      // ignore
    }
  }
}

function goPickup(id: string) {
  emit('navigate')
  try {
    sessionStorage.setItem('campushub:my-pickups:return-state', '{}')
  } catch {
    // 导航不依赖本地存储。
  }
  void router.push(`/pickup/${id}`)
}

function openRecord(item: Schema<'NotificationItem'>) {
  if (!item.businessId) return
  switch (item.businessType) {
    case 'PICKUP_REQUEST':
      goPickup(item.businessId)
      break
    case 'EVALUATION':
      emit('navigate')
      void router.push(`/received-evaluations/${item.businessId}`)
      break
    case 'VERIFICATION_REVIEW':
    case 'POINT_TRANSACTION':
      detail.value = { id: item.businessId, type: item.businessType }
      break
  }
}

watch(() => user.sessionVersion, () => {
  requestVersion++
  detail.value = null
  notifications.value = []
  total.value = 0
  pagination.page = 1
}, { flush: 'sync' })
watch(() => [pagination.page, feed.synchronization, user.sessionVersion], loadNotifications, { immediate: true })
watch(() => feed.latest, update => {
  if (!update) return
  const changedTotal = total.value !== update.total
  total.value = update.total
  const item = update.notification
  const index = notifications.value.findIndex(current => current.notificationId === item.notificationId)
  if (index >= 0) notifications.value[index] = item
  else if (pagination.page === 1) notifications.value.push(item)
  if (pagination.page === 1) {
    notifications.value.sort((a, b) => b.createdAt.localeCompare(a.createdAt)
      || (BigInt(a.notificationId) > BigInt(b.notificationId) ? -1 : 1))
    notifications.value = notifications.value.slice(0, pagination.pageSize)
  } else if (changedTotal) {
    void loadNotifications()
  }
}, { flush: 'sync' })
onUnmounted(() => { requestVersion++ })
</script>

<style scoped>
.notification-list {
  width: 100%;
  height: 100%;
  min-height: 0;
  display: flex;
  flex-direction: column;
}

.notification-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding-bottom: 14px;
  border-bottom: 1px solid var(--el-border-color-light);
}

.notification-heading {
  color: var(--el-text-color-primary);
  font-size: 18px;
  font-weight: 700;
  line-height: 24px;
}

.notification-subtitle {
  margin-top: 3px;
  color: var(--el-text-color-secondary);
  font-size: 12px;
  line-height: 18px;
}

.notification-content {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  padding: 14px 2px 8px 0;
}

.notification-item {
  padding: 14px;
  margin-bottom: 10px;
  border-radius: 8px;
  background: #fff;
  border: 1px solid var(--el-border-color-light);
  cursor: pointer;
  transition: background 0.2s, border-color 0.2s;
}

.notification-item:hover {
  background: var(--el-bg-color-page);
}

.notification-item.unread {
  background: var(--el-color-primary-light-9);
  border-color: var(--el-color-primary-light-8);
}

.notification-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 8px;
  margin-bottom: 8px;
}

.notification-time {
  color: var(--el-text-color-secondary);
  font-size: 12px;
  white-space: nowrap;
}

.notification-type-tag {
  --el-tag-bg-color: var(--el-fill-color-light);
  --el-tag-border-color: var(--el-border-color);
  --el-tag-text-color: var(--el-text-color-regular);
  font-weight: 600;
}

.notification-type-tag--pickup {
  --el-tag-bg-color: var(--el-color-primary-light-9);
  --el-tag-border-color: var(--el-color-primary-light-7);
  --el-tag-text-color: var(--el-color-primary-dark-2);
}

.notification-type-tag--payment {
  --el-tag-bg-color: var(--el-color-warning-light-9);
  --el-tag-border-color: var(--el-color-warning-light-7);
  --el-tag-text-color: var(--el-color-warning);
}

.notification-type-tag--system {
  --el-tag-bg-color: var(--el-fill-color-light);
  --el-tag-border-color: var(--el-border-color);
  --el-tag-text-color: var(--el-text-color-regular);
}

.notification-type-tag--verification {
  --el-tag-bg-color: var(--el-color-success-light-9);
  --el-tag-border-color: var(--el-color-success-light-7);
  --el-tag-text-color: var(--el-color-success);
}

.notification-type-tag--evaluation {
  --el-tag-bg-color: var(--app-accent-soft);
  --el-tag-border-color: var(--app-accent-border);
  --el-tag-text-color: var(--app-accent);
}

.notification-title {
  font-size: 15px;
  font-weight: 500;
  color: var(--el-text-color-primary);
  margin-bottom: 6px;
}

.notification-body {
  white-space: pre-wrap;
  font-size: 14px;
  color: var(--el-text-color-regular);
  line-height: 1.5;
  word-break: break-word;
}

.pagination-wrapper {
  display: flex;
  justify-content: center;
  padding-top: 12px;
  border-top: 1px solid var(--el-border-color-light);
}
</style>
