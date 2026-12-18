package com.villainsight.trade.infra;

import com.villainsight.common.config.AppProperties;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * 공공데이터포털 GET 호출. 인증키의 '+', '/', '=' 가 깨지지 않도록 쿼리를 직접 인코딩한다.
 */
@Component
public class PublicDataHttp {

    private final AppProperties properties;
    private final RestClient restClient;

    public PublicDataHttp(AppProperties properties) {
        this.properties = properties;
        var factory = new JdkClientHttpRequestFactory();
        factory.setReadTimeout(Duration.ofSeconds(30));
        this.restClient = RestClient.builder().requestFactory(factory).build();
    }

    public String get(String path, Map<String, String> params) {
        return get(properties.publicData().baseUrl(), path, params);
    }

    /** 공공데이터포털 키를 쓰지만 호스트가 다른 API(예: 온비드)용. */
    public String get(String baseUrl, String path, Map<String, String> params) {
        if (!properties.publicData().hasKey()) {
            throw new PublicDataApiException("DATA_GO_KR_SERVICE_KEY 가 비어 있습니다 (.env 확인)");
        }
        String query = params.entrySet().stream()
                .map(e -> e.getKey() + "=" + encode(e.getValue()))
                .collect(Collectors.joining("&"));
        URI uri = URI.create(baseUrl + path
                + "?serviceKey=" + encode(properties.publicData().serviceKey()) + "&" + query);
        return restClient.get().uri(uri).retrieve().body(String.class);
    }

    private static String encode(String v) {
        return URLEncoder.encode(v, StandardCharsets.UTF_8);
    }
}
