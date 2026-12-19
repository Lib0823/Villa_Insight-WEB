-- 동별 재개발 추진 소식(네이버 뉴스 검색). 공식 정비구역 이전 단계(주민 동의, 후보지 신청 등)를 보여 준다.
CREATE TABLE redevelopment_news (
    id          BIGSERIAL PRIMARY KEY,
    adm_cd      VARCHAR(10)  NOT NULL REFERENCES region (adm_cd),
    title       VARCHAR(300) NOT NULL,
    link        VARCHAR(500) NOT NULL,
    description VARCHAR(1000),
    stage       VARCHAR(30),
    pub_date    TIMESTAMPTZ  NOT NULL,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uk_redevelopment_news UNIQUE (adm_cd, link)
);
CREATE INDEX idx_redevelopment_news_adm ON redevelopment_news (adm_cd, pub_date DESC);

-- 외부 API 하루 호출 수(무료 한도 보호용).
CREATE TABLE api_call_count (
    api     VARCHAR(40) NOT NULL,
    day     DATE        NOT NULL,
    calls   INTEGER     NOT NULL DEFAULT 0,
    PRIMARY KEY (api, day)
);
