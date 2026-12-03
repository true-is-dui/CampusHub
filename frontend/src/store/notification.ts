import { defineStore } from 'pinia'
import { ref } from 'vue'
import type { Schema } from '../api/types'
import { subscribeNotifications } from '../api/notification-stream'

export const useNotificationStore = defineStore('notification', () => {
  const list = ref<Schema<'NotificationItem'>[]>([])
  const total = ref(0)
  const unreadCount = ref(0)
  const connected = ref(false)
  const revision = ref(0)
  let unsubscribe: (() => void) | undefined

  function stop() {
    unsubscribe?.()
    unsubscribe = undefined
    list.value = []
    total.value = 0
    unreadCount.value = 0
    connected.value = false
    revision.value++
  }

  function connect() {
    unsubscribe?.()
    connected.value = false
    unsubscribe = subscribeNotifications({
      snapshot(data) {
        list.value = data.list
        total.value = data.total
        unreadCount.value = data.unreadCount
        connected.value = true
        revision.value++
      },
      update(data) {
        list.value = [...list.value.filter(item => item.notificationId !== data.notification.notificationId),
          data.notification]
          .sort((a, b) => b.createdAt.localeCompare(a.createdAt)
            || (BigInt(a.notificationId) > BigInt(b.notificationId) ? -1 : 1))
          .slice(0, 10)
        total.value = data.total
        unreadCount.value = data.unreadCount
        revision.value++
      },
      disconnected() { connected.value = false }
    })
  }

  return { list, total, unreadCount, connected, revision, connect, stop }
})
