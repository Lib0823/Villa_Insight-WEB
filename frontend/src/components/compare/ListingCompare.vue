<script setup lang="ts">
import type { ChartConfiguration } from 'chart.js';
import { useThemeStore } from '@/stores/theme';
import { chartInk } from '@/utils/chartTheme';
import { computed, onActivated, onMounted, ref, watch } from 'vue';
import { RouterLink } from 'vue-router';
import { listingApi, regionApi, watchApi } from '@/api';
import type { AnalysisResult, ListingItem, RegionSummary } from '@/api/types';
import ChartCanvas from '@/components/ui/ChartCanvas.vue';
import EmptyState from '@/components/ui/EmptyState.vue';
import Icon from '@/components/ui/Icon.vue';
import ScoreRing from '@/components/ui/ScoreRing.vue';
import CompareTable, { type CompareSection } from './CompareTable.vue';
import { MAX_COMPARE, useCompareStore } from '@/stores/compare';
import { useScreenStore } from '@/stores/screen';
import { alpha, seriesColor } from '@/utils/palette';
import { formatManwon, formatNumber, formatPercent, formatRatio } from '@/utils/format';

const store = useCompareStore();
const analyses = ref<Record<number, AnalysisResult>>({});
const failed = ref<Record<number, string>>({});
const loading = ref(false);
const watched = ref<{ id: number; title: string }[]>([]);
const areaQuery = ref('');
const areaResults = ref<RegionSummary[]>([]);
const area = ref<RegionSummary | null>(null);
const areaListings = ref<ListingItem[]>([]);

const picked = computed(() => store.listings.filter((l) => analyses.value[l.id]));
const cols = computed(() => picked.value.map((l) => shortTitle(analyses.value[l.id])));
const full = computed(() => store.listings.length >= MAX_COMPARE);

function shortTitle(a: AnalysisResult) {
  const b = a.listing.buildingName?.trim();
  return b && !b.startsWith('(') ? b : a.listing.title;
}

function verdictTone(a: AnalysisResult) {
  const d = a.verdict.decision;
  return d === 'BUY_REVIEW' ? 'good' : d === 'CONDITIONAL' ? 'warn' : 'danger';
}

async function loadMissing() {
  const need = store.listings.filter((l) => !analyses.value[l.id] && !failed.value[l.id]);
  if (!need.length) return;
  loading.value = true;
  await Promise.all(
    need.map(async (l) => {
      try {
        const a = await listingApi.analysis(l.id);
        analyses.value = { ...analyses.value, [l.id]: a };
      } catch (e) {
        failed.value = { ...failed.value, [l.id]: (e as Error).message };
      }
    }),
  );
  loading.value = false;
}

async function findArea() {
  areaResults.value = areaQuery.value.trim() ? await regionApi.search(areaQuery.value.trim()) : [];
}

async function pickArea(r: RegionSummary) {
  area.value = r;
  areaQuery.value = r.fullNm;
  areaResults.value = [];
  const list = await listingApi.list({ admCd: r.admCd, limit: 60 });
  areaListings.value = list.filter((l) => l.exclusiveArea && l.askingPrice);
}

function add(id: number, title: string) {
  store.addListing(id, title);
}

const risks = (a: AnalysisResult) => a.riskChecks.filter((c) => c.status !== 'PASS').length;
const blocks = (a: AnalysisResult) => a.riskChecks.filter((c) => c.status === 'BLOCK').length;

const theme = useThemeStore();
const moneyChart = computed<ChartConfiguration>(() => {
  const ink = chartInk(theme.isDark);
  const as = picked.value.map((l) => analyses.value[l.id]);
  return {
    type: 'bar',
    data: {
      labels: as.map(shortTitle),
      datasets: [
        {
          label: '필요 현금',
          data: as.map((a) => a.simulation.cashNeeded),
          backgroundColor: ink.soft,
          borderRadius: 6,
        },
        {
          label: '대출',
          data: as.map((a) => a.simulation.loan),
          backgroundColor: ink.muted,
          borderRadius: 6,
        },
        {
          label: '보유 후 순이익',
          data: as.map((a) => a.simulation.netProfit),
          backgroundColor: as.map((a) => (a.simulation.netProfit >= 0 ? '#14895a' : '#d23a2f')),
          borderRadius: 6,
        },
      ],
    },
    options: {
      plugins: {
        legend: { position: 'bottom' },
        tooltip: { callbacks: { label: (c) => `${c.dataset.label}: ${formatManwon(c.raw as number)}` } },
      },
      scales: {
        x: { grid: { display: false } },
        y: { ticks: { callback: (v) => formatManwon(Number(v)) } },
      },
    },
  };
});

