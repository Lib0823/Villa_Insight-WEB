<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue';
import { regionApi, regulationApi } from '@/api';
import type { Profile, RegionSummary, RegulationReport, RuleCard } from '@/api/types';
import { formatManwon } from '@/utils/format';
import { regulationContext } from '@/utils/screenContext';
import { useScreenStore } from '@/stores/screen';

const profile = ref<Profile | null>(null);
const report = ref<RegulationReport | null>(null);
const sgg = ref<string | undefined>();
const sggLabel = ref('');
const price = ref<number | undefined>();
const areaQuery = ref('');
const areaResults = ref<RegionSummary[]>([]);
const q = ref('');
const searchResults = ref<RuleCard[] | null>(null);
const saving = ref(false);
const stageFilter = ref('');

const STAGES = [
  { code: '', label: '전체' },
  { code: 'CONTRACT', label: '계약 전' },
  { code: 'ACQUIRE', label: '취득' },
  { code: 'LOAN', label: '대출' },
  { code: 'HOLD', label: '보유·임대' },
  { code: 'SELL', label: '매도' },
  { code: 'REDEV', label: '재개발' },
];

const visibleRules = computed(() =>
  (searchResults.value ?? report.value?.rules ?? []).filter((r) => !stageFilter.value || r.stage === stageFilter.value),
);

async function load() {
  profile.value = await regulationApi.profile();
  await loadReport();
}

async function loadReport() {
  report.value = await regulationApi.report(sgg.value, price.value);
}

async function saveProfile() {
  if (!profile.value) return;
  saving.value = true;
  const { houseHolding, officetelDisposal, priceBand, holdPlan, firstTimeBuyer, annualIncome } = profile.value;
  profile.value = await regulationApi.saveProfile({
    houseHolding,
    officetelDisposal,
    priceBand,
    holdPlan,
    firstTimeBuyer,
    annualIncome,
  });
  await loadReport();
  saving.value = false;
}

async function findArea() {
  areaResults.value = areaQuery.value.trim() ? await regionApi.search(areaQuery.value.trim()) : [];
}

async function pickArea(r: RegionSummary) {
  sgg.value = r.sggCd;
  sggLabel.value = r.sggNm;
  areaQuery.value = r.sggNm;
  areaResults.value = [];
  await loadReport();
}

async function searchRules() {
  searchResults.value = q.value.trim() ? await regulationApi.search(q.value.trim()) : null;
}

async function verify(rule: RuleCard) {
  await regulationApi.verify(rule.id);
  await loadReport();
  if (searchResults.value) await searchRules();
}

function severityClass(s: string) {
  return s === 'DANGER' ? 'danger' : s === 'WARN' ? 'warn' : '';
}

onMounted(load);

const screen = useScreenStore();
watch(
  [profile, report],
  () =>
    screen.set('regulations', '세금·규제', regulationContext(profile.value, report.value), [
      '내 조건이면 취득세가 얼마나 나와?',
      '부딪히는 계획이 무슨 뜻이야?',
      '오피스텔을 가지고 있으면 빌라 살 때 뭐가 달라져?',
    ]),
  { immediate: true },
);
</script>

