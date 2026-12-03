import { beforeEach, expect, it, vi } from 'vitest'
import { flushPromises } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { useNotificationStore } from '../src/store/notification'
import { useUserStore } from '../src/store/user'
import { getUnreadCount } from '../src/api/notification'
import { subscribeNotifications } from '../src/api/notification-stream'

vi.mock('../src/api/notification-stream', () => ({ subscribeNotifications: vi.fn() }))
vi.mock('../src/api/notification', () => ({ getUnreadCount: vi.fn() }))
vi.mock('../src/api/user', () => ({ getMe: vi.fn(), getUserAvatar: vi.fn() }))
vi.mock('../src/api/points', () => ({ getPointBalance: vi.fn(), getPointTransactions: vi.fn(), checkIn: vi.fn() }))
let handlers: Parameters<typeof subscribeNotifications>[0]
const close = vi.fn()
beforeEach(() => {
  vi.clearAllMocks()
  localStorage.clear()
  setActivePinia(createPinia())
  useUserStore().setToken('token')
  vi.mocked(getUnreadCount).mockResolvedValue({ unreadCount: 2 })
  vi.mocked(subscribeNotifications).mockImplementation(value => { handlers = value; return close })
})

it('preserves counts while reconnecting and resets them only when the session ends', async () => {
  const feed = useNotificationStore()
  feed.connect()
  handlers.ready()
  await flushPromises()
  expect(feed.unreadCount).toBe(2)
  handlers.connecting()
  feed.connect()
  expect(close).toHaveBeenCalled()
  expect(feed.status).toBe('connecting')
  expect(feed.unreadCount).toBe(2)
  handlers.ready()
  expect(feed.status).toBe('connected')
  expect(feed.synchronization).toBe(2)
  feed.stop()
  expect(feed.unreadCount).toBe(0)
  expect(feed.latest).toBeNull()
  await flushPromises()
  expect(feed.unreadCount).toBe(0)
})

it('does not overwrite a streamed count with an older query response', async () => {
  let resolve!: (value: { unreadCount: number }) => void
  vi.mocked(getUnreadCount).mockReturnValueOnce(new Promise(done => { resolve = done }))
  const feed = useNotificationStore()
  feed.connect()
  handlers.update({ notification: { notificationId: '1', type: 'SYSTEM', title: '通知', content: '内容',
    businessId: null, businessType: null, createdAt: '2026-12-03T18:00:00', readStatus: 'READ' },
    total: 5, unreadCount: 1 })
  resolve({ unreadCount: 4 })
  await flushPromises()
  expect(feed.unreadCount).toBe(1)
})

it('ignores a pending count from the previous account', async () => {
  let resolve!: (value: { unreadCount: number }) => void
  vi.mocked(getUnreadCount).mockReturnValueOnce(new Promise(done => { resolve = done }))
  const feed = useNotificationStore()
  feed.connect()
  useUserStore().setToken('another-account')
  feed.stop()
  resolve({ unreadCount: 9 })
  await flushPromises()
  expect(feed.unreadCount).toBe(0)
})
it('distinguishes a stopped subscription from automatic reconnecting', () => {
  const feed = useNotificationStore()
  feed.connect()
  expect(feed.status).toBe('connecting')
  handlers.ready()
  expect(feed.status).toBe('connected')
  handlers.connecting()
  expect(feed.status).toBe('connecting')
  handlers.disconnected()
  expect(feed.status).toBe('disconnected')
})
