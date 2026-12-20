package com.villainsight.news;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class RedevelopmentNewsCollectorTest {

    private final JsonMapper mapper = JsonMapper.builder().build();

    private String item(String title, String desc, OffsetDateTime when) {
        String pub = when.format(DateTimeFormatter.ofPattern("EEE, dd MMM yyyy HH:mm:ss Z", Locale.ENGLISH));
        return """
                {"title":"%s","originallink":"https://news.example/1","link":"https://n.news.naver.com/1",
                 "description":"%s","pubDate":"%s"}""".formatted(title, desc, pub);
    }

    @Test
    void 동_이름과_정비사업_단어가_있는_최근_기사만_남긴다() {
        var ok = RedevelopmentNewsCollector.toNews(mapper.readTree(item("<b>인헌동</b> 재개발 동의서 징구 시작",
                "주민 동의율 30% 돌파", OffsetDateTime.now().minusDays(3))), "인헌동");
        assertThat(ok).isPresent();
        assertThat(ok.get().title()).isEqualTo("인헌동 재개발 동의서 징구 시작");
        assertThat(ok.get().stage()).isEqualTo("주민 동의");
        assertThat(ok.get().link()).isEqualTo("https://news.example/1");

        assertThat(RedevelopmentNewsCollector.toNews(mapper.readTree(item("봉천동 재개발", "",
                OffsetDateTime.now())), "인헌동")).isEmpty();
        assertThat(RedevelopmentNewsCollector.toNews(mapper.readTree(item("인헌동 맛집", "카페",
                OffsetDateTime.now())), "인헌동")).isEmpty();
        assertThat(RedevelopmentNewsCollector.toNews(mapper.readTree(item("인헌동 재개발", "",
                OffsetDateTime.now().minusYears(2))), "인헌동")).isEmpty();
    }

    @Test
    void 숫자_동은_숫자_앞까지_본다() {
        assertThat(RedevelopmentNewsCollector.toNews(mapper.readTree(item("신림동 모아타운 후보지 선정", "",
                OffsetDateTime.now())), "신림1동")).isPresent();
    }

    @Test
    void 구역_번호가_붙은_이름도_그_동으로_본다() {
        assertThat(RedevelopmentNewsCollector.toNews(mapper.readTree(item("광진구 자양7구역 최고 45층 재건축", "",
                OffsetDateTime.now())), "자양4동")).isPresent();
        assertThat(RedevelopmentNewsCollector.toNews(mapper.readTree(item("압구정3·목동8단지 재건축 탄력", "",
                OffsetDateTime.now())), "목1동")).isPresent();
    }

    @Test
    void 블로그는_제목에_동과_정비사업_단어가_있어야_한다() {
        String today = java.time.LocalDate.now().format(java.time.format.DateTimeFormatter.BASIC_ISO_DATE);
        var ad = mapper.readTree("""
                {"title":"관악구 이삿짐 정리 업체","link":"https://blog.example/1",
                 "description":"재개발 예정 주택 정리 인헌동, 봉천동","postdate":"%s"}""".formatted(today));
        assertThat(RedevelopmentNewsCollector.toCommunity(ad, "인헌동", today)).isEmpty();
        var real = mapper.readTree("""
                {"title":"인헌동 재개발 동의서 현황 정리","link":"https://blog.example/2","description":"","postdate":"%s"}"""
                .formatted(today));
        var n = RedevelopmentNewsCollector.toCommunity(real, "인헌동", today);
        assertThat(n).isPresent();
        assertThat(n.get().stage()).isEqualTo("주민 동의");
    }
}
