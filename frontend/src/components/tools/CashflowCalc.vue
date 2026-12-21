<script setup lang="ts">
import type { ChartConfiguration } from 'chart.js';
import { computed, onMounted, reactive, ref, watch } from 'vue';
import { useRoute } from 'vue-router';
import { regionApi, regulationApi } from '@/api';
import type { RegionSummary, RegulationReport } from '@/api/types';
import ChartCanvas from '@/components/ui/ChartCanvas.vue';
import Icon from '@/components/ui/Icon.vue';
import KpiCard from '@/components/ui/KpiCard.vue';
import { useScreenStore } from '@/stores/screen';
import { cashflow, type Repayment } from '@/utils/invest';
import { formatManwon, formatPercent } from '@/utils/format';

const route = useRoute();
const num = (v: unknown, d: number) =>
  typeof v === 'string' && v && !Number.isNaN(Number(v)) ? Number(v) : d;

const f = reactive({
  mode: (route.query.gap === '1' ? 'GAP' : 'RENT') as 'RENT' | 'GAP',
  price: num(route.query.price, 30000),
  ltv: 60,
  rate: 4.2,
  repayment: 'INTEREST_ONLY' as Repayment,
  loanYears: 30,
  deposit: num(route.query.deposit, 2000),
  rent: num(route.query.rent, 90),
  jeonse: num(route.query.jeonse, 24000),
  vacancy: 5,
  upkeep: 60,
  holdingTax: 30,
  holdYears: 5,
  appreciation: 2,
  otherCost: 0.3,
});

const sgg = ref<RegionSummary | null>(null);
const areaQuery = ref('');
const areaResults = ref<RegionSummary[]>([]);
const report = ref<RegulationReport | null>(null);
const ltvTouched = ref(false);

async function findArea() {
  areaResults.value = areaQuery.value.trim() ? await regionApi.search(areaQuery.value.trim()) : [];
}

function pickArea(r: RegionSummary) {
  sgg.value = r;
  areaQuery.value = r.sggNm;
  areaResults.value = [];
}

let timer: number | undefined;
async function loadReport() {
  try {
    report.value = await regulationApi.report(sgg.value?.sggCd, f.price);
    if (!ltvTouched.value) f.ltv = report.value.summary.ltvPercent;
  } catch {
    report.value = null;
  }
}
watch(
  () => [f.price, sgg.value?.sggCd],
  () => {
    window.clearTimeout(timer);
    timer = window.setTimeout(loadReport, 400);
  },
);
onMounted(loadReport);

const acqRate = computed(() => report.value?.summary.acqTaxRate ?? 1.1);
const maxLoan = computed(() => report.value?.summary.maxLoan ?? null);
const loan = computed(() => {
  if (f.mode === 'GAP') return 0;
  const byLtv = (f.price * f.ltv) / 100;
  return maxLoan.value !== null && !ltvTouched.value ? Math.min(byLtv, maxLoan.value) : byLtv;
});

const result = computed(() =>
  cashflow({
    price: f.price,
    acqTaxRate: acqRate.value,
    otherCostRate: f.otherCost,
    loan: loan.value,
    ratePercent: f.rate,
    repayment: f.repayment,
    loanMonths: f.loanYears * 12,
    deposit: f.mode === 'GAP' ? f.jeonse : f.deposit,
    monthlyRent: f.mode === 'GAP' ? 0 : f.rent,
    vacancyPercent: f.mode === 'GAP' ? 0 : f.vacancy,
    annualUpkeep: f.mode === 'GAP' ? 0 : f.upkeep,
    annualHoldingTax: f.holdingTax,
    holdYears: Math.max(1, Math.min(30, f.holdYears)),
    appreciationPercent: f.appreciation,
  }),
);

const tone = computed(() =>
  result.value.annualizedPercent >= 6 ? 'good' : result.value.annualizedPercent >= 3 ? 'warn' : 'danger',
);

