<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue';
import { regionApi, regulationApi } from '@/api';
import type { Profile, RegionSummary, RegulationReport, RuleCard } from '@/api/types';
import { formatManwon } from '@/utils/format';
import { brokerageFee } from '@/utils/invest';
import EmptyState from '@/components/ui/EmptyState.vue';
import Icon from '@/components/ui/Icon.vue';
import KpiCard from '@/components/ui/KpiCard.vue';
import PageHeader from '@/components/ui/PageHeader.vue';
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
  { code: 'CONTRACT', label: '계약 전', icon: 'doc' },
  { code: 'ACQUIRE', label: '취득', icon: 'key' },
  { code: 'LOAN', label: '대출', icon: 'wallet' },
  { code: 'HOLD', label: '보유·임대', icon: 'home' },
  { code: 'SELL', label: '매도', icon: 'coin' },
  { code: 'REDEV', label: '재개발', icon: 'building' },
];
const onlyMine = ref(false);
const openRules = ref<Set<number>>(new Set());

const baseRules = computed(() => searchResults.value ?? report.value?.rules ?? []);
const visibleRules = computed(() =>
  baseRules.value
    .filter((r) => !stageFilter.value || r.stage === stageFilter.value)
    .filter((r) => !onlyMine.value || searchResults.value || r.applicable),
);

function stageStats(code: string) {
  const rs = baseRules.value.filter((r) => r.stage === code);
  const mine = rs.filter((r) => r.applicable);
  return {
    total: rs.length,
    mine: mine.length,
    danger: mine.filter((r) => r.severity === 'DANGER').length,
    warn: mine.filter((r) => r.severity === 'WARN').length,
  };
}

function toggleRule(id: number) {
  const next = new Set(openRules.value);
  if (next.has(id)) next.delete(id);
  else next.add(id);
  openRules.value = next;
}

/** 매수 자금: 대출 / 내 돈 / 취득세·중개보수 */
const funds = computed(() => {
  const sm = report.value?.summary;
  if (!sm) return null;
  const p = sm.assumedPrice;
  const loan = Math.min(sm.maxLoan, p);
  const fee = brokerageFee(p);
  const own = p - loan;
  const total = p + sm.acqTaxAmount + fee;
  return { loan, own, tax: sm.acqTaxAmount, fee, cash: own + sm.acqTaxAmount + fee, total };
});

