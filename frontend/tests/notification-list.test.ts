import { afterEach, expect, it, vi } from 'vitest'
import { shallowMount, flushPromises } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import NotificationList from '../src/views/notification/NotificationList.vue'
import { useNotificationStore } from '../src/store/notification'
import { useUserStore } from '../src/store/user'
import { getNotifications } from '../src/api/notification'

vi.mock('vue-router', () => ({ useRouter: () => ({ push: vi.fn() }) }))
vi.mock('../src/api/notification', () => ({ getNotifications: vi.fn(), markRead: vi.fn() }))
vi.mock('../src/api/notification-stream', () => ({ subscribeNotifications: vi.fn() }))
vi.mock('../src/api/user', () => ({ getMe: vi.fn(), getUserAvatar: vi.fn() }))
vi.mock('../src/api/points', () => ({ getPointBalance: vi.fn(), getPointTransactions: vi.fn(), checkIn: vi.fn() }))
afterEach(() => vi.clearAllMocks())

it('renders streamed notification content on the first page without querying it again', async () => {
  const pinia = createPinia()
  setActivePinia(pinia)
  useUserStore().setToken('token')
  const feed = useNotificationStore()
  const wrapper = shallowMount(NotificationList, { global: {
    plugins: [pinia], directives: { loading: () => {} }, config: { warnHandler: () => {} }
  } })
  feed.connected = true
  feed.list = [{ notificationId: '1', title: '已收到凭证', content: '请查看并确认完成', type: 'PICKUP',
    businessId: '10', businessType: 'PICKUP_REQUEST', readStatus: 'UNREAD', createdAt: '2026-12-03T18:00:00' }]
  feed.total = 1
  feed.revision++
  await flushPromises()
  expect(wrapper.text()).toContain('已收到凭证')
  expect(wrapper.text()).toContain('请查看并确认完成')
  expect(getNotifications).not.toHaveBeenCalled()
  wrapper.unmount()
})
