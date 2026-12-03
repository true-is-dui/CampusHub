import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import { mount, type VueWrapper } from '@vue/test-utils'
import ElementPlus from 'element-plus'
import { ArrowLeft, ArrowRight } from '@element-plus/icons-vue'
import PickupDeadlinePicker from '../src/views/pickup/components/PickupDeadlinePicker.vue'

let wrapper: VueWrapper
beforeEach(() => {
  vi.useFakeTimers()
  vi.setSystemTime(new Date(2026, 11, 4, 12, 30))
  wrapper = mount(PickupDeadlinePicker, {
    props: { modelValue: '' },
    global: { plugins: [ElementPlus], components: { ArrowLeft, ArrowRight } }
  })
})
afterEach(() => { wrapper.unmount(); vi.useRealTimers() })

it('derives a local deadline from calendar and time without losing seconds', async () => {
  expect(wrapper.emitted('update:modelValue')?.at(-1)).toEqual(['2026-12-04T13:30:00'])
  const fields = wrapper.findAllComponents({ name: 'ElInputNumber' })
  fields[2]!.vm.$emit('update:modelValue', 45)
  await wrapper.vm.$nextTick()
  expect(wrapper.emitted('update:modelValue')?.at(-1)).toEqual(['2026-12-04T13:30:45'])
  wrapper.findComponent({ name: 'ElCalendar' }).vm.$emit('update:modelValue', new Date(2026, 11, 5))
  await wrapper.vm.$nextTick()
  expect(wrapper.emitted('update:modelValue')?.at(-1)).toEqual(['2026-12-05T13:30:45'])
})

it('clears a deadline when the hour is missing or earlier than the current time', async () => {
  const hour = wrapper.findAllComponents({ name: 'ElInputNumber' })[0]!
  hour.vm.$emit('update:modelValue', undefined)
  await wrapper.vm.$nextTick()
  expect(wrapper.emitted('update:modelValue')?.at(-1)).toEqual([''])
  hour.vm.$emit('update:modelValue', 11)
  await wrapper.vm.$nextTick()
  expect(wrapper.emitted('update:modelValue')?.at(-1)).toEqual([''])
})
