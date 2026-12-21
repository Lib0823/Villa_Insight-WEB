<script setup lang="ts">
import { isMobile } from '@/utils/viewport';
import { onMounted, ref } from 'vue';
import type { ZoneCatalog, ZoneGroupView, ZoneLayerView } from '@/api/types';
import { LISTING_COLOR, SOURCE_COLORS, TRADE_DOT } from '@/utils/mapPalette';

/** 지도 위 레이어 패널. 그룹 스위치로 묶어서 켜고 끄고, 펼치면 종류별로 고른다. */
const props = defineProps<{
  catalog: ZoneCatalog | null;
  visible: Set<string>;
  showListings: boolean;
  listingCount: number;
  showTrades: boolean;
  tradeCount: number;
}>();
const emit = defineEmits<{
  toggleLayer: [code: string];
  setGroup: [group: ZoneGroupView, on: boolean];
  'update:showListings': [value: boolean];
  'update:showTrades': [value: boolean];
}>();

/** 지도 칸이 이보다 좁으면(휴대폰, 채팅을 펼친 좁은 PC) 지도를 가리지 않게 접은 채로 시작한다. */
const NARROW_MAP = 620;
const panelEl = ref<HTMLElement>();
const open = ref(!isMobile());
onMounted(() => {
  const mapWidth = panelEl.value?.parentElement?.clientWidth ?? 0;
  if (mapWidth > 0 && mapWidth < NARROW_MAP) open.value = false;
});
const expanded = ref<Set<string>>(new Set());

function groupState(g: ZoneGroupView): 'on' | 'off' | 'partial' {
  const on = g.layers.filter((l) => props.visible.has(l.code)).length;
  return on === 0 ? 'off' : on === g.layers.length ? 'on' : 'partial';
}

function groupCount(g: ZoneGroupView): number {
  return g.layers.reduce((sum, l) => sum + l.count, 0);
}

function toggleExpand(code: string) {
  const next = new Set(expanded.value);
  if (next.has(code)) next.delete(code);
  else next.add(code);
  expanded.value = next;
}

function swatchStyle(l: ZoneLayerView) {
  if (l.style === 'OUTLINE') return { border: `2px dashed ${l.color}`, background: 'transparent' };
  if (l.style === 'POINT') return { background: l.color, borderRadius: '50%', width: '10px', height: '10px' };
  return { background: l.color };
}
</script>

<template>
  <div ref="panelEl" class="layer-panel" :class="{ closed: !open }">
    <button class="head" @click="open = !open">
      <span>지도 레이어</span>
      <span v-if="catalog?.sample" class="sample" title="샘플 데이터: 실제 구역과 다릅니다">샘플</span>
      <span class="chev">{{ open ? '▾' : '▸' }}</span>
    </button>
    <div v-if="open && catalog" class="body">
      <div v-for="g in catalog.groups" :key="g.code" class="group" :class="groupState(g)">
        <div class="group-row">
          <label class="switch" :title="g.meaning">
            <input
              type="checkbox"
              :checked="groupState(g) !== 'off'"
              :indeterminate.prop="groupState(g) === 'partial'"
              @change="emit('setGroup', g, groupState(g) === 'off')"
            />
            <span class="track"><span class="knob"></span></span>
          </label>
          <span class="group-label" @click="toggleExpand(g.code)">{{ g.label }}</span>
          <span class="count">{{ groupCount(g) }}</span>
          <button class="expand" @click="toggleExpand(g.code)">{{ expanded.has(g.code) ? '−' : '+' }}</button>
        </div>
        <div v-if="expanded.has(g.code)" class="layers">
          <div class="meaning">{{ g.meaning }}</div>
          <label v-for="l in g.layers" :key="l.code" class="layer" :title="l.meaning">
            <input type="checkbox" :checked="visible.has(l.code)" @change="emit('toggleLayer', l.code)" />
            <span class="swatch" :style="swatchStyle(l)"></span>
            <span class="layer-label">{{ l.label }}</span>
            <span class="count">{{ l.count }}</span>
          </label>
        </div>
      </div>
      <div class="group on">
        <div class="group-row">
          <label class="switch">
            <input
              type="checkbox"
              :checked="showListings"
              @change="emit('update:showListings', !showListings)"
            />
            <span class="track"><span class="knob"></span></span>
          </label>
          <span class="group-label"
            ><span class="swatch dot" :style="{ background: LISTING_COLOR }"></span> 매물</span
          >
          <span class="count">{{ listingCount }}</span>
          <span class="expand-space"></span>
        </div>
        <div v-if="showListings" class="legend">
          <span v-for="(v, k) in SOURCE_COLORS" :key="k" class="legend-item">
            <span class="swatch dot" :style="{ background: v.color }"></span>{{ v.label }}
          </span>
        </div>
      </div>
      <div class="group on">
        <div class="group-row">
          <label class="switch">
            <input type="checkbox" :checked="showTrades" @change="emit('update:showTrades', !showTrades)" />
            <span class="track"><span class="knob"></span></span>
          </label>
          <span class="group-label"
            ><span class="swatch dot" :style="{ background: TRADE_DOT.sale }"></span> 거래 분포 (6개월)</span
          >
          <span class="count">{{ tradeCount || '' }}</span>
          <span class="expand-space"></span>
        </div>
        <div v-if="showTrades" class="legend">
          <span class="legend-item"><span class="swatch dot" :style="{ background: TRADE_DOT.sale }"></span>매매</span>
          <span class="legend-item"><span class="swatch dot" :style="{ background: TRADE_DOT.rent }"></span>전월세</span>
          <span class="legend-item"><span class="swatch dot" :style="{ background: TRADE_DOT.both }"></span>둘 다</span>
          <div class="legend-note">빌라 실거래 신고 위치예요. 매물이 아닙니다.</div>
        </div>
      </div>
      <div class="source">{{ catalog.source }}</div>
    </div>
  </div>
