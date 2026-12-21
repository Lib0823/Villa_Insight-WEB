<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { listingApi, mapApi, mapExtraApi, regionApi, watchApi, zoneApi } from '@/api';
import type {
  AreaSummary,
  ListingItem,
  MapLayer,
  MapValues,
  Recommendation,
  RegionDetail,
  RegionSummary,
  RegionTrend,
  ZoneCatalog,
  ZoneGroupView,
  ZoneHit,
  ZoneLayerView,
  ZoneNotice,
} from '@/api/types';
import LayerPanel from '@/components/LayerPanel.vue';
import ListingForm from '@/components/ListingForm.vue';
import ListingTable from '@/components/ListingTable.vue';
import NoticeList from '@/components/NoticeList.vue';
import RecommendationList from '@/components/RecommendationList.vue';
import RegionMap from '@/components/RegionMap.vue';
import RegionPanel from '@/components/RegionPanel.vue';
import StatsStrip from '@/components/StatsStrip.vue';
import { scoreGradient } from '@/utils/mapPalette';
import { useThemeStore } from '@/stores/theme';
import { isMobile } from '@/utils/viewport';
import { mapContext, regionSnapshot } from '@/utils/screenContext';
import { useScreenStore } from '@/stores/screen';

const SIDO = '11';
/** 동 바탕색을 끈 상태. 행정동은 경계선만 보인다. */
const NO_FILL = 'NONE';
/** 지도에 순위 배지를 붙일 추천 동 수. */
const RANK_BADGES = 10;
const LISTING_SOURCES = ['ONBID', 'AUCTION', 'LH', 'MANUAL', 'CLIP'];
/** 서울 전체 공매 매물이 500건 남짓이라 지도 핀에 다 꽂을 수 있게 넉넉히. */
const ALL_LIMIT = 800;

const route = useRoute();
const router = useRouter();
const theme = useThemeStore();

const geojson = ref<GeoJSON.FeatureCollection | null>(null);
const layers = ref<MapLayer[]>([]);
const layer = ref('TOTAL');
const values = ref<MapValues | null>(null);
const summary = ref<AreaSummary | null>(null);
const recommendations = ref<Recommendation[]>([]);
const selected = ref<string | null>(null);
const detail = ref<RegionDetail | null>(null);
const trend = ref<RegionTrend | null>(null);
const zoneHits = ref<ZoneHit[]>([]);
const regionNotices = ref<ZoneNotice[]>([]);
const recentNotices = ref<ZoneNotice[]>([]);
const listings = ref<ListingItem[]>([]);
/** 동에 매물이 없으면 같은 구 매물을 대신 보여 준다. */
const listingScope = ref<'all' | 'dong' | 'sgg'>('all');
const watchedRegions = ref<Set<string>>(new Set());
const tab = ref<'region' | 'rank' | 'listings'>('rank');
const showForm = ref(false);
const query = ref('');
const results = ref<RegionSummary[]>([]);
const sggFilter = ref<string | undefined>();
const loadError = ref('');

const catalog = ref<ZoneCatalog | null>(null);
const visibleLayers = ref<Set<string>>(new Set());
const zones = ref<GeoJSON.FeatureCollection | null>(null);
const showListings = ref(true);
// 거래 분포: 처음 켤 때 한 번 받는다(서울 전체 약 2만 점).
const showTrades = ref(false);
const tradeDots = ref<[number, number, number, number][]>([]);
watch(showTrades, async (on) => {
  if (on && !tradeDots.value.length) {
    try {
      tradeDots.value = await mapExtraApi.tradeDensity(6);
    } catch {
      showTrades.value = false;
    }
  }
});
const panelEl = ref<HTMLElement>();

const layerDescription = computed(() => layers.value.find((l) => l.code === layer.value)?.description ?? '');

const zoneLayerMap = computed<Record<string, ZoneLayerView>>(() =>
  Object.fromEntries((catalog.value?.groups ?? []).flatMap((g) => g.layers.map((l) => [l.code, l]))),
);

