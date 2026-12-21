<script setup lang="ts">
import type { ChartConfiguration } from 'chart.js';
import { computed, onMounted, reactive, ref, watch } from 'vue';
import { RouterLink, useRouter } from 'vue-router';
import { regionApi, watchApi } from '@/api';
import type { AlertView, RegionSummary, WatchOverview } from '@/api/types';
import ChartCanvas from '@/components/ui/ChartCanvas.vue';
import EmptyState from '@/components/ui/EmptyState.vue';
import Icon from '@/components/ui/Icon.vue';
import KpiCard from '@/components/ui/KpiCard.vue';
import PageHeader from '@/components/ui/PageHeader.vue';
import ScoreRing from '@/components/ui/ScoreRing.vue';
import Sparkline from '@/components/ui/Sparkline.vue';
import { useAlertStore } from '@/stores/alerts';
import { useCompareStore } from '@/stores/compare';
import { useScreenStore } from '@/stores/screen';
import { toggleListingCompare, toggleRegionCompare } from '@/utils/compareActions';
import { watchContext } from '@/utils/screenContext';
import { SEOUL_SGG, seriesColor } from '@/utils/palette';
import { formatManwon, formatNumber, formatPercent, formatRatio, timeAgo } from '@/utils/format';

const router = useRouter();
const alertStore = useAlertStore();
const compare = useCompareStore();
const data = ref<WatchOverview | null>(null);
const error = ref('');
const alertFilter = ref<'all' | 'unread'>('all');
const showSearchForm = ref(false);

const METRIC_LABELS: Record<string, string> = {
  PUBLIC_PRICE_RATIO: '공시가 배수',
  APT_GAP: '아파트 갭',
  SPREAD_ROOM: '확산 여지',
  RENT_LEVEL: '월세 수준',
  RENT_YIELD: '월세수익률',
  POPULATION: '인구·세대',
  BUS_ROUTES: '버스 노선',
  SUBWAY_WALK: '지하철',
  MART_PRICE: '마트 물가',
  TRADE_ACTIVITY: '거래 활발도',
  NEW_SUPPLY: '신규 공급',
};

const ALERT_META: Record<string, { icon: string; tone: string }> = {
  NEW_LISTING: { icon: 'building', tone: 'accent' },
  REGION_TRADES: { icon: 'trend', tone: 'good' },
  SCORE_CHANGE: { icon: 'chart', tone: 'violet' },
  VERDICT_CHANGE: { icon: 'scale', tone: 'warn' },
  RULE_RECHECK: { icon: 'doc', tone: 'gray' },
};

const summaries = computed(() => data.value?.listings.filter((l) => l.summary).map((l) => l.summary!) ?? []);
const avg = (xs: number[]) => (xs.length ? xs.reduce((a, b) => a + b, 0) / xs.length : null);
const avgYield = computed(() => avg(summaries.value.map((s) => s.rentalYield)));
const buyCount = computed(
  () =>
    summaries.value.filter((s) => s.verdict.includes('매수 검토') && !s.verdict.includes('조건부')).length,
);
const minCash = computed(() =>
  summaries.value.length ? Math.min(...summaries.value.map((s) => s.cashNeeded)) : null,
);
const avgRegionScore = computed(() =>
  avg((data.value?.regions ?? []).map((r) => r.total).filter((v): v is number => v !== null)),
);

const visibleAlerts = computed(() =>
  (data.value?.alerts ?? []).filter((a) => alertFilter.value === 'all' || !a.read).slice(0, 30),
);

function verdictTone(v: string) {
  if (v.includes('보류')) return 'danger';
  if (v.includes('조건부')) return 'warn';
  return 'good';
}

/** 관심 지역 카드: 최근 ㎡당 중위가와 1년 전 대비 */
function trendInfo(r: WatchOverview['regions'][number]) {
  const pts = r.trend.points;
  const values = pts.map((p) => p.medianPpm2);
  const last = values[values.length - 1] ?? null;
  const prev = values.length > 12 ? values[values.length - 13] : (values[0] ?? null);
  const change = last !== null && prev ? ((last - prev) / prev) * 100 : null;
  return { values, last, change };
}