const radar = computed<ChartConfiguration>(() => {
  const as = picked.value.map((l) => analyses.value[l.id]);
  const labels = as[0]?.villaScore.components.map((c) => c.label) ?? [];
  return {
    type: 'radar',
    data: {
      labels,
      datasets: as.map((a, i) => ({
        label: shortTitle(a),
        data: a.villaScore.components.map((c) => (c.max ? Math.round((c.points / c.max) * 100) : 0)),
        borderColor: seriesColor(i),
        backgroundColor: alpha(seriesColor(i), 0.12),
        pointBackgroundColor: seriesColor(i),
        borderWidth: 2,
        pointRadius: 3,
      })),
    },
    options: {
      plugins: {
        legend: { position: 'bottom' },
        tooltip: { callbacks: { label: (c) => `${c.dataset.label}: ${c.raw}%` } },
      },
      scales: {
        r: {
          min: 0,
          max: 100,
          ticks: { display: false, stepSize: 25 },
          pointLabels: { font: { size: 11, weight: 600 } },
        },
      },
    },
  };
});

const sections = computed<CompareSection[]>(() => {
  const as = picked.value.map((l) => analyses.value[l.id]);
  const man = (v: number | null) => formatManwon(v);
  const pct = (v: number | null) => formatPercent(v);
  const nz = (v: number | null | undefined) => (v === undefined ? null : v);
  return [
    {
      title: '가격',
      rows: [
        { label: '매수가', values: as.map((a) => a.listing.askingPrice), format: man, better: 'low' },
        {
          label: '전용면적',
          values: as.map((a) => a.listing.exclusiveArea),
          format: (v) => (v === null ? '-' : `${formatNumber(v, 1)}㎡`),
          better: 'high',
        },
        {
          label: '㎡당 가격',
          values: as.map((a) => a.priceGauge.askingPpm2),
          format: (v) => (v === null ? '-' : `${formatNumber(v)}만`),
          better: 'low',
        },
        {
          label: '공시가 배수',
          values: as.map((a) => a.priceGauge.ratio),
          format: formatRatio,
          better: 'low',
          hint: '가격 ÷ 공시가. 낮을수록 싸게 사는 것',
        },
        {
          label: '추정 시세 대비',
          values: as.map((a) => nz(a.buildingMarket?.askingVsEstimate) ?? null),
          format: (v) => (v === null ? '-' : `${v > 0 ? '+' : ''}${(v * 100).toFixed(1)}%`),
          better: 'low',
          hint: '같은 건물 실거래로 추정한 시세보다 몇 % 비싼지',
        },
        {
          label: '적정가 범위',
          values: as.map((a) => a.priceGauge.fairPriceHigh),
          format: man,
          better: null,
          sub: as.map((a) =>
            a.priceGauge.fairPriceLow ? `${formatManwon(a.priceGauge.fairPriceLow)}부터` : null,
          ),
        },
      ],
    },
    {
      title: '돈 계산 (기본 시나리오)',
      rows: [
        { label: '필요 현금', values: as.map((a) => a.simulation.cashNeeded), format: man, better: 'low' },
        {
          label: '대출',
          values: as.map((a) => a.simulation.loan),
          format: man,
          better: null,
          sub: as.map((a) => `LTV ${a.simulation.ltvPercent}%`),
        },
        {
          label: '취득세',
          values: as.map((a) => a.simulation.acqTax),
          format: man,
          better: 'low',
          sub: as.map((a) => `${a.simulation.acqTaxRate}%`),
        },
        {
          label: '임대 연 수익률',
          values: as.map((a) => a.simulation.rentalYieldPercent),
          format: pct,
          better: 'high',
        },
        {
          label: '연환산 수익률',
          values: as.map((a) => a.simulation.annualizedReturnPercent),
          format: pct,
          better: 'high',
        },
        {
          label: '보유 후 순이익',
          values: as.map((a) => a.simulation.netProfit),
          format: man,
          better: 'high',
        },
        {
          label: '총 수익률',
          values: as.map((a) => a.simulation.totalReturnPercent),
          format: pct,
          better: 'high',
          hint: '필요 현금 대비',
        },
        {
          label: '전세가율',
          values: as.map((a) => nz(a.buildingMarket?.jeonseRatio) ?? null),
          format: (v) => (v === null ? '-' : formatPercent(v * 100)),
          better: null,
          hint: '같은 건물 전세가 ÷ 매매가. 너무 높으면 깡통전세 위험',
        },
      ],
    },
    {
      title: '점수·리스크',
      rows: [
        {
          label: '빌라 점수',
          values: as.map((a) => a.villaScore.total),
          format: (v) => (v === null ? '-' : `${formatNumber(v)} / 100`),
          better: 'high',
          bar: 100,
        },
        {
          label: '팔기 쉬운 정도',
          values: as.map((a) => a.liquidity.points),
          format: (v) => (v === null ? '-' : `${formatNumber(v)} / 20`),
          better: 'high',
          bar: 20,
        },
        {
          label: '확인할 리스크',
          values: as.map(risks),
          format: (v) => (v === null ? '-' : `${v}건`),
          better: 'low',
        },
        {
          label: '매수 막는 리스크',
          values: as.map(blocks),
          format: (v) => (v === null ? '-' : `${v}건`),
          better: 'low',
        },
      ],
    },
    {
      title: '건물',
      rows: [
        {
          label: '준공',
          values: as.map((a) => a.listing.buildYear),
          format: (v) => (v === null ? '-' : `${v}년`),
          better: 'high',
        },
        {
          label: '층',
          values: as.map((a) => a.listing.floor),
          format: (v) => (v === null ? '-' : `${v}층`),
          better: null,
        },
        {
          label: '세대 수',
          values: as.map((a) => nz(a.building?.households) ?? null),
          format: (v) => (v === null ? '-' : `${v}세대`),
          better: null,
        },
        {
          label: '주차',
          values: as.map((a) => nz(a.building?.parkingSpaces) ?? null),
          format: (v) => (v === null ? '-' : `${v}대`),
          better: 'high',
        },
        {
          label: '엘리베이터',
          values: as.map((a) => nz(a.building?.elevators) ?? null),
          format: (v) => (v === null ? '-' : `${v}대`),
          better: 'high',
        },
        {
          label: '추정 대지지분',
          values: as.map((a) => nz(a.building?.estimatedLandShare) ?? null),
          format: (v) => (v === null ? '-' : `${formatNumber(v, 1)}㎡`),
          better: 'high',
          hint: '재개발 때 권리가액의 바탕',
        },
      ],
    },
  ];
});

