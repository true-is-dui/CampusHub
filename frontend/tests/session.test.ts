import { beforeEach, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import { ApiError } from '../src/api/error'
import { useUserStore } from '../src/store/user'
import { renewSession, sessionIdentity, signOut, signIn } from '../src/api/session'
import { deferred, user } from './fixtures'

const { get, post } = vi.hoisted(() => ({ get: vi.fn(), post: vi.fn() }))
vi.mock('../src/api/request', () => ({ default: { get, post } }))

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
