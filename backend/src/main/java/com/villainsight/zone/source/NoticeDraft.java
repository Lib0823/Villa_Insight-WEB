package com.villainsight.zone.source;

import java.time.LocalDate;

/**
 * 출처에서 받은 고시·공고 한 건. 분류·구역 매칭은 적재할 때 한다.
 *
 * @param projectCode 서울 도시계획 사업 코드. 결정고시처럼 정비구역과 바로 이어지는 출처만 채운다.
 */
public record NoticeDraft(
        String externalId,
        String title,
        String contents,
        String organ,
        LocalDate publishedOn,
        String url,
        String projectCode) {
}
