<script setup lang="ts">
import type { NoticeCategory, ZoneNotice } from '@/api/types';

defineProps<{ notices: ZoneNotice[]; compact?: boolean }>();

/** 종류별 색: 거래를 막는 것(토지거래허가)은 빨강, 분양권에 걸리는 기준일은 주황, 사업 진행은 파랑·초록. */
const TONE: Record<NoticeCategory, string> = {
  LAND_PERMIT: '#d62f6f',
  RIGHTS_BASE_DATE: '#e8590c',
  FAST_TRACK: '#8b5cf6',
  MOA_TOWN: '#2e9e6b',
  ZONE_DESIGNATION: '#2f5bea',
  ZONE_RELEASE: '#64748b',
};
</script>

<template>
  <ol class="timeline">
    <li v-for="n in notices" :key="n.id">
      <span class="dot" :style="{ background: TONE[n.category] }"></span>
      <div class="body">
        <div class="meta">
          <span class="cat" :style="{ color: TONE[n.category], borderColor: TONE[n.category] }">
            {{ n.categoryLabel }}
          </span>
          <span class="muted small">{{ n.publishedOn }}</span>
        </div>
        <a v-if="n.url" :href="n.url" target="_blank" rel="noopener" class="title">{{ n.title }}</a>
        <div v-else class="title">{{ n.title }}</div>
        <div v-if="n.effectiveUntil" class="fact warn">
          지정 {{ n.effectiveFrom ?? '' }} ~ {{ n.effectiveUntil }} · 주거용은 실거주 목적만 매수 허가
        </div>
        <div v-if="n.baseDate" class="fact">
          권리산정기준일 {{ n.baseDate }} · 이후 지분 쪼개기는 분양권이 안 나올 수 있음
        </div>
        <div v-if="!compact && n.zoneNames.length" class="muted small">
          관련 구역: {{ n.zoneNames.slice(0, 3).join(', ') }}
          <span v-if="n.zoneNames.length > 3"> 외 {{ n.zoneNames.length - 3 }}곳</span>
        </div>
      </div>
    </li>
  </ol>
</template>

<style scoped>
.timeline {
  list-style: none;
  margin: 0;
  padding: 0;
  position: relative;
}

.timeline li {
  display: flex;
  gap: 10px;
  padding: 0 0 12px;
  position: relative;
}

.timeline li:not(:last-child)::before {
  content: '';
  position: absolute;
  left: 4px;
  top: 14px;
  bottom: 0;
  width: 2px;
  background: var(--border);
}

.dot {
  flex: none;
  width: 10px;
  height: 10px;
  border-radius: 50%;
  margin-top: 5px;
  box-shadow: 0 0 0 3px var(--surface);
}

.body {
  flex: 1;
  min-width: 0;
}

.meta {
  display: flex;
  gap: 6px;
  align-items: center;
}

.cat {
  font-size: 11px;
  font-weight: 700;
  border: 1px solid;
  border-radius: 999px;
  padding: 0 7px;
}

.title {
  display: block;
  font-size: 13px;
  font-weight: 600;
  margin: 2px 0;
  color: var(--text);
  text-decoration: none;
}

a.title:hover {
  color: var(--accent);
  text-decoration: underline;
}

.fact {
  font-size: 12px;
  background: var(--orange-soft);
  color: var(--orange);
  border-radius: 6px;
  padding: 2px 6px;
  margin: 2px 0;
}

.fact.warn {
  background: var(--pink-soft);
  color: var(--pink);
}
</style>
