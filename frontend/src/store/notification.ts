import { defineStore } from 'pinia'
import { ref, shallowRef } from 'vue'
import type { Schema } from '../api/types'
import { getUnreadCount } from '../api/notification'
import { subscribeNotifications } from '../api/notification-stream'
import { useUserStore } from './user'

export const useNotificationStore = defineStore('notification', () => {
  const unreadCount = ref(0)
  const status = ref<'connecting' | 'connected' | 'disconnected'>('disconnected')
  const revision = ref(0)
  const synchronization = ref(0)
  const latest = shallowRef<Schema<'NotificationUpdate'> | null>(null)
  let unsubscribe: (() => void) | undefined
  let countRequest = 0

  async function refreshUnreadCount() {
    const user = useUserStore()
    const session = user.sessionVersion
    const request = ++countRequest
    const before = revision.value
    if (!user.isLoggedIn) return
    try {
      const data = await getUnreadCount()
      if (request === countRequest && session === user.sessionVersion && before === revision.value) {
        unreadCount.value = data.unreadCount
      }
    } catch {
      // The next ready event or manual refresh retries the query.
    }
  }

  function stop() {
    unsubscribe?.()
    unsubscribe = undefined
    countRequest++
    unreadCount.value = 0
    status.value = 'disconnected'
    latest.value = null
    revision.value++
  }

  function connect() {
    unsubscribe?.()
    status.value = 'connecting'
    void refreshUnreadCount()
    unsubscribe = subscribeNotifications({
      ready() {
        status.value = 'connected'
        synchronization.value++
        void refreshUnreadCount()
      },
      update(data) {
        unreadCount.value = data.unreadCount
        revision.value++
        latest.value = data
      },
      connecting() { status.value = 'connecting' },
      disconnected() { status.value = 'disconnected' }
    })
  }

  return { unreadCount, status, revision, synchronization, latest, refreshUnreadCount, connect, stop }
})