const ranks = computed(() =>
  recommendations.value
    .slice(0, RANK_BADGES)
    .map((r) => ({ admCd: r.admCd, rank: r.rank, label: `${r.rank}위 ${r.sggNm} ${r.admNm}` })),
);

async function loadBase() {
  try {
    [geojson.value, layers.value, summary.value, recommendations.value, catalog.value] = await Promise.all([
      mapApi.boundaries(SIDO),
      mapApi.layers(),
      regionApi.summary('sido', SIDO),
      regionApi.recommendations(SIDO),
      zoneApi.catalog(SIDO),
    ]);
    visibleLayers.value = new Set(
      catalog.value.groups.filter((g) => g.defaultVisible).flatMap((g) => g.layers.map((l) => l.code)),
    );
    await Promise.all([loadValues(), loadZones()]);
    recentNotices.value = await zoneApi.recentNotices(6);
    const overview = await watchApi.overview();
    watchedRegions.value = new Set(overview.regions.map((r) => r.admCd));
    listings.value = await listingApi.list({ limit: ALL_LIMIT, sources: LISTING_SOURCES });
    listingScope.value = 'all';
  } catch (e) {
    loadError.value = `데이터를 불러오지 못했습니다: ${(e as Error).message}`;
  }
}

async function loadValues() {
  values.value = layer.value === NO_FILL ? null : await mapApi.values(SIDO, layer.value);
}

async function loadZones() {
  const codes = [...visibleLayers.value];
  zones.value = codes.length ? await zoneApi.features(codes, SIDO) : null;
}

function toggleLayer(code: string) {
  const next = new Set(visibleLayers.value);
  if (next.has(code)) next.delete(code);
  else next.add(code);
  visibleLayers.value = next;
}

function setGroup(group: ZoneGroupView, on: boolean) {
  const next = new Set(visibleLayers.value);
  group.layers.forEach((l) => (on ? next.add(l.code) : next.delete(l.code)));
  visibleLayers.value = next;
}

async function select(admCd: string) {
  selected.value = admCd;
  // 휴대폰은 패널이 지도 아래에 있어, 동을 누르면 정보가 보이게 내려 준다.
  if (isMobile()) window.setTimeout(() => panelEl.value?.scrollIntoView({ behavior: 'smooth' }), 150);
  tab.value = 'region';
  showForm.value = false;
  router.replace({ query: { adm: admCd } });
  const [d, t, l, z, n] = await Promise.all([
    regionApi.detail(admCd),
    regionApi.trend(admCd),
    listingApi.list({ admCd, limit: 100, sources: LISTING_SOURCES }),
    zoneApi.inRegion(admCd),
    zoneApi.regionNotices(admCd),
  ]);
  detail.value = d;
  trend.value = t;
  listings.value = l;
  listingScope.value = 'dong';
  if (!l.length) {
    // 행정동 코드 앞 5자리가 시군구 코드다.
    listings.value = await listingApi.list({
      sggCd: admCd.slice(0, 5),
      limit: 100,
      sources: LISTING_SOURCES,
    });
    listingScope.value = 'sgg';
  }
  zoneHits.value = z;
  regionNotices.value = n;
  summary.value = await regionApi.summary('dong', admCd);
}

async function search() {
  results.value = query.value.trim() ? await regionApi.search(query.value.trim()) : [];
}

async function pick(r: RegionSummary) {
  results.value = [];
  query.value = r.fullNm;
  sggFilter.value = r.sggCd;
  recommendations.value = await regionApi.recommendations(SIDO, r.sggCd);
  await select(r.admCd);
}

async function resetArea() {
  sggFilter.value = undefined;
  query.value = '';
  selected.value = null;
  detail.value = null;
  router.replace({ query: {} });
  tab.value = 'rank';
  summary.value = await regionApi.summary('sido', SIDO);
  recommendations.value = await regionApi.recommendations(SIDO);
  listings.value = await listingApi.list({ limit: ALL_LIMIT, sources: LISTING_SOURCES });
  listingScope.value = 'all';
}

