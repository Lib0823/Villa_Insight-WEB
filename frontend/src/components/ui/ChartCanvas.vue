<script setup lang="ts">
import {
  ArcElement,
  BarController,
  BarElement,
  BubbleController,
  CategoryScale,
  Chart,
  type ChartConfiguration,
  DoughnutController,
  Filler,
  Legend,
  LinearScale,
  LineController,
  LineElement,
  PointElement,
  RadarController,
  RadialLinearScale,
  ScatterController,
  Tooltip,
} from 'chart.js';
import { onMounted, onUnmounted, ref, watch } from 'vue';
import { useThemeStore } from '@/stores/theme';
import { applyChartTheme } from '@/utils/chartTheme';

Chart.register(
  ArcElement,
  BarController,
  BarElement,
  BubbleController,
  CategoryScale,
  DoughnutController,
  Filler,
  Legend,
  LinearScale,
  LineController,
  LineElement,
  PointElement,
  RadarController,
  RadialLinearScale,
  ScatterController,
  Tooltip,
);

Chart.defaults.font.family =
  "'Pretendard', -apple-system, BlinkMacSystemFont, 'Apple SD Gothic Neo', sans-serif";
Chart.defaults.plugins.tooltip.padding = 10;
Chart.defaults.plugins.tooltip.cornerRadius = 8;
Chart.defaults.plugins.legend.labels.usePointStyle = true;
Chart.defaults.plugins.legend.labels.boxWidth = 8;

/** chart.js 설정을 그대로 받아 그리는 얇은 래퍼. 설정이 바뀌면 다시 그린다. */
const props = withDefaults(defineProps<{ config: ChartConfiguration; height?: number }>(), { height: 240 });
const canvas = ref<HTMLCanvasElement>();
let chart: Chart | undefined;
const theme = useThemeStore();

function draw() {
  chart?.destroy();
  applyChartTheme(theme.isDark);
  if (!canvas.value) return;
  const cfg = props.config;
  chart = new Chart(canvas.value, {
    ...cfg,
    options: { responsive: true, maintainAspectRatio: false, ...(cfg.options ?? {}) },
  } as ChartConfiguration);
}

onMounted(draw);
onUnmounted(() => chart?.destroy());
watch(() => props.config, draw, { deep: true });
// 테마가 바뀌면 축·격자·툴팁 색을 새로 넣어 다시 그린다.
watch(() => theme.isDark, draw);
</script>

<template>
  <div class="chart" :style="{ height: `${height}px` }"><canvas ref="canvas"></canvas></div>
</template>

<style scoped>
.chart {
  position: relative;
  min-width: 0;
}
</style>
