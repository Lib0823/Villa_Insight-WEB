<script setup lang="ts">
import {
  CategoryScale,
  Chart,
  Legend,
  LinearScale,
  LineController,
  LineElement,
  PointElement,
  Tooltip,
} from 'chart.js';
import { onMounted, onUnmounted, ref, watch } from 'vue';
import type { RegionTrend } from '@/api/types';
import { useThemeStore } from '@/stores/theme';
import { applyChartTheme } from '@/utils/chartTheme';

Chart.register(LineController, LineElement, PointElement, LinearScale, CategoryScale, Tooltip, Legend);

const props = defineProps<{ series: RegionTrend[]; height?: number }>();
const canvas = ref<HTMLCanvasElement>();
let chart: Chart | undefined;
const theme = useThemeStore();
const COLORS = ['#2f5bea', '#e4573f', '#1a9850', '#7b3fe4', '#d98a00', '#0aa2c0'];

function draw() {
  chart?.destroy();
  applyChartTheme(theme.isDark);
  const labels = [...new Set(props.series.flatMap((s) => s.points.map((p) => p.ym)))].sort();
  chart = new Chart(canvas.value!, {
    type: 'line',
    data: {
      labels,
      datasets: props.series.map((s, i) => ({
        label: s.name,
        data: labels.map((ym) => s.points.find((p) => p.ym === ym)?.medianPpm2 ?? null),
        borderColor: COLORS[i % COLORS.length],
        backgroundColor: COLORS[i % COLORS.length],
        spanGaps: true,
        tension: 0.3,
        pointRadius: 2,
      })),
    },
    options: {
      responsive: true,
      maintainAspectRatio: false,
      plugins: { legend: { display: props.series.length > 1, position: 'bottom' } },
      scales: { y: { title: { display: true, text: '㎡당 중위가 (만 원)' } } },
    },
  });
}

onMounted(draw);
onUnmounted(() => chart?.destroy());
watch(() => props.series, draw, { deep: true });
watch(() => theme.isDark, draw);
</script>

<template>
  <div :style="{ height: `${height ?? 220}px` }"><canvas ref="canvas"></canvas></div>
</template>