const applicableCount = computed(() => (report.value?.rules ?? []).filter((r) => r.applicable).length);
const dangerCount = computed(() => (report.value?.rules ?? []).filter((r) => r.applicable && r.severity === 'DANGER').length);
const recheckCount = computed(() => (report.value?.rules ?? []).filter((r) => r.needsRecheck).length);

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
  return s === 'DANGER' ? 'danger' : s === 'WARN' ? 'warn' : 'info';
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
    <PageHeader icon="shield" title="세금·규제" desc="내 상황을 한 번 입력하면 취득세·대출 한도·비과세 조건과 단계별로 지켜야 할 규정을 골라 보여 줍니다.">
      <RouterLink v-if="report" :to="{ path: '/tools', query: { price: report.summary.assumedPrice } }" class="btn primary">
        <Icon name="calc" :size="15" /> 이 가격으로 수익률 계산
      </RouterLink>
    </PageHeader>

    <!-- 충돌 경고가 결론 -->
    <div v-if="report" class="banner" :class="report.conflicts.length ? 'danger' : 'good'">
      <div class="bico"><Icon :name="report.conflicts.length ? 'alert' : 'check'" :size="22" /></div>
      <div class="min0">
        <h2 v-if="report.conflicts.length">내 계획에서 부딪히는 규정 {{ report.conflicts.length }}건</h2>
        <h2 v-else>내 조건에서 부딪히는 계획이 없습니다</h2>
        <div v-if="!report.conflicts.length" class="small muted">조건을 바꾸면 바로 다시 확인해요. 해당 규정 {{ applicableCount }}건 중 위험 {{ dangerCount }}건.</div>
        <div v-for="c in report.conflicts" :key="c.id" class="conflict">
          <b>{{ c.title }}</b>
          <div class="small">{{ c.myCase }}</div>
          <div class="muted small">{{ c.description }}</div>
        </div>
      </div>
    </div>

    <div class="top-grid">
      <div class="card" v-if="profile">
        <div class="section-head">
          <div><h3>내 조건</h3><div class="desc">매물 분석 시뮬레이션과 알림이 같은 값을 씁니다.</div></div>
        </div>
        <div class="fields">
          <label class="field"><span>지금 가진 집</span>
            <select v-model="profile.houseHolding">
              <option v-for="o in profile.houseHoldingOptions" :key="o.value" :value="o.value">{{ o.label }}</option>
            </select>
          </label>
          <label class="field"><span>오피스텔 처분 시점</span>
            <select v-model="profile.officetelDisposal">
              <option v-for="o in profile.officetelDisposalOptions" :key="o.value" :value="o.value">{{ o.label }}</option>
            </select>
          </label>
          <label class="field"><span>매수가</span>
            <select v-model="profile.priceBand">
              <option v-for="o in profile.priceBandOptions" :key="o.value" :value="o.value">{{ o.label }}</option>
            </select>
          </label>
          <label class="field"><span>보유 계획</span>
            <select v-model="profile.holdPlan">
              <option v-for="o in profile.holdPlanOptions" :key="o.value" :value="o.value">{{ o.label }}</option>
            </select>
          </label>
          <label class="field"><span>생애최초</span>
            <select v-model="profile.firstTimeBuyer">
              <option v-for="o in profile.firstTimeBuyerOptions" :key="o.value" :value="o.value">{{ o.label }}</option>
            </select>
          </label>
          <label class="field"><span>연소득 (DSR용)</span>
            <div class="inwrap"><input v-model.number="profile.annualIncome" type="number" placeholder="선택" /><span class="unit">만</span></div>
          </label>
        </div>
        <button class="primary" style="margin-top: 14px; width: 100%" :disabled="saving" @click="saveProfile">
          <Icon name="check" :size="15" /> {{ saving ? '저장 중…' : '조건 저장하고 다시 계산' }}
        </button>
      </div>

      <div class="card" v-if="report">
        <div class="section-head">
          <div><h3>살 때 드는 돈</h3><div class="desc">지역과 가격을 넣으면 규제지역·취득세·대출 한도를 계산해요.</div></div>
        </div>
        <div class="fields">
          <label class="field" style="position: relative">
            <span>살 지역</span>
            <input v-model="areaQuery" @input="findArea" placeholder="기본: 관악구" />
            <ul v-if="areaResults.length" class="dropdown">
              <li v-for="r in areaResults" :key="r.admCd" @click="pickArea(r)">{{ r.fullNm }}</li>
            </ul>
          </label>
          <label class="field">
            <span>매수가</span>
            <div class="inwrap"><input v-model.number="price" type="number" placeholder="조건의 가격대" @change="loadReport" /><span class="unit">만</span></div>
          </label>
        </div>

        <div class="region-line">
          <Icon name="pin" :size="15" />
          <b>{{ report.summary.sggName }}</b>
          <span class="badge" :class="report.summary.regionLabel.includes('조정') || report.summary.regionLabel.includes('투기') ? 'warn' : 'good'">{{ report.summary.regionLabel }}</span>
          <span class="muted small">· 가정 매수가 {{ formatManwon(report.summary.assumedPrice) }}</span>
        </div>

        <div class="kpis">
          <KpiCard label="취득세" :value="`${report.summary.acqTaxRate}%`" icon="doc" tone="violet" :sub="formatManwon(report.summary.acqTaxAmount)" />
          <KpiCard label="대출 LTV" :value="`${report.summary.ltvPercent}%`" icon="key" :sub="`최대 ${formatManwon(report.summary.maxLoan)}`" />
          <KpiCard v-if="funds" label="필요 현금" :value="formatManwon(funds.cash)" icon="wallet" tone="good" sub="자기자본 + 취득세 + 중개보수" />
        </div>

        <div v-if="funds" class="fundbar">
          <div class="bar">
            <span class="seg-loan" :style="{ flex: funds.loan }" :title="`대출 ${formatManwon(funds.loan)}`"></span>
            <span class="seg-own" :style="{ flex: funds.own }" :title="`자기자본 ${formatManwon(funds.own)}`"></span>
            <span class="seg-tax" :style="{ flex: funds.tax + funds.fee }" :title="`취득세·중개보수 ${formatManwon(funds.tax + funds.fee)}`"></span>
          </div>
          <div class="legend">
            <span><i class="seg-loan"></i>대출 {{ formatManwon(funds.loan) }}</span>
            <span><i class="seg-own"></i>자기자본 {{ formatManwon(funds.own) }}</span>
            <span><i class="seg-tax"></i>세금·수수료 {{ formatManwon(funds.tax + funds.fee) }}</span>
          </div>
        </div>

        <div class="notes">
          <div><Icon name="info" :size="14" /><span><b>취득세</b> {{ report.summary.acqTaxReason }}</span></div>
          <div><Icon name="info" :size="14" /><span><b>대출</b> {{ report.summary.loanNote }}</span></div>
          <div><Icon name="check" :size="14" /><span><b>비과세 조건</b> {{ report.summary.exemptionCondition }}</span></div>
        </div>
        <div class="sample-note" style="margin-top: 8px">법률·세무 자문이 아닙니다. 계약 전 세무사·은행에 확인하세요.</div>
      </div>
    </div>

    <!-- 단계 -->
    <div class="card">
      <div class="section-head">
        <div><h3>단계별 규정</h3><div class="desc">계약부터 재개발까지, 내 조건에 해당하는 규정을 단계별로 모았어요.</div></div>
        <form class="search" @submit.prevent="searchRules">
          <Icon name="search" :size="15" class="si" />
          <input v-model="q" placeholder="규정 검색 (예: 전세보증, 오피스텔)" />
          <button v-if="searchResults" type="button" class="small ghost" @click="q = ''; searchResults = null">검색 해제</button>
        </form>
      </div>

      <div class="steps">
        <button class="step all" :class="{ on: !stageFilter }" @click="stageFilter = ''">
          <span class="sico"><Icon name="layers" :size="16" /></span>
          <span class="sl">전체</span>
          <span class="sc">{{ baseRules.length }}건</span>
        </button>
        <button v-for="(s, i) in STAGES" :key="s.code" class="step" :class="{ on: stageFilter === s.code }" @click="stageFilter = stageFilter === s.code ? '' : s.code">
          <span class="sico"><Icon :name="s.icon" :size="16" /></span>
          <span class="sl"><span class="sn">{{ i + 1 }}</span>{{ s.label }}</span>
          <span class="sc">
            내 해당 {{ stageStats(s.code).mine }}
            <i v-if="stageStats(s.code).danger" class="d danger" :title="`위험 ${stageStats(s.code).danger}`"></i>
            <i v-else-if="stageStats(s.code).warn" class="d warn" :title="`주의 ${stageStats(s.code).warn}`"></i>
          </span>
        </button>
      </div>

      <div class="row between wrap filters">
        <label class="small row"><input v-model="onlyMine" type="checkbox" :disabled="!!searchResults" /> 내 조건에 해당하는 것만</label>
        <span class="muted small">{{ visibleRules.length }}건 <template v-if="recheckCount"> · 재확인 필요 {{ recheckCount }}건</template></span>
      </div>

      <div class="rules">
        <article
          v-for="r in visibleRules"
          :key="r.id"
          class="rule"
          :class="[severityClass(r.severity), { dim: !searchResults && !r.applicable, open: openRules.has(r.id) }]"
        >
          <button class="rhead" @click="toggleRule(r.id)">
            <span class="badge gray">{{ r.stageLabel }}</span>
            <span v-if="r.severity !== 'INFO'" class="badge" :class="severityClass(r.severity)">{{ r.severity === 'DANGER' ? '위험' : '주의' }}</span>
            <span v-if="r.applicable && !searchResults" class="badge">내 해당</span>
            <b class="rtitle">{{ r.title }}</b>
            <span v-if="r.needsRecheck" class="badge warn" title="마지막 확인일이 6개월을 넘었습니다">재확인 필요</span>
            <Icon name="arrowRight" :size="15" class="chev" />
          </button>
          <div v-if="r.myCase" class="mycase small"><Icon name="pin" :size="13" /> 내 경우: {{ r.myCase }}</div>
          <div v-if="openRules.has(r.id) || r.myCase" class="small desc">{{ r.description }}</div>
          <div v-if="openRules.has(r.id)" class="meta small">
            <span v-if="r.legalBasis"><Icon name="doc" :size="12" /> {{ r.legalBasis }}</span>
            <a v-if="r.sourceUrl" :href="r.sourceUrl" target="_blank" rel="noopener"><Icon name="external" :size="12" /> 출처</a>
            <span><Icon name="clock" :size="12" /> 마지막 확인 {{ r.lastVerified }}</span>
            <span v-for="t in r.tags" :key="t" class="tag">#{{ t }}</span>
            <button v-if="r.needsRecheck" class="small" @click="verify(r)">확인 완료</button>
          </div>
        </article>
        <EmptyState v-if="!visibleRules.length" icon="search" title="해당하는 규정이 없어요" desc="단계나 검색어를 바꿔 보세요." compact />
      </div>
    </div>

    <div class="card" v-if="report && report.recentlyChanged.length">
      <div class="section-head"><div><h3>최근 바뀐 규정</h3><div class="desc">시행일 기준</div></div></div>
      <ol class="timeline">
        <li v-for="r in report.recentlyChanged" :key="r.id">
          <span class="when tnum">{{ r.effectiveFrom }}</span>
          <span class="tdot"></span>
          <span><b>{{ r.title }}</b> <span class="badge gray">{{ r.stageLabel }}</span></span>
        </li>
      </ol>
    </div>
  </div>
