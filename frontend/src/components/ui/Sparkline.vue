<script setup lang="ts">
import { computed } from 'vue';

/** 작은 추이 선. 값 배열만 받는다(null 은 건너뜀). */
const props = withDefaults(
  defineProps<{ values: (number | null)[]; width?: number; height?: number; color?: string }>(),
  {
    width: 120,
    height: 36,
    color: '#2f5bea',
  },
);

const pts = computed(() => {
  const vals = props.values
    .map((v, i) => [i, v] as const)
    .filter((p): p is readonly [number, number] => p[1] !== null);
  if (vals.length < 2) return null;
  const ys = vals.map((p) => p[1]);
  const min = Math.min(...ys);
  const max = Math.max(...ys);
  const span = max - min || 1;
  const n = props.values.length - 1 || 1;
  const pad = 3;
  return vals.map(([i, v]) => [
    pad + (i / n) * (props.width - pad * 2),
    pad + (1 - (v - min) / span) * (props.height - pad * 2),
  ]);
});

const line = computed(
  () => pts.value?.map((p, i) => `${i ? 'L' : 'M'}${p[0].toFixed(1)},${p[1].toFixed(1)}`).join(' ') ?? '',
);
const area = computed(() => {
  if (!pts.value) return '';
  const first = pts.value[0];
  const last = pts.value[pts.value.length - 1];
  return `${line.value} L${last[0].toFixed(1)},${props.height} L${first[0].toFixed(1)},${props.height} Z`;
});
const gid = `sg${Math.random().toString(36).slice(2, 8)}`;
</script>

<template>
  <svg v-if="pts" :width="width" :height="height" :viewBox="`0 0 ${width} ${height}`" aria-hidden="true">
    <defs>
      <linearGradient :id="gid" x1="0" y1="0" x2="0" y2="1">
        <stop offset="0" :stop-color="color" stop-opacity="0.22" />
        <stop offset="1" :stop-color="color" stop-opacity="0" />
      </linearGradient>
    </defs>
    <path :d="area" :fill="`url(#${gid})`" />
    <path
      :d="line"
      fill="none"
      :stroke="color"
      stroke-width="1.8"
      stroke-linejoin="round"
      stroke-linecap="round"
    />
    <circle :cx="pts[pts.length - 1][0]" :cy="pts[pts.length - 1][1]" r="2.6" :fill="color" />
  </svg>
  <span v-else class="muted small">추이 표본 부족</span>
</template>
