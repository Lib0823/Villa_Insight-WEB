import { defineStore } from 'pinia';
import { ref } from 'vue';
import { watchApi } from '@/api';

/** 상단 탭의 새 알림 수. */
export const useAlertStore = defineStore('alerts', () => {
  const unread = ref(0);

  async function refresh() {
    try {
      unread.value = (await watchApi.unreadCount()).count;
    } catch {
      /* 서버 준비 전 */
    }
  }

  return { unread, refresh };
});
