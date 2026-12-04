<template>
  <div class="timeline-panel">
    <el-card class="reward-card" shadow="never">
      <div class="reward-card-shell">
        <span class="reward-card-bg-icons" aria-hidden="true">
          <el-icon><Coin /></el-icon>
          <el-icon><Coin /></el-icon>
          <el-icon><Coin /></el-icon>
        </span>
        <div class="reward-card-label">报酬</div>
        <div v-if="detail.rewardType === 'PAID'" class="reward-card-value">
          {{ detail.rewardAmount }}
        </div>
        <div v-else class="reward-card-value reward-card-value--free">无</div>
      </div>
    </el-card>

    <div class="status-banner timeline-status" :class="'status-' + detail.status">
      <div class="banner-left">
        <el-icon class="status-icon">
          <CircleCloseFilled v-if="detail.status === 'CANCELLED'" />
          <CircleCheckFilled v-else-if="detail.status === 'COMPLETED'" />
          <Promotion v-else-if="detail.status === 'IN_PROGRESS'" />
          <Clock v-else />
        </el-icon>
        <span class="status-text">{{ statusLabel }}</span>
      </div>
    </div>

    <!-- 时间线 -->
    <el-card class="timeline-card" shadow="never">
      <div class="timeline" :class="['timeline-status-' + detail.status, { 'is-cancelled': detail.status === 'CANCELLED' }]">
        <div class="timeline-item cancelled reverse" :class="{ active: detail.status === 'CANCELLED' }">
          <div class="timeline-dot"></div>
          <div class="timeline-line timeline-line--reverse timeline-line--dashed"></div>
          <div class="timeline-content">
            <span class="timeline-title">已取消</span>
            <span v-if="detail.status === 'WAITING_ACCEPT' && detail.acceptDeadline" class="timeline-time timeline-time--danger">
              {{ formatDateTime(detail.acceptDeadline) }}<br>
              自动取消
            </span>
          </div>
        </div>
        <div class="timeline-item" :class="{ active: detail.createdAt }">
          <div class="timeline-dot"></div>
          <div class="timeline-line"></div>
          <div class="timeline-content">
            <span class="timeline-title">发布代取</span>
            <span class="timeline-time">{{ formatDateTime(detail.createdAt) }}</span>
          </div>
        </div>
        <div class="timeline-item" :class="{ active: detail.acceptedAt }">
          <div class="timeline-dot"></div>
          <div class="timeline-line"></div>
          <div class="timeline-content">
            <span class="timeline-title">进行中</span>
            <span class="timeline-time">{{ detail.acceptedAt ? formatDateTime(detail.acceptedAt) : '未开始' }}</span>
          </div>
        </div>
        <div class="timeline-item" :class="{ active: detail.completedAt }">
          <div class="timeline-dot"></div>
          <div class="timeline-content">
            <span class="timeline-title">已完成</span>
            <span class="timeline-time">{{ detail.completedAt ? formatDateTime(detail.completedAt) : '未完成' }}</span>
          </div>
        </div>
      </div>
    </el-card>
  </div>

  <el-card class="campus-card" shadow="never">
    <div class="campus-card-content">
      <el-icon class="campus-icon">
        <OfficeBuilding v-if="detail.campus === 'GULOU'" />
        <School v-else-if="detail.campus === 'XIANLIN'" />
        <Guide v-else-if="detail.campus === 'SUZHOU'" />
        <Place v-else-if="detail.campus === 'PUKOU'" />
        <Location v-else />
      </el-icon>
      <div class="campus-info">
        <span class="campus-label">校区</span>
        <span class="campus-value">{{ campusLabels[detail.campus] }}</span>
      </div>
    </div>
  </el-card>

  <el-card v-click-outside="closeRouteStops" class="route-card" shadow="never">
    <div class="route-card-content">
      <div
          class="route-stop route-stop--pickup"
          :class="{ 'route-stop--expanded': expandedRouteStops.delivery }"
          role="button"
          tabindex="0"
          :aria-expanded="expandedRouteStops.delivery"
          @click.stop="toggleRouteStop('delivery')"
          @keydown.enter.prevent="toggleRouteStop('delivery')"
          @keydown.space.prevent="toggleRouteStop('delivery')"
      >
        <el-icon class="route-icon"><MapLocation /></el-icon>
        <div class="route-info">
          <span class="route-label">送达地点</span>
          <span class="route-value">{{ detail.deliveryLocation }}</span>
        </div>
        <el-icon class="route-toggle-icon"><ArrowDown /></el-icon>
      </div>
      <svg class="route-curve" viewBox="0 0 128 320" preserveAspectRatio="none" aria-hidden="true">
        <path
            d="M 21 0
               C 96 34, 118 76, 52 104
               C -18 134, 10 38, 76 70
               C 150 106, 72 178, 24 166
               C -18 156, 12 236, 82 216
               C 128 202, 94 292, 21 320"
        />
      </svg>
      <div
          class="route-stop route-stop--delivery"
          :class="{ 'route-stop--expanded': expandedRouteStops.pickup }"
          role="button"
          tabindex="0"
          :aria-expanded="expandedRouteStops.pickup"
          @click.stop="toggleRouteStop('pickup')"
          @keydown.enter.prevent="toggleRouteStop('pickup')"
          @keydown.space.prevent="toggleRouteStop('pickup')"
      >
        <el-icon class="route-icon"><Promotion /></el-icon>
        <div class="route-info">
          <span class="route-label">取件地点</span>
          <span class="route-value">{{ detail.pickupLocation }}</span>
        </div>
        <el-icon class="route-toggle-icon"><ArrowDown /></el-icon>
      </div>
    </div>
  </el-card>