onMounted(async () => {
  loadMissing();
  try {
    const w = await watchApi.overview();
    watched.value = w.listings.map((l) => ({ id: l.listingId, title: l.title }));
  } catch {
    /* 없어도 된다 */
  }
});
watch(() => store.listings.map((l) => l.id).join(','), loadMissing);

const screen = useScreenStore();
function pushContext() {
  screen.set(
    'compare',
    '매물 비교',
    {
      tab: 'listings',
      listings: picked.value.map((l) => {
        const a = analyses.value[l.id];
        return {
          id: l.id,
          title: a.listing.title,
          price: a.listing.askingPrice,
          area: a.listing.exclusiveArea,
          verdict: a.verdictLabel,
          villaScore: a.villaScore.total,
          cashNeeded: a.simulation.cashNeeded,
          rentalYield: a.simulation.rentalYieldPercent,
          netProfit: a.simulation.netProfit,
          openRisks: risks(a),
        };
      }),
    },
    [
      '비교 중인 매물 중 하나만 산다면 뭐가 나아?',
      '각 매물의 가장 큰 리스크는 뭐야?',
      '현금이 적을 때 유리한 매물은?',
    ],
  );
}
watch(picked, pushContext, { immediate: true });
// 비교 탭 안에서 지역/매물을 오가면(KeepAlive) 채팅 문맥을 다시 올린다.
onActivated(pushContext);
</script>

