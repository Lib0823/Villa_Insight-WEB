import { defineStore } from 'pinia';
import { ref } from 'vue';
import type { ScreenContext } from '@/api/types';

/**
 * 사용자가 지금 보고 있는 화면 요약. 각 화면이 상태가 바뀔 때 set 으로 올리고,
 * 채팅은 메시지를 보낼 때 이 값을 함께 보낸다.
 */
export const useScreenStore = defineStore('screen', () => {
  const context = ref<ScreenContext>({ page: 'unknown', title: '', path: '/' });
  const suggestions = ref<string[]>([]);

  function set(page: string, title: string, data: Record<string, unknown>, questions: string[] = []) {
    context.value = { page, title, path: window.location.pathname, ...data };
    suggestions.value = questions;
  }

  return { context, suggestions, set };
});