function topItems(r: WatchOverview['regions'][number]) {
  return Object.entries(r.itemScores)
    .filter((e): e is [string, number] => e[1] !== null && e[1] !== undefined)
    .sort((a, b) => b[1] - a[1])
    .slice(0, 3)
    .map(([k, v]) => ({ label: METRIC_LABELS[k] ?? k, v }));
}

const portfolio = computed<ChartConfiguration>(() => ({
  type: 'bubble',
  data: {
    datasets: summaries.value.map((s, i) => ({
      label: s.title,
      data: [{ x: s.cashNeeded, y: s.totalReturn, r: 6 + (s.villaScore / 100) * 16 }],
      backgroundColor: seriesColor(i) + 'b3',
      borderColor: seriesColor(i),
    })),
  },
  options: {
    plugins: {
      legend: { position: 'bottom' },
      tooltip: {
        callbacks: {
          label: (c) => {
            const s = summaries.value[c.datasetIndex];
            return `${s.title}: 현금 ${formatManwon(s.cashNeeded)} · 수익률 ${formatPercent(s.totalReturn)} · 점수 ${Math.round(s.villaScore)}`;
          },
        },
      },
    },
    scales: {
      x: { title: { display: true, text: '필요 현금' }, ticks: { callback: (v) => formatManwon(Number(v)) } },
      y: { title: { display: true, text: '보유 후 총 수익률 (%)' } },
    },
  },
}));

const regionBars = computed<ChartConfiguration>(() => {
  const rs = data.value?.regions ?? [];
  return {
    type: 'bar',
    data: {
      labels: rs.map((r) => r.name.split(' ').slice(-1)[0]),
      datasets: [
        {
          label: '합산 점수',
          data: rs.map((r) => r.total ?? 0),
          backgroundColor: rs.map((_, i) => seriesColor(i)),
          borderRadius: 8,
          maxBarThickness: 36,
        },
      ],
    },
    options: {
      indexAxis: 'y',
      plugins: { legend: { display: false } },
      scales: { x: { min: 0, max: 1100, grid: {} }, y: { grid: { display: false } } },
    },
  };
});

/* 저장 검색 */
const search = reactive({
  name: '',
  area: null as RegionSummary | null,
  maxPrice: undefined as number | undefined,
  minArea: undefined as number | undefined,
  maxArea: undefined as number | undefined,
});
const areaQuery = ref('');
const areaResults = ref<RegionSummary[]>([]);
const areaScope = ref<'sgg' | 'dong'>('sgg');

async function load() {
  try {
    data.value = await watchApi.overview();
    await alertStore.refresh();
  } catch (e) {
    error.value = (e as Error).message;
  }
}

async function openAlert(a: AlertView) {
  await watchApi.read(a.id);
  await alertStore.refresh();
  if (a.link) router.push(a.link);
  else load();
}

async function readAll() {
  await watchApi.readAll();
  await load();
}

async function remove(type: 'LISTING' | 'REGION', id: string) {
  await watchApi.remove(type, id);
  await load();
}

async function findArea() {
  areaResults.value = areaQuery.value.trim() ? await regionApi.search(areaQuery.value.trim()) : [];
}

function pickArea(r: RegionSummary) {
  search.area = r;
  areaQuery.value = areaScope.value === 'sgg' ? r.sggNm : r.fullNm;
  areaResults.value = [];
}

async function saveSearch() {
  if (!search.name) return;
  await watchApi.saveSearch(search.name, {
    sggCd: search.area && areaScope.value === 'sgg' ? search.area.sggCd : null,
    admCd: search.area && areaScope.value === 'dong' ? search.area.admCd : null,
    maxPrice: search.maxPrice ?? null,
    minArea: search.minArea ?? null,
    maxArea: search.maxArea ?? null,
  });
  Object.assign(search, {
    name: '',
    area: null,
    maxPrice: undefined,
    minArea: undefined,
    maxArea: undefined,
  });
  areaQuery.value = '';
  showSearchForm.value = false;
  await load();
}

async function deleteSearch(id: number) {
  await watchApi.deleteSearch(id);
  await load();
}

function areaLabel(c: { sggCd?: string | null; admCd?: string | null }) {
  if (c.sggCd) return SEOUL_SGG[c.sggCd] ?? `구 ${c.sggCd}`;
  if (c.admCd) return `${SEOUL_SGG[c.admCd.slice(0, 5)] ?? ''} 동 지정`.trim();
  return '서울 전체';
}

