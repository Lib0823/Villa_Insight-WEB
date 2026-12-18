package com.villainsight.common.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    OpenAPI villaInsightOpenApi() {
        return new OpenAPI().info(new Info()
                .title("Villa Insight API")
                .description("빌라 투자 대시보드: 지도, 매물 분석, 내 관심, 세금·규제")
                .version("v1"));
    }
}
