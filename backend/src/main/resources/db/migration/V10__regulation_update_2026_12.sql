-- 2026-12 규정 재확인.
-- 1) 다주택 양도세 중과 한시 배제가 2026-05-09 끝나 5-10 양도분부터 중과가 다시 붙는다(서울 전역 조정대상지역).
--    2026-12-02 국회를 통과한 소득세법 개정으로 2027~2028년엔 중과 폭이 한시로 줄고 2029년부터 원래대로 돌아간다.
-- 2) 규제지역 주담대 한도는 시가 15억 이하 6억, 15~25억 4억, 25억 초과 2억(10·15 대책).
INSERT INTO rule (code, kind, stage, title, description, condition, my_case_template, severity, legal_basis, source_url, tags, effective_from, last_verified) VALUES
('MULTI_HOUSE_CGT_HEAVY', 'RULE', 'SELL', '다주택자 양도세 중과',
 '조정대상지역 주택을 2주택 이상 상태로 팔면 기본세율(6~45%)에 2주택 +20%p, 3주택 이상 +30%p를 더하고 장기보유특별공제를 적용하지 않는다. 한시 배제는 2026-05-09에 끝났다. 2027~2028년 양도분은 중과 폭을 한시로 줄이는 개정이 2026-12 국회를 통과했고 2029년부터 원래 중과로 돌아간다.',
 '{"all": [{"field": "adjustedArea", "eq": true}, {"any": [{"field": "houseHolding", "eq": "HOUSE_2_PLUS"}, {"all": [{"field": "houseHolding", "in": ["HOUSE_1", "OFFICETEL_1"]}, {"field": "officetelDisposal", "eq": "KEEP"}]}]}]}',
 '{{regionLabel}}에서 다른 집을 가진 채 팔면 양도세가 중과되고 장기보유공제도 없습니다. 매도 전에 다른 집을 정리할지 따져 보세요.', 'DANGER',
 '소득세법 제104조 제7항', 'https://www.nts.go.kr', '양도세,중과,다주택,조정대상지역', '2026-05-10', '2026-12-21');

UPDATE rule SET description = '규제지역 무주택자 LTV 40%, 생애최초 70%. 주담대 한도는 시가 15억 이하 6억, 15~25억 4억, 25억 초과 2억. 대출을 받으면 6개월 안에 전입해야 한다. 규제지역 2주택 이상은 주택구입 목적 주담대가 막힌다.'
WHERE code = 'LTV_REGULATED';

-- 2026-12-21 웹으로 다시 확인한 규정(내용 변경 없음 포함)
UPDATE rule SET last_verified = '2026-12-21'
WHERE code IN ('ACQ_TAX_RATE', 'ACQ_TAX_HEAVY', 'FIRST_TIME_REDUCTION', 'LTV_REGULATED', 'STRESS_DSR',
               'ONE_HOUSE_EXEMPTION', 'SHORT_TERM_CGT', 'CONFLICT_OFFICETEL_KEEP', 'CONFLICT_MULTI_HOUSE_LOAN');