const fundChart = computed<ChartConfiguration>(() => {
  const r = result.value;
  const dep = f.mode === 'GAP' ? f.jeonse : f.deposit;
  const parts = [
    { label: '내 현금', v: r.cashNeeded, c: '#2f5bea' },
    { label: '대출', v: loan.value, c: '#9db3f5' },
    { label: f.mode === 'GAP' ? '전세 보증금' : '월세 보증금', v: dep, c: '#8b5cf6' },
  ].filter((p) => p.v > 0);
  return {
    type: 'doughnut',
    data: {
      labels: parts.map((p) => p.label),
      datasets: [
        { data: parts.map((p) => Math.round(p.v)), backgroundColor: parts.map((p) => p.c), borderWidth: 0 },
      ],
    },
    options: {
      cutout: '68%',
      plugins: {
        legend: { position: 'bottom' },
        tooltip: { callbacks: { label: (c) => `${c.label}: ${formatManwon(c.raw as number)}` } },
      },
    },
  };
});

const yearChart = computed<ChartConfiguration>(() => {
  const ys = result.value.years;
  return {
    type: 'bar',
    data: {
      labels: ys.map((y) => `${y.year}년`),
      datasets: [
        {
          type: 'bar',
          label: '연 현금흐름',
          data: ys.map((y) => Math.round(y.cashflow)),
          backgroundColor: ys.map((y) => (y.cashflow >= 0 ? '#9fd8bb' : '#f3aaa4')),
          borderRadius: 6,
        },
        {
          type: 'line',
          label: '누적 이익(세전, 시세 반영)',
          data: ys.map((y) => Math.round(y.cumulativeCashflow + y.equityGain)),
          borderColor: '#2f5bea',
          backgroundColor: '#2f5bea',
          tension: 0.3,
          pointRadius: 3,
        },
      ],
    },
    options: {
      plugins: {
        legend: { position: 'bottom' },
        tooltip: { callbacks: { label: (c) => `${c.dataset.label}: ${formatManwon(c.raw as number)}` } },
      },
      scales: { x: { grid: { display: false } }, y: { ticks: { callback: (v) => formatManwon(Number(v)) } } },
    },
  };
});

const screen = useScreenStore();
watch(
  result,
  () =>
    screen.set(
      'tools',
      '투자 계산기 · 수익률',
      {
        tool: 'cashflow',
        input: { ...f, loan: Math.round(loan.value), acqTaxRate: acqRate.value, sgg: sgg.value?.sggNm },
        result: {
          cashNeeded: Math.round(result.value.cashNeeded),
          monthlyCashflow: Math.round(result.value.monthlyCashflow),
          grossYieldPercent: +result.value.grossYieldPercent.toFixed(2),
          annualizedPercent: +result.value.annualizedPercent.toFixed(2),
          totalProfitBeforeTax: Math.round(result.value.totalProfitBeforeTax),
        },
      },
      [
        '이 조건이면 수익률이 괜찮은 편이야?',
        '월세를 얼마로 받아야 손해가 안 나?',
        '갭투자와 대출+월세 중 뭐가 나아?',
      ],
    ),
  { immediate: true },
);
</script>

