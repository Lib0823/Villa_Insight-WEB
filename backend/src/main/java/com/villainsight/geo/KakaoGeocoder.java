package com.villainsight.geo;

import com.villainsight.common.config.AppProperties;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Optional;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 카카오 로컬 주소 검색(https://dapi.kakao.com/v2/local/search/address.json). 지번·도로명 주소를 좌표로 바꾼다.
 * 브이월드 주소 API 대신 쓴다. 헤더 Authorization: KakaoAK {REST API 키}.
 */
@Slf4j
@Component
public class KakaoGeocoder {

    static final String URL = "https://dapi.kakao.com/v2/local/search/address.json";
    static final String KEYWORD_URL = "https://dapi.kakao.com/v2/local/search/keyword.json";

    private final AppProperties.Kakao config;
    private final JsonMapper mapper;
    private final RestClient restClient;

    public KakaoGeocoder(AppProperties properties, JsonMapper mapper) {
        this.config = properties.kakao();
        this.mapper = mapper;
        var factory = new JdkClientHttpRequestFactory();
        factory.setReadTimeout(Duration.ofSeconds(10));
        this.restClient = RestClient.builder().requestFactory(factory).build();
    }

    public boolean available() {
        return config != null && config.hasKey();
    }

    /** 좌표와 카카오가 알려준 행정동 코드. */
    public record Point(double lng, double lat, String hCode) {
    }

    /** 못 찾으면 빈 값. 키 오류(401·403)는 예외로 올려 수집을 멈춘다. */
    public Optional<Point> locate(String address) {
        return search(URL + "?analyze_type=exact&size=1&query=", address);
    }

    /** 장소 이름 검색(예: "용산구 용문시장"). 첫 결과의 좌표. */
    public Optional<Point> place(String keyword) {
        return search(KEYWORD_URL + "?size=1&query=", keyword);
    }

    private Optional<Point> search(String prefix, String address) {
        if (!available() || address == null || address.isBlank()) {
            return Optional.empty();
        }
        URI uri = URI.create(prefix + URLEncoder.encode(address.trim(), StandardCharsets.UTF_8));
        try {
            String body = restClient.get().uri(uri).header("Authorization", "KakaoAK " + config.restApiKey())
                    .retrieve().body(String.class);
            return parse(mapper, body);
        } catch (RestClientResponseException e) {
            if (e.getStatusCode().value() == 401 || e.getStatusCode().value() == 403) {
                throw new IllegalStateException("카카오 REST API 키 오류(" + e.getStatusCode().value()
                        + "). 키와 카카오맵 사용 설정을 확인하세요: " + e.getResponseBodyAsString());
            }
            log.debug("카카오 주소 검색 실패 {}: {}", address, e.getMessage());
            return Optional.empty();
        }
    }

    static Optional<Point> parse(JsonMapper mapper, String body) {
        JsonNode doc = mapper.readTree(body).path("documents").path(0);
        if (doc.isMissingNode()) {
            return Optional.empty();
        }
        try {
            double x = Double.parseDouble(doc.path("x").asString(""));
            double y = Double.parseDouble(doc.path("y").asString(""));
            String hCode = doc.path("address").path("h_code").asString("");
            return Optional.of(new Point(x, y, hCode.isBlank() ? null : hCode));
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
    }
}
