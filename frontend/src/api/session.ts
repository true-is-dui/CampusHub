import axios from 'axios'
import request from './request'
import { ApiError } from './error'
import type { JsonBody, Result } from './types'
import { useUserStore } from '../store/user'
import { showErrorMessage } from '../utils/message'

const SESSION_KEY = 'campushub.session'
const LOCK = 'campushub.authentication'
let refreshing: { session: string; promise: Promise<void> } | null = null
let initialized: Promise<void> | null = null

export function sessionIdentity() {
  return localStorage.getItem(SESSION_KEY) || ''
}

function changed(action: 'login' | 'logout') {
  localStorage.setItem(SESSION_KEY, `${action}:${crypto.randomUUID()}`)
}

export function invalidateSession() {
  changed('logout')
  useUserStore().clearToken()
}

function checkSession(expected: string) {
  if (sessionIdentity() !== expected) throw new axios.CanceledError('登录会话已变化')
}

export async function withSessionLock<T>(action: () => Promise<T>): Promise<T> {
  return await navigator.locks.request(LOCK, action)
}

async function authPost<T>(path: string, body?: unknown, silentError = true): Promise<T> {
  if (!document.cookie.split(';').some(cookie => /^XSRF-TOKEN=.+/.test(cookie.trim()))) {
    await request.get('/auth/csrf', { silentError })
  }
  return request.post<never, T>(path, body, { silentError })
}

export async function signIn(body: JsonBody<'login'>): Promise<Result<'login'>> {
  return withSessionLock(async () => {
    const result = await authPost<Result<'login'>>('/auth/login', body, false)
    changed('login')
    useUserStore().setToken(result.token)
    return result
  })
}

export async function signUp(body: JsonBody<'register'>): Promise<Result<'register'>> {
  return withSessionLock(() => authPost<Result<'register'>>('/auth/register', body, false))
}

export async function signOut(): Promise<void> {
  return withSessionLock(async () => {
    await authPost('/auth/logout')
    invalidateSession()
  })
}

export function renewSession(expected: string, sentToken: string): Promise<void> {
  if (refreshing?.session === expected) return refreshing.promise
  const operation = withSessionLock(async () => {
    checkSession(expected)
    const store = useUserStore()
    if (store.token && store.token !== sentToken) return
    try {
      const result = await authPost<Result<'refresh'>>('/auth/refresh')
      checkSession(expected)
      store.renewToken(result.token)
    } catch (error) {
      if (error instanceof ApiError && error.code === 'AUTHENTICATION_REQUIRED'
          && sessionIdentity() === expected) {
        invalidateSession()
      }
      throw error
    }
  })
  const promise = operation.finally(() => {
    if (refreshing?.promise === promise) refreshing = null
  })
  refreshing = { session: expected, promise }
  return promise
}

export function initializeSession(): Promise<void> {
  if (!initialized) {
    // Remove the single-token credential used by previous application versions.
    localStorage.removeItem('token')
    const operation = renewSession(sessionIdentity(), '').catch(error => {
      if (!(error instanceof ApiError && error.code === 'AUTHENTICATION_REQUIRED')) throw error
    })
    initialized = operation
    operation.catch(() => {
      if (initialized === operation) initialized = null
    })
  }
  return initialized
}

export function listenForSessionChanges(onSessionChanged: () => Promise<unknown>) {
  const listener = async (event: StorageEvent) => {
    if (event.key !== SESSION_KEY || (event.newValue || '') !== sessionIdentity()) return
    const store = useUserStore()
    store.clearToken()
    const expected = sessionIdentity()
    const synchronization = (async () => {
      if (expected.startsWith('login:')) {
        await renewSession(expected, '')
        checkSession(expected)
        await store.fetchUserInfo()
        checkSession(expected)
      }
    })()
    initialized = synchronization
    try {
      await synchronization
    } catch (error) {
      if (initialized === synchronization) initialized = null
      if (axios.isCancel(error)) return
      if (!(error instanceof ApiError && error.code === 'AUTHENTICATION_REQUIRED')) {
        showErrorMessage('登录状态同步失败，请稍后重试')
        return
      }
      initialized = Promise.resolve()
    }
    await onSessionChanged()
  }
  window.addEventListener('storage', listener)
  return () => window.removeEventListener('storage', listener)
}
