import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import { createMemoryHistory, createRouter } from 'vue-router'
import { mount, flushPromises, type VueWrapper } from '@vue/test-utils'
import { ElMessageBox } from 'element-plus'
import { listenForSessionChanges } from '../src/api/session'
import { useUserStore } from '../src/store/user'
import { getMe } from '../src/api/user'
import { checkIn, getPointBalance, getPointTransactions } from '../src/api/points'
import Layout from '../src/views/Layout.vue'
import PaymentDetail from '../src/views/user/PaymentDetail.vue'
import { user, page } from './fixtures'

const { get, post } = vi.hoisted(() => ({ get: vi.fn(), post: vi.fn() }))
vi.mock('../src/api/request', () => ({ default: { get, post } }))
vi.mock('../src/api/user', () => ({ getMe: vi.fn(), getUserAvatar: vi.fn().mockRejectedValue(new Error('No avatar')) }))
vi.mock('../src/api/points', () => ({ getPointBalance: vi.fn(), getPointTransactions: vi.fn(), checkIn: vi.fn() }))
vi.mock('../src/api/notification', () => ({ getUnreadCount: vi.fn().mockResolvedValue({ unreadCount: 0 }) }))
vi.mock('../src/views/notification/NotificationList.vue', () => ({ default: { template: '<div class="private-notifications">通知内容</div>' } }))
vi.mock('../src/views/auth/AuthDialog.vue', () => ({ default: {
  props: ['modelValue'], template: '<div v-if="modelValue" class="login-dialog" />'
} }))

let screen: VueWrapper | undefined
let stopListening: (() => void) | undefined
beforeEach(() => {
  setActivePinia(createPinia())
  localStorage.clear()
  get.mockResolvedValue(null)
  post.mockResolvedValue({ token: 'account-b', expiresIn: 900 })
  vi.mocked(getMe).mockResolvedValue(user({ userId: '2', role: 'USER' }))
  vi.mocked(getPointBalance).mockResolvedValue({ pointBalance: 10 })
  vi.mocked(getPointTransactions).mockImplementation(async params => {
    if (params?.type === 'EARN_CHECK_IN') return page([])
    return page([{ transactionId: `${useUserStore().userInfo?.userId}01`, type: 'EARN_CHECK_IN', amount: 5, balanceAfter: 10,
      relatedPickupId: null, createdAt: '2026-12-03T10:00:00' }])
  })
  Object.defineProperty(navigator, 'locks', { configurable: true, value: {
    request: (_name: string, action: () => Promise<unknown>) => Promise.resolve().then(action)
  } })
})
afterEach(() => { screen?.unmount(); stopListening?.(); screen = undefined; stopListening = undefined })

async function openPoints() {
  const store = useUserStore()
  store.setToken('account-a'); store.userInfo = user({ userId: '1' })
  const router = createRouter({ history: createMemoryHistory(), routes: [
    { path: '/points', component: PaymentDetail, meta: { auth: true } },
    { path: '/hall', component: { template: '<div>hall</div>' } }
  ] })
  await router.push('/points')
  screen = mount(Layout, { global: {
    plugins: [router],
    stubs: { ElMenu: { template: '<div />', methods: { updateActiveIndex() {} } },
      ElTable: { props: ['data'], template: '<div class="private-rows"><span v-for="row in data">transaction:{{ row.transactionId }}</span></div>' } },
    config: { warnHandler: () => {} }, directives: { loading: () => {} }
  } })
  stopListening = listenForSessionChanges(() => router.replace({ path: router.currentRoute.value.fullPath, force: true }))
  await flushPromises()
  expect(screen.text()).toContain('transaction:101')
  return screen
}

it('closes an existing login dialog when another tab establishes the user profile', async () => {
  const view = await openPoints()
  await view.get('.logout-action').trigger('click')
  await flushPromises()
  expect(view.find('.login-dialog').exists()).toBe(true)
  remoteSession('login:b')
  await flushPromises()
  expect(useUserStore().userInfo?.userId).toBe('2')
  expect(view.find('.login-dialog').exists()).toBe(false)
})

function remoteSession(value: string) {
  localStorage.setItem('campushub.session', value)
  window.dispatchEvent(new StorageEvent('storage', { key: 'campushub.session', newValue: value }))
}

it('removes private page data after another tab logs out', async () => {
  const view = await openPoints()
  await view.get('.message-entry').trigger('click')
  expect(view.find('.private-notifications').exists()).toBe(true)
  remoteSession('logout:a')
  await flushPromises()
  expect(useUserStore().isLoggedIn).toBe(false)
  expect(view.find('.private-rows').exists()).toBe(false)
  expect(view.text()).not.toContain('transaction:101')
  expect(view.find('.private-notifications').exists()).toBe(false)
})

it('reloads the open page for the account selected in another tab', async () => {
  const view = await openPoints()
  remoteSession('login:b')
  await flushPromises()
  expect(useUserStore().userInfo?.userId).toBe('2')
  expect(view.text()).toContain('transaction:201')
  expect(view.text()).not.toContain('transaction:101')
})

it('keeps the page and shows check-in success when only the access token changes', async () => {
  const view = await openPoints()
  const store = useUserStore()
  const revision = store.sessionVersion
  const alert = vi.spyOn(ElMessageBox, 'alert').mockImplementation(() => new Promise(() => {}))
  vi.mocked(checkIn).mockImplementation(async () => {
    store.renewToken('renewed-access')
    vi.mocked(getPointBalance).mockResolvedValue({ pointBalance: 15 })
    vi.mocked(getPointTransactions).mockResolvedValue(page([{ transactionId: '101', type: 'EARN_CHECK_IN',
      amount: 5, balanceAfter: 15, relatedPickupId: null, createdAt: new Date().toISOString() }]))
    return { pointBalance: 15, earnedPoints: 5 }
  })
  await view.get('.checkin-button').trigger('click')
  await flushPromises()
  await new Promise(resolve => setTimeout(resolve, 700))
  expect(store.checkedIn).toBe(true)
  expect(store.sessionVersion).toBe(revision)
  expect(alert).toHaveBeenCalledOnce()
})
vi.mock('../src/api/notification-stream', () => ({ subscribeNotifications: vi.fn(() => vi.fn()) }))
