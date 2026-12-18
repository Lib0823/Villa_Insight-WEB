package com.villainsight.zone.source;

/**
 * 출처에서 받은 정비구역 한 건. 경계가 없으면 geometryJson 은 null 이고 location(대표 지번)과 areaM2 로 근사한다.
 *
 * @param sourceId 출처 안에서 구역을 가리키는 값. 결정이 바뀌어도 같은 구역이면 같아야 한다(서울은 구역 이름).
 * @param zoneType 재개발·재건축·모아타운·신속통합기획 (ZoneLayer.fromZoneType 이 읽는 값)
 * @param stage    알 수 있으면 사업 단계, 모르면 "정비구역지정"
 */
public record ZoneDraft(
        String sourceId,
        String projectCode,
        String name,
        String zoneType,
        String stage,
        String location,
        Double areaM2,
        String geometryJson) {
}
