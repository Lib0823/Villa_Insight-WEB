<script setup lang="ts">
import { RouterLink } from 'vue-router';
import type { ListingItem } from '@/api/types';
import { formatDate, formatManwon, formatNumber } from '@/utils/format';

defineProps<{ listings: ListingItem[]; compact?: boolean }>();

const SOURCE_CLASS: Record<string, string> = { ONBID: '', TRADE: 'gray', LH: 'good', MANUAL: 'warn', CLIP: 'warn' };
</script>

<template>
  <div v-if="!listings.length" class="muted small">매물이 없습니다.</div>
  <ul class="list">
    <li v-for="l in listings" :key="l.id">
      <div class="row" style="justify-content: space-between; align-items: flex-start">
        <div>
          <span class="badge" :class="SOURCE_CLASS[l.source]">{{ l.sourceLabel }}</span>
          <span v-if="l.watched" title="관심 빌라"> ★</span>
          <div class="title">
            <RouterLink v-if="l.exclusiveArea && l.askingPrice" :to="`/listings/${l.id}`">{{ l.title }}</RouterLink>
            <a v-else-if="l.url" :href="l.url" target="_blank" rel="noopener">{{ l.title }} ↗</a>
            <span v-else>{{ l.title }}</span>
          </div>
          <div class="muted small" v-if="!compact">
            {{ l.exclusiveArea ? `${formatNumber(l.exclusiveArea, 1)}㎡` : '' }}
            {{ l.floor !== null ? `· ${l.floor}층` : '' }}
            {{ l.buildYear ? `· ${l.buildYear}년` : '' }}
            {{ l.closesAt ? `· 마감 ${formatDate(l.closesAt)}` : '' }}
          </div>
        </div>
        <div class="price">{{ formatManwon(l.askingPrice) }}</div>
      </div>
    </li>
  </ul>
</template>

<style scoped>
.list {
  list-style: none;
  padding: 0;
  margin: 0;
}

li {
  padding: 10px 0;
  border-bottom: 1px solid var(--border);
}

.title {
  margin-top: 2px;
}

.price {
  font-weight: 600;
  white-space: nowrap;
}
</style>
