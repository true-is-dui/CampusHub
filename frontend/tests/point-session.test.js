import { beforeEach, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import { useUserStore } from '../src/store/user'
import { getPointBalance, getPointTransactions, checkIn } from '../src/api/points'

vi.mock('../src/api/user', () => ({ getMe: vi.fn(), getUserAvatar: vi.fn() }))
vi.mock('../src/api/points', () => ({
  getPointBalance: vi.fn(), getPointTransactions: vi.fn(), checkIn: vi.fn()
}))

const deferred = () => {
  let resolve, reject
  const promise = new Promise((yes, no) => { resolve = yes; reject = no })
  return { promise, resolve, reject }
}
let store
beforeEach(() => {
  vi.resetAllMocks()
  localStorage.clear()
  setActivePinia(createPinia())
  store = useUserStore()
  store.setToken('first')
  store.userInfo = { userId: 1, pointBalance: 10 }
  getPointTransactions.mockResolvedValue({ list: [] })
})

it('ignores the previous account balance and check-in status', async () => {
  const old = deferred()
  getPointBalance.mockReturnValueOnce(old.promise).mockResolvedValueOnce({ pointBalance: 20 })
  const request = store.fetchPointStatus()
  store.setToken('second')
  store.userInfo = { userId: 2, pointBalance: 20 }
  await store.fetchPointStatus()
  old.resolve({ pointBalance: 10 })
  expect(await request).toBeNull()
  expect(store.userInfo).toEqual({ userId: 2, pointBalance: 20 })
  expect(store.checkedIn).toBe(false)
})

it('keeps the latest refresh when older requests finish later', async () => {
  const old = deferred()
  getPointBalance.mockReturnValueOnce(old.promise).mockResolvedValueOnce({ pointBalance: 30 })
  const request = store.fetchPointStatus()
  await store.fetchPointStatus()
  old.resolve({ pointBalance: 10 })
  await request
  expect(store.userInfo.pointBalance).toBe(30)
})

it('deduplicates check-in and prevents an earlier balance read from undoing it', async () => {
  const old = deferred(), pendingCheckIn = deferred()
  getPointBalance.mockReturnValue(old.promise)
  checkIn.mockReturnValue(pendingCheckIn.promise)
  const refresh = store.fetchPointStatus()
  const submission = store.checkIn()
  expect(await store.checkIn()).toBeNull()
  pendingCheckIn.resolve({ pointBalance: 15, earnedPoints: 5 })
  expect(await submission).toEqual({ pointBalance: 15, earnedPoints: 5 })
  old.resolve({ pointBalance: 10 })
  await refresh
  expect(store.userInfo.pointBalance).toBe(15)
  expect(store.checkedIn).toBe(true)
  expect(store.checkInStatusLoaded).toBe(true)
  expect(store.checkInLoading).toBe(false)
  expect(checkIn).toHaveBeenCalledOnce()
})

it.each(['resolve', 'reject'])('ignores a previous account check-in %s', async outcome => {
  const old = deferred(), current = deferred()
  checkIn.mockReturnValueOnce(old.promise).mockReturnValueOnce(current.promise)
  const first = store.checkIn()
  store.setToken('second')
  store.userInfo = { userId: 2, pointBalance: 20 }
  const second = store.checkIn()
  if (outcome === 'resolve') old.resolve({ pointBalance: 15 })
  else old.reject({ code: 'ALREADY_CHECKED_IN_TODAY', errors: [], requestId: 'request-id' })
  expect(await first).toBeNull()
  expect(store.userInfo.pointBalance).toBe(20)
  expect(store.checkedIn).toBe(false)
  expect(store.checkInLoading).toBe(true)
  current.resolve({ pointBalance: 25 })
  await second
  expect(store.userInfo.pointBalance).toBe(25)
})

it('clears point status when logging out with a pending request', async () => {
  const old = deferred()
  getPointBalance.mockReturnValue(old.promise)
  const request = store.fetchPointStatus()
  store.clearToken()
  old.resolve({ pointBalance: 10 })
  expect(await request).toBeNull()
  expect(store.userInfo).toBeNull()
  expect(store.checkInStatusLoaded).toBe(false)
})

it('records current-session already-checked-in responses and permits retry after other errors', async () => {
  checkIn.mockRejectedValueOnce(new Error('Network error'))
    .mockRejectedValueOnce({ code: 'ALREADY_CHECKED_IN_TODAY', errors: [], requestId: 'request-id' })
  await expect(store.checkIn()).rejects.toThrow('Network error')
  expect(store.checkedIn).toBe(false)
  expect(store.checkInLoading).toBe(false)
  await expect(store.checkIn()).rejects.toMatchObject({ code: 'ALREADY_CHECKED_IN_TODAY', errors: [], requestId: 'request-id' })
  expect(store.checkedIn).toBe(true)
})
