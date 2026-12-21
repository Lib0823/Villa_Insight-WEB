<script setup lang="ts">
import { computed } from 'vue';
import type { AreaSummary } from '@/api/types';
import { formatManwon, formatNumber, formatPercent, formatRatio } from '@/utils/format';

const props = defineProps<{ summary: AreaSummary | null }>();

/** 공시가 배수는 낮을수록 싸게 사는 것. 1.4배 이하 좋음, 1.8배 초과 주의. */
const ratioTone = computed(() => {
  const r = props.summary?.medianPriceRatio;
  if (r === null || r === undefined) return '';
  return r <= 1.4 ? 'good' : r > 1.8 ? 'warn' : '';
});
</script>

<template>
  <div v-if="summary" class="kpis">
    <div class="area">
      <div class="label">지역</div>
      <div class="name">{{ summary.name }}</div>
    </div>
    <div class="kpi">
      <div class="label">인구</div>
      <div class="value">{{ formatNumber(summary.population) }}<small>명</small></div>
    </div>
    <div class="kpi">
      <div class="label">1인 가구</div>
      <div class="value">
        {{ summary.singleRatio === null ? '-' : formatPercent(summary.singleRatio * 100, 0) }}
      </div>
      <div class="meter"><span :style="{ width: `${(summary.singleRatio ?? 0) * 100}%` }"></span></div>
    </div>
    <div class="kpi">
      <div class="label">빌라 중위 매매가</div>
      <div class="value">{{ formatManwon(summary.medianPrice) }}</div>
    </div>
    <div class="kpi" :class="ratioTone">
      <div class="label">공시가 배수</div>
      <div class="value">{{ formatRatio(summary.medianPriceRatio) }}</div>
    </div>
    <div class="kpi">
      <div class="label">매물</div>
      <div class="value">{{ formatNumber(summary.listingCount) }}<small>건</small></div>
    </div>
    <div class="kpi zone">
      <div class="label">정비구역</div>
      <div class="value">{{ summary.zoneCount }}<small>곳</small></div>
    </div>
  </div>
</template>

<style scoped>
.kpis {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  width: 100%;
}

.area,
.kpi {
  flex: none;
  padding: 4px 10px;
  border-radius: 8px;
  background: var(--surface-2);
  min-width: 84px;
  white-space: nowrap;
}

.area {
  background: var(--accent-soft);
}

.name {
  font-weight: 700;
  font-size: 15px;
  color: var(--accent);
}

.label {
  font-size: 11px;
  color: var(--muted);
}

.value {
  font-size: 15px;
  font-weight: 700;
  font-variant-numeric: tabular-nums;
}

.value small {
  font-size: 11px;
  font-weight: 500;
  color: var(--muted);
  margin-left: 2px;
}

.kpi.good {
  background: var(--good-soft);
}

.kpi.good .value {
  color: var(--good);
}

.kpi.warn {
  background: var(--warn-soft);
}

.kpi.warn .value {
  color: var(--warn);
}

.kpi.zone .value {
  color: #e4573f;
}

.meter {
  height: 4px;
  border-radius: 999px;
  background: var(--track-strong);
  margin-top: 3px;
  overflow: hidden;
}

.meter span {
  display: block;
  height: 100%;
  background: #12a594;
}

/* 휴대폰: 지표를 한 줄로 두고 옆으로 넘겨 보게 해 지도 자리를 확보한다. */
@media (max-width: 640px) {
  .kpis {
    flex-wrap: nowrap;
    overflow-x: auto;
    scrollbar-width: none;
    -webkit-overflow-scrolling: touch;
    margin: 0 -2px;
    padding-bottom: 2px;
  }

  .kpis::-webkit-scrollbar {
    display: none;
  }

  .area,
  .kpi {
    flex: none;
    min-width: 0;
    padding: 5px 10px;
  }

  .value {
    font-size: 14px;
    white-space: nowrap;
  }

  .name {
    font-size: 14px;
    white-space: nowrap;
  }
}
</style>
