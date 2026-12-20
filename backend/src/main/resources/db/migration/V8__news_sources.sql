-- 재개발 소식 출처(NEWS, BLOG, CAFE, RSS)와 동·출처별 마지막 검색 시각(하루 상한 안에서 돌아가며 검색).
ALTER TABLE redevelopment_news ADD COLUMN source VARCHAR(10) NOT NULL DEFAULT 'NEWS';

CREATE TABLE news_search_state (
    adm_cd      VARCHAR(10) NOT NULL REFERENCES region (adm_cd),
    source      VARCHAR(10) NOT NULL,
    searched_at TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (adm_cd, source)
);
