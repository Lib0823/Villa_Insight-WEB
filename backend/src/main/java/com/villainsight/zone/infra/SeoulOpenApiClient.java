package com.villainsight.zone.infra;

import com.villainsight.common.config.AppProperties;
import com.villainsight.trade.infra.PublicDataApiException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 서울 열린데이터광장 Open API. 주소 형식은 {base}/{key}/json/{서비스}/{시작}/{끝}/ 이고 한 번에 최대 1000건이다.
 * 정상은 RESULT.CODE INFO-000, 데이터 없음은 INFO-200.
 */
@Component
public class SeoulOpenApiClient {

    static final int MAX_PAGE = 1000;

    private final AppProperties.SeoulOpenApi config;
    private final JsonMapper mapper;
    private final RestClient restClient;

    public SeoulOpenApiClient(AppProperties properties, JsonMapper mapper) {
        this.config = properties.seoul();
        this.mapper = mapper;
        var factory = new JdkClientHttpRequestFactory();
        factory.setReadTimeout(Duration.ofSeconds(60));
        this.restClient = RestClient.builder().requestFactory(factory).build();
    }

    public boolean available() {
        return config.hasKey();
    }

    /** 앞에서부터 limit 건. limit 가 0 이하이면 전부. */
    public List<JsonNode> rows(String service, int limit) {
        return rows(service, limit, "");
    }

    /** suffix 는 페이지 범위 뒤에 붙는 서비스별 인자(예: 날짜 "20261210/"). */
    public List<JsonNode> rows(String service, int limit, String suffix) {
        List<JsonNode> rows = new ArrayList<>();
        int start = 1;
        while (true) {
            int end = start + MAX_PAGE - 1;
            if (limit > 0) {
                end = Math.min(end, limit);
            }
            String body = restClient.get()
                    .uri("%s/%s/json/%s/%d/%d/%s".formatted(config.baseUrl(), config.apiKey(), service, start, end, suffix))
                    .retrieve().body(String.class);
            Page page = parse(service, body);
            rows.addAll(page.rows());
            if (page.rows().isEmpty() || end >= page.total() || (limit > 0 && end >= limit)) {
                return rows;
            }
            start = end + 1;
        }
    }

    Page parse(String service, String body) {
        JsonNode root = mapper.readTree(body);
        JsonNode block = root.path(service);
        JsonNode result = block.isMissingNode() ? root.path("RESULT") : block.path("RESULT");
        String code = result.path("CODE").asString("");
        if ("INFO-200".equals(code)) {
            return new Page(0, List.of());
        }
        if (!"INFO-000".equals(code)) {
            throw new PublicDataApiException("서울 Open API " + service + " 오류: " + code + " "
                    + result.path("MESSAGE").asString(""));
        }
        List<JsonNode> rows = new ArrayList<>();
        block.path("row").forEach(rows::add);
        return new Page(block.path("list_total_count").asInt(0), rows);
    }

    record Page(int total, List<JsonNode> rows) {
    }
}