async function toggleWatch() {
  if (!selected.value) return;
  const id = selected.value;
  if (watchedRegions.value.has(id)) {
    await watchApi.remove('REGION', id);
    watchedRegions.value.delete(id);
  } else {
    await watchApi.add('REGION', id);
    watchedRegions.value.add(id);
  }
  watchedRegions.value = new Set(watchedRegions.value);
}

function openListing(id: number) {
  router.push(`/listings/${id}`);
}

function onCreated(item: ListingItem) {
  showForm.value = false;
  router.push(`/listings/${item.id}`);
}

watch(layer, loadValues);
watch(visibleLayers, loadZones);

// 채팅이 "지금 보고 있는 화면"을 알 수 있게 요약을 올린다.
const screen = useScreenStore();
watch(
  [detail, zoneHits, regionNotices, tab, layer, visibleLayers, summary, listings, sggFilter],
  () => {
    const region = detail.value && selected.value ? regionSnapshot(detail.value, zoneHits.value, regionNotices.value) : null;
    const name = detail.value?.region.admNm;
    screen.set(
      'map',
      '지도',
      mapContext({
        tab: tab.value,
        layerLabel: layer.value === NO_FILL ? '색칠 없음' : (layers.value.find((l) => l.code === layer.value)?.label ?? layer.value),
        visibleZoneLayers: [...visibleLayers.value].map((c) => zoneLayerMap.value[c]?.label ?? c),
        summary: summary.value,
        region,
        sggFilter: sggFilter.value,
        listings: tab.value === 'listings' ? listings.value : undefined,
      }),
      region
        ? [`${name} 점수가 왜 이렇게 나왔어?`, `${name}에 걸린 구역·규제가 무슨 뜻이야?`, `${name}이 비슷한 동들보다 나은 점과 아쉬운 점은?`]
        : ['지금 지도 색은 무엇을 뜻해?', '추천 순위 1위 동은 왜 1위야?', '초보가 빌라 동네 고를 때 어떤 점수를 먼저 봐야 해?'],
    );
  },
  { immediate: true, deep: false },
);

onMounted(async () => {
  await loadBase();
  const adm = route.query.adm;
  if (typeof adm === 'string') await select(adm);
});
</script>

