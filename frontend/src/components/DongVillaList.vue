<script setup lang="ts">
import { computed, ref, watch } from 'vue';
import { useRouter } from 'vue-router';
import { listingApi } from '@/api';
import type { DongVilla, ListingItem } from '@/api/types';
import { formatManwon, formatNumber, formatPercent } from '@/utils/format';

/**
 * 동을 고른 뒤 바로 빌라 찾기로 이어지는 목록.
 * 1) 이 동의 매물(공매·LH·내 매물·클립·전에 분석한 건물)
 * 2) 최근 3년 매매 실거래가 있는 빌라 건물. 누르면 최근 거래가로 분석용 매물을 만들고 매물 분석으로 넘어간다.
 */
const props = defineProps<{ admCd: string; admNm: string; lat: number | null; lng: number | null }>();
const router = useRouter();

const villas = ref<DongVilla[]>([]);
const listings = ref<ListingItem[]>([]);
const loading = ref(false);
const opening = ref('');
const error = ref('');

type SortKey = 'recent' | 'ppm2' | 'price' | 'jeonse' | 'new' | 'deals';
const SORTS: { key: SortKey; label: string }[] = [
  { key: 'recent', label: '최근 거래' },
  { key: 'ppm2', label: '㎡당 싼 순' },
  { key: 'price', label: '총액 싼 순' },
  { key: 'jeonse', label: '전세가율 높은 순' },
  { key: 'new', label: '신축 순' },
  { key: 'deals', label: '거래 많은 순' },
];
const sort = ref<SortKey>('recent');
const onlyZone = ref(false);
const maxPrice = ref<number | null>(null); // 억
const minYear = ref<number | null>(null);
const shown = ref(20);

watch(
  () => props.admCd,
  async (admCd) => {
    villas.value = [];
    listings.value = [];
    error.value = '';
    shown.value = 20;
    loading.value = true;
    try {
      [villas.value, listings.value] = await Promise.all([
        listingApi.dongVillas(admCd),
        listingApi.list({ admCd, sources: ['ONBID', 'AUCTION', 'LH', 'MANUAL', 'CLIP', 'BUILDING'], limit: 50 }),
      ]);
    } catch (e) {
      error.value = e instanceof Error ? e.message : String(e);
    } finally {
      loading.value = false;
    }
  },
  { immediate: true },
);

/**
 * 지금 나와 있는 매물(호가)은 네이버부동산에서 본다. 동 중심 좌표로 빌라·연립 매매 지도를 연다(자동 수집은 하지 않음).
 * 마음에 드는 매물은 화면 글을 복사해 "매물" 탭의 붙여넣기로 분석한다.
 */
const naverUrl = computed(() =>
  props.lat != null && props.lng != null
    ? `https://new.land.naver.com/houses?ms=${props.lat},${props.lng},16&a=VL&b=A1&e=RETAIL`
    : `https://new.land.naver.com/search?sk=${encodeURIComponent(props.admNm)}`,
);
const naverRentUrl = computed(() =>
  props.lat != null && props.lng != null
    ? `https://new.land.naver.com/houses?ms=${props.lat},${props.lng},16&a=VL&b=B1&e=RETAIL`
    : naverUrl.value,
);

/** 동 안 건물들의 ㎡당 매매가 중위값. 각 건물이 동 평균보다 싼지 비싼지 비교하는 기준. */
const dongMedianPpm2 = computed(() => {
  const v = villas.value.map((x) => x.salePpm2).sort((a, b) => a - b);
  if (!v.length) return null;
  const m = Math.floor(v.length / 2);
  return v.length % 2 ? v[m] : (v[m - 1] + v[m]) / 2;
});

const filtered = computed(() => {
  let list = villas.value.filter((v) => {
    if (onlyZone.value && !v.inRedevelopmentZone) return false;
    if (maxPrice.value && (v.lastPrice ?? Infinity) > maxPrice.value * 10000) return false;
    if (minYear.value && (v.buildYear ?? 0) < minYear.value) return false;
    return true;
  });
  const nullsLast = (a: number | null, b: number | null, dir: 1 | -1) =>
    a === null ? 1 : b === null ? -1 : (a - b) * dir;
  list = [...list];
  switch (sort.value) {
    case 'ppm2':
      list.sort((a, b) => a.salePpm2 - b.salePpm2);
      break;
    case 'price':
      list.sort((a, b) => nullsLast(a.lastPrice, b.lastPrice, 1));
      break;
    case 'jeonse':
      list.sort((a, b) => nullsLast(a.jeonseRatio, b.jeonseRatio, -1));
      break;
    case 'new':
      list.sort((a, b) => nullsLast(a.buildYear, b.buildYear, -1));
      break;
    case 'deals':
      list.sort((a, b) => b.saleCount - a.saleCount);
      break;
    default:
      list.sort((a, b) => (b.lastDealDate ?? '').localeCompare(a.lastDealDate ?? ''));
  }
  return list;
});

