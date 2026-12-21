<script setup lang="ts">
import Icon from './Icon.vue';

/** 숫자 하나를 크게 보여 주는 지표 타일. tone 으로 의미 색을 준다. */
defineProps<{
  label: string;
  value: string;
  sub?: string;
  icon?: string;
  tone?: 'accent' | 'good' | 'warn' | 'danger' | 'violet' | 'gray';
}>();
</script>

<template>
  <div class="kpi" :class="tone ?? 'accent'">
    <div class="top">
      <span class="label">{{ label }}</span>
      <span v-if="icon" class="ico"><Icon :name="icon" :size="16" /></span>
    </div>
    <div class="value tnum">{{ value }}</div>
    <div v-if="sub || $slots.default" class="sub">
      <slot>{{ sub }}</slot>
    </div>
  </div>
</template>

<style scoped>
.kpi {
  background: var(--surface);
  border: 1px solid var(--border);
  border-radius: var(--radius);
  padding: 14px 16px;
  box-shadow: var(--shadow-sm);
  min-width: 0;
  --tone: var(--accent);
  --tone-soft: var(--accent-soft);
}

.kpi.good {
  --tone: var(--good);
  --tone-soft: var(--good-soft);
}

.kpi.warn {
  --tone: var(--warn);
  --tone-soft: var(--warn-soft);
}

.kpi.danger {
  --tone: var(--danger);
  --tone-soft: var(--danger-soft);
}

.kpi.violet {
  --tone: var(--violet);
  --tone-soft: var(--violet-soft);
}

.kpi.gray {
  --tone: var(--muted);
  --tone-soft: var(--track);
}

.top {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 8px;
}

.label {
  font-size: 12px;
  font-weight: 600;
  color: var(--muted);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.ico {
  width: 28px;
  height: 28px;
  border-radius: 9px;
  display: grid;
  place-items: center;
  color: var(--tone);
  background: var(--tone-soft);
  flex: none;
}

.value {
  font-size: 22px;
  font-weight: 800;
  letter-spacing: -0.03em;
  margin-top: 6px;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.sub {
  font-size: 12px;
  color: var(--muted);
  margin-top: 2px;
}
</style>
