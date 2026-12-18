package com.villainsight.ingest;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 수집 작업 한 번의 실행 이력. */
@Entity
@Table(name = "ingest_run")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class IngestRun {

    public enum Status {
        RUNNING, SUCCESS, FAILED
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String job;
    private String params;
    @jakarta.persistence.Enumerated(jakarta.persistence.EnumType.STRING)
    private Status status;
    private int fetched;
    private int inserted;
    private int updated;
    private String message;
    private OffsetDateTime startedAt;
    private OffsetDateTime finishedAt;

    public IngestRun(String job, String params) {
        this.job = job;
        this.params = params;
        this.status = Status.RUNNING;
        this.startedAt = OffsetDateTime.now();
    }

    public void succeed(int fetched, int affected, String message) {
        this.status = Status.SUCCESS;
        this.fetched = fetched;
        this.inserted = affected;
        this.message = message;
        this.finishedAt = OffsetDateTime.now();
    }

    public void fail(String message) {
        this.status = Status.FAILED;
        this.message = message;
        this.finishedAt = OffsetDateTime.now();
    }
}
