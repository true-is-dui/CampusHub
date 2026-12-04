<template>
  <el-dialog :model-value="true" :title="type === 'POINT_TRANSACTION' ? '积分流水' : '实名审核记录'"
             width="min(440px, 92vw)" append-to-body @close="$emit('close')">
    <div v-loading="loading" class="record-detail">
      <el-descriptions v-if="transaction" :column="1">
        <el-descriptions-item label="流水编号">{{ transaction.transactionId }}</el-descriptions-item>
        <el-descriptions-item label="积分变动">{{ transaction.amount > 0 ? '+' : '' }}{{ transaction.amount }}</el-descriptions-item>
        <el-descriptions-item label="变动后余额">{{ transaction.balanceAfter }}</el-descriptions-item>
        <el-descriptions-item label="入账时间">{{ formatDateTime(transaction.createdAt) }}</el-descriptions-item>
        <el-descriptions-item v-if="transaction.relatedPickupId" label="关联代取">
          <el-link type="primary" @click="$emit('pickup', transaction.relatedPickupId)">{{ transaction.relatedPickupId }}</el-link>
        </el-descriptions-item>
      </el-descriptions>
      <el-descriptions v-else-if="review" :column="1">
        <el-descriptions-item label="申请编号">{{ review.reviewId }}</el-descriptions-item>
        <el-descriptions-item label="姓名">{{ review.realName }}</el-descriptions-item>
        <el-descriptions-item label="学号">{{ review.studentIdMasked }}</el-descriptions-item>
        <el-descriptions-item label="审核状态">{{ reviewStatuses[review.status] }}</el-descriptions-item>
        <el-descriptions-item label="提交时间">{{ formatDateTime(review.createdAt) }}</el-descriptions-item>
        <el-descriptions-item v-if="review.reviewedAt" label="审核时间">{{ formatDateTime(review.reviewedAt) }}</el-descriptions-item>
        <el-descriptions-item v-if="review.rejectReason" label="驳回原因">
          <span class="reject-reason">{{ review.rejectReason }}</span>
        </el-descriptions-item>
      </el-descriptions>
      <el-empty v-else-if="!loading" description="未能加载该记录" />
    </div>
  </el-dialog>
</template>

<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { getPointTransaction } from '@/api/points'
import { getMyVerificationReview } from '@/api/user'
import type { Result } from '@/api/types'
import { formatDateTime } from '@/utils/date'

const props = defineProps<{ type: 'POINT_TRANSACTION' | 'VERIFICATION_REVIEW'; id: string }>()
defineEmits<{ close: []; pickup: [id: string] }>()

const reviewStatuses = { PENDING: '待审核', APPROVED: '已通过', REJECTED: '已驳回' }
const transaction = ref<Result<'pointTransaction'> | null>(null)
const review = ref<Result<'myVerificationReview'> | null>(null)
const loading = ref(true)

onMounted(async () => {
  try {
    if (props.type === 'POINT_TRANSACTION') transaction.value = await getPointTransaction(props.id)
    else review.value = await getMyVerificationReview(props.id)
  } catch {
    // 请求层显示错误信息。
  } finally {
    loading.value = false
  }
})
</script>

<style scoped>
.record-detail { min-height: 80px; }
.reject-reason { white-space: pre-wrap; }
</style>
