package com.villainsight.news;

import com.villainsight.common.config.AppProperties;
import com.villainsight.ingest.IngestResult;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 동별 재개발 추진 소식. 네이버 API 허브 뉴스·블로그·카페 검색으로 "{구} {동} 재개발"을 최신순으로 찾아,
 * 제목·요약에 동 이름과 정비사업 단어가 함께 있는 최근 1년 기사만 남긴다.
 * <p>
 * 요금 보호: api_call_count 로 하루 호출 수를 세어 naver.dailyLimit 에 닿으면 그날은 멈춘다(429도 즉시 멈춤).
 * 약관상 검색 API 결과를 AI 답변 생성에 쓰지 않도록 채팅 데이터에는 넣지 않는다.
 */
@Slf4j
@Component
public class RedevelopmentNewsCollector {

    static final String BASE = "https://naverapihub.apigw.ntruss.com/search/v1/";
    static final String API = "naver-news";
    private static final DateTimeFormatter RFC1123 = DateTimeFormatter.ofPattern("EEE, dd MMM yyyy HH:mm:ss Z",
            Locale.ENGLISH);
    /** 블로그·카페는 광고·생활글이 많아 제목에 동 이름과 이 단어가 있어야 한다. */
    private static final List<String> STRICT_WORDS = List.of("재개발", "재건축", "정비구역", "신속통합", "신통기획",
            "모아타운", "모아주택", "가로주택", "동의서", "동의율", "추진위", "조합설립", "후보지");

    /** 검색 출처. path 는 API 경로, 블로그·카페는 엄격 모드. */
    enum Source {
        NEWS("news", false), BLOG("blog", true), CAFE("cafearticle", true);

        final String path;
        final boolean strict;

        Source(String path, boolean strict) {
            this.path = path;
            this.strict = strict;
        }
    }

    private static final DateTimeFormatter YMD = DateTimeFormatter.BASIC_ISO_DATE;
    private static final List<String> WORDS = List.of("재개발", "재건축", "정비구역", "정비사업", "신속통합", "신통기획",
            "모아타운", "모아주택", "가로주택", "동의서", "추진위", "조합설립", "후보지");

    private final AppProperties properties;
    private final JdbcTemplate jdbc;
    private final JsonMapper mapper;
    private final RestClient restClient;

    public RedevelopmentNewsCollector(AppProperties properties, JdbcTemplate jdbc, JsonMapper mapper) {
        this.properties = properties;
        this.jdbc = jdbc;
        this.mapper = mapper;
        var factory = new JdkClientHttpRequestFactory();
        factory.setReadTimeout(Duration.ofSeconds(10));
        this.restClient = RestClient.builder().requestFactory(factory).build();
    }

    public boolean available() {
        return !properties.isSampleMode() && properties.naver() != null && properties.naver().hasKey();
    }

    public boolean hasData() {
        Integer n = jdbc.queryForObject("SELECT count(*) FROM redevelopment_news", Integer.class);
        return n != null && n > 0;
    }

    record Dong(String admCd, String sggNm, String admNm) {
    }

    public record News(String title, String link, String description, String stage, OffsetDateTime pubDate) {
    }

    record Task(Dong dong, Source source) {
    }

