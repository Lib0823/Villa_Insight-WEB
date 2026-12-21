<script setup lang="ts">
import { computed } from 'vue';
import { scoreColor } from '@/utils/format';

/** 원형 점수 게이지. 값/최대를 고리로, 가운데에 값을 쓴다. */
const props = withDefaults(
  defineProps<{ value: number | null; max: number; size?: number; color?: string; label?: string }>(),
  {
    size: 64,
  },
);

const R = 42;
const C = 2 * Math.PI * R;
const ratio = computed(() => (props.value === null ? 0 : Math.max(0, Math.min(1, props.value / props.max))));
const stroke = computed(() => props.color ?? scoreColor(ratio.value));
</script>

<template>
  <svg
    class="ring"
    :width="size"
    :height="size"
    viewBox="0 0 100 100"
    role="img"
    :aria-label="`${label ?? '점수'} ${value ?? '-'} / ${max}`"
  >
    <circle cx="50" cy="50" :r="R" class="bg" />
    <circle
      cx="50"
      cy="50"
      :r="R"
      class="fg"
      :stroke="stroke"
      :stroke-dasharray="`${ratio * C} ${C}`"
      transform="rotate(-90 50 50)"
    />
    <text x="50" :y="label ? 50 : 56" class="val">{{ value === null ? '-' : Math.round(value) }}</text>
    <text v-if="label" x="50" y="68" class="lbl">{{ label }}</text>
  </svg>
</template>

<style scoped>
.ring {
  flex: none;
}

.bg {
  fill: none;
  stroke: var(--track);
  stroke-width: 10;
}

.fg {
  fill: none;
  stroke-width: 10;
  stroke-linecap: round;
  transition: stroke-dasharray 0.6s ease;
}

.val {
  text-anchor: middle;
  font-size: 26px;
  font-weight: 800;
  fill: var(--text);
  letter-spacing: -0.04em;
}

.lbl {
  text-anchor: middle;
  font-size: 12px;
  fill: var(--muted);
  font-weight: 600;
}
</style>
