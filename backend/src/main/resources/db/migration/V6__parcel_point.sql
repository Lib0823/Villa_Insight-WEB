-- 실거래 지번(시군구, 법정동, 지번)을 좌표로 바꾼 결과. 행정동은 경계 폴리곤으로 정한다.
-- 좌표를 못 찾은 지번도 found = false 로 남겨 같은 지번을 다시 묻지 않는다.
CREATE TABLE parcel_point (
    sgg_cd      VARCHAR(5)       NOT NULL,
    umd_nm      VARCHAR(40)      NOT NULL,
    jibun       VARCHAR(30)      NOT NULL,
    found       BOOLEAN          NOT NULL,
    lat         DOUBLE PRECISION,
    lng         DOUBLE PRECISION,
    adm_cd      VARCHAR(10),
    created_at  TIMESTAMPTZ      NOT NULL DEFAULT now(),
    PRIMARY KEY (sgg_cd, umd_nm, jibun)
);
