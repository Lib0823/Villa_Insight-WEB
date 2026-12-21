<script setup lang="ts">
import { computed } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import ListingCompare from '@/components/compare/ListingCompare.vue';
import RegionCompare from '@/components/compare/RegionCompare.vue';
import Icon from '@/components/ui/Icon.vue';
import PageHeader from '@/components/ui/PageHeader.vue';
import { useCompareStore } from '@/stores/compare';

const route = useRoute();
const router = useRouter();
const store = useCompareStore();

const tab = computed<'regions' | 'listings'>(() => (route.query.tab === 'listings' ? 'listings' : 'regions'));

function setTab(t: 'regions' | 'listings') {
  router.replace({ query: { ...route.query, tab: t } });
}

function clear() {
  store.clear(tab.value);
}
</script>

<template>
  <div class="page stack">
    <PageHeader
      icon="compare"
      title="비교"
      desc="고민 중인 동과 매물을 최대 4개까지 나란히 놓고, 어디가 어떤 점에서 나은지 봅니다."
    >
      <button v-if="(tab === 'regions' ? store.regions : store.listings).length" class="ghost" @click="clear">
        <Icon name="trash" :size="15" /> 모두 비우기
      </button>
    </PageHeader>
    <div>
      <div class="seg">
        <button :class="{ on: tab === 'regions' }" @click="setTab('regions')">
          <Icon name="map" :size="15" /> 지역 비교 <span class="n">{{ store.regions.length }}</span>
        </button>
        <button :class="{ on: tab === 'listings' }" @click="setTab('listings')">
          <Icon name="building" :size="15" /> 매물 비교 <span class="n">{{ store.listings.length }}</span>
        </button>
      </div>
    </div>
    <KeepAlive>
      <RegionCompare v-if="tab === 'regions'" />
      <ListingCompare v-else />
    </KeepAlive>
  </div>
</template>

<style scoped>
.n {
  font-size: 11px;
  background: var(--track-strong);
  color: var(--muted);
  border-radius: 999px;
  padding: 0 6px;
  line-height: 17px;
}

.seg button.on .n {
  background: var(--accent);
  color: #fff;
}
</style>
