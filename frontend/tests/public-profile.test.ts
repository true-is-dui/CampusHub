import type { Schema } from '../src/api/types'
import { user, page, deferred } from './fixtures'

import type { VueWrapper } from '@vue/test-utils'
import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import ElementPlus from 'element-plus'
import Profile from '../src/views/user/components/UserPublicProfilePanel.vue'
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

it('keeps the selected public profile and evaluations when an earlier user finishes later', async () => {
  const profile = deferred<Schema<'UserPublicProfile'>>()
  const evaluations = deferred<ReturnType<typeof page<Schema<'EvaluationHistorySummary'>>>>()
  vi.mocked(getUserProfile).mockReturnValueOnce(profile.promise).mockResolvedValueOnce({
    nickname: 'Current user', verified: true, college: null, contact: null, ratingSummary: null
  })
  vi.mocked(getUserEvaluations).mockReturnValueOnce(evaluations.promise).mockResolvedValueOnce(page([]))
  wrapper = mount(Profile, { props: { userId: '7' }, global: { plugins: [ElementPlus] } })
  await wrapper.setProps({ userId: '8' })
  await flushPromises()
  profile.resolve({ nickname: 'Old user', verified: false, college: null, contact: null, ratingSummary: null })
  evaluations.resolve(page([{ evaluationId: '1', ratingLevel: 'GOOD', revieweeRoleInBusiness: 'PUBLISHER',
    contentPreview: 'Old evaluation', createdAt: '2026-12-01T12:00:00' }]))
  await flushPromises()
  expect(wrapper.text()).toContain('Current user')
  expect(wrapper.text()).not.toContain('Old user')
  expect(wrapper.text()).not.toContain('Old evaluation')
})