onMounted(load);

const screen = useScreenStore();
watch(
  data,
  () =>
    screen.set('watch', '내 관심', data.value ? watchContext(data.value) : {}, [
      '관심 동들을 비교해서 정리해줘',
      '관심 매물 중 먼저 볼 만한 건 뭐야?',
      '새 알림이 무슨 뜻이야?',
    ]),
  { immediate: true },
);
</script>

<template>
  <div class="page stack">
    <PageHeader
      icon="star"
      title="내 관심"
      desc="저장한 빌라와 동네의 상태, 새 소식, 저장한 검색 조건을 한곳에서 챙깁니다."
    >
      <RouterLink to="/compare" class="btn"><Icon name="compare" :size="15" /> 비교하기</RouterLink>
      <RouterLink to="/map" class="btn primary"><Icon name="plus" :size="15" /> 지도에서 더 찾기</RouterLink>
    </PageHeader>

    <div v-if="error" class="card" style="color: var(--danger)">{{ error }}</div>

    <template v-if="data">
      <div class="kpis">
        <KpiCard
          label="관심 빌라"
          :value="`${data.listings.length}건`"
          icon="building"
          :sub="summaries.length ? `매수 검토 ${buyCount}건` : '아직 없음'"
        />
        <KpiCard
          label="관심 지역"
          :value="`${data.regions.length}곳`"
          icon="pin"
          tone="violet"
          :sub="avgRegionScore !== null ? `평균 ${formatNumber(avgRegionScore)}점 / 1100` : '아직 없음'"
        />
        <KpiCard
          label="평균 임대 수익률"
          :value="formatPercent(avgYield)"
          icon="coin"
          tone="good"
          sub="관심 빌라 기본 시나리오"
        />
        <KpiCard
          label="가장 적은 필요 현금"
          :value="formatManwon(minCash)"
          icon="wallet"
          tone="gray"
          sub="대출·보증금 뺀 내 돈"
        />
        <KpiCard
          label="새 알림"
          :value="`${data.unreadAlerts}건`"
          icon="bell"
          :tone="data.unreadAlerts ? 'danger' : 'gray'"
          :sub="`전체 ${data.alerts.length}건`"
        />
      </div>

      <div class="main-grid">
        <!-- 관심 빌라 -->
        <section class="card">
          <div class="section-head">
            <div>
              <h3>관심 빌라</h3>
              <div class="desc">매물 분석에서 ☆를 누르면 모여요. 카드를 누르면 분석으로 갑니다.</div>
            </div>
          </div>
          <EmptyState
            v-if="!data.listings.length"
            icon="building"
            title="아직 저장한 빌라가 없어요"
            desc="지도에서 매물을 열고 '관심 저장'을 누르면 판정·수익률·필요 현금을 여기서 한눈에 봅니다."
            compact
          >
            <RouterLink to="/map" class="btn primary small"
              ><Icon name="map" :size="13" /> 매물 찾기</RouterLink
            >
          </EmptyState>
          <div v-else class="lcards">
            <article
              v-for="l in data.listings"
              :key="l.watchId"
              class="lcard"
              @click="router.push(`/listings/${l.listingId}`)"
            >
              <div class="lc-top">
                <span v-if="l.summary" class="badge" :class="verdictTone(l.summary.verdict)">{{
                  l.summary.verdict
                }}</span>
                <span v-else class="badge gray">분석 대기</span>
                <span class="muted small">{{ timeAgo(l.createdAt) }} 저장</span>
              </div>
              <div class="lc-title">{{ l.title }}</div>
              <div class="lc-body">
                <ScoreRing :value="l.summary?.villaScore ?? null" :max="100" :size="58" label="점" />
                <div>
                  <div class="lc-price tnum">{{ formatManwon(l.askingPrice) }}</div>
                  <div v-if="l.summary" class="muted small">
                    {{ formatNumber(l.summary.area, 1) }}㎡ · 공시가
                    {{ formatRatio(l.summary.officialRatio) }}
                  </div>
                </div>
              </div>
              <div v-if="l.summary" class="lc-stats">
                <div>
                  <span>필요 현금</span><b>{{ formatManwon(l.summary.cashNeeded) }}</b>
                </div>
                <div>
                  <span>임대 수익률</span><b>{{ formatPercent(l.summary.rentalYield) }}</b>
                </div>
                <div>
                  <span>보유 후 수익률</span
                  ><b :class="l.summary.totalReturn >= 0 ? 'pos' : 'neg'">{{
                    formatPercent(l.summary.totalReturn)
                  }}</b>
                </div>
                <div>
                  <span>남은 리스크</span
                  ><b :class="l.summary.openRisks ? 'warn' : ''">{{ l.summary.openRisks }}건</b>
                </div>
              </div>
              <div v-if="l.summary" class="liq">
                <span class="muted small">팔기 쉬운 정도</span>
                <div class="track">
                  <div class="fill" :style="{ width: `${(l.summary.liquidity / 20) * 100}%` }"></div>
                </div>
                <span class="small tnum">{{ formatNumber(l.summary.liquidity) }}/20</span>
              </div>
              <div class="lc-actions" @click.stop>
                <button
                  class="small"
                  :class="compare.hasListing(l.listingId) ? 'soft' : ''"
                  @click="toggleListingCompare(l.listingId, l.title)"
                >
                  <Icon :name="compare.hasListing(l.listingId) ? 'check' : 'compare'" :size="13" />
                  {{ compare.hasListing(l.listingId) ? '비교 중' : '비교 담기' }}
                </button>
                <RouterLink
                  :to="{ path: '/tools', query: { price: l.askingPrice ?? undefined } }"
                  class="btn small ghost"
                  ><Icon name="calc" :size="13" /> 계산</RouterLink
                >
                <button class="small ghost" title="관심 해제" @click="remove('LISTING', String(l.listingId))">
                  <Icon name="trash" :size="13" />
                </button>
              </div>
            </article>
          </div>
        </section>

        <!-- 알림 -->
        <aside class="card alerts-card">
          <div class="section-head">
            <div>
              <h3>알림</h3>
              <div class="desc">저장 조건·관심 대상에 생긴 변화</div>
            </div>
            <button class="small ghost" @click="readAll" :disabled="!data.unreadAlerts">모두 읽음</button>
          </div>
          <div class="seg sm">
            <button :class="{ on: alertFilter === 'all' }" @click="alertFilter = 'all'">전체</button>
            <button :class="{ on: alertFilter === 'unread' }" @click="alertFilter = 'unread'">
              안 읽음 {{ data.unreadAlerts }}
            </button>
          </div>
          <ul v-if="visibleAlerts.length" class="feed">
            <li v-for="a in visibleAlerts" :key="a.id" :class="{ read: a.read }" @click="openAlert(a)">
              <span class="aico" :class="ALERT_META[a.type]?.tone ?? 'gray'"
                ><Icon :name="ALERT_META[a.type]?.icon ?? 'bell'" :size="15"
              /></span>
              <div class="min0">
                <div class="atitle">{{ a.title }}<span v-if="!a.read" class="dot"></span></div>
                <div class="muted small abody">{{ a.body }}</div>
                <div class="faint small">{{ timeAgo(a.createdAt) }}</div>
              </div>
            </li>
          </ul>
          <EmptyState
            v-else
            icon="bell"
            :title="alertFilter === 'unread' ? '새 알림이 없어요' : '알림이 없어요'"
            desc="관심 지역 실거래, 점수 변화, 새 매물이 생기면 알려 드려요."
            compact
          />
          <div class="rules">
            <div class="muted small" style="font-weight: 700; margin-bottom: 6px">알림 규칙</div>
            <div v-for="r in data.alertRules" :key="r.type" class="rule" :title="r.description">
              <span class="aico sm" :class="ALERT_META[r.type]?.tone ?? 'gray'"
                ><Icon :name="ALERT_META[r.type]?.icon ?? 'bell'" :size="12"
              /></span>
              <span class="min0 ellip"
                >{{ r.label }} <span class="faint">· {{ r.description }}</span></span
              >
              <b class="tnum">{{ r.count }}</b>
            </div>
          </div>
        </aside>
      </div>

      <div v-if="summaries.length >= 2" class="card">
        <div class="section-head">
          <div>
            <h3>관심 빌라 지도</h3>
            <div class="desc">
              왼쪽 위로 갈수록 적은 돈으로 많이 버는 매물, 원이 클수록 빌라 점수가 높아요.
            </div>
          </div>
        </div>
        <ChartCanvas :config="portfolio" :height="280" />
      </div>

      <!-- 관심 지역 -->
      <section class="card">
        <div class="section-head">
          <div>
            <h3>관심 지역</h3>
            <div class="desc">점수와 최근 ㎡당 매매가 추이. 비교 담기로 나란히 볼 수 있어요.</div>
          </div>
        </div>
        <EmptyState
          v-if="!data.regions.length"
          icon="pin"
          title="아직 저장한 동네가 없어요"
          desc="지도에서 동을 누르고 '관심 저장'을 누르면, 점수 변화와 실거래 소식을 여기서 받아요."
          compact
        >
          <RouterLink to="/map" class="btn primary small"
            ><Icon name="map" :size="13" /> 동네 고르기</RouterLink
          >
        </EmptyState>
        <div v-else class="region-layout">
          <div class="rcards">
            <article
              v-for="(r, i) in data.regions"
              :key="r.watchId"
              class="rcard"
              :style="{ '--c': seriesColor(i) }"
            >
              <div class="rc-head">
                <ScoreRing :value="r.total" :max="1100" :size="58" :color="seriesColor(i)" />
                <div class="min0">
                  <div class="rc-name">{{ r.name.split(' ').slice(-1)[0] }}</div>
                  <div class="muted small">
                    {{ r.name.split(' ').slice(-2, -1)[0] }} · 서울 {{ r.rank ?? '-' }}위
                  </div>
                </div>
              </div>
              <div class="rc-trend">
                <Sparkline :values="trendInfo(r).values" :width="150" :height="38" :color="seriesColor(i)" />
                <div class="rc-tv">
                  <b class="tnum">{{
                    trendInfo(r).last ? `${formatNumber(trendInfo(r).last)}만/㎡` : '-'
                  }}</b>
                  <span
                    v-if="trendInfo(r).change !== null"
                    class="small"
                    :class="trendInfo(r).change! >= 0 ? 'pos' : 'neg'"
                  >
                    {{ trendInfo(r).change! >= 0 ? '▲' : '▼' }}
                    {{ Math.abs(trendInfo(r).change!).toFixed(1) }}%
                  </span>
                </div>
              </div>
              <div class="rc-items">
                <div v-for="t in topItems(r)" :key="t.label" class="ri">
                  <span class="small">{{ t.label }}</span>
                  <div class="track">
                    <div class="fill" :style="{ width: `${t.v}%`, background: seriesColor(i) }"></div>
                  </div>
                  <span class="small tnum">{{ Math.round(t.v) }}</span>
                </div>
              </div>
              <div class="lc-actions">
                <RouterLink :to="`/map?adm=${r.admCd}`" class="btn small"
                  ><Icon name="map" :size="13" /> 지도</RouterLink
                >
                <button
                  class="small"
                  :class="compare.hasRegion(r.admCd) ? 'soft' : ''"
                  @click="toggleRegionCompare(r.admCd, r.name)"
                >
                  <Icon :name="compare.hasRegion(r.admCd) ? 'check' : 'compare'" :size="13" />
                  {{ compare.hasRegion(r.admCd) ? '비교 중' : '비교 담기' }}
                </button>
                <button class="small ghost" title="관심 해제" @click="remove('REGION', r.admCd)">
                  <Icon name="trash" :size="13" />
                </button>
              </div>
            </article>
          </div>
          <div v-if="data.regions.length > 1" class="rchart">
            <div class="muted small" style="font-weight: 700">합산 점수 순</div>
            <ChartCanvas :config="regionBars" :height="Math.max(140, data.regions.length * 44)" />
          </div>
        </div>
      </section>

      <!-- 저장한 검색 조건 -->
      <section class="card">
        <div class="section-head">
          <div>
            <h3>저장한 검색 조건</h3>
            <div class="desc">조건에 맞는 새 매물이 들어오면 알림으로 알려 드려요.</div>
          </div>
          <button
            class="small"
            :class="showSearchForm ? '' : 'primary'"
            @click="showSearchForm = !showSearchForm"
          >
            <Icon :name="showSearchForm ? 'x' : 'plus'" :size="13" />
            {{ showSearchForm ? '닫기' : '조건 추가' }}
          </button>
        </div>
        <form v-if="showSearchForm" class="sform" @submit.prevent="saveSearch">
          <label class="field">
            <span>이름</span>
            <input v-model="search.name" placeholder="예: 관악 3억 이하 투룸" />
          </label>
          <label class="field" style="position: relative">
            <span>지역</span>
            <div class="row">
              <select v-model="areaScope" style="width: 96px">
                <option value="sgg">구 단위</option>
                <option value="dong">동 단위</option>
              </select>
              <input v-model="areaQuery" @input="findArea" placeholder="지역 검색" style="flex: 1" />
            </div>
            <ul v-if="areaResults.length" class="dropdown">
              <li v-for="r in areaResults" :key="r.admCd" @click="pickArea(r)">{{ r.fullNm }}</li>
            </ul>
          </label>
          <label class="field">
            <span>최고가</span>
            <div class="inwrap">
              <input v-model.number="search.maxPrice" type="number" placeholder="제한 없음" /><span
                class="unit"
                >만</span
              >
            </div>
          </label>
          <label class="field">
            <span>전용면적</span>
            <div class="row">
              <input v-model.number="search.minArea" type="number" placeholder="최소" style="flex: 1" />
              <span class="muted">~</span>
              <input v-model.number="search.maxArea" type="number" placeholder="최대" style="flex: 1" />
            </div>
          </label>
          <div class="sform-act">
            <button class="primary" type="submit" :disabled="!search.name">조건 저장</button>
          </div>
        </form>
        <EmptyState
          v-if="!data.savedSearches.length && !showSearchForm"
          icon="filter"
          title="저장한 조건이 없어요"
          desc="'관악구, 3억 이하, 40㎡ 이상'처럼 저장해 두면 맞는 매물이 들어올 때 알려 드려요."
          compact
        />
        <div v-else class="scards">
          <div v-for="s in data.savedSearches" :key="s.id" class="scard">
            <div class="row between">
              <b>{{ s.name }}</b>
              <button class="small ghost" title="삭제" @click="deleteSearch(s.id)">
                <Icon name="trash" :size="13" />
              </button>
            </div>
            <div class="chips">
              <span class="badge gray"><Icon name="pin" :size="11" /> {{ areaLabel(s.criteria) }}</span>
              <span v-if="s.criteria.maxPrice" class="badge gray"
                >{{ formatManwon(s.criteria.maxPrice) }} 이하</span
              >
              <span v-if="s.criteria.minArea || s.criteria.maxArea" class="badge gray"
                >{{ s.criteria.minArea ?? 0 }}~{{ s.criteria.maxArea ?? '' }}㎡</span
              >
            </div>
          </div>
        </div>
      </section>
    </template>
    <div v-else-if="!error" class="card muted">불러오는 중…</div>
  </div>