function vsDong(v: DongVilla): number | null {
  const m = dongMedianPpm2.value;
  return m ? v.salePpm2 / m - 1 : null;
}

function name(v: DongVilla): string {
  const n = v.buildingName?.trim();
  return n && !/^\(.*\)$/.test(n) ? n : `${v.umdNm} ${v.jibun}`;
}

async function open(v: DongVilla) {
  if (v.listingId) {
    router.push(`/listings/${v.listingId}`);
    return;
  }
  opening.value = v.jibun;
  error.value = '';
  try {
    const item = await listingApi.fromBuilding({ sggCd: v.sggCd, umdNm: v.umdNm, jibun: v.jibun });
    router.push(`/listings/${item.id}`);
  } catch (e) {
    error.value = e instanceof Error ? e.message : String(e);
  } finally {
    opening.value = '';
  }
}
</script>

<template>
  <div class="card">
    <h3>{{ admNm }}에서 빌라 찾기</h3>

    <div class="live-links">
      <div class="small"><b>지금 나와 있는 매물</b>은 네이버부동산에서 보세요.</div>
      <div class="row" style="gap: 6px; flex-wrap: wrap">
        <a :href="naverUrl" target="_blank" rel="noopener noreferrer" class="link-btn">네이버부동산 빌라 매매 ↗</a>
        <a :href="naverRentUrl" target="_blank" rel="noopener noreferrer" class="link-btn">빌라 전세 ↗</a>
        <a href="https://www.courtauction.go.kr" target="_blank" rel="noopener noreferrer" class="link-btn">법원경매정보 ↗</a>
      </div>
      <div class="small muted">마음에 드는 매물은 링크와 화면 글을 복사해 "매물" 탭의 "주소로 바로 분석"에 붙여 넣으면 바로 분석됩니다.</div>
    </div>

    <div v-if="listings.length" class="listing-block">
      <div class="small muted">이 동의 매물</div>
      <RouterLink v-for="l in listings" :key="l.id" :to="`/listings/${l.id}`" class="villa-row">
        <div>
          <span class="badge gray">{{ l.sourceLabel.split(' ')[0] }}</span>
          <b>{{ l.title }}</b>
          <div class="small muted">
            {{ l.exclusiveArea ? formatNumber(l.exclusiveArea, 1) + '㎡' : '' }}
            {{ l.buildYear ? '· ' + l.buildYear + '년' : '' }}
          </div>
        </div>
        <div class="price">{{ formatManwon(l.askingPrice) }} →</div>
      </RouterLink>
    </div>

    <div class="trade-head">
      <b>실거래 건물</b>
      <span class="pill-trade">실거래 기준 · 매물 아님</span>
    </div>
    <div class="small muted">
      최근 3년 매매 신고가 있는 빌라 {{ villas.length }}곳입니다. 지금 팔려고 내놓은 집이라는 뜻은 아닙니다. 누르면 최근
      거래가로 이 건물을 분석합니다.
    </div>

    <div class="filters">
      <div class="sort-tabs">
        <button v-for="s in SORTS" :key="s.key" class="small" :class="{ on: sort === s.key }" @click="sort = s.key">
          {{ s.label }}
        </button>
      </div>
      <div class="row small" style="gap: 10px; flex-wrap: wrap">
        <label><input v-model="onlyZone" type="checkbox" /> 정비구역 안만</label>
        <label>최대 <input v-model.number="maxPrice" type="number" min="0" step="0.5" class="num" /> 억</label>
        <label><input v-model.number="minYear" type="number" min="1970" max="2030" class="num" /> 년 이후 준공</label>
      </div>
    </div>

    <div v-if="loading" class="muted small">불러오는 중…</div>
    <div v-else-if="!villas.length" class="muted small">이 동에는 최근 3년 빌라 매매 실거래가 없습니다.</div>
    <div v-else-if="!filtered.length" class="muted small">조건에 맞는 건물이 없습니다.</div>

    <button
      v-for="v in filtered.slice(0, shown)"
      :key="v.sggCd + v.umdNm + v.jibun"
      class="villa-row"
      :disabled="opening === v.jibun"
      @click="open(v)"
    >
      <div>
        <b>{{ name(v) }}</b>
        <span v-if="v.inRedevelopmentZone" class="badge warn" :title="v.zoneName ?? ''">정비구역</span>
        <span v-if="v.listingId" class="badge gray">분석함</span>
        <div class="small muted">
          {{ v.jibun }} · {{ v.buildYear ?? '-' }}년 · 최근 {{ v.lastArea ? formatNumber(v.lastArea, 1) + '㎡' : '-' }}
          {{ v.lastFloor != null ? v.lastFloor + '층' : '' }} · {{ v.lastDealDate }} · 매매 {{ v.saleCount }}건
        </div>
        <div class="small">
          ㎡당 {{ formatManwon(v.salePpm2) }}
          <span v-if="vsDong(v) !== null" :class="(vsDong(v) ?? 0) < 0 ? 'good' : 'bad'">
            (동 중위 대비 {{ (vsDong(v) ?? 0) > 0 ? '+' : '' }}{{ formatPercent((vsDong(v) ?? 0) * 100, 0) }})
          </span>
          · 전세가율
          <template v-if="v.jeonseRatio !== null">
            <b :class="v.jeonseRatio >= 0.8 ? 'bad' : ''">{{ formatPercent(v.jeonseRatio * 100, 0) }}</b>
          </template>
          <span v-else class="muted">-</span>
        </div>
      </div>
      <div class="price">
        <div class="muted small" style="font-weight: 400">최근 거래가</div>
        {{ opening === v.jibun ? '여는 중…' : formatManwon(v.lastPrice) + ' →' }}
      </div>
    </button>
    <button v-if="filtered.length > shown" class="small more" @click="shown += 20">
      더 보기 ({{ filtered.length - shown }}곳 남음)
    </button>
    <div v-if="error" class="small" style="color: var(--danger)">{{ error }}</div>
    <div class="sample-note">
      전세가율은 같은 건물에 매매·전세가 2건 이상씩 있을 때만 냅니다. 80% 이상은 깡통전세 위험 구간입니다.
    </div>
  </div>
