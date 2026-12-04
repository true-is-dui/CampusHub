import { toFormData } from 'axios'
import request from './request'
import type { AxiosRequestConfig } from 'axios'
import type { FormBody, Query, Result } from './types'

export const getMe = () => request.get<never, Result<'getCurrentUser'>>('/users/me')
export const updateProfile = (data: FormBody<'updateProfile', 'avatar'>, config: AxiosRequestConfig = {}) =>
  request.put<never, Result<'updateProfile'>>('/users/me/profile', toFormData(data, new FormData()), config)
export const submitVerification = (data: FormBody<'submitVerification', 'verificationImage'>) =>
  request.post<never, Result<'submitVerification'>>('/users/me/verification', toFormData(data, new FormData()))
export const getUserProfile = (userId: string, includeRating = false) =>
  request.get<never, Result<'publicProfile'>>(`/users/${userId}/profile`, { params: { includeRating } })
export const getUserAvatar = (userId: string) =>
  request.get<never, Blob>(`/users/${userId}/avatar`, { responseType: 'blob', silentError: true })
export const getUserRatingSummary = (userId: string) =>
  request.get<never, Result<'ratingSummary'>>(`/users/${userId}/rating-summary`)
export const getUserEvaluations = (userId: string, params: Query<'userEvaluations'>) =>
  request.get<never, Result<'userEvaluations'>>(`/users/${userId}/evaluations`, { params })
export const getMyVerificationReview = (id: string) =>
  request.get<never, Result<'myVerificationReview'>>(`/users/me/verification/${id}`)
