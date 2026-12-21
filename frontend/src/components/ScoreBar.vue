<script setup lang="ts">
import { computed } from 'vue';
import { scoreColor } from '@/utils/format';

const props = defineProps<{ label: string; value: number | null; max: number; hint?: string; color?: string }>();
const ratio = computed(() => (props.value === null ? 0 : Math.max(0, Math.min(1, props.value / props.max))));
</script>

<template>
  <div class="bar" :title="hint">
    <div class="head">
      <span>{{ label }}</span>
      <span class="num">{{ value === null ? '-' : Math.round(value) }} / {{ max }}</span>
    </div>
    <div class="track">
      <div class="fill" :style="{ width: `${ratio * 100}%`, background: color ?? scoreColor(ratio) }"></div>
    </div>
  </div>
</template>

<style scoped>
.head {
  display: flex;
  justify-content: space-between;
  font-size: 13px;
}

.track {
  height: 6px;
  background: var(--track);
  border-radius: 999px;
  overflow: hidden;
  margin-top: 4px;
}

.fill {
  height: 100%;
  border-radius: 999px;
}
</style>
