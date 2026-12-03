import type { AxiosRequestConfig } from 'axios'
import type { Schema } from './types'

export type ErrorBody = Omit<Schema<'ErrorResponse'>, 'code'> & { code: string }

export class ApiError extends Error {
  readonly code: string
  readonly errors: ErrorBody['errors']
  readonly requestId: string
  readonly retryAfterSeconds?: number
  constructor(body: ErrorBody, readonly status: number, readonly config: AxiosRequestConfig, retryAfter?: string) {
    super(body.message)
    this.name = 'ApiError'
    this.code = body.code
    this.errors = body.errors
    this.requestId = body.requestId
    const seconds = Number(retryAfter)
    if (Number.isSafeInteger(seconds) && seconds > 0) this.retryAfterSeconds = seconds
  }
}

export function errorMessage(error: unknown): string {
  if (error instanceof ApiError && error.code === 'LOGIN_RATE_LIMITED' && error.retryAfterSeconds) {
    return `登录尝试过于频繁，请在 ${error.retryAfterSeconds} 秒后重试`
  }
  if (error instanceof ApiError && error.code === 'VALIDATION_FAILED') {
    return error.errors.map(item => item.field ? `${item.field}: ${item.message}` : item.message).join('；')
  }
  return error instanceof Error ? error.message : '请求失败'
}
