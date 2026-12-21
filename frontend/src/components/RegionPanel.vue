<script setup lang="ts">
import { computed, ref, watch } from 'vue';
import { regionApi } from '@/api';
import type { RegionDetail, RegionNews, RegionTrend, ZoneHit, ZoneNotice } from '@/api/types';
import { formatManwon, formatNumber, formatPercent, formatRatio } from '@/utils/format';
import { GROUP_COLORS } from '@/utils/mapPalette';
import DongVillaList from './DongVillaList.vue';
import NoticeList from './NoticeList.vue';
import ScoreBar from './ScoreBar.vue';
import TrendChart from './TrendChart.vue';
import Icon from './ui/Icon.vue';
import { useCompareStore } from '@/stores/compare';
import { toggleRegionCompare } from '@/utils/compareActions';

const props = defineProps<{
  detail: RegionDetail;
  trend: RegionTrend | null;
  zones: ZoneHit[];
  notices: ZoneNotice[];
  watched: boolean;
}>();
defineEmits<{ toggleWatch: [] }>();

const showItems = ref(false);
const compare = useCompareStore();

// 재개발 추진 소식: 공식 정비구역 전 단계(주민 동의, 후보지 신청)를 기사로 보여 준다.
const news = ref<RegionNews[]>([]);
const SOURCE_TEXT: Record<RegionNews['source'], string> = { NEWS: '뉴스', RSS: '뉴스', BLOG: '블로그', CAFE: '카페' };
watch(
  () => props.detail.region.admCd,
  async (admCd) => {
    news.value = [];
    try {
      news.value = await regionApi.news(admCd);
    } catch {
      news.value = [];
    }
  },
  { immediate: true },
);
const STATUS_TEXT: Record<string, string> = { SAMPLE_SHORTAGE: '표본 부족', NO_DATA: '데이터 없음' };

/** 게이지: 반지름 42 원의 둘레 중 점수 비율만큼 칠한다. */
const CIRCUMFERENCE = 2 * Math.PI * 42;
const gauge = computed(() => {
  const s = props.detail.score;
  const ratio = s ? Math.max(0, Math.min(1, s.total / s.max)) : 0;
  return { dash: `${ratio * CIRCUMFERENCE} ${CIRCUMFERENCE}`, ratio };
});

const topPercent = computed(() => {
  const s = props.detail.score;
  return s ? Math.max(1, Math.round((s.rankInSido / s.regionCountInSido) * 100)) : null;
});

const tone = computed(() => {
  const p = topPercent.value;
  if (p === null) return 'gray';
  return p <= 20 ? 'good' : p <= 60 ? 'mid' : 'low';
});

/** 투자에 바로 걸리는 구역(거래 규제·건축 제한·재해)은 경고로 위에 올린다. */
const WARNING_GROUPS = ['거래 규제', '건축 제한', '재해'];
const warnings = computed(() => props.zones.filter((z) => WARNING_GROUPS.includes(z.group)));
const otherZones = computed(() => props.zones.filter((z) => !WARNING_GROUPS.includes(z.group)));

const change = computed(() => props.detail.stat?.priceChange12m ?? null);
</script>

