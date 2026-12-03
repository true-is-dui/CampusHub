import type { Schema } from '../api/types'
import { ApiError } from '../api/error'
import { defineStore } from 'pinia'
import { ref, computed } from 'vue'
import { getMe, getUserAvatar } from '../api/user'
import { getPointBalance, getPointTransactions, checkIn as submitCheckIn } from '../api/points'

export const useUserStore = defineStore('user', () => {
  const token = ref('')
  const userInfo = ref<Schema<'UserMeResponse'> | null>(null)
  const avatarUrl = ref('')  // 全局头像 Object URL
  const checkedIn = ref(false)
  const checkInReward = ref<number | null>(null)
  const checkInStatusLoaded = ref(false)
  const checkInLoading = ref(false)
  let pointRequest = 0
  const sessionVersion = ref(0)
  let avatarRequest = 0

  const isLoggedIn = computed(() => !!token.value)
  const isAdmin = computed(() => userInfo.value?.role === 'ADMIN')
  const isApproved = computed(() => userInfo.value?.authStatus === 'APPROVED')

  function setToken(t: string) {
    sessionVersion.value++
    pointRequest++
    checkedIn.value = false
    checkInReward.value = null
    checkInStatusLoaded.value = false
    checkInLoading.value = false
    userInfo.value = null
    updateAvatarUrl('')
    token.value = t
  }

  function renewToken(value: string) {
    token.value = value
  }

  function clearToken() {
    sessionVersion.value++
    pointRequest++
    checkedIn.value = false
    checkInReward.value = null
    checkInStatusLoaded.value = false
    checkInLoading.value = false
    token.value = ''
    userInfo.value = null
    updateAvatarUrl('')
  }

  async function fetchUserInfo() {
    const session = sessionVersion.value
    try {
      const res = await getMe()
      if (session !== sessionVersion.value) return null
      userInfo.value = res
      return res
    } catch {
      // Authentication failures are handled by the request layer.
      return null
    }
  }

  async function fetchPointStatus() {
    if (!isLoggedIn.value || checkInLoading.value) return null
    const session = sessionVersion.value
    const request = ++pointRequest
    checkInStatusLoaded.value = false
    try {
      const [balance, transactions] = await Promise.all([
        getPointBalance(),
        getPointTransactions({ type: 'EARN_CHECK_IN', page: 1, pageSize: 1 })
      ])
      if (session !== sessionVersion.value || request !== pointRequest) return null
      const latestCheckIn = transactions?.list?.[0]
      checkInReward.value = latestCheckIn?.amount ?? null
      if (userInfo.value) userInfo.value.pointBalance = balance.pointBalance
      checkedIn.value = latestCheckIn
        ? new Date(latestCheckIn.createdAt).toDateString() === new Date().toDateString()
        : false
      return { pointBalance: balance.pointBalance, latestCheckIn }
    } catch (error) {
      if (session !== sessionVersion.value || request !== pointRequest) return null
      throw error
    } finally {
      if (session === sessionVersion.value && request === pointRequest) checkInStatusLoaded.value = true
    }
  }

  async function checkIn() {
    if (!isLoggedIn.value || checkInLoading.value || checkedIn.value) return null
    const session = sessionVersion.value
    pointRequest++
    checkInLoading.value = true
    try {
      const result = await submitCheckIn()
      if (session !== sessionVersion.value) return null
      if (userInfo.value) userInfo.value.pointBalance = result.pointBalance
      checkedIn.value = true
      checkInReward.value = result.earnedPoints
      checkInStatusLoaded.value = true
      return result
    } catch (error) {
      if (session !== sessionVersion.value) return null
      if (error instanceof ApiError && error.code === 'ALREADY_CHECKED_IN_TODAY') {
        checkedIn.value = true
        checkInStatusLoaded.value = true
      }
      throw error
    } finally {
      if (session === sessionVersion.value) checkInLoading.value = false
    }
  }

  // 从后端加载头像（返回 Blob，生成 Object URL）
  async function loadAvatar() {
    const request = ++avatarRequest
    const session = sessionVersion.value
    if (!userInfo.value?.userId) {
      updateAvatarUrl('')
      return
    }
    try {
      const blob = await getUserAvatar(userInfo.value.userId)
      if (session !== sessionVersion.value || request !== avatarRequest) return
      updateAvatarUrl(URL.createObjectURL(blob))
    } catch {
      if (session === sessionVersion.value && request === avatarRequest) updateAvatarUrl('')
    }
  }

  // 直接设置头像（用于上传后立即更新，避免再次请求后端）
  function updateAvatarUrl(url: string) {
    avatarRequest++
    if (avatarUrl.value) {
      URL.revokeObjectURL(avatarUrl.value)
    }
    avatarUrl.value = url
  }

  return {
    token,
    sessionVersion,
    userInfo,
    avatarUrl,
    checkedIn,
    checkInReward,
    checkInStatusLoaded,
    checkInLoading,
    fetchPointStatus,
    checkIn,
    setToken,
    renewToken,
    clearToken,
    fetchUserInfo,
    loadAvatar,
    updateAvatarUrl,
    isLoggedIn,
    isAdmin,
    isApproved
  }
})
