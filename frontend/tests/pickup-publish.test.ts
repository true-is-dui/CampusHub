import type { VueWrapper } from '@vue/test-utils'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import ElementPlus from 'element-plus'
import { ArrowLeft, ArrowRight, Plus } from '@element-plus/icons-vue'
import PickupPublish from '../src/views/pickup/PickupPublish.vue'
import { createPickup } from '../src/api/pickup'

const { push } = vi.hoisted(() => ({ push: vi.fn() }))
vi.mock('vue-router', () => ({ useRouter: () => ({ push }) }))
vi.mock('../src/api/pickup', () => ({ createPickup: vi.fn() }))
vi.mock('../src/utils/message', () => ({ showErrorMessage: vi.fn(), showSuccessMessage: vi.fn() }))

describe('pickup publication', () => {
  let wrapper: VueWrapper
  beforeEach(() => {
    vi.spyOn(URL, 'createObjectURL').mockReturnValue('blob:credential')
    vi.spyOn(URL, 'revokeObjectURL').mockImplementation(() => {})
    wrapper = mount(PickupPublish, { global: { plugins: [ElementPlus], components: { ArrowLeft, ArrowRight, Plus } } })
  })
  afterEach(() => { wrapper.unmount() })

  async function fill(withCredential = true) {
    wrapper.findComponent({ name: 'ElSelect' }).vm.$emit('update:modelValue', 'XIANLIN')
    await wrapper.get('input[placeholder="请输入取件地点"]').setValue('校园驿站')
    await wrapper.get('input[placeholder="请输入送达地点"]').setValue('宿舍楼')
    await wrapper.get('textarea').setValue('书籍')
    if (withCredential) {
      const input = wrapper.get('input[type="file"]')
      Object.defineProperty(input.element, 'files', { value: [new File(['credential'], 'pickup.png', { type: 'image/png' })] })
      await input.trigger('change')
    }
    await flushPromises()
  }
  async function submit() {
    await wrapper.get('.publish-submit-button').trigger('click')
    await flushPromises()
  }

  it('shows missing basic fields and does not submit', async () => {
    await submit()
    expect(createPickup).not.toHaveBeenCalled()
    await vi.waitFor(() => expect(wrapper.text()).toContain('请输入取件地点'))
  })

  it('requires a credential image before publishing', async () => {
    await fill(false)
    await submit()
    expect(createPickup).not.toHaveBeenCalled()
    await vi.waitFor(() => expect(wrapper.text()).toContain('请上传取件凭证图片'))
  })

  it('sends the unpaid multipart contract and opens the created pickup', async () => {
    vi.mocked(createPickup).mockResolvedValue({ pickupId: '42', status: 'WAITING_ACCEPT' })
    await fill()
    await submit()
    expect(createPickup).toHaveBeenCalledOnce()
    const data = vi.mocked(createPickup).mock.calls[0]![0]
    expect(data).toMatchObject({ campus: 'XIANLIN', pickupLocation: '校园驿站',
      deliveryLocation: '宿舍楼', itemDescription: '书籍', rewardType: 'UNPAID' })
    expect(data.pickupCredential).toBeInstanceOf(File)
    expect((data.pickupCredential as File).name).toBe('pickup.png')
    expect(data).not.toHaveProperty('rewardAmount')
    expect(data.acceptDeadline).toMatch(/^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}$/)
    expect(new Date(data.acceptDeadline).getTime()).toBeGreaterThan(Date.now())
    expect(push).toHaveBeenCalledWith('/pickup/42')
  })

  it('includes integer points only for a paid pickup', async () => {
    vi.mocked(createPickup).mockResolvedValue({ pickupId: '43', status: 'WAITING_ACCEPT' })
    await fill()
    await wrapper.get('input[type="radio"][value="PAID"]').setValue(true)
    await submit()
    expect(vi.mocked(createPickup).mock.calls[0]![0].rewardType).toBe('PAID')
    expect(vi.mocked(createPickup).mock.calls[0]![0].rewardAmount).toBe(5)
  })

  it('keeps the form available for retry after a publication failure', async () => {
    vi.mocked(createPickup).mockRejectedValueOnce(new Error('Insufficient points')).mockResolvedValueOnce({ pickupId: '44', status: 'WAITING_ACCEPT' })
    await fill()
    await submit()
    expect(push).not.toHaveBeenCalled()
    expect(wrapper.get('textarea').element.value).toBe('书籍')
    expect(wrapper.get('.publish-submit-button').classes()).not.toContain('is-loading')
    await submit()
    expect(push).toHaveBeenCalledWith('/pickup/44')
  })

  it('submits only once when clicked twice during asynchronous validation', async () => {
    vi.mocked(createPickup).mockResolvedValue({ pickupId: '45', status: 'WAITING_ACCEPT' })
    await fill()
    const button = wrapper.get('.publish-submit-button')
    await Promise.all([button.trigger('click'), button.trigger('click')])
    await flushPromises()
    expect(createPickup).toHaveBeenCalledOnce()
  })
})