</template>

<style scoped>
.banner {
  display: flex;
  gap: 14px;
  align-items: flex-start;
  border-radius: var(--radius);
  padding: 16px 18px;
  border: 1px solid;
}

.banner.good {
  background: linear-gradient(135deg, var(--good-soft), var(--surface));
  border-color: color-mix(in srgb, var(--good) 30%, transparent);
}

.banner.danger {
  background: linear-gradient(135deg, var(--danger-soft), var(--surface));
  border-color: color-mix(in srgb, var(--danger) 30%, transparent);
}

.banner h2 {
  margin: 0 0 2px;
}

.bico {
  width: 42px;
  height: 42px;
  border-radius: 12px;
  display: grid;
  place-items: center;
  color: #fff;
  flex: none;
}

.banner.good .bico {
  background: var(--good);
}

.banner.danger .bico {
  background: var(--danger);
}

.conflict {
  background: color-mix(in srgb, var(--surface) 70%, transparent);
  border-radius: 10px;
  padding: 8px 12px;
  margin-top: 8px;
}

.min0 {
  min-width: 0;
  flex: 1;
}

.top-grid {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(0, 1.2fr);
  gap: 16px;
  align-items: start;
}

.region-line {
  display: flex;
  align-items: center;
  gap: 6px;
  margin: 14px 0 10px;
  flex-wrap: wrap;
}

