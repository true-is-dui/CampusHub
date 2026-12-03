<template>
  <div :class="['overview-item', `overview-item-${role}`, { 'overview-item--interactive': interactive, 'overview-item--history': variant === 'history' }]">
          <div class="overview-topline">
            <span class="overview-label">{{ role === 'publisher' ? '作为发布方' : '作为接单方' }}</span>
            <span class="overview-badge">
              <span class="thumb-icon" aria-hidden="true">
                <svg viewBox="0 0 24 24" focusable="false">
                  <path d="M7 21H4a2 2 0 0 1-2-2v-7a2 2 0 0 1 2-2h3v11Zm2 0V10.7l4.4-7.1c.4-.6 1.2-.8 1.8-.5 1.2.6 1.6 2 1.1 3.2L15 10h4.6c1.4 0 2.5 1.2 2.4 2.6l-.7 5.7A3 3 0 0 1 18.4 21H9Z" />
                </svg>
              </span>
              <span>好评</span>
            </span>
          </div>
          <div class="overview-rate-block">
            <span class="rate-label">好评率</span>
            <div class="rate-number-row">
              <strong>{{ formatRateNumber(summary.positiveRate) }}</strong>
              <span v-if="summary.positiveRate != null" class="rate-percent">%</span>
            </div>
          </div>
          <div class="overview-total">共收到 {{ summary.totalCount }} 条历史评价</div>
        </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import type { Schema } from '@/api/types'
const props = defineProps<{ role: 'publisher' | 'acceptor'; ratingSummary: Schema<'RatingSummary'> | null; interactive?: boolean; variant?: 'profile' | 'history' }>()
const summary = computed(() => props.ratingSummary?.[props.role === 'publisher' ? 'publisherRoleSummary' : 'acceptorRoleSummary'] ?? { totalCount: 0, positiveRate: null })
function formatRateNumber(rate: number | null) {
  return rate == null ? '暂无' : (rate * 100).toFixed(1)
}
</script>

<style scoped>
.overview-item {
  min-height: 232px;
  padding: 22px 24px;
  border-radius: 8px;
  border: none;
  color: #fff;
  overflow: hidden;
  position: relative;
  display: flex;
  flex-direction: column;
  justify-content: space-between;
  box-shadow: 0 18px 36px rgba(37, 48, 78, 0.14);
}

.overview-item::after {
  content: '';
  position: absolute;
  inset: auto -44px -58px auto;
  width: 160px;
  height: 160px;
  border-radius: 50%;
  background: rgba(255, 255, 255, 0.16);
}

.overview-item-publisher {
  grid-area: publisher;
  background: linear-gradient(135deg, #ff6f9f 0%, #ff9fbd 54%, #ffc0cf 100%);
}

.overview-item-acceptor {
  grid-area: acceptor;
  background: linear-gradient(135deg, #4f8cff 0%, #6db7ff 56%, #a5dcff 100%);
}

.overview-topline {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 14px;
  position: relative;
  z-index: 1;
}

.overview-label {
  font-size: 18px;
  line-height: 24px;
  font-weight: 700;
  color: rgba(255, 255, 255, 0.96);
}

.overview-badge {
  min-width: 68px;
  height: 30px;
  padding: 0 11px;
  border-radius: 999px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 5px;
  color: rgba(255, 255, 255, 0.94);
  background: rgba(255, 255, 255, 0.18);
  font-size: 13px;
  font-weight: 700;
  box-sizing: border-box;
  backdrop-filter: blur(6px);
}

.thumb-icon {
  width: 16px;
  height: 16px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex: 0 0 auto;
}

.thumb-icon svg {
  width: 100%;
  height: 100%;
  display: block;
  fill: currentColor;
}

.overview-rate-block {
  position: relative;
  z-index: 1;
  display: flex;
  flex-direction: column;
  align-items: flex-start;
}

.rate-label {
  font-size: 14px;
  line-height: 20px;
  color: rgba(255, 255, 255, 0.78);
  font-weight: 600;
}

.rate-number-row {
  margin-top: 8px;
  display: flex;
  align-items: flex-end;
  gap: 7px;
  min-height: 1em;
}

.overview-item strong {
  color: #fff;
  font-size: 58px;
  line-height: 1;
  font-weight: 800;
  letter-spacing: 0;
  font-variant-numeric: tabular-nums;
  text-shadow: 0 8px 22px rgba(118, 42, 72, 0.16);
}

.rate-percent {
  padding-bottom: 6px;
  color: rgba(255, 255, 255, 0.9);
  font-size: 28px;
  line-height: 1;
  font-weight: 800;
}

.overview-total {
  position: relative;
  z-index: 1;
  align-self: flex-end;
  color: rgba(255, 255, 255, 0.86);
  font-size: 13px;
  line-height: 18px;
  font-weight: 600;
}


.overview-item--interactive {
  cursor: pointer;
  transition: transform 0.18s ease, box-shadow 0.18s ease;
}

.overview-item--interactive:hover {
  transform: translateY(-2px);
  box-shadow: 0 20px 40px rgba(37, 48, 78, 0.18);
}

.overview-item--history {
  height: 360px;
  min-height: 0;
  padding: 28px 30px;
}

.overview-item--history::after {
  width: 170px;
  height: 170px;
}

.overview-item--history.overview-item-publisher {
  grid-area: auto;
}

.overview-item--history.overview-item-acceptor {
  grid-area: auto;
}

.overview-item--history .overview-topline {
  gap: 16px;
}

.overview-item--history .overview-label {
  font-size: 22px;
  line-height: 28px;
}

.overview-item--history .overview-badge {
  min-width: 72px;
  height: 32px;
  padding: 0 12px;
  font-size: 14px;
}

.overview-item--history .thumb-icon {
  width: 17px;
  height: 17px;
}

.overview-item--history .rate-label {
  font-size: 15px;
}

.overview-item--history .rate-number-row {
  gap: 8px;
}

.overview-item--history strong {
  font-size: 108px;
}

.overview-item--history .rate-percent {
  padding-bottom: 10px;
  font-size: 42px;
}

.overview-item--history .overview-total {
  font-size: 15px;
  line-height: 20px;
}

@media (max-width: 700px) {
  .overview-item--history {
    height: 230px;
    padding: 22px 24px;
  }
  .overview-item--history strong {
    font-size: 62px;
  }
}
</style>
