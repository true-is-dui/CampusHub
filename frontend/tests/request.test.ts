import { user } from './fixtures'

import { beforeEach, describe, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import request from '../src/api/request'
import { useUserStore } from '../src/store/user'
import { showErrorMessage } from '../src/utils/message'
import router from '../src/router'

vi.mock('../src/router', () => ({ default: {
  currentRoute: { value: { fullPath: '/publish' } }, push: vi.fn()
} }))
vi.mock('../src/utils/message', () => ({ showErrorMessage: vi.fn() }))

function response(config: import('axios').InternalAxiosRequestConfig, data: unknown, status = 200) {
  return { config, data, status, statusText: '', headers: {} }
}
function expired(config: import('axios').InternalAxiosRequestConfig, data = { code: 'AUTHENTICATION_REQUIRED', message: '请登录后再操作', data: null, errors: [], requestId: 'request-id' }) {
  return { config, response: response(config, data, 401) }
}

describe('API response handling', () => {
  beforeEach(() => {
    localStorage.clear()
    setActivePinia(createPinia())
  })

  it('sends the current bearer token and unwraps a successful response', async () => {
    useUserStore().setToken('session')
    const data = await request.get('/users/me', { adapter: async config => {
      expect(config.headers.Authorization).toBe('Bearer session')
      return response(config, { code: 'SUCCESS', message: '请求成功', data: user({ userId: '1' }), requestId: 'request-id' })
    } })
    expect(data).toEqual(user({ userId: '1' }))
  })

  it('returns image bytes without applying the JSON envelope contract', async () => {
    const blob = new Blob(['image'])
    expect(await request.get('/image', { responseType: 'blob',
      adapter: async config => response(config, blob) })).toBe(blob)
  })

  it('handles an error envelope even when the HTTP response is successful', async () => {
    await expect(request.get('/sample', { adapter: async config => response(config,
      { code: 'VALIDATION_FAILED', message: 'Invalid input', data: null, errors: [{ field: 'campus', message: 'Invalid campus' }], requestId: 'request-id' })
    })).rejects.toMatchObject({ code: 'VALIDATION_FAILED' })
    expect(showErrorMessage).toHaveBeenCalledWith('campus: Invalid campus')
  })

  it('clears both persisted and reactive state for an expired current session', async () => {
    const store = useUserStore()
    store.setToken('expired')
    store.userInfo = user({ userId: '1', role: 'ADMIN' })
    await expect(request.get('/users/me', { adapter: async config => { throw expired(config) } })).rejects.toBeDefined()
    expect(localStorage.getItem('token')).toBeNull()
    expect(store.isLoggedIn).toBe(false)
    expect(store.userInfo).toBeNull()
    expect(router.push).toHaveBeenCalledWith({ path: '/hall', query: { auth: 'login', redirect: '/publish' } })
  })

  it('does not clear a new login after an old request returns unauthorized', async () => {
    const store = useUserStore()
    store.setToken('old')
    let rejectOld!: () => void, started!: () => void
    const dispatched = new Promise<void>(resolve => { started = resolve })
    const result = request.get('/users/me', { adapter: config => new Promise((_resolve, reject) => {
      rejectOld = () => reject(expired(config))
      started()
    }) }).catch(error => error)
    await dispatched
    store.setToken('new')
    store.userInfo = user({ userId: '2' })
    rejectOld()
    await result
    expect(localStorage.getItem('token')).toBe('new')
    expect(store.token).toBe('new')
    expect(store.userInfo?.userId).toBe('2')
    expect(router.push).not.toHaveBeenCalled()
  })

  it('keeps the session when login credentials are rejected', async () => {
    const store = useUserStore()
    store.setToken('current')
    await expect(request.post('/auth/login', {}, { adapter: async config => {
      throw expired(config, { code: 'INVALID_CREDENTIALS', message: '用户名或密码错误', data: null, errors: [], requestId: 'request-id' })
    } })).rejects.toBeDefined()
    expect(store.token).toBe('current')
    expect(router.push).not.toHaveBeenCalled()
    expect(showErrorMessage).toHaveBeenCalledWith('用户名或密码错误')
  })

  it('parses a blob error and respects a silent image request', async () => {
    await expect(request.get('/image', { responseType: 'blob', silentError: true, adapter: async config => {
      throw { config, response: response(config, new Blob([JSON.stringify({ code: 'RESOURCE_NOT_FOUND', message: 'Missing', data: null, errors: [], requestId: 'request-id' })]), 404) }
    } })).rejects.toMatchObject({ code: 'RESOURCE_NOT_FOUND', requestId: 'request-id' })
    expect(showErrorMessage).not.toHaveBeenCalled()
  })

  it('does not clear the session after a network failure', async () => {
    useUserStore().setToken('current')
    await expect(request.get('/sample', { adapter: async () => { throw new Error('Network error') } })).rejects.toThrow('Network error')
    expect(useUserStore().token).toBe('current')
    expect(showErrorMessage).toHaveBeenCalledOnce()
  })

  it('preserves an unknown business error code and does not replay a write', async () => {
    const adapter = vi.fn(async config => {
      throw { config, response: response(config,
        { code: 'NEW_BUSINESS_CONFLICT', message: 'Conflict', data: null, errors: [], requestId: 'future-id' }, 409) }
    })
    await expect(request.post('/sample', {}, { adapter })).rejects.toMatchObject({ code: 'NEW_BUSINESS_CONFLICT' })
    expect(adapter).toHaveBeenCalledOnce()
    expect(showErrorMessage).toHaveBeenCalledWith('Conflict')
  })

  it('rejects a successful HTTP response with an invalid envelope', async () => {
    await expect(request.get('/sample', { adapter: async config => response(config, { unexpected: true }) }))
      .rejects.toThrow('服务器响应格式不符合接口约定')
    expect(showErrorMessage).toHaveBeenCalledOnce()
  })
})