<template>
  <div class="map-page">
    <div class="toolbar card">
      <div class="controls">
        <div class="search">
          <input v-model="query" @input="search" placeholder="지역 검색 (예: 관악구, 인헌동)" />
          <ul v-if="results.length" class="results card">
            <li v-for="r in results" :key="r.admCd" @click="pick(r)">{{ r.fullNm }}</li>
          </ul>
        </div>
        <select v-model="layer" :title="layerDescription">
          <option value="TOTAL">바탕색: 추천 점수</option>
          <option v-for="l in layers.filter((x) => x.code !== 'TOTAL')" :key="l.code" :value="l.code">
            바탕색: {{ l.label }}
          </option>
          <option :value="NO_FILL">바탕색: 없음 (경계선만)</option>
        </select>
        <button v-if="selected || sggFilter" @click="resetArea">← 서울 전체</button>
      </div>
      <StatsStrip :summary="summary" />
    </div>
    <div v-if="loadError" class="card" style="color: var(--danger)">{{ loadError }}</div>
    <div class="body">
      <div class="map-wrap card">
        <RegionMap
          :geojson="geojson"
          :values="values"
          :selected="selected"
          :zones="zones"
          :zone-layers="zoneLayerMap"
          :ranks="ranks"
          :listings="listings"
          :show-listings="showListings"
          :trade-dots="tradeDots"
          :show-trades="showTrades"
          @select="select"
          @open-listing="openListing"
        />
        <LayerPanel
          :catalog="catalog"
          :visible="visibleLayers"
          :listing-count="listings.length"
          v-model:show-listings="showListings"
          v-model:show-trades="showTrades"
          :trade-count="tradeDots.length"
          @toggle-layer="toggleLayer"
          @set-group="setGroup"
        />
        <div v-if="values" class="scale-legend">
          <div class="scale-title">{{ values.label }}</div>
          <div class="scale" :style="{ background: scoreGradient(theme.isDark) }"></div>
          <div class="scale-ends"><span>낮음</span><span>높음 (좋음)</span></div>
          <div class="rank-hint"><span class="badge-dot">1</span> 추천 순위 TOP {{ ranks.length }}</div>
        </div>
      </div>
      <aside ref="panelEl" class="panel">
        <div class="tabs">
          <button :class="{ on: tab === 'region' }" :disabled="!detail" @click="tab = 'region'">
            {{ detail ? detail.region.admNm : '동 정보' }}
          </button>
          <button :class="{ on: tab === 'rank' }" @click="tab = 'rank'">추천 순위</button>
          <button :class="{ on: tab === 'listings' }" @click="tab = 'listings'">
            매물 <span class="tab-count">{{ listings.length }}</span>
          </button>
        </div>
        <div class="panel-body">
          <RegionPanel
            v-if="tab === 'region' && detail"
            :detail="detail"
            :trend="trend"
            :zones="zoneHits"
            :notices="regionNotices"
            :watched="watchedRegions.has(detail.region.admCd)"
            @toggle-watch="toggleWatch"
          />
          <div v-else-if="tab === 'rank'" class="stack">
            <div class="card">
              <h3>추천 순위 {{ sggFilter ? `· ${query.split(' ')[1] ?? ''}` : '· 서울' }}</h3>
              <div class="sample-note">가중치 없이 11개 항목 백분위를 더하고 감점을 뺀 점수 순입니다.</div>
              <RecommendationList :items="recommendations" :selected="selected" @select="select" />
            </div>
            <div v-if="recentNotices.length" class="card">
              <h3>최근 서울시 고시·공고</h3>
              <NoticeList :notices="recentNotices" compact />
            </div>
          </div>
          <div v-else class="card">
            <div class="row" style="justify-content: space-between">
              <h3>
                {{
                  !detail
                    ? '살 수 있는 매물 (공매·수의계약·내 매물)'
                    : listingScope === 'sgg'
                      ? `${detail.region.admNm}엔 지금 매물이 없어 같은 구 매물`
                      : `${detail.region.admNm} 매물`
                }}
              </h3>
              <button class="small" @click="showForm = !showForm">+ 주소로 바로 분석</button>
            </div>
            <ListingForm
              v-if="showForm"
              :default-address="detail ? detail.region.fullNm + ' ' : ''"
              @created="onCreated"
              @cancel="showForm = false"
            />
            <ListingTable :listings="listings" />
            <div class="sample-note" style="margin-top: 8px">
              온비드 공매(입찰 예정·수의계약 가능)를 매시간 새로 받고, 낙찰·마감된 물건은 자동으로 내립니다.
              중개업소 호가 매물은 공식 API가 없어 자동 수집하지 않으니, 마음에 드는 집은 "주소로 바로
              분석"으로 넣어 보세요.
            </div>
          </div>
        </div>
      </aside>
    </div>
  </div>
</template>

<style scoped>
.map-page {
  display: flex;
  flex-direction: column;
  gap: 12px;
  padding: 12px;
  height: calc(100vh - 52px);
}

/* 검색·바탕색과 선택 지역 지표를 한 줄에 둬서 지도 자리를 넓힌다. 좁으면 지표 줄만 옆으로 넘긴다. */
.toolbar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px 12px;
  padding: 8px 12px;
}

.controls {
  display: flex;
  flex: none;
  align-items: center;
  gap: 8px;
}

/* 옆에 지표 7개가 다 들어갈 자리(약 640px)가 없으면 지표만 아래 한 줄로 내려간다. */
.toolbar > :deep(.kpis) {
  flex: 1 1 640px;
  min-width: 0;
  flex-wrap: nowrap;
  overflow-x: auto;
  scrollbar-width: thin;
}

.search {
  position: relative;
}

.search input {
  width: 220px;
}

.results {
  position: absolute;
  top: 38px;
  left: 0;
  z-index: 1100;
  list-style: none;
  margin: 0;
  padding: 4px;
  width: 320px;
  max-height: 320px;
  overflow: auto;
}

.results li {
  padding: 6px 8px;
  cursor: pointer;
  border-radius: 6px;
}

