<script setup lang="ts">
import L from 'leaflet';
import { onMounted, onUnmounted, ref, watch } from 'vue';
import type { ListingItem, MapValues, ZoneFeatureProps, ZoneLayerView } from '@/api/types';
import { escapeHtml, formatManwon, formatNumber } from '@/utils/format';
import { LISTING_COLOR, SOURCE_COLORS, TRADE_DOT, regionInk, scoreTint } from '@/utils/mapPalette';
import { useThemeStore } from '@/stores/theme';

/**
 * 지도 한 장에 네 겹을 얹는다(아래에서 위로).
 * 1) 행정동: 점수를 한 가지 색조(파랑)로 옅게 칠하고 경계는 가늘게. values 가 없으면 경계만.
 * 2) 구역: 레이어 목록의 색·모양(FILL/OUTLINE/POINT)대로.
 * 3) 추천 순위 배지: 상위 동 중심에 순위 숫자.
 * 4) 매물 점.
 */
const props = defineProps<{
  geojson: GeoJSON.FeatureCollection | null;
  values: MapValues | null;
  selected: string | null;
  zones: GeoJSON.FeatureCollection | null;
  zoneLayers: Record<string, ZoneLayerView>;
  ranks: { admCd: string; rank: number; label: string }[];
  listings: ListingItem[];
  showListings: boolean;
  tradeDots: [number, number, number, number][];
  showTrades: boolean;
}>();
const emit = defineEmits<{ select: [admCd: string]; openListing: [id: number] }>();

const el = ref<HTMLDivElement>();
const theme = useThemeStore();
let map: L.Map | undefined;
let regionLayer: L.GeoJSON | undefined;
let zoneLayer: L.GeoJSON | undefined;
let rankLayer: L.LayerGroup | undefined;
let markers: L.LayerGroup | undefined;
let tradeLayer: L.LayerGroup | undefined;
let canvas: L.Canvas | undefined;
let hovered: string | null = null;
const centers = new Map<string, L.LatLng>();

const admOf = (f: GeoJSON.Feature | undefined) => (f?.properties as { admCd: string }).admCd;
const featureOf = (l: L.Layer) => (l as L.GeoJSON & { feature: GeoJSON.Feature }).feature;

function scoreRange(): [number, number] {
  const scores = Object.values(props.values?.values ?? {}).map((v) => v.score);
  return scores.length ? [Math.min(...scores), Math.max(...scores)] : [0, 1];
}

function regionStyle(admCd: string): L.PathOptions {
  const selected = admCd === props.selected;
  const hover = admCd === hovered;
  const dark = theme.isDark;
  const ink = regionInk(dark);
  const emphasis: L.PathOptions = {
    weight: selected ? 3 : hover ? 2 : 0.8,
    color: selected ? ink.selected : hover ? ink.hover : undefined,
  };
  if (!props.values) {
    // 점수 바탕을 끈 상태: 옅은 경계선만.
    return {
      color: emphasis.color ?? ink.outline,
      weight: emphasis.weight,
      opacity: selected || hover ? 1 : 0.4,
      fillColor: '#2f5bea',
      fillOpacity: selected ? 0.12 : 0,
    };
  }
  const v = props.values.values[admCd];
  const [min, max] = scoreRange();
  return {
    color: emphasis.color ?? ink.edge,
    weight: emphasis.weight,
    opacity: 1,
    fillColor: v ? scoreTint((v.score - min) / Math.max(1e-9, max - min), dark) : ink.empty,
    fillOpacity: v ? 0.62 : 0.3,
  };
}

function regionTooltip(feature: GeoJSON.Feature): string {
  const p = feature.properties as { admCd: string; sggNm: string; admNm: string };
  const v = props.values?.values[p.admCd];
  const rank = props.ranks.find((r) => r.admCd === p.admCd);
  const lines = [`<b>${escapeHtml(p.sggNm)} ${escapeHtml(p.admNm)}</b>`];
  if (rank) lines.push(`<span class="tip-rank">추천 ${rank.rank}위</span>`);
  if (props.values) {
    const value = !v
      ? '데이터 없음'
      : props.values.layer === 'TOTAL'
        ? `${formatNumber(v.score)}점`
        : `${formatNumber(v.raw, 2)}${props.values.unit} · ${formatNumber(v.score)}점`;
    lines.push(`${escapeHtml(props.values.label)}: ${value}`);
  }
  return `<div class="tip">${lines.join('<br/>')}</div>`;
}

