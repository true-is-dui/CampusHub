<template>
  <el-form :model="form" :label-width="inline ? '48px' : '80px'" :class="{ 'inline-eval-form': inline }">
    <el-form-item label="评分" :required="!inline">
      <el-radio-group v-model="form.ratingLevel">
        <el-radio v-for="level in levels" :key="level" :value="level"
                  :class="inline ? ['eval-radio', 'eval-radio--' + level.toLowerCase()] : []">
          <RatingLevelLabel :level="level" />
        </el-radio>
      </el-radio-group>
    </el-form-item>
    <el-form-item :label="inline ? '评价' : '评价内容'">
      <el-input v-model="form.content" type="textarea" :rows="inline ? 3 : 4"
                placeholder="请输入评价内容（差评必填）" :maxlength="300" show-word-limit />
    </el-form-item>
    <div v-if="inline" class="eval-form-actions">
      <el-button type="primary" :loading="submitting" @click="submit">提交评价</el-button>
    </div>
    <el-form-item v-else>
      <el-button type="primary" :loading="submitting" @click="submit">提交评价</el-button>
      <el-button @click="emit('cancel')">取消</el-button>
    </el-form-item>
  </el-form>
</template>

<script setup lang="ts">
import { contentCharacter } from '@/utils/text'
import { reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import type { JsonBody } from '@/api/types'
import { submitEvaluation } from '@/api/pickup'
import RatingLevelLabel from '@/components/RatingLevelLabel.vue'

const props = defineProps<{ pickupId: string; inline?: boolean }>()
const emit = defineEmits<{ submitted: []; cancel: [] }>()
const levels = ['GOOD', 'NEUTRAL', 'BAD'] as const
const form = reactive<JsonBody<'submitEvaluation'>>({ ratingLevel: 'GOOD', content: '' })
const submitting = ref(false)

async function submit() {
  if (submitting.value) return
  if (form.ratingLevel === 'BAD' && !contentCharacter.test(form.content ?? '')) {
    ElMessage.warning('差评必须填写评价内容')
    return
  }
  submitting.value = true
  try {
    await submitEvaluation(props.pickupId, { ...form })
    ElMessage.success('评价成功')
    form.ratingLevel = 'GOOD'
    form.content = ''
    emit('submitted')
  } catch {
    // The request layer displays API errors.
  } finally {
    submitting.value = false
  }
}
</script>

<style scoped>
.inline-eval-form :deep(.el-form-item) {
  margin-bottom: 12px;
}

.inline-eval-form :deep(.eval-radio) {
  margin-right: 16px;
}

.inline-eval-form :deep(.eval-radio .el-radio__label) {
  display: inline-flex;
  align-items: center;
  color: inherit;
  font-weight: 600;
}

.inline-eval-form :deep(.eval-radio--good) {
  color: var(--el-color-success);
}

.inline-eval-form :deep(.eval-radio--neutral) {
  color: var(--el-color-warning);
}

.inline-eval-form :deep(.eval-radio--bad) {
  color: var(--el-color-danger);
}

.inline-eval-form :deep(.eval-radio--good .el-radio__input.is-checked .el-radio__inner) {
  border-color: var(--el-color-success);
  background: var(--el-color-success);
}

.inline-eval-form :deep(.eval-radio--neutral .el-radio__input.is-checked .el-radio__inner) {
  border-color: var(--el-color-warning);
  background: var(--el-color-warning);
}

.inline-eval-form :deep(.eval-radio--bad .el-radio__input.is-checked .el-radio__inner) {
  border-color: var(--el-color-danger);
  background: var(--el-color-danger);
}

.inline-eval-form :deep(.eval-radio--good .el-radio__input.is-checked + .el-radio__label) {
  color: var(--el-color-success);
}

.inline-eval-form :deep(.eval-radio--neutral .el-radio__input.is-checked + .el-radio__label) {
  color: var(--el-color-warning);
}

.inline-eval-form :deep(.eval-radio--bad .el-radio__input.is-checked + .el-radio__label) {
  color: var(--el-color-danger);
}

.eval-form-actions {
  display: flex;
  justify-content: flex-end;
}

</style>
