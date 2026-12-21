<script setup lang="ts">
import type { Recommendation } from '@/api/types';
import { formatManwon, formatNumber, formatRatio } from '@/utils/format';
import { GROUP_COLORS } from '@/utils/mapPalette';

/** 추천 순위 카드. 점수 막대 + 4그룹 구성 막대로 '왜 높은지'를 한눈에 보이게 한다. */
defineProps<{ items: Recommendation[]; selected?: string | null }>();
defineEmits<{ select: [admCd: string] }>();

const MAX_TOTAL = 1100;
const GROUPS = [
  { key: 'priceGroup', code: 'PRICE', label: '가격', max: 300 },
  { key: 'rentalGroup', code: 'RENTAL', label: '임대 수요', max: 300 },
  { key: 'locationGroup', code: 'LOCATION', label: '입지', max: 300 },
  { key: 'supplyGroup', code: 'SUPPLY', label: '공급·환금성', max: 200 },
] as const;

function segments(r: Recommendation) {
  return GROUPS.map((g) => ({ ...g, value: r[g.key], width: (r[g.key] / MAX_TOTAL) * 100 }));
}

function medal(rank: number) {
  return rank === 1 ? 'gold' : rank === 2 ? 'silver' : rank === 3 ? 'bronze' : '';
}
</script>

<template>
  <div class="legend">
    <span v-for="g in GROUPS" :key="g.code"><i :style="{ background: GROUP_COLORS[g.code] }"></i>{{ g.label }}</span>
  </div>
  <ol class="rec">
    <li
      v-for="r in items"
      :key="r.admCd"
      :class="{ on: r.admCd === selected }"
      @click="$emit('select', r.admCd)"
    >
      <div class="rank" :class="medal(r.rank)">{{ r.rank }}</div>
      <div class="main">
        <div class="title-row">
          <div class="title">
            <b>{{ r.admNm }}</b> <span class="muted small">{{ r.sggNm }}</span>
          </div>
          <div class="score">{{ formatNumber(r.total) }}<small>/1100</small></div>
        </div>
        <div class="stack-bar" :title="segments(r).map((s) => `${s.label} ${Math.round(s.value)}/${s.max}`).join(' · ')">
          <span
            v-for="s in segments(r)"
            :key="s.code"
            :style="{ width: `${s.width}%`, background: GROUP_COLORS[s.code] }"
          ></span>
        </div>
        <div class="chips">
          <span class="chip price">{{ formatManwon(r.medianPrice) }}</span>
          <span class="chip ratio">공시가 {{ formatRatio(r.medianPriceRatio) }}</span>
          <span v-for="s in r.strengths" :key="s" class="chip tag">{{ s }}</span>
        </div>
      </div>
    </li>
  </ol>
</template>

<style scoped>
.legend {
  display: flex;
  gap: 10px;
  font-size: 11px;
  color: var(--muted);
  margin: 4px 0 6px;
}

.legend i {
  display: inline-block;
  width: 10px;
  height: 10px;
  border-radius: 3px;
  margin-right: 4px;
  vertical-align: -1px;
}

.rec {
  list-style: none;
  padding: 0;
  margin: 0;
  display: flex;
  flex-direction: column;
  gap: 8px;
}

li {
  display: flex;
  gap: 10px;
  padding: 10px;
  border: 1px solid var(--border);
  border-radius: 10px;
  cursor: pointer;
  transition: border-color 0.12s, box-shadow 0.12s;
}

li:hover,
li.on {
  border-color: var(--accent);
  box-shadow: 0 2px 10px rgba(47, 91, 234, 0.12);
}

.rank {
  flex: none;
  width: 28px;
  height: 28px;
  border-radius: 50%;
  display: grid;
  place-items: center;
  font-weight: 700;
  font-size: 13px;
  background: var(--track);
  color: var(--text);
}

.rank.gold {
  background: #d4a017;
  color: #fff;
}

.rank.silver {
  background: #8a95a5;
  color: #fff;
}

.rank.bronze {
  background: #b8733d;
  color: #fff;
}

.main {
  flex: 1;
  min-width: 0;
}

.title-row {
  display: flex;
  justify-content: space-between;
  align-items: baseline;
}

.score {
  font-size: 18px;
  font-weight: 800;
  font-variant-numeric: tabular-nums;
}

.score small {
  font-size: 10px;
  font-weight: 500;
  color: var(--muted);
}

.stack-bar {
  position: relative;
  display: flex;
  height: 8px;
  border-radius: 999px;
  background: var(--track);
  overflow: hidden;
  margin: 6px 0 8px;
}

.stack-bar span {
  height: 100%;
}

.chips {
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
}

.chip {
  font-size: 11px;
  border-radius: 999px;
  padding: 1px 8px;
  background: var(--track);
  color: var(--text);
}

.chip.price {
  background: var(--accent-soft);
  color: var(--accent);
  font-weight: 600;
}

.chip.tag {
  background: var(--good-soft);
  color: var(--good);
}
</style>