.results li:hover {
  background: var(--accent-soft);
}

.body {
  flex: 1;
  display: flex;
  gap: 12px;
  min-height: 0;
}

.map-wrap {
  flex: 1;
  padding: 0;
  overflow: hidden;
  position: relative;
}

.scale-legend {
  position: absolute;
  bottom: 14px;
  left: 12px;
  z-index: 900;
  background: var(--glass);
  padding: 8px 12px;
  border-radius: 10px;
  box-shadow: 0 4px 16px rgba(15, 23, 42, 0.16);
  font-size: 12px;
  width: 172px;
}

.scale-title {
  font-weight: 700;
  margin-bottom: 4px;
}

.scale {
  height: 10px;
  border-radius: 999px;
}

.scale-ends {
  display: flex;
  justify-content: space-between;
  color: var(--muted);
  font-size: 11px;
  margin-top: 2px;
}

.rank-hint {
  margin-top: 6px;
  padding-top: 6px;
  border-top: 1px solid var(--border);
  display: flex;
  align-items: center;
  gap: 6px;
}

.badge-dot {
  width: 18px;
  height: 18px;
  border-radius: 50%;
  background: #d4a017;
  color: #fff;
  font-size: 10px;
  font-weight: 700;
  display: grid;
  place-items: center;
  border: 1.5px solid #fff;
  box-shadow: 0 1px 3px rgba(0, 0, 0, 0.3);
}

.panel {
  width: 430px;
  display: flex;
  flex-direction: column;
  min-height: 0;
}

.tabs {
  display: flex;
  gap: 4px;
  margin-bottom: 8px;
  background: var(--track);
  padding: 4px;
  border-radius: 10px;
}

.tabs button {
  flex: 1;
  border: none;
  background: transparent;
  font-weight: 600;
  color: var(--muted);
  border-radius: 8px;
  padding: 6px 8px;
}

.tabs button.on {
  background: var(--surface);
  color: var(--text);
  box-shadow: 0 1px 4px rgba(15, 23, 42, 0.12);
}

.tab-count {
  font-size: 11px;
  background: var(--accent-soft);
  color: var(--accent);
  border-radius: 999px;
  padding: 0 6px;
  margin-left: 2px;
}

.panel-body {
  overflow: auto;
  flex: 1;
}

/* 본문 칸 폭 기준: 채팅을 펼치면 오른쪽 정보 칸을 먼저 줄이고, 더 좁으면 지도 아래로 내린다 */
@container (max-width: 1100px) {
  .panel {
    width: 360px;
  }
}

@container (max-width: 820px) {
  .map-page {
    height: auto;
  }

  .body {
    flex-direction: column;
  }

  .map-wrap {
    height: 60vh;
  }

  .panel {
    width: 100%;
  }
}

/* 휴대폰: 지도를 화면 대부분에, 검색·바탕색은 한 줄씩 꽉 차게, 범례는 작게. PC 배치는 건드리지 않는다. */
@media (max-width: 640px) {
  .map-page {
    padding: 8px;
    gap: 8px;
  }

  .toolbar {
    flex-direction: column;
    align-items: stretch;
    padding: 8px;
    gap: 8px;
  }

  .controls {
    flex-wrap: wrap;
  }

  .controls {
    gap: 6px;
  }

  .search {
    flex: 1 1 100%;
  }

  .search input {
    width: 100%;
  }

  .results {
    width: 100%;
  }

  .controls select {
    flex: 1;
    min-width: 0;
  }

  .map-wrap {
    height: 72svh;
    min-height: 380px;
  }

  .scale-legend {
    bottom: 8px;
    left: 8px;
    width: 132px;
    padding: 6px 8px;
    font-size: 11px;
  }

  .scale-title {
    margin-bottom: 2px;
  }

  .rank-hint {
    margin-top: 4px;
    padding-top: 4px;
  }

  .tabs {
    position: sticky;
    top: 48px;
    z-index: 950;
  }

  .tabs button {
    padding: 8px 4px;
    font-size: 14px;
  }
}
</style>