function zoneTooltip(p: ZoneFeatureProps): string {
  const layer = props.zoneLayers[p.layer];
  const head = `<span class="tip-dot" style="background:${escapeHtml(layer?.color ?? '#888')}"></span><b>${escapeHtml(layer?.label ?? p.layer)}</b>`;
  const lines = [head, escapeHtml(p.name)];
  if (p.stage) lines.push(`단계: ${escapeHtml(p.stage)}`);
  if (p.rightsBaseDate) lines.push(`권리산정기준일: <b>${escapeHtml(p.rightsBaseDate)}</b>`);
  if (p.landPermit) lines.push(`<span class="tip-warn">토지거래허가구역${p.landPermitUntil ? ` (~${escapeHtml(p.landPermitUntil)})` : ''}</span>`);
  if (p.approx) lines.push(`<span class="tip-muted">위치 근사: ${escapeHtml(p.location ?? '대표 지번')} 기준 원 (실제 경계 아님)</span>`);
  if (p.households) {
    const ym = p.moveInYm ? `${p.moveInYm.slice(0, 4)}.${p.moveInYm.slice(4)}` : '-';
    lines.push(`${formatNumber(p.households)}세대 · ${ym} 입주`);
  }
  if (layer) lines.push(`<span class="tip-muted">${escapeHtml(layer.meaning)}</span>`);
  return `<div class="tip">${lines.join('<br/>')}</div>`;
}

function renderRegions() {
  if (!map || !props.geojson) return;
  regionLayer?.remove();
  centers.clear();
  regionLayer = L.geoJSON(props.geojson, {
    style: (f) => regionStyle(admOf(f)),
    onEachFeature: (f, l) => {
      centers.set(admOf(f), (l as L.Polygon).getBounds().getCenter());
      l.bindTooltip(() => regionTooltip(f), { sticky: true });
      l.on('click', () => emit('select', admOf(f)));
      l.on('mouseover', () => {
        hovered = admOf(f);
        (l as L.Path).setStyle(regionStyle(hovered));
      });
      l.on('mouseout', () => {
        hovered = null;
        (l as L.Path).setStyle(regionStyle(admOf(f)));
      });
    },
  }).addTo(map);
  renderRanks();
}

function restyleRegions() {
  regionLayer?.eachLayer((l) => (l as L.Path).setStyle(regionStyle(admOf(featureOf(l)))));
}

function zoneStyle(p: ZoneFeatureProps): L.PathOptions {
  const layer = props.zoneLayers[p.layer];
  const color = layer?.color ?? '#7a8594';
  if (layer?.style === 'OUTLINE') {
    return { pane: 'zones', color, weight: 2.2, opacity: 0.95, dashArray: '6 4', fill: true, fillOpacity: 0.04 };
  }
  return { pane: 'zones', color, weight: 1.2, opacity: 0.9, fillColor: color, fillOpacity: 0.42 };
}

function renderZones() {
  if (!map) return;
  zoneLayer?.remove();
  if (!props.zones) return;
  zoneLayer = L.geoJSON(props.zones, {
    pane: 'zones',
    style: (f) => zoneStyle(f?.properties as ZoneFeatureProps),
    pointToLayer: (f, latlng) =>
      L.circleMarker(latlng, {
        pane: 'zones',
        radius: 4,
        color: '#fff',
        weight: 1.2,
        fillColor: props.zoneLayers[(f.properties as ZoneFeatureProps).layer]?.color ?? '#2f7de1',
        fillOpacity: 0.95,
      }),
    onEachFeature: (f, l) => l.bindTooltip(zoneTooltip(f.properties as ZoneFeatureProps), { sticky: true }),
  }).addTo(map);
}

function renderRanks() {
  if (!map) return;
  rankLayer?.remove();
  rankLayer = L.layerGroup();
  props.ranks.forEach((r) => {
    const c = centers.get(r.admCd);
    if (!c) return;
    const top = r.rank <= 3 ? ` top${r.rank}` : '';
    const m = L.marker(c, {
      pane: 'ranks',
      icon: L.divIcon({
        className: 'rank-icon',
        html: `<div class="rank-badge${top}">${r.rank}</div>`,
        iconSize: [26, 26],
        iconAnchor: [13, 13],
      }),
      title: r.label,
    });
    m.on('click', () => emit('select', r.admCd));
    rankLayer!.addLayer(m);
  });
  rankLayer.addTo(map);
}

function renderMarkers() {
  if (!map) return;
  markers?.remove();
  if (!props.showListings) return;
  markers = L.layerGroup();
  props.listings
    .filter((l) => l.lat && l.lng)
    .forEach((l) => {
      const src = SOURCE_COLORS[l.source];
      const m = L.circleMarker([l.lat!, l.lng!], {
        pane: 'listings',
        radius: 6,
        color: '#fff',
        weight: 2,
        fillColor: src?.color ?? LISTING_COLOR,
        fillOpacity: 0.95,
      });
      m.bindTooltip(
        `<div class="tip"><span class="tip-muted">${escapeHtml(src?.label ?? l.sourceLabel)}</span><br/><b>${escapeHtml(l.title)}</b><br/>${formatManwon(l.askingPrice)}</div>`,
      );
      m.on('click', () => emit('openListing', l.id));
      markers!.addLayer(m);
    });
  markers.addTo(map);
}

