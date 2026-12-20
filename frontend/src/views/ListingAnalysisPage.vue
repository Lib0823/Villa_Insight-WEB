<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue';
import { RouterLink } from 'vue-router';
import { listingApi, watchApi } from '@/api';
import type { AnalysisResult, RiskStatus, SimulationParams } from '@/api/types';
import RiskBadge from '@/components/RiskBadge.vue';
import ScoreBar from '@/components/ScoreBar.vue';
import Icon from '@/components/ui/Icon.vue';
import ScoreRing from '@/components/ui/ScoreRing.vue';
import { useCompareStore } from '@/stores/compare';
import { toggleListingCompare } from '@/utils/compareActions';
import { listingContext } from '@/utils/screenContext';
import { useScreenStore } from '@/stores/screen';
import { formatDate, formatManwon, formatNumber, formatPercent, formatRatio } from '@/utils/format';

const props = defineProps<{ id: string }>();
const compare = useCompareStore();
const listingId = computed(() => Number(props.id));

const data = ref<AnalysisResult | null>(null);
const error = ref('');
const loading = ref(false);
const params = reactive<SimulationParams>({});
const memo = ref('');
const memoSaved = ref(false);
const checked = ref<Set<number>>(new Set());

const verdictClass = computed(() => {
  const d = data.value?.verdict.decision;
  return d === 'BUY_REVIEW' ? 'good' : d === 'CONDITIONAL' ? 'warn' : 'danger';
});

const gaugePosition = computed(() => {
  const r = data.value?.priceGauge.ratio;
  if (r === null || r === undefined) return null;
  return Math.max(0, Math.min(100, ((r - 1) / 1) * 100));
});

async function load() {
  loading.value = true;
  error.value = '';
  try {
    data.value = await listingApi.analysis(listingId.value, params);
    memo.value = data.value.memo ?? '';
  } catch (e) {
    error.value = (e as Error).message;
  } finally {
    loading.value = false;
  }
}

async function setManual(code: string, status: RiskStatus | '') {
  const checks = { ...(data.value?.manualChecks ?? {}) };
  if (status) checks[code] = status;
  else delete checks[code];
  await listingApi.updateChecks(listingId.value, checks);
  await load();
}

async function saveMemo() {
  await listingApi.updateMemo(listingId.value, memo.value);
  memoSaved.value = true;
  setTimeout(() => (memoSaved.value = false), 1500);
}

async function toggleWatch() {
  if (!data.value) return;
  if (data.value.listing.watched) await watchApi.remove('LISTING', String(listingId.value));
  else await watchApi.add('LISTING', String(listingId.value));
  await load();
}

function resetSimulation() {
  Object.keys(params).forEach((k) => delete params[k as keyof SimulationParams]);
  load();
}

function toggleCheck(i: number) {
  checked.value.has(i) ? checked.value.delete(i) : checked.value.add(i);
  checked.value = new Set(checked.value);
}

onMounted(load);
watch(listingId, load);

const screen = useScreenStore();
watch(
  [data, params],
  () => {
    if (!data.value) {
      screen.set('listing', '매물 분석', { listingId: listingId.value });
      return;
    }
    screen.set('listing', '매물 분석', listingContext(data.value, { ...params }), [
      '이 매물 판정이 왜 이렇게 나왔어?',
      '적정 매수가랑 공시가 배수를 쉽게 설명해줘',
      '계약 전에 내가 직접 확인해야 할 위험은 뭐야?',
    ]);
  },
  { immediate: true, deep: true },
);
</script>

