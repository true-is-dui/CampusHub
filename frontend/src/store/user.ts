import type { Schema } from '../api/types'
import { ApiError } from '../api/error'
import { defineStore } from 'pinia'
import { ref, computed } from 'vue'
import { getMe, getUserAvatar } from '../api/user'
import { getPointBalance, getPointTransactions, checkIn as submitCheckIn } from '../api/points'

export const useUserStore = defineStore('user', () => {
  const token = ref(localStorage.getItem('token') || '')
  const userInfo = ref<Schema<'UserMeResponse'> | null>(null)
  const avatarUrl = ref('')  // 全局头像 Object URL
  const checkedIn = ref(false)
  const checkInReward = ref<number | null>(null)
  const checkInStatusLoaded = ref(false)
  const checkInLoading = ref(false)
  let pointRequest = 0
  let sessionVersion = 0
  let avatarRequest = 0

  const isLoggedIn = computed(() => !!token.value)
  const isAdmin = computed(() => userInfo.value?.role === 'ADMIN')
  const isApproved = computed(() => userInfo.value?.authStatus === 'APPROVED')

  function setToken(t: string) {
    sessionVersion++
    pointRequest++
    checkedIn.value = false
    checkInReward.value = null
    checkInStatusLoaded.value = false
    checkInLoading.value = false
    userInfo.value = null
    updateAvatarUrl('')
    token.value = t
    localStorage.setItem('token', t)
  }

  function clearToken() {
    sessionVersion++
    pointRequest++
    checkedIn.value = false
    checkInReward.value = null
    checkInStatusLoaded.value = false
    checkInLoading.value = false
    token.value = ''
    userInfo.value = null
    updateAvatarUrl('')
    localStorage.removeItem('token')
  }

  async function fetchUserInfo() {
    const session = sessionVersion
    try {
      const res = await getMe()
      if (session !== sessionVersion) return null
      userInfo.value = res
      return res
    } catch {
      if (session === sessionVersion) clearToken()
      return null
    }
  }

  async function fetchPointStatus() {
    if (!isLoggedIn.value || checkInLoading.value) return null
    const session = sessionVersion
    const request = ++pointRequest
    checkInStatusLoaded.value = false
    try {
      const [balance, transactions] = await Promise.all([
        getPointBalance(),
        getPointTransactions({ type: 'EARN_CHECK_IN', page: 1, pageSize: 1 })
      ])
      if (session !== sessionVersion || request !== pointRequest) return null
      const latestCheckIn = transactions?.list?.[0]
      checkInReward.value = latestCheckIn?.amount ?? null
      if (userInfo.value) userInfo.value.pointBalance = balance.pointBalance
      checkedIn.value = latestCheckIn
        ? new Date(latestCheckIn.createdAt).toDateString() === new Date().toDateString()
        : false
      return { pointBalance: balance.pointBalance, latestCheckIn }
    } catch (error) {
      if (session !== sessionVersion || request !== pointRequest) return null
      throw error
    } finally {
      if (session === sessionVersion && request === pointRequest) checkInStatusLoaded.value = true
    }
  }

  async function checkIn() {
    if (!isLoggedIn.value || checkInLoading.value || checkedIn.value) return null
    const session = sessionVersion
    pointRequest++
    checkInLoading.value = true
    try {
      const result = await submitCheckIn()
      if (session !== sessionVersion) return null
      if (userInfo.value) userInfo.value.pointBalance = result.pointBalance
      checkedIn.value = true
      checkInReward.value = result.earnedPoints
      checkInStatusLoaded.value = true
      return result
    } catch (error) {
      if (session !== sessionVersion) return null
      if (error instanceof ApiError && error.code === 'ALREADY_CHECKED_IN_TODAY') {
        checkedIn.value = true
        checkInStatusLoaded.value = true
      }
      throw error
    } finally {
      if (session === sessionVersion) checkInLoading.value = false
    }
  }

  // 从后端加载头像（返回 Blob，生成 Object URL）
  async function loadAvatar() {
    const request = ++avatarRequest
    const session = sessionVersion
    if (!userInfo.value?.userId) {
      updateAvatarUrl('')
      return
    }
    try {
      const blob = await getUserAvatar(userInfo.value.userId)
      if (session !== sessionVersion || request !== avatarRequest) return
      updateAvatarUrl(URL.createObjectURL(blob))
    } catch {
      if (session === sessionVersion && request === avatarRequest) updateAvatarUrl('')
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
    userInfo,
    avatarUrl,
    checkedIn,
    checkInReward,
    checkInStatusLoaded,
    checkInLoading,
    fetchPointStatus,
    checkIn,
    setToken,
    clearToken,
    fetchUserInfo,
    loadAvatar,
    updateAvatarUrl,
    isLoggedIn,
    isAdmin,
    isApproved
  }
})