</template>

<script setup lang="ts">
import { ArrowDown, CircleCheckFilled, CircleCloseFilled, Clock, Coin, Guide, Location, MapLocation, OfficeBuilding, Place, Promotion, School } from '@element-plus/icons-vue'
import { campusLabels, pickupStatusLabels } from '@/utils/pickup'
import { formatDateTime } from '@/utils/date'
import type { Schema } from '@/api/types'
import { reactive, computed, watch } from 'vue'
import { ClickOutside as vClickOutside } from 'element-plus'
const props = defineProps<{ detail: Schema<'PickupRequestDetail'> }>()
const detail = computed(() => props.detail)
const expandedRouteStops = reactive({ delivery: false, pickup: false })



const statusLabel = computed(() => detail.value ? pickupStatusLabels[detail.value.status] : '')

function toggleRouteStop(type: keyof typeof expandedRouteStops) {
  const shouldExpand = !expandedRouteStops[type]
  expandedRouteStops.delivery = false
  expandedRouteStops.pickup = false
  expandedRouteStops[type] = shouldExpand
}

watch(detail, () => closeRouteStops())

function closeRouteStops() {
  expandedRouteStops.delivery = false
  expandedRouteStops.pickup = false
}


</script>

<style scoped>
.status-banner {
  margin-top: 16px;
  padding: 20px 24px;
  border-radius: 12px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  color: #fff;
}

.status-WAITING_ACCEPT { background: var(--el-color-primary); }

.status-IN_PROGRESS { background: var(--el-color-warning); }

.status-COMPLETED { background: var(--el-color-success); }

.status-CANCELLED { background: var(--el-color-danger); }

.banner-left {
  display: flex;
  align-items: center;
  gap: 10px;
}

.status-icon {
  font-size: 24px;
}

.status-text {
  font-size: 20px;
  font-weight: 600;
}

.cancel-reason {
  font-size: 14px;
  opacity: 0.9;
}

.timeline-status {
  align-items: flex-start;
  flex-direction: column;
  gap: 6px;
  justify-content: center;
  margin: 0 0 10px;
  padding: 10px 12px;
  border-radius: 8px;
  min-height: 40px;
  overflow: hidden;
}

.timeline-status .banner-left {
  align-items: flex-start;
  gap: 8px;
  min-width: 0;
}

.timeline-status .status-icon {
  font-size: 22px;
  line-height: 1;
}

.timeline-status .status-text {
  font-size: 16px;
  font-weight: 700;
  line-height: 1.2;
  max-width: 132px;
  opacity: 1;
  overflow: hidden;
  white-space: nowrap;
}

