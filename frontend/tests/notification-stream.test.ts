import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import { subscribeNotifications } from '../src/api/notification-stream'
import { invalidateSession, renewSession } from '../src/api/session'
import { useUserStore } from '../src/store/user'

const { clients } = vi.hoisted(() => ({ clients: [] as Array<{
  fetch: (url: string, init: RequestInit) => Promise<Response>
  events: Map<string, (event: { data: string }) => void>
  close: ReturnType<typeof vi.fn>
}> }))
vi.mock('eventsource', () => ({
  EventSource: class {
    events = new Map()
    close = vi.fn()
    constructor(_url: URL, options: { fetch: typeof clients[number]['fetch'] }) {
      clients.push({ fetch: options.fetch, events: this.events, close: this.close })
    }
    addEventListener(name: string, handler: (event: { data: string }) => void) { this.events.set(name, handler) }
  }
}))
vi.mock('../src/api/session', () => ({ invalidateSession: vi.fn(), renewSession: vi.fn(), sessionIdentity: () => localStorage.getItem('session') || '' }))
vi.mock('../src/api/user', () => ({ getMe: vi.fn(), getUserAvatar: vi.fn() }))
vi.mock('../src/api/points', () => ({ getPointBalance: vi.fn(), getPointTransactions: vi.fn(), checkIn: vi.fn() }))

beforeEach(() => {
  clients.length = 0
  localStorage.clear()
  setActivePinia(createPinia())
  useUserStore().setToken('old-token')
})
afterEach(() => vi.unstubAllGlobals())

it('renews a rejected bearer token and retries the stream using the new token', async () => {
  const fetch = vi.fn().mockResolvedValueOnce(new Response('', { status: 401 }))
    .mockResolvedValueOnce(new Response('', { status: 200 }))
  vi.stubGlobal('fetch', fetch)
  vi.mocked(renewSession).mockImplementation(async () => { useUserStore().renewToken('new-token') })
  const stop = subscribeNotifications({ snapshot: vi.fn(), update: vi.fn(), disconnected: vi.fn() })
  await clients[0]!.fetch('/stream', {})
  expect(renewSession).toHaveBeenCalledWith('', 'old-token')
  expect(fetch.mock.calls.map(call => call[1].headers.get('Authorization'))).toEqual(['Bearer old-token', 'Bearer new-token'])
  stop()
})

it('ignores events from a previous account and does not retry its pending refresh', async () => {
  let finish!: () => void
  vi.mocked(renewSession).mockReturnValue(new Promise(resolve => { finish = resolve }))
  const fetch = vi.fn().mockResolvedValue(new Response('', { status: 401 }))
  vi.stubGlobal('fetch', fetch)
  const snapshot = vi.fn()
  const stop = subscribeNotifications({ snapshot, update: vi.fn(), disconnected: vi.fn() })
  const pending = clients[0]!.fetch('/stream', {})
  await vi.waitFor(() => expect(renewSession).toHaveBeenCalled())
  useUserStore().setToken('another-user')
  finish()
  await expect(pending).rejects.toMatchObject({ name: 'AbortError' })
  clients[0]!.events.get('notification.snapshot')!({ data: '{}' })
  expect(snapshot).not.toHaveBeenCalled()
  expect(fetch).toHaveBeenCalledTimes(1)
  stop()
  expect(clients[0]!.close).toHaveBeenCalled()
})

it('ends the current session when a refreshed token is also rejected', async () => {
  vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response('', { status: 401 })))
  vi.mocked(renewSession).mockResolvedValue()
  const stop = subscribeNotifications({ snapshot: vi.fn(), update: vi.fn(), disconnected: vi.fn() })
  await clients[0]!.fetch('/stream', {})
  expect(invalidateSession).toHaveBeenCalledTimes(1)
  stop()
})
