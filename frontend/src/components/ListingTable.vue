<script setup lang="ts">
import { RouterLink } from 'vue-router';
import type { ListingItem } from '@/api/types';
import { formatDate, formatManwon, formatNumber } from '@/utils/format';
import { useCompareStore } from '@/stores/compare';
import { toggleListingCompare } from '@/utils/compareActions';
import Icon from './ui/Icon.vue';

const compare = useCompareStore();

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
        <div class="right">
          <div class="price">{{ formatManwon(l.askingPrice) }}</div>
          <button
            v-if="l.exclusiveArea && l.askingPrice"
            class="cmp small"
            :class="{ soft: compare.hasListing(l.id) }"
            :title="compare.hasListing(l.id) ? '비교에서 빼기' : '매물 비교에 담기'"
            @click="toggleListingCompare(l.id, l.title)"
          >
            <Icon :name="compare.hasListing(l.id) ? 'check' : 'compare'" :size="12" /> {{ compare.hasListing(l.id) ? '비교 중' : '비교' }}
          </button>
        </div>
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

.right {
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  gap: 4px;
}

.cmp {
  padding: 2px 8px;
  font-size: 11px;
}

.price {
  font-weight: 600;
  white-space: nowrap;
}
</style>
