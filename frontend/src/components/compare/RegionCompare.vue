<script setup lang="ts">
import type { ChartConfiguration } from 'chart.js';
import { computed, onActivated, onMounted, ref, watch } from 'vue';
import { RouterLink } from 'vue-router';
import { regionApi, watchApi } from '@/api';
import type { Recommendation, RegionDetail, RegionSummary, RegionTrend } from '@/api/types';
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
const details = ref<Record<string, RegionDetail>>({});
const trends = ref<Record<string, RegionTrend>>({});
const loading = ref(false);
const query = ref('');
const results = ref<RegionSummary[]>([]);
const watched = ref<{ admCd: string; name: string }[]>([]);
const top = ref<Recommendation[]>([]);

const GROUP_ORDER = ['PRICE', 'RENTAL', 'LOCATION', 'SUPPLY'];
const GROUP_LABEL: Record<string, string> = {
  PRICE: '가격 매력',
  RENTAL: '임대 수요',
  LOCATION: '입지',
  SUPPLY: '공급·환금성',
};

const picked = computed(() => store.regions.filter((r) => details.value[r.admCd]));
const names = computed(() => picked.value.map((r) => details.value[r.admCd].region.admNm));

async function loadMissing() {
  const need = store.regions.filter((r) => !details.value[r.admCd]);
  if (!need.length) return;
  loading.value = true;
  const got = await Promise.allSettled(
    need.map((r) => Promise.all([regionApi.detail(r.admCd), regionApi.trend(r.admCd, 24)])),
  );
  const d = { ...details.value };
  const t = { ...trends.value };
  got.forEach((res, i) => {
    if (res.status === 'fulfilled') {
      const [det, tr] = res.value;
      d[det.region.admCd] = det;
      t[det.region.admCd] = tr;
    } else {
      // 없어진 동 코드 등: 바구니에서 뺀다.
      store.removeRegion(need[i].admCd);
    }
  });
  details.value = d;
  trends.value = t;
  loading.value = false;
}

async function search() {
  results.value = query.value.trim() ? await regionApi.search(query.value.trim()) : [];
}

function add(admCd: string, name: string) {
  store.addRegion(admCd, name);
  query.value = '';
  results.value = [];
}

const full = computed(() => store.regions.length >= MAX_COMPARE);

/** 각 그룹에서 가장 높은 동 → "가격 매력은 ○○동" 식 요약. */
const winners = computed(() => {
  if (picked.value.length < 2) return [];
  const bestBy = (value: (d: RegionDetail) => number | null) => {
    let best: { name: string; idx: number; v: number } | null = null;
    picked.value.forEach((r, idx) => {
      const d = details.value[r.admCd];
      const v = value(d);
      if (v !== null && (best === null || v > best.v)) best = { name: d.region.admNm, idx, v };
    });
    return best as { name: string; idx: number; v: number } | null;
  };
  return [
    { group: 'TOTAL', label: '종합 점수', best: bestBy((d) => d.score?.total ?? null) },
    ...GROUP_ORDER.map((g) => ({
      group: g,
      label: GROUP_LABEL[g],
      best: bestBy((d) => {
        const grp = d.score?.groups.find((x) => x.group === g);
        return grp ? grp.score / grp.max : null;
      }),
    })),
  ];
});

const radar = computed<ChartConfiguration>(() => ({
  type: 'radar',
  data: {
    labels: GROUP_ORDER.map((g) => GROUP_LABEL[g]),
    datasets: picked.value.map((r, i) => {
      const s = details.value[r.admCd].score;
      return {
        label: details.value[r.admCd].region.admNm,
        data: GROUP_ORDER.map((g) => {
          const grp = s?.groups.find((x) => x.group === g);
          return grp ? Math.round((grp.score / grp.max) * 100) : 0;
        }),
        borderColor: seriesColor(i),
        backgroundColor: alpha(seriesColor(i), 0.12),
        pointBackgroundColor: seriesColor(i),
        borderWidth: 2,
        pointRadius: 3,
      };
    }),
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
        ticks: { stepSize: 25, display: false },
        pointLabels: { font: { size: 12, weight: 600 } },
      },
    },
  },
}));

