<template>
  <el-card class="participant-card" :class="'participant-card--' + role.toLowerCase()" shadow="never">
    <div class="participant-main" :class="{ 'participant-main--placeholder': !participant }">
      <div class="participant-identity" :class="{ 'participant-identity--clickable': participant }" @click="participant && router.push('/user/' + participant.userId)">
        <el-avatar :size="48" :src="avatarUrl" icon="UserFilled" />
        <div class="participant-info">
          <span class="participant-name" :class="{ clickable: participant, 'participant-name--placeholder': !participant }">{{ participant?.nickname || (role === 'PUBLISHER' ? '匿名用户' : '等待接单') }}</span>
          <span class="role-pill" :class="'role-pill--' + role.toLowerCase()">{{ roleLabel }}</span>
        </div>
      </div>
      <div class="participant-side-actions">
        <slot name="actions" />
        <RatingTag
            v-if="evaluation"
            :level="evaluation.ratingLevel"
            size="large"
            class="eval-rating-tag"
        />
      </div>
    </div>
    <div v-if="showEvaluation" class="participant-evaluation">
      <template v-if="evaluation">
        <p class="eval-content">{{ evaluation.content || '未填写评价内容' }}</p>
        <p class="eval-time">{{ formatDateTime(evaluation.createdAt) }}</p>
      </template>
      <template v-else-if="canEvaluate">
        <div class="eval-form-title">评价{{ roleLabel }}</div>
        <PickupEvaluationForm :pickup-id="pickupId" inline @submitted="emit('evaluated')" />
      </template>
      <div v-else class="eval-placeholder">{{ emptyText }}</div>
    </div>
  </el-card>
</template>

<script setup lang="ts">
import { useRouter } from 'vue-router'
import { computed } from 'vue'
import type { Schema, ParticipantRole } from '@/api/types'
import RatingTag from '@/components/RatingTag.vue'
import PickupEvaluationForm from './PickupEvaluationForm.vue'

const props = defineProps<{
  participant: Schema<'PickupRequestDetail'>['publisher'] | Schema<'PickupRequestDetail'>['acceptor']
  role: ParticipantRole
  avatarUrl: string
  evaluation?: Schema<'PickupEvaluationItem'>
  showEvaluation: boolean
  canEvaluate: boolean
  emptyText: string
  pickupId: string
}>()
const emit = defineEmits<{ evaluated: [] }>()
const router = useRouter()
const roleLabel = computed(() => props.role === 'PUBLISHER' ? '发布者' : '接单者')
function formatDateTime(dateStr: string | null | undefined) {
  if (!dateStr) return ''
  const d = new Date(dateStr)
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')} ${String(d.getHours()).padStart(2, '0')}:${String(d.getMinutes()).padStart(2, '0')}`
}

</script>

<style scoped>
.participant-card {
  transition: box-shadow 0.2s;
  min-width: 0;
}

.participant-card:hover {
  box-shadow: 0 2px 12px rgba(0, 0, 0, 0.1);
}

.participant-card :deep(.el-card__body) {
  display: flex;
  flex-direction: column;
  align-items: stretch;
  gap: 14px;
  padding: 16px;
}

.participant-main {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  min-width: 0;
}

.participant-main--placeholder {
  cursor: default;
}

.participant-identity {
  display: flex;
  align-items: center;
  gap: 14px;
  min-width: 0;
}

.participant-identity--clickable {
  cursor: pointer;
}

.participant-side-actions {
  display: inline-flex;
  align-items: center;
  gap: 10px;
  flex: 0 0 auto;
}

.participant-info {
  display: flex;
  flex-direction: column;
  gap: 6px;
  min-width: 0;
}

.participant-name {
  font-size: 15px;
  font-weight: 500;
  color: #303133;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.participant-name.clickable {
  color: #409eff;
}

.participant-name.clickable:hover {
  text-decoration: underline;
}

.participant-name--placeholder {
  color: #909399;
}

.participant-evaluation {
  padding-top: 12px;
  border-top: 1px solid #ebeef5;
}

.role-pill {
  align-self: flex-start;
  display: inline-flex;
  align-items: center;
  height: 22px;
  padding: 0 10px;
  border-radius: 999px;
  color: #fff;
  font-size: 12px;
  font-weight: 600;
  line-height: 22px;
  white-space: nowrap;
}

.role-pill--publisher {
  background: linear-gradient(135deg, #ff6f9f 0%, #ff9fbd 58%, #ffc0cf 100%);
}

.role-pill--acceptor {
  background: linear-gradient(135deg, #4f8cff 0%, #6db7ff 58%, #a5dcff 100%);
}

.eval-rating-tag {
  flex: 0 0 auto;
}

.eval-rating-tag :deep(.rating-level-icon) {
  width: 18px;
  height: 18px;
}

.eval-content {
  color: #606266;
  margin: 0;
  font-size: 14px;
  line-height: 1.6;
  word-break: break-word;
}

.eval-time {
  color: #909399;
  font-size: 13px;
  margin: 8px 0 0;
}

.eval-placeholder {
  color: #909399;
  font-size: 14px;
}

.eval-form-title {
  color: #303133;
  font-size: 14px;
  font-weight: 500;
  margin-bottom: 10px;
}

</style>
