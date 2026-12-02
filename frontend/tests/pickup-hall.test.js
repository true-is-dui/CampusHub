import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import ElementPlus from 'element-plus'
import Hall from '../src/views/pickup/PickupHall.vue'
import { getPickupList } from '../src/api/pickup'

vi.mock('vue-router', () => ({ useRouter: () => ({ push: vi.fn() }) }))
vi.mock('../src/api/pickup', () => ({ getPickupList: vi.fn() }))
const deferred = () => {
  let resolve, reject
  const promise = new Promise((yes, no) => { resolve = yes; reject = no })
  return { promise, resolve, reject }
}
const pickup = (id, location) => ({ pickupId: id, pickupLocation: location, campus: 'GULOU', publisher: {} })
const fullPage = Array.from({ length: 20 }, (_, i) => pickup(i + 1, 'first page'))
let wrapper, intersect
beforeEach(() => {
  vi.resetAllMocks()
  vi.spyOn(HTMLElement.prototype, 'getBoundingClientRect').mockReturnValue({ top: 10000 })
  vi.stubGlobal('IntersectionObserver', class {
    constructor(callback) { intersect = () => callback([{ isIntersecting: true }]) }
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
async function search(campus) {
  wrapper.findComponent({ name: 'ElSelect' }).vm.$emit('update:modelValue', campus)
  await wrapper.get('button').trigger('click')
}

it('applies a new search during loading and ignores the older response', async () => {
  const old = deferred()
  getPickupList.mockReturnValueOnce(old.promise).mockResolvedValueOnce({ list: [pickup(100, 'new result')] })
  openHall()
  await search('XIANLIN')
  await flushPromises()
  expect(getPickupList).toHaveBeenLastCalledWith({ page: 1, pageSize: 20, campus: 'XIANLIN' })
  expect(wrapper.text()).toContain('new result')
  old.resolve({ list: [pickup(1, 'old result')] })
  await flushPromises()
  expect(wrapper.text()).toContain('new result')
  expect(wrapper.text()).not.toContain('old result')
})

it('does not append an old page into a newly filtered result', async () => {
  const oldPage = deferred(), searchResult = deferred()
  getPickupList.mockResolvedValueOnce({ list: fullPage }).mockReturnValueOnce(oldPage.promise)
    .mockReturnValueOnce(searchResult.promise)
  openHall()
  await flushPromises()
  intersect()
  await flushPromises()
  expect(getPickupList).toHaveBeenLastCalledWith({ page: 2, pageSize: 20 })
  await search('XIANLIN')
  oldPage.resolve({ list: [pickup(21, 'old page')] })
  await flushPromises()
  intersect()
  expect(getPickupList).toHaveBeenCalledTimes(3)
  searchResult.resolve({ list: [pickup(100, 'filtered result')] })
  await flushPromises()
  expect(wrapper.text()).toContain('filtered result')
  expect(wrapper.text()).not.toContain('old page')
  expect(wrapper.text()).not.toContain('first page')
})

it('retries the failed page without skipping it and prevents overlapping pagination', async () => {
  const pending = deferred()
  getPickupList.mockResolvedValueOnce({ list: fullPage }).mockReturnValueOnce(pending.promise)
    .mockResolvedValueOnce({ list: [pickup(21, 'second page')] })
  openHall()
  await flushPromises()
  intersect()
  intersect()
  expect(getPickupList).toHaveBeenCalledTimes(2)
  pending.reject(new Error('Network failure'))
  await flushPromises()
  intersect()
  await flushPromises()
  expect(getPickupList.mock.calls.map(([params]) => params.page)).toEqual([1, 2, 2])
  expect(wrapper.findAll('.pickup-card')).toHaveLength(21)
  expect(wrapper.text()).toContain('second page')
})
