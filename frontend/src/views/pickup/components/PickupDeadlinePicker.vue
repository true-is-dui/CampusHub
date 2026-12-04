<template>
  <el-calendar v-model="deadlineDate" class="deadline-calendar">
    <template #header="{ date }">
      <div class="calendar-header">
        <el-button class="calendar-nav-button" circle text @click.stop="shiftDeadlineMonth(-1)">
          <el-icon><ArrowLeft /></el-icon>
        </el-button>
        <span class="calendar-title">{{ date }}</span>
        <el-button class="calendar-nav-button" circle text @click.stop="shiftDeadlineMonth(1)">
          <el-icon><ArrowRight /></el-icon>
        </el-button>
      </div>
    </template>
    <template #date-cell="{ data }">
      <div class="calendar-day"
           :class="{ 'is-past': isBeforeToday(data.date), 'is-current': isSameDate(data.date, deadlineDate) }">
        {{ data.date.getDate() }}
      </div>
    </template>
  </el-calendar>
  <div class="deadline-time-inputs">
    <div v-for="unit in timeUnits" :key="unit.key" class="time-unit">
      <el-input-number v-model="deadlineTime[unit.key]" class="time-number"
          controls-position="right" :min="0" :max="unit.max" :step="1" :precision="0" />
      <span class="time-label">{{ unit.label }}</span>
    </div>
  </div>
  <div class="deadline-preview">{{ deadlinePreview }}</div>
</template>

<script setup lang="ts">
import { ArrowLeft, ArrowRight } from '@element-plus/icons-vue'
import { computed, reactive, ref, watchEffect } from 'vue'

const model = defineModel<string>({ required: true })
const initial = new Date(Date.now() + 60 * 60 * 1000)
const date = ref(initial)
const deadlineDate = computed({
  get: () => date.value,
  set: (value: Date) => { date.value = isBeforeToday(value) ? new Date() : value }
})
const deadlineTime = reactive<{ hour: number | undefined; minute: number | undefined; second: number | undefined }>({
  hour: initial.getHours(), minute: initial.getMinutes(), second: 0
})
const timeUnits = [
  { key: 'hour', label: '时', max: 23 },
  { key: 'minute', label: '分', max: 59 },
  { key: 'second', label: '秒', max: 59 }
] as const
const deadlinePreview = computed(() => model.value ? model.value.replace('T', ' ').slice(0, 16) : '未选择')

function isSameDate(a: Date, b: Date) {
  return a.toDateString() === b.toDateString()
}
function isBeforeToday(value: Date) {
  const today = new Date()
  today.setHours(0, 0, 0, 0)
  return value < today
}
function shiftDeadlineMonth(offset: number) {
  deadlineDate.value = new Date(date.value.getFullYear(), date.value.getMonth() + offset, 1)
}
watchEffect(() => {
  const { hour, minute, second } = deadlineTime
  if (hour == null || minute == null || second == null) {
    model.value = ''
    return
  }
  const value = new Date(date.value)
  value.setHours(hour, minute, second, 0)
  const pad = (n: number) => String(n).padStart(2, '0')
  model.value = value <= new Date() ? '' : [
    value.getFullYear(), '-', pad(value.getMonth() + 1), '-', pad(value.getDate()),
    'T', pad(hour), ':', pad(minute), ':', pad(second)
  ].join('')
})
</script>

<style scoped>
.deadline-calendar {
  --el-calendar-cell-width: 30px;
}

.deadline-calendar :deep(.el-calendar__header) {
  padding: 0 0 8px;
}

.deadline-calendar :deep(.el-calendar__body) {
  padding: 0;
}

.deadline-calendar :deep(.el-calendar-table thead th) {
  padding: 4px 0;
  color: var(--el-text-color-secondary);
  font-size: 11px;
  font-weight: 500;
}

.deadline-calendar :deep(.el-calendar-table td) {
  border: 0;
}

.deadline-calendar :deep(.el-calendar-day) {
  height: 30px;
  padding: 0;
}

.deadline-calendar :deep(.el-calendar-table .el-calendar-day:hover) {
  background: transparent;
}

.deadline-calendar :deep(.el-calendar-table td.is-selected) {
  background: transparent;
}

.deadline-calendar :deep(.el-calendar-table td.is-selected .el-calendar-day) {
  background: transparent;
}

.calendar-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  width: 100%;
}

.calendar-nav-button {
  width: 24px;
  height: 24px;
}

.calendar-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--el-text-color-primary);
  white-space: nowrap;
}

.calendar-day {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 28px;
  height: 28px;
  margin: 1px auto;
  border-radius: 6px;
  font-size: 12px;
  color: var(--el-text-color-primary);
}

.deadline-calendar :deep(.el-calendar-day:hover) .calendar-day:not(.is-current) {
  color: var(--el-color-primary);
  background: var(--el-color-primary-light-9);
}

.calendar-day.is-current {
  color: #fff;
  background: var(--el-color-primary);
}

.calendar-day.is-past {
  color: var(--el-text-color-placeholder);
  background: var(--el-bg-color-page);
}

.deadline-time-inputs {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  align-items: center;
  column-gap: 8px;
  margin-top: 12px;
}

.time-unit {
  display: grid;
  grid-template-columns: minmax(0, 1fr) auto;
  align-items: center;
  column-gap: 4px;
  min-width: 0;
}

.time-number {
  width: 100%;
  min-width: 0;
}

.time-number :deep(.el-input) {
  width: 100%;
}

.time-number :deep(.el-input__wrapper) {
  padding-left: 4px;
  padding-right: 18px;
}

.time-number :deep(.el-input__inner) {
  text-align: center;
  font-size: 14px;
  font-weight: 500;
}

.time-number :deep(.el-input-number__increase),
.time-number :deep(.el-input-number__decrease) {
  width: 16px;
}

.time-label {
  flex: 0 0 auto;
  color: var(--el-text-color-regular);
  font-size: 12px;
  margin-left: 3px;
}

.deadline-preview {
  margin-top: 8px;
  color: var(--el-text-color-regular);
  font-size: 12px;
  text-align: right;
}
</style>
