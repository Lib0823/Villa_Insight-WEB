import { defineStore } from 'pinia';
import { ref, watch } from 'vue';

/** 비교 바구니. 지도·매물 분석·관심 화면에서 담고 비교 탭에서 본다. 브라우저에 저장해 새로고침해도 남는다. */
export const MAX_COMPARE = 4;
const KEY = 'villa-insight.compare.v1';

interface Saved {
  regions: { admCd: string; name: string }[];
  listings: { id: number; title: string }[];
}

function read(): Saved {
  try {
    const raw = JSON.parse(localStorage.getItem(KEY) ?? '{}');
    return { regions: raw.regions ?? [], listings: raw.listings ?? [] };
  } catch {
    return { regions: [], listings: [] };
  }
}

export const useCompareStore = defineStore('compare', () => {
  const saved = read();
  const regions = ref(saved.regions);
  const listings = ref(saved.listings);

  watch(
    [regions, listings],
    () => localStorage.setItem(KEY, JSON.stringify({ regions: regions.value, listings: listings.value })),
    {
      deep: true,
    },
  );

  const hasRegion = (admCd: string) => regions.value.some((r) => r.admCd === admCd);
  const hasListing = (id: number) => listings.value.some((l) => l.id === id);

  /** 담으면 true, 이미 가득 차서 못 담으면 false. */
  function addRegion(admCd: string, name: string): boolean {
    if (hasRegion(admCd)) return true;
    if (regions.value.length >= MAX_COMPARE) return false;
    regions.value.push({ admCd, name });
    return true;
  }

  function removeRegion(admCd: string) {
    regions.value = regions.value.filter((r) => r.admCd !== admCd);
  }

  function addListing(id: number, title: string): boolean {
    if (hasListing(id)) return true;
    if (listings.value.length >= MAX_COMPARE) return false;
    listings.value.push({ id, title });
    return true;
  }

  function removeListing(id: number) {
    listings.value = listings.value.filter((l) => l.id !== id);
  }

  function clear(kind: 'regions' | 'listings') {
    if (kind === 'regions') regions.value = [];
    else listings.value = [];
  }

  return {
    regions,
    listings,
    hasRegion,
    hasListing,
    addRegion,
    removeRegion,
    addListing,
    removeListing,
    clear,
  };
});