<template>
  <div class="stack">
    <div class="card picker">
      <div class="pick-row">
        <div class="search">
          <Icon name="search" :size="16" class="si" />
          <input
            v-model="areaQuery"
            :disabled="full"
            @input="findArea"
            :placeholder="
              full ? `최대 ${MAX_COMPARE}건까지 비교할 수 있어요` : '동 이름으로 매물 찾기 (예: 서교동)'
            "
          />
          <ul v-if="areaResults.length" class="dropdown">
            <li v-for="r in areaResults" :key="r.admCd" @click="pickArea(r)">{{ r.fullNm }}</li>
          </ul>
        </div>
        <div class="selected">
          <span
            v-for="(l, i) in store.listings"
            :key="l.id"
            class="sel"
            :style="{ borderColor: seriesColor(i) }"
          >
            <i :style="{ background: seriesColor(i) }"></i>
            <span class="ellip">{{ analyses[l.id] ? shortTitle(analyses[l.id]) : l.title }}</span>
            <button class="x" title="빼기" @click="store.removeListing(l.id)">
              <Icon name="x" :size="13" />
            </button>
          </span>
          <span v-for="n in MAX_COMPARE - store.listings.length" :key="`e${n}`" class="sel empty">빈 칸</span>
        </div>
      </div>
      <div v-if="!full && watched.some((w) => !store.hasListing(w.id))" class="quick">
        <span class="muted small">관심 빌라</span>
        <button
          v-for="w in watched.filter((w) => !store.hasListing(w.id))"
          :key="w.id"
          class="small soft"
          @click="add(w.id, w.title)"
        >
          <Icon name="star" :size="12" /> {{ w.title }}
        </button>
      </div>
      <div v-if="area" class="area-list">
        <div class="muted small">{{ area.fullNm }} 매물 {{ areaListings.length }}건 (분석 가능한 것만)</div>
        <div v-if="!areaListings.length" class="muted small">
          이 동에는 가격·면적이 있는 매물이 없어요. 지도 '동 빌라' 목록에서 건물을 골라 분석하면 여기서 비교할
          수 있어요.
        </div>
        <ul class="alist">
          <li v-for="l in areaListings" :key="l.id">
            <div class="min0">
              <span class="badge gray">{{ l.sourceLabel }}</span>
              <span class="ellip">{{ l.title }}</span>
              <span class="muted small"> · {{ formatNumber(l.exclusiveArea, 1) }}㎡</span>
            </div>
            <div class="row">
              <b class="tnum">{{ formatManwon(l.askingPrice) }}</b>
              <button
                class="small"
                :class="store.hasListing(l.id) ? 'soft' : ''"
                :disabled="!store.hasListing(l.id) && full"
                @click="store.hasListing(l.id) ? store.removeListing(l.id) : add(l.id, l.title)"
              >
                <Icon :name="store.hasListing(l.id) ? 'check' : 'plus'" :size="13" />
                {{ store.hasListing(l.id) ? '담김' : '담기' }}
              </button>
            </div>
          </li>
        </ul>
      </div>
    </div>

    <EmptyState
      v-if="!store.listings.length"
      icon="building"
      title="비교할 매물을 담아 주세요"
      desc="매물 분석 화면의 '비교 담기'나 위 검색으로 담으면, 가격·필요 현금·수익률·리스크·건물 정보를 한 표에서 비교합니다."
    >
      <RouterLink to="/map" class="btn primary"><Icon name="map" :size="15" /> 지도에서 매물 찾기</RouterLink>
      <RouterLink to="/watch" class="btn"><Icon name="star" :size="15" /> 관심 빌라 보기</RouterLink>
    </EmptyState>

    <template v-else>
      <div v-if="loading && !picked.length" class="card muted">
        분석을 불러오는 중… (매물마다 몇 초 걸릴 수 있어요)
      </div>
      <div v-for="(msg, id) in failed" :key="id" class="card small" style="color: var(--danger)">
        매물 {{ id }} 분석을 불러오지 못했어요: {{ msg }}
        <button class="small" @click="store.removeListing(Number(id))">빼기</button>
      </div>

      <div class="heads" :style="{ '--n': Math.max(2, picked.length) }">
        <div v-for="(l, i) in picked" :key="l.id" class="card head" :style="{ '--c': seriesColor(i) }">
          <div class="head-top">
            <span class="badge" :class="verdictTone(analyses[l.id])">{{ analyses[l.id].verdictLabel }}</span>
            <button class="ghost small" title="비교에서 빼기" @click="store.removeListing(l.id)">
              <Icon name="x" :size="14" />
            </button>
          </div>
          <div>
            <div class="hname ellip2">{{ shortTitle(analyses[l.id]) }}</div>
            <div class="muted small ellip">{{ analyses[l.id].listing.address }}</div>
          </div>
          <div class="head-body">
            <ScoreRing :value="analyses[l.id].villaScore.total" :max="100" :size="64" label="점" />
            <div>
              <div class="price tnum">{{ formatManwon(analyses[l.id].listing.askingPrice) }}</div>
              <div class="muted small">
                {{ formatNumber(analyses[l.id].listing.exclusiveArea, 1) }}㎡ ·
                {{ analyses[l.id].listing.floor ?? '-' }}층 · {{ analyses[l.id].listing.buildYear ?? '-' }}년
              </div>
            </div>
          </div>
          <div class="mini">
            <div>
              <span class="muted">필요 현금</span
              ><b class="tnum">{{ formatManwon(analyses[l.id].simulation.cashNeeded) }}</b>
            </div>
            <div>
              <span class="muted">임대 수익률</span
              ><b class="tnum">{{ formatPercent(analyses[l.id].simulation.rentalYieldPercent) }}</b>
            </div>
          </div>
          <div class="links">
            <RouterLink :to="`/listings/${l.id}`" class="small"
              >분석 보기 <Icon name="arrowRight" :size="13"
            /></RouterLink>
            <RouterLink
              :to="{
                path: '/tools',
                query: {
                  price: analyses[l.id].listing.askingPrice ?? undefined,
                  deposit: analyses[l.id].simulation.rentDeposit,
                  rent: analyses[l.id].simulation.monthlyRent,
                },
              }"
              class="small"
              >계산기 <Icon name="calc" :size="13"
            /></RouterLink>
          </div>
        </div>
      </div>

      <div v-if="store.listings.length === 1" class="card hint">
        <Icon name="info" :size="16" /> 한 건만 담겼어요. 한 건 이상 더 담으면 항목별로 어디가 유리한지
        표시됩니다.
      </div>

      <div v-if="picked.length >= 2" class="grid-2">
        <div class="card">
          <div class="section-head">
            <div>
              <h3>돈 그림</h3>
              <div class="desc">필요 현금·대출·보유 후 순이익 (기본 시나리오)</div>
            </div>
          </div>
          <ChartCanvas :config="moneyChart" :height="280" />
        </div>
        <div class="card">
          <div class="section-head">
            <div>
              <h3>빌라 점수 구성</h3>
              <div class="desc">항목별 만점 대비 %</div>
            </div>
          </div>
          <ChartCanvas :config="radar" :height="280" />
        </div>
      </div>

      <div v-if="picked.length" class="card">
        <div class="section-head">
          <div>
            <h3>항목별 상세 비교</h3>
            <div class="desc">
              초록 칸이 그 항목에서 가장 유리한 매물입니다. 수익은 매물 분석의 기본 가정(대출·월세·상승률)으로
              계산했어요.
            </div>
          </div>
        </div>
        <CompareTable :columns="cols" :sections="sections" />
      </div>
    </template>
  </div>
