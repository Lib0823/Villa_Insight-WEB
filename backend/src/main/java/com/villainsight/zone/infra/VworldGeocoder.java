package com.villainsight.zone.infra;

import com.villainsight.common.config.AppProperties;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 브이월드 주소 → 좌표 API (https://api.vworld.kr/req/address, request=getcoord, type=parcel).
 * 정비구역의 대표 지번("하왕십리동 890번지 일대")을 좌표로 바꾼다. 2D 데이터 API 와 같은 키를 쓴다.
 */
@Slf4j
@Component
public class VworldGeocoder {

    private static final String URL = "https://api.vworld.kr/req/address";
    /** "○○동 123-4번지 일대" → "○○동 123-4". 구 이름이 있으면 같이 남긴다. */
    private static final Pattern PARCEL = Pattern.compile(
            "((?:[가-힣]+구\\s*)?[가-힣0-9.]+(?:동|가|로)\\d*가?)\\s*(산?\\s*\\d+(?:-\\d+)?)");

    private final AppProperties.Vworld config;
    private final JsonMapper mapper;
    private final RestClient restClient;

    public VworldGeocoder(AppProperties properties, JsonMapper mapper) {
        this.config = properties.vworld();
        this.mapper = mapper;
        var factory = new JdkClientHttpRequestFactory();
        factory.setReadTimeout(Duration.ofSeconds(20));
        this.restClient = RestClient.builder().requestFactory(factory).build();
    }

    public boolean available() {
        return config.hasKey();
    }

    /** [경도, 위도]. 못 찾으면 빈 값. */
    public Optional<double[]> locate(String location) {
        Optional<String> parcel = parcelAddress(location);
        if (parcel.isEmpty() || !available()) {
            return Optional.empty();
        }
        String query = "service=address&request=getcoord&version=2.0&crs=epsg:4326&type=parcel&refine=true"
                + "&simple=true&format=json&key=" + enc(config.apiKey()) + "&address="
                + enc("서울특별시 " + parcel.get());
        try {
            String body = restClient.get().uri(URI.create(URL + "?" + query)).retrieve().body(String.class);
            return point(mapper.readTree(body));
        } catch (RuntimeException e) {
            log.debug("지번 좌표 변환 실패 {}: {}", location, e.getMessage());
            return Optional.empty();
        }
    }

    static Optional<double[]> point(JsonNode root) {
        JsonNode response = root.path("response");
        if (!"OK".equals(response.path("status").asString(""))) {
            return Optional.empty();
        }
        JsonNode p = response.path("result").path("point");
        try {
            return Optional.of(new double[] {Double.parseDouble(p.path("x").asString()),
                    Double.parseDouble(p.path("y").asString())});
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
    }

    static Optional<String> parcelAddress(String location) {
        if (location == null) {
            return Optional.empty();
        }
        Matcher m = PARCEL.matcher(location.replace("번지", " "));
        return m.find() ? Optional.of((m.group(1) + " " + m.group(2)).replaceAll("\\s+", " ").trim())
                : Optional.empty();
    }

    private static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }
}
