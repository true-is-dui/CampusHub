import type { Campus, PickupStatus, CancelReason } from '@/api/types'
import type { TagProps } from 'element-plus'

export const campusLabels: Record<Campus, string> = {
  GULOU: '鼓楼校区', XIANLIN: '仙林校区', SUZHOU: '苏州校区', PUKOU: '浦口校区'
}
export const campusOptions = Object.entries(campusLabels).map(([value, label]) => ({ value, label }))
export const pickupStatusLabels: Record<PickupStatus, string> = {
  WAITING_ACCEPT: '待接单', IN_PROGRESS: '进行中', COMPLETED: '已完成', CANCELLED: '已取消'
}
export const pickupStatusTypes: Record<PickupStatus, TagProps['type']> = {
  WAITING_ACCEPT: 'info', IN_PROGRESS: 'primary', COMPLETED: 'success', CANCELLED: 'danger'
}
export const cancelReasonLabels: Record<CancelReason, string> = {
  USER_CANCELLED: '用户取消', ACCEPT_DEADLINE_EXPIRED: '接单截止超时', SYSTEM_CANCELLED: '系统取消'
}