    /**
     * 동 × 출처(뉴스·블로그·카페)를 마지막 검색이 오래된 순으로 돈다. 하루 상한에 닿으면 나머지는 다음 실행으로 미룬다.
     */
    public IngestResult collect() {
        List<Task> tasks = jdbc.query("""
                SELECT r.adm_cd, r.sgg_nm, r.adm_nm, s.source FROM region r
                CROSS JOIN (VALUES ('NEWS'), ('BLOG'), ('CAFE')) AS s(source)
                LEFT JOIN news_search_state st ON st.adm_cd = r.adm_cd AND st.source = s.source
                WHERE r.sido_cd = ANY (?)
                ORDER BY st.searched_at NULLS FIRST, CASE s.source WHEN 'NEWS' THEN 0 WHEN 'BLOG' THEN 1 ELSE 2 END, r.adm_cd
                """, (rs, i) -> new Task(new Dong(rs.getString(1), rs.getString(2), rs.getString(3)),
                Source.valueOf(rs.getString(4))),
                (Object) properties.sample().sidoCodeList().toArray(String[]::new));
        int fetched = 0;
        int saved = 0;
        int calls = 0;
        for (Task t : tasks) {
            if (!reserveCall()) {
                log.info("네이버 검색 하루 상한({}) 도달, {}건은 다음에", properties.naver().dailyLimit(), tasks.size() - calls);
                break;
            }
            calls++;
            Dong d = t.dong();
            Optional<List<JsonNode>> items = search(t.source(), d.sggNm() + " " + baseName(d.admNm()) + " 재개발");
            if (items.isEmpty()) {
                break;
            }
            for (JsonNode it : items.get()) {
                fetched++;
                Optional<News> news = switch (t.source()) {
                    case NEWS -> toNews(it, baseName(d.admNm()));
                    case BLOG -> toCommunity(it, baseName(d.admNm()), it.path("postdate").asString(""));
                    case CAFE -> toCommunity(it, baseName(d.admNm()), null);
                };
                if (news.isPresent()) {
                    News n = news.get();
                    saved += jdbc.update("""
                            INSERT INTO redevelopment_news (adm_cd, title, link, description, stage, pub_date, source)
                            VALUES (?, ?, ?, ?, ?, ?, ?) ON CONFLICT (adm_cd, link) DO NOTHING
                            """, d.admCd(), cut(n.title(), 300), cut(n.link(), 500), cut(n.description(), 1000), n.stage(),
                            Timestamp.from(n.pubDate().toInstant()), t.source().name());
                }
            }
            jdbc.update("""
                    INSERT INTO news_search_state (adm_cd, source, searched_at) VALUES (?, ?, now())
                    ON CONFLICT (adm_cd, source) DO UPDATE SET searched_at = now()
                    """, d.admCd(), t.source().name());
        }
        jdbc.update("DELETE FROM redevelopment_news WHERE pub_date < now() - interval '2 years'");
        log.info("재개발 소식: 검색 {}회, 글 {}건 중 {}건 새로 저장", calls, fetched, saved);
        return IngestResult.of(fetched, saved);
    }

    /**
     * 블로그(postdate yyyyMMdd)·카페(날짜 없음, 수집 시각으로 둔다). 제목에 동 이름과 정비사업 단어가 모두 있어야 한다.
     */
    static Optional<News> toCommunity(JsonNode it, String admNm, String postdate) {
        String title = clean(it.path("title").asString(""));
        String core = admNm.replaceAll("(제?\\d+)?동$", "");
        boolean named = !core.isEmpty() && (title.contains(core + "동") || title.contains(admNm)
                || (core.length() >= 2 && java.util.regex.Pattern.compile(java.util.regex.Pattern.quote(core) + "\\d")
                        .matcher(title).find()));
        if (!named || STRICT_WORDS.stream().noneMatch(title::contains)) {
            return Optional.empty();
        }
        OffsetDateTime pub = OffsetDateTime.now();
        if (postdate != null && postdate.length() == 8) {
            try {
                pub = java.time.LocalDate.parse(postdate, YMD).atStartOfDay(java.time.ZoneId.of("Asia/Seoul"))
                        .toOffsetDateTime();
            } catch (RuntimeException e) {
                return Optional.empty();
            }
        }
        if (pub.isBefore(OffsetDateTime.now().minusYears(1))) {
            return Optional.empty();
        }
        String link = it.path("link").asString("");
        String desc = clean(it.path("description").asString(""));
        return link.isBlank() ? Optional.empty()
                : Optional.of(new News(title, link, desc, stageOf(title + " " + desc), pub));
    }

    /** 하루 호출 수를 하나 올린다. 상한이면 false. */
    boolean reserveCall() {
        // 상한이면 ON CONFLICT 의 WHERE 가 막아 행이 안 돌아온다(queryForObject 는 예외라 목록으로 받는다).
        List<Integer> calls = jdbc.queryForList("""
                INSERT INTO api_call_count (api, day, calls) VALUES (?, current_date, 1)
                ON CONFLICT (api, day) DO UPDATE SET calls = api_call_count.calls + 1
                WHERE api_call_count.calls < ?
                RETURNING calls
                """, Integer.class, API, properties.naver().dailyLimit());
        return !calls.isEmpty();
    }

