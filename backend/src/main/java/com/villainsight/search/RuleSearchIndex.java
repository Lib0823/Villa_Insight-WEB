package com.villainsight.search;

import com.villainsight.common.config.AppProperties;
import com.villainsight.rule.domain.Rule;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Elasticsearch 규정 인덱스(한국어 nori 형태소). ES 는 언제든 다시 만들 수 있는 사본이라
 * 실패하면 호출자가 DB 검색으로 내려간다.
 */
@Slf4j
@Component
public class RuleSearchIndex {

    static final String INDEX = "rules";
    private static final String SETTINGS = """
            {
              "settings": {"analysis": {"analyzer": {"korean": {"type": "custom", "tokenizer": "nori_tokenizer",
                "filter": ["lowercase", "nori_part_of_speech"]}}}},
              "mappings": {"properties": {
                "title": {"type": "text", "analyzer": "korean"},
                "description": {"type": "text", "analyzer": "korean"},
                "tags": {"type": "text", "analyzer": "korean"},
                "stage": {"type": "keyword"}, "kind": {"type": "keyword"}}}
            }
            """;

    private final RestClient client;
    private final JsonMapper mapper;

    public RuleSearchIndex(AppProperties properties, JsonMapper mapper) {
        this.client = RestClient.builder().baseUrl(properties.elasticsearch().url()).build();
        this.mapper = mapper;
    }

    public void rebuild(List<Rule> rules) {
        try {
            client.delete().uri("/" + INDEX).retrieve().toBodilessEntity();
        } catch (RuntimeException ignored) {
            // 인덱스가 없으면 404
        }
        client.put().uri("/" + INDEX).contentType(MediaType.APPLICATION_JSON).body(utf8(SETTINGS)).retrieve()
                .toBodilessEntity();
        StringBuilder bulk = new StringBuilder();
        for (Rule r : rules) {
            bulk.append("{\"index\":{\"_id\":\"").append(r.getId()).append("\"}}\n");
            Map<String, Object> doc = new LinkedHashMap<>();
            doc.put("title", r.getTitle());
            doc.put("description", r.getDescription());
            doc.put("tags", r.getTags());
            doc.put("stage", r.getStage());
            doc.put("kind", r.getKind());
            bulk.append(mapper.writeValueAsString(doc)).append('\n');
        }
        client.post().uri("/" + INDEX + "/_bulk?refresh=true").contentType(MediaType.parseMediaType("application/x-ndjson; charset=UTF-8"))
                .body(utf8(bulk.toString())).retrieve().toBodilessEntity();
        log.info("ES 규정 인덱스 {}건 재생성", rules.size());
    }

    /** 검색어에 맞는 규정 id (점수 순). */
    public List<Long> search(String q) {
        String body = mapper.writeValueAsString(Map.of("size", 50, "query", Map.of("multi_match", Map.of(
                "query", q, "fields", List.of("title^3", "tags^2", "description")))));
        String response = client.post().uri("/" + INDEX + "/_search").contentType(MediaType.APPLICATION_JSON)
                .body(utf8(body)).retrieve().body(String.class);
        List<Long> ids = new ArrayList<>();
        for (JsonNode hit : mapper.readTree(response).path("hits").path("hits")) {
            ids.add(Long.parseLong(hit.path("_id").asString()));
        }
        return ids;
    }

    private static byte[] utf8(String s) {
        return s.getBytes(java.nio.charset.StandardCharsets.UTF_8);
    }
}
