import { describe, expect, it, vi } from 'vitest'
import type { AxiosRequestConfig } from 'axios'
import { createPickup, uploadCompletionProof } from '../src/api/pickup'
import { submitVerification, updateProfile } from '../src/api/user'

const { post, put } = vi.hoisted(() => ({
  post: vi.fn<(url: string, data: FormData, config?: AxiosRequestConfig) => Promise<unknown>>().mockResolvedValue(null),
  put: vi.fn<(url: string, data: FormData, config?: AxiosRequestConfig) => Promise<unknown>>().mockResolvedValue(null)
}))
vi.mock('../src/api/request', () => ({ default: { post, put } }))
const image = new File(['image'], 'image.png', { type: 'image/png' })

describe('multipart transport', () => {
  it('serializes paid points, local time and image without setting a boundary manually', async () => {
    await createPickup({ campus: 'XIANLIN', pickupLocation: '驿站', deliveryLocation: '宿舍',
      itemDescription: '书籍', rewardType: 'PAID', rewardAmount: 5,
      acceptDeadline: '2099-01-01T12:00:00', pickupCredential: image })
    const [url, form, config] = post.mock.calls[0]!
    expect(url).toBe('/pickup-requests')
    expect(form).toBeInstanceOf(FormData)
    expect(form.get('rewardAmount')).toBe('5')
    expect(form.get('acceptDeadline')).toBe('2099-01-01T12:00:00')
    expect(form.get('pickupCredential')).toBe(image)
    expect(config?.headers?.['Content-Type']).toBeUndefined()
  })

  it('retains empty optional text when clearing a profile and includes only supplied fields', async () => {
    await updateProfile({ college: '', avatar: image })
    const [, form] = put.mock.calls[0]!
    expect(form.get('college')).toBe('')
    expect(form.has('nickname')).toBe(false)
    expect(form.get('avatar')).toBe(image)
  })

  it('uses the declared file part names for verification and completion', async () => {
    await submitVerification({ studentId: '123456', realName: '同学', verificationImage: image })
    expect(post.mock.calls[0]![1].get('verificationImage')).toBe(image)
    await uploadCompletionProof('9007199254740993', { proofImage: image })
    expect(post.mock.calls[1]![0]).toBe('/pickup-requests/9007199254740993/completion-proof')
    expect(post.mock.calls[1]![1].get('proofImage')).toBe(image)
  })
})
