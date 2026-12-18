CREATE EXTENSION IF NOT EXISTS postgis;

-- 행정동: 지도 색칠과 동 점수의 단위
CREATE TABLE region (
    adm_cd          VARCHAR(10) PRIMARY KEY,
    sido_cd         VARCHAR(2)   NOT NULL,
    sido_nm         VARCHAR(30)  NOT NULL,
    sgg_cd          VARCHAR(5)   NOT NULL,
    sgg_nm          VARCHAR(30)  NOT NULL,
    adm_nm          VARCHAR(40)  NOT NULL,
    full_nm         VARCHAR(100) NOT NULL,
    center_lat      DOUBLE PRECISION,
    center_lng      DOUBLE PRECISION,
    geom            geometry(MultiPolygon, 4326),
    area_m2         DOUBLE PRECISION,
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_region_sgg ON region (sgg_cd);
CREATE INDEX idx_region_sido ON region (sido_cd);
CREATE INDEX idx_region_geom ON region USING GIST (geom);

-- 법정동 → 행정동 매핑 (실거래는 법정동 이름으로 들어온다)
CREATE TABLE legal_dong (
    id              BIGSERIAL PRIMARY KEY,
    sgg_cd          VARCHAR(5)  NOT NULL,
    umd_nm          VARCHAR(40) NOT NULL,
    adm_cd          VARCHAR(10) NOT NULL REFERENCES region (adm_cd),
    CONSTRAINT uk_legal_dong UNIQUE (sgg_cd, umd_nm)
);

-- 인구·세대 (행정안전부 주민등록 통계)
CREATE TABLE region_population (
    adm_cd                  VARCHAR(10) NOT NULL REFERENCES region (adm_cd),
    base_ym                 VARCHAR(6)  NOT NULL,
    population              INTEGER,
    households              INTEGER,
    single_households       INTEGER,
    move_in                 INTEGER,
    move_out                INTEGER,
    PRIMARY KEY (adm_cd, base_ym)
);

-- 실거래 (연립다세대 매매·전월세, 아파트 매매, 오피스텔 매매·전월세)
CREATE TABLE real_trade (
    id                  BIGSERIAL PRIMARY KEY,
    kind                VARCHAR(20)  NOT NULL,
    dedup_key           CHAR(64)     NOT NULL,
    sgg_cd              VARCHAR(5)   NOT NULL,
    umd_nm              VARCHAR(40)  NOT NULL,
    adm_cd              VARCHAR(10)  REFERENCES region (adm_cd),
    jibun               VARCHAR(30),
    building_name       VARCHAR(100),
    house_type          VARCHAR(20),
    build_year          INTEGER,
    exclusive_area      NUMERIC(10, 2) NOT NULL,
    land_area           NUMERIC(10, 2),
    floor               INTEGER,
    deal_date           DATE         NOT NULL,
    price               BIGINT,
    deposit             BIGINT,
    monthly_rent        BIGINT,
    contract_type       VARCHAR(10),
    dealing_type        VARCHAR(20),
    cancelled           BOOLEAN      NOT NULL DEFAULT FALSE,
    cancel_date         DATE,
    registered_date     DATE,
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at          TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uk_real_trade_dedup UNIQUE (kind, dedup_key)
);
CREATE INDEX idx_trade_region ON real_trade (adm_cd, kind, deal_date);
CREATE INDEX idx_trade_sgg_umd ON real_trade (sgg_cd, umd_nm);
CREATE INDEX idx_trade_jibun ON real_trade (sgg_cd, umd_nm, jibun);
CREATE INDEX idx_trade_created ON real_trade (created_at);

-- 공동주택 공시가격
CREATE TABLE official_price (
    id                  BIGSERIAL PRIMARY KEY,
    base_year           INTEGER      NOT NULL,
    sgg_cd              VARCHAR(5)   NOT NULL,
    umd_nm              VARCHAR(40)  NOT NULL,
    jibun               VARCHAR(30)  NOT NULL,
    building_name       VARCHAR(100),
    dong                VARCHAR(30),
    ho                  VARCHAR(30),
    exclusive_area      NUMERIC(10, 2) NOT NULL,
    price               BIGINT       NOT NULL,
    CONSTRAINT uk_official_price UNIQUE (base_year, sgg_cd, umd_nm, jibun, dong, ho)
);
CREATE INDEX idx_official_price_lookup ON official_price (sgg_cd, umd_nm, jibun);

-- 건축물대장 요약 (건축HUB)
CREATE TABLE building (
    id                  BIGSERIAL PRIMARY KEY,
    sgg_cd              VARCHAR(5)   NOT NULL,
    umd_nm              VARCHAR(40)  NOT NULL,
    jibun               VARCHAR(30)  NOT NULL,
    adm_cd              VARCHAR(10)  REFERENCES region (adm_cd),
    name                VARCHAR(100),
    main_use            VARCHAR(50),
    approval_date       DATE,
    ground_floors       INTEGER,
    underground_floors  INTEGER,
    households          INTEGER,
    parking_spaces      INTEGER,
    elevators           INTEGER,
    site_area           NUMERIC(12, 2),
    lat                 DOUBLE PRECISION,
    lng                 DOUBLE PRECISION,
    slope_percent       DOUBLE PRECISION,
    flood_history       BOOLEAN      NOT NULL DEFAULT FALSE,
    CONSTRAINT uk_building UNIQUE (sgg_cd, umd_nm, jibun)
);

-- 위치 데이터 (공공데이터로 만든 저장용 위치)
CREATE TABLE poi (
    id                  BIGSERIAL PRIMARY KEY,
    category            VARCHAR(20)  NOT NULL,
    name                VARCHAR(100) NOT NULL,
    lat                 DOUBLE PRECISION NOT NULL,
    lng                 DOUBLE PRECISION NOT NULL,
    route_count         INTEGER,
    price_index         DOUBLE PRECISION,
    line_name           VARCHAR(50),
    geom                geometry(Point, 4326) GENERATED ALWAYS AS (ST_SetSRID(ST_MakePoint(lng, lat), 4326)) STORED
);
CREATE INDEX idx_poi_category ON poi (category);
CREATE INDEX idx_poi_geom ON poi USING GIST (geom);

-- 신규 공급 (주택인허가)
CREATE TABLE supply_project (
    id                  BIGSERIAL PRIMARY KEY,
    name                VARCHAR(100) NOT NULL,
    households          INTEGER      NOT NULL,
    move_in_ym          VARCHAR(6)   NOT NULL,
    lat                 DOUBLE PRECISION NOT NULL,
    lng                 DOUBLE PRECISION NOT NULL,
    geom                geometry(Point, 4326) GENERATED ALWAYS AS (ST_SetSRID(ST_MakePoint(lng, lat), 4326)) STORED
);
CREATE INDEX idx_supply_geom ON supply_project USING GIST (geom);

-- 정비구역
CREATE TABLE redevelopment_zone (
    id                  BIGSERIAL PRIMARY KEY,
    name                VARCHAR(100) NOT NULL,
    zone_type           VARCHAR(30)  NOT NULL,
    stage               VARCHAR(30)  NOT NULL,
    rights_base_date    DATE,
    geom                geometry(MultiPolygon, 4326) NOT NULL,
    updated_at          TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX idx_zone_geom ON redevelopment_zone USING GIST (geom);

-- 조정대상지역·투기과열지구
CREATE TABLE regulated_area (
    sgg_cd              VARCHAR(5)   PRIMARY KEY,
    sgg_nm              VARCHAR(50)  NOT NULL,
    adjusted            BOOLEAN      NOT NULL,
    overheated          BOOLEAN      NOT NULL,
    land_permit         BOOLEAN      NOT NULL DEFAULT FALSE,
    effective_from      DATE,
    last_verified       DATE         NOT NULL
);

-- 동 점수: 항목 원값과 계산된 점수
CREATE TABLE region_metric (
    adm_cd              VARCHAR(10)  NOT NULL REFERENCES region (adm_cd),
    metric              VARCHAR(30)  NOT NULL,
    raw_value           DOUBLE PRECISION,
    sample_size         INTEGER,
    score               DOUBLE PRECISION,
    computed_at         TIMESTAMPTZ  NOT NULL DEFAULT now(),
    PRIMARY KEY (adm_cd, metric)
);

CREATE TABLE region_score (
    adm_cd              VARCHAR(10)  PRIMARY KEY REFERENCES region (adm_cd),
    total               DOUBLE PRECISION NOT NULL,
    price_group         DOUBLE PRECISION NOT NULL,
    rental_group        DOUBLE PRECISION NOT NULL,
    location_group      DOUBLE PRECISION NOT NULL,
    supply_group        DOUBLE PRECISION NOT NULL,
    penalty             DOUBLE PRECISION NOT NULL DEFAULT 0,
    penalty_reasons     JSONB        NOT NULL DEFAULT '[]',
    rank_in_sido        INTEGER,
    computed_at         TIMESTAMPTZ  NOT NULL DEFAULT now()
);

-- 지역 상단 통계 줄
CREATE TABLE region_stat (
    adm_cd              VARCHAR(10)  PRIMARY KEY REFERENCES region (adm_cd),
    median_price        BIGINT,
    median_price_ratio  DOUBLE PRECISION,
    listing_count       INTEGER,
    zone_count          INTEGER,
    price_change_12m    DOUBLE PRECISION,
    computed_at         TIMESTAMPTZ  NOT NULL DEFAULT now()
);

-- 매물 (공매, 신규 실거래, LH 공고, 직접 등록, 클립)
CREATE TABLE listing (
    id                  BIGSERIAL PRIMARY KEY,
    source              VARCHAR(20)  NOT NULL,
    external_id         VARCHAR(100) NOT NULL,
    title               VARCHAR(200) NOT NULL,
    sgg_cd              VARCHAR(5),
    umd_nm              VARCHAR(40),
    adm_cd              VARCHAR(10)  REFERENCES region (adm_cd),
    jibun               VARCHAR(30),
    address             VARCHAR(200),
    building_name       VARCHAR(100),
    exclusive_area      NUMERIC(10, 2),
    floor               INTEGER,
    build_year          INTEGER,
    asking_price        BIGINT,
    url                 VARCHAR(500),
    lat                 DOUBLE PRECISION,
    lng                 DOUBLE PRECISION,
    status              VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE',
    closes_at           TIMESTAMPTZ,
    manual_checks       JSONB        NOT NULL DEFAULT '{}',
    memo                TEXT,
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at          TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uk_listing_source UNIQUE (source, external_id)
);
CREATE INDEX idx_listing_region ON listing (adm_cd, status);
CREATE INDEX idx_listing_created ON listing (created_at);

-- 내 조건 (1인 서비스라 한 행)
CREATE TABLE user_profile (
    id                  BIGINT       PRIMARY KEY,
    house_holding       VARCHAR(30)  NOT NULL,
    officetel_disposal  VARCHAR(30)  NOT NULL,
    price_band          VARCHAR(30)  NOT NULL,
    hold_plan           VARCHAR(30)  NOT NULL,
    first_time_buyer    VARCHAR(10)  NOT NULL,
    annual_income       BIGINT,
    updated_at          TIMESTAMPTZ  NOT NULL DEFAULT now()
);

-- 세금·규제 규정 (코드가 아니라 데이터)
CREATE TABLE rule (
    id                  BIGSERIAL PRIMARY KEY,
    code                VARCHAR(50)  NOT NULL UNIQUE,
    kind                VARCHAR(20)  NOT NULL,
    stage               VARCHAR(20)  NOT NULL,
    title               VARCHAR(200) NOT NULL,
    description         TEXT         NOT NULL,
    condition           JSONB        NOT NULL DEFAULT '{}',
    my_case_template    TEXT,
    severity            VARCHAR(10)  NOT NULL DEFAULT 'INFO',
    legal_basis         VARCHAR(200),
    source_url          VARCHAR(500),
    tags                VARCHAR(300),
    effective_from      DATE,
    effective_to        DATE,
    last_verified       DATE         NOT NULL,
    updated_at          TIMESTAMPTZ  NOT NULL DEFAULT now()
);

-- 내 관심
CREATE TABLE watch_item (
    id                  BIGSERIAL PRIMARY KEY,
    target_type         VARCHAR(20)  NOT NULL,
    target_id           VARCHAR(50)  NOT NULL,
    note                VARCHAR(500),
    in_compare          BOOLEAN      NOT NULL DEFAULT FALSE,
    snapshot            JSONB        NOT NULL DEFAULT '{}',
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uk_watch UNIQUE (target_type, target_id)
);

CREATE TABLE saved_search (
    id                  BIGSERIAL PRIMARY KEY,
    name                VARCHAR(100) NOT NULL,
    criteria            JSONB        NOT NULL,
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE alert (
    id                  BIGSERIAL PRIMARY KEY,
    alert_type          VARCHAR(30)  NOT NULL,
    title               VARCHAR(200) NOT NULL,
    body                VARCHAR(1000),
    link                VARCHAR(300),
    dedup_key           VARCHAR(200) NOT NULL UNIQUE,
    is_read             BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX idx_alert_unread ON alert (is_read, created_at DESC);

-- 수집 실행 이력
CREATE TABLE ingest_run (
    id                  BIGSERIAL PRIMARY KEY,
    job                 VARCHAR(50)  NOT NULL,
    params              VARCHAR(500),
    status              VARCHAR(20)  NOT NULL,
    fetched             INTEGER      NOT NULL DEFAULT 0,
    inserted            INTEGER      NOT NULL DEFAULT 0,
    updated             INTEGER      NOT NULL DEFAULT 0,
    message             TEXT,
    started_at          TIMESTAMPTZ  NOT NULL DEFAULT now(),
    finished_at         TIMESTAMPTZ
);
CREATE INDEX idx_ingest_run_job ON ingest_run (job, started_at DESC);
