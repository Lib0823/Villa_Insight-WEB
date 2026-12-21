import { defineStore } from 'pinia';
import { computed, ref, watch } from 'vue';

/**
 * 화면 테마. 'system' 이면 운영체제 설정(prefers-color-scheme)을 따라가고,
 * 사용자가 고른 값은 브라우저에 저장한다. index.html 의 인라인 스크립트가
 * 같은 키를 읽어 첫 화면부터 깜빡임 없이 data-theme 을 붙인다.
 */
export type ThemeMode = 'system' | 'light' | 'dark';
export const THEME_KEY = 'villa-insight.theme';
const MODES: ThemeMode[] = ['system', 'light', 'dark'];

function readMode(): ThemeMode {
  try {
    const v = localStorage.getItem(THEME_KEY) as ThemeMode | null;
    return v && MODES.includes(v) ? v : 'system';
  } catch {
    return 'system';
  }
}

export const useThemeStore = defineStore('theme', () => {
  const mode = ref<ThemeMode>(readMode());
  const media = typeof window !== 'undefined' && window.matchMedia ? window.matchMedia('(prefers-color-scheme: dark)') : null;
  const systemDark = ref(media?.matches ?? false);
  media?.addEventListener('change', (e) => (systemDark.value = e.matches));

  const resolved = computed<'light' | 'dark'>(() =>
    mode.value === 'system' ? (systemDark.value ? 'dark' : 'light') : mode.value,
  );
  const isDark = computed(() => resolved.value === 'dark');

  function apply() {
    const root = document.documentElement;
    root.dataset.theme = resolved.value;
    root.style.colorScheme = resolved.value;
  }

  watch(resolved, apply, { immediate: true });
  watch(mode, (m) => {
    try {
      if (m === 'system') localStorage.removeItem(THEME_KEY);
      else localStorage.setItem(THEME_KEY, m);
    } catch {
      /* 저장 못 하는 환경(사생활 보호 모드 등)에서는 이번 방문에만 적용 */
    }
  });

  /** 시스템 → 라이트 → 다크 순으로 돈다. */
  function cycle() {
    mode.value = MODES[(MODES.indexOf(mode.value) + 1) % MODES.length];
  }

  return { mode, resolved, isDark, cycle };
});