</template>

<style scoped>
.layer-panel {
  position: absolute;
  top: 12px;
  right: 12px;
  z-index: 900;
  width: 220px;
  max-height: calc(100% - 24px);
  overflow: auto;
  background: var(--glass);
  border-radius: 12px;
  box-shadow: 0 4px 16px rgba(15, 23, 42, 0.16);
  font-size: 13px;
}

.layer-panel.closed {
  width: auto;
}

.head {
  width: 100%;
  display: flex;
  align-items: center;
  gap: 6px;
  border: none;
  background: none;
  padding: 10px 12px;
  font-weight: 700;
  cursor: pointer;
}

.chev {
  margin-left: auto;
  color: var(--muted);
}

.sample {
  font-size: 10px;
  font-weight: 600;
  color: var(--amber);
  background: var(--warn-soft);
  border-radius: 4px;
  padding: 1px 5px;
}

.body {
  padding: 0 10px 10px;
}

.group {
  border-top: 1px solid var(--border);
  padding: 6px 0;
}

.group-row {
  display: flex;
  align-items: center;
  gap: 8px;
}

.group-label {
  flex: 1;
  cursor: pointer;
  display: flex;
  align-items: center;
  gap: 6px;
}

.group.off .group-label {
  color: var(--muted);
}

.count {
  font-size: 11px;
  color: var(--muted);
  font-variant-numeric: tabular-nums;
}

.expand {
  border: none;
  background: var(--track);
  width: 20px;
  height: 20px;
  border-radius: 5px;
  padding: 0;
  cursor: pointer;
  color: var(--muted);
}

.expand-space {
  width: 20px;
}

.layers {
  padding: 4px 0 2px 4px;
  display: flex;
  flex-direction: column;
  gap: 3px;
}

.meaning {
  font-size: 11px;
  color: var(--muted);
  line-height: 1.4;
  margin-bottom: 3px;
}

.layer {
  display: flex;
  align-items: center;
  gap: 6px;
  cursor: pointer;
  font-size: 12px;
}

.layer input {
  margin: 0;
}

.layer-label {
  flex: 1;
}

.swatch {
  width: 14px;
  height: 10px;
  border-radius: 3px;
  flex: none;
  box-sizing: border-box;
}

.swatch.dot {
  width: 9px;
  height: 9px;
  border-radius: 50%;
}

.switch {
  position: relative;
  display: inline-flex;
  cursor: pointer;
}

.switch input {
  position: absolute;
  opacity: 0;
  width: 0;
  height: 0;
}

.track {
  width: 28px;
  height: 16px;
  border-radius: 999px;
  background: var(--border-strong);
  position: relative;
  transition: background 0.15s;
}

.knob {
  position: absolute;
  top: 2px;
  left: 2px;
  width: 12px;
  height: 12px;
  border-radius: 50%;
  background: #fff;
  transition: left 0.15s;
}

.switch input:checked + .track {
  background: var(--accent);
}

.switch input:checked + .track .knob {
  left: 14px;
}

.group.partial .switch input:checked + .track {
  background: #8fa6f0;
}

.source {
  border-top: 1px solid var(--border);
  padding-top: 6px;
  font-size: 10.5px;
  color: var(--muted);
  line-height: 1.4;
}

@media (max-width: 640px) {
  .layer-panel {
    top: 8px;
    right: 8px;
    width: 200px;
    max-height: calc(100% - 16px);
    font-size: 13px;
  }

  .layer-panel.closed {
    width: auto;
  }
}
.legend {
  display: flex;
  flex-wrap: wrap;
  gap: 4px 10px;
  padding: 2px 0 6px 44px;
  font-size: 12px;
}
.legend-item {
  display: inline-flex;
  align-items: center;
  gap: 4px;
}
.legend-note {
  width: 100%;
  color: var(--muted);
}
</style>
