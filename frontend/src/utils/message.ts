import { ElMessage } from 'element-plus'

const MESSAGE_OFFSET = 84

export function showErrorMessage(message: string) {
  ElMessage({
    message,
    type: 'error',
    offset: MESSAGE_OFFSET
  })
}

export function showSuccessMessage(message: string) {
  ElMessage({
    message,
    type: 'success',
    offset: MESSAGE_OFFSET
  })
}
