<script setup lang="ts">
import { computed } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import CashflowCalc from '@/components/tools/CashflowCalc.vue';
import JeonseCheck from '@/components/tools/JeonseCheck.vue';
import LoanCalc from '@/components/tools/LoanCalc.vue';
import Icon from '@/components/ui/Icon.vue';
import PageHeader from '@/components/ui/PageHeader.vue';

const route = useRoute();
const router = useRouter();

const TOOLS = [
  { code: 'cashflow', label: '수익률·현금흐름', icon: 'trend' },
  { code: 'jeonse', label: '전세 안전 진단', icon: 'shield' },
  { code: 'loan', label: '대출 상환', icon: 'key' },
] as const;

const tool = computed(() =>
  TOOLS.some((t) => t.code === route.query.tool) ? (route.query.tool as string) : 'cashflow',
);

function setTool(code: string) {
  router.replace({ query: { ...route.query, tool: code } });
}
</script>

<template>
  <div class="page stack">
    <PageHeader
      icon="calc"
      title="투자 계산기"
      desc="매수 전에 필요한 현금, 월 현금흐름, 보유 후 수익률, 전세 위험, 대출 상환을 숫자로 확인합니다."
    />
    <div class="tools">
      <button
        v-for="t in TOOLS"
        :key="t.code"
        class="tool"
        :class="{ on: tool === t.code }"
        @click="setTool(t.code)"
      >
        <span class="ico"><Icon :name="t.icon" :size="18" /></span>{{ t.label }}
      </button>
    </div>
    <CashflowCalc v-if="tool === 'cashflow'" />
    <JeonseCheck v-else-if="tool === 'jeonse'" />
    <LoanCalc v-else />
  </div>
</template>

<style scoped>
.tools {
  display: flex;
  gap: 8px;
  overflow-x: auto;
  scrollbar-width: none;
}

.tool {
  flex: none;
}

.tool {
  padding: 8px 16px 8px 8px;
  border-radius: 12px;
  background: var(--surface);
  gap: 10px;
  font-size: 14px;
}

.ico {
  width: 32px;
  height: 32px;
  border-radius: 10px;
  display: grid;
  place-items: center;
  background: var(--surface-2);
  color: var(--muted);
}

.tool.on {
  border-color: var(--accent);
  color: var(--accent);
  box-shadow: 0 0 0 3px rgba(47, 91, 234, 0.12);
}

.tool.on .ico {
  background: var(--accent);
  color: #fff;
}

@container (max-width: 520px) {
  .tool {
    font-size: 13px;
    padding: 6px 12px 6px 6px;
  }

  .ico {
    width: 26px;
    height: 26px;
  }
}
</style>