/** 최근 빌라 거래 분포: 지번마다 작은 점, 건수가 많을수록 크게. 매물이 아니라 거래 신고 위치다. */
function renderTrades() {
  if (!map) return;
  tradeLayer?.remove();
  if (!props.showTrades || !props.tradeDots.length) return;
  tradeLayer = L.layerGroup();
  canvas ??= L.canvas({ padding: 0.3, pane: 'trades' });
  for (const [lat, lng, sale, rent] of props.tradeDots) {
    const n = sale + rent;
    const color = sale && rent ? TRADE_DOT.both : sale ? TRADE_DOT.sale : TRADE_DOT.rent;
    tradeLayer.addLayer(
      L.circleMarker([lat, lng], {
        renderer: canvas,
        pane: 'trades',
        radius: Math.min(2 + Math.sqrt(n) * 1.2, 9),
        stroke: false,
        fillColor: color,
        fillOpacity: 0.45,
        interactive: false,
      }),
    );
  }
  tradeLayer.addTo(map);
}

function flyToSelected() {
  if (!map || !regionLayer || !props.selected) return;
  regionLayer.eachLayer((l) => {
    if (admOf(featureOf(l)) === props.selected) {
      map!.fitBounds((l as L.Polygon).getBounds(), { maxZoom: 15, padding: [40, 40] });
    }
  });
}

onMounted(() => {
  map = L.map(el.value!, { zoomControl: true }).setView([37.5565, 126.978], 11);
  // 바탕 지도는 회색조로 눌러서 점수·구역 색만 눈에 띄게 한다(.basemap 필터).
  L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png', {
    attribution: '&copy; OpenStreetMap contributors',
    maxZoom: 18,
    className: 'basemap',
  }).addTo(map);
  map.createPane('zones').style.zIndex = '420';
  const tradesPane = map.createPane('trades');
  tradesPane.style.zIndex = '425';
  tradesPane.style.pointerEvents = 'none';
  map.createPane('listings').style.zIndex = '430';
  map.createPane('ranks').style.zIndex = '640';
  renderRegions();
  renderZones();
  renderMarkers();
  renderTrades();
});

// 화면 회전·레이아웃 변경으로 지도 칸 크기가 바뀌면 타일을 다시 맞춘다.
let resizeObserver: ResizeObserver | undefined;
onMounted(() => {
  resizeObserver = new ResizeObserver(() => map?.invalidateSize());
  if (el.value) resizeObserver.observe(el.value);
});

onUnmounted(() => {
  resizeObserver?.disconnect();
  map?.remove();
});

watch(() => props.geojson, renderRegions);
watch(() => props.values, restyleRegions);
watch(() => theme.isDark, restyleRegions);
watch(() => [props.zones, props.zoneLayers], renderZones);
watch(() => props.ranks, renderRanks);
watch(() => [props.listings, props.showListings], renderMarkers);
watch(() => [props.tradeDots, props.showTrades], renderTrades);
watch(
  () => props.selected,
  () => {
    restyleRegions();
    flyToSelected();
  },
);

defineExpose({ flyToSelected });
</script>

<template>
  <div ref="el" class="map"></div>
</template>

<style scoped>
.map {
  width: 100%;
  height: 100%;
  min-height: 400px;
}

.map :deep(.leaflet-interactive:focus) {
  outline: none;
}

.map :deep(.basemap) {
  filter: grayscale(1) brightness(1.06) contrast(0.85);
}


.map :deep(.rank-icon) {
  background: none;
  border: none;
}

.map :deep(.rank-badge) {
  width: 26px;
  height: 26px;
  border-radius: 50%;
  display: grid;
  place-items: center;
  font-size: 12px;
  font-weight: 700;
  color: #fff;
  background: #1d2330;
  border: 2px solid #fff;
  box-shadow: 0 2px 6px rgba(0, 0, 0, 0.35);
  cursor: pointer;
}

.map :deep(.rank-badge.top1) {
  background: #d4a017;
}

.map :deep(.rank-badge.top2) {
  background: #8a95a5;
}

.map :deep(.rank-badge.top3) {
  background: #b8733d;
}

/* Leaflet 툴팁 상자는 절대 위치라 지도 가장자리에서 남은 폭만큼 줄어든다.
   내용 폭(max-content)을 기본으로 두고 너무 길면 280px 에서 줄바꿈한다. */
.map :deep(.tip) {
  width: max-content;
  min-width: 140px;
  max-width: 280px;
  white-space: normal;
  word-break: keep-all;
  overflow-wrap: anywhere;
  line-height: 1.45;
}

.map :deep(.tip-dot) {
  display: inline-block;
  width: 9px;
  height: 9px;
  border-radius: 2px;
  margin-right: 5px;
}

.map :deep(.tip-muted) {
  color: var(--muted);
  font-size: 11px;
}

.map :deep(.tip-warn) {
  color: var(--pink);
  font-weight: 600;
}

.map :deep(.tip-rank) {
  color: var(--amber);
  font-weight: 700;
}
</style>
