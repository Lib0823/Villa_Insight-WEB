-- 브이월드 LT_C_UQ162 에서 도시자연공원구역이 아닌 일반 공원·녹지·공공공지까지 URBAN_NATURE_PARK 로 들어갔던 것을 지운다.
DELETE FROM planning_zone WHERE layer = 'URBAN_NATURE_PARK' AND name NOT LIKE '%도시자연공원%';
-- 지도 타일·지역 구역 캐시는 다음 수집 때 다시 만든다.
