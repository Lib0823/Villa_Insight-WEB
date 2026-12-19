import { describe, expect, it } from 'vitest';
import { renderMarkdown } from './markdown';
import { parseSse } from './sse';
import { regionSnapshot } from './screenContext';
import type { RegionDetail } from '@/api/types';

describe('parseSse', () => {
  it('완성된 이벤트만 꺼내고 남은 조각은 돌려준다', () => {
    const { events, rest } = parseSse('event:delta\ndata:{"text":"안"}\n\nevent:done\ndata:{"te');
    expect(events).toEqual([{ event: 'delta', data: '{"text":"안"}' }]);
    expect(rest).toBe('event:done\ndata:{"te');
  });
});

describe('renderMarkdown', () => {
  it('HTML 은 글자로 남기고 정해진 문법만 바꾼다', () => {
    const html = renderMarkdown('## 제목\n**굵게** <script>alert(1)</script>\n- 하나\n- 둘');
    expect(html).toContain('<h4>제목</h4>');
    expect(html).toContain('<strong>굵게</strong>');
    expect(html).toContain('&lt;script&gt;');
    expect(html).not.toContain('<script>');
    expect(html).toContain('<ul><li>하나</li><li>둘</li></ul>');
  });

  it('표와 http 링크만 링크로 만든다', () => {
    const html = renderMarkdown('| a | b |\n|---|---|\n| 1 | 2 |\n\n[x](javascript:alert(1)) [y](https://a.kr)');
    expect(html).toContain('<td>1</td>');
    expect(html).not.toContain('href="javascript');
    expect(html).toContain('href="https://a.kr"');
  });
});

describe('regionSnapshot', () => {
  it('채팅이 다시 조회할 수 있게 동 코드와 점수 요약을 담는다', () => {
    const detail = {
      region: { admCd: '1162062500', admNm: '인헌동', fullNm: '서울 관악구 인헌동', sggCd: '11620', sggNm: '관악구', centerLat: null, centerLng: null },
      stat: null,
      adjustedArea: false,
      score: {
        total: 497.8, max: 1100, rankInSido: 280, regionCountInSido: 426,
        groups: [{ group: 'PRICE', label: '가격', score: 176.8, max: 300 }],
        items: [],
        penalties: [{ code: 'REDEVELOPMENT', label: '정비구역 30% 이상', points: 110 }],
        strengths: [],
      },
    } as RegionDetail;
    const ctx = regionSnapshot(detail) as Record<string, any>;
    expect(ctx.admCd).toBe('1162062500');
    expect(ctx.score.rank).toBe('280/426');
    expect(ctx.score.groups['가격']).toBe('176.8/300');
    expect(ctx.score.penalties).toEqual(['정비구역 30% 이상 -110']);
    expect(ctx).not.toHaveProperty('zones');
  });
});