const trendChart = computed<ChartConfiguration>(() => {
  const series = picked.value.map((r) => trends.value[r.admCd]).filter(Boolean);
  const labels = [...new Set(series.flatMap((s) => s.points.map((p) => p.ym)))].sort();
  return {
    type: 'line',
    data: {
      labels,
      datasets: series.map((s, i) => ({
        label: details.value[s.admCd]?.region.admNm ?? s.name,
        data: labels.map((ym) => {
          const v = s.points.find((p) => p.ym === ym)?.medianPpm2;
          return v === undefined ? null : Math.round(v);
        }),
        borderColor: seriesColor(i),
        backgroundColor: seriesColor(i),
        spanGaps: true,
        tension: 0.35,
        pointRadius: 0,
        pointHoverRadius: 4,
        borderWidth: 2,
      })),
    },
    options: {
      interaction: { mode: 'index', intersect: false },
      plugins: { legend: { position: 'bottom' } },
      scales: {
        x: { grid: { display: false }, ticks: { maxTicksLimit: 8, maxRotation: 0 } },
        y: { title: { display: true, text: '㎡당 중위 매매가 (만 원)' } },
      },
    },
  };
});

const sections = computed<CompareSection[]>(() => {
  const ds = picked.value.map((r) => details.value[r.admCd]);
  const pct = (v: number | null) => (v === null ? '-' : formatPercent(v * 100));
  const scoreFmt = (v: number | null) => (v === null ? '표본 부족' : formatNumber(v));
  const metrics = ds[0]?.score?.items ?? [];
  return [
    {
      title: '종합',
      rows: [
        {
          label: '합산 점수',
          values: ds.map((d) => d.score?.total ?? null),
          format: (v) => (v === null ? '-' : `${formatNumber(v)} / 1100`),
          better: 'high',
          bar: 1100,
        },
        {
          label: '서울 순위',
          values: ds.map((d) => d.score?.rankInSido ?? null),
          format: (v) => (v === null ? '-' : `${v}위`),
          better: 'low',
        },
        ...GROUP_ORDER.map((g) => {
          const max = ds[0]?.score?.groups.find((x) => x.group === g)?.max ?? 300;
          return {
            label: GROUP_LABEL[g],
            values: ds.map((d) => d.score?.groups.find((x) => x.group === g)?.score ?? null),
            format: (v: number | null) => (v === null ? '-' : `${formatNumber(v)} / ${max}`),
            better: 'high' as const,
            bar: max,
          };
        }),
      ],
    },
    {
      title: '시세·인구',
      rows: [
        {
          label: '빌라 중위 매매가',
          values: ds.map((d) => d.stat?.medianPrice ?? null),
          format: formatManwon,
          better: null,
          hint: '최근 12개월 연립·다세대 매매 중위값',
        },
        {
          label: '공시가 배수',
          values: ds.map((d) => d.stat?.medianPriceRatio ?? null),
          format: formatRatio,
          better: 'low',
          hint: '매매가 ÷ 공시가. 낮을수록 덜 부풀려진 가격',
        },
        {
          label: '12개월 가격 변화',
          values: ds.map((d) =>
            (d.stat?.priceChange12m ?? null) === null ? null : d.stat!.priceChange12m! * 100,
          ),
          format: (v) => (v === null ? '-' : `${v > 0 ? '+' : ''}${v.toFixed(1)}%`),
          better: 'high',
        },
        {
          label: '인구',
          values: ds.map((d) => d.stat?.population ?? null),
          format: (v) => (v === null ? '-' : `${formatNumber(v)}명`),
          better: null,
        },
        {
          label: '1인 가구 비율',
          values: ds.map((d) => d.stat?.singleRatio ?? null),
          format: pct,
          better: 'high',
          hint: '높을수록 원룸·투룸 임대 수요가 많음',
        },
        {
          label: '매물 수',
          values: ds.map((d) => d.stat?.listingCount ?? null),
          format: (v) => (v === null ? '-' : `${v}건`),
          better: null,
        },
        {
          label: '걸친 구역 수',
          values: ds.map((d) => d.stat?.zoneCount ?? null),
          format: (v) => (v === null ? '-' : `${v}곳`),
          better: null,
          hint: '정비사업·규제 구역 등',
        },
      ],
    },
    {
      title: '항목별 점수 (0~100, 서울 백분위)',
      rows: metrics.map((m) => ({
        label: m.label,
        hint: m.formula,
        values: ds.map((d) => d.score?.items.find((x) => x.metric === m.metric)?.score ?? null),
        format: scoreFmt,
        better: 'high' as const,
        bar: 100,
        sub: ds.map((d) => {
          const it = d.score?.items.find((x) => x.metric === m.metric);
          if (!it || it.raw === null) return null;
          const raw = Math.abs(it.raw) < 10 ? it.raw.toFixed(2) : formatNumber(it.raw);
          return `실측 ${raw}${it.unit ?? ''}`;
        }),
      })),
    },
  ];
});

