<script setup lang="ts">
import type { AreaSummary } from '@/api/types';
import { formatManwon, formatNumber, formatPercent, formatRatio } from '@/utils/format';

defineProps<{ summary: AreaSummary | null }>();
</script>

<template>
  <div class="strip" v-if="summary">
    <div class="name">{{ summary.name }}</div>
    <div><span class="muted">인구</span> {{ formatNumber(summary.population) }}</div>
    <div>
      <span class="muted">1인 가구</span>
      {{ summary.singleRatio === null ? '-' : formatPercent(summary.singleRatio * 100, 0) }}
    </div>
    <div><span class="muted">중위 매매가</span> {{ formatManwon(summary.medianPrice) }}</div>
    <div><span class="muted">공시가 배수</span> {{ formatRatio(summary.medianPriceRatio) }}</div>
    <div><span class="muted">매물</span> {{ summary.listingCount }}</div>
    <div><span class="muted">정비구역</span> {{ summary.zoneCount }}</div>
  </div>
</template>

<style scoped>
.strip {
  display: flex;
  flex-wrap: wrap;
  gap: 6px 18px;
  font-size: 13px;
  align-items: center;
}

.name {
  font-weight: 600;
}
</style>
