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
        Naver naver,
        Vworld vworld,
        SeoulOpenApi seoul,
        Web web,
        Chat chat,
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

        public boolean hasKey() {
            return restApiKey != null && !restApiKey.isBlank();
        }
    }

    /**
     * 네이버 API 허브 검색 API(뉴스). dailyLimit 은 우리 쪽 하루 호출 상한으로, 무료 한도(25,000)보다 훨씬 낮게 둔다.
     */
    public record Naver(String clientId, String clientSecret, int dailyLimit) {

        public boolean hasKey() {
            return clientId != null && !clientId.isBlank() && clientSecret != null && !clientSecret.isBlank();
        }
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

    /**
     * 화면 배포와 접속 제한. frontendDist 에 빌드된 화면이 있으면 이 서버가 함께 내보낸다(한 주소로 외부 공개용).
     * authPassword 가 있으면 모든 요청에 HTTP Basic 로그인을 요구한다.
     */
    public record Web(String frontendDist, String authUser, String authPassword) {

        public boolean authEnabled() {
            return authPassword != null && !authPassword.isBlank();
        }
    }

    /**
     * 서비스 안 채팅. engine 이 claude-code 면 이 PC 의 Claude Code(사용자 계정)를 띄워 답한다. none 이면 끈다.
     * claudeCommand 를 비우면 PATH 와 흔한 설치 위치에서 찾는다. allowRemote 가 false 면 터널 등 외부에서 온 채팅은 막는다
     * (로그인을 켜 둔 경우는 허용).
     */
    public record Chat(String engine, String claudeCommand, String model, int maxTurns, int timeoutSeconds,
                       int maxConcurrent, boolean allowRemote) {

        public boolean enabled() {
            return "claude-code".equalsIgnoreCase(engine);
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

    /** geojsonPath: 행정동 경계. officialPriceZip: 국토부 공동주택 공시가격 파일(zip, 공공데이터포털 파일데이터). */
    public record Boundary(String geojsonPath, String officialPriceZip) {
    }

    public record Sample(String sidoCodes, long seed) {

        public List<String> sidoCodeList() {
            return Arrays.stream(sidoCodes.split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList();
        }
    }

    public record Analysis(double rentConversionRate, double officialPriceRealization) {
    }
}