.kpis {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 10px;
}

.fundbar {
  margin-top: 14px;
}

.bar {
  display: flex;
  height: 14px;
  border-radius: 999px;
  overflow: hidden;
  gap: 2px;
}

.seg-loan {
  background: #9db3f5;
}

.seg-own {
  background: var(--accent);
}

.seg-tax {
  background: var(--violet);
}

.legend {
  display: flex;
  gap: 14px;
  flex-wrap: wrap;
  margin-top: 6px;
  font-size: 12px;
  color: var(--text-2);
}

.legend i {
  display: inline-block;
  width: 9px;
  height: 9px;
  border-radius: 3px;
  margin-right: 5px;
}

.notes {
  margin-top: 14px;
  display: flex;
  flex-direction: column;
  gap: 6px;
  font-size: 12px;
  background: var(--surface-2);
  border-radius: 12px;
  padding: 10px 12px;
}

.notes > div {
  display: flex;
  gap: 8px;
  align-items: flex-start;
  color: var(--text-2);
}

.notes .icon {
  margin-top: 2px;
  color: var(--muted);
}

.notes b {
  margin-right: 4px;
}

.search {
  position: relative;
  display: flex;
  gap: 6px;
  align-items: center;
}

.search input {
  width: 260px;
  padding-left: 32px;
}

