<script setup lang="ts">
import Icon from './Icon.vue';

/** 화면 맨 위 제목 줄. 아이콘 + 제목 + 한 줄 설명, 오른쪽에 동작 버튼(slot). */
defineProps<{ title: string; desc?: string; icon?: string; eyebrow?: string }>();
</script>

<template>
  <header class="page-head">
    <div class="lead">
      <div v-if="icon" class="mark"><Icon :name="icon" :size="22" /></div>
      <div>
        <div v-if="eyebrow" class="eyebrow">{{ eyebrow }}</div>
        <h1>{{ title }}</h1>
        <p v-if="desc" class="desc">{{ desc }}</p>
      </div>
    </div>
    <div class="actions"><slot /></div>
  </header>
</template>

<style scoped>
.page-head {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 16px;
  flex-wrap: wrap;
}

.lead {
  display: flex;
  gap: 14px;
  align-items: center;
  min-width: 0;
}

.mark {
  width: 46px;
  height: 46px;
  border-radius: 14px;
  display: grid;
  place-items: center;
  color: #fff;
  background: linear-gradient(135deg, #2f5bea, #6d4ae0);
  box-shadow: 0 6px 16px rgba(47, 91, 234, 0.28);
  flex: none;
}

.eyebrow {
  font-size: 12px;
  font-weight: 700;
  color: var(--accent);
  letter-spacing: 0.02em;
}

h1 {
  margin: 0;
}

.desc {
  margin: 2px 0 0;
  color: var(--muted);
  font-size: 13px;
}

.actions {
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
}

@container (max-width: 640px) {
  h1 {
    font-size: 20px;
  }

  .mark {
    width: 38px;
    height: 38px;
    border-radius: 12px;
  }
}
</style>
