/** 지도 색. 구역 색은 백엔드 레이어 목록(ZoneLayer)이 정하고, 여기에는 화면 고유 색만 둔다. */

export const LISTING_COLOR = '#1d2330';

/** 동 점수 4그룹 색. 패널의 막대와 지도 범례가 같이 쓴다. */
export const GROUP_COLORS: Record<string, string> = {
  PRICE: '#2f5bea',
  RENTAL: '#12a594',
  LOCATION: '#f29e1f',
  SUPPLY: '#8b5cf6',
};

/** 0~1 → 연한 회청색에서 진한 파랑까지 한 가지 색조. 구역 색과 겹치지 않게 점수 바탕은 단색으로 칠한다. */
export function scoreTint(ratio: number): string {
  const r = Math.max(0, Math.min(1, ratio));
  const from = [238, 242, 250];
  const to = [30, 64, 175];
  const c = from.map((f, i) => Math.round(f + (to[i] - f) * Math.pow(r, 0.9)));
  return `rgb(${c[0]}, ${c[1]}, ${c[2]})`;
}

export const SCORE_GRADIENT = `linear-gradient(90deg, ${scoreTint(0)}, ${scoreTint(0.5)}, ${scoreTint(1)})`;
