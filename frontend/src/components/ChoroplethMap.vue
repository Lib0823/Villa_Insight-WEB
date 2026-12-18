<script setup lang="ts">
import L from 'leaflet';
import { onMounted, onUnmounted, ref, watch } from 'vue';
import type { ListingItem, MapValues } from '@/api/types';
import { formatManwon, formatNumber, scoreColor } from '@/utils/format';

const props = defineProps<{
  geojson: GeoJSON.FeatureCollection | null;
  values: MapValues | null;
  selected: string | null;
  listings: ListingItem[];
}>();
const emit = defineEmits<{ select: [admCd: string]; openListing: [id: number] }>();

const el = ref<HTMLDivElement>();
let map: L.Map | undefined;
let layer: L.GeoJSON | undefined;
let markers: L.LayerGroup | undefined;

function range(): [number, number] {
  const scores = Object.values(props.values?.values ?? {}).map((v) => v.score);
  if (!scores.length) return [0, 1];
  return [Math.min(...scores), Math.max(...scores)];
}

function styleFor(admCd: string): L.PathOptions {
  const v = props.values?.values[admCd];
  const [min, max] = range();
  const selected = admCd === props.selected;
  return {
    color: selected ? '#1d2330' : '#ffffff',
    weight: selected ? 3 : 0.6,
    fillOpacity: v ? 0.72 : 0.15,
    fillColor: v ? scoreColor((v.score - min) / Math.max(1e-9, max - min)) : '#9aa1ad',
  };
}

function tooltip(feature: GeoJSON.Feature): string {
  const p = feature.properties as { admCd: string; sggNm: string; admNm: string };
  const v = props.values?.values[p.admCd];
  const unit = props.values?.unit ?? '';
  const value = !v
    ? '데이터 없음'
    : props.values?.layer === 'TOTAL'
      ? `${formatNumber(v.score)}점`
      : `${formatNumber(v.raw, 2)}${unit} · ${formatNumber(v.score)}점`;
  return `<b>${p.sggNm} ${p.admNm}</b><br/>${props.values?.label ?? ''}: ${value}`;
}

function render() {
  if (!map || !props.geojson) return;
  layer?.remove();
  layer = L.geoJSON(props.geojson, {
    style: (f) => styleFor((f?.properties as { admCd: string }).admCd),
    onEachFeature: (f, l) => {
      l.bindTooltip(() => tooltip(f), { sticky: true });
      l.on('click', () => emit('select', (f.properties as { admCd: string }).admCd));
    },
  }).addTo(map);
}

function restyle() {
  layer?.eachLayer((l) => {
    const f = (l as L.GeoJSON & { feature: GeoJSON.Feature }).feature;
    (l as L.Path).setStyle(styleFor((f.properties as { admCd: string }).admCd));
  });
}

function renderMarkers() {
  if (!map) return;
  markers?.remove();
  markers = L.layerGroup();
  props.listings
    .filter((l) => l.lat && l.lng)
    .forEach((l) => {
      const m = L.circleMarker([l.lat!, l.lng!], {
        radius: 6,
        color: '#fff',
        weight: 1.5,
        fillColor: l.source === 'ONBID' ? '#7b3fe4' : l.source === 'TRADE' ? '#2f5bea' : '#e4573f',
        fillOpacity: 0.95,
      });
      m.bindTooltip(`${l.title}<br/>${formatManwon(l.askingPrice)}`);
      m.on('click', () => emit('openListing', l.id));
      markers!.addLayer(m);
    });
  markers.addTo(map);
}

function flyToSelected() {
  if (!map || !layer || !props.selected) return;
  layer.eachLayer((l) => {
    const f = (l as L.GeoJSON & { feature: GeoJSON.Feature }).feature;
    if ((f.properties as { admCd: string }).admCd === props.selected) {
      map!.fitBounds((l as L.Polygon).getBounds(), { maxZoom: 15, padding: [40, 40] });
    }
  });
}

onMounted(() => {
  map = L.map(el.value!, { zoomControl: true }).setView([37.5565, 126.978], 11);
  L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png', {
    attribution: '&copy; OpenStreetMap contributors',
    maxZoom: 18,
  }).addTo(map);
  render();
  renderMarkers();
});

onUnmounted(() => map?.remove());

watch(() => props.geojson, render);
watch(() => props.values, restyle);
watch(
  () => props.selected,
  () => {
    restyle();
    flyToSelected();
  },
);
watch(() => props.listings, renderMarkers);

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
</style>