<template>
  <div class="page stack">
    <!-- 충돌 경고가 결론 -->
    <div v-if="report" class="card conclusion" :class="report.conflicts.length ? 'danger' : 'good'">
      <h2 v-if="report.conflicts.length">계획 충돌 {{ report.conflicts.length }}건</h2>
      <h2 v-else>내 조건에서 부딪히는 계획이 없습니다</h2>
      <div v-for="c in report.conflicts" :key="c.id" class="conflict">
        <b>{{ c.title }}</b>
        <div class="small">{{ c.myCase }}</div>
        <div class="muted small">{{ c.description }}</div>
      </div>
    </div>

    <div class="grid-2">
      <div class="card" v-if="profile">
        <h3>내 조건</h3>
        <div class="sample-note">한 번 넣으면 매물 분석 시뮬레이션과 알림이 같은 값을 씁니다.</div>
        <div class="form">
          <label>지금 가진 집
            <select v-model="profile.houseHolding">
              <option v-for="o in profile.houseHoldingOptions" :key="o.value" :value="o.value">{{ o.label }}</option>
            </select>
          </label>
          <label>오피스텔 처분 시점
            <select v-model="profile.officetelDisposal">
              <option v-for="o in profile.officetelDisposalOptions" :key="o.value" :value="o.value">{{ o.label }}</option>
            </select>
          </label>
          <label>매수가
            <select v-model="profile.priceBand">
              <option v-for="o in profile.priceBandOptions" :key="o.value" :value="o.value">{{ o.label }}</option>
            </select>
          </label>
          <label>보유 계획
            <select v-model="profile.holdPlan">
              <option v-for="o in profile.holdPlanOptions" :key="o.value" :value="o.value">{{ o.label }}</option>
            </select>
          </label>
          <label>생애최초
            <select v-model="profile.firstTimeBuyer">
              <option v-for="o in profile.firstTimeBuyerOptions" :key="o.value" :value="o.value">{{ o.label }}</option>
            </select>
          </label>
          <label>연소득(만 원, DSR용)
            <input v-model.number="profile.annualIncome" type="number" placeholder="선택" />
          </label>
        </div>
        <button class="primary" style="margin-top: 10px" :disabled="saving" @click="saveProfile">저장</button>
      </div>

      <div class="card" v-if="report">
        <h3>요약</h3>
        <div class="row" style="position: relative; margin-bottom: 8px">
          <input v-model="areaQuery" @input="findArea" placeholder="살 지역 (기본: 관악구)" style="flex: 1" />
          <input v-model.number="price" type="number" placeholder="매수가(만)" style="width: 120px" @change="loadReport" />
          <ul v-if="areaResults.length" class="results card">
            <li v-for="r in areaResults" :key="r.admCd" @click="pickArea(r)">{{ r.fullNm }}</li>
          </ul>
        </div>
        <table class="small">
          <tbody>
            <tr><td class="muted">지역</td><td>{{ report.summary.sggName }} · <b>{{ report.summary.regionLabel }}</b></td></tr>
            <tr><td class="muted">가정 매수가</td><td>{{ formatManwon(report.summary.assumedPrice) }}</td></tr>
            <tr><td class="muted">취득세</td><td><b>{{ report.summary.acqTaxRate }}%</b> ({{ formatManwon(report.summary.acqTaxAmount) }})<div class="muted">{{ report.summary.acqTaxReason }}</div></td></tr>
            <tr><td class="muted">대출</td><td><b>LTV {{ report.summary.ltvPercent }}%</b>, 최대 {{ formatManwon(report.summary.maxLoan) }}<div class="muted">{{ report.summary.loanNote }}</div></td></tr>
            <tr><td class="muted">비과세 조건</td><td>{{ report.summary.exemptionCondition }}</td></tr>
          </tbody>
        </table>
        <div class="sample-note">법률·세무 자문이 아닙니다. 계약 전 세무사·은행에 확인하세요.</div>
      </div>
    </div>

    <div class="card">
      <div class="row" style="justify-content: space-between; flex-wrap: wrap">
        <h3>단계별 규정</h3>
        <form class="row" @submit.prevent="searchRules">
          <input v-model="q" placeholder="규정 검색 (예: 전세보증, 오피스텔)" style="width: 240px" />
          <button type="submit">검색</button>
          <button v-if="searchResults" type="button" @click="q = ''; searchResults = null">내 조건 보기</button>
        </form>
      </div>
      <div class="row" style="flex-wrap: wrap; margin: 8px 0">
        <button v-for="s in STAGES" :key="s.code" class="small" :class="{ primary: stageFilter === s.code }" @click="stageFilter = s.code">
          {{ s.label }}
        </button>
      </div>
      <div class="rules">
        <div v-for="r in visibleRules" :key="r.id" class="rule" :class="{ dim: !searchResults && !r.applicable }">
          <div class="row" style="justify-content: space-between">
            <div>
              <span class="badge gray">{{ r.stageLabel }}</span>
              <span class="badge" :class="severityClass(r.severity)" v-if="r.severity !== 'INFO'">{{ r.severity === 'DANGER' ? '위험' : '주의' }}</span>
              <b style="margin-left: 4px">{{ r.title }}</b>
            </div>
            <span v-if="r.needsRecheck" class="badge warn" title="마지막 확인일이 6개월을 넘었습니다">재확인 필요</span>
          </div>
          <div v-if="r.myCase" class="mycase small">내 경우: {{ r.myCase }}</div>
          <div class="small">{{ r.description }}</div>
          <div class="muted small">
            {{ r.legalBasis }}
            <template v-if="r.sourceUrl"> · <a :href="r.sourceUrl" target="_blank" rel="noopener">출처</a></template>
            · 마지막 확인 {{ r.lastVerified }}
            <button v-if="r.needsRecheck" class="small" style="margin-left: 6px" @click="verify(r)">확인 완료</button>
          </div>
        </div>
      </div>
    </div>

    <div class="card" v-if="report && report.recentlyChanged.length">
      <h3>최근 바뀐 규정</h3>
      <ul>
        <li v-for="r in report.recentlyChanged" :key="r.id" class="small">
          <b>{{ r.effectiveFrom }}</b> {{ r.title }}
        </li>
      </ul>
    </div>
  </div>
</template>

<style scoped>
.conflict {
  background: var(--danger-soft);
  border-radius: 8px;
  padding: 8px 12px;
  margin-top: 8px;
}

.form {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 10px;
  margin-top: 10px;
}

.form label {
  display: flex;
  flex-direction: column;
  gap: 4px;
  font-size: 12px;
  color: var(--muted);
}

.rules {
  display: flex;
  flex-direction: column;
}

.rule {
  padding: 10px 0;
  border-bottom: 1px solid var(--border);
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.rule.dim {
  opacity: 0.5;
}

.mycase {
  background: var(--accent-soft);
  color: var(--accent);
  padding: 4px 8px;
  border-radius: 6px;
}

.results {
  position: absolute;
  top: 38px;
  left: 0;
  right: 0;
  z-index: 50;
  list-style: none;
  margin: 0;
  padding: 4px;
  max-height: 240px;
  overflow: auto;
}

.results li {
  padding: 6px 8px;
  cursor: pointer;
}

.results li:hover {
  background: var(--accent-soft);
}

@container (max-width: 760px) {
  .form {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
