/** 만 원 → '2억 7,000만' */
export function formatManwon(value: number | null | undefined): string {
  if (value === null || value === undefined || Number.isNaN(value)) return '-';
  const v = Math.round(value);
  const sign = v < 0 ? '-' : '';
  const abs = Math.abs(v);
  const eok = Math.floor(abs / 10000);
  const man = abs % 10000;
  if (eok === 0) return `${sign}${man.toLocaleString('ko-KR')}만`;
  return man === 0 ? `${sign}${eok}억` : `${sign}${eok}억 ${man.toLocaleString('ko-KR')}만`;
}

export function formatNumber(value: number | null | undefined, digits = 0): string {
  if (value === null || value === undefined || Number.isNaN(value)) return '-';
  return value.toLocaleString('ko-KR', { minimumFractionDigits: digits, maximumFractionDigits: digits });
}

export function formatPercent(value: number | null | undefined, digits = 1): string {
  if (value === null || value === undefined || Number.isNaN(value)) return '-';
  return `${value.toFixed(digits)}%`;
}

export function formatRatio(value: number | null | undefined): string {
  if (value === null || value === undefined) return '-';
  return `${value.toFixed(2)}배`;
}

export function formatDate(iso: string | null | undefined): string {
  if (!iso) return '-';
  return iso.slice(0, 10);
}

/** 0~1 점수를 빨강→노랑→초록 색으로. */
export function scoreColor(ratio: number): string {
  const r = Math.max(0, Math.min(1, ratio));
  const stops = [
    [215, 48, 39],
    [252, 141, 89],
    [254, 224, 139],
    [145, 207, 96],
    [26, 152, 80],
  ];
  const pos = r * (stops.length - 1);
  const i = Math.min(stops.length - 2, Math.floor(pos));
  const t = pos - i;
  const c = stops[i].map((s, k) => Math.round(s + (stops[i + 1][k] - s) * t));
  return `rgb(${c[0]}, ${c[1]}, ${c[2]})`;
}

/** "방금", "5분 전", "3시간 전", "어제", "4일 전", 그 이전은 날짜. */
export function timeAgo(iso: string, now: Date = new Date()): string {
  const then = new Date(iso);
  const sec = Math.max(0, (now.getTime() - then.getTime()) / 1000);
  if (sec < 60) return '방금';
  if (sec < 3600) return `${Math.floor(sec / 60)}분 전`;
  if (sec < 86400) return `${Math.floor(sec / 3600)}시간 전`;
  const days = Math.floor(sec / 86400);
  if (days === 1) return '어제';
  if (days < 7) return `${days}일 전`;
  return `${then.getMonth() + 1}월 ${then.getDate()}일`;
}

/** 문자열을 HTML 로 넣을 때(지도 툴팁 등) 태그로 해석되지 않게 바꾼다. */
export function escapeHtml(value: unknown): string {
  return String(value ?? '')
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&#39;');
}