</template>

<style scoped>
.kpis {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(150px, 1fr));
  gap: 12px;
}

.main-grid {
  display: grid;
  grid-template-columns: minmax(0, 2fr) minmax(280px, 1fr);
  gap: 16px;
  align-items: start;
}

.lcards {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(250px, 1fr));
  gap: 12px;
}

.lcard {
  border: 1px solid var(--border);
  border-radius: 14px;
  padding: 14px;
  display: flex;
  flex-direction: column;
  gap: 10px;
  cursor: pointer;
  transition:
    box-shadow 0.15s,
    border-color 0.15s,
    transform 0.15s;
  background: var(--surface);
}

.lcard:hover {
  border-color: var(--accent-line);
  box-shadow: var(--shadow);
  transform: translateY(-1px);
}

.lc-top {
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.lc-title {
  font-weight: 700;
  font-size: 15px;
  line-height: 1.35;
}

.lc-body {
  display: flex;
  gap: 12px;
  align-items: center;
}

.lc-price {
  font-size: 20px;
  font-weight: 800;
  letter-spacing: -0.03em;
}

.lc-stats {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 6px;
}

.lc-stats > div {
  background: var(--surface-2);
  border-radius: 10px;
  padding: 6px 9px;
  display: flex;
  flex-direction: column;
}

.lc-stats span {
  font-size: 11px;
  color: var(--muted);
}

.lc-stats b {
  font-size: 14px;
  font-variant-numeric: tabular-nums;
}

.pos {
  color: var(--good);
}

.neg {
  color: var(--danger);
}

b.warn {
  color: var(--warn);
}

.liq {
  display: grid;
  grid-template-columns: auto 1fr auto;
  gap: 8px;
  align-items: center;
}

.track {
  height: 6px;
  background: var(--track);
  border-radius: 999px;
  overflow: hidden;
}

.fill {
  height: 100%;
  background: var(--accent);
  border-radius: 999px;
}

.lc-actions {
  display: flex;
  gap: 6px;
  margin-top: auto;
  padding-top: 4px;
}

.lc-actions > :last-child {
  margin-left: auto;
}

.alerts-card {
  display: flex;
  flex-direction: column;
  gap: 10px;
  position: sticky;
  top: 72px;
}

.seg.sm button {
  padding: 4px 10px;
  font-size: 12px;
}

.feed {
  list-style: none;
  margin: 0;
  padding: 0;
  max-height: 380px;
  overflow: auto;
}

.feed li {
  display: flex;
  gap: 10px;
  padding: 10px 6px;
  border-radius: 10px;
  cursor: pointer;
}

.feed li:hover {
  background: var(--surface-2);
}

.feed li.read {
  opacity: 0.55;
}

.aico {
  width: 30px;
  height: 30px;
  border-radius: 10px;
  display: grid;
  place-items: center;
  flex: none;
  background: var(--accent-soft);
  color: var(--accent);
}

.aico.sm {
  width: 22px;
  height: 22px;
  border-radius: 7px;
}

.aico.good {
  background: var(--good-soft);
  color: var(--good);
}

.aico.warn {
  background: var(--warn-soft);
  color: var(--warn);
}

.aico.violet {
  background: var(--violet-soft);
  color: var(--violet);
}

.aico.gray {
  background: var(--track);
  color: var(--muted);
}

.atitle {
  font-weight: 700;
  font-size: 13px;
  display: flex;
  align-items: center;
  gap: 6px;
}

.dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: var(--danger);
  flex: none;
}

