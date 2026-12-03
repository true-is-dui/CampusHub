import request from './request'
import type { Query, Result } from './types'

export const getNotifications = (params: Query<'myNotifications'>) =>
  request.get<never, Result<'myNotifications'>>('/users/me/notifications', { params })
export const getUnreadCount = () =>
  request.get<never, Result<'unreadCount'>>('/users/me/notifications/unread-count', { silentError: true })
export const markRead = (id: string) => request.post<never, Result<'markNotificationRead'>>(`/users/me/notifications/${id}/read`)
