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
});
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
    <div class="sample-note">클립은 사람이 보고 한 건씩 저장하는 기능입니다. 자동 수집은 하지 않습니다.</div>
  </form>
</template>