.si {
  position: absolute;
  left: 10px;
  top: 50%;
  transform: translateY(-50%);
  color: var(--faint);
}

.steps {
  display: flex;
  gap: 8px;
  overflow-x: auto;
  padding-bottom: 2px;
}

.steps .step {
  flex: 1 0 118px;
}

.step {
  flex-direction: column;
  align-items: flex-start;
  gap: 4px;
  padding: 10px 12px;
  border-radius: 12px;
  text-align: left;
  white-space: normal;
  border-color: var(--border);
  position: relative;
}

.step:not(.all)::after {
  content: '';
  position: absolute;
  right: -7px;
  top: 50%;
  width: 6px;
  height: 2px;
  background: var(--border-strong);
}

.step:last-child::after {
  display: none;
}

.step.on {
  border-color: var(--accent);
  background: var(--accent-soft);
  color: var(--accent);
}

.sico {
  width: 28px;
  height: 28px;
  border-radius: 9px;
  background: var(--surface-2);
  color: var(--muted);
  display: grid;
  place-items: center;
}

.step.on .sico {
  background: var(--accent);
  color: #fff;
}

.sl {
  font-weight: 700;
  font-size: 13px;
  display: flex;
  gap: 5px;
  align-items: center;
}

.sn {
  font-size: 10px;
  color: var(--faint);
}

.sc {
  font-size: 11px;
  font-weight: 500;
  color: var(--muted);
  display: flex;
  align-items: center;
  gap: 5px;
}

.d {
  width: 7px;
  height: 7px;
  border-radius: 50%;
}

.d.danger {
  background: var(--danger);
}

.d.warn {
  background: var(--warn);
}

.filters {
  margin: 14px 0 8px;
}

.rules {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.rule {
  border: 1px solid var(--border);
  border-left: 4px solid var(--border-strong);
  border-radius: 12px;
  padding: 10px 14px;
  display: flex;
  flex-direction: column;
  gap: 6px;
  background: var(--surface);
}

.rule.warn {
  border-left-color: var(--warn);
}

.rule.danger {
  border-left-color: var(--danger);
}

.rule.info {
  border-left-color: #9db3f5;
}

.rule.dim {
  opacity: 0.55;
}

.rhead {
  all: unset;
  display: flex;
  align-items: center;
  gap: 6px;
  cursor: pointer;
  flex-wrap: wrap;
}

.rtitle {
  flex: 1;
  min-width: 160px;
  font-size: 14px;
}

.chev {
  color: var(--faint);
  transition: transform 0.15s;
}

.rule.open .chev {
  transform: rotate(90deg);
}

.mycase {
  background: var(--accent-soft);
  color: var(--accent);
  padding: 6px 10px;
  border-radius: 8px;
  display: flex;
  gap: 6px;
  align-items: flex-start;
  font-weight: 600;
}

.desc {
  color: var(--text-2);
}

.meta {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  align-items: center;
  color: var(--muted);
  padding-top: 6px;
  border-top: 1px dashed var(--border);
}

.meta span,
.meta a {
  display: inline-flex;
  align-items: center;
  gap: 4px;
}

.tag {
  color: var(--accent);
}

.timeline {
  list-style: none;
  margin: 0;
  padding: 0;
}

.timeline li {
  display: grid;
  grid-template-columns: 96px 14px 1fr;
  gap: 10px;
  align-items: center;
  padding: 8px 0;
  position: relative;
}

.when {
  font-size: 12px;
  color: var(--muted);
  font-weight: 600;
}

.tdot {
  width: 10px;
  height: 10px;
  border-radius: 50%;
  background: var(--accent);
  box-shadow: 0 0 0 3px var(--accent-soft);
}

@container (max-width: 1000px) {
  .top-grid {
    grid-template-columns: minmax(0, 1fr);
  }
}

@container (max-width: 620px) {
  .kpis {
    grid-template-columns: minmax(0, 1fr);
  }

  .search input {
    width: 100%;
  }

  .search {
    flex: 1;
  }
}
</style>
