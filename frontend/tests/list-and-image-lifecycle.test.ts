import { afterEach, expect, it, vi } from 'vitest'
import { effectScope, nextTick } from 'vue'
import { usePagedList } from '../src/composables/usePagedList'
import { useObjectUrl } from '../src/composables/useObjectUrl'
import { deferred, page } from './fixtures'

const scopes: ReturnType<typeof effectScope>[] = []
function setup<T>(create: () => T) {
  const scope = effectScope()
  scopes.push(scope)
  return { state: scope.run(create)!, stop: () => scope.stop() }
}
afterEach(() => { scopes.splice(0).forEach(scope => scope.stop()); vi.restoreAllMocks() })

it('keeps the latest filtered list when an earlier request finishes last', async () => {
  const old = deferred<ReturnType<typeof page<string>>>()
  const fetch = vi.fn().mockReturnValueOnce(old.promise).mockResolvedValueOnce(page(['current']))
  const { state } = setup(() => usePagedList<string>(fetch))
  const pending = state.loadList()
  await state.loadList()
  old.resolve(page(['old']))
  await pending
  expect(state.list.value).toEqual(['current'])
  expect(state.pagination.total).toBe(1)
  expect(state.loading.value).toBe(false)
})

it('resets pagination on a page-size change and sends one request for the new page', async () => {
  const fetch = vi.fn().mockResolvedValue(page([]))
  const { state } = setup(() => usePagedList(fetch, { page: 3 }))
  state.pagination.pageSize = 50
  await nextTick()
  expect(fetch).toHaveBeenCalledExactlyOnceWith({ page: 1, pageSize: 50 })
  state.pagination.page = 2
  await nextTick()
  expect(fetch).toHaveBeenLastCalledWith({ page: 2, pageSize: 50 })
  state.resetPage()
  await nextTick()
  expect(fetch).toHaveBeenLastCalledWith({ page: 1, pageSize: 50 })
})

it('does not publish an obsolete list after the owning page is disposed', async () => {
  const result = deferred<ReturnType<typeof page<string>>>()
  const { state, stop } = setup(() => usePagedList(() => result.promise))
  const pending = state.loadList()
  stop()
  result.resolve(page(['private data']))
  await pending
  expect(state.list.value).toEqual([])
})

it('allows a failed list request to be retried', async () => {
  const fetch = vi.fn().mockRejectedValueOnce(new Error('offline')).mockResolvedValueOnce(page(['retry']))
  const { state } = setup(() => usePagedList<string>(fetch))
  await state.loadList()
  expect(state.loading.value).toBe(false)
  await state.loadList()
  expect(state.list.value).toEqual(['retry'])
})

it('does not create an object URL for a closed image preview or an older selection', async () => {
  const create = vi.spyOn(URL, 'createObjectURL').mockReturnValue('blob:current')
  vi.spyOn(URL, 'revokeObjectURL').mockImplementation(() => {})
  const old = deferred<Blob>()
  const { state } = setup(useObjectUrl)
  const pending = state.load(() => old.promise)
  await state.load(async () => new Blob(['current']))
  old.resolve(new Blob(['old']))
  await pending
  expect(create).toHaveBeenCalledTimes(1)
  expect(state.url.value).toBe('blob:current')
  const closed = deferred<Blob>()
  const closedRequest = state.load(() => closed.promise)
  state.clear()
  closed.resolve(new Blob(['closed']))
  await closedRequest
  expect(create).toHaveBeenCalledTimes(1)
  expect(state.url.value).toBe('')
})

it('releases object URLs when replaced and when the owner is disposed', async () => {
  vi.spyOn(URL, 'createObjectURL').mockReturnValueOnce('blob:first').mockReturnValueOnce('blob:second')
  const revoke = vi.spyOn(URL, 'revokeObjectURL').mockImplementation(() => {})
  const { state, stop } = setup(useObjectUrl)
  await state.load(async () => new Blob())
  await state.load(async () => new Blob())
  expect(revoke).toHaveBeenCalledWith('blob:first')
  stop()
  expect(revoke).toHaveBeenCalledWith('blob:second')
  const fetchAfterDisposal = vi.fn(async () => new Blob())
  await state.load(fetchAfterDisposal)
  expect(fetchAfterDisposal).not.toHaveBeenCalled()
})
