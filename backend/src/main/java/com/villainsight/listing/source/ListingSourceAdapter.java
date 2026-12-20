package com.villainsight.listing.source;

import com.villainsight.listing.domain.ListingSource;
import java.util.List;

/**
 * 매물 소스 하나 = 어댑터 하나. 새 소스(유료 제휴 등)는 이 인터페이스 구현만 추가하면 된다.
 */
public interface ListingSourceAdapter {

    ListingSource source();

    List<ListingDraft> fetch();

    /**
     * fetch() 가 이 소스의 "지금 살 수 있는 전부"를 돌려주는지. 그렇다면 이번에 안 온 기존 매물은 끝난 것(낙찰·마감·취소)으로
     * 닫는다.
     */
    default boolean snapshot() {
        return false;
    }

    /** 빈 응답도 정상인 소스(공고가 없는 날이 흔함). false 면 빈 응답 때는 API 이상일 수 있어 아무것도 닫지 않는다. */
    default boolean emptyIsNormal() {
        return false;
    }
}
