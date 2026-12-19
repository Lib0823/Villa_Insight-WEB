<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue';
import { RouterLink, useRouter } from 'vue-router';
import { regionApi, watchApi } from '@/api';
import type { AlertView, RegionSummary, WatchOverview } from '@/api/types';
import TrendChart from '@/components/TrendChart.vue';
import { useAlertStore } from '@/stores/alerts';
import { useScreenStore } from '@/stores/screen';
import { watchContext } from '@/utils/screenContext';
import { formatDate, formatManwon, formatNumber, formatPercent, formatRatio } from '@/utils/format';

const router = useRouter();
const alertStore = useAlertStore();
const data = ref<WatchOverview | null>(null);
const error = ref('');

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

const compareListings = computed(() => data.value?.listings.filter((l) => l.inCompare && l.summary) ?? []);
const compareRegions = computed(() => data.value?.regions.filter((r) => r.inCompare) ?? []);

const search = reactive({ name: '', area: null as RegionSummary | null, maxPrice: undefined as number | undefined,
  minArea: undefined as number | undefined, maxArea: undefined as number | undefined });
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

async function setCompare(watchId: number, value: boolean) {
  await watchApi.setCompare(watchId, value);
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
  Object.assign(search, { name: '', area: null, maxPrice: undefined, minArea: undefined, maxArea: undefined });
  areaQuery.value = '';
  await load();
}

