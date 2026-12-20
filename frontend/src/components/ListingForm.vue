<script setup lang="ts">
import { reactive, ref } from 'vue';
import { listingApi } from '@/api';
import type { ListingItem } from '@/api/types';

const props = defineProps<{ defaultAddress?: string }>();
const emit = defineEmits<{ created: [item: ListingItem]; cancel: [] }>();

const form = reactive({
  address: props.defaultAddress ?? '',
  buildingName: '',
  exclusiveArea: undefined as number | undefined,
  floor: undefined as number | undefined,
  askingPrice: undefined as number | undefined,
  url: '',
  memo: '',
  clip: false,
  buildYear: undefined as number | undefined,
  auctionCaseNo: '',
});

// 다른 사이트(네이버부동산·법원경매정보 등) 매물 화면에서 복사한 글을 붙여 넣으면 칸을 채운다. 페이지를 가져오지는 않는다.
const pasted = ref('');
const parseNote = ref('');
async function readPaste() {
  parseNote.value = '';
  if (!pasted.value.trim()) return;
  try {
    const d = await listingApi.parse(pasted.value);
    if (d.address) form.address = d.address;
    if (d.buildingName) form.buildingName = d.buildingName;
    if (d.exclusiveArea) form.exclusiveArea = d.exclusiveArea;
    if (d.floor != null) form.floor = d.floor;
    if (d.buildYear) form.buildYear = d.buildYear;
    if (d.askingPrice) form.askingPrice = d.askingPrice;
    if (d.url) form.url = d.url;
    if (d.memo) form.memo = d.memo;
    form.auctionCaseNo = d.auctionCaseNo ?? '';
    form.clip = true;
    const missing = [!d.address && '주소', !d.exclusiveArea && '전용면적', !d.askingPrice && '가격'].filter(Boolean);
    parseNote.value =
      (d.site ? `${d.site} 매물로 읽었습니다. ` : '') +
      (d.auctionCaseNo ? `경매 ${d.auctionCaseNo}, 가격은 최저매각가로 넣었습니다. ` : '') +
      (missing.length ? `${missing.join('·')}는 못 찾았으니 직접 넣어 주세요.` : '값을 확인하고 저장하세요.');
  } catch (e) {
    parseNote.value = (e as Error).message;
  }
}
function onPaste() {
  // 붙여 넣은 글이 v-model 에 들어간 다음에 읽는다.
  window.setTimeout(readPaste, 0);
}
const error = ref('');
const saving = ref(false);

async function submit() {
  error.value = '';
  if (!form.address || !form.exclusiveArea || !form.askingPrice) {
    error.value = '주소, 전용면적, 가격은 꼭 넣어 주세요.';
    return;
  }
  saving.value = true;
  try {
    const item = await listingApi.create({
      address: form.address,
      buildingName: form.buildingName || undefined,
      exclusiveArea: form.exclusiveArea,
      floor: form.floor,
      askingPrice: form.askingPrice,
      url: form.url || undefined,
      memo: form.memo || undefined,
      clip: form.clip,
      buildYear: form.buildYear,
      auctionCaseNo: form.auctionCaseNo || undefined,
    });
    emit('created', item);
  } catch (e) {
    error.value = (e as Error).message;
  } finally {
    saving.value = false;
  }
}
</script>

<template>
  <form class="stack" style="gap: 10px" @submit.prevent="submit">
    <div class="paste">
      <textarea
        v-model="pasted"
        rows="3"
        placeholder="매물 링크와 화면 글을 붙여 넣으세요 (네이버부동산·직방·법원경매정보 등). 예) 매매 2억 3,500 / 관악구 봉천동 862-1 / 59.5/42.1㎡, 3/5층"
        @paste="onPaste"
      ></textarea>
      <div class="row" style="gap: 8px">
        <button type="button" class="small" @click="readPaste">붙여넣은 글 읽기</button>
        <span v-if="parseNote" class="small muted">{{ parseNote }}</span>
      </div>
    </div>
    <div class="row">
      <label><input type="radio" :value="false" v-model="form.clip" /> 내 매물 (중개사 연락·임장)</label>
      <label><input type="radio" :value="true" v-model="form.clip" /> 클립 (다른 사이트 매물 한 건)</label>
    </div>
    <input v-model="form.address" placeholder="지번·도로명 주소 아무거나 예) 관악구 인헌동 123-4, 남부순환로 1820" />
    <div class="row">
      <input v-model="form.buildingName" placeholder="건물명 (선택)" style="flex: 1" />
      <input v-model.number="form.exclusiveArea" type="number" step="0.01" placeholder="전용㎡" style="width: 90px" />
      <input v-model.number="form.floor" type="number" placeholder="층" style="width: 70px" />
    </div>
    <div class="row">
      <input v-model.number="form.askingPrice" type="number" placeholder="가격(만 원)" style="flex: 1" />
      <input v-model="form.url" placeholder="원본 링크 (선택)" style="flex: 2" />
    </div>
    <textarea v-model="form.memo" rows="2" placeholder="메모 (선택)"></textarea>
    <div v-if="error" class="small" style="color: var(--danger)">{{ error }}</div>
    <div class="row">
      <button type="submit" class="primary" :disabled="saving">저장하고 분석</button>
      <button type="button" @click="emit('cancel')">취소</button>
    </div>
    <div class="sample-note">
      붙여넣기는 사람이 보고 고른 매물 한 건을 저장하는 기능입니다. 링크의 페이지를 서버가 가져오지는 않습니다.
    </div>
  </form>
</template>
