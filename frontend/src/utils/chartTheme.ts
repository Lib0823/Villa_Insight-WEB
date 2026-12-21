import { Chart } from 'chart.js';

/** chart.js 는 CSS 변수를 못 읽으므로 테마별 색을 여기서 정해 기본값에 넣는다. */
export const CHART_INK = {
  light: { text: '#6b7385', grid: '#edf0f5', strong: '#141a26', muted: '#e5e8ef', soft: '#c9d5fb' },
  dark: { text: '#8d96a7', grid: '#252c39', strong: '#e7eaf0', muted: '#3a4355', soft: '#3d5299' },
} as const;

export function chartInk(dark: boolean) {
  return dark ? CHART_INK.dark : CHART_INK.light;
}

export function applyChartTheme(dark: boolean) {
  const ink = chartInk(dark);
  Chart.defaults.color = ink.text;
  Chart.defaults.borderColor = ink.grid;
  const tip = Chart.defaults.plugins.tooltip;
  if (tip) {
    tip.backgroundColor = dark ? 'rgba(44, 52, 68, 0.97)' : 'rgba(20, 26, 38, 0.92)';
    tip.borderColor = dark ? '#3a4355' : 'transparent';
    tip.borderWidth = dark ? 1 : 0;
  }
  // 도넛·막대의 테두리가 바탕색과 같아야 조각 사이 틈이 자연스럽다.
  // ArcElement 를 등록하지 않은 화면(동 추이 차트만 있는 지도)에서는 elements.arc 가 없다.
  const arc = (Chart.defaults.elements as unknown as Record<string, { borderColor?: string } | undefined>).arc;
  if (arc) arc.borderColor = dark ? '#161b24' : '#ffffff';
}