<template>
  <div class="page">
    <div class="row" style="justify-content: space-between; flex-wrap: wrap">
      <RouterLink :to="data?.listing.admCd ? `/map?adm=${data.listing.admCd}` : '/map'" class="btn ghost small">← 지도로</RouterLink>
      <RouterLink :to="`/listings/${id}/3d`" class="btn ghost small">3D로 보기 (건물 높이·경사·일조) →</RouterLink>
    </div>
    <div v-if="error" class="card" style="color: var(--danger); margin-top: 12px">{{ error }}</div>
    <div v-if="data" class="stack" style="margin-top: 12px">
      <!-- 결론 -->
      <div class="card conclusion" :class="verdictClass">
        <div class="row" style="justify-content: space-between; align-items: flex-start">
          <div>
            <div class="muted small">{{ data.listing.sourceLabel }} · {{ data.listing.address }}</div>
            <h2>{{ data.listing.title }}</h2>
            <div class="small muted">
              전용 {{ formatNumber(data.listing.exclusiveArea, 1) }}㎡ · {{ data.listing.floor }}층 ·
              {{ data.listing.buildYear ?? '-' }}년 · 가격 <b>{{ formatManwon(data.listing.askingPrice) }}</b>
            </div>
          </div>
          <div class="hero-actions">
            <button class="small" :class="{ soft: data.listing.watched }" @click="toggleWatch">
              <Icon name="star" :size="13" /> {{ data.listing.watched ? '관심 빌라' : '관심 저장' }}
            </button>
            <button class="small" :class="{ soft: compare.hasListing(data.listing.id) }" @click="toggleListingCompare(data.listing.id, data.listing.title)">
              <Icon :name="compare.hasListing(data.listing.id) ? 'check' : 'compare'" :size="13" />
              {{ compare.hasListing(data.listing.id) ? '비교 중' : '비교 담기' }}
            </button>
            <RouterLink
              class="btn small"
              :to="{ path: '/tools', query: { price: data.listing.askingPrice ?? undefined, deposit: data.simulation.rentDeposit, rent: data.simulation.monthlyRent } }"
            >
              <Icon name="calc" :size="13" /> 수익률 계산
            </RouterLink>
            <RouterLink
              v-if="data.buildingMarket?.estimatedPrice || data.listing.askingPrice"
              class="btn small"
              :to="{ path: '/tools', query: { tool: 'jeonse', price: data.buildingMarket?.estimatedPrice ?? data.listing.askingPrice ?? undefined, jeonse: data.buildingMarket?.expectedJeonse ?? undefined, official: data.priceGauge.officialPrice ?? undefined } }"
            >
              <Icon name="shield" :size="13" /> 전세 진단
            </RouterLink>
          </div>
        </div>
        <div class="verdict">
          <span class="badge" :class="verdictClass">{{ data.verdictLabel }}</span>
          {{ data.verdict.headline }}
        </div>
        <div class="score-line">
          <ScoreRing :value="data.villaScore.total" :max="100" :size="52" />
          <div class="small">
            <div>빌라 점수 <b>{{ formatNumber(data.villaScore.total) }}</b> / 100</div>
            <div class="muted">가격·리스크·환금성·입지를 합친 점수</div>
          </div>
        </div>
      </div>

      <div class="grid-2">
        <!-- 가격 -->
        <div class="card">
          <h3>공시가 배수와 적정 매수가</h3>
          <div class="gauge">
            <div class="gauge-track"></div>
            <div v-if="gaugePosition !== null" class="gauge-pin" :style="{ left: `${gaugePosition}%` }">
              {{ formatRatio(data.priceGauge.ratio) }}
            </div>
            <div class="gauge-labels small muted">
              <span>1.0배 공시가</span><span>1.45배 시세</span><span>2.0배 보류</span>
            </div>
          </div>
          <p class="small">{{ data.priceGauge.comment }}</p>
          <table class="small">
            <tbody>
              <tr>
                <td class="muted">공시가</td>
                <td class="num">
                  {{ formatManwon(data.priceGauge.officialPrice) }}
                  <span v-if="data.priceGauge.estimated" class="badge warn">추정</span>
                </td>
              </tr>
              <tr>
                <td class="muted">적정 매수가 (공시가 1.2~1.45배)</td>
                <td class="num">
                  {{ formatManwon(data.priceGauge.fairPriceLow) }} ~ {{ formatManwon(data.priceGauge.fairPriceHigh) }}
                </td>
              </tr>
              <tr>
                <td class="muted">이 매물 ㎡당</td>
                <td class="num">{{ formatNumber(data.priceGauge.askingPpm2) }}만</td>
              </tr>
            </tbody>
          </table>
          <h4 style="margin-top: 12px">같은 동 시세 비교 (㎡당)</h4>
          <table class="small">
            <tbody>
              <tr v-for="c in data.comparisons" :key="c.label">
                <td>{{ c.label }}</td>
                <td class="num">{{ formatNumber(c.ppm2) }}만</td>
                <td class="num muted">{{ formatPercent(c.ratioToThis * 100, 0) }}</td>
              </tr>
            </tbody>
          </table>
        </div>

        <!-- 빌라 점수 -->
        <div class="card">
          <h3>빌라 점수 {{ formatNumber(data.villaScore.total) }} / 100</h3>
          <div class="stack" style="gap: 10px">
            <div v-for="c in data.villaScore.components" :key="c.code">
              <ScoreBar :label="c.label" :value="c.points" :max="c.max" />
              <div class="muted small">{{ c.detail }}</div>
            </div>
          </div>
          <h4 style="margin-top: 12px">팔기 쉬운 정도 {{ formatNumber(data.liquidity.points) }} / 20</h4>
          <table class="small">
            <tbody>
              <tr v-for="p in data.liquidity.parts" :key="p.label">
                <td>{{ p.label }}</td>
                <td class="muted">{{ p.detail }}</td>
                <td class="num">{{ formatNumber(p.points, 1) }} / {{ p.max }}</td>
              </tr>
            </tbody>
          </table>
        </div>
      </div>

      <!-- 리스크 체크 -->
      <div class="card">
        <h3>리스크 체크 10개</h3>
        <table>
          <thead>
            <tr>
              <th>항목</th>
              <th>결과</th>
              <th>내용</th>
              <th>확인 방법</th>
              <th>기록</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="r in data.riskChecks" :key="r.code">
              <td>
                {{ r.label }}
                <div class="muted small">{{ r.mode === 'AUTO' ? '자동' : r.mode === 'SEMI' ? '반자동' : '수동' }}</div>
              </td>
              <td><RiskBadge :status="r.status" /></td>
              <td class="small">
                {{ r.detail }}
                <div class="muted">막히는 것: {{ r.blocks }}</div>
              </td>
              <td class="small muted">{{ r.howToCheck }}</td>
              <td>
                <select
                  v-if="r.mode !== 'AUTO'"
                  :value="data.manualChecks[r.code] ?? ''"
                  @change="setManual(r.code, ($event.target as HTMLSelectElement).value as RiskStatus | '')"
                >
                  <option value="">확인 전</option>
                  <option value="PASS">문제 없음</option>
                  <option value="CAUTION">주의</option>
                  <option value="BLOCK">보류 사유</option>
                </select>
              </td>
            </tr>
          </tbody>
        </table>
      </div>

      <!-- 시뮬레이션 -->
      <div class="card">
        <div class="row" style="justify-content: space-between">
          <h3>6년 보유 시뮬레이션</h3>
          <RouterLink to="/regulations" class="small">내 조건 바꾸기 →</RouterLink>
        </div>
        <form class="sim-form" @submit.prevent="load">
          <label>매수가(만)<input v-model.number="params.price" type="number" :placeholder="String(data.simulation.price)" /></label>
          <label>LTV(%)<input v-model.number="params.ltv" type="number" :placeholder="String(data.simulation.ltvPercent)" /></label>
          <label>금리(%)<input v-model.number="params.rate" type="number" step="0.1" :placeholder="String(data.simulation.interestRate)" /></label>
          <label>임대 보증금(만)<input v-model.number="params.rentDeposit" type="number" :placeholder="String(data.simulation.rentDeposit)" /></label>
          <label>월세(만)<input v-model.number="params.monthlyRent" type="number" :placeholder="String(data.simulation.monthlyRent)" /></label>
          <label>연 상승률(%)<input v-model.number="params.appreciation" type="number" step="0.1" :placeholder="data.simulation.annualAppreciation.toFixed(1)" /></label>
          <label class="gap-toggle"><input v-model="params.gap" type="checkbox" @change="load" /> 전세 끼고 사기(갭투자)</label>
          <div class="row">
            <button class="primary" type="submit" :disabled="loading">다시 계산</button>
            <button type="button" @click="resetSimulation">기본값</button>
          </div>
        </form>
        <div v-for="w in data.simulation.warnings" :key="w" class="warning small">⚠ {{ w }}</div>
        <div class="grid-2" style="margin-top: 12px">
          <table class="small">
            <tbody>
              <tr><td class="muted">취득세 {{ data.simulation.acqTaxRate }}%</td><td class="num">{{ formatManwon(data.simulation.acqTax) }}</td></tr>
              <tr><td colspan="2" class="muted">{{ data.simulation.acqTaxReason }}</td></tr>
              <tr><td class="muted">중개보수</td><td class="num">{{ formatManwon(data.simulation.brokerage) }}</td></tr>
              <tr><td class="muted">대출 (LTV {{ data.simulation.ltvPercent }}%)</td><td class="num">{{ formatManwon(data.simulation.loan) }}</td></tr>
              <tr><td colspan="2" class="muted">{{ data.simulation.loanNote }}</td></tr>
              <tr><td><b>필요 현금</b></td><td class="num"><b>{{ formatManwon(data.simulation.cashNeeded) }}</b></td></tr>
              <tr v-if="data.simulation.dsrPercent !== null"><td class="muted">스트레스 DSR</td><td class="num">{{ formatPercent(data.simulation.dsrPercent) }}</td></tr>
            </tbody>
          </table>
          <table class="small">
            <tbody>
              <tr><td class="muted">{{ data.simulation.gapMode ? '전세 보증금' : '임대 조건' }}</td><td class="num">{{ formatManwon(data.simulation.rentDeposit) }}<template v-if="!data.simulation.gapMode || data.simulation.monthlyRent"> / 월 {{ data.simulation.monthlyRent }}만</template></td></tr>
              <tr><td class="muted">재산세 (첫해 / 6년)</td><td class="num">{{ formatManwon(data.simulation.annualPropertyTax) }} / {{ formatManwon(data.simulation.totalHoldingTax) }}</td></tr>
              <tr><td><b>임대 기간 연 수익률</b></td><td class="num"><b>{{ formatPercent(data.simulation.rentalYieldPercent) }}</b></td></tr>
              <tr><td class="muted">6년 뒤 매도가 (연 {{ data.simulation.annualAppreciation.toFixed(1) }}%)</td><td class="num">{{ formatManwon(data.simulation.salePrice) }}</td></tr>
              <tr><td class="muted">양도차익</td><td class="num">{{ formatManwon(data.simulation.capitalGain) }}</td></tr>
              <tr><td class="muted">양도세</td><td class="num">{{ formatManwon(data.simulation.capitalGainsTax) }}</td></tr>
              <tr><td colspan="2" class="muted">{{ data.simulation.capitalGainsBasis }}</td></tr>
              <tr><td><b>세후 순이익 (이자·임대료·보유세 반영)</b></td><td class="num"><b>{{ formatManwon(data.simulation.netProfit) }}</b></td></tr>
              <tr><td class="muted">투입 현금 대비 / 연환산</td><td class="num">{{ formatPercent(data.simulation.totalReturnPercent) }} / {{ formatPercent(data.simulation.annualizedReturnPercent) }}</td></tr>
            </tbody>
          </table>
        </div>
        <h4 style="margin-top: 12px">일정</h4>
        <ol class="timeline small">
          <li v-for="s in data.simulation.schedule" :key="s.month + s.label">
            <b>{{ s.month }}개월</b> {{ s.label }} <span class="muted">· {{ s.detail }}</span>
          </li>
        </ol>
        <table class="small">
          <thead><tr><th>연차</th><th>단계</th><th class="num">이자</th><th class="num">임대료</th><th class="num">재산세</th><th class="num">순현금</th></tr></thead>
          <tbody>
            <tr v-for="y in data.simulation.years" :key="y.year" :class="{ red: y.warning }">
              <td>{{ y.year }}년차</td><td>{{ y.phase }}</td>
              <td class="num">{{ formatManwon(y.interest) }}</td>
              <td class="num">{{ formatManwon(y.rentIncome) }}</td>
              <td class="num">{{ formatManwon(y.holdingTax) }}</td>
              <td class="num">{{ formatManwon(y.net) }}</td>
            </tr>
          </tbody>
        </table>
        <div class="sample-note">법률·세무 자문이 아닙니다. 계약 전 세무사·은행에 확인하세요.</div>
      </div>

      <div class="card" v-if="data.buildingMarket">
        <h3>같은 건물 시세와 전세가율</h3>
        <div class="bm-grid">
          <div>
            <div class="muted small">이 면적 추정 시세</div>
            <div class="bm-val">{{ data.buildingMarket.estimatedPrice ? formatManwon(data.buildingMarket.estimatedPrice) : '-' }}</div>
            <div class="muted small">매매 {{ data.buildingMarket.saleCount }}건 · 최근 3년</div>
          </div>
          <div>
            <div class="muted small">호가 / 추정 시세</div>
            <div class="bm-val">{{ data.buildingMarket.askingVsEstimate ? formatNumber(data.buildingMarket.askingVsEstimate, 2) + '배' : '-' }}</div>
            <div class="muted small">마지막 매매 {{ data.buildingMarket.lastSaleDate ?? '-' }}</div>
          </div>
          <div>
            <div class="muted small">예상 전세금</div>
            <div class="bm-val">{{ data.buildingMarket.expectedJeonse ? formatManwon(data.buildingMarket.expectedJeonse) : '-' }}</div>
            <div class="muted small">전세 {{ data.buildingMarket.jeonseCount }}건 · 최근 2년</div>
          </div>
          <div>
            <div class="muted small">전세가율 (건물 / 동)</div>
            <div class="bm-val" :class="{ warn: (data.buildingMarket.jeonseRatio ?? 0) >= 0.8 }">
              {{ data.buildingMarket.jeonseRatio != null ? formatNumber(data.buildingMarket.jeonseRatio * 100, 0) + '%' : '-' }}
            </div>
            <div class="muted small">동 평균 {{ data.buildingMarket.dongJeonseRatio != null ? formatNumber(data.buildingMarket.dongJeonseRatio * 100, 0) + '%' : '-' }}</div>
          </div>
        </div>
        <div class="small" style="margin-top: 8px">{{ data.buildingMarket.comment }}</div>
      </div>

      <div class="grid-2">
        <div class="card" v-if="data.building">
          <h3>건물 정보</h3>
          <table class="small">
            <tbody>
              <tr><td class="muted">건물명</td><td>{{ data.building.name }}</td></tr>
              <tr><td class="muted">주용도</td><td>{{ data.building.mainUse }}</td></tr>
              <tr><td class="muted">사용승인</td><td>{{ formatDate(data.building.approvalDate) }}</td></tr>
              <tr><td class="muted">층수</td><td>지상 {{ data.building.groundFloors }} / 지하 {{ data.building.undergroundFloors }}</td></tr>
              <tr><td class="muted">세대 / 주차 / 승강기</td><td>{{ data.building.households }} / {{ data.building.parkingSpaces }} / {{ data.building.elevators }}</td></tr>
              <tr><td class="muted">대지면적 / 추정 대지지분</td><td>{{ formatNumber(data.building.siteArea, 1) }}㎡ / {{ formatNumber(data.building.estimatedLandShare, 1) }}㎡</td></tr>
            </tbody>
          </table>
        </div>
        <div class="card">
          <h3>같은 건물 거래 이력</h3>
          <div v-if="!data.tradeHistory.length" class="muted small">거래 이력이 없습니다.</div>
          <table v-else class="small">
            <thead><tr><th>계약일</th><th class="num">면적</th><th class="num">층</th><th class="num">가격</th></tr></thead>
            <tbody>
              <tr v-for="(t, i) in data.tradeHistory" :key="i" :class="{ cancelled: t.cancelled }">
                <td>{{ t.dealDate }} <span v-if="t.cancelled" class="badge gray">해제</span></td>
                <td class="num">{{ formatNumber(t.area, 1) }}</td>
                <td class="num">{{ t.floor }}</td>
                <td class="num">{{ formatManwon(t.price) }}</td>
              </tr>
            </tbody>
          </table>
        </div>
        <div class="card">
          <h3>같은 건물 전월세 이력</h3>
          <div v-if="!data.rentHistory.length" class="muted small">전월세 신고 이력이 없습니다.</div>
          <table v-else class="small">
            <thead><tr><th>계약일</th><th class="num">면적</th><th class="num">층</th><th class="num">보증금</th><th class="num">월세</th></tr></thead>
            <tbody>
              <tr v-for="(t, i) in data.rentHistory" :key="i" :class="{ cancelled: t.cancelled }">
                <td>{{ t.dealDate }}</td>
                <td class="num">{{ formatNumber(t.area, 1) }}</td>
                <td class="num">{{ t.floor }}</td>
                <td class="num">{{ formatManwon(t.deposit) }}</td>
                <td class="num">{{ t.monthlyRent ? formatNumber(t.monthlyRent) + '만' : '전세' }}</td>
              </tr>
            </tbody>
          </table>
        </div>
      </div>

      <div class="grid-2">
        <div class="card">
          <h3>임장 체크리스트</h3>
          <ul class="checklist">
            <li v-for="(c, i) in data.fieldChecklist" :key="c" :class="{ done: checked.has(i) }" @click="toggleCheck(i)">
              <input type="checkbox" :checked="checked.has(i)" /> {{ c }}
            </li>
          </ul>
        </div>
        <div class="card">
          <h3>메모</h3>
          <textarea v-model="memo" rows="5" style="width: 100%"></textarea>
          <div class="row" style="margin-top: 6px">
            <button @click="saveMemo">저장</button>
            <span v-if="memoSaved" class="small muted">저장했습니다</span>
          </div>
          <h4 style="margin-top: 12px">외부에서 보기</h4>
          <div class="row" style="flex-wrap: wrap">
            <a v-for="l in data.externalLinks" :key="l.name" :href="l.url" target="_blank" rel="noopener" class="btn small">{{ l.name }} ↗</a>
          </div>
        </div>
      </div>
      <div class="sample-note">샘플 모드의 숫자와 매물은 모두 샘플입니다.</div>
    </div>
    <div v-else-if="loading" class="muted" style="margin-top: 12px">분석 중…</div>
  </div>
