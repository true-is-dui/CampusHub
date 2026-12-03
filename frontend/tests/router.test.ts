import { user } from './fixtures'

import { beforeEach, describe, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import { useUserStore } from '../src/store/user'
import { getMe } from '../src/api/user'
import router from '../src/router'

vi.mock('../src/api/session', () => ({ initializeSession: vi.fn().mockResolvedValue(undefined) }))

vi.mock('../src/api/user', () => ({ getMe: vi.fn(), getUserAvatar: vi.fn() }))

describe('route authorization', () => {
  beforeEach(async () => {
    localStorage.clear()
    setActivePinia(createPinia())
    await router.push('/hall')
  })

  it('preserves the intended location when an anonymous user opens a protected page', async () => {
    await router.push('/publish?campus=XIANLIN')
    expect(router.currentRoute.value.path).toBe('/hall')
    expect(router.currentRoute.value.query).toEqual({ auth: 'login', redirect: '/publish?campus=XIANLIN' })
  })

  it('redirects to login when the saved session is rejected during navigation', async () => {
    useUserStore().setToken('expired')
    vi.mocked(getMe).mockImplementation(async () => { useUserStore().clearToken(); throw new Error('Unauthorized') })
    await router.push('/publish')
    expect(router.currentRoute.value.path).toBe('/hall')
    expect(router.currentRoute.value.query.auth).toBe('login')
  })

  it('loads the current user before entering a protected page', async () => {
    useUserStore().setToken('valid')
    vi.mocked(getMe).mockResolvedValue(user({ userId: '1', role: 'USER' }))
    await router.push('/publish')
    expect(router.currentRoute.value.path).toBe('/publish')
    expect(getMe).toHaveBeenCalledOnce()
  })

  it('denies the administrator page to a normal user', async () => {
    const store = useUserStore()
    store.setToken('valid')
    store.userInfo = user({ userId: '1', role: 'USER' })
    await router.push('/admin/verification')
    expect(router.currentRoute.value.path).toBe('/hall')
  })

  it('allows an administrator to open reviews', async () => {
    useUserStore().setToken('admin')
    vi.mocked(getMe).mockResolvedValue(user({ userId: '1', role: 'ADMIN' }))
    await router.push('/admin/verification')
    expect(router.currentRoute.value.path).toBe('/admin/verification')
  })

  it('rechecks the current private route after a remote logout', async () => {
    const store = useUserStore()
    store.setToken('valid'); store.userInfo = user({ userId: '1' })
    await router.push('/points')
    store.clearToken()
    await router.replace({ path: router.currentRoute.value.fullPath, force: true })
    expect(router.currentRoute.value.path).toBe('/hall')
    expect(router.currentRoute.value.query).toEqual({ auth: 'login', redirect: '/points' })
  })

  it('leaves the administrator page when another account has no administrator role', async () => {
    const store = useUserStore()
    store.setToken('admin'); store.userInfo = user({ userId: '1', role: 'ADMIN' })
    await router.push('/admin/verification')
    store.setToken('user'); store.userInfo = user({ userId: '2', role: 'USER' })
    await router.replace({ path: router.currentRoute.value.fullPath, force: true })
    expect(router.currentRoute.value.path).toBe('/hall')
  })
})
