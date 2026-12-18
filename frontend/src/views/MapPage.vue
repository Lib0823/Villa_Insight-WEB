<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { listingApi, mapApi, regionApi, watchApi } from '@/api';
import type {
  AreaSummary,
  ListingItem,
  MapLayer,
  MapValues,
  Recommendation,
  RegionDetail,
  RegionSummary,
  RegionTrend,
} from '@/api/types';
import ChoroplethMap from '@/components/ChoroplethMap.vue';
import ListingForm from '@/components/ListingForm.vue';
import ListingTable from '@/components/ListingTable.vue';
import RecommendationList from '@/components/RecommendationList.vue';
import RegionPanel from '@/components/RegionPanel.vue';
import StatsStrip from '@/components/StatsStrip.vue';

const SIDO = '11';
const route = useRoute();
const router = useRouter();

const geojson = ref<GeoJSON.FeatureCollection | null>(null);
const layers = ref<MapLayer[]>([]);
const layer = ref('TOTAL');
const values = ref<MapValues | null>(null);
const summary = ref<AreaSummary | null>(null);
const recommendations = ref<Recommendation[]>([]);
const selected = ref<string | null>(null);
const detail = ref<RegionDetail | null>(null);
const trend = ref<RegionTrend | null>(null);
const listings = ref<ListingItem[]>([]);
const watchedRegions = ref<Set<string>>(new Set());
const tab = ref<'region' | 'rank' | 'listings'>('rank');
const showForm = ref(false);
const query = ref('');
const results = ref<RegionSummary[]>([]);
const sggFilter = ref<string | undefined>();
const loadError = ref('');

const layerDescription = computed(() => layers.value.find((l) => l.code === layer.value)?.description ?? '');

async function loadBase() {
  try {
    [geojson.value, layers.value, summary.value, recommendations.value] = await Promise.all([
      mapApi.boundaries(SIDO),
      mapApi.layers(),
      regionApi.summary('sido', SIDO),
      regionApi.recommendations(SIDO),
    ]);
    await loadValues();
    const overview = await watchApi.overview();
    watchedRegions.value = new Set(overview.regions.map((r) => r.admCd));
    listings.value = await listingApi.list({ limit: 200, sources: ['ONBID', 'LH', 'MANUAL', 'CLIP'] });
  } catch (e) {
    loadError.value = `데이터를 불러오지 못했습니다: ${(e as Error).message}`;
  }
}

async function loadValues() {
  values.value = await mapApi.values(SIDO, layer.value);
}

async function select(admCd: string) {
  selected.value = admCd;
  tab.value = 'region';
  showForm.value = false;
  router.replace({ query: { adm: admCd } });
  const [d, t, l] = await Promise.all([
    regionApi.detail(admCd),
    regionApi.trend(admCd),
    listingApi.list({ admCd, limit: 100 }),
  ]);
  detail.value = d;
  trend.value = t;
  listings.value = l;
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
  listings.value = await listingApi.list({ limit: 200, sources: ['ONBID', 'LH', 'MANUAL', 'CLIP'] });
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

onMounted(async () => {
  await loadBase();
  const adm = route.query.adm;
  if (typeof adm === 'string') await select(adm);
});
</script>

<template>
  <div class="map-page">
    <div class="toolbar card">
      <div class="search">
        <input v-model="query" @input="search" placeholder="지역 검색 (예: 관악구, 인헌동)" />
        <ul v-if="results.length" class="results card">
          <li v-for="r in results" :key="r.admCd" @click="pick(r)">{{ r.fullNm }}</li>
        </ul>
      </div>
      <select v-model="layer" :title="layerDescription">
        <option v-for="l in layers" :key="l.code" :value="l.code">색칠: {{ l.label }}</option>
      </select>
      <button v-if="selected || sggFilter" @click="resetArea">서울 전체</button>
      <StatsStrip :summary="summary" />
    </div>
    <div v-if="loadError" class="card" style="color: var(--danger)">{{ loadError }}</div>
    <div class="body">
      <div class="map-wrap card">
        <ChoroplethMap
          :geojson="geojson"
          :values="values"
          :selected="selected"
          :listings="listings"
          @select="select"
          @open-listing="openListing"
        />
        <div class="legend small">
          <span>{{ values?.label }}</span>
          <span class="scale"></span>
          <span class="muted">낮음 → 높음 (좋음)</span>
        </div>
      </div>
      <aside class="panel">
        <div class="tabs">
          <button :class="{ on: tab === 'region' }" :disabled="!detail" @click="tab = 'region'">동 점수</button>
          <button :class="{ on: tab === 'rank' }" @click="tab = 'rank'">추천 순위</button>
          <button :class="{ on: tab === 'listings' }" @click="tab = 'listings'">매물 {{ listings.length }}</button>
        </div>
        <div class="panel-body">
          <RegionPanel
            v-if="tab === 'region' && detail"
            :detail="detail"
            :trend="trend"
            :watched="watchedRegions.has(detail.region.admCd)"
            @toggle-watch="toggleWatch"
          />
          <div v-else-if="tab === 'rank'" class="card">
            <h3>추천 순위 {{ sggFilter ? `(${query.split(' ')[1] ?? ''})` : '(서울)' }}</h3>
            <div class="sample-note">합산 점수 순. 가중치 없이 11개 항목 백분위를 더하고 감점을 뺐습니다.</div>
            <RecommendationList :items="recommendations" @select="select" />
          </div>
          <div v-else class="card">
            <div class="row" style="justify-content: space-between">
              <h3>{{ detail ? `${detail.region.admNm} 매물` : '공매·공고·내 매물' }}</h3>
              <button class="small" @click="showForm = !showForm">+ 직접 등록·클립</button>
            </div>
            <ListingForm
              v-if="showForm"
              :default-address="detail ? detail.region.fullNm + ' ' : ''"
              @created="onCreated"
              @cancel="showForm = false"
            />
            <ListingTable :listings="listings" />
            <div class="sample-note" style="margin-top: 8px">
              중개업소 호가 매물은 공식 API가 없어 자동 수집하지 않습니다. 네이버부동산·KB부동산은 매물 분석 화면의
              외부 링크로 보세요.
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

.toolbar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px 16px;
  padding: 10px 14px;
}

.search {
  position: relative;
}

.search input {
  width: 260px;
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

.legend {
  position: absolute;
  bottom: 12px;
  left: 12px;
  z-index: 900;
  background: rgba(255, 255, 255, 0.92);
  padding: 6px 10px;
  border-radius: 8px;
  display: flex;
  gap: 8px;
  align-items: center;
}

.scale {
  width: 120px;
  height: 8px;
  border-radius: 4px;
  background: linear-gradient(90deg, #d73027, #fc8d59, #fee08b, #91cf60, #1a9850);
}

.panel {
  width: 420px;
  display: flex;
  flex-direction: column;
  min-height: 0;
}

.tabs {
  display: flex;
  gap: 4px;
  margin-bottom: 8px;
}

.tabs button.on {
  background: var(--accent);
  color: #fff;
  border-color: var(--accent);
}

.panel-body {
  overflow: auto;
  flex: 1;
}

@media (max-width: 1000px) {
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
</style>
