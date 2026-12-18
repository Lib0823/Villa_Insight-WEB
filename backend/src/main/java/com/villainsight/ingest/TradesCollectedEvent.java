package com.villainsight.ingest;

import java.time.OffsetDateTime;

/** 실거래 수집이 끝났다. since 이후 created_at 인 행이 새로 들어온 실거래다. */
public record TradesCollectedEvent(OffsetDateTime since) {
}
