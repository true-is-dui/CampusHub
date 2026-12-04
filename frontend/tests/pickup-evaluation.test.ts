import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import ElementPlus from 'element-plus'
import PickupEvaluationForm from '../src/views/pickup/components/PickupEvaluationForm.vue'
import { submitEvaluation } from '../src/api/pickup'
import { deferred } from './fixtures'

vi.mock('../src/api/pickup', () => ({ submitEvaluation: vi.fn() }))
let wrapper: VueWrapper
beforeEach(() => {
  vi.resetAllMocks()
  wrapper = mount(PickupEvaluationForm, {
    props: { pickupId: '42', inline: true },
    global: { plugins: [ElementPlus] }
  })
})
afterEach(() => wrapper.unmount())

it('requires meaningful content for a negative rating', async () => {
  await wrapper.get('input[value="BAD"]').setValue(true)
  await wrapper.get('textarea').setValue('   ')
  await wrapper.get('button').trigger('click')
  expect(submitEvaluation).not.toHaveBeenCalled()
  const content = '  未送达约定地点\n    联系后仍未送达。'
  await wrapper.get('textarea').setValue(content)
  await wrapper.get('button').trigger('click')
  await flushPromises()
  expect(submitEvaluation).toHaveBeenCalledWith('42', expect.objectContaining({ ratingLevel: 'BAD', content }))
  expect(wrapper.emitted('submitted')).toHaveLength(1)
})

it('does not submit twice while the first submission is pending', async () => {
  const request = deferred<Awaited<ReturnType<typeof submitEvaluation>>>()
  vi.mocked(submitEvaluation).mockReturnValue(request.promise)
  await wrapper.get('button').trigger('click')
  await wrapper.get('button').trigger('click')
  expect(submitEvaluation).toHaveBeenCalledOnce()
  expect(wrapper.emitted('submitted')).toBeUndefined()
})

it('preserves the entered review for retry after a failure', async () => {
  vi.mocked(submitEvaluation).mockRejectedValueOnce(new Error('network'))
  await wrapper.get('textarea').setValue('送达及时')
  await wrapper.get('button').trigger('click')
  await flushPromises()
  expect(wrapper.get('textarea').element.value).toBe('送达及时')
  expect(wrapper.emitted('submitted')).toBeUndefined()
  await wrapper.get('button').trigger('click')
  await flushPromises()
  expect(submitEvaluation).toHaveBeenCalledTimes(2)
  expect(wrapper.emitted('submitted')).toHaveLength(1)
})
