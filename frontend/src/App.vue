<script setup lang="ts">
import { onMounted, onUnmounted, ref } from 'vue';
import { RouterLink, RouterView } from 'vue-router';
import { adminApi } from '@/api';
import type { SystemStatus } from '@/api/types';
import { useAlertStore } from '@/stores/alerts';
import ChatPanel from '@/components/ChatPanel.vue';

const alerts = useAlertStore();
const status = ref<SystemStatus | null>(null);
let timer: number | undefined;

async function poll() {
  try {
    status.value = await adminApi.status();
  } catch {
    status.value = { phase: 'STARTING', message: '서버에 연결하는 중' };
  }
  await alerts.refresh();
  const delay = status.value?.phase === 'READY' ? 60_000 : 3_000;
  timer = window.setTimeout(poll, delay);
}

onMounted(poll);
onUnmounted(() => window.clearTimeout(timer));
</script>

<template>
  <header class="topbar">
    <div class="brand">Villa Insight</div>
    <nav>
      <RouterLink to="/map">지도</RouterLink>
      <RouterLink to="/watch">
        내 관심
        <span v-if="alerts.unread > 0" class="count">{{ alerts.unread }}</span>
      </RouterLink>
      <RouterLink to="/regulations">세금·규제</RouterLink>
    </nav>
    <div class="status small" v-if="status && status.phase !== 'READY'">
      <span class="badge" :class="status.phase === 'FAILED' ? 'danger' : 'warn'">{{ status.message }}</span>
    </div>
  </header>
  <div class="shell">
    <main>
      <RouterView />
    </main>
    <ChatPanel />
  </div>
</template>

<style scoped>
.topbar {
  position: sticky;
  top: 0;
  z-index: 1000;
  display: flex;
  align-items: center;
  gap: 24px;
  padding: 0 20px;
  height: 52px;
  background: var(--surface);
  border-bottom: 1px solid var(--border);
}

.shell {
  display: flex;
  align-items: flex-start;
}

/* 채팅 칸만큼 좁아지므로 화면들은 창 폭 대신 이 칸의 폭을 보고 배치를 바꾼다(@container) */
main {
  flex: 1;
  min-width: 0;
  container-type: inline-size;
}

.brand {
  font-weight: 700;
  font-size: 16px;
}

nav {
  display: flex;
  gap: 4px;
}

nav a {
  padding: 6px 12px;
  border-radius: 8px;
  color: var(--muted);
  display: flex;
  align-items: center;
  gap: 6px;
}

nav a.router-link-active {
  background: var(--accent-soft);
  color: var(--accent);
  font-weight: 600;
}

.count {
  background: var(--danger);
  color: #fff;
  border-radius: 999px;
  font-size: 11px;
  padding: 0 6px;
  line-height: 18px;
}

.status {
  margin-left: auto;
}

@media (max-width: 820px) {
  .topbar {
    gap: 12px;
    padding: 0 12px;
  }

  .brand {
    display: none;
  }
}

@media (max-width: 640px) {
  .topbar {
    height: 48px;
    gap: 8px;
    padding: 0 8px;
  }

  nav a {
    padding: 6px 10px;
    font-size: 14px;
  }

  .status {
    display: none;
  }
}
</style>
