<template>
  <div class="pickup-hall">
    <div class="hall-toolbar">
      <div class="filter-bar">
        <el-select
            v-model="filters.campus"
            placeholder="选择校区"
            clearable
            style="width: 160px"
        >
          <el-option label="全部校区" value="" />
          <el-option v-for="option in campusOptions" :key="option.value" v-bind="option" />
        </el-select>
        <el-select
            v-model="filters.rewardType"
            placeholder="报酬类型"
            clearable
            style="width: 150px"
        >
          <el-option label="全部" value="" />
          <el-option label="有报酬" value="PAID" />
          <el-option label="无报酬" value="UNPAID" />
        </el-select>
        <el-button type="primary" @click="onFilterChange">搜索</el-button>
      </div>
    </div>

    <div v-loading="loading" class="pickup-list">
      <el-empty v-if="!loading && list.length === 0" description="暂无代取请求" />
      <el-card
          v-for="item in list"
          :key="item.pickupId"
          class="pickup-card"
          shadow="hover"
          @click="goDetail(item.pickupId)"
      >
        <div class="card-header">
          <div class="card-tags">
            <el-tag :type="item.rewardType === 'PAID' ? 'success' : 'info'" size="small">
              {{ item.rewardType === 'PAID' ? '有报酬' : '无报酬' }}
            </el-tag>
          </div>
          <span v-if="item.rewardType === 'PAID' && item.rewardAmount" class="reward-amount">
            {{ item.rewardAmount }} 积分
          </span>
        </div>
        <div class="card-body">
          <div class="location-row">
            <el-icon><Location /></el-icon>
            <span>{{ campusLabels[item.campus] }} - {{ item.pickupLocation }}</span>
          </div>
          <div class="location-row">
            <el-icon><Promotion /></el-icon>
            <span>{{ item.deliveryLocation }}</span>
          </div>
          <!-- 物品描述预览 -->
          <div class="desc-preview" v-if="item.itemDescriptionPreview">
            {{ item.itemDescriptionPreview }}
          </div>
          <!-- 接单截止时间 -->
          <div v-if="item.acceptDeadline" class="deadline-row">
            <el-icon><Clock /></el-icon>
            <span>接单截止：{{ formatTime(item.acceptDeadline) }}</span>
          </div>
        </div>
        <div class="card-footer">
          <span class="publisher" @click.stop="goUserProfile(item.publisher?.userId)">
            <el-icon><User /></el-icon>
            {{ item.publisher?.nickname || '匿名用户' }}
          </span>
          <span class="time">{{ formatTime(item.createdAt) }}</span>
        </div>
      </el-card>
    </div>

    <div ref="loadMoreSentinel" class="load-more-wrapper">
      <span v-if="loading && list.length > 0" class="load-more-text">加载中...</span>
      <span v-else-if="hasMore && list.length > 0" class="load-more-text">继续下滑加载更多</span>
      <span v-else-if="list.length > 0" class="no-more-text">没有更多了</span>
    </div>

    <button
        v-show="showBackTop"
        class="back-top-button"
        type="button"
        aria-label="回到顶部"
        @click="scrollToTop"
    >
      <el-icon class="back-top-icon"><CaretTop /></el-icon>
      <span class="back-top-text">顶部</span>
    </button>
  </div>
</template>

<script setup lang="ts">
import { CaretTop, Clock, Location, Promotion, User } from '@element-plus/icons-vue'
import { campusLabels, campusOptions } from '@/utils/pickup'
import { formatRelativeTime } from '@/utils/date'
import type { Schema, Query, Campus, RewardType } from '@/api/types'

import { ref, reactive, onMounted, onUnmounted, nextTick } from 'vue'
import { useRouter } from 'vue-router'
import { getPickupList } from '@/api/pickup'

const router = useRouter()
const loading = ref(false)
const list = ref<Schema<'PickupRequestSummary'>[]>([])
const loadMoreSentinel = ref<HTMLElement>()
const showBackTop = ref(false)

