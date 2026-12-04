import { page, deferred } from './fixtures'
import type { Schema, Result } from '../src/api/types'
import type { VueWrapper } from '@vue/test-utils'
import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import ElementPlus from 'element-plus'
import Hall from '../src/views/pickup/PickupHall.vue'
import { getPickupList } from '../src/api/pickup'

vi.mock('vue-router', () => ({ useRouter: () => ({ push: vi.fn() }) }))
vi.mock('../src/api/pickup', () => ({ getPickupList: vi.fn() }))

const pickup = (id: number, location: string): Schema<'PickupRequestSummary'> => ({
  pickupId: String(id), pickupLocation: location, campus: 'GULOU',
  publisher: { userId: '1', nickname: '同学', ratingSummary: null },
  acceptDeadline: '2099-01-01T12:00:00', createdAt: '2026-12-01T12:00:00',
  cancelReason: null, deliveryLocation: '宿舍', itemDescriptionPreview: '书籍',
  rewardAmount: 0, status: 'WAITING_ACCEPT'
})
const fullPage = Array.from({ length: 20 }, (_, i) => pickup(i + 1, 'first page'))
let wrapper: VueWrapper, intersect: () => void
beforeEach(() => {
  vi.resetAllMocks()
  vi.spyOn(HTMLElement.prototype, 'getBoundingClientRect').mockReturnValue(new DOMRect(0, 10000, 10, 10))
  vi.stubGlobal('IntersectionObserver', class {
    constructor(callback: (entries: { isIntersecting: boolean }[]) => void) { intersect = () => callback([{ isIntersecting: true }]) }
    observe() {}
    disconnect() {}
  })
})
afterEach(() => { wrapper?.unmount(); vi.unstubAllGlobals() })
function openHall() {
  wrapper = mount(Hall, { global: {
    plugins: [ElementPlus],
    stubs: { Location: true, Clock: true, User: true, Promotion: true, CaretTop: true }
  } })
}
async function search(campus: string) {
  wrapper.findComponent({ name: 'ElSelect' }).vm.$emit('update:modelValue', campus)
  await wrapper.get('button').trigger('click')
}

it('applies a new search during loading and ignores the older response', async () => {
  const old = deferred<Result<'hall'>>()
  vi.mocked(getPickupList).mockReturnValueOnce(old.promise).mockResolvedValueOnce(page([pickup(100, 'new result')]))
  openHall()
  await search('XIANLIN')
  await flushPromises()
  expect(getPickupList).toHaveBeenLastCalledWith({ page: 1, pageSize: 20, campus: 'XIANLIN' })
  expect(wrapper.text()).toContain('new result')
  old.resolve(page([pickup(1, 'old result')]))
  await flushPromises()
  expect(wrapper.text()).toContain('new result')
  expect(wrapper.text()).not.toContain('old result')
})

it('does not append an old page into a newly filtered result', async () => {
  const oldPage = deferred<Result<'hall'>>(), searchResult = deferred<Result<'hall'>>()
  vi.mocked(getPickupList).mockResolvedValueOnce(page(fullPage)).mockReturnValueOnce(oldPage.promise)
    .mockReturnValueOnce(searchResult.promise)
  openHall()
  await flushPromises()
  intersect()
  await flushPromises()
  expect(getPickupList).toHaveBeenLastCalledWith({ page: 2, pageSize: 20 })
  await search('XIANLIN')
  oldPage.resolve(page([pickup(21, 'old page')]))
  await flushPromises()
  intersect()
  expect(getPickupList).toHaveBeenCalledTimes(3)
  searchResult.resolve(page([pickup(100, 'filtered result')]))
  await flushPromises()
  expect(wrapper.text()).toContain('filtered result')
  expect(wrapper.text()).not.toContain('old page')
  expect(wrapper.text()).not.toContain('first page')
})

it('retries the failed page without skipping it and prevents overlapping pagination', async () => {
  const pending = deferred<Result<'hall'>>()
  vi.mocked(getPickupList).mockResolvedValueOnce(page(fullPage)).mockReturnValueOnce(pending.promise)
    .mockResolvedValueOnce(page([pickup(21, 'second page')]))
  openHall()
  await flushPromises()
  intersect()
  intersect()
  expect(getPickupList).toHaveBeenCalledTimes(2)
  pending.reject(new Error('Network failure'))
  await flushPromises()
  intersect()
  await flushPromises()
  expect(vi.mocked(getPickupList).mock.calls.map(([params]) => params.page)).toEqual([1, 2, 2])
  expect(wrapper.findAll('.pickup-card')).toHaveLength(21)
  expect(wrapper.text()).toContain('second page')
})

it('sends false when filtering for unpaid pickups', async () => {
  vi.mocked(getPickupList).mockResolvedValue(page([]))
  openHall()
  await flushPromises()
  wrapper.findAllComponents({ name: 'ElSelect' })[1]!.vm.$emit('update:modelValue', false)
  await wrapper.get('button').trigger('click')
  expect(getPickupList).toHaveBeenLastCalledWith({ page: 1, pageSize: 20, hasReward: false })
})
