<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue';
import { RouterLink } from 'vue-router';
import { api } from '@/api/client';
import { listingApi } from '@/api';
import type { AnalysisResult } from '@/api/types';
import { formatNumber } from '@/utils/format';

/**
 * 매물 3D 보기: 브이월드 WebGL 3D 지도(3.0, Cesium 기반)로 건물 높이, 주변 경사, 시간대별 그림자(일조)를 본다.
 * 키가 없으면 안내만 보여 준다.
 */
interface Map3dConfig {
  enabled: boolean;
  apiKey: string | null;
  domain: string | null;
}

const props = defineProps<{ id: string }>();
const data = ref<AnalysisResult | null>(null);
const config = ref<Map3dConfig | null>(null);
const error = ref('');
const ready = ref(false);
const season = ref<'winter' | 'equinox' | 'summer'>('winter');
const hour = ref(12);
const shadows = ref(true);

// 동지·춘분·하지 날짜(올해). 동지 정오 그림자가 가장 길어 일조 판단의 기준이 된다.
const SEASON_DATES: Record<string, string> = { winter: '12-21', equinox: '03-20', summer: '06-21' };
const SEASON_TEXT: Record<string, string> = { winter: '동지', equinox: '춘분', summer: '하지' };

const position = computed(() => {
  const l = data.value?.listing;
  return l && l.lat != null && l.lng != null ? { lat: l.lat, lng: l.lng } : null;
});

const frame = ref<HTMLIFrameElement | null>(null);

/** 브이월드 스크립트는 document.write 를 써서 별도 페이지(public/vworld3d.html)를 iframe 으로 띄운다. */
const frameSrc = computed(() => {
  const c = config.value;
  const p = position.value;
  if (!c?.enabled || !c.apiKey || !p) return '';
  const q = new URLSearchParams({ key: c.apiKey, lat: String(p.lat), lng: String(p.lng) });
  if (c.domain) q.set('domain', c.domain);
  return `/vworld3d.html?${q.toString()}`;
});

function send(message: Record<string, unknown>) {
  frame.value?.contentWindow?.postMessage({ target: 'vworld3d', ...message }, window.location.origin);
}

function flyTo(height: number, pitch: number) {
  if (ready.value) send({ type: 'fly', height, pitch });
}

/** 선택한 계절·시각으로 태양 위치를 맞추고 그림자를 켠다. */
function applySun() {
  if (!ready.value) return;
  const year = new Date().getFullYear();
  const hh = String(hour.value).padStart(2, '0');
  send({ type: 'sun', iso: `${year}-${SEASON_DATES[season.value]}T${hh}:00:00+09:00`, shadows: shadows.value });
}

function onMessage(e: MessageEvent) {
  if (e.origin !== window.location.origin || e.data?.source !== 'vworld3d') return;
  if (e.data.type === 'ready') {
    ready.value = true;
    applySun();
  } else if (e.data.type === 'error') {
    error.value = e.data.message;
  }
}

watch([season, hour, shadows], applySun);

onMounted(async () => {
  window.addEventListener('message', onMessage);
  try {
    [data.value, config.value] = await Promise.all([
      listingApi.analysis(Number(props.id)),
      api.get<Map3dConfig>('/map/3d-config'),
    ]);
  } catch (e) {
    error.value = e instanceof Error ? e.message : String(e);
  }
});

onBeforeUnmount(() => window.removeEventListener('message', onMessage));
</script>

<template>
  <div class="page">
    <RouterLink :to="`/listings/${id}`" class="small">← 매물 분석으로</RouterLink>
    <div class="card" style="margin-top: 12px">
      <h2 style="margin: 0">3D로 보기 <span v-if="data" class="muted small">{{ data.listing.title }}</span></h2>
      <div v-if="data?.building" class="small muted" style="margin-top: 4px">
        지상 {{ data.building.groundFloors ?? '-' }}층 · 지하 {{ data.building.undergroundFloors ?? '-' }}층 · 사용승인
        {{ data.building.approvalDate ?? '-' }} · 대지 {{ formatNumber(data.building.siteArea, 1) }}㎡
      </div>
    </div>

    <div v-if="error" class="card" style="color: var(--danger); margin-top: 12px">{{ error }}</div>

    <div v-if="config && !config.enabled" class="card" style="margin-top: 12px">
      <h3>브이월드 키가 필요합니다</h3>
      <p class="small">
        3D 지도는 브이월드 WebGL 3D 지도 API로 그립니다. 브이월드 인증키(3D 지도 API 포함)를 <code>.env</code> 의
        <code>VWORLD_API_KEY</code> 에, 키 발급 때 등록한 주소를 <code>VWORLD_DOMAIN</code> 에 넣고 서버를 다시 켜면
        이 화면에서 건물 높이, 주변 경사, 계절·시간별 그림자를 볼 수 있습니다.
      </p>
    </div>
    <div v-else-if="config && !position" class="card" style="margin-top: 12px">이 매물은 좌표가 없어 3D로 볼 수 없습니다.</div>

    <template v-if="config?.enabled && position">
      <div class="card controls" style="margin-top: 12px">
        <div class="row" style="gap: 6px; flex-wrap: wrap">
          <b class="small">시점</b>
          <button class="small" :disabled="!ready" @click="flyTo(120, -25)">건물 가까이</button>
          <button class="small" :disabled="!ready" @click="flyTo(450, -35)">동네</button>
          <button class="small" :disabled="!ready" @click="flyTo(1200, -60)">위에서</button>
        </div>
        <div class="row" style="gap: 6px; flex-wrap: wrap">
          <b class="small">일조</b>
          <label v-for="(t, k) in SEASON_TEXT" :key="k" class="small">
            <input v-model="season" type="radio" :value="k" /> {{ t }}
          </label>
          <input v-model.number="hour" type="range" min="7" max="18" step="1" style="width: 160px" />
          <span class="small">{{ hour }}시</span>
          <label class="small"><input v-model="shadows" type="checkbox" /> 그림자</label>
        </div>
        <div class="sample-note">
          동지 정오에도 그림자에 덮이면 겨울 일조가 거의 없다는 뜻입니다. 경사는 지형을 기울여 보면 드러납니다. 건물 타일은 시점을 옮긴 뒤 몇 초 걸려 채워집니다.
        </div>
      </div>
      <iframe v-if="frameSrc" ref="frame" :src="frameSrc" class="map3d" title="3D 지도"></iframe>
    </template>
  </div>
</template>

<style scoped>
.controls {
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.map3d {
  display: block;
  width: 100%;
  border: 0;
  position: relative;
  margin-top: 12px;
  height: 70vh;
  min-height: 420px;
  border-radius: 12px;
  overflow: hidden;
  background: var(--surface-2, #eef1f5);
}
</style>
