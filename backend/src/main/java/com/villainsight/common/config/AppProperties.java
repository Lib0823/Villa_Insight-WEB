package com.villainsight.common.config;

import java.util.Arrays;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 애플리케이션 설정 (application.yml 의 app.*).
 */
@ConfigurationProperties(prefix = "app")
public record AppProperties(
        DataMode dataMode,
        Elasticsearch elasticsearch,
        PublicData publicData,
        Kakao kakao,
        Vworld vworld,
        SeoulOpenApi seoul,
        Collect collect,
        Boundary boundary,
        Sample sample,
        Analysis analysis) {

    /** sample: 키 없이 샘플 데이터로 동작, live: 공공 API 호출. */
    public enum DataMode {
        SAMPLE, LIVE
    }

    public boolean isSampleMode() {
        return dataMode == DataMode.SAMPLE;
    }

    public record Elasticsearch(String url) {
    }

    public record PublicData(String serviceKey, String baseUrl, int pageSize) {

        public boolean hasKey() {
            return serviceKey != null && !serviceKey.isBlank();
        }
    }

    public record Kakao(String restApiKey) {
    }

    /** 브이월드 2D 데이터 API (용도지역·지구 등 구역 경계). domain 은 키 발급 때 등록한 URL. */
    public record Vworld(String apiKey, String domain, String baseUrl, int pageSize, String zoneCron) {

        public boolean hasKey() {
            return apiKey != null && !apiKey.isBlank();
        }
    }

    /**
     * 서울 열린데이터광장 Open API. 정비사업 현황(upisRebuild)과 고시공고(tvvWcmBoardB0277New).
     * noticeScan: 한 번에 훑는 최근 고시·공고 수, rebuildSinceYear: 이 해 이후 결정된 정비구역만 지도에 올린다.
     */
    public record SeoulOpenApi(String apiKey, String baseUrl, int noticeScan, int rebuildSinceYear, String noticeCron) {

        public boolean hasKey() {
            return apiKey != null && !apiKey.isBlank();
        }
    }

    public record Collect(String lawdCodes, int monthsBack, String dailyCron, String hourlyCron, String scoreCron) {

        /** 수집 대상 시군구 코드. 비어 있으면 서울 25개 구. */
        public List<String> lawdCodeList() {
            if (lawdCodes == null || lawdCodes.isBlank()) {
                return SeoulDistricts.CODES;
            }
            return Arrays.stream(lawdCodes.split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList();
        }
    }

    public record Boundary(String geojsonPath) {
    }

    public record Sample(String sidoCodes, long seed) {

        public List<String> sidoCodeList() {
            return Arrays.stream(sidoCodes.split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList();
        }
    }

    public record Analysis(double rentConversionRate, double officialPriceRealization) {
    }
}