<template>
  <div class="calc">
    <div class="card inputs">
      <div class="section-head">
        <div>
          <h3>조건</h3>
          <div class="desc">바꾸면 바로 다시 계산해요. 금액은 만 원.</div>
        </div>
      </div>
      <div class="seg full">
        <button :class="{ on: f.mode === 'RENT' }" @click="f.mode = 'RENT'">대출 + 월세</button>
        <button :class="{ on: f.mode === 'GAP' }" @click="f.mode = 'GAP'">전세 끼고(갭)</button>
      </div>

      <div class="group">
        <div class="gtitle"><Icon name="home" :size="15" /> 매수</div>
        <div class="fields">
          <label class="field">
            <span>매수가</span>
            <div class="inwrap">
              <input v-model.number="f.price" type="number" min="0" step="500" /><span class="unit">만</span>
            </div>
            <span class="help">{{ formatManwon(f.price) }}</span>
          </label>
          <label class="field" style="position: relative">
            <span>지역(구)</span>
            <input v-model="areaQuery" @input="findArea" placeholder="기본: 내 조건 지역" />
            <ul v-if="areaResults.length" class="dropdown">
              <li v-for="r in areaResults" :key="r.admCd" @click="pickArea(r)">{{ r.fullNm }}</li>
            </ul>
            <span class="help">취득세·대출 한도를 지역 규제로 계산</span>
          </label>
        </div>
      </div>

      <div v-if="f.mode === 'RENT'" class="group">
        <div class="gtitle"><Icon name="key" :size="15" /> 대출</div>
        <div class="fields">
          <label class="field">
            <span>LTV</span>
            <div class="inwrap">
              <input v-model.number="f.ltv" type="number" min="0" max="90" @input="ltvTouched = true" /><span
                class="unit"
                >%</span
              >
            </div>
            <span class="help"
              >대출 {{ formatManwon(loan)
              }}<template v-if="maxLoan !== null && !ltvTouched">
                · 한도 {{ formatManwon(maxLoan) }}</template
              ></span
            >
          </label>
          <label class="field">
            <span>금리</span>
            <div class="inwrap">
              <input v-model.number="f.rate" type="number" step="0.1" min="0" /><span class="unit">%</span>
            </div>
          </label>
          <label class="field">
            <span>상환 방식</span>
            <select v-model="f.repayment">
              <option value="INTEREST_ONLY">이자만 (만기 일시)</option>
              <option value="EQUAL_PAYMENT">원리금 균등</option>
              <option value="EQUAL_PRINCIPAL">원금 균등</option>
            </select>
          </label>
          <label class="field">
            <span>대출 기간</span>
            <div class="inwrap">
              <input v-model.number="f.loanYears" type="number" min="1" max="50" /><span class="unit"
                >년</span
              >
            </div>
          </label>
        </div>
      </div>

      <div class="group">
        <div class="gtitle"><Icon name="coin" :size="15" /> 임대</div>
        <div v-if="f.mode === 'RENT'" class="fields">
          <label class="field">
            <span>월세 보증금</span>
            <div class="inwrap">
              <input v-model.number="f.deposit" type="number" min="0" step="100" /><span class="unit"
                >만</span
              >
            </div>
          </label>
          <label class="field">
            <span>월세</span>
            <div class="inwrap">
              <input v-model.number="f.rent" type="number" min="0" step="5" /><span class="unit">만</span>
            </div>
          </label>
          <label class="field">
            <span>공실률</span>
            <div class="inwrap">
              <input v-model.number="f.vacancy" type="number" min="0" max="100" /><span class="unit">%</span>
            </div>
          </label>
          <label class="field">
            <span>연 관리·수선비</span>
            <div class="inwrap">
              <input v-model.number="f.upkeep" type="number" min="0" step="10" /><span class="unit">만</span>
            </div>
          </label>
        </div>
        <div v-else class="fields">
          <label class="field">
            <span>전세 보증금</span>
            <div class="inwrap">
              <input v-model.number="f.jeonse" type="number" min="0" step="500" /><span class="unit">만</span>
            </div>
            <span class="help"
              >전세가율 {{ formatPercent((f.jeonse / (f.price || 1)) * 100) }} · 갭
              {{ formatManwon(f.price - f.jeonse) }}</span
            >
          </label>
        </div>
      </div>

      <div class="group">
        <div class="gtitle"><Icon name="trend" :size="15" /> 보유·매도</div>
        <div class="fields">
          <label class="field">
            <span>보유 기간</span>
            <div class="inwrap">
              <input v-model.number="f.holdYears" type="number" min="1" max="30" /><span class="unit"
                >년</span
              >
            </div>
          </label>
          <label class="field">
            <span>연 가격 상승률</span>
            <div class="inwrap">
              <input v-model.number="f.appreciation" type="number" step="0.5" /><span class="unit">%</span>
            </div>
          </label>
          <label class="field">
            <span>연 보유세(추정)</span>
            <div class="inwrap">
              <input v-model.number="f.holdingTax" type="number" min="0" step="5" /><span class="unit"
                >만</span
              >
            </div>
          </label>
          <label class="field">
            <span>법무·등기 등 기타</span>
            <div class="inwrap">
              <input v-model.number="f.otherCost" type="number" min="0" step="0.1" /><span class="unit"
                >%</span
              >
            </div>
          </label>
        </div>
      </div>
    </div>

    <div class="stack out">
      <div class="card hero" :class="tone">
        <div class="hero-l">
          <div class="muted small">{{ f.holdYears }}년 보유 후 연환산 수익률 (세전)</div>
          <div class="big tnum">{{ formatPercent(result.annualizedPercent) }}</div>
          <div class="small">
            내 현금 <b>{{ formatManwon(result.cashNeeded) }}</b>으로 세전
            <b>{{ formatManwon(result.totalProfitBeforeTax) }}</b> (총
            {{ formatPercent(result.totalReturnPercent) }})
          </div>
        </div>
        <div class="hero-r">
          <ChartCanvas :config="fundChart" :height="170" />
        </div>
      </div>

      <div class="kpis">
        <KpiCard
          label="필요 현금"
          :value="formatManwon(result.cashNeeded)"
          icon="wallet"
          :sub="`취득세 ${acqRate}% · 비용 ${formatManwon(result.totalCost)}`"
        />
        <KpiCard
          label="월 현금흐름"
          :value="`${result.monthlyCashflow >= 0 ? '+' : ''}${formatManwon(result.monthlyCashflow)}`"
          icon="coin"
          :tone="result.monthlyCashflow >= 0 ? 'good' : 'danger'"
          :sub="
            f.mode === 'RENT'
              ? `손익분기 월세 ${formatManwon(result.breakEvenRent)}`
              : '갭투자는 월세 수입이 없어요'
          "
        />
        <KpiCard
          v-if="f.mode === 'RENT'"
          label="표면 임대 수익률"
          :value="formatPercent(result.grossYieldPercent)"
          icon="trend"
          tone="violet"
          sub="연 월세 ÷ (매수가 − 보증금)"
        />
        <KpiCard
          v-else
          label="갭(실투자금)"
          :value="formatManwon(f.price - f.jeonse)"
          icon="trend"
          tone="violet"
          :sub="`전세가율 ${formatPercent((f.jeonse / (f.price || 1)) * 100)}`"
        />
        <KpiCard
          label="예상 매도가"
          :value="formatManwon(result.salePrice)"
          icon="home"
          tone="gray"
          :sub="`세전 차익 ${formatManwon(result.gainBeforeTax)}`"
        />
      </div>

      <div class="card">
        <div class="section-head">
          <div>
            <h3>연도별 흐름</h3>
            <div class="desc">
              막대: 그해 현금흐름(월세 − 대출 상환 − 비용), 선: 시세 상승까지 더한 누적 이익
            </div>
          </div>
        </div>
        <ChartCanvas :config="yearChart" :height="260" />
      </div>

      <div class="card note small">
        <Icon name="info" :size="15" />
        <div>
          양도소득세는 보유 주택 수·거주 여부에 따라 크게 달라 빼고 계산했어요. 내 조건의 비과세 여부는
          <RouterLink to="/regulations">세금·규제</RouterLink>에서 확인하세요.
          <template v-if="report">
            지금 적용한 규제: {{ report.summary.sggName ?? '' }} {{ report.summary.regionLabel }},
            {{ report.summary.loanNote }}</template
          >
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped>
.calc {
  display: grid;
  grid-template-columns: minmax(300px, 400px) minmax(0, 1fr);
  gap: 16px;
  align-items: start;
}

