import type { AxiosRequestConfig } from 'axios'
import type { Schema } from './types'

export type ErrorBody = Omit<Schema<'ErrorResponse'>, 'code'> & { code: string }

export class ApiError extends Error {
  readonly code: string
  readonly errors: ErrorBody['errors']
  readonly requestId: string
  constructor(body: ErrorBody, readonly status: number, readonly config: AxiosRequestConfig) {
    super(body.message)
    this.name = 'ApiError'
    this.code = body.code
    this.errors = body.errors
    this.requestId = body.requestId
  }
}

export function errorMessage(error: unknown): string {
  if (error instanceof ApiError && error.code === 'VALIDATION_FAILED') {
    return error.errors.map(item => item.field ? `${item.field}: ${item.message}` : item.message).join('；')
  }
  return error instanceof Error ? error.message : '请求失败'
}