onMounted(async () => {
  loadMissing();
  try {
    const [w, rec] = await Promise.all([watchApi.overview(), regionApi.recommendations('11', undefined, 8)]);
    watched.value = w.regions.map((r) => ({ admCd: r.admCd, name: r.name }));
    top.value = rec;
  } catch {
    /* 추천은 없어도 된다 */
  }
});
watch(() => store.regions.map((r) => r.admCd).join(','), loadMissing);

const screen = useScreenStore();
function pushContext() {
  screen.set(
    'compare',
    '지역 비교',
    {
      tab: 'regions',
      regions: picked.value.map((r) => {
        const d = details.value[r.admCd];
        return {
          admCd: r.admCd,
          name: d.region.fullNm,
          total: d.score?.total,
          rank: d.score?.rankInSido,
          groups: Object.fromEntries((d.score?.groups ?? []).map((g) => [g.label, Math.round(g.score)])),
          medianPrice: d.stat?.medianPrice,
          priceChange12m: d.stat?.priceChange12m,
        };
      }),
    },
    [
      '비교 중인 동들 중 어디가 투자에 제일 나아?',
      '각 동의 약점을 정리해줘',
      '월세 수익 목적이면 어디를 골라야 해?',
    ],
  );
}
watch(picked, pushContext, { immediate: true });
// 비교 탭 안에서 지역/매물을 오가면(KeepAlive) 채팅 문맥을 다시 올린다.
onActivated(pushContext);
</script>

