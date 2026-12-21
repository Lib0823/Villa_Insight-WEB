<script setup lang="ts">
import type { ChartConfiguration } from 'chart.js';
import { computed, reactive, watch } from 'vue';
import { useThemeStore } from '@/stores/theme';
import { chartInk } from '@/utils/chartTheme';
import ChartCanvas from '@/components/ui/ChartCanvas.vue';
import Icon from '@/components/ui/Icon.vue';
import KpiCard from '@/components/ui/KpiCard.vue';
import { useScreenStore } from '@/stores/screen';
import { loanSchedule, type Repayment } from '@/utils/invest';
import { formatManwon, formatPercent } from '@/utils/format';

const f = reactive({
  principal: 18000,
  rate: 4.2,
  years: 30,
  kind: 'EQUAL_PAYMENT' as Repayment,
  income: 6000,
});

const KINDS: { value: Repayment; label: string; desc: string }[] = [
  { value: 'EQUAL_PAYMENT', label: '원리금 균등', desc: '매달 같은 금액' },
  { value: 'EQUAL_PRINCIPAL', label: '원금 균등', desc: '처음에 많고 점점 줄어듦' },
  { value: 'INTEREST_ONLY', label: '만기 일시', desc: '이자만 내다 마지막에 원금' },
];

const s = computed(() => loanSchedule(f.principal, f.rate, Math.max(1, f.years) * 12, f.kind));
const firstYear = computed(() =>
  s.value.rows[0] ? s.value.rows[0].interestPaid + s.value.rows[0].principalPaid : 0,
);
const dsr = computed(() => (f.income > 0 ? (firstYear.value / f.income) * 100 : null));

const all = computed(() =>
  KINDS.map((k) => ({ ...k, ...loanSchedule(f.principal, f.rate, Math.max(1, f.years) * 12, k.value) })),
);

const theme = useThemeStore();
const chart = computed<ChartConfiguration>(() => ({
  type: 'bar',
  data: {
    labels: s.value.rows.map((r) => `${r.year}`),
    datasets: [
      {
        type: 'bar',
        label: '원금 상환',
        data: s.value.rows.map((r) => Math.round(r.principalPaid)),
        backgroundColor: '#2f5bea',
        stack: 'p',
        borderRadius: 3,
      },
      {
        type: 'bar',
        label: '이자',
        data: s.value.rows.map((r) => Math.round(r.interestPaid)),
        backgroundColor: '#f0a33a',
        stack: 'p',
        borderRadius: 3,
      },
      {
        type: 'line',
        label: '남은 원금',
        data: s.value.rows.map((r) => Math.round(r.balance)),
        borderColor: chartInk(theme.isDark).strong,
        backgroundColor: chartInk(theme.isDark).strong,
        pointRadius: 0,
        tension: 0.2,
        yAxisID: 'y2',
      },
    ],
  },
  options: {
    interaction: { mode: 'index', intersect: false },
    plugins: {
      legend: { position: 'bottom' },
      tooltip: {
        callbacks: {
          title: (c) => `${c[0].label}년 차`,
          label: (c) => `${c.dataset.label}: ${formatManwon(c.raw as number)}`,
        },
      },
    },
    scales: {
      x: { stacked: true, grid: { display: false }, ticks: { maxTicksLimit: 12 } },
      y: {
        stacked: true,
        title: { display: true, text: '연 상환액' },
        ticks: { callback: (v) => formatManwon(Number(v)) },
      },
      y2: {
        position: 'right',
        grid: { display: false },
        title: { display: true, text: '남은 원금' },
        ticks: { callback: (v) => formatManwon(Number(v)) },
      },
    },
  },
}));

const screen = useScreenStore();
watch(
  s,
  () =>
    screen.set(
      'tools',
      '투자 계산기 · 대출 상환',
      {
        tool: 'loan',
        input: { ...f },
        result: {
          firstMonth: Math.round(s.value.firstMonth),
          totalInterest: Math.round(s.value.totalInterest),
          dsr: dsr.value,
        },
      },
      ['어떤 상환 방식이 나한테 유리해?', 'DSR 40%를 넘으면 어떻게 돼?', '금리가 1%p 오르면 얼마나 더 내?'],
    ),
  { immediate: true },
);
</script>