<template>
  <div class="stack">
    <div class="card hero" :class="tone">
      <div class="hero-top">
        <div>
          <div class="muted small">
            {{ detail.region.sggNm }}
            <span v-if="detail.adjustedArea" class="pill warn">조정대상지역</span>
          </div>
          <h2>{{ detail.region.admNm }}</h2>
        </div>
        <div class="hero-actions">
          <button class="watch small" :class="{ on: watched }" @click="$emit('toggleWatch')">
            <Icon name="star" :size="13" /> {{ watched ? '관심 지역' : '관심 저장' }}
          </button>
          <button
            class="small"
            :class="{ soft: compare.hasRegion(detail.region.admCd) }"
            @click="toggleRegionCompare(detail.region.admCd, detail.region.fullNm)"
          >
            <Icon :name="compare.hasRegion(detail.region.admCd) ? 'check' : 'compare'" :size="13" />
            {{ compare.hasRegion(detail.region.admCd) ? '비교 중' : '비교 담기' }}
          </button>
        </div>
      </div>
      <div v-if="detail.score" class="hero-body">
        <svg class="gauge" viewBox="0 0 100 100" aria-hidden="true">
          <circle cx="50" cy="50" r="42" class="gauge-bg" />
          <circle cx="50" cy="50" r="42" class="gauge-fill" :stroke-dasharray="gauge.dash" />
          <text x="50" y="50" class="gauge-num">{{ formatNumber(detail.score.total) }}</text>
          <text x="50" y="66" class="gauge-max">/ {{ detail.score.max }}</text>
        </svg>
        <div class="hero-info">
          <div class="rank-line">
            서울 <b>{{ detail.score.rankInSido }}위</b>
            <span class="muted"> / {{ detail.score.regionCountInSido }}</span>
          </div>
          <div class="top-pill">상위 {{ topPercent }}%</div>
          <div class="chips">
            <span v-for="s in detail.score.strengths" :key="s" class="chip good">{{ s }}</span>
          </div>
          <div v-for="p in detail.score.penalties" :key="p.code" class="chip bad">−{{ p.points }} {{ p.label }}</div>
        </div>
      </div>
      <div v-else class="muted">이 동은 실거래 표본이 없어 점수가 없습니다.</div>
    </div>

    <div v-if="warnings.length" class="card alert-card">
      <h3>투자 전 확인할 규제</h3>
      <div v-for="z in warnings" :key="z.layer + z.name" class="warn-row" :title="z.meaning">
        <span class="swatch" :style="{ background: z.color }"></span>
        <div>
          <b>{{ z.label }}</b> <span class="muted small">동 면적의 {{ z.sharePercent }}%</span>
          <div class="muted small">{{ z.name }}</div>
          <div class="small">{{ z.meaning }}</div>
        </div>
      </div>
    </div>

    <DongVillaList
      :adm-cd="detail.region.admCd"
      :adm-nm="detail.region.admNm"
      :lat="detail.region.centerLat"
      :lng="detail.region.centerLng"
    />

    <div v-if="news.length" class="card">
      <h3>재개발 추진 소식 <span class="muted small">뉴스·블로그·카페 · 최근 1년</span></h3>
      <ul class="news-list">
        <li v-for="n in news.slice(0, 8)" :key="n.link">
          <span v-if="n.stage" class="badge gray">{{ n.stage }}</span>
          <a :href="n.link" target="_blank" rel="noopener noreferrer">{{ n.title }}</a>
          <span class="muted small"> · {{ SOURCE_TEXT[n.source] }}<template v-if="n.source !== 'CAFE'"> {{ n.pubDate.slice(0, 10) }}</template></span>
        </li>
      </ul>
      <div class="sample-note">공식 지정 전 단계 소식은 확정이 아닙니다. 블로그·카페 글은 개인 의견일 수 있으니 구청·조합 공지로 확인하세요.</div>
    </div>

    <div v-if="notices.length" class="card">
      <h3>관련 고시·공고 <span class="muted small">최신순</span></h3>
      <NoticeList :notices="notices" />
    </div>

    <div v-if="otherZones.length" class="card">
      <h3>이 동의 구역</h3>
      <div v-for="z in otherZones" :key="z.layer + z.name" class="zone-row" :title="z.meaning">
        <span class="swatch" :style="{ background: z.color }"></span>
        <div class="zone-main">
          <div class="zone-head">
            <b>{{ z.label }} <span v-if="z.approx" class="approx" title="공개 데이터에 경계가 없어 대표 지번 위치에 면적만큼 원으로 그렸습니다">위치 근사</span></b>
            <span class="muted small">동 면적의 {{ z.sharePercent }}%</span>
          </div>
          <div v-if="z.group === '정비사업'" class="muted small">{{ z.name }}</div>
          <div class="share"><span :style="{ width: `${Math.min(100, z.sharePercent)}%`, background: z.color }"></span></div>
          <div v-if="z.stage || z.rightsBaseDate" class="small">
            <span v-if="z.stage" class="chip">{{ z.stage }}</span>
            <span v-if="z.rightsBaseDate" class="chip strong">권리산정기준일 {{ z.rightsBaseDate }}</span>
          </div>
        </div>
      </div>
    </div>

    <div v-if="detail.stat" class="tiles">
      <div class="tile">
        <div class="label">빌라 중위 매매가</div>
        <div class="value">{{ formatManwon(detail.stat.medianPrice) }}</div>
      </div>
      <div class="tile">
        <div class="label">공시가 배수</div>
        <div class="value">{{ formatRatio(detail.stat.medianPriceRatio) }}</div>
      </div>
      <div class="tile" :class="change === null ? '' : change >= 0 ? 'up' : 'down'">
        <div class="label">12개월 변동</div>
        <div class="value">
          <span v-if="change !== null">{{ change >= 0 ? '▲' : '▼' }}</span> {{ formatPercent(change) }}
        </div>
      </div>
      <div class="tile">
        <div class="label">1인 가구</div>
        <div class="value">
          {{ detail.stat.singleRatio === null ? '-' : formatPercent(detail.stat.singleRatio * 100, 0) }}
        </div>
      </div>
      <div class="tile">
        <div class="label">매물</div>
        <div class="value">{{ detail.stat.listingCount ?? 0 }}<small>건</small></div>
      </div>
      <div class="tile">
        <div class="label">세대</div>
        <div class="value">{{ formatNumber(detail.stat.households) }}</div>
      </div>
    </div>

    <div v-if="detail.score" class="card">
      <h3>4그룹 점수</h3>
      <div class="stack" style="gap: 10px">
        <ScoreBar
          v-for="g in detail.score.groups"
          :key="g.group"
          :label="g.label"
          :value="g.score"
          :max="g.max"
          :color="GROUP_COLORS[g.group]"
        />
      </div>
      <button class="small toggle" @click="showItems = !showItems">
        {{ showItems ? '11개 항목 접기 ▴' : '11개 항목 자세히 ▾' }}
      </button>
      <div v-if="showItems" class="items">
        <div v-for="i in detail.score.items" :key="i.metric" class="item" :title="i.formula">
          <span class="dot" :style="{ background: GROUP_COLORS[i.group] }"></span>
          <span class="item-label">{{ i.label }} <span class="muted small">{{ i.higherIsBetter ? '↑' : '↓' }}</span></span>
          <span class="item-raw muted small">
            {{ i.raw === null ? '-' : formatNumber(i.raw, 2) }}{{ i.unit }}
          </span>
          <span v-if="i.status === 'OK'" class="item-bar">
            <span :style="{ width: `${i.score ?? 0}%`, background: GROUP_COLORS[i.group] }"></span>
          </span>
          <span v-else class="badge gray">{{ STATUS_TEXT[i.status] }}</span>
          <span class="item-score">{{ i.status === 'OK' ? formatNumber(i.score) : '' }}</span>
        </div>
        <div class="sample-note">같은 시·도 안 백분위(0~100). ↓는 낮을수록 좋음. 항목에 마우스를 올리면 계산식이 보입니다.</div>
      </div>
    </div>

    <div v-if="trend && trend.points.length" class="card">
      <h3>빌라 ㎡당 매매 중위가 추이</h3>
      <TrendChart :series="[trend]" />
    </div>
  </div>
