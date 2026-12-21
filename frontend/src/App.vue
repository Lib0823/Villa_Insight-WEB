<script setup lang="ts">
import { onMounted, onUnmounted, ref } from 'vue';
import { RouterLink, RouterView } from 'vue-router';
import { adminApi } from '@/api';
import type { SystemStatus } from '@/api/types';
import { useAlertStore } from '@/stores/alerts';
import ChatPanel from '@/components/ChatPanel.vue';
import Icon from '@/components/ui/Icon.vue';
import { useCompareStore } from '@/stores/compare';
import { useToastStore } from '@/stores/toast';
import { useThemeStore } from '@/stores/theme';

const alerts = useAlertStore();
const compare = useCompareStore();
const toast = useToastStore();
const theme = useThemeStore();
const THEME_LABEL = { system: '시스템 설정', light: '라이트', dark: '다크' } as const;
const THEME_ICON = { system: 'monitor', light: 'sun', dark: 'moon' } as const;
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
    <RouterLink to="/map" class="brand">
      <svg class="logo" viewBox="0 0 32 32" aria-hidden="true">
        <defs>
          <linearGradient id="lg" x1="0" y1="0" x2="1" y2="1">
            <stop offset="0" stop-color="#2f5bea" />
            <stop offset="1" stop-color="#6d4ae0" />
          </linearGradient>
        </defs>
        <rect width="32" height="32" rx="9" fill="url(#lg)" />
        <path d="M8 23V13l8-5 8 5v10" fill="none" stroke="#fff" stroke-width="2.2" stroke-linejoin="round" />
        <path d="M12.5 23v-5h7v5" fill="none" stroke="#fff" stroke-width="2.2" stroke-linejoin="round" />
        <path d="m19 11.5 3-3m0 0h-2.5m2.5 0V11" stroke="#9fe0c0" stroke-width="1.8" stroke-linecap="round" fill="none" />
      </svg>
      <span class="name">Villa Insight</span>
    </RouterLink>
    <nav>
      <RouterLink to="/map"><Icon name="map" :size="17" /><span>지도</span></RouterLink>
      <RouterLink to="/compare">
        <Icon name="compare" :size="17" /><span>비교</span>
        <span v-if="compare.regions.length + compare.listings.length" class="count soft">
          {{ compare.regions.length + compare.listings.length }}
        </span>
      </RouterLink>
      <RouterLink to="/watch">
        <Icon name="star" :size="17" /><span>내 관심</span>
        <span v-if="alerts.unread > 0" class="count">{{ alerts.unread }}</span>
      </RouterLink>
      <RouterLink to="/tools"><Icon name="calc" :size="17" /><span>투자 계산기</span></RouterLink>
      <RouterLink to="/regulations"><Icon name="shield" :size="17" /><span>세금·규제</span></RouterLink>
    </nav>
    <div class="status small" v-if="status && status.phase !== 'READY'">
      <span class="badge" :class="status.phase === 'FAILED' ? 'danger' : 'warn'">{{ status.message }}</span>
    </div>
    <button
      class="theme-btn ghost"
      type="button"
      :title="`테마: ${THEME_LABEL[theme.mode]} (눌러서 바꾸기)`"
      :aria-label="`테마 ${THEME_LABEL[theme.mode]}, 눌러서 바꾸기`"
      @click="theme.cycle()"
    >
      <Icon :name="THEME_ICON[theme.mode]" :size="18" />
      <span class="theme-label">{{ THEME_LABEL[theme.mode] }}</span>
    </button>
  </header>
  <div class="shell">
    <main>
      <RouterView />
    </main>
    <ChatPanel />
  </div>
  <TransitionGroup name="toast" tag="div" class="toasts">
    <div v-for="t in toast.items" :key="t.id" class="toast" :class="t.tone">
      <Icon :name="t.tone === 'warn' ? 'alert' : t.tone === 'good' ? 'check' : 'info'" :size="16" />
      <span>{{ t.text }}</span>
      <RouterLink v-if="t.action" :to="t.action.to" class="toast-act" @click="toast.dismiss(t.id)">{{ t.action.label }}</RouterLink>
    </div>
  </TransitionGroup>
</template>

<style scoped>
.topbar {
  position: sticky;
  top: 0;
  z-index: 1000;
  display: flex;
  align-items: center;
  gap: 28px;
  padding: 0 20px;
  height: 56px;
  background: var(--topbar-bg);
  backdrop-filter: saturate(1.6) blur(10px);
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
  display: flex;
  align-items: center;
  gap: 9px;
  color: var(--text);
  flex: none;
}

.logo {
  width: 30px;
  height: 30px;
}

.name {
  font-weight: 800;
  font-size: 16px;
  letter-spacing: -0.03em;
}

nav {
  display: flex;
  gap: 2px;
  min-width: 0;
  overflow-x: auto;
  scrollbar-width: none;
}

nav a {
  position: relative;
  padding: 7px 12px;
  border-radius: 10px;
  color: var(--muted);
  display: flex;
  align-items: center;
  gap: 6px;
  font-weight: 600;
  white-space: nowrap;
  transition:
    background 0.15s,
    color 0.15s;
}

nav a:hover {
  color: var(--text);
  background: var(--surface-2);
}

nav a.router-link-active {
  background: var(--accent-soft);
  color: var(--accent);
}

.count {
  background: var(--danger);
  color: #fff;
  border-radius: 999px;
  font-size: 11px;
  padding: 0 6px;
  line-height: 18px;
  font-weight: 700;
}

.count.soft {
  background: var(--accent);
}

.status {
  margin-left: auto;
}

.theme-btn {
  flex: none;
  margin-left: auto;
  padding: 6px 10px;
  gap: 6px;
  color: var(--muted);
}

.status + .theme-btn {
  margin-left: 0;
}

.theme-label {
  font-size: 12px;
}

.toasts {
  position: fixed;
  left: 50%;
  bottom: 24px;
  transform: translateX(-50%);
  z-index: 3000;
  display: flex;
  flex-direction: column;
  gap: 8px;
  align-items: center;
  pointer-events: none;
}

.toast {
  pointer-events: auto;
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 10px 14px 10px 12px;
  border-radius: 12px;
  background: var(--toast-bg);
  color: #fff;
  font-size: 13px;
  font-weight: 500;
  box-shadow: var(--shadow-lg);
  max-width: min(92vw, 520px);
}

.toast.good .icon {
  color: #6ee7b0;
}

.toast.warn .icon {
  color: #fcd068;
}

.toast-act {
  color: #9db6ff;
  font-weight: 700;
  white-space: nowrap;
}

.toast-enter-active,
.toast-leave-active {
  transition: all 0.25s ease;
}

.toast-enter-from,
.toast-leave-to {
  opacity: 0;
  transform: translateY(10px);
}

@media (max-width: 1100px) {
  .topbar {
    gap: 14px;
  }

  .name {
    display: none;
  }

  .theme-label {
    display: none;
  }
}

@media (max-width: 640px) {
  .topbar {
    height: 52px;
    gap: 8px;
    padding: 0 8px;
  }

  nav a {
    padding: 6px 9px;
    font-size: 13px;
    gap: 4px;
  }

  nav a .icon {
    display: none;
  }

  .status {
    display: none;
  }
}
</style>
