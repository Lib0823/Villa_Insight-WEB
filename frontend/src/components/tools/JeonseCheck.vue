<script setup lang="ts">
import { computed, reactive, watch } from 'vue';
import { useRoute } from 'vue-router';
import Icon from '@/components/ui/Icon.vue';
import KpiCard from '@/components/ui/KpiCard.vue';
import { useScreenStore } from '@/stores/screen';
import { jeonseCheck } from '@/utils/invest';
import { formatManwon, formatPercent } from '@/utils/format';

const route = useRoute();
const num = (v: unknown, d: number) =>
  typeof v === 'string' && v && !Number.isNaN(Number(v)) ? Number(v) : d;

const f = reactive({
  price: num(route.query.price, 30000),
  deposit: num(route.query.jeonse, 22000),
  senior: 0,
  official: num(route.query.official, 0),
});

const r = computed(() => jeonseCheck(f.price, f.deposit, f.senior, f.official > 0 ? f.official : null));

const LEVEL = {
  SAFE: {
    label: '안전한 편',
    tone: 'good',
    text: '보증금과 빚을 합쳐도 시세의 70%가 안 됩니다. 경매로 넘어가도 보증금을 돌려받을 여지가 큽니다.',
  },
  CAUTION: {
    label: '주의',
    tone: 'warn',
    text: '시세의 70~80%입니다. 시세가 조금만 내려도 보증금이 위험해질 수 있어 보증보험 가입을 권합니다.',
  },
  DANGER: {
    label: '위험',
    tone: 'danger',
    text: '보증금과 빚이 시세의 80%를 넘습니다. 깡통전세 위험이 커서 계약을 다시 생각하거나 보증금을 낮추세요.',
  },
} as const;

/** 0~100% 눈금 위 현재 위치 */
const pos = computed(() => Math.min(100, Math.max(0, r.value.debtRatio * 100)));

const screen = useScreenStore();
watch(
  r,
  () =>
    screen.set(
      'tools',
      '투자 계산기 · 전세 안전 진단',
      { tool: 'jeonse', input: { ...f }, result: { ...r.value, level: LEVEL[r.value.level].label } },
      [
        '이 전세 조건이 위험한 이유는?',
        'HUG 보증보험 가입 조건을 알려줘',
        '갭투자할 때 역전세는 어떻게 대비해?',
      ],
    ),
  { immediate: true },
);
</script>

