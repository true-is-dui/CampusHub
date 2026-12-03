import { beforeEach, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import { useNotificationStore } from '../src/store/notification'
import type { Schema } from '../src/api/types'
import { subscribeNotifications } from '../src/api/notification-stream'

vi.mock('../src/api/notification-stream', () => ({ subscribeNotifications: vi.fn() }))
let handlers: Parameters<typeof subscribeNotifications>[0]
const close = vi.fn()
beforeEach(() => {
  setActivePinia(createPinia())
  vi.mocked(subscribeNotifications).mockImplementation(value => { handlers = value; return close })
})
function notice(id: string, readStatus: 'READ' | 'UNREAD' = 'UNREAD'): Schema<'NotificationItem'> {
  return { notificationId: id, type: 'SYSTEM', title: '通知', content: '内容', businessId: null,
    businessType: null, createdAt: '2026-12-03T18:00:00', readStatus }
}

it('merges full notification payloads without duplication and uses authoritative counts', () => {
  const feed = useNotificationStore()
  feed.connect()
  handlers.snapshot({ list: [notice('1')], total: 1, unreadCount: 1 })
  const update = { notification: notice('2'), total: 2, unreadCount: 2 }
  handlers.update(update)
  handlers.update(update)
  expect(feed.list.map(item => item.notificationId)).toEqual(['2', '1'])
  expect(feed.unreadCount).toBe(2)
  handlers.update({ notification: notice('1', 'READ'), total: 2, unreadCount: 1 })
  expect(feed.list.find(item => item.notificationId === '1')?.readStatus).toBe('READ')
  expect(feed.unreadCount).toBe(1)
})

it('replaces stale state with a reconnect snapshot and clears it when the session ends', () => {
  const feed = useNotificationStore()
  feed.connect()
  handlers.snapshot({ list: [notice('1')], total: 1, unreadCount: 1 })
  handlers.disconnected()
  expect(feed.connected).toBe(false)
  feed.connect()
  expect(close).toHaveBeenCalled()
  handlers.snapshot({ list: [notice('3', 'READ')], total: 3, unreadCount: 0 })
  expect(feed.list.map(item => item.notificationId)).toEqual(['3'])
  expect(feed.connected).toBe(true)
  feed.stop()
  expect(feed.list).toEqual([])
  expect(feed.unreadCount).toBe(0)
})