const filters = reactive<{ campus: Campus | ''; rewardType: RewardType | '' }>({
  campus: '',
  rewardType: ''
})

const page = ref(1)
const pageSize = 20
const hasMore = ref(true)
let loadMoreObserver: IntersectionObserver | null = null
let listRequest = 0
const backTopVisibleOffset = () => Math.max(900, window.innerHeight * 1.25)


const formatTime = (value: string | null | undefined) => formatRelativeTime(value, { shortDate: true })

function onFilterChange() {
  page.value = 1
  hasMore.value = true
  list.value = []
  loadList()
}

async function loadList(append = false) {
  if (append && loading.value) return
  const request = ++listRequest
  const requestedPage = append ? page.value + 1 : 1
  loading.value = true
  let loaded = false
  const scrollYBeforeAppend = append && typeof window !== 'undefined' ? window.scrollY : null
  try {
    const params: Query<'hall'> = {
      page: requestedPage,
      pageSize
    }
    if (filters.campus) params.campus = filters.campus
    if (filters.rewardType) params.rewardType = filters.rewardType
    const res = await getPickupList(params)
    if (request !== listRequest) return
    const fetched = res?.list || []
    if (append) {
      list.value.push(...fetched)
      await nextTick()
      if (request !== listRequest) return
      if (scrollYBeforeAppend !== null && Math.abs(window.scrollY - scrollYBeforeAppend) > 1) {
        window.scrollTo({
          top: scrollYBeforeAppend,
          behavior: 'auto'
        })
      }
    } else {
      list.value = fetched
    }
    page.value = requestedPage
    hasMore.value = fetched.length >= pageSize
    loaded = true
  } catch {
    // error handled by interceptor
  } finally {
    if (request === listRequest) {
      loading.value = false
      if (loaded && !append) await maybeLoadMoreWhenVisible()
    }
  }
}

function loadMore() {
  if (loading.value || !hasMore.value) return
  loadList(true)
}

function isSentinelVisible() {
  if (!loadMoreSentinel.value || typeof window === 'undefined') return false
  const rect = loadMoreSentinel.value.getBoundingClientRect()
  return rect.top <= window.innerHeight + 240
}

async function maybeLoadMoreWhenVisible() {
  await nextTick()
  if (hasMore.value && !loading.value && isSentinelVisible()) {
    loadMore()
  }
}

function setupAutoLoadMore() {
  if (typeof window === 'undefined' || !('IntersectionObserver' in window) || !loadMoreSentinel.value) return
  loadMoreObserver = new IntersectionObserver((entries) => {
    if (entries.some((entry) => entry.isIntersecting)) {
      loadMore()
    }
  }, {
    rootMargin: '240px 0px'
  })
  loadMoreObserver.observe(loadMoreSentinel.value)
}

function goDetail(id: string) {
  router.push(`/pickup/${id}`)
}

function goUserProfile(userId: string) {
  if (userId) {
    router.push(`/user/${userId}`)
  }
}

function updateBackTopVisible() {
  showBackTop.value = window.scrollY > backTopVisibleOffset()
}

function scrollToTop() {
  window.scrollTo({
    top: 0,
    behavior: 'smooth'
  })
}

onMounted(() => {
  setupAutoLoadMore()
  updateBackTopVisible()
  window.addEventListener('scroll', updateBackTopVisible, { passive: true })
  loadList()
})

onUnmounted(() => {
  listRequest++
  if (loadMoreObserver) {
    loadMoreObserver.disconnect()
    loadMoreObserver = null
  }
  window.removeEventListener('scroll', updateBackTopVisible)
})
</script>

<style scoped>
.pickup-hall {
  padding: 0;
}

.hall-toolbar {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 16px;
  margin-bottom: 20px;
  flex-wrap: wrap;
}

.filter-bar {
  display: flex;
  gap: 12px;
  justify-content: flex-end;
  flex-wrap: wrap;
}

