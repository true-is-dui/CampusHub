import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import { subscribeNotifications } from '../src/api/notification-stream'
import { invalidateSession, renewSession } from '../src/api/session'
import { useUserStore } from '../src/store/user'

vi.mock('../src/api/session', () => ({ invalidateSession: vi.fn(), renewSession: vi.fn(), sessionIdentity: () => localStorage.getItem('session') || '' }))
vi.mock('../src/api/user', () => ({ getMe: vi.fn(), getUserAvatar: vi.fn() }))
vi.mock('../src/api/points', () => ({ getPointBalance: vi.fn(), getPointTransactions: vi.fn(), checkIn: vi.fn() }))
let stop: () => void
const streams: ReadableStreamDefaultController<Uint8Array>[] = []
function response() {
  return new Response(new ReadableStream<Uint8Array>({
    start(controller) {
      streams.push(controller)
      controller.enqueue(new TextEncoder().encode('event: notification.ready\ndata: true\n\n'))
    }
  }), { headers: { 'content-type': 'text/event-stream' } })
}
beforeEach(() => {
  vi.clearAllMocks()
  localStorage.clear()
  setActivePinia(createPinia())
  useUserStore().setToken('old-token')
})
afterEach(() => {
  stop?.()
  streams.splice(0).forEach(stream => { try { stream.close() } catch {} })
  vi.unstubAllGlobals()
})

it('renews a rejected token and reconnects through the real SSE client', async () => {
  const fetch = vi.fn().mockResolvedValueOnce(new Response('', { status: 401 }))
    .mockImplementation(async () => response())
  vi.stubGlobal('fetch', fetch)
  vi.mocked(renewSession).mockImplementation(async () => { useUserStore().renewToken('new-token') })
  const ready = vi.fn()
  stop = subscribeNotifications({ ready, update: vi.fn(), connecting: vi.fn(), disconnected: vi.fn() })
  await vi.waitFor(() => expect(ready).toHaveBeenCalledOnce(), { timeout: 3000 })
  expect(renewSession).toHaveBeenCalledWith('', 'old-token')
  expect(fetch.mock.calls.map(call => call[1].headers.get('Authorization'))).toEqual(['Bearer old-token', 'Bearer new-token'])
})

it('stops an obsolete account while its refresh is pending', async () => {
  let finish!: () => void
  vi.mocked(renewSession).mockReturnValue(new Promise(resolve => { finish = resolve }))
  const fetch = vi.fn().mockResolvedValue(new Response('', { status: 401 }))
  vi.stubGlobal('fetch', fetch)
  const ready = vi.fn()
  stop = subscribeNotifications({ ready, update: vi.fn(), connecting: vi.fn(), disconnected: vi.fn() })
  await vi.waitFor(() => expect(renewSession).toHaveBeenCalledOnce())
  useUserStore().setToken('another-account')
  finish()
  await new Promise(resolve => setTimeout(resolve, 20))
  expect(ready).not.toHaveBeenCalled()
  expect(fetch).toHaveBeenCalledTimes(1)
})

it('invalidates the session if renewed credentials are also rejected', async () => {
  vi.stubGlobal('fetch', vi.fn().mockImplementation(async () => new Response('', { status: 401 })))
  vi.mocked(renewSession).mockResolvedValue()
  stop = subscribeNotifications({ ready: vi.fn(), update: vi.fn(), connecting: vi.fn(), disconnected: vi.fn() })
  await vi.waitFor(() => expect(invalidateSession).toHaveBeenCalledOnce(), { timeout: 3000 })
})

it('parses notification events and reconnects with the latest token after EOF', async () => {
  const fetch = vi.fn().mockImplementation(async () => response())
  vi.stubGlobal('fetch', fetch)
  const update = vi.fn()
  const ready = vi.fn()
  stop = subscribeNotifications({ ready, update, connecting: vi.fn(), disconnected: vi.fn() })
  await vi.waitFor(() => expect(ready).toHaveBeenCalledOnce())
  streams[0]!.enqueue(new TextEncoder().encode('event: notification.updated\ndata: {"total":2}\n\n'))
  await vi.waitFor(() => expect(update).toHaveBeenCalledWith({ total: 2 }))
  useUserStore().renewToken('new-token')
  expect(fetch).toHaveBeenCalledTimes(1)
  streams.shift()!.close()
  await vi.waitFor(() => expect(ready).toHaveBeenCalledTimes(2), { timeout: 3000 })
  expect(fetch.mock.calls[1]![1].headers.get('Authorization')).toBe('Bearer new-token')
  expect(renewSession).not.toHaveBeenCalled()
})
it('reports a terminal error as disconnected instead of retrying', async () => {
  const fetch = vi.fn().mockResolvedValue(new Response('', { status: 403 }))
  vi.stubGlobal('fetch', fetch)
  const disconnected = vi.fn()
  const connecting = vi.fn()
  stop = subscribeNotifications({ ready: vi.fn(), update: vi.fn(), connecting, disconnected })
  await vi.waitFor(() => expect(disconnected).toHaveBeenCalledOnce())
  expect(connecting).not.toHaveBeenCalled()
  expect(fetch).toHaveBeenCalledTimes(1)
})