</template>

<style scoped>
.picker {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.pick-row {
  display: flex;
  gap: 12px;
  align-items: center;
  flex-wrap: wrap;
}

.search {
  position: relative;
  flex: 1 1 280px;
}

.search input {
  width: 100%;
  padding-left: 34px;
}

.si {
  position: absolute;
  left: 11px;
  top: 50%;
  transform: translateY(-50%);
  color: var(--faint);
}

.selected {
  display: flex;
  gap: 6px;
  flex-wrap: wrap;
  min-width: 0;
}

.sel {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  border: 1.5px solid;
  border-radius: 999px;
  padding: 3px 4px 3px 10px;
  font-size: 13px;
  font-weight: 600;
  max-width: 220px;
}

.sel i {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  flex: none;
}

.sel.empty {
  border: 1.5px dashed var(--border-strong);
  color: var(--faint);
  padding: 3px 12px;
  font-weight: 500;
}

.x {
  border: 0;
  padding: 3px;
  border-radius: 50%;
  background: transparent;
  color: var(--muted);
}

.ellip {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  min-width: 0;
}

.ellip2 {
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.min0 {
  min-width: 0;
  display: flex;
  align-items: center;
  gap: 6px;
}

.quick {
  display: flex;
  gap: 6px;
  align-items: center;
  flex-wrap: wrap;
}

.area-list {
  border-top: 1px solid var(--border);
  padding-top: 10px;
}

.alist {
  list-style: none;
  margin: 6px 0 0;
  padding: 0;
  max-height: 260px;
  overflow: auto;
}

.alist li {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 10px;
  padding: 7px 0;
  border-bottom: 1px solid var(--border);
}

.heads {
  display: grid;
  grid-template-columns: repeat(var(--n), minmax(0, 1fr));
  gap: 12px;
}

.head {
  border-top: 4px solid var(--c);
  display: flex;
  flex-direction: column;
  gap: 10px;
  min-width: 0;
}

.head-top {
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.hname {
  font-size: 16px;
  font-weight: 800;
  letter-spacing: -0.03em;
}

.head-body {
  display: flex;
  gap: 12px;
  align-items: center;
}

.price {
  font-size: 18px;
  font-weight: 800;
}

.mini {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 6px;
  font-size: 12px;
}

.mini > div {
  background: var(--surface-2);
  border-radius: 10px;
  padding: 6px 8px;
  display: flex;
  flex-direction: column;
}

.mini b {
  font-size: 14px;
}

.hint {
  display: flex;
  gap: 8px;
  align-items: center;
  color: var(--muted);
  background: var(--surface-2);
}

.links {
  margin-top: auto;
  display: flex;
  justify-content: space-between;
}

.links a {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  font-weight: 600;
}

@container (max-width: 900px) {
  .heads {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@container (max-width: 520px) {
  .heads {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
