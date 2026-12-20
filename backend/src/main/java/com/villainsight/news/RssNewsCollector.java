package com.villainsight.news;

import com.villainsight.ingest.IngestResult;
import com.villainsight.news.RedevelopmentNewsCollector.News;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import javax.xml.parsers.DocumentBuilderFactory;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/**
 * 키 없이 쓰는 보조 소스: 언론사가 구독용으로 내놓은 경제·부동산 RSS. 피드 전체를 하루 한 번 받아
 * 기사마다 서울 행정동 이름과 정비사업 단어가 함께 있는지 본다. 구글 뉴스 RSS 는 robots.txt 가 막고 있어 쓰지 않는다.
 * 저장은 네이버 뉴스와 같은 redevelopment_news.
 */
@Slf4j
@Component
public class RssNewsCollector {

    private final JdbcTemplate jdbc;
    private final com.villainsight.common.config.AppProperties properties;
    private final List<String> feeds;
    private final RestClient restClient;

    public RssNewsCollector(JdbcTemplate jdbc, com.villainsight.common.config.AppProperties properties,
                            @Value("${app.news.rss-feeds:https://www.yna.co.kr/rss/economy.xml,https://www.hankyung.com/feed/realestate}")
                            List<String> feeds) {
        this.jdbc = jdbc;
        this.properties = properties;
        this.feeds = feeds;
        var factory = new JdkClientHttpRequestFactory();
        factory.setReadTimeout(Duration.ofSeconds(15));
        this.restClient = RestClient.builder().requestFactory(factory).build();
    }

    public record Item(String title, String link, String description, String pubDate) {
    }

    record Dong(String admCd, String admNm) {
    }

    public IngestResult collect() {
        List<Dong> dongs = jdbc.query("SELECT adm_cd, adm_nm FROM region WHERE sido_cd = ANY (?)",
                (rs, i) -> new Dong(rs.getString(1), rs.getString(2)),
                (Object) properties.sample().sidoCodeList().toArray(String[]::new));
        int fetched = 0;
        int saved = 0;
        for (String feed : feeds) {
            List<Item> items;
            try {
                String xml = restClient.get().uri(feed).header("User-Agent", "VillaInsight/1.0 (RSS reader)")
                        .retrieve().body(String.class);
                items = parse(xml);
            } catch (RuntimeException e) {
                log.warn("RSS 읽기 실패 {}: {}", feed, e.getMessage());
                continue;
            }
            for (Item it : items) {
                fetched++;
                for (Dong d : dongs) {
                    Optional<News> news = RedevelopmentNewsCollector.toNews(it.title(), it.description(), it.link(),
                            it.pubDate(), d.admNm());
                    if (news.isPresent()) {
                        News n = news.get();
                        saved += jdbc.update("""
                                INSERT INTO redevelopment_news (adm_cd, title, link, description, stage, pub_date, source)
                                VALUES (?, ?, ?, ?, ?, ?, 'RSS') ON CONFLICT (adm_cd, link) DO NOTHING
                                """, d.admCd(), RedevelopmentNewsCollector.cut(n.title(), 300),
                                RedevelopmentNewsCollector.cut(n.link(), 500),
                                RedevelopmentNewsCollector.cut(n.description(), 1000), n.stage(),
                                Timestamp.from(n.pubDate().toInstant()));
                    }
                }
            }
        }
        log.info("RSS 재개발 소식: 기사 {}건 중 {}건 새로 저장", fetched, saved);
        return IngestResult.of(fetched, saved);
    }

    static List<Item> parse(String xml) {
        try {
            var factory = DocumentBuilderFactory.newInstance();
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setExpandEntityReferences(false);
            var doc = factory.newDocumentBuilder().parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
            NodeList nodes = doc.getElementsByTagName("item");
            List<Item> out = new ArrayList<>();
            for (int i = 0; i < nodes.getLength(); i++) {
                Element e = (Element) nodes.item(i);
                out.add(new Item(text(e, "title"), text(e, "link"), text(e, "description"), text(e, "pubDate")));
            }
            return out;
        } catch (Exception e) {
            throw new IllegalStateException("RSS 형식이 아닙니다: " + e.getMessage(), e);
        }
    }

    private static String text(Element e, String tag) {
        NodeList n = e.getElementsByTagName(tag);
        return n.getLength() == 0 ? "" : n.item(0).getTextContent().trim();
    }
}
