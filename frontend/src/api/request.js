import axios from 'axios'
import { showErrorMessage } from '../utils/message'
import router from '../router'
import { useUserStore } from '../store/user'

export class ApiError extends Error {
  constructor(body, status, config) {
    super(body.message)
    this.name = 'ApiError'
    this.code = body.code
    this.errors = body.errors
    this.requestId = body.requestId
    this.status = status
    this.config = config
  }
}

export function errorMessage(error) {
  if (error instanceof ApiError && error.code === 'VALIDATION_FAILED') {
    return error.errors.map(item => item.field ? `${item.field}: ${item.message}` : item.message).join('；')
  }
  return error instanceof Error ? error.message : '请求失败'
}

const request = axios.create({ baseURL: '/api/v1', timeout: 10000 })

function expireSession(config) {
  const sentToken = config.headers?.Authorization
  const currentToken = localStorage.getItem('token')
  if (currentToken && sentToken === `Bearer ${currentToken}`) {
    useUserStore().clearToken()
    const current = router.currentRoute.value
    const redirect = current.fullPath !== '/hall' ? current.fullPath : undefined
    router.push({ path: '/hall', query: redirect ? { auth: 'login', redirect } : { auth: 'login' } })
  }
}

request.interceptors.request.use(config => {
  const token = localStorage.getItem('token')
  if (token) config.headers.Authorization = `Bearer ${token}`
  return config
})

function isErrorBody(body) {
  return body && typeof body.code === 'string' && body.code !== 'SUCCESS'
    && typeof body.message === 'string' && Array.isArray(body.errors) && typeof body.requestId === 'string'
}

request.interceptors.response.use(response => {
  if (response.config.responseType === 'blob') return response.data
  const body = response.data
  if (response.status >= 200 && response.status < 300 && body?.code === 'SUCCESS') return body.data
  if (isErrorBody(body)) throw new ApiError(body, response.status, response.config)
  const error = new Error('服务器响应格式不符合接口约定')
  error.config = response.config
  throw error
})

request.interceptors.response.use(undefined, async failure => {
  if (axios.isCancel(failure)) throw failure
  const config = failure.config || failure.response?.config || {}
  let body = failure.response?.data
  if (body instanceof Blob) {
    try { body = JSON.parse(await body.text()) } catch { body = undefined }
  }
  const error = failure instanceof ApiError ? failure
    : isErrorBody(body) ? new ApiError(body, failure.response.status, config) : failure
  if (error instanceof ApiError && error.code === 'AUTHENTICATION_REQUIRED') expireSession(config)
  const silent = config.silentError || (error instanceof ApiError && config.silentCodes?.includes(error.code))
  if (!silent) showErrorMessage(error instanceof ApiError ? errorMessage(error) : '请求失败，请检查网络或稍后重试')
  throw error
})

export default request