</template>

<style scoped>
.hero {
  border-left: 4px solid var(--border);
}

.hero.good {
  border-left-color: var(--good);
}

.hero.mid {
  border-left-color: var(--accent);
}

.hero.low {
  border-left-color: var(--warn);
}

.hero-top {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
}

.hero-top h2 {
  font-size: 22px;
  margin: 2px 0 0;
}

.hero-actions {
  display: flex;
  gap: 6px;
  flex-wrap: wrap;
  justify-content: flex-end;
}

.watch.on {
  color: var(--amber);
  border-color: var(--amber-line);
  background: var(--amber-soft);
}

.hero-body {
  display: flex;
  gap: 16px;
  align-items: center;
  margin-top: 10px;
}

.gauge {
  width: 112px;
  height: 112px;
  flex: none;
}

.gauge-bg {
  fill: none;
  stroke: var(--track);
  stroke-width: 10;
}

.gauge-fill {
  fill: none;
  stroke: var(--accent);
  stroke-width: 10;
  stroke-linecap: round;
  transform: rotate(-90deg);
  transform-origin: 50% 50%;
}

.hero.good .gauge-fill {
  stroke: var(--good);
}

.hero.low .gauge-fill {
  stroke: var(--warn);
}

.gauge-num {
  font-size: 22px;
  font-weight: 800;
  text-anchor: middle;
  dominant-baseline: middle;
  fill: var(--text);
}

