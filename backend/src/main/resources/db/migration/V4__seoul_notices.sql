-- 정비구역을 출처별로 덮어쓸 수 있게 출처 키를 둔다. 샘플 데이터는 source = 'SAMPLE'.
ALTER TABLE redevelopment_zone
    ADD COLUMN source         VARCHAR(20)  NOT NULL DEFAULT 'SAMPLE',
    ADD COLUMN source_id      VARCHAR(60),
    ADD COLUMN location       VARCHAR(200),
    -- 서울 도시계획 사업 코드(PRJC_CD). 결정고시와 이 값으로 바로 이어진다.
    ADD COLUMN project_code   VARCHAR(30),
    ADD COLUMN area_m2        DOUBLE PRECISION,
    -- 공개 데이터에 경계가 없어 대표 지번 좌표와 면적으로 만든 원이면 TRUE
    ADD COLUMN approx_geom    BOOLEAN      NOT NULL DEFAULT FALSE;
CREATE UNIQUE INDEX uq_zone_source ON redevelopment_zone (source, source_id) WHERE source_id IS NOT NULL;

-- 서울시 고시·공고 중 빌라 투자에 걸리는 것(토지거래허가, 정비구역 지정, 권리산정기준일, 모아타운, 신속통합기획)
CREATE TABLE zone_notice (
    id                  BIGSERIAL PRIMARY KEY,
    source              VARCHAR(20)  NOT NULL,
    external_id         VARCHAR(60)  NOT NULL,
    category            VARCHAR(30)  NOT NULL,
    title               VARCHAR(300) NOT NULL,
    summary             TEXT,
    organ               VARCHAR(100),
    published_on        DATE         NOT NULL,
    effective_from      DATE,
    effective_until     DATE,
    base_date           DATE,
    url                 VARCHAR(500),
    project_code        VARCHAR(30),
    zone_ids            BIGINT[]     NOT NULL DEFAULT '{}',
    adm_cds             VARCHAR(10)[] NOT NULL DEFAULT '{}',
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT now(),
    UNIQUE (source, external_id)
);
CREATE INDEX idx_zone_project ON redevelopment_zone (project_code);
CREATE INDEX idx_notice_project ON zone_notice (project_code);
CREATE INDEX idx_notice_published ON zone_notice (published_on DESC);
CREATE INDEX idx_notice_zone_ids ON zone_notice USING GIN (zone_ids);
CREATE INDEX idx_notice_adm_cds ON zone_notice USING GIN (adm_cds);
