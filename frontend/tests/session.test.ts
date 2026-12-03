import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import { flushPromises } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { ApiError } from '../src/api/error'
import { useUserStore } from '../src/store/user'
import { initializeSession, listenForSessionChanges, renewSession, sessionIdentity, signOut, signIn } from '../src/api/session'
import { deferred, user } from './fixtures'

const { get, post } = vi.hoisted(() => ({ get: vi.fn(), post: vi.fn() }))
vi.mock('../src/api/request', () => ({ default: { get, post } }))
vi.mock('../src/utils/message', () => ({ showErrorMessage: vi.fn() }))
let stopListening: (() => void) | undefined
afterEach(() => { stopListening?.(); stopListening = undefined })

beforeEach(() => {
  setActivePinia(createPinia())
  localStorage.clear()
  get.mockReset().mockResolvedValue(null)
  post.mockReset()
  document.cookie = 'XSRF-TOKEN=; Max-Age=0; Path=/'
  let queue: Promise<unknown> = Promise.resolve()
  Object.defineProperty(navigator, 'locks', { configurable: true, value: {
    request: vi.fn((_name: string, action: () => Promise<unknown>) => {
      const result = queue.then(action)
      queue = result.catch(() => {})
      return result
    })
  } })
})

it('merges simultaneous refreshes and preserves the current profile', async () => {
  const store = useUserStore()
  store.setToken('old')
  store.userInfo = user({ userId: '1' })
  const pending = deferred<{ token: string; expiresIn: number }>()
  post.mockReturnValue(pending.promise)
  const first = renewSession('', 'old')
  const second = renewSession('', 'old')
  expect(first).toBe(second)
  pending.resolve({ token: 'new', expiresIn: 900 })
  await first
  expect(post).toHaveBeenCalledTimes(1)
  expect(store.token).toBe('new')
  expect(store.userInfo?.userId).toBe('1')
  expect(localStorage.getItem('token')).toBeNull()
})

it('serializes logout after an in-flight refresh and finishes logged out', async () => {
  const store = useUserStore()
  store.setToken('old')
  const pending = deferred<{ token: string; expiresIn: number }>()
  post.mockImplementation((path: string) => path === '/auth/refresh' ? pending.promise : Promise.resolve(null))
  const refresh = renewSession('', 'old')
  const logout = signOut()
  pending.resolve({ token: 'new', expiresIn: 900 })
  await Promise.all([refresh, logout])
  expect(post.mock.calls.map(call => call[0])).toEqual(['/auth/refresh', '/auth/logout'])
  expect(store.isLoggedIn).toBe(false)
  expect(sessionIdentity()).toMatch(/^logout:/)
})

it('rejects a queued refresh when another tab changed the login session', async () => {
  const store = useUserStore()
  store.setToken('account-b')
  localStorage.setItem('campushub.session', 'login:b')
  await expect(renewSession('login:a', 'account-a')).rejects.toMatchObject({ code: 'ERR_CANCELED' })
  expect(post).not.toHaveBeenCalled()
  expect(store.token).toBe('account-b')
})

it('keeps identity on a temporary Redis failure but clears an expired refresh session', async () => {
  const store = useUserStore()
  store.setToken('old')
  const body = { code: 'AUTH_SERVICE_UNAVAILABLE', message: '暂不可用', errors: [], data: null, requestId: 'id' }
  post.mockRejectedValueOnce(new ApiError(body, 503, {}))
  await expect(renewSession('', 'old')).rejects.toMatchObject({ status: 503 })
  expect(store.token).toBe('old')
  post.mockRejectedValueOnce(new ApiError({ ...body, code: 'AUTHENTICATION_REQUIRED' }, 401, {}))
  await expect(renewSession('', 'old')).rejects.toMatchObject({ status: 401 })
  expect(store.isLoggedIn).toBe(false)
})

it('uses the CSRF bootstrap and publishes login changes without persisting access tokens', async () => {
  post.mockResolvedValue({ token: 'access', expiresIn: 900 })
  await signIn({ username: 'alice', password: 'Passw0rd' })
  expect(get).toHaveBeenCalledWith('/auth/csrf', { silentError: false })
  expect(post).toHaveBeenCalledWith('/auth/login', { username: 'alice', password: 'Passw0rd' }, { silentError: false })
  expect(useUserStore().token).toBe('access')
  expect(sessionIdentity()).toMatch(/^login:/)
  expect(localStorage.getItem('token')).toBeNull()
})

