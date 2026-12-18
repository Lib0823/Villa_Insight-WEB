<script setup lang="ts">
import type { Recommendation } from '@/api/types';
import { formatManwon, formatNumber, formatRatio } from '@/utils/format';

defineProps<{ items: Recommendation[] }>();
defineEmits<{ select: [admCd: string] }>();
</script>

<template>
  <ol class="rec">
    <li v-for="r in items" :key="r.admCd" @click="$emit('select', r.admCd)">
      <div class="row" style="justify-content: space-between">
        <div>
          <b>{{ r.rank }}. {{ r.sggNm }} {{ r.admNm }}</b>
          <div class="muted small">강점: {{ r.strengths.join(' · ') }}</div>
        </div>
        <div style="text-align: right">
          <div class="score">{{ formatNumber(r.total) }}</div>
          <div class="muted small">{{ formatManwon(r.medianPrice) }} · {{ formatRatio(r.medianPriceRatio) }}</div>
        </div>
      </div>
    </li>
  </ol>
</template>

<style scoped>
.rec {
  list-style: none;
  padding: 0;
  margin: 0;
}

li {
  padding: 10px 4px;
  border-bottom: 1px solid var(--border);
  cursor: pointer;
}

li:hover {
  background: var(--accent-soft);
}

.score {
  font-size: 18px;
  font-weight: 700;
}
</style>
