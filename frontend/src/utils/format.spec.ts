import { describe, expect, it } from 'vitest';
import { formatDate, formatManwon, formatPercent, formatRatio, scoreColor, escapeHtml, timeAgo } from './format';

describe('formatManwon', () => {
  it('formats 억 and 만 units', () => {
    expect(formatManwon(27000)).toBe('2억 7,000만');
    expect(formatManwon(30000)).toBe('3억');
    expect(formatManwon(4500)).toBe('4,500만');
    expect(formatManwon(-1500)).toBe('-1,500만');
  });

  it('returns dash for missing values', () => {
    expect(formatManwon(null)).toBe('-');
    expect(formatManwon(undefined)).toBe('-');
  });
});

describe('other formatters', () => {
  it('formats percent, ratio and date', () => {
    expect(formatPercent(4.567)).toBe('4.6%');
    expect(formatRatio(1.5)).toBe('1.50배');
    expect(formatDate('2026-12-18T04:30:00')).toBe('2026-12-18');
  });

  it('maps score ratio to the red-green scale', () => {
    expect(scoreColor(0)).not.toBe(scoreColor(1));
    expect(scoreColor(-1)).toBe(scoreColor(0));
  });
});

describe('timeAgo', () => {
  const now = new Date('2026-12-19T12:00:00+09:00');
  it('가까운 시간은 상대 표현, 일주일 넘으면 날짜', () => {
    expect(timeAgo('2026-12-19T11:59:30+09:00', now)).toBe('방금');
    expect(timeAgo('2026-12-19T11:20:00+09:00', now)).toBe('40분 전');
    expect(timeAgo('2026-12-18T11:00:00+09:00', now)).toBe('어제');
    expect(timeAgo('2026-12-01T12:00:00+09:00', now)).toBe('12월 1일');
  });
});

describe('escapeHtml', () => {
  it('툴팁에 넣는 값의 태그를 글자로 바꾼다', () => {
    expect(escapeHtml('<img src=x onerror=alert(1)>')).toBe('&lt;img src=x onerror=alert(1)&gt;');
    expect(escapeHtml(null)).toBe('');
  });
});
