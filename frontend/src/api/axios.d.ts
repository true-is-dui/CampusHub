import 'axios'
import type { ErrorCode } from './types'

declare module 'axios' {
  interface AxiosRequestConfig {
    authSession?: string
    authRetried?: boolean
    silentError?: boolean
    silentCodes?: ErrorCode[]
  }
}
