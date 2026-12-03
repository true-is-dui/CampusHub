<template>
      <el-card class="eval-card" :class="{ 'eval-card--history': variant === 'history' }" shadow="never">
        <template #header>
          <span>评价详情</span>
        </template>
        <div v-loading="loading" class="eval-scroll-body">
          <el-empty v-if="!loading && evaluations.length === 0" description="暂无评价" :image-size="70" />
          <div v-for="evalItem in evaluations" :key="evalItem.evaluationId" class="eval-item">
            <div class="eval-header">
              <div class="eval-title">
                <RatingTag :level="evalItem.ratingLevel" />
                <span v-if="evalItem.revieweeRoleInBusiness" class="role-text">
                  {{ evalItem.revieweeRoleInBusiness === 'PUBLISHER' ? '作为发布者' : '作为接单者' }}
                </span>
              </div>
              <span class="eval-time">{{ formatTime(evalItem.createdAt) }}</span>
            </div>
            <p class="eval-content">{{ evalItem.contentPreview || '对方未填写评价内容' }}</p>
          </div>
        </div>
        <div v-if="total > pageSize" class="pagination-wrapper">
          <el-pagination
              v-model:current-page="page"
              :page-size="pageSize"
              :total="total"
              layout="prev, pager, next"
              @current-change="$emit('change')"
          />
        </div>
      </el-card>
</template>

<script setup lang="ts">
import type { Schema } from '@/api/types'
import RatingTag from './RatingTag.vue'
defineProps<{ evaluations: Schema<'EvaluationHistorySummary'>[]; loading: boolean; pageSize: number; total: number; variant?: 'profile' | 'history' }>()
const page = defineModel<number>('page', { required: true })
defineEmits<{ change: [] }>()

function formatTime(dateStr: string | null | undefined) {
  if (!dateStr) return ''
  const d = new Date(dateStr)
  const pad = (n: number) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())} ${pad(d.getHours())}:${pad(d.getMinutes())}:${pad(d.getSeconds())}`
}

</script>

<style scoped>
.eval-card {
  margin-top: 20px;
  border-radius: 8px;
}

.eval-card :deep(.el-card__header) {
  font-size: 18px;
  font-weight: 700;
}

.eval-scroll-body {
  max-height: 430px;
  min-height: 220px;
  overflow-y: auto;
  padding-right: 8px;
}

.eval-scroll-body::-webkit-scrollbar {
  width: 8px;
}

.eval-scroll-body::-webkit-scrollbar-thumb {
  border-radius: 999px;
  background: #dcdfe6;
}

.eval-scroll-body::-webkit-scrollbar-track {
  background: transparent;
}

.eval-item {
  padding: 14px 0;
  border-bottom: 1px solid #f0f0f0;
}

.eval-item:last-child {
  border-bottom: none;
}

.eval-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 8px;
}

.eval-title {
  display: flex;
  align-items: center;
  gap: 10px;
}

.role-text {
  color: #606266;
  font-size: 13px;
}

.eval-time {
  color: #909399;
  font-size: 13px;
  white-space: nowrap;
}

.eval-content {
  margin: 0;
  color: #303133;
  font-size: 14px;
  line-height: 1.6;
}

.pagination-wrapper {
  display: flex;
  justify-content: center;
  margin-top: 16px;
}


@media (max-width: 640px) {
  .eval-card:not(.eval-card--history) .eval-header {
    align-items: flex-start;
    flex-direction: column;
    gap: 8px;
  }
}
@media (max-width: 700px) {
  .eval-card--history .eval-header {
    align-items: flex-start;
    flex-direction: column;
    gap: 6px;
  }
}
</style>
