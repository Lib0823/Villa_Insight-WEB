/** 휴대폰 화면 폭 기준. CSS 의 @media (max-width: 640px) 와 같은 값이다. */
export const MOBILE_QUERY = '(max-width: 640px)';

export function isMobile(): boolean {
  return typeof window !== 'undefined' && window.matchMedia(MOBILE_QUERY).matches;
}