.inputs {
  display: flex;
  flex-direction: column;
  gap: 16px;
  position: sticky;
  top: 72px;
}

.seg.full {
  display: flex;
}

.seg.full button {
  flex: 1;
}

.group {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.gtitle {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 13px;
  font-weight: 700;
  color: var(--text-2);
  padding-bottom: 6px;
  border-bottom: 1px solid var(--border);
}

.hero {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 220px;
  gap: 16px;
  align-items: center;
  background: linear-gradient(135deg, var(--accent-soft), var(--surface) 60%);
}

.hero.good {
  background: linear-gradient(135deg, var(--good-soft), var(--surface) 60%);
}

.hero.danger {
  background: linear-gradient(135deg, var(--danger-soft), var(--surface) 60%);
}

.big {
  font-size: 40px;
  font-weight: 800;
  letter-spacing: -0.04em;
  line-height: 1.15;
  margin: 4px 0;
}

.hero.good .big {
  color: var(--good);
}

.hero.warn .big {
  color: var(--warn);
}

.hero.danger .big {
  color: var(--danger);
}

.kpis {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 12px;
}

.note {
  display: flex;
  gap: 8px;
  color: var(--muted);
  background: var(--surface-2);
}

@container (max-width: 1100px) {
  .kpis {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@container (max-width: 820px) {
  .calc {
    grid-template-columns: minmax(0, 1fr);
  }

  .inputs {
    position: static;
  }
}

@container (max-width: 520px) {
  .hero {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