</template>

<style scoped>
.hero-actions {
  display: flex;
  gap: 6px;
  flex-wrap: wrap;
  justify-content: flex-end;
}

.score-line {
  display: flex;
  gap: 10px;
  align-items: center;
  margin-top: 8px;
}

.verdict {
  margin: 10px 0 6px;
  font-size: 16px;
  font-weight: 600;
}

.gauge {
  position: relative;
  margin: 28px 0 8px;
}

.gauge-track {
  height: 10px;
  border-radius: 5px;
  background: linear-gradient(90deg, #1a9850 0%, #91cf60 30%, #fee08b 45%, #fc8d59 70%, #d73027 100%);
}

.gauge-pin {
  position: absolute;
  top: -24px;
  transform: translateX(-50%);
  font-size: 12px;
  font-weight: 700;
  background: var(--text);
  color: #fff;
  padding: 1px 6px;
  border-radius: 6px;
}

.gauge-labels {
  display: flex;
  justify-content: space-between;
  margin-top: 4px;
}

.sim-form {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(140px, 1fr));
  gap: 8px;
  align-items: end;
  margin: 8px 0;
}

.sim-form label {
  display: flex;
  flex-direction: column;
  font-size: 12px;
  color: var(--muted);
  gap: 2px;
}

.warning {
  background: var(--danger-soft);
  color: var(--danger);
  padding: 6px 10px;
  border-radius: 8px;
  margin-top: 6px;
}

.timeline {
  padding-left: 18px;
}

tr.red td {
  background: var(--danger-soft);
}

tr.cancelled td {
  color: var(--muted);
  text-decoration: line-through;
}

.checklist {
  list-style: none;
  padding: 0;
  margin: 0;
}

.checklist li {
  padding: 4px 0;
  cursor: pointer;
}

.checklist li.done {
  color: var(--muted);
  text-decoration: line-through;
}
.bm-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 12px;
  margin-top: 8px;
}
.bm-val {
  font-size: 18px;
  font-weight: 700;
  margin: 2px 0;
}
.bm-val.warn {
  color: var(--danger);
}
@media (max-width: 640px) {
  .bm-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
.sim-form .gap-toggle {
  flex-direction: row;
  align-items: center;
  gap: 6px;
  white-space: nowrap;
}
</style>
