-- 규제·지정 구역(용도지역, 지구단위계획, 고도·경관·방화지구, 개발제한구역 등).
-- layer 는 ZoneLayer enum 코드. live 모드는 브이월드 2D 데이터 API, sample 모드는 샘플 생성기가 채운다.
CREATE TABLE planning_zone (
    id                  BIGSERIAL PRIMARY KEY,
    layer               VARCHAR(30)  NOT NULL,
    name                VARCHAR(200) NOT NULL,
    source              VARCHAR(20)  NOT NULL,
    source_id           VARCHAR(200) NOT NULL,
    attrs               JSONB        NOT NULL DEFAULT '{}'::jsonb,
    geom                geometry(MultiPolygon, 4326) NOT NULL,
    updated_at          TIMESTAMPTZ  NOT NULL DEFAULT now(),
    UNIQUE (layer, source_id)
);
CREATE INDEX idx_planning_zone_geom ON planning_zone USING GIST (geom);
CREATE INDEX idx_planning_zone_layer ON planning_zone (layer);

-- 서울시는 신속통합기획 후보지·모아타운 등을 사업구역 전체 기준 토지거래허가구역으로 지정한다.
ALTER TABLE redevelopment_zone ADD COLUMN land_permit BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE redevelopment_zone ADD COLUMN land_permit_until DATE;
