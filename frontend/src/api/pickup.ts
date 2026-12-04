import { toFormData } from 'axios'
import request from './request'
import type { AxiosRequestConfig } from 'axios'
import type { FormBody, Query, JsonBody, Result } from './types'

export const getPickupList = (params: Query<'hall'>) => request.get<never, Result<'hall'>>('/pickup-requests', { params })
export const createPickup = (data: FormBody<'publish', 'pickupCredential'>) => request.post<never, Result<'publish'>>('/pickup-requests', toFormData(data, new FormData()))
export const getPickupDetail = (id: string) => request.get<never, Result<'detail'>>(`/pickup-requests/${id}`)
export const getPickupCredential = (id: string) =>
  request.get<never, Blob>(`/pickup-requests/${id}/credential`, { responseType: 'blob', silentCodes: ['RESOURCE_NOT_FOUND'] })
export const acceptPickup = (id: string) => request.post<never, Result<'accept'>>(`/pickup-requests/${id}/accept`)
export const uploadCompletionProof = (id: string, data: FormBody<'uploadCompletionProof', 'proofImage'>) =>
  request.post<never, Result<'uploadCompletionProof'>>(`/pickup-requests/${id}/completion-proof`, toFormData(data, new FormData()))
export const getCompletionProof = (id: string, config: AxiosRequestConfig = {}) =>
  request.get<never, Blob>(`/pickup-requests/${id}/completion-proof`, {
    ...config, responseType: 'blob', silentCodes: ['RESOURCE_NOT_FOUND', ...(config.silentCodes ?? [])]
  })
export const confirmComplete = (id: string) => request.post<never, Result<'confirmComplete'>>(`/pickup-requests/${id}/completion-confirmation`)
export const cancelPickup = (id: string, data?: JsonBody<'cancel'>) =>
  request.post<never, Result<'cancel'>>(`/pickup-requests/${id}/cancel`, data)
export const getMyPickups = (params: Query<'myPickups'>) =>
  request.get<never, Result<'myPickups'>>('/users/me/pickup-requests', { params })
export const submitEvaluation = (pickupId: string, data: JsonBody<'submitEvaluation'>) =>
  request.post<never, Result<'submitEvaluation'>>(`/pickup-requests/${pickupId}/evaluations`, data)
export const getPickupEvaluations = (pickupId: string) =>
  request.get<never, Result<'pickupEvaluations'>>(`/pickup-requests/${pickupId}/evaluations`)
export const getEvaluationEligibility = (pickupId: string) =>
  request.get<never, Result<'evaluationEligibility'>>(`/pickup-requests/${pickupId}/evaluation-eligibility`)
export const getReceivedEvaluation = (pickupId: string) =>
  request.get<never, Result<'receivedEvaluation'>>(`/pickup-requests/${pickupId}/received-evaluation`)
export const getReceivedEvaluationById = (id: string) =>
  request.get<never, Result<'receivedEvaluationById'>>(`/users/me/received-evaluations/${id}`)
