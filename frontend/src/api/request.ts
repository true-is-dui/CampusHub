import axios, { AxiosError } from 'axios'
import { showErrorMessage } from '../utils/message'
import router from '../router'
import { useUserStore } from '../store/user'
import { invalidateSession, renewSession, sessionIdentity } from './session'
import { ApiError, errorMessage, type ErrorBody } from './error'

const request = axios.create({ baseURL: '/api/v1', timeout: 10000, withXSRFToken: true })

function promptLogin() {
  const current = router.currentRoute.value
  const redirect = current.fullPath !== '/hall' ? current.fullPath : undefined
  router.push({ path: '/hall', query: redirect ? { auth: 'login', redirect } : { auth: 'login' } })
}

request.interceptors.request.use(config => {
  config.authSession ??= sessionIdentity()
  const token = useUserStore().token
  if (!config.url?.startsWith('/auth/')) {
    if (token) config.headers.Authorization = `Bearer ${token}`
    else delete config.headers.Authorization
  }
  return config
})

function isErrorBody(body: unknown): body is ErrorBody {
  return typeof body === 'object' && body !== null
    && 'code' in body && typeof body.code === 'string' && body.code !== 'SUCCESS'
    && 'message' in body && typeof body.message === 'string'
    && 'errors' in body && Array.isArray(body.errors)
    && body.errors.every((item: unknown) => typeof item === 'object' && item !== null
      && 'field' in item && (item.field === null || typeof item.field === 'string')
      && 'message' in item && typeof item.message === 'string')
    && 'requestId' in body && typeof body.requestId === 'string'
    && 'data' in body && body.data === null
}

request.interceptors.response.use(response => {
  if (!response.config.url?.startsWith('/auth/') && response.config.authSession !== sessionIdentity()) {
    throw new axios.CanceledError('登录会话已变化')
  }
  if (response.config.responseType === 'blob') return response.data
  const body = response.data
  if (response.status >= 200 && response.status < 300 && body?.code === 'SUCCESS') return body.data
  if (isErrorBody(body)) throw new ApiError(body, response.status, response.config, String(response.headers['retry-after'] ?? ''))
  throw new AxiosError('服务器响应格式不符合接口约定', 'ERR_BAD_RESPONSE', response.config, response.request, response)
})

request.interceptors.response.use(undefined, async (failure: AxiosError<unknown> | ApiError) => {
  if (axios.isCancel(failure)) throw failure
  const config = failure.config || {}
  let body: unknown = failure instanceof ApiError ? undefined : failure.response?.data
  if (body instanceof Blob) {
    try { body = JSON.parse(await body.text()) } catch { body = undefined }
  }
  const error = failure instanceof ApiError ? failure
    : isErrorBody(body) ? new ApiError(body, failure.response?.status ?? 0, config,
      String(failure.response?.headers['retry-after'] ?? '')) : failure
  if (error instanceof ApiError && error.code === 'AUTHENTICATION_REQUIRED'
      && !config.url?.startsWith('/auth/') && !config.authRetried) {
    const expected = config.authSession ?? ''
    if (expected !== sessionIdentity()) throw new axios.CanceledError('登录会话已变化')
    const sentToken = String(config.headers?.Authorization || '').replace(/^Bearer /, '')
    try {
      await renewSession(expected, sentToken)
    } catch (refreshError) {
      if (refreshError instanceof ApiError && refreshError.code === 'AUTHENTICATION_REQUIRED') promptLogin()
      if (!config.silentError && !axios.isCancel(refreshError)) {
        showErrorMessage(refreshError instanceof ApiError ? errorMessage(refreshError) : '请求失败，请稍后重试')
      }
      throw refreshError
    }
    if (expected !== sessionIdentity()) throw new axios.CanceledError('登录会话已变化')
    return request({ ...config, authRetried: true })
  }
  const silent = config.silentError || (error instanceof ApiError && config.silentCodes?.some(code => code === error.code))
  if (error instanceof ApiError && error.code === 'AUTHENTICATION_REQUIRED' && config.authRetried
      && config.authSession === sessionIdentity()) {
    invalidateSession()
    promptLogin()
  }
  if (!silent) showErrorMessage(error instanceof ApiError ? errorMessage(error) : '请求失败，请检查网络或稍后重试')
  throw error
})

export default request