.timeline-status .cancel-reason {
  flex-basis: 100%;
  font-size: 12px;
  line-height: 1.4;
  max-height: 0;
  opacity: 0;
  overflow: hidden;
  transition: max-height 0.2s ease, opacity 0.15s ease;
}

.timeline-panel {
  position: fixed;
  top: 96px;
  bottom: 32px;
  left: max(16px, calc((100vw - 800px) / 2 - 204px));
  width: 180px;
  z-index: 8;
  display: flex;
  flex-direction: column;
  min-height: 0;
}

.reward-card {
  flex: 0 0 88px;
  height: 88px;
  width: 100%;
  margin-bottom: 10px;
  border-color: var(--el-color-warning-light-7);
  background: var(--el-color-warning-light-9);
  overflow: hidden;
}

.reward-card :deep(.el-card__body) {
  height: 100%;
  box-sizing: border-box;
  padding: 12px 16px;
}

.reward-card-shell {
  position: relative;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 6px;
  height: 100%;
  min-height: 0;
  min-width: 0;
}

.reward-card-bg-icons {
  position: absolute;
  left: 50%;
  bottom: -12px;
  display: inline-flex;
  align-items: center;
  transform: translateX(-50%);
  color: var(--el-color-warning);
  opacity: 0.13;
  pointer-events: none;
}

.reward-card-bg-icons .el-icon {
  margin-left: -18px;
  font-size: 70px;
}

.reward-card-bg-icons .el-icon:first-child {
  margin-left: 0;
}

.reward-card-label {
  position: relative;
  z-index: 1;
  color: var(--el-color-warning);
  font-size: 12px;
  font-weight: 600;
  line-height: 1;
  text-align: center;
}