.abody {
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.faint {
  color: var(--faint);
}

.min0 {
  min-width: 0;
}

.ellip {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  flex: 1;
}

.rules {
  border-top: 1px solid var(--border);
  padding-top: 10px;
}

.rule {
  display: flex;
  gap: 8px;
  align-items: center;
  font-size: 12px;
  padding: 4px 0;
}

.region-layout {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(220px, 320px);
  gap: 16px;
  align-items: start;
}

.region-layout:has(.rchart) {
  grid-template-columns: minmax(0, 1fr) minmax(220px, 320px);
}

.region-layout:not(:has(.rchart)) {
  grid-template-columns: minmax(0, 1fr);
}

.rcards {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(240px, 1fr));
  gap: 12px;
}

.rcard {
  border: 1px solid var(--border);
  border-top: 4px solid var(--c);
  border-radius: 14px;
  padding: 14px;
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.rc-head {
  display: flex;
  gap: 12px;
  align-items: center;
}

.rc-name {
  font-size: 17px;
  font-weight: 800;
  letter-spacing: -0.03em;
}

.rc-trend {
  display: flex;
  justify-content: space-between;
  align-items: flex-end;
  gap: 8px;
  background: var(--surface-2);
  border-radius: 10px;
  padding: 8px 10px;
}

.rc-tv {
  display: flex;
  flex-direction: column;
  align-items: flex-end;
}

.rc-items {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.ri {
  display: grid;
  grid-template-columns: 72px 1fr 26px;
  gap: 8px;
  align-items: center;
}

.ri .num,
.ri span:last-child {
  text-align: right;
}

.sform {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 12px;
  padding: 14px;
  background: var(--surface-2);
  border-radius: 12px;
  margin-bottom: 14px;
}

.sform-act {
  grid-column: 1 / -1;
  display: flex;
  justify-content: flex-end;
}

.scards {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(220px, 1fr));
  gap: 10px;
}

.scard {
  border: 1px solid var(--border);
  border-radius: 12px;
  padding: 10px 12px;
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.chips {
  display: flex;
  gap: 4px;
  flex-wrap: wrap;
}

@container (max-width: 1100px) {
  .sform {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@container (max-width: 860px) {
  .main-grid,
  .region-layout,
  .region-layout:has(.rchart) {
    grid-template-columns: minmax(0, 1fr);
  }

  .alerts-card {
    position: static;
  }
}

@container (max-width: 520px) {
  .sform {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