<template>
  <div class="grid">
    <div class="card inputs">
      <div class="section-head">
        <div>
          <h3>조건</h3>
          <div class="desc">세입자 입장의 안전 진단이자, 집주인(갭투자) 입장의 역전세 점검이에요.</div>
        </div>
      </div>
      <div class="fields one">
        <label class="field">
          <span>매매 시세</span>
          <div class="inwrap">
            <input v-model.number="f.price" type="number" min="0" step="500" /><span class="unit">만</span>
          </div>
          <span class="help">{{ formatManwon(f.price) }} · 매물 분석의 추정 시세를 쓰면 정확해요</span>
        </label>
        <label class="field">
          <span>전세 보증금</span>
          <div class="inwrap">
            <input v-model.number="f.deposit" type="number" min="0" step="500" /><span class="unit">만</span>
          </div>
        </label>
        <label class="field">
          <span>선순위 채권 (근저당 채권최고액 등)</span>
          <div class="inwrap">
            <input v-model.number="f.senior" type="number" min="0" step="500" /><span class="unit">만</span>
          </div>
          <span class="help">등기부 을구에서 확인</span>
        </label>
        <label class="field">
          <span>공시가격 (선택)</span>
          <div class="inwrap">
            <input v-model.number="f.official" type="number" min="0" step="500" /><span class="unit">만</span>
          </div>
          <span class="help"
            >넣으면 HUG 전세보증 가입 가능 여부를 봅니다 · 부동산공시가격알리미에서 조회</span
          >
        </label>
      </div>
    </div>

    <div class="stack">
      <div class="card verdict" :class="LEVEL[r.level].tone">
        <div class="row between wrap">
          <div>
            <div class="muted small">보증금 + 선순위 채권 ÷ 시세</div>
            <div class="big tnum">{{ formatPercent(r.debtRatio * 100) }}</div>
          </div>
          <span class="badge lg" :class="LEVEL[r.level].tone">{{ LEVEL[r.level].label }}</span>
        </div>
        <div class="meter">
          <div class="zone safe" style="width: 70%"><span>안전 ~70%</span></div>
          <div class="zone caution" style="width: 10%"><span>주의</span></div>
          <div class="zone danger" style="width: 20%"><span>위험 80%~</span></div>
          <div class="needle" :style="{ left: `${pos}%` }"></div>
        </div>
        <p class="small">{{ LEVEL[r.level].text }}</p>
      </div>

      <div class="kpis">
        <KpiCard
          label="전세가율"
          :value="formatPercent(r.jeonseRatio * 100)"
          icon="scale"
          :tone="r.jeonseRatio > 0.8 ? 'danger' : r.jeonseRatio > 0.7 ? 'warn' : 'good'"
          sub="보증금 ÷ 시세"
        />
        <KpiCard
          label="HUG 전세보증"
          :value="r.hugOk === null ? '공시가 필요' : r.hugOk ? '가입 가능' : '가입 불가'"
          icon="shield"
          :tone="r.hugOk === null ? 'gray' : r.hugOk ? 'good' : 'danger'"
          :sub="r.hugLimit ? `한도 ${formatManwon(r.hugLimit)} (공시가 126%)` : '공시가 × 126% 이내여야 해요'"
        />
        <KpiCard
          label="경매 시 부족액"
          :value="formatManwon(r.auctionShortfall)"
          icon="alert"
          :tone="r.auctionShortfall > 0 ? 'danger' : 'good'"
          sub="시세 80%에 낙찰된다고 가정"
        />
        <KpiCard
          label="갭 (매매 − 전세)"
          :value="formatManwon(r.gap)"
          icon="wallet"
          tone="violet"
          sub="갭투자 실투자금"
        />
      </div>

      <div class="card">
        <div class="section-head">
          <div>
            <h3>집주인 입장: 역전세 대비</h3>
            <div class="desc">
              2년 뒤 전세가가 내리면 다음 세입자 보증금과의 차액을 내 돈으로 돌려줘야 해요.
            </div>
          </div>
        </div>
        <div class="rev">
          <div>
            <span class="muted small">전세가 10% 하락</span
            ><b class="tnum">{{ formatManwon(r.reverse10) }}</b>
          </div>
          <div>
            <span class="muted small">전세가 20% 하락</span
            ><b class="tnum">{{ formatManwon(r.reverse20) }}</b>
          </div>
          <div>
            <span class="muted small">권장 비상금</span
            ><b class="tnum">{{ formatManwon(r.reverse20) }} 이상</b>
          </div>
        </div>
      </div>

      <div class="card note small">
        <Icon name="info" :size="15" />
        <div>
          HUG 기준은 '보증금 + 선순위 채권 ≤ 공시가격 × 126%'(2023년 5월부터, 주택가격 = 공시가 140% ×
          전세가율 90%)입니다. 감정평가액으로 대신 산정할 수 있는 예외가 있고 기준은 바뀔 수 있으니, 계약 전
          HUG에서 꼭 확인하세요.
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

.verdict {
  border-left: 5px solid var(--good);
}

.verdict.warn {
  border-left-color: var(--warn);
}

.verdict.danger {
  border-left-color: var(--danger);
}

.big {
  font-size: 38px;
  font-weight: 800;
  letter-spacing: -0.04em;
}

.verdict.good .big {
  color: var(--good);
}

.verdict.warn .big {
  color: var(--warn);
}

.verdict.danger .big {
  color: var(--danger);
}

.badge.lg {
  font-size: 14px;
  padding: 5px 14px;
}

.meter {
  position: relative;
  display: flex;
  height: 26px;
  border-radius: 8px;
  overflow: visible;
  margin: 14px 0 8px;
}

.zone {
  height: 100%;
  font-size: 11px;
  font-weight: 600;
  display: flex;
  align-items: center;
  padding-left: 8px;
  white-space: nowrap;
  overflow: hidden;
}

.zone.safe {
  background: var(--good-soft);
  color: var(--good);
  border-radius: 8px 0 0 8px;
}

.zone.caution {
  background: var(--warn-soft);
  color: var(--warn);
}

.zone.danger {
  background: var(--danger-soft);
  color: var(--danger);
  border-radius: 0 8px 8px 0;
}

.needle {
  position: absolute;
  top: -5px;
  bottom: -5px;
  width: 4px;
  margin-left: -2px;
  border-radius: 2px;
  background: var(--text);
  box-shadow: 0 0 0 2px var(--surface);
  transition: left 0.3s ease;
}

.kpis {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 12px;
}

.rev {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 10px;
}

.rev > div {
  background: var(--surface-2);
  border-radius: 12px;
  padding: 10px 12px;
  display: flex;
  flex-direction: column;
}

.rev b {
  font-size: 18px;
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
  .grid {
    grid-template-columns: minmax(0, 1fr);
  }
}

@container (max-width: 520px) {
  .rev {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
