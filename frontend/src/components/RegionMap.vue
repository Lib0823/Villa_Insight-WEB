<script setup lang="ts">
import L from 'leaflet';
import { onMounted, onUnmounted, ref, watch } from 'vue';
import type { ListingItem, MapValues, OverlayProperties } from '@/api/types';
import { LISTING_COLOR, overlayColor } from '@/utils/mapPalette';
import { formatManwon, formatNumber, scoreColor } from '@/utils/format';

/**
 * 행정동은 옅은 경계선만 그리고(선택 시 강조), 주요 구역(정비구역·신규 공급)만 종류별 색으로 얹는다.
 * values 를 넘기면 행정동을 점수로 옅게 색칠한다(선택 기능).
 */
const props = defineProps<{
  geojson: GeoJSON.FeatureCollection | null;
  overlays: GeoJSON.FeatureCollection | null;
  hiddenCategories: Set<string>;
  values: MapValues | null;
  selected: string | null;
  listings: ListingItem[];
  showListings: boolean;
}>();
const emit = defineEmits<{ select: [admCd: string]; openListing: [id: number] }>();

const el = ref<HTMLDivElement>();
let map: L.Map | undefined;
let regionLayer: L.GeoJSON | undefined;
let overlayLayer: L.GeoJSON | undefined;
let markers: L.LayerGroup | undefined;
let hovered: string | null = null;

const admOf = (f: GeoJSON.Feature | undefined) => (f?.properties as { admCd: string }).admCd;

function scoreRange(): [number, number] {
  const scores = Object.values(props.values?.values ?? {}).map((v) => v.score);
  return scores.length ? [Math.min(...scores), Math.max(...scores)] : [0, 1];
}

function regionStyle(admCd: string): L.PathOptions {
  const selected = admCd === props.selected;
  const hover = admCd === hovered;
  const v = props.values?.values[admCd];
  const style: L.PathOptions = {
    color: selected ? '#2f5bea' : hover ? '#1d2330' : '#5b6472',
    weight: selected ? 2.5 : hover ? 1.6 : 0.7,
    opacity: selected || hover ? 0.9 : 0.4,
    fillColor: '#2f5bea',
    fillOpacity: selected ? 0.08 : 0,
  };
  if (props.values && v) {
    const [min, max] = scoreRange();
    style.fillColor = scoreColor((v.score - min) / Math.max(1e-9, max - min));
    style.fillOpacity = selected ? 0.6 : 0.45;
  }
  return style;
}

function regionTooltip(feature: GeoJSON.Feature): string {
  const p = feature.properties as { admCd: string; sggNm: string; admNm: string };
  const v = props.values?.values[p.admCd];
  if (!props.values) return `<b>${p.sggNm} ${p.admNm}</b>`;
  const value = !v
    ? '데이터 없음'
    : props.values.layer === 'TOTAL'
      ? `${formatNumber(v.score)}점`
      : `${formatNumber(v.raw, 2)}${props.values.unit} · ${formatNumber(v.score)}점`;
  return `<b>${p.sggNm} ${p.admNm}</b><br/>${props.values.label}: ${value}`;
}

function overlayTooltip(p: OverlayProperties): string {
  if (p.kind === 'SUPPLY') {
    const ym = p.moveInYm ? `${p.moveInYm.slice(0, 4)}.${p.moveInYm.slice(4)}` : '-';
    return `<b>${p.category}</b><br/>${p.name}<br/>${formatNumber(p.households)}세대 · ${ym} 입주`;
  }
  return `<b>${p.category}</b> · ${p.stage}<br/>${p.name}${p.rightsBaseDate ? `<br/>권리산정기준일 ${p.rightsBaseDate}` : ''}`;
}

function renderRegions() {
  if (!map || !props.geojson) return;
  regionLayer?.remove();
  regionLayer = L.geoJSON(props.geojson, {
    style: (f) => regionStyle(admOf(f)),
    onEachFeature: (f, l) => {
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
}

function restyleRegions() {
  regionLayer?.eachLayer((l) => {
    (l as L.Path).setStyle(regionStyle(admOf((l as L.GeoJSON & { feature: GeoJSON.Feature }).feature)));
  });
}

function renderOverlays() {
  if (!map) return;
  overlayLayer?.remove();
  if (!props.overlays) return;
  overlayLayer = L.geoJSON(props.overlays, {
    pane: 'overlays',
    filter: (f) => !props.hiddenCategories.has((f.properties as OverlayProperties).category),
    style: (f) => {
      const color = overlayColor((f?.properties as OverlayProperties).category);
      return { color, weight: 1.5, opacity: 0.9, fillColor: color, fillOpacity: 0.45 };
    },
    pointToLayer: (f, latlng) => {
      const color = overlayColor((f.properties as OverlayProperties).category);
      return L.circleMarker(latlng, {
        pane: 'overlays',
        radius: 4,
        color: '#fff',
        weight: 1.2,
        fillColor: color,
        fillOpacity: 0.95,
      });
    },
    onEachFeature: (f, l) => l.bindTooltip(overlayTooltip(f.properties as OverlayProperties), { sticky: true }),
  }).addTo(map);
}

function renderMarkers() {
  if (!map) return;
  markers?.remove();
  if (!props.showListings) return;
  markers = L.layerGroup();
  props.listings
    .filter((l) => l.lat && l.lng)
    .forEach((l) => {
      const m = L.circleMarker([l.lat!, l.lng!], {
        pane: 'listings',
        radius: 3.5,
        color: '#fff',
        weight: 1.5,
        fillColor: LISTING_COLOR,
        fillOpacity: 0.9,
      });
      m.bindTooltip(`${l.title}<br/>${formatManwon(l.askingPrice)}`);
      m.on('click', () => emit('openListing', l.id));
      markers!.addLayer(m);
    });
  markers.addTo(map);
}

function flyToSelected() {
  if (!map || !regionLayer || !props.selected) return;
  regionLayer.eachLayer((l) => {
    if (admOf((l as L.GeoJSON & { feature: GeoJSON.Feature }).feature) === props.selected) {
      map!.fitBounds((l as L.Polygon).getBounds(), { maxZoom: 15, padding: [40, 40] });
    }
  });
}

onMounted(() => {
  map = L.map(el.value!, { zoomControl: true }).setView([37.5565, 126.978], 11);
  // 바탕 지도는 회색조로 눌러서 구역 색만 눈에 띄게 한다(스타일의 .basemap 필터).
  L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png', {
    attribution: '&copy; OpenStreetMap contributors',
    maxZoom: 18,
    className: 'basemap',
  }).addTo(map);
  map.createPane('overlays').style.zIndex = '420';
  map.createPane('listings').style.zIndex = '430';
  renderRegions();
  renderOverlays();
  renderMarkers();
});

onUnmounted(() => map?.remove());

watch(() => props.geojson, renderRegions);
watch(() => props.values, restyleRegions);
watch(() => [props.overlays, props.hiddenCategories], renderOverlays);
watch(() => [props.listings, props.showListings], renderMarkers);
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
  filter: grayscale(0.9) brightness(1.04) contrast(0.92);
}
</style>
