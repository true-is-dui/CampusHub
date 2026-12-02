import request from './request'
import type { JsonBody, Result } from './types'

export const register = (data: JsonBody<'register'>) => request.post<never, Result<'register'>>('/auth/register', data)
export const login = (data: JsonBody<'login'>) => request.post<never, Result<'login'>>('/auth/login', data)