it('loads the new profile before rechecking the current route after a remote login', async () => {
  const store = useUserStore()
  store.setToken('account-a'); store.userInfo = user({ userId: '1' })
  get.mockImplementation(async (path: string) => path === '/users/me' ? user({ userId: '2', role: 'ADMIN' }) : null)
  post.mockResolvedValue({ token: 'account-b', expiresIn: 900 })
  const recheckRoute = vi.fn(async () => {
    expect(store.userInfo?.userId).toBe('2')
    expect(store.isAdmin).toBe(true)
  })
  stopListening = listenForSessionChanges(recheckRoute)
  localStorage.setItem('campushub.session', 'login:b')
  window.dispatchEvent(new StorageEvent('storage', { key: 'campushub.session', newValue: 'login:b' }))
  await flushPromises()
  expect(store.token).toBe('account-b')
  expect(recheckRoute).toHaveBeenCalledOnce()
})

it('clears local identity and rechecks the route after another tab logs out', async () => {
  const store = useUserStore()
  store.setToken('account-a'); store.userInfo = user({ userId: '1' })
  const revision = store.sessionVersion
  const recheckRoute = vi.fn(async () => {})
  stopListening = listenForSessionChanges(recheckRoute)
  localStorage.setItem('campushub.session', 'logout:a')
  window.dispatchEvent(new StorageEvent('storage', { key: 'campushub.session', newValue: 'logout:a' }))
  await flushPromises()
  expect(store.isLoggedIn).toBe(false)
  expect(store.userInfo).toBeNull()
  expect(store.sessionVersion).toBeGreaterThan(revision)
  expect(recheckRoute).toHaveBeenCalledOnce()
  expect(post).not.toHaveBeenCalled()
})

it('ignores an obsolete storage event after a later login', async () => {
  const store = useUserStore()
  store.setToken('account-b'); store.userInfo = user({ userId: '2' })
  const recheckRoute = vi.fn(async () => {})
  stopListening = listenForSessionChanges(recheckRoute)
  localStorage.setItem('campushub.session', 'login:b')
  window.dispatchEvent(new StorageEvent('storage', { key: 'campushub.session', newValue: 'logout:a' }))
  await flushPromises()
  expect(store.token).toBe('account-b')
  expect(recheckRoute).not.toHaveBeenCalled()
})

it('does not attach a new login to the previous session refresh', async () => {
  const store = useUserStore()
  store.setToken('account-a')
  localStorage.setItem('campushub.session', 'login:a')
  const pending = deferred<{ token: string; expiresIn: number }>()
  post.mockReturnValueOnce(pending.promise).mockResolvedValue({ token: 'account-b', expiresIn: 900 })
  const oldRefresh = renewSession('login:a', 'account-a').catch(error => error)
  await flushPromises()
  get.mockImplementation(async (path: string) => path === '/users/me' ? user({ userId: '2' }) : null)
  stopListening = listenForSessionChanges(vi.fn(async () => {}))
  localStorage.setItem('campushub.session', 'login:b')
  window.dispatchEvent(new StorageEvent('storage', { key: 'campushub.session', newValue: 'login:b' }))
  pending.resolve({ token: 'stale-account-a', expiresIn: 900 })
  expect(await oldRefresh).toMatchObject({ code: 'ERR_CANCELED' })
  await flushPromises()
  expect(store.token).toBe('account-b')
  expect(store.userInfo?.userId).toBe('2')
})

it('allows a later initialization retry after a temporary cross-tab synchronization failure', async () => {
  const recheckRoute = vi.fn(async () => {})
  stopListening = listenForSessionChanges(recheckRoute)
  post.mockRejectedValueOnce(new ApiError({ code: 'AUTH_SERVICE_UNAVAILABLE', message: '暂不可用',
    errors: [], data: null, requestId: 'id' }, 503, {}))
    .mockResolvedValue({ token: 'account-b', expiresIn: 900 })
  localStorage.setItem('campushub.session', 'login:b')
  window.dispatchEvent(new StorageEvent('storage', { key: 'campushub.session', newValue: 'login:b' }))
  await flushPromises()
  expect(post).toHaveBeenCalledTimes(1)
  expect(recheckRoute).not.toHaveBeenCalled()
  await initializeSession()
  expect(useUserStore().token).toBe('account-b')
  expect(post).toHaveBeenCalledTimes(2)
})
