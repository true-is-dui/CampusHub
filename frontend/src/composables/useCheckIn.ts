import { ElMessageBox } from 'element-plus'
import { useUserStore } from '@/store/user'
import '@/styles/check-in.css'

export function useCheckIn(afterSuccess?: () => Promise<void>) {
  const user = useUserStore()
  return async () => {
    const session = user.sessionVersion
    try {
      const result = await user.checkIn()
      if (!result) return
      await afterSuccess?.()
      if (session !== user.sessionVersion) return
      await ElMessageBox.alert(`积分+${result.earnedPoints}`, '签到成功', {
        confirmButtonText: '知道了', type: 'success', center: true,
        customClass: 'checkin-success-dialog'
      })
    } catch {
      // The API client presents request errors.
    }
  }
}
