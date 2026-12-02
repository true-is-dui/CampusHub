import { ApiError } from '../src/api/error'
import type { ErrorCode, Schema } from '../src/api/types'

export function user(overrides: Partial<Schema<'UserMeResponse'>> = {}): Schema<'UserMeResponse'> {
  return { userId: '1', username: 'student', nickname: '同学', studentIdMasked: null, realName: null,
    college: null, contact: null, authStatus: 'UNVERIFIED', role: 'USER', pointBalance: 0, ...overrides }
}

export function page<T>(list: T[], total = list.length) {
  return { list, total, page: 1, pageSize: 20 }
}

export function deferred<T>() {
  let resolve!: (value: T | PromiseLike<T>) => void
  let reject!: (reason?: unknown) => void
  const promise = new Promise<T>((yes, no) => { resolve = yes; reject = no })
  return { promise, resolve, reject }
}

export function apiError(code: ErrorCode) {
  return new ApiError({ code, message: code, data: null, errors: [], requestId: 'request-id' }, 409, {})
}
