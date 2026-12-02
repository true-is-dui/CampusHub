import 'axios'
import type { ErrorCode } from './types'

declare module 'axios' {
  interface AxiosRequestConfig {
    silentError?: boolean
    silentCodes?: ErrorCode[]
  }
}
