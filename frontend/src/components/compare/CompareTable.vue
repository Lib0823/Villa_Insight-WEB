<script setup lang="ts">
import { seriesColor } from '@/utils/palette';
import Icon from '@/components/ui/Icon.vue';

export interface CompareRow {
  label: string;
  values: (number | null)[];
  format: (v: number | null) => string;
  /** 높을수록/낮을수록 좋은 항목이면 가장 좋은 칸을 표시한다. null 이면 표시하지 않음. */
  better?: 'high' | 'low' | null;
  /** 칸 안에 비율 막대를 그린다(값/최대). */
  bar?: number;
  hint?: string;
  sub?: (string | null)[];
}

export interface CompareSection {
  title: string;
  rows: CompareRow[];
}

defineProps<{ columns: string[]; sections: CompareSection[] }>();

function bestIndex(row: CompareRow): number {
  if (!row.better) return -1;
  const vals = row.values
    .map((v, i) => [v, i] as const)
    .filter((p): p is readonly [number, number] => p[0] !== null);
  if (vals.length < 2) return -1;
  const sorted = [...vals].sort((a, b) => (row.better === 'high' ? b[0] - a[0] : a[0] - b[0]));
  if (sorted[0][0] === sorted[1][0]) return -1;
  return sorted[0][1];
}

function width(row: CompareRow, v: number | null) {
  if (v === null || !row.bar) return 0;
  return Math.max(2, Math.min(100, (v / row.bar) * 100));
}
</script>

<template>
  <div class="scroll-x">
    <table class="ct">
      <thead>
        <tr>
          <th class="lbl"></th>
          <th v-for="(c, i) in columns" :key="i">
            <span class="dot" :style="{ background: seriesColor(i) }"></span>{{ c }}
          </th>
        </tr>
      </thead>
      <tbody v-for="s in sections" :key="s.title">
        <tr class="sec">
          <td :colspan="columns.length + 1">{{ s.title }}</td>
        </tr>
        <tr v-for="r in s.rows" :key="r.label">
          <td class="lbl" :title="r.hint">
            {{ r.label }}
            <span v-if="r.better" class="dir">{{
              r.better === 'high' ? '높을수록 좋음' : '낮을수록 좋음'
            }}</span>
          </td>
          <td v-for="(v, i) in r.values" :key="i" :class="{ best: bestIndex(r) === i }">
            <div class="cell">
              <span class="val tnum">{{ r.format(v) }}</span>
              <span v-if="bestIndex(r) === i" class="crown" title="가장 좋음"
                ><Icon name="check" :size="12" :stroke="2.6"
              /></span>
            </div>
            <div v-if="r.bar" class="track">
              <div class="fill" :style="{ width: `${width(r, v)}%`, background: seriesColor(i) }"></div>
            </div>
            <div v-if="r.sub?.[i]" class="sub">{{ r.sub[i] }}</div>
          </td>
        </tr>
      </tbody>
    </table>
  </div>
</template>

<style scoped>
.ct {
  min-width: 560px;
}

.ct th {
  font-size: 13px;
  color: var(--text);
  font-weight: 700;
  min-width: 150px;
  border-bottom: 2px solid var(--border);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  max-width: 220px;
}

.dot {
  display: inline-block;
  width: 9px;
  height: 9px;
  border-radius: 50%;
  margin-right: 6px;
  vertical-align: 0;
}

.lbl {
  width: 170px;
  min-width: 140px;
  color: var(--text-2);
  font-weight: 600;
  font-size: 13px;
}

.dir {
  display: block;
  font-size: 11px;
  font-weight: 500;
  color: var(--faint);
}

.sec td {
  background: var(--surface-2);
  font-size: 12px;
  font-weight: 700;
  color: var(--muted);
  padding: 6px 10px;
  letter-spacing: 0.02em;
}

td.best {
  background: var(--good-soft);
}

.cell {
  display: flex;
  align-items: center;
  gap: 6px;
}

.val {
  font-weight: 600;
}

td.best .val {
  color: var(--good);
  font-weight: 800;
}

.crown {
  width: 18px;
  height: 18px;
  border-radius: 50%;
  display: grid;
  place-items: center;
  background: var(--good);
  color: #fff;
}

.track {
  height: 5px;
  background: var(--track);
  border-radius: 999px;
  margin-top: 5px;
  overflow: hidden;
}

.fill {
  height: 100%;
  border-radius: 999px;
  opacity: 0.85;
}

.sub {
  font-size: 11px;
  color: var(--muted);
  margin-top: 2px;
}
</style>
