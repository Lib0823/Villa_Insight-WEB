package com.villainsight.ingest;

/** 수집 작업 결과. fetched: 원천에서 받은 건수, affected: 새로 넣거나 바꾼 건수. */
public record IngestResult(int fetched, int affected, String message) {

    public static IngestResult of(int fetched, int affected) {
        return new IngestResult(fetched, affected, null);
    }

    public IngestResult plus(IngestResult other) {
        return new IngestResult(fetched + other.fetched, affected + other.affected, message);
    }
}
