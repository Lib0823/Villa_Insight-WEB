/** 지도 주요 구역 레이어의 종류별 색. 행정동은 색칠하지 않고 이 구역들만 색으로 구분한다. */
export const OVERLAY_COLORS: Record<string, string> = {
  재개발: '#e4573f',
  재건축: '#f29e1f',
  모아타운: '#2e9e6b',
  신속통합기획: '#8b5cf6',
  '신규 입주 예정': '#2f7de1',
};

/** 백엔드 MapOverlayService.SUPPLY_CATEGORY 와 같은 값. */
export const SUPPLY_CATEGORY = '신규 입주 예정';

export const OVERLAY_FALLBACK_COLOR = '#7a8594';

/** 범례에 보여 줄 순서. 목록에 없는 종류는 뒤에 붙는다. */
export const OVERLAY_ORDER = Object.keys(OVERLAY_COLORS);

export const LISTING_COLOR = '#1d2330';

export function overlayColor(category: string): string {
  return OVERLAY_COLORS[category] ?? OVERLAY_FALLBACK_COLOR;
}
