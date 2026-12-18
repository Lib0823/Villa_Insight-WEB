package com.villainsight.listing.source;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import lombok.Builder;

/** 소스 어댑터가 넘기는 매물 초안. 같은 (source, externalId)면 갱신한다. */
@Builder
public record ListingDraft(String externalId, String title, String sggCd, String umdNm, String jibun, String address,
                           String buildingName, BigDecimal exclusiveArea, Integer floor, Integer buildYear,
                           Long askingPrice, String url, Double lat, Double lng, OffsetDateTime closesAt) {
}
