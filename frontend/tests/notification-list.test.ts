import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import { shallowMount, flushPromises, type VueWrapper } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { ElPagination } from 'element-plus'
import NotificationList from '../src/views/notification/NotificationList.vue'
import Layout from '../src/views/Layout.vue'
import { useNotificationStore } from '../src/store/notification'
import { useUserStore } from '../src/store/user'
import { getNotifications, getUnreadCount } from '../src/api/notification'
import { subscribeNotifications } from '../src/api/notification-stream'
import type { Schema, Result } from '../src/api/types'
import { page } from './fixtures'

vi.mock('vue-router', () => ({
  useRouter: () => ({ push: vi.fn() }),
  useRoute: () => ({ path: '/hall', fullPath: '/hall', query: {} })
}))
vi.mock('../src/views/auth/AuthDialog.vue', () => ({ default: { template: '<div />' } }))
vi.mock('../src/api/notification', () => ({ getNotifications: vi.fn(), getUnreadCount: vi.fn(), markRead: vi.fn() }))
vi.mock('../src/api/notification-stream', () => ({ subscribeNotifications: vi.fn() }))
vi.mock('../src/api/auth', () => ({ logout: vi.fn() }))
vi.mock('../src/api/user', () => ({ getMe: vi.fn(), getUserAvatar: vi.fn() }))
vi.mock('../src/api/points', () => ({ getPointBalance: vi.fn(), getPointTransactions: vi.fn(), checkIn: vi.fn() }))
let wrapper: VueWrapper
let layout: VueWrapper | undefined
let handlers: Parameters<typeof subscribeNotifications>[0]
let pinia: ReturnType<typeof createPinia>
beforeEach(() => {
  vi.clearAllMocks()
  localStorage.clear()
  pinia = createPinia()
  setActivePinia(pinia)
  useUserStore().setToken('token')
  vi.mocked(getUnreadCount).mockResolvedValue({ unreadCount: 2 })
  vi.mocked(getNotifications).mockResolvedValue({ ...page([notice('1')]), total: 30 })
  vi.mocked(subscribeNotifications).mockImplementation(value => { handlers = value; return vi.fn() })
})
afterEach(() => { wrapper?.unmount(); layout?.unmount(); layout = undefined })
function notice(id: string, readStatus: 'READ' | 'UNREAD' = 'UNREAD'): Schema<'NotificationItem'> {
  return { notificationId: id, title: '通知' + id, content: '内容', type: 'SYSTEM',
    businessId: null, businessType: null, readStatus, createdAt: '2026-12-03T18:00:00' }
}
function mountList() {
  wrapper = shallowMount(NotificationList, { global: {
    plugins: [pinia], components: { ElPagination }, stubs: { ElPagination: false },
    directives: { loading: () => {} }, config: { warnHandler: () => {} }
  } })
  return useNotificationStore()
}

it('queries the first page even without SSE and manually refreshes without reconnecting', async () => {
  mountList()
  await flushPromises()
  expect(getNotifications).toHaveBeenCalledWith({ page: 1, pageSize: 10 })
  expect(wrapper.text()).toContain('通知1')
  await wrapper.find('[aria-label="刷新消息通知"]').trigger('click')
  await flushPromises()
  expect(getNotifications).toHaveBeenCalledTimes(2)
  expect(getUnreadCount).toHaveBeenCalledTimes(1)
  expect(subscribeNotifications).not.toHaveBeenCalled()
})

it('merges pushed content and read changes without duplicate rows or another query', async () => {
  const feed = mountList()
  feed.connect()
  await flushPromises()
  handlers.update({ notification: notice('2'), total: 31, unreadCount: 3 })
  handlers.update({ notification: notice('2'), total: 31, unreadCount: 3 })
  handlers.update({ notification: notice('1', 'READ'), total: 31, unreadCount: 2 })
  await flushPromises()
  expect(wrapper.findAll('.notification-item')).toHaveLength(2)
  expect(wrapper.findAll('.notification-item.unread')).toHaveLength(1)
  expect(wrapper.text()).toContain('通知2')
  expect(getNotifications).toHaveBeenCalledTimes(1)
})

it('keeps page three and its rows during token renewal through Layout and real pagination', async () => {
  const feed = mountList()
  layout = shallowMount(Layout, { global: {
    plugins: [pinia], mocks: { $route: { fullPath: '/hall' } },
    stubs: { ElMenu: { template: '<div />', methods: { updateActiveIndex() {} } } },
    config: { warnHandler: () => {} }, directives: { loading: () => {} }
  } })
  await flushPromises()
  const pagination = wrapper.findComponent(ElPagination)
  pagination.vm.$emit('update:current-page', 3)
  await flushPromises()
  expect(getNotifications).toHaveBeenLastCalledWith({ page: 3, pageSize: 10 })
  const session = useUserStore().sessionVersion
  useUserStore().renewToken('renewed')
  await flushPromises()
  expect(useUserStore().sessionVersion).toBe(session)
  expect(pagination.props('currentPage')).toBe(3)
  expect(wrapper.text()).toContain('通知1')
  expect(feed.unreadCount).toBe(2)
  expect(subscribeNotifications).toHaveBeenCalledTimes(1)
  handlers.ready()
  await flushPromises()
  expect(getNotifications).toHaveBeenLastCalledWith({ page: 3, pageSize: 10 })
  expect(pagination.props('currentPage')).toBe(3)
  useUserStore().setToken('another-account')
  await flushPromises()
  expect(pagination.props('currentPage')).toBe(1)
})

it('resynchronizes instead of letting an old query erase an update received in flight', async () => {
  let resolve!: (value: Result<'myNotifications'>) => void
  vi.mocked(getNotifications).mockReturnValueOnce(new Promise(done => { resolve = done }))
    .mockResolvedValue({ ...page([notice('2'), notice('1')]), total: 2 })
  const feed = mountList()
  feed.connect()
  handlers.update({ notification: notice('2'), total: 2, unreadCount: 2 })
  resolve({ ...page([notice('1')]), total: 1 })
  await flushPromises()
  expect(getNotifications).toHaveBeenCalledTimes(2)
  expect(wrapper.findAll('.notification-item')).toHaveLength(2)
  expect(wrapper.text()).toContain('通知2')
})
it('shows a stopped connection distinctly from a reconnecting connection', async () => {
  const feed = mountList()
  feed.status = 'disconnected'
  await flushPromises()
  expect(wrapper.text()).toContain('连接已断开')
  expect(wrapper.text()).not.toContain('正在连接')
  feed.status = 'connecting'
  await flushPromises()
  expect(wrapper.text()).toContain('正在连接')
})
