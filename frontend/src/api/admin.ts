import request from './request'
import type { Query, JsonBody, Result } from './types'

export const getVerificationReviews = (params: Query<'queryReviews'>) =>
  request.get<never, Result<'queryReviews'>>('/admin/verification-reviews', { params })
export const handleReview = (reviewId: string, data: JsonBody<'handleReview'>) =>
  request.post<never, Result<'handleReview'>>(`/admin/verification-reviews/${reviewId}/handle`, data)
export const getReviewImage = (reviewId: string) =>
  request.get<never, Blob>(`/admin/verification-reviews/${reviewId}/image`, {
    responseType: 'blob', silentCodes: ['RESOURCE_NOT_FOUND']
  })
