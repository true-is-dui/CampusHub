<template>
  <el-card class="participant-card" :class="'participant-card--' + role.toLowerCase()" shadow="never">
    <div class="participant-main" :class="{ 'participant-main--placeholder': !participant }">
      <div class="participant-identity" :class="{ 'participant-identity--clickable': participant }" @click="participant && router.push('/user/' + participant.userId)">
        <el-avatar :size="48" :src="avatarUrl" :icon="UserFilled" />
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
import { UserFilled } from '@element-plus/icons-vue'
import { formatDateTime } from '@/utils/date'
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

</script>

<style scoped>
.participant-card {
  transition: box-shadow 0.2s;
  min-width: 0;
}

.participant-card:hover {
  box-shadow: var(--app-shadow);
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
  color: var(--el-text-color-primary);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.participant-name.clickable {
  color: var(--el-color-primary);
}

.participant-name.clickable:hover {
  text-decoration: underline;
}

.participant-name--placeholder {
  color: var(--el-text-color-secondary);
}

.participant-evaluation {
  padding-top: 12px;
  border-top: 1px solid var(--el-border-color-light);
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
  background: var(--el-color-primary);
}

.role-pill--acceptor {
  background: var(--app-secondary);
}

.eval-rating-tag {
  flex: 0 0 auto;
}

.eval-rating-tag :deep(.rating-level-icon) {
  width: 18px;
  height: 18px;
}

.eval-content {
  white-space: pre-wrap;
  color: var(--el-text-color-regular);
  margin: 0;
  font-size: 14px;
  line-height: 1.6;
  word-break: break-word;
}

.eval-time {
  color: var(--el-text-color-secondary);
  font-size: 13px;
  margin: 8px 0 0;
}

.eval-placeholder {
  color: var(--el-text-color-secondary);
  font-size: 14px;
}

.eval-form-title {
  color: var(--el-text-color-primary);
  font-size: 14px;
  font-weight: 500;
  margin-bottom: 10px;
}

</style>