.gauge-max {
  font-size: 10px;
  text-anchor: middle;
  fill: var(--muted);
}

.hero-info {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.rank-line {
  font-size: 15px;
}

.top-pill {
  align-self: flex-start;
  font-weight: 700;
  font-size: 12px;
  padding: 2px 10px;
  border-radius: 999px;
  background: var(--accent-soft);
  color: var(--accent);
}

.hero.good .top-pill {
  background: var(--good-soft);
  color: var(--good);
}

.hero.low .top-pill {
  background: var(--warn-soft);
  color: var(--warn);
}

.pill {
  font-size: 10px;
  padding: 1px 6px;
  border-radius: 4px;
  margin-left: 4px;
}

.pill.warn {
  background: var(--warn-soft);
  color: var(--amber);
}

.chips {
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
}

.chip {
  display: inline-block;
  font-size: 11px;
  border-radius: 999px;
  padding: 1px 8px;
  background: var(--track);
  margin-right: 4px;
}

.chip.good {
  background: var(--good-soft);
  color: var(--good);
}

.chip.bad {
  background: var(--danger-soft);
  color: var(--danger);
}

.chip.strong {
  background: var(--pink-soft);
  color: var(--pink);
  font-weight: 600;
}

.approx {
  font-size: 10px;
  font-weight: 500;
  color: var(--muted);
  border: 1px dashed var(--border);
  border-radius: 4px;
  padding: 0 4px;
  margin-left: 4px;
}

.alert-card {
  border-color: var(--pink-line);
  background: var(--pink-soft);
}

.alert-card h3 {
  color: var(--pink);
}

.warn-row,
.zone-row {
  display: flex;
  gap: 10px;
  padding: 6px 0;
}

.warn-row + .warn-row,
.zone-row + .zone-row {
  border-top: 1px dashed var(--border);
}

.swatch {
  flex: none;
  width: 12px;
  height: 12px;
  border-radius: 3px;
  margin-top: 4px;
}

.zone-main {
  flex: 1;
}

.zone-head {
  display: flex;
  justify-content: space-between;
}

.share {
  height: 5px;
  border-radius: 999px;
  background: var(--track);
  overflow: hidden;
  margin: 3px 0 4px;
}

.share span {
  display: block;
  height: 100%;
  opacity: 0.8;
}

.tiles {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 8px;
}

.tile {
  background: var(--surface);
  border: 1px solid var(--border);
  border-radius: 10px;
  padding: 8px 10px;
}

.tile .label {
  font-size: 11px;
  color: var(--muted);
}

.tile .value {
  font-size: 16px;
  font-weight: 700;
  font-variant-numeric: tabular-nums;
}

.tile .value small {
  font-size: 11px;
  color: var(--muted);
  font-weight: 500;
}

.tile.up .value {
  color: var(--danger);
}

.tile.down .value {
  color: var(--accent);
}

.toggle {
  margin-top: 12px;
}

.items {
  margin-top: 8px;
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.item {
  display: grid;
  grid-template-columns: 10px 1fr 72px 90px 26px;
  align-items: center;
  gap: 8px;
  font-size: 13px;
}

.dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
}

.item-raw {
  text-align: right;
}

.item-bar {
  height: 6px;
  border-radius: 999px;
  background: var(--track);
  overflow: hidden;
}

.item-bar span {
  display: block;
  height: 100%;
}

.item-score {
  text-align: right;
  font-variant-numeric: tabular-nums;
  font-size: 12px;
}

@media (max-width: 640px) {
  .hero-top h2 {
    font-size: 19px;
  }

  .gauge {
    width: 92px;
    height: 92px;
  }

  .hero-body {
    gap: 12px;
  }

  .tiles {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .item {
    grid-template-columns: 10px 1fr 60px 60px 24px;
    gap: 6px;
    font-size: 12px;
  }
}
.news-list {
  list-style: none;
  margin: 6px 0 0;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: 6px;
  font-size: 13px;
}
.news-list .badge {
  margin-right: 4px;
}
</style>
