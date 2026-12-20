import { MAX_COMPARE, useCompareStore } from '@/stores/compare';
import { useToastStore } from '@/stores/toast';

/** 담기/빼기 토글 + 결과를 토스트로 알려 준다. 여러 화면이 같은 문구를 쓰게 모아 둔다. */
export function toggleRegionCompare(admCd: string, name: string) {
  const store = useCompareStore();
  const toast = useToastStore();
  if (store.hasRegion(admCd)) {
    store.removeRegion(admCd);
    toast.show(`${name}을(를) 비교에서 뺐어요`);
  } else if (store.addRegion(admCd, name)) {
    toast.show(`${name}을(를) 지역 비교에 담았어요 (${store.regions.length}/${MAX_COMPARE})`, {
      tone: 'good',
      action: { label: '비교 보기', to: '/compare?tab=regions' },
    });
  } else {
    toast.show(`지역 비교는 ${MAX_COMPARE}곳까지예요. 비교 탭에서 하나를 빼 주세요`, {
      tone: 'warn',
      action: { label: '비교 탭', to: '/compare?tab=regions' },
    });
  }
}

export function toggleListingCompare(id: number, title: string) {
  const store = useCompareStore();
  const toast = useToastStore();
  if (store.hasListing(id)) {
    store.removeListing(id);
    toast.show('매물을 비교에서 뺐어요');
  } else if (store.addListing(id, title)) {
    toast.show(`매물 비교에 담았어요 (${store.listings.length}/${MAX_COMPARE})`, {
      tone: 'good',
      action: { label: '비교 보기', to: '/compare?tab=listings' },
    });
  } else {
    toast.show(`매물 비교는 ${MAX_COMPARE}건까지예요. 비교 탭에서 하나를 빼 주세요`, {
      tone: 'warn',
      action: { label: '비교 탭', to: '/compare?tab=listings' },
    });
  }
}