    /** 빈 값이면 멈춰야 한다(한도·인증 오류). */
    private Optional<List<JsonNode>> search(Source source, String query) {
        URI uri = URI.create(BASE + source.path + "?display=30&start=1&sort=date&format=json&query="
                + URLEncoder.encode(query, StandardCharsets.UTF_8));
        try {
            String body = restClient.get().uri(uri)
                    .header("X-NCP-APIGW-API-KEY-ID", properties.naver().clientId())
                    .header("X-NCP-APIGW-API-KEY", properties.naver().clientSecret())
                    .retrieve().body(String.class);
            List<JsonNode> out = new ArrayList<>();
            mapper.readTree(body).path("items").forEach(out::add);
            return Optional.of(out);
        } catch (RestClientResponseException e) {
            int code = e.getStatusCode().value();
            if (code == 429 || code == 401 || code == 403) {
                log.warn("네이버 뉴스 검색 중단({}): {}", code, e.getResponseBodyAsString());
                return Optional.empty();
            }
            log.debug("네이버 뉴스 검색 실패 {}: {}", query, e.getMessage());
            return Optional.of(List.of());
        } catch (org.springframework.web.client.ResourceAccessException e) {
            // 연결 끊김·시간 초과(예: 맥 절전)는 그 검색만 건너뛰고 계속한다.
            log.debug("네이버 검색 연결 실패 {}: {}", query, e.getMessage());
            return Optional.of(List.of());
        }
    }

    /** "인헌동" → "인헌", "신림1동"·"봉천제1동" 처럼 숫자가 붙으면 숫자 앞까지. 검색어엔 원래 이름을 쓴다. */
    static String baseName(String admNm) {
        return admNm == null ? "" : admNm.trim();
    }

    static Optional<News> toNews(JsonNode it, String admNm) {
        String link = it.path("originallink").asString("");
        if (link.isBlank()) {
            link = it.path("link").asString("");
        }
        return toNews(it.path("title").asString(""), it.path("description").asString(""), link,
                it.path("pubDate").asString(""), admNm);
    }

    /** 제목·요약에 동 이름(숫자 뗀 "OO동")과 정비사업 단어가 함께 있고 최근 1년인 기사만. */
    static Optional<News> toNews(String rawTitle, String rawDesc, String link, String pubDate, String admNm) {
        String title = clean(rawTitle);
        String desc = clean(rawDesc == null ? "" : rawDesc);
        String text = title + " " + desc;
        String core = admNm.replaceAll("(제?\\d+)?동$", "");
        // "자양7구역", "압구정3구역"처럼 동 이름 뒤에 숫자가 붙는 구역 이름도 그 동으로 본다.
        boolean named = !core.isEmpty() && (text.contains(core + "동") || text.contains(admNm)
                || (core.length() >= 2 && java.util.regex.Pattern.compile(java.util.regex.Pattern.quote(core) + "\\d")
                        .matcher(text).find()));
        if (!named) {
            return Optional.empty();
        }
        if (WORDS.stream().noneMatch(text::contains)) {
            return Optional.empty();
        }
        OffsetDateTime pub;
        try {
            pub = OffsetDateTime.parse(pubDate.trim(), RFC1123);
        } catch (RuntimeException e) {
            return Optional.empty();
        }
        if (pub.isBefore(OffsetDateTime.now().minusYears(1)) || link == null || link.isBlank()) {
            return Optional.empty();
        }
        return Optional.of(new News(title, link.trim(), desc, stageOf(text), pub));
    }

    /** 기사에서 보이는 가장 앞선 단계. */
    static String stageOf(String text) {
        for (Map.Entry<String, String> e : List.of(
                Map.entry("조합설립", "조합 설립"), Map.entry("추진위", "추진위"), Map.entry("정비구역 지정", "구역 지정"),
                Map.entry("후보지", "후보지"), Map.entry("동의서", "주민 동의"), Map.entry("동의율", "주민 동의"),
                Map.entry("모아타운", "모아타운"), Map.entry("신속통합", "신통기획"), Map.entry("신통기획", "신통기획"))) {
            if (text.contains(e.getKey())) {
                return e.getValue();
            }
        }
        return "소식";
    }

    static String clean(String s) {
        return s.replaceAll("<[^>]+>", "").replace("&quot;", "\"").replace("&amp;", "&").replace("&lt;", "<")
                .replace("&gt;", ">").replace("&apos;", "'").replace("&#39;", "'").trim();
    }

    static String cut(String s, int max) {
        return s == null || s.length() <= max ? s : s.substring(0, max);
    }
}