.pickup-list {
  --pickup-card-height: 220px;
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  grid-auto-rows: var(--pickup-card-height);
  gap: 16px;
  min-height: 200px;
  align-items: stretch;
}

.pickup-card {
  cursor: pointer;
  transition: transform 0.2s;
  min-width: 0;
  height: 100%;
}

.pickup-card :deep(.el-card__body) {
  height: 100%;
  box-sizing: border-box;
  display: flex;
  flex-direction: column;
}

.pickup-card:hover {
  transform: translateY(-2px);
}

@media (max-width: 900px) {
  .pickup-list {
    --pickup-card-height: 212px;
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 600px) {
  .hall-toolbar,
  .filter-bar {
    justify-content: flex-start;
  }

  .pickup-list {
    --pickup-card-height: 204px;
    grid-template-columns: 1fr;
  }
}

.card-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 12px;
}

.card-tags {
  display: flex;
  gap: 8px;
  align-items: center;
}

.reward-amount {
  font-size: 18px;
  font-weight: bold;
  color: var(--el-color-warning);
}

.card-body {
  margin-bottom: 12px;
  flex: 1;
  min-height: 0;
}

.location-row {
  display: flex;
  align-items: center;
  gap: 6px;
  margin-bottom: 6px;
  color: var(--el-text-color-regular);
  font-size: 14px;
  min-width: 0;
}

.location-row span {
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.desc-preview {
  font-size: 14px;
  color: var(--el-text-color-primary);
  margin-top: 8px;
  margin-bottom: 8px;
  line-height: 1.5;
  word-break: break-word;
  display: -webkit-box;
  overflow: hidden;
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 2;
  min-height: 42px;
}

.deadline-row {
  display: flex;
  align-items: center;
  gap: 6px;
  margin-top: 6px;
  color: var(--el-color-warning);
  font-size: 13px;
  min-width: 0;
}

.deadline-row span {
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.card-footer {
  display: flex;
  justify-content: space-between;
  align-items: center;
  color: var(--el-text-color-secondary);
  font-size: 13px;
  gap: 10px;
  min-width: 0;
}

.publisher {
  display: flex;
  align-items: center;
  gap: 4px;
  cursor: pointer;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.publisher:hover {
  color: var(--el-color-primary);
}

.time {
  flex: 0 0 auto;
  white-space: nowrap;
}

.load-more-wrapper {
  display: flex;
  justify-content: center;
  margin-top: 24px;
  padding: 16px 0;
}

.no-more-text {
  color: var(--el-text-color-secondary);
  font-size: 14px;
}

.load-more-text {
  color: var(--el-text-color-regular);
  font-size: 14px;
}

.back-top-button {
  position: fixed;
  right: max(12px, calc((100vw - 1200px) / 2 - 52px));
  bottom: 28px;
  z-index: 2500;
  width: 42px;
  min-height: 48px;
  border: none;
  border-radius: 8px;
  background: rgba(255, 255, 255, 0.92);
  color: var(--el-text-color-regular);
  box-shadow: var(--app-shadow-raised);
  cursor: pointer;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 3px;
  line-height: 1;
  padding: 3px 2px;
  transition: color 0.18s ease, box-shadow 0.18s ease, transform 0.18s ease;
}

.back-top-button:hover {
  color: var(--el-color-primary);
  box-shadow: var(--app-shadow-raised);
  transform: translateY(-2px);
}

.back-top-button:focus-visible {
  outline: 2px solid var(--el-color-primary);
  outline-offset: 3px;
}

.back-top-icon {
  width: 30px;
  height: 30px;
  font-size: 25px;
  display: flex;
  align-items: center;
  justify-content: center;
}

.back-top-text {
  font-size: 12px;
  line-height: 14px;
  color: inherit;
}

@media (max-width: 600px) {
  .back-top-button {
    right: 12px;
    bottom: 20px;
  }
}
</style>
