/** 지도 색. 구역 색은 백엔드 레이어 목록(ZoneLayer)이 정하고, 여기에는 화면 고유 색만 둔다. */

export const LISTING_COLOR = '#1d2330';

/** 매물 출처별 핀 색. 살 수 있는 물건(경매·공매·공고·저장 매물)만 지도에 찍는다. */
export const SOURCE_COLORS: Record<string, { color: string; label: string }> = {
  AUCTION: { color: '#dc2626', label: '법원경매' },
  ONBID: { color: '#ea580c', label: '공매(온비드)' },
  LH: { color: '#7c3aed', label: 'LH 공고' },
  MANUAL: { color: '#1d4ed8', label: '내 매물' },
  CLIP: { color: '#0891b2', label: '저장한 매물' },
};

/** 거래 분포 점 색: 매매만 있으면 파랑, 전월세만 있으면 초록, 둘 다면 보라. */
export const TRADE_DOT = { sale: '#2563eb', rent: '#16a34a', both: '#9333ea' };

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
