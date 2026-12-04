import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import { mount, flushPromises, type VueWrapper } from '@vue/test-utils'
import ElementPlus from 'element-plus'
import { createPinia, setActivePinia } from 'pinia'
import ProfileEditor from '../src/views/user/components/ProfileEditor.vue'
import VerificationDialog from '../src/views/user/components/VerificationDialog.vue'
import { useUserStore } from '../src/store/user'
import { updateProfile, getMe } from '../src/api/user'
import { user } from './fixtures'

vi.mock('../src/api/user', () => ({
  updateProfile: vi.fn(), getMe: vi.fn(), submitVerification: vi.fn()
}))
let wrapper: VueWrapper
beforeEach(() => {
  vi.resetAllMocks()
  setActivePinia(createPinia())
  const store = useUserStore()
  store.setToken('token')
  store.userInfo = user({ nickname: 'Alice', college: 'Engineering', contact: null })
  vi.mocked(getMe).mockResolvedValue(store.userInfo)
})
afterEach(() => { wrapper?.unmount(); document.body.innerHTML = '' })

async function openEditor() {
  wrapper = mount(ProfileEditor, {
    props: { modelValue: false },
    attachTo: document.body,
    global: { plugins: [ElementPlus] }
  })
  await wrapper.setProps({ modelValue: true })
  await flushPromises()
}
async function save() {
  const button = wrapper.findAll('button').find(button => button.text() === '保存')!
  await button.trigger('click')
  await flushPromises()
}

it('submits only edited fields, including an explicitly cleared optional field', async () => {
  await openEditor()
  const inputs = wrapper.findAll('input')
  expect(inputs.map(input => input.element.value)).toEqual(['Alice', 'Engineering', ''])
  await inputs[1]!.setValue('')
  await save()
  expect(updateProfile).toHaveBeenCalledWith({ college: '' }, { silentError: true })
  expect(wrapper.emitted('update:modelValue')?.at(-1)).toEqual([false])
})

it('trims nickname edges and accepts twenty Unicode characters', async () => {
  await openEditor()
  const nickname = '𠮷'.repeat(18) + ' 安'
  await wrapper.find('input').setValue('  ' + nickname + '  ')
  expect(wrapper.get('.el-input__suffix').text()).toBe('20 / 20')
  await save()
  expect(updateProfile).toHaveBeenCalledWith({ nickname }, { silentError: true })
})

it('closes an unchanged editor without submitting and reloads current values on reopening', async () => {
  await openEditor()
  await save()
  expect(updateProfile).not.toHaveBeenCalled()
  await wrapper.setProps({ modelValue: false })
  useUserStore().userInfo!.nickname = 'Bob'
  await wrapper.setProps({ modelValue: true })
  await flushPromises()
  expect(wrapper.find('input').element.value).toBe('Bob')
})

it('keeps an emptied nickname in the editor without submitting', async () => {
  await openEditor()
  await wrapper.find('input').setValue('')
  await save()
  expect(updateProfile).not.toHaveBeenCalled()
  expect(wrapper.emitted('update:modelValue')).toBeUndefined()
})

it('resets verification form fields when a new application is opened', async () => {
  useUserStore().userInfo!.authStatus = 'UNVERIFIED'
  wrapper = mount(VerificationDialog, {
    props: { modelValue: false }, attachTo: document.body,
    global: { plugins: [ElementPlus], config: { warnHandler: () => {} } }
  })
  await wrapper.setProps({ modelValue: true })
  await flushPromises()
  const inputs = wrapper.findAll('input').filter(input => input.element.type !== 'file')
  await inputs[0]!.setValue('𠮷 田')
  expect(wrapper.get('.el-input__suffix').text()).toBe('3 / 20')
  await inputs[1]!.setValue('123456')
  await wrapper.setProps({ modelValue: false })
  await wrapper.setProps({ modelValue: true })
  await flushPromises()
  expect(wrapper.findAll('input').filter(input => input.element.type !== 'file').map(input => input.element.value)).toEqual(['', ''])
})
