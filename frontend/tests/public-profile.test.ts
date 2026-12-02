import { user, page } from './fixtures'

import type { VueWrapper } from '@vue/test-utils'
import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import ElementPlus from 'element-plus'
import Profile from '../src/views/user/UserPublicProfilePanel.vue'
import { getUserAvatar, getUserEvaluations, getUserProfile } from '../src/api/user'

vi.mock('../src/api/user', () => ({
  getUserAvatar: vi.fn(), getUserEvaluations: vi.fn(), getUserProfile: vi.fn()
}))
let wrapper: VueWrapper
beforeEach(() => {
  vi.mocked(getUserAvatar).mockRejectedValue(new Error('No avatar'))
  vi.mocked(getUserEvaluations).mockResolvedValue(page([]))
})
afterEach(() => wrapper?.unmount())

it.each([[true, '已认证'], [false, '未认证']])('shows public verification result %s', async (verified, label) => {
  vi.mocked(getUserProfile).mockResolvedValue({ nickname: 'Alice', verified, college: null, contact: null, ratingSummary: null })
  wrapper = mount(Profile, { props: user({ userId: '7' }), global: { plugins: [ElementPlus] } })
  await flushPromises()

  expect(getUserProfile).toHaveBeenCalledWith('7', true)
  expect(wrapper.get('.auth-status-pill').text()).toBe(label)
  expect(wrapper.get('.auth-status-pill').classes()).toContain(
    verified ? 'auth-status-pill--approved' : 'auth-status-pill--unverified')
})