</template>

<style scoped>
.filters {
  display: flex;
  flex-direction: column;
  gap: 6px;
  margin: 8px 0;
}
.sort-tabs {
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
}
.sort-tabs button.on {
  background: var(--accent, #2563eb);
  color: #fff;
  border-color: transparent;
}
.num {
  width: 64px;
}
.villa-row {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 8px;
  width: 100%;
  text-align: left;
  padding: 8px 6px;
  border: 0;
  border-top: 1px solid var(--border, #e5e7eb);
  background: none;
  color: inherit;
  text-decoration: none;
  cursor: pointer;
  font: inherit;
}
.villa-row:hover {
  background: var(--surface-2, #f5f7fa);
}
.price {
  white-space: nowrap;
  font-weight: 600;
}
.good {
  color: var(--good, #15803d);
}
.bad {
  color: var(--danger, #dc2626);
}
.badge {
  margin-left: 4px;
}
.badge.warn {
  background: #fde68a;
  color: #92400e;
}
.live-links {
  display: flex;
  flex-direction: column;
  gap: 6px;
  padding: 8px;
  margin-bottom: 8px;
  border-radius: 8px;
  background: var(--surface-2, #f5f7fa);
}
.link-btn {
  padding: 4px 10px;
  border: 1px solid var(--border, #d1d5db);
  border-radius: 6px;
  font-size: 13px;
  text-decoration: none;
}
.trade-head {
  display: flex;
  align-items: center;
  gap: 6px;
  margin-top: 8px;
}
.pill-trade {
  padding: 1px 8px;
  border-radius: 999px;
  font-size: 12px;
  background: #fef3c7;
  color: #92400e;
}
.price {
  text-align: right;
}
.listing-block {
  margin-bottom: 6px;
}
.more {
  width: 100%;
  margin-top: 6px;
}
</style>
