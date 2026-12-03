import { user } from './fixtures'
import type { Result } from '../src/api/types'
import type { VueWrapper } from '@vue/test-utils'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import ElementPlus from 'element-plus'
import AuthDialog from '../src/views/auth/AuthDialog.vue'
import { login, register } from '../src/api/auth'
import { getMe } from '../src/api/user'
import { useUserStore } from '../src/store/user'

const { push } = vi.hoisted(() => ({ push: vi.fn() }))
vi.mock('../src/api/points', () => ({
  getPointBalance: vi.fn(), getPointTransactions: vi.fn(), checkIn: vi.fn()
}))
vi.mock('vue-router', () => ({ useRouter: () => ({ push }) }))
vi.mock('../src/api/auth', () => ({ login: vi.fn(), register: vi.fn() }))
vi.mock('../src/api/user', () => ({ getMe: vi.fn(), getUserAvatar: vi.fn() }))

describe('authentication dialog', () => {
  let wrapper: VueWrapper
  beforeEach(() => {
    localStorage.clear()
    setActivePinia(createPinia())
  })
  afterEach(() => {
    wrapper?.unmount()
    document.body.innerHTML = ''
  })
  async function open(mode: 'login' | 'register' = 'login') {
    wrapper = mount(AuthDialog, {
      attachTo: document.body,
      props: { modelValue: true, initialMode: mode, redirectTo: '/publish' },
      global: { plugins: [ElementPlus], stubs: { teleport: true } }
    })
    await flushPromises()
  }
  async function fill(values: string[]) {
    const inputs = wrapper.findAll('input')
    for (let i = 0; i < values.length; i++) await inputs[i]!.setValue(values[i]!)
  }
  async function submit() {
    await wrapper.get('.submit-button').trigger('click')
    await flushPromises()
  }

  it('shows required field errors without sending an empty login', async () => {
    await open()
    await submit()
    expect(login).not.toHaveBeenCalled()
    await vi.waitFor(() => {
      expect(wrapper.text()).toContain('请输入用户名')
      expect(wrapper.text()).toContain('请输入密码')
    })
  })

  it('stores a successful login and returns to the intended page', async () => {
    vi.mocked(login).mockImplementation(async () => { useUserStore().setToken('session'); return { token: 'session', expiresIn: 900 } })
    vi.mocked(getMe).mockResolvedValue(user({ userId: '1', role: 'USER' }))
    await open()
    await fill(['student1', 'Password123'])
    await submit()
    expect(login).toHaveBeenCalledOnce()
    expect(useUserStore().token).toBe('session')
    expect(push).toHaveBeenCalledWith('/publish')
    expect(wrapper.emitted('success')).toHaveLength(1)
  })

  it('keeps the dialog open and allows retry after a rejected login', async () => {
    vi.mocked(login).mockRejectedValueOnce(new Error('Invalid credentials'))
    await open()
    await fill(['student1', 'Password123'])
    await submit()
    expect(wrapper.emitted('success')).toBeUndefined()
    expect(push).not.toHaveBeenCalled()
    expect(wrapper.get('.submit-button').classes()).not.toContain('is-loading')
    vi.mocked(login).mockImplementationOnce(async () => { useUserStore().setToken('retry'); return { token: 'retry', expiresIn: 900 } })
    vi.mocked(getMe).mockResolvedValue(user({ userId: '1' }))
    await submit()
    expect(wrapper.emitted('success')).toHaveLength(1)
  })

  it('blocks duplicate login submissions while the request is pending', async () => {
    let resolve!: (value: Result<'login'>) => void
    vi.mocked(login).mockReturnValue(new Promise(done => { resolve = done }))
    vi.mocked(getMe).mockResolvedValue(user({ userId: '1' }))
    await open()
    await fill(['student1', 'Password123'])
    await submit()
    await wrapper.findAll('input')[1]!.trigger('keyup', { key: 'Enter' })
    await flushPromises()
    expect(login).toHaveBeenCalledOnce()
    useUserStore().setToken('session')
    resolve({ token: 'session', expiresIn: 900 })
    await flushPromises()
  })

  it('rejects mismatching confirmation and sends only registration contract fields', async () => {
    vi.mocked(register).mockResolvedValue(null)
    await open('register')
    await fill(['student1', 'Password123', 'Password456'])
    await submit()
    expect(register).not.toHaveBeenCalled()
    await vi.waitFor(() => expect(wrapper.text()).toContain('两次输入的密码不一致'))
    await fill(['student1', 'Password123', 'Password123'])
    await submit()
    expect(register).toHaveBeenCalledWith({ username: 'student1', password: 'Password123' })
    expect(wrapper.findAll('input')).toHaveLength(2)
    expect(localStorage.getItem('token')).toBeNull()
    expect(push).not.toHaveBeenCalled()
  })
})
