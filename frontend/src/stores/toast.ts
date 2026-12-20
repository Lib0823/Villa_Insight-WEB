import { defineStore } from 'pinia';
import { ref } from 'vue';

export interface Toast {
  id: number;
  text: string;
  tone: 'info' | 'good' | 'warn';
  action?: { label: string; to: string };
}

/** 화면 아래에 잠깐 뜨는 알림. */
export const useToastStore = defineStore('toast', () => {
  const items = ref<Toast[]>([]);
  let seq = 0;

  function show(text: string, opts: { tone?: Toast['tone']; action?: Toast['action']; ms?: number } = {}) {
    const id = ++seq;
    items.value.push({ id, text, tone: opts.tone ?? 'info', action: opts.action });
    window.setTimeout(() => dismiss(id), opts.ms ?? 3500);
  }

  function dismiss(id: number) {
    items.value = items.value.filter((t) => t.id !== id);
  }

  return { items, show, dismiss };
});
