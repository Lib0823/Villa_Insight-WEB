<script setup lang="ts">
import type { RiskStatus } from '@/api/types';

defineProps<{ status: RiskStatus }>();
const LABEL: Record<RiskStatus, string> = { PASS: '문제 없음', CHECK: '확인 필요', CAUTION: '주의', BLOCK: '보류 사유' };
const CLASS: Record<RiskStatus, string> = { PASS: 'good', CHECK: 'gray', CAUTION: 'warn', BLOCK: 'danger' };
</script>

<template>
  <span class="badge" :class="CLASS[status]">{{ LABEL[status] }}</span>
</template>
