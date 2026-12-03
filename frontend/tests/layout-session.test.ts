import { user, page } from './fixtures'
import type { Result } from '../src/api/types'
import type { VueWrapper } from '@vue/test-utils'
import { afterEach, expect, it, vi } from 'vitest'
import { flushPromises, shallowMount } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import Layout from '../src/views/Layout.vue'
import PaymentDetail from '../src/views/user/PaymentDetail.vue'
import { useUserStore } from '../src/store/user'
import { getPointBalance, getPointTransactions } from '../src/api/points'

vi.mock('vue-router', () => ({
  useRoute: () => ({ path: '/hall', fullPath: '/hall', query: {} }),
  useRouter: () => ({ push: vi.fn(), replace: vi.fn() })
}))
vi.mock('../src/views/notification/NotificationList.vue', () => ({ default: { template: '<div />' } }))
vi.mock('../src/views/auth/AuthDialog.vue', () => ({ default: { template: '<div />' } }))
vi.mock('../src/api/notification', () => ({ getUnreadCount: vi.fn().mockResolvedValue({ unreadCount: 0 }) }))
vi.mock('../src/api/notification-stream', () => ({ subscribeNotifications: vi.fn(() => vi.fn()) }))
vi.mock('../src/api/auth', () => ({ logout: vi.fn() }))
vi.mock('../src/api/points', () => ({ getPointBalance: vi.fn(), getPointTransactions: vi.fn(), checkIn: vi.fn() }))
vi.mock('../src/api/user', () => ({ getMe: vi.fn(), getUserAvatar: vi.fn().mockRejectedValue(new Error('No avatar')) }))
let wrapper: VueWrapper, pointPage: VueWrapper
afterEach(() => { wrapper?.unmount(); pointPage?.unmount(); localStorage.clear() })

it('keeps the new account balance when the previous layout request finishes later', async () => {
  const pinia = createPinia()
  setActivePinia(pinia)
  const store = useUserStore()
  store.setToken('account-a')
  store.userInfo = user({ userId: '1', pointBalance: 10, role: 'USER' })
  let resolveOld!: (value: Result<'pointBalance'>) => void
  vi.mocked(getPointBalance).mockReturnValueOnce(new Promise(resolve => { resolveOld = resolve }))
    .mockResolvedValue({ pointBalance: 20 })
  vi.mocked(getPointTransactions).mockResolvedValue(page([]))
  wrapper = shallowMount(Layout, { global: {
    plugins: [pinia],
    mocks: { $route: { fullPath: '/hall' } },
    stubs: { ElMenu: { template: '<div />', methods: { updateActiveIndex() {} } }, ElTable: true },
    config: { warnHandler: () => {} },
    directives: { loading: () => {} }
  } })
  expect(getPointBalance).toHaveBeenCalledTimes(1)
  store.clearToken()
  store.setToken('account-b')
  store.userInfo = user({ userId: '2', pointBalance: 20, role: 'USER' })
  await flushPromises()
  resolveOld({ pointBalance: 10 })
  await flushPromises()
  expect(store.userInfo).toMatchObject(user({ userId: '2', pointBalance: 20 }))
})

it('updates the point page when a layout refresh supersedes its initial request', async () => {
  const pinia = createPinia()
  setActivePinia(pinia)
  const store = useUserStore()
  store.setToken('account')
  store.userInfo = user({ userId: '1', pointBalance: 10, role: 'USER' })
  let resolveOld!: (value: Result<'pointBalance'>) => void
  vi.mocked(getPointBalance).mockReturnValueOnce(new Promise(resolve => { resolveOld = resolve }))
    .mockResolvedValue({ pointBalance: 30 })
  vi.mocked(getPointTransactions).mockResolvedValue(page([]))
  const global = {
    plugins: [pinia],
    mocks: { $route: { fullPath: '/points' } },
    stubs: { ElMenu: { template: '<div />', methods: { updateActiveIndex() {} } }, ElTable: true },
    config: { warnHandler: () => {} },
    directives: { loading: () => {} }
  }
  pointPage = shallowMount(PaymentDetail, { global })
  wrapper = shallowMount(Layout, { global })
  await flushPromises()
  expect(store.userInfo?.pointBalance).toBe(30)
  expect(localStorage.getItem('campushub:last-point-balance:1')).toBe('30')
  resolveOld({ pointBalance: 10 })
  await flushPromises()
  expect(localStorage.getItem('campushub:last-point-balance:1')).toBe('30')
})
