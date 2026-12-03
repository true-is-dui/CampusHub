import { user, deferred } from './fixtures'
import type { Result } from '../src/api/types'

import { beforeEach, describe, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import { useUserStore } from '../src/store/user'
import { getMe, getUserAvatar } from '../src/api/user'

vi.mock('../src/api/user', () => ({ getMe: vi.fn(), getUserAvatar: vi.fn() }))

describe('user session', () => {
  beforeEach(() => {
    localStorage.clear()
    setActivePinia(createPinia())
    vi.spyOn(URL, 'createObjectURL').mockReturnValue('blob:avatar')
    vi.spyOn(URL, 'revokeObjectURL').mockImplementation(() => {})
  })

  it('keeps access tokens in memory and derives permissions from the loaded user', async () => {
    const store = useUserStore()
    store.setToken('saved')
    vi.mocked(getMe).mockResolvedValue(user({ userId: '1', role: 'ADMIN', authStatus: 'APPROVED' }))
    await store.fetchUserInfo()
    expect(store.isLoggedIn).toBe(true)
    expect(store.isAdmin).toBe(true)
    expect(store.isApproved).toBe(true)
    expect(localStorage.getItem('token')).toBeNull()
  })

  it('clears an invalid current session', async () => {
    const store = useUserStore()
    store.setToken('expired')
    vi.mocked(getMe).mockImplementation(async () => { store.clearToken(); throw new Error('Unauthorized') })
    expect(await store.fetchUserInfo()).toBeNull()
    expect(store.isLoggedIn).toBe(false)
    expect(localStorage.getItem('token')).toBeNull()
  })

  it('does not restore user data when a request finishes after logout', async () => {
    const store = useUserStore()
    store.setToken('old')
    const pending = deferred<Result<'getCurrentUser'>>()
    vi.mocked(getMe).mockReturnValue(pending.promise)
    const request = store.fetchUserInfo()
    store.clearToken()
    pending.resolve(user({ userId: '1', role: 'ADMIN' }))
    expect(await request).toBeNull()
    expect(store.userInfo).toBeNull()
    expect(store.isAdmin).toBe(false)
  })

  it('does not overwrite a new account with the previous account response', async () => {
    const store = useUserStore()
    store.setToken('old')
    const old = deferred<Result<'getCurrentUser'>>()
    vi.mocked(getMe).mockReturnValueOnce(old.promise).mockResolvedValueOnce(user({ userId: '2' }))
    const request = store.fetchUserInfo()
    store.setToken('new')
    await store.fetchUserInfo()
    old.resolve(user({ userId: '1' }))
    await request
    expect(store.userInfo?.userId).toBe('2')
    expect(store.token).toBe('new')
  })

  it('does not clear a new login when the previous account request fails', async () => {
    const store = useUserStore()
    store.setToken('old')
    const old = deferred<Result<'getCurrentUser'>>()
    vi.mocked(getMe).mockReturnValue(old.promise)
    const request = store.fetchUserInfo()
    store.setToken('new')
    old.reject(new Error('Unauthorized'))
    await request
    expect(store.token).toBe('new')
    expect(localStorage.getItem('token')).toBeNull()
  })

  it('clears old profile and releases its avatar when switching accounts', () => {
    const store = useUserStore()
    store.setToken('old')
    store.userInfo = user({ userId: '1' })
    store.updateAvatarUrl('blob:old')
    store.setToken('new')
    expect(store.userInfo).toBeNull()
    expect(store.avatarUrl).toBe('')
    expect(URL.revokeObjectURL).toHaveBeenCalledWith('blob:old')
  })

  it('releases the current avatar on logout', () => {
    const store = useUserStore()
    store.updateAvatarUrl('blob:old')
    store.clearToken()
    expect(URL.revokeObjectURL).toHaveBeenCalledWith('blob:old')
  })

  it('ignores an avatar response from a logged out session', async () => {
    const store = useUserStore()
    store.setToken('old')
    store.userInfo = user({ userId: '1' })
    const pending = deferred<Blob>()
    vi.mocked(getUserAvatar).mockReturnValue(pending.promise)
    const request = store.loadAvatar()
    store.clearToken()
    pending.resolve(new Blob(['avatar']))
    await request
    expect(store.avatarUrl).toBe('')
    expect(URL.createObjectURL).not.toHaveBeenCalled()
  })

  it('keeps an uploaded avatar when an earlier download finishes later', async () => {
    const store = useUserStore()
    store.setToken('session')
    store.userInfo = user({ userId: '1' })
    const pending = deferred<Blob>()
    vi.mocked(getUserAvatar).mockReturnValue(pending.promise)
    const request = store.loadAvatar()
    store.updateAvatarUrl('blob:uploaded')
    pending.resolve(new Blob(['outdated']))
    await request
    expect(store.avatarUrl).toBe('blob:uploaded')
  })

  it('releases the previous avatar when loading its replacement', async () => {
    const store = useUserStore()
    store.setToken('session')
    store.userInfo = user({ userId: '1' })
    store.updateAvatarUrl('blob:old')
    vi.mocked(getUserAvatar).mockResolvedValue(new Blob(['new']))
    await store.loadAvatar()
    expect(store.avatarUrl).toBe('blob:avatar')
    expect(URL.revokeObjectURL).toHaveBeenCalledWith('blob:old')
  })
})
