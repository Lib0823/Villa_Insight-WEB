<script setup lang="ts">
import { computed } from 'vue';

/** 화면 곳곳에 쓰는 선 아이콘(24px 격자, stroke). 이모지 대신 이걸 써서 톤을 맞춘다. */
const props = withDefaults(defineProps<{ name: string; size?: number; stroke?: number }>(), {
  size: 18,
  stroke: 1.8,
});

const PATHS: Record<string, string[]> = {
  map: ['M9 4 3 6.5v13.5l6-2.5 6 2.5 6-2.5V4l-6 2.5L9 4Z', 'M9 4v13.5', 'M15 6.5V20'],
  compare: ['M4 20V10', 'M10 20V4', 'M16 20v-7', 'M22 20H2'],
  star: ['m12 3 2.8 5.7 6.2.9-4.5 4.4 1 6.2L12 17.3 6.5 20.2l1-6.2L3 9.6l6.2-.9L12 3Z'],
  calc: [
    'M6 3h12a1 1 0 0 1 1 1v16a1 1 0 0 1-1 1H6a1 1 0 0 1-1-1V4a1 1 0 0 1 1-1Z',
    'M8 7h8',
    'M8 12h.01',
    'M12 12h.01',
    'M16 12h.01',
    'M8 16h.01',
    'M12 16h.01',
    'M16 16h.01',
  ],
  shield: ['M12 3 4 6v6c0 4.6 3.4 8.2 8 9 4.6-.8 8-4.4 8-9V6l-8-3Z', 'm9 12 2 2 4-4'],
  bell: ['M6 8a6 6 0 1 1 12 0c0 7 3 8 3 8H3s3-1 3-8', 'M10.3 20a2 2 0 0 0 3.4 0'],
  plus: ['M12 5v14', 'M5 12h14'],
  sun: [
    'M12 8a4 4 0 1 1 0 8 4 4 0 0 1 0-8Z',
    'M12 2v2',
    'M12 20v2',
    'm4.9 4.9 1.4 1.4',
    'm17.7 17.7 1.4 1.4',
    'M2 12h2',
    'M20 12h2',
    'm4.9 19.1 1.4-1.4',
    'm17.7 6.3 1.4-1.4',
  ],
  moon: ['M20 14.5A8 8 0 0 1 9.5 4a8 8 0 1 0 10.5 10.5Z'],
  monitor: ['M4 4h16a1 1 0 0 1 1 1v10a1 1 0 0 1-1 1H4a1 1 0 0 1-1-1V5a1 1 0 0 1 1-1Z', 'M8 20h8', 'M12 16v4'],
  x: ['M6 6l12 12', 'M18 6 6 18'],
  check: ['m5 12 5 5 9-10'],
  arrowRight: ['M5 12h14', 'm13 6 6 6-6 6'],
  external: ['M14 4h6v6', 'M20 4 10 14', 'M19 14v5a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1V6a1 1 0 0 1 1-1h5'],
  search: ['M11 4a7 7 0 1 1 0 14 7 7 0 0 1 0-14Z', 'm20 20-4-4'],
  home: ['M4 11 12 4l8 7', 'M6 9.5V20h12V9.5', 'M10 20v-5h4v5'],
  building: [
    'M5 21V5a1 1 0 0 1 1-1h8a1 1 0 0 1 1 1v16',
    'M15 9h3a1 1 0 0 1 1 1v11',
    'M3 21h18',
    'M8.5 8h3',
    'M8.5 12h3',
    'M8.5 16h3',
  ],
  trend: ['m3 17 6-6 4 4 8-8', 'M15 7h6v6'],
  coin: [
    'M12 3a9 9 0 1 1 0 18 9 9 0 0 1 0-18Z',
    'M14.5 9.5c-.4-.9-1.4-1.5-2.5-1.5-1.5 0-2.5.8-2.5 2s1 1.6 2.5 2 2.5.8 2.5 2-1 2-2.5 2c-1.2 0-2.1-.6-2.5-1.5',
    'M12 6.5V8',
    'M12 16v1.5',
  ],
  key: ['M15 3a6 6 0 1 1-5.6 8.1L3 17.5V21h3.5v-2h2v-2h2l1.4-1.4A6 6 0 0 1 15 3Z', 'M16.5 7.5h.01'],
  alert: ['M12 4 2.5 20h19L12 4Z', 'M12 10v4', 'M12 17h.01'],
  info: ['M12 3a9 9 0 1 1 0 18 9 9 0 0 1 0-18Z', 'M12 11v5', 'M12 8h.01'],
  filter: ['M3 5h18', 'M6 12h12', 'M10 19h4'],
  trash: ['M4 7h16', 'M10 11v6', 'M14 11v6', 'M6 7l1 13h10l1-13', 'M9 7V4h6v3'],
  chart: ['M4 4v16h16', 'M8 15l3-4 3 2 5-6'],
  layers: ['m12 3 9 5-9 5-9-5 9-5Z', 'm3 13 9 5 9-5'],
  clock: ['M12 3a9 9 0 1 1 0 18 9 9 0 0 1 0-18Z', 'M12 7v5l3 2'],
  doc: ['M7 3h7l5 5v12a1 1 0 0 1-1 1H7a1 1 0 0 1-1-1V4a1 1 0 0 1 1-1Z', 'M14 3v5h5', 'M9 13h6', 'M9 17h6'],
  sparkle: [
    'M12 3v4',
    'M12 17v4',
    'M3 12h4',
    'M17 12h4',
    'm6 6 2.5 2.5',
    'm15.5 15.5 2.5 2.5',
    'm6 18 2.5-2.5',
    'm15.5 8.5 2.5-2.5',
  ],
  pin: [
    'M12 21s-7-6.2-7-11.5A7 7 0 0 1 19 9.5C19 14.8 12 21 12 21Z',
    'M12 7a2.5 2.5 0 1 1 0 5 2.5 2.5 0 0 1 0-5Z',
  ],
  wallet: ['M4 7h15a1 1 0 0 1 1 1v11a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1V7Z', 'M4 7l12-3v3', 'M16 13.5h.01'],
  scale: ['M12 4v16', 'M5 20h14', 'M5 8h14', 'm5 8-3 6a3 3 0 0 0 6 0L5 8Z', 'm19 8-3 6a3 3 0 0 0 6 0l-3-6Z'],
};

const paths = computed(() => PATHS[props.name] ?? PATHS.info);
</script>

<template>
  <svg
    class="icon"
    :width="size"
    :height="size"
    viewBox="0 0 24 24"
    fill="none"
    stroke="currentColor"
    :stroke-width="stroke"
    stroke-linecap="round"
    stroke-linejoin="round"
    aria-hidden="true"
  >
    <path v-for="(d, i) in paths" :key="i" :d="d" />
  </svg>
</template>

<style scoped>
.icon {
  flex: none;
  display: inline-block;
  vertical-align: middle;
}
</style>
