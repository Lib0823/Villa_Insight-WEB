<script setup lang="ts">
import Icon from './Icon.vue';

/** 비어 있는 영역. 무엇을 하면 채워지는지 알려 주고 바로 갈 버튼을 slot 으로 받는다. */
defineProps<{ icon?: string; title: string; desc?: string; compact?: boolean }>();
</script>

<template>
  <div class="empty" :class="{ compact }">
    <div class="ico"><Icon :name="icon ?? 'info'" :size="compact ? 20 : 26" /></div>
    <div class="title">{{ title }}</div>
    <div v-if="desc" class="desc">{{ desc }}</div>
    <div v-if="$slots.default" class="actions"><slot /></div>
  </div>
</template>

<style scoped>
.empty {
  display: flex;
  flex-direction: column;
  align-items: center;
  text-align: center;
  padding: 32px 16px;
  border: 1.5px dashed var(--border-strong);
  border-radius: var(--radius);
  background: var(--surface-2);
}

.empty.compact {
  padding: 18px 12px;
}

.ico {
  width: 52px;
  height: 52px;
  border-radius: 16px;
  display: grid;
  place-items: center;
  background: var(--accent-soft);
  color: var(--accent);
  margin-bottom: 10px;
}

.compact .ico {
  width: 40px;
  height: 40px;
  border-radius: 12px;
}

.title {
  font-weight: 700;
  font-size: 15px;
}

.desc {
  color: var(--muted);
  font-size: 13px;
  margin-top: 4px;
  max-width: 420px;
}

.actions {
  margin-top: 14px;
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
  justify-content: center;
}
</style>
