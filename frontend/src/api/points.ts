import request from './request'
import type { Query, Result } from './types'

export const getPointBalance = () => request.get<never, Result<'pointBalance'>>('/users/me/point-balance')
export const checkIn = () => request.post<never, Result<'checkIn'>>('/users/me/check-in')
export const getPointTransactions = (params: Query<'pointTransactions'>) =>
  request.get<never, Result<'pointTransactions'>>('/users/me/point-transactions', { params })
export const getPointTransaction = (id: string) =>
  request.get<never, Result<'pointTransaction'>>(`/users/me/point-transactions/${id}`)
