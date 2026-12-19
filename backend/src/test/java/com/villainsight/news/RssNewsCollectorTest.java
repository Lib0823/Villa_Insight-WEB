package com.villainsight.news;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class RssNewsCollectorTest {

    @Test
    void CDATA_항목을_읽고_동_기사만_고른다() {
        String xml = """
                <?xml version="1.0" encoding="UTF-8"?>
                <rss version="2.0"><channel>
                <item><title><![CDATA[관악구 인헌동 재개발 후보지 신청]]></title>
                <link><![CDATA[https://news.example/a]]></link>
                <pubDate>Sat, 19 Dec 2026 17:39:36 +0900</pubDate></item>
                <item><title><![CDATA[부고]]></title><link>https://news.example/b</link>
                <pubDate>Sat, 19 Dec 2026 17:39:36 +0900</pubDate></item>
                </channel></rss>
                """;
        var items = RssNewsCollector.parse(xml);
        assertThat(items).hasSize(2);
        assertThat(items.getFirst().link()).isEqualTo("https://news.example/a");
        var news = RedevelopmentNewsCollector.toNews(items.getFirst().title(), items.getFirst().description(),
                items.getFirst().link(), items.getFirst().pubDate(), "인헌동");
        assertThat(news).isPresent();
        assertThat(news.get().stage()).isEqualTo("후보지");
    }
}
