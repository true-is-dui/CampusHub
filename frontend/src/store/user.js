import { defineStore } from 'pinia'
import { ref, computed } from 'vue'
import { getMe, getUserAvatar } from '../api/user'

export const useUserStore = defineStore('user', () => {
  const token = ref(localStorage.getItem('token') || '')
  const userInfo = ref(null)
  const avatarUrl = ref('')  // 全局头像 Object URL
  let sessionVersion = 0
  let avatarRequest = 0

  const isLoggedIn = computed(() => !!token.value)
  const isAdmin = computed(() => userInfo.value?.role === 'ADMIN')
  const isApproved = computed(() => userInfo.value?.authStatus === 'APPROVED')

  function setToken(t) {
    sessionVersion++
    userInfo.value = null
    updateAvatarUrl('')
    token.value = t
    localStorage.setItem('token', t)
  }

  function clearToken() {
    sessionVersion++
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
  function updateAvatarUrl(url) {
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