<template>
  <div class="stack">
    <!-- 담기 -->
    <div class="card picker">
      <div class="pick-row">
        <div class="search">
          <Icon name="search" :size="16" class="si" />
          <input
            v-model="query"
            :disabled="full"
            @input="search"
            :placeholder="
              full ? `최대 ${MAX_COMPARE}곳까지 비교할 수 있어요` : '비교할 동 검색 (예: 서교동, 신림동)'
            "
          />
          <ul v-if="results.length" class="dropdown">
            <li v-for="r in results" :key="r.admCd" @click="add(r.admCd, r.fullNm)">{{ r.fullNm }}</li>
          </ul>
        </div>
        <div class="selected">
          <span
            v-for="(r, i) in store.regions"
            :key="r.admCd"
            class="sel"
            :style="{ borderColor: seriesColor(i) }"
          >
            <i :style="{ background: seriesColor(i) }"></i>{{ details[r.admCd]?.region.admNm ?? r.name }}
            <button class="x" title="빼기" @click="store.removeRegion(r.admCd)">
              <Icon name="x" :size="13" />
            </button>
          </span>
          <span v-for="n in MAX_COMPARE - store.regions.length" :key="`e${n}`" class="sel empty">빈 칸</span>
        </div>
      </div>
      <div v-if="!full && (watched.length || top.length)" class="quick">
        <span class="muted small">빠르게 담기</span>
        <button
          v-for="w in watched.filter((w) => !store.hasRegion(w.admCd))"
          :key="w.admCd"
          class="small soft"
          @click="add(w.admCd, w.name)"
        >
          <Icon name="star" :size="12" /> {{ w.name }}
        </button>
        <button
          v-for="r in top.filter((r) => !store.hasRegion(r.admCd)).slice(0, 6)"
          :key="r.admCd"
          class="small"
          @click="add(r.admCd, r.fullNm)"
        >
          {{ r.rank }}위 {{ r.admNm }}
        </button>
      </div>
    </div>

    <EmptyState
      v-if="!store.regions.length"
      icon="compare"
      title="비교할 동을 2곳 이상 담아 주세요"
      desc="지도에서 동을 고른 뒤 '비교 담기'를 누르거나, 위에서 검색해 바로 담을 수 있어요. 점수 구성, 시세 추이, 인구 구조를 나란히 봅니다."
    >
      <RouterLink to="/map" class="btn primary"><Icon name="map" :size="15" /> 지도에서 고르기</RouterLink>
    </EmptyState>

    <template v-else>
      <div v-if="loading && !picked.length" class="card muted">불러오는 중…</div>

      <!-- 동 카드 -->
      <div class="heads" :style="{ '--n': Math.max(2, picked.length) }">
        <div v-for="(r, i) in picked" :key="r.admCd" class="card head" :style="{ '--c': seriesColor(i) }">
          <div class="head-top">
            <div class="min0">
              <div class="muted small">{{ details[r.admCd].region.sggNm }}</div>
              <div class="hname">{{ details[r.admCd].region.admNm }}</div>
            </div>
            <button class="ghost small" title="비교에서 빼기" @click="store.removeRegion(r.admCd)">
              <Icon name="x" :size="14" />
            </button>
          </div>
          <div class="head-body">
            <ScoreRing
              :value="details[r.admCd].score?.total ?? null"
              :max="1100"
              :size="68"
              :color="seriesColor(i)"
            />
            <div class="small">
              <div>
                서울 <b>{{ details[r.admCd].score?.rankInSido ?? '-' }}위</b>
                <span class="muted">/ {{ details[r.admCd].score?.regionCountInSido }}</span>
              </div>
              <div class="muted">중위 {{ formatManwon(details[r.admCd].stat?.medianPrice) }}</div>
              <span v-if="details[r.admCd].adjustedArea" class="badge warn">조정대상지역</span>
            </div>
          </div>
          <div class="chips">
            <span v-for="s in details[r.admCd].score?.strengths ?? []" :key="s" class="badge good">{{
              s
            }}</span>
            <span v-for="p in details[r.admCd].score?.penalties ?? []" :key="p.code" class="badge danger"
              >−{{ p.points }} {{ p.label }}</span
            >
          </div>
          <RouterLink :to="`/map?adm=${r.admCd}`" class="maplink small"
            >지도에서 보기 <Icon name="arrowRight" :size="13"
          /></RouterLink>
        </div>
      </div>

      <div v-if="store.regions.length === 1" class="card hint">
        <Icon name="info" :size="16" /> 한 곳만 담겼어요. 한 곳 이상 더 담으면 항목별로 어디가 나은지
        표시됩니다.
      </div>

      <!-- 승자 요약 -->
      <div v-if="winners.length" class="card">
        <div class="section-head">
          <div>
            <h3>한눈에 보는 우위</h3>
            <div class="desc">점수 그룹별로 가장 높은 동</div>
          </div>
        </div>
        <div class="winners">
          <div v-for="w in winners" :key="w.group" class="win">
            <div class="muted small">{{ w.label }}</div>
            <div v-if="w.best" class="wname">
              <i :style="{ background: seriesColor(w.best.idx) }"></i>{{ w.best.name }}
            </div>
            <div v-else class="muted">-</div>
          </div>
        </div>
      </div>

      <div v-if="picked.length" class="grid-2">
        <div class="card">
          <div class="section-head">
            <div>
              <h3>점수 구성</h3>
              <div class="desc">그룹별 만점 대비 %</div>
            </div>
          </div>
          <ChartCanvas :config="radar" :height="300" />
        </div>
        <div class="card">
          <div class="section-head">
            <div>
              <h3>시세 추이</h3>
              <div class="desc">최근 24개월 ㎡당 중위 매매가</div>
            </div>
          </div>
          <ChartCanvas :config="trendChart" :height="300" />
        </div>
      </div>

      <div v-if="picked.length" class="card">
        <div class="section-head">
          <div>
            <h3>항목별 상세 비교</h3>
            <div class="desc">초록 칸이 그 항목에서 가장 좋은 동입니다</div>
          </div>
        </div>
        <CompareTable :columns="names" :sections="sections" />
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
  background: var(--surface);
}

.sel i {
  width: 8px;
  height: 8px;
  border-radius: 50%;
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

.quick {
  display: flex;
  gap: 6px;
  align-items: center;
  flex-wrap: wrap;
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
}

.head-top {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
}

.min0 {
  min-width: 0;
}

.hname {
  font-size: 18px;
  font-weight: 800;
  letter-spacing: -0.03em;
}

.head-body {
  display: flex;
  gap: 12px;
  align-items: center;
}

.chips {
  display: flex;
  gap: 4px;
  flex-wrap: wrap;
}

.maplink {
  margin-top: auto;
  display: inline-flex;
  align-items: center;
  gap: 4px;
  font-weight: 600;
}

.hint {
  display: flex;
  gap: 8px;
  align-items: center;
  color: var(--muted);
  background: var(--surface-2);
}

.winners {
  display: grid;
  grid-template-columns: repeat(5, minmax(0, 1fr));
  gap: 10px;
}

.win {
  background: var(--surface-2);
  border-radius: 12px;
  padding: 10px 12px;
}

.wname {
  font-weight: 800;
  margin-top: 2px;
  display: flex;
  align-items: center;
  gap: 6px;
}

.wname i {
  width: 9px;
  height: 9px;
  border-radius: 50%;
  flex: none;
}

@container (max-width: 900px) {
  .heads {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .winners {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@container (max-width: 520px) {
  .heads {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
