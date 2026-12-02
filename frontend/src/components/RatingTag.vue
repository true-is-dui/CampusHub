<template>
  <el-tag :type="tagType" :size="size" :class="['rating-tag', `rating-tag--${size}`]">
    <RatingLevelLabel :level="level" />
  </el-tag>
</template>

<script setup lang="ts">
import type { RatingLevel } from '@/api/types'
import type { TagProps } from 'element-plus'
import { computed } from 'vue'
import RatingLevelLabel from './RatingLevelLabel.vue'

const props = withDefaults(defineProps<{ level: RatingLevel; size?: TagProps['size'] }>(), { size: 'small' })

const tagType = computed(() => {
  const map: Record<RatingLevel, TagProps['type']> = { GOOD: 'success', NEUTRAL: 'warning', BAD: 'danger' }
  return map[props.level] || 'info'
})

</script>

<style scoped>
.rating-tag :deep(.el-tag__content) {
  display: inline-flex;
  align-items: center;
  gap: 4px;
}

.rating-tag :deep(.rating-level-icon) {
  width: 13px;
  height: 13px;
}

.rating-tag--large :deep(.rating-level-icon) {
  width: 15px;
  height: 15px;
}
</style>
