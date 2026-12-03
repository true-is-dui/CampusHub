import { fetchEventSource, EventStreamContentType } from '@microsoft/fetch-event-source'
import type { Schema } from './types'
import { invalidateSession, renewSession, sessionIdentity } from './session'
import { useUserStore } from '../store/user'

class StopSubscription extends Error {}

export function subscribeNotifications(handlers: {
  ready: () => void
  update: (data: Schema<'NotificationUpdate'>) => void
  connecting: () => void
  disconnected: () => void
}) {
  const user = useUserStore()
  const session = sessionIdentity()
  const version = user.sessionVersion
  const controller = new AbortController()
  const active = () => !controller.signal.aborted && version === user.sessionVersion && session === sessionIdentity()
  let sentToken = user.token
  let renewed = false

  void fetchEventSource('/api/v1/users/me/notifications/stream', {
    signal: controller.signal,
    openWhenHidden: true,
    fetch(url, init) {
      if (!active()) throw new StopSubscription()
      sentToken = user.token
      const headers = new Headers(init?.headers)
      headers.set('Authorization', 'Bearer ' + sentToken)
      return fetch(url, { ...init, headers, cache: 'no-store' })
    },
    async onopen(response) {
      if (!active()) throw new StopSubscription()
      if (response.status === 401) {
        await response.body?.cancel()
        if (renewed) {
          invalidateSession()
          throw new StopSubscription()
        }
        await renewSession(session, sentToken)
        if (!active()) throw new StopSubscription()
        renewed = true
        throw new Error('Retry with renewed credentials')
      }
      if (!response.ok) {
        await response.body?.cancel()
        if (response.status >= 400 && response.status < 500 && response.status !== 429) {
          throw new StopSubscription()
        }
        throw new Error('Notification service unavailable')
      }
      if (!response.headers.get('content-type')?.startsWith(EventStreamContentType)) {
        await response.body?.cancel()
        throw new StopSubscription()
      }
      renewed = false
    },
    onmessage(event) {
      if (!active()) return
      if (event.event === 'notification.ready') handlers.ready()
      if (event.event === 'notification.updated') {
        handlers.update(JSON.parse(event.data) as Schema<'NotificationUpdate'>)
      }
    },
    onclose() {
      throw new Error('Notification connection closed')
    },
    onerror(error) {
      if (!active() || error instanceof StopSubscription) throw error
      handlers.connecting()
    }
  }).catch(() => { if (active()) handlers.disconnected() })

  return () => controller.abort()
}
