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
 * 동별 재개발 추진 소식. 네이버 API 허브 뉴스 검색으로 "{구} {동} 재개발"을 최신순으로 찾아,
 * 제목·요약에 동 이름과 정비사업 단어가 함께 있는 최근 1년 기사만 남긴다.
 * <p>
 * 요금 보호: api_call_count 로 하루 호출 수를 세어 naver.dailyLimit 에 닿으면 그날은 멈춘다(429도 즉시 멈춤).
 * 약관상 검색 API 결과를 AI 답변 생성에 쓰지 않도록 채팅 데이터에는 넣지 않는다.
 */
@Slf4j
@Component
public class RedevelopmentNewsCollector {

    static final String URL = "https://naverapihub.apigw.ntruss.com/search/v1/news";
    static final String API = "naver-news";
    private static final DateTimeFormatter RFC1123 = DateTimeFormatter.ofPattern("EEE, dd MMM yyyy HH:mm:ss Z",
            Locale.ENGLISH);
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

    /** 오래 안 본 동부터 돈다. 하루 상한에 닿으면 남은 동은 다음 실행으로 미룬다. */
    public IngestResult collect() {
        List<Dong> dongs = jdbc.query("""
                SELECT r.adm_cd, r.sgg_nm, r.adm_nm FROM region r
                LEFT JOIN (SELECT adm_cd, max(created_at) AS seen FROM redevelopment_news GROUP BY adm_cd) n
                  ON n.adm_cd = r.adm_cd
                WHERE r.sido_cd = ANY (?)
                ORDER BY n.seen NULLS FIRST, r.adm_cd
                """, (rs, i) -> new Dong(rs.getString(1), rs.getString(2), rs.getString(3)),
                (Object) properties.sample().sidoCodeList().toArray(String[]::new));
        int fetched = 0;
        int saved = 0;
        int calls = 0;
        for (Dong d : dongs) {
            if (!reserveCall()) {
                log.info("네이버 뉴스 하루 상한({}) 도달, {}개 동은 다음에", properties.naver().dailyLimit(), dongs.size() - calls);
                break;
            }
            calls++;
            Optional<List<JsonNode>> items = search(d.sggNm() + " " + baseName(d.admNm()) + " 재개발");
            if (items.isEmpty()) {
                break;
            }
            for (JsonNode it : items.get()) {
                fetched++;
                Optional<News> news = toNews(it, baseName(d.admNm()));
                if (news.isPresent()) {
                    News n = news.get();
                    saved += jdbc.update("""
                            INSERT INTO redevelopment_news (adm_cd, title, link, description, stage, pub_date)
                            VALUES (?, ?, ?, ?, ?, ?) ON CONFLICT (adm_cd, link) DO NOTHING
                            """, d.admCd(), cut(n.title(), 300), cut(n.link(), 500), cut(n.description(), 1000), n.stage(),
                            Timestamp.from(n.pubDate().toInstant()));
                }
            }
        }
        jdbc.update("DELETE FROM redevelopment_news WHERE pub_date < now() - interval '2 years'");
        log.info("재개발 소식: {}개 동 검색, 기사 {}건 중 {}건 새로 저장", calls, fetched, saved);
        return IngestResult.of(fetched, saved);
    }

    /** 하루 호출 수를 하나 올린다. 상한이면 false. */
    boolean reserveCall() {
        Integer calls = jdbc.queryForObject("""
                INSERT INTO api_call_count (api, day, calls) VALUES (?, current_date, 1)
                ON CONFLICT (api, day) DO UPDATE SET calls = api_call_count.calls + 1
                WHERE api_call_count.calls < ?
                RETURNING calls
                """, Integer.class, API, properties.naver().dailyLimit());
        return calls != null;
    }

    /** 빈 값이면 멈춰야 한다(한도·인증 오류). */
    private Optional<List<JsonNode>> search(String query) {
        URI uri = URI.create(URL + "?display=30&start=1&sort=date&format=json&query="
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
