<template>
  <div v-loading="loading" class="my-evaluations">
    <div class="rating-overview-shell">
      <div class="rating-overview">
        <RatingOverview role="publisher" :rating-summary="ratingSummary" variant="history" />
        <RatingOverview role="acceptor" :rating-summary="ratingSummary" variant="history" />
      </div>
    </div>

    <EvaluationHistory v-model:page="pagination.page" :page-size="pagination.pageSize"
                       :total="pagination.total" :evaluations="evaluations" :loading="evalLoading"
                       variant="history" />
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import type { Schema } from '@/api/types'
import { getUserEvaluations, getUserProfile } from '@/api/user'
import { useUserStore } from '@/store/user'
import { usePagedList } from '@/composables/usePagedList'
import RatingOverview from '@/components/RatingOverview.vue'
import EvaluationHistory from '@/components/EvaluationHistory.vue'

const userStore = useUserStore()
const loading = ref(false)
const ratingSummary = ref<Schema<'RatingSummary'> | null>(null)
const { list: evaluations, loading: evalLoading, pagination, loadList } = usePagedList(page => {
  const userId = userStore.userInfo?.userId
  return userId ? getUserEvaluations(userId, page) : Promise.resolve({ list: [], total: 0 })
})

onMounted(async () => {
  if (!userStore.userInfo) await userStore.fetchUserInfo()
  const userId = userStore.userInfo?.userId
  if (!userId) return
  void loadList()
  loading.value = true
  try {
    ratingSummary.value = (await getUserProfile(userId, true)).ratingSummary
  } catch {
    // The API client presents request errors.
  } finally {
    loading.value = false
  }
})
</script>

<style scoped>
.my-evaluations {
  max-width: 980px;
  margin: 0 auto;
  scroll-padding-top: 84px;
}

.rating-overview-shell {
  margin-bottom: 20px;
}

.rating-overview {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 20px;
  align-items: stretch;
}

@media (max-width: 700px) {
  .rating-overview {
    grid-template-columns: 1fr;
    min-height: auto;
  }
}
</style>