.reward-card-value {
  position: relative;
  z-index: 1;
  max-width: 100%;
  overflow: hidden;
  color: var(--el-color-warning);
  font-size: 40px;
  font-weight: 800;
  font-variant-numeric: tabular-nums;
  line-height: 1;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.reward-card-value--free {
  font-size: 34px;
  color: var(--el-color-warning);
}

.campus-card {
  position: fixed;
  top: 96px;
  right: max(16px, calc((100vw - 800px) / 2 - 216px));
  width: 192px;
  z-index: 8;
}

.campus-card :deep(.el-card__body) {
  padding: 20px;
}

.campus-card-content {
  display: flex;
  align-items: center;
  gap: 14px;
}

.campus-icon {
  flex: 0 0 auto;
  width: 48px;
  height: 48px;
  border-radius: 8px;
  background: var(--el-color-primary-light-9);
  color: var(--el-color-primary);
  font-size: 28px;
}

.campus-info {
  display: flex;
  flex-direction: column;
  gap: 3px;
  min-width: 0;
}

.campus-label {
  font-size: 13px;
  color: var(--el-text-color-secondary);
}

.campus-value {
  color: var(--el-text-color-primary);
  font-size: 18px;
  font-weight: 600;
  white-space: nowrap;
}

.route-card {
  position: fixed;
  right: max(16px, calc((100vw - 800px) / 2 - 216px));
  top: 204px;
  bottom: 32px;
  width: 192px;
  z-index: 8;
  overflow: visible;
}

.route-card :deep(.el-card__body) {
  height: 100%;
  padding: 20px;
  box-sizing: border-box;
  overflow: visible;
}

.route-card-content {
  position: relative;
  display: flex;
  flex-direction: column;
  justify-content: space-between;
  min-height: 260px;
  height: 100%;
}

.route-stop {
  position: relative;
  z-index: 1;
  display: flex;
  align-items: flex-start;
  gap: 12px;
  min-width: 0;
  width: 100%;
  max-height: 82px;
  margin: -8px;
  padding: 8px;
  border-radius: 8px;
  background: transparent;
  box-sizing: border-box;
  cursor: pointer;
  overflow: hidden;
  transition:
      width 0.78s cubic-bezier(0.22, 1, 0.36, 1),
      max-height 0.78s cubic-bezier(0.22, 1, 0.36, 1),
      min-height 0.78s cubic-bezier(0.22, 1, 0.36, 1),
      padding 0.78s cubic-bezier(0.22, 1, 0.36, 1),
      background-color 0.22s ease,
      box-shadow 0.22s ease,
      transform 0.78s cubic-bezier(0.22, 1, 0.36, 1);
}

.route-stop:not(.route-stop--expanded):hover,
.route-stop:not(.route-stop--expanded):focus-visible {
  background: transparent;
}

.route-stop:focus-visible {
  outline: 2px solid var(--el-color-primary);
  outline-offset: 2px;
}

.route-stop--expanded {
  z-index: 3;
  width: 304px;
  min-height: 132px;
  max-height: 320px;
  padding: 14px 34px 16px 16px;
  background: #fff;
  box-shadow: var(--app-shadow-raised);
  transform: translateX(-112px);
}

.route-icon {
  position: relative;
  z-index: 1;
  flex: 0 0 auto;
  width: 42px;
  height: 42px;
  border-radius: 8px;
  background: var(--app-accent-soft);
  color: var(--app-accent);
  font-size: 24px;
}

.route-stop--delivery .route-icon {
  background: var(--el-color-primary-light-9);
  color: var(--el-color-primary);
}

.route-info {
  display: flex;
  flex-direction: column;
  gap: 4px;
  flex: 1 1 auto;
  min-width: 0;
}

.route-label {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.route-value {
  display: -webkit-box;
  max-height: 43.5px;
  overflow: hidden;
  color: var(--el-text-color-primary);
  font-size: 15px;
  font-weight: 600;
  line-height: 1.45;
  text-overflow: ellipsis;
  word-break: break-word;
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 2;
  transition: max-height 0.78s cubic-bezier(0.22, 1, 0.36, 1);
}

.route-stop--expanded .route-value {
  max-height: 232px;
  -webkit-line-clamp: unset;
}

.route-toggle-icon {
  position: absolute;
  top: 10px;
  right: 8px;
  color: var(--el-text-color-placeholder);
  font-size: 14px;
  transition:
      color 0.22s ease,
      transform 0.78s cubic-bezier(0.22, 1, 0.36, 1);
}

.route-stop:hover .route-toggle-icon,
.route-stop:focus-visible .route-toggle-icon,
.route-stop--expanded .route-toggle-icon {
  color: var(--el-color-primary);
}

.route-stop--expanded .route-toggle-icon {
  transform: rotate(180deg);
}

.route-curve {
  position: absolute;
  left: 0;
  top: 42px;
  width: 128px;
  height: calc(100% - 84px);
  pointer-events: none;
}

.route-curve path {
  fill: none;
  stroke: var(--el-text-color-placeholder);
  stroke-width: 2;
  stroke-dasharray: 6 6;
  stroke-linecap: round;
}

.timeline-card {
  width: 100%;
  flex: 1 1 auto;
  min-height: 260px;
  overflow: hidden;
}

.timeline-card :deep(.el-card__body) {
  height: 100%;
  box-sizing: border-box;
  padding: 14px 14px;
}

.timeline {
  display: flex;
  flex-direction: column;
  justify-content: flex-start;
  min-height: 0;
  height: 100%;
}

.timeline-item {
  flex: 1 1 0;
  display: flex;
  align-items: flex-start;
  gap: 12px;
  position: relative;
  min-height: 64px;
  padding-bottom: 0;
}

.timeline-item:last-child {
  flex: 0 0 auto;
  min-height: 0;
  padding-bottom: 0;
}

.timeline-dot {
  width: 12px;
  height: 12px;
  border-radius: 50%;
  background: var(--el-border-color);
  flex-shrink: 0;
  margin-top: 4px;
  z-index: 1;
}

.timeline-item.active .timeline-dot {
  background: var(--el-color-primary);
  box-shadow: 0 0 0 3px var(--app-focus-ring);
}

.timeline.timeline-status-IN_PROGRESS .timeline-item.active:not(.cancelled) .timeline-dot {
  background: var(--el-color-warning);
  box-shadow: 0 0 0 3px var(--el-color-warning-light-8);
}

.timeline.timeline-status-COMPLETED .timeline-item.active:not(.cancelled) .timeline-dot {
  background: var(--el-color-success);
  box-shadow: 0 0 0 3px var(--el-color-success-light-8);
}

.timeline-item.cancelled.active .timeline-dot {
  background: var(--el-color-danger);
  box-shadow: 0 0 0 3px var(--el-color-danger-light-8);
}

.timeline-line {
  position: absolute;
  left: 5px;
  top: 16px;
  width: 2px;
  height: calc(100% - 10px);
  background: var(--el-border-color);
}

.timeline-item.active .timeline-line {
  background: var(--el-color-primary);
}

.timeline.timeline-status-IN_PROGRESS .timeline-item.active:not(.cancelled) .timeline-line {
  background: var(--el-color-warning);
}

.timeline.timeline-status-COMPLETED .timeline-item.active:not(.cancelled) .timeline-line {
  background: var(--el-color-success);
}

.timeline.is-cancelled .timeline-item:not(.cancelled) .timeline-line {
  background: var(--el-border-color);
}

.timeline.is-cancelled .timeline-item:not(.cancelled).active .timeline-dot {
  background: var(--el-color-danger);
  box-shadow: 0 0 0 3px var(--el-color-danger-light-8);
}

.timeline-item.cancelled .timeline-line {
  background: var(--el-color-danger);
}

.timeline-item.cancelled.active .timeline-line--dashed {
  width: 2px;
  border-left: 0;
  background: var(--el-color-danger) !important;
}

.timeline-line--reverse {
  background: var(--el-border-color) !important;
}

.timeline-line--dashed {
  width: 0;
  border-left: 2px dashed var(--el-border-color);
  background: transparent !important;
}

.timeline-item.reverse {
  padding-bottom: 0;
}

.timeline-item.reverse .timeline-line {
  top: 16px;
  height: calc(100% - 12px);
}

.timeline-content {
  display: flex;
  flex-direction: column;
  gap: 2px;
  flex: 0 0 130px;
  max-width: 130px;
  overflow: hidden;
}

.timeline-title {
  font-size: 14px;
  font-weight: 500;
  color: var(--el-text-color-primary);
  white-space: nowrap;
}

.timeline-item:not(.active) .timeline-title {
  color: var(--el-text-color-placeholder);
}

.timeline-time {
  font-size: 13px;
  color: var(--el-text-color-secondary);
  line-height: 1.35;
}

.timeline-time--danger {
  color: var(--el-color-danger);
}

@media (max-width: 1180px) {
.timeline-panel,
  .campus-card,
  .route-card {
    position: static;
    width: 100%;
    margin-bottom: 16px;
  }

.timeline-panel {
    bottom: auto;
    display: block;
  }

.timeline-status {
    align-items: flex-start;
    gap: 6px;
    margin-bottom: 10px;
  }

.reward-card :deep(.el-card__body) {
    padding: 12px 16px;
  }

.reward-card-value {
    max-width: none;
  }

.timeline-status .banner-left {
    align-items: flex-start;
    gap: 8px;
  }

.timeline-status .status-text {
    max-width: none;
    opacity: 1;
  }

.timeline-status .cancel-reason {
    max-height: 48px;
    opacity: 1;
  }

.route-stop--expanded {
    width: 100%;
    transform: none;
  }

.timeline-card :deep(.el-card__body) {
    height: auto;
    padding: 14px 14px;
  }

.timeline-card {
    height: auto;
  }

.timeline {
    min-height: 260px;
    height: auto;
  }

.timeline-item {
    flex: 0 0 auto;
    gap: 12px;
    min-height: 0;
    padding-bottom: 24px;
  }

.timeline-item:last-child {
    padding-bottom: 0;
  }

.timeline-item.reverse {
    padding-bottom: 28px;
  }

.timeline-item.reverse .timeline-line {
    height: calc(100% - 6px);
  }

.timeline-content {
    flex: 1 1 auto;
    max-width: none;
  }
}

@media (max-width: 640px) {
.status-banner {
    align-items: flex-start;
    gap: 12px;
    flex-direction: column;
  }
}
</style>
