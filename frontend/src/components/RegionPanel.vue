<script setup lang="ts">
import { ref } from 'vue';
import type { RegionDetail, RegionTrend } from '@/api/types';
import { formatManwon, formatNumber, formatPercent, formatRatio } from '@/utils/format';
import ScoreBar from './ScoreBar.vue';
import TrendChart from './TrendChart.vue';

defineProps<{ detail: RegionDetail; trend: RegionTrend | null; watched: boolean }>();
defineEmits<{ toggleWatch: [] }>();
const showItems = ref(true);

const STATUS_TEXT: Record<string, string> = { SAMPLE_SHORTAGE: '표본 부족', NO_DATA: '데이터 없음' };
</script>

<template>
  <div class="stack">
    <div class="card conclusion" :class="detail.score && detail.score.total >= 600 ? 'good' : 'warn'">
      <div class="row" style="justify-content: space-between">
        <div>
          <div class="muted small">{{ detail.region.sggNm }} · {{ detail.adjustedArea ? '조정대상지역' : '비조정지역' }}</div>
          <h2>{{ detail.region.admNm }}</h2>
        </div>
        <button @click="$emit('toggleWatch')">{{ watched ? '★ 관심 지역' : '☆ 관심 저장' }}</button>
      </div>
      <template v-if="detail.score">
        <div class="total">
          <span class="big">{{ formatNumber(detail.score.total) }}</span>
          <span class="muted"> / {{ detail.score.max }}점</span>
          <span class="badge" style="margin-left: 8px"
            >시·도 {{ detail.score.rankInSido }}위 / {{ detail.score.regionCountInSido }}</span
          >
        </div>
        <div class="small">
          강점: <b>{{ detail.score.strengths.join(', ') || '-' }}</b>
        </div>
        <div v-for="p in detail.score.penalties" :key="p.code" class="small" style="color: var(--danger)">
          감점 −{{ p.points }}: {{ p.label }}
        </div>
      </template>
      <div v-else class="muted">이 동은 실거래 표본이 없어 점수가 없습니다.</div>
    </div>

    <div class="card" v-if="detail.score">
      <h3>4그룹 점수</h3>
      <div class="stack" style="gap: 10px">
        <ScoreBar v-for="g in detail.score.groups" :key="g.group" :label="g.label" :value="g.score" :max="g.max" />
      </div>
      <button class="small" style="margin-top: 12px" @click="showItems = !showItems">
        {{ showItems ? '11개 항목 접기' : '11개 항목 펼치기' }}
      </button>
      <table v-if="showItems" style="margin-top: 8px">
        <thead>
          <tr>
            <th>항목</th>
            <th class="num">원값</th>
            <th class="num">점수</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="i in detail.score.items" :key="i.metric" :title="i.formula">
            <td>
              {{ i.label }}
              <span class="muted small">{{ i.higherIsBetter ? '↑' : '↓' }}</span>
            </td>
            <td class="num">
              {{ i.raw === null ? '-' : formatNumber(i.raw, 2) }}<span class="muted small">{{ i.unit }}</span>
              <div v-if="i.sampleSize !== null" class="muted small">표본 {{ i.sampleSize }}건</div>
            </td>
            <td class="num">
              <span v-if="i.status === 'OK'">{{ formatNumber(i.score) }}</span>
              <span v-else class="badge gray">{{ STATUS_TEXT[i.status] }}</span>
            </td>
          </tr>
        </tbody>
      </table>
      <div class="sample-note">항목 위에 마우스를 올리면 계산식이 보입니다. 같은 시·도 안 백분위(0~100), ↓는 낮을수록 좋음.</div>
    </div>

    <div class="card" v-if="detail.stat">
      <h3>동 통계</h3>
      <div class="grid-2 small">
        <div><span class="muted">중위 매매가</span><br />{{ formatManwon(detail.stat.medianPrice) }}</div>
        <div><span class="muted">공시가 배수</span><br />{{ formatRatio(detail.stat.medianPriceRatio) }}</div>
        <div><span class="muted">12개월 변동</span><br />{{ formatPercent(detail.stat.priceChange12m) }}</div>
        <div><span class="muted">세대 / 1인 가구</span><br />{{ formatNumber(detail.stat.households) }} / {{
          detail.stat.singleRatio === null ? '-' : formatPercent(detail.stat.singleRatio * 100, 0)
        }}</div>
        <div><span class="muted">매물</span><br />{{ detail.stat.listingCount ?? 0 }}건</div>
        <div><span class="muted">정비구역</span><br />{{ detail.stat.zoneCount ?? 0 }}곳</div>
      </div>
    </div>

    <div class="card" v-if="trend && trend.points.length">
      <h3>빌라 ㎡당 매매 중위가 추이</h3>
      <TrendChart :series="[trend]" />
    </div>
  </div>
</template>

<style scoped>
.total {
  margin: 8px 0 4px;
}

.big {
  font-size: 32px;
  font-weight: 700;
}
</style>