async function deleteSearch(id: number) {
  await watchApi.deleteSearch(id);
  await load();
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
    <div v-if="error" class="card" style="color: var(--danger)">{{ error }}</div>
    <template v-if="data">
      <div class="card conclusion" :class="data.unreadAlerts ? 'warn' : 'good'">
        <div class="row" style="justify-content: space-between">
          <h2>새 알림 {{ data.unreadAlerts }}건</h2>
          <button class="small" @click="readAll" :disabled="!data.unreadAlerts">모두 읽음</button>
        </div>
        <ul class="alerts">
          <li v-for="a in data.alerts.slice(0, 15)" :key="a.id" :class="{ read: a.read }" @click="openAlert(a)">
            <div><b>{{ a.title }}</b></div>
            <div class="muted small">{{ a.body }} · {{ formatDate(a.createdAt) }}</div>
          </li>
        </ul>
        <div v-if="!data.alerts.length" class="muted small">알림이 없습니다.</div>
      </div>

      <div class="card">
        <h3>관심 빌라 {{ data.listings.length }}</h3>
        <div v-if="!data.listings.length" class="muted small">매물 분석 화면에서 ☆ 관심 저장을 누르면 여기에 모입니다.</div>
        <div v-else class="scroll-x">
          <table class="compare">
            <thead>
              <tr>
                <th></th>
                <th v-for="l in compareListings" :key="l.watchId">
                  <RouterLink :to="`/listings/${l.listingId}`">{{ l.title }}</RouterLink>
                </th>
              </tr>
            </thead>
            <tbody>
              <tr><td class="muted">판정</td><td v-for="l in compareListings" :key="l.watchId">{{ l.summary!.verdict }}</td></tr>
              <tr><td class="muted">빌라 점수</td><td v-for="l in compareListings" :key="l.watchId" class="num">{{ formatNumber(l.summary!.villaScore) }}</td></tr>
              <tr><td class="muted">가격</td><td v-for="l in compareListings" :key="l.watchId" class="num">{{ formatManwon(l.summary!.askingPrice) }}</td></tr>
              <tr><td class="muted">전용면적</td><td v-for="l in compareListings" :key="l.watchId" class="num">{{ formatNumber(l.summary!.area, 1) }}㎡</td></tr>
              <tr><td class="muted">공시가 배수</td><td v-for="l in compareListings" :key="l.watchId" class="num">{{ formatRatio(l.summary!.officialRatio) }}</td></tr>
              <tr><td class="muted">팔기 쉬운 정도</td><td v-for="l in compareListings" :key="l.watchId" class="num">{{ formatNumber(l.summary!.liquidity) }} / 20</td></tr>
              <tr><td class="muted">남은 리스크</td><td v-for="l in compareListings" :key="l.watchId" class="num">{{ l.summary!.openRisks }}건</td></tr>
              <tr><td class="muted">필요 현금</td><td v-for="l in compareListings" :key="l.watchId" class="num">{{ formatManwon(l.summary!.cashNeeded) }}</td></tr>
              <tr><td class="muted">임대 연 수익률</td><td v-for="l in compareListings" :key="l.watchId" class="num">{{ formatPercent(l.summary!.rentalYield) }}</td></tr>
              <tr><td class="muted">6년 수익률</td><td v-for="l in compareListings" :key="l.watchId" class="num">{{ formatPercent(l.summary!.totalReturn) }}</td></tr>
            </tbody>
          </table>
          <ul class="chips">
            <li v-for="l in data.listings" :key="l.watchId">
              <label><input type="checkbox" :checked="l.inCompare" @change="setCompare(l.watchId, !l.inCompare)" /> {{ l.title }}</label>
              <button class="small" @click="remove('LISTING', String(l.listingId))">해제</button>
            </li>
          </ul>
        </div>
      </div>

      <div class="card">
        <h3>관심 지역 {{ data.regions.length }}</h3>
        <div v-if="!data.regions.length" class="muted small">지도에서 동을 고르고 ☆ 관심 저장을 누르세요.</div>
        <template v-else>
          <div class="scroll-x">
            <table class="compare">
              <thead>
                <tr>
                  <th>항목 점수</th>
                  <th v-for="r in compareRegions" :key="r.watchId">
                    <RouterLink :to="`/map?adm=${r.admCd}`">{{ r.name }}</RouterLink>
                  </th>
                </tr>
              </thead>
              <tbody>
                <tr>
                  <td><b>합산</b></td>
                  <td v-for="r in compareRegions" :key="r.watchId" class="num"><b>{{ formatNumber(r.total) }}</b> <span class="muted small">{{ r.rank }}위</span></td>
                </tr>
                <tr v-for="(label, key) in METRIC_LABELS" :key="key">
                  <td class="muted">{{ label }}</td>
                  <td v-for="r in compareRegions" :key="r.watchId" class="num">
                    {{ r.itemScores[key] === null || r.itemScores[key] === undefined ? '표본 부족' : formatNumber(r.itemScores[key]) }}
                  </td>
                </tr>
              </tbody>
            </table>
          </div>
          <h4 style="margin-top: 12px">시세 확산 차트</h4>
          <TrendChart :series="compareRegions.map((r) => r.trend)" :height="260" />
          <ul class="chips">
            <li v-for="r in data.regions" :key="r.watchId">
              <label><input type="checkbox" :checked="r.inCompare" @change="setCompare(r.watchId, !r.inCompare)" /> {{ r.name }}</label>
              <button class="small" @click="remove('REGION', r.admCd)">해제</button>
            </li>
          </ul>
        </template>
      </div>

      <div class="grid-2">
        <div class="card">
          <h3>저장한 검색 조건</h3>
          <ul class="plain">
            <li v-for="s in data.savedSearches" :key="s.id" class="row" style="justify-content: space-between">
              <div>
                <b>{{ s.name }}</b>
                <div class="muted small">
                  {{ s.criteria.sggCd ?? s.criteria.admCd ?? '전체' }}
                  {{ s.criteria.maxPrice ? `· ${formatManwon(s.criteria.maxPrice)} 이하` : '' }}
                  {{ s.criteria.minArea || s.criteria.maxArea ? `· ${s.criteria.minArea ?? 0}~${s.criteria.maxArea ?? '∞'}㎡` : '' }}
                </div>
              </div>
              <button class="small" @click="deleteSearch(s.id)">삭제</button>
            </li>
          </ul>
          <form class="stack" style="gap: 8px; margin-top: 12px" @submit.prevent="saveSearch">
            <input v-model="search.name" placeholder="이름 (예: 관악 3억 이하)" />
            <div class="row" style="position: relative">
              <select v-model="areaScope"><option value="sgg">구 단위</option><option value="dong">동 단위</option></select>
              <input v-model="areaQuery" @input="findArea" placeholder="지역 검색" style="flex: 1" />
              <ul v-if="areaResults.length" class="results card">
                <li v-for="r in areaResults" :key="r.admCd" @click="pickArea(r)">{{ r.fullNm }}</li>
              </ul>
            </div>
            <div class="row">
              <input v-model.number="search.maxPrice" type="number" placeholder="최고가(만)" style="flex: 1" />
              <input v-model.number="search.minArea" type="number" placeholder="최소㎡" style="width: 80px" />
              <input v-model.number="search.maxArea" type="number" placeholder="최대㎡" style="width: 80px" />
            </div>
            <button class="primary" type="submit" :disabled="!search.name">조건 저장</button>
          </form>
        </div>
        <div class="card">
          <h3>알림 규칙</h3>
          <table class="small">
            <tbody>
              <tr v-for="r in data.alertRules" :key="r.type">
                <td><b>{{ r.label }}</b><div class="muted">{{ r.description }}</div></td>
                <td class="num">{{ r.count }}</td>
              </tr>
            </tbody>
          </table>
        </div>
      </div>
    </template>
  </div>
</template>

<style scoped>
.alerts,
.plain,
.chips {
  list-style: none;
  padding: 0;
  margin: 8px 0 0;
}

.alerts li {
  padding: 8px 0;
  border-bottom: 1px solid var(--border);
  cursor: pointer;
}

.alerts li.read {
  opacity: 0.55;
}

.plain li {
  padding: 8px 0;
  border-bottom: 1px solid var(--border);
}

.chips {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.chips li {
  display: flex;
  gap: 6px;
  align-items: center;
  border: 1px solid var(--border);
  border-radius: 8px;
  padding: 4px 8px;
  font-size: 12px;
}

.scroll-x {
  overflow-x: auto;
}

.compare th {
  min-width: 160px;
}

.results {
  position: absolute;
  top: 38px;
  left: 0;
  right: 0;
  z-index: 50;
  list-style: none;
  margin: 0;
  padding: 4px;
  max-height: 240px;
  overflow: auto;
}

.results li {
  padding: 6px 8px;
  cursor: pointer;
}

.results li:hover {
  background: var(--accent-soft);
}

@media (max-width: 640px) {
  .compare th {
    min-width: 128px;
  }
}
</style>
