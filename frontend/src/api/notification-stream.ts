import { EventSource } from 'eventsource'
import type { Schema } from './types'
import { invalidateSession, renewSession, sessionIdentity } from './session'
import { useUserStore } from '../store/user'

export function subscribeNotifications(handlers: {
  snapshot: (data: Schema<'NotificationSnapshot'>) => void
  update: (data: Schema<'NotificationUpdate'>) => void
  disconnected: () => void
}) {
  const user = useUserStore()
  const session = sessionIdentity()
  const version = user.sessionVersion
  let stopped = false
  const active = () => !stopped && version === user.sessionVersion && session === sessionIdentity()
  const source = new EventSource(new URL('/api/v1/users/me/notifications/stream', window.location.origin), {
    fetch: async (url, init) => {
      if (!active()) throw new DOMException('Session changed', 'AbortError')
      const token = user.token
      const send = () => {
        const headers = new Headers(init.headers)
        headers.set('Authorization', `Bearer ${user.token}`)
        return fetch(url, { ...init, headers, cache: 'no-store' })
      }
      let response = await send()
      if (response.status === 401 && active() && !init.signal?.aborted) {
        await response.body?.cancel()
        await renewSession(session, token)
        if (!active() || init.signal?.aborted) throw new DOMException('Session changed', 'AbortError')
        response = await send()
        if (response.status === 401 && active()) invalidateSession()
      }
      if (response.status >= 500) {
        await response.body?.cancel()
        throw new Error('Notification service unavailable')
      }
      return response
    }
  })
  source.addEventListener('notification.snapshot', event => {
    if (active()) handlers.snapshot(JSON.parse(event.data) as Schema<'NotificationSnapshot'>)
  })
  source.addEventListener('notification.updated', event => {
    if (active()) handlers.update(JSON.parse(event.data) as Schema<'NotificationUpdate'>)
  })
  source.onerror = () => { if (active()) handlers.disconnected() }
  return () => {
    stopped = true
    source.close()
  }
}