<template>
  <div class="grid">
    <div class="card">
      <div class="section-head">
        <div>
          <h3>조건</h3>
          <div class="desc">금액은 만 원</div>
        </div>
      </div>
      <div class="fields one">
        <label class="field">
          <span>대출 원금</span>
          <div class="inwrap">
            <input v-model.number="f.principal" type="number" min="0" step="500" /><span class="unit"
              >만</span
            >
          </div>
          <span class="help">{{ formatManwon(f.principal) }}</span>
        </label>
        <div class="fields">
          <label class="field">
            <span>금리</span>
            <div class="inwrap">
              <input v-model.number="f.rate" type="number" min="0" step="0.1" /><span class="unit">%</span>
            </div>
          </label>
          <label class="field">
            <span>기간</span>
            <div class="inwrap">
              <input v-model.number="f.years" type="number" min="1" max="50" /><span class="unit">년</span>
            </div>
          </label>
        </div>
        <div class="field">
          <span>상환 방식</span>
          <div class="kinds">
            <button
              v-for="k in KINDS"
              :key="k.value"
              :class="{ on: f.kind === k.value }"
              @click="f.kind = k.value"
            >
              <b>{{ k.label }}</b><span>{{ k.desc }}</span>
            </button>
          </div>
        </div>
        <label class="field">
          <span>연소득 (DSR 계산용)</span>
          <div class="inwrap">
            <input v-model.number="f.income" type="number" min="0" step="100" /><span class="unit">만</span>
          </div>
        </label>
      </div>
    </div>

    <div class="stack">
      <div class="kpis">
        <KpiCard label="첫 달 상환액" :value="formatManwon(s.firstMonth)" icon="coin" />
        <KpiCard
          label="총 이자"
          :value="formatManwon(s.totalInterest)"
          icon="trend"
          tone="warn"
          :sub="`원금의 ${formatPercent((s.totalInterest / (f.principal || 1)) * 100, 0)}`"
        />
        <KpiCard
          label="DSR (이 대출만)"
          :value="dsr === null ? '-' : formatPercent(dsr)"
          icon="scale"
          :tone="dsr === null ? 'gray' : dsr > 40 ? 'danger' : dsr > 30 ? 'warn' : 'good'"
          sub="연 원리금 ÷ 연소득 · 은행권 한도 40%"
        />
      </div>
      <div class="card">
        <div class="section-head">
          <div>
            <h3>연도별 상환</h3>
            <div class="desc">막대: 그해 낸 원금·이자, 선: 남은 원금</div>
          </div>
        </div>
        <ChartCanvas :config="chart" :height="280" />
      </div>
      <div class="card">
        <div class="section-head">
          <div>
            <h3>상환 방식 비교</h3>
            <div class="desc">같은 원금·금리·기간일 때</div>
          </div>
        </div>
        <table>
          <thead>
            <tr>
              <th>방식</th>
              <th class="num">첫 달</th>
              <th class="num">총 이자</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="k in all" :key="k.value" :class="{ cur: k.value === f.kind }">
              <td>
                <b>{{ k.label }}</b> <span class="muted small">{{ k.desc }}</span>
              </td>
              <td class="num">{{ formatManwon(k.firstMonth) }}</td>
              <td class="num">{{ formatManwon(k.totalInterest) }}</td>
            </tr>
          </tbody>
        </table>
        <div class="muted small" style="margin-top: 8px; display: flex; gap: 6px">
          <Icon name="info" :size="14" /> 스트레스 DSR, 다른 대출은 반영하지 않은 단순 계산이에요.
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped>
.grid {
  display: grid;
  grid-template-columns: minmax(300px, 380px) minmax(0, 1fr);
  gap: 16px;
  align-items: start;
}

.fields.one {
  grid-template-columns: minmax(0, 1fr);
}

.kinds {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 6px;
}

.kinds button {
  flex-direction: column;
  align-items: flex-start;
  white-space: normal;
  text-align: left;
  padding: 8px 10px;
  gap: 2px;
}

.kinds button span {
  font-size: 11px;
  font-weight: 500;
  color: var(--muted);
}

.kinds button.on {
  border-color: var(--accent);
  background: var(--accent-soft);
  color: var(--accent);
}

.kpis {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 12px;
}

tr.cur td {
  background: var(--accent-soft);
}

@container (max-width: 820px) {
  .grid {
    grid-template-columns: minmax(0, 1fr);
  }
}

@container (max-width: 560px) {
  .kpis {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
