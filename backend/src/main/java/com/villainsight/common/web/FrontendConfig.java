package com.villainsight.common.web;

import com.villainsight.common.config.AppProperties;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.resource.PathResourceResolver;

/**
 * 빌드한 화면(frontend/dist)을 백엔드가 같이 내보낸다. /map 같은 화면 주소는 index.html 로 돌려
 * 브라우저 라우터가 처리하게 한다. dist 가 없으면(개발 중 vite 사용) 아무것도 등록하지 않는다.
 */
@Slf4j
@Configuration
@RequiredArgsConstructor
public class FrontendConfig implements WebMvcConfigurer {

    private final AppProperties properties;

    /** 첫 화면("/")은 리소스 경로 해석을 거치지 않아 따로 index.html 로 넘긴다. */
    @Override
    public void addViewControllers(ViewControllerRegistry registry) {
        if (distDir() != null) {
            registry.addViewController("/").setViewName("forward:/index.html");
        }
    }

    private Path distDir() {
        Path dist = Path.of(properties.web().frontendDist()).toAbsolutePath().normalize();
        return Files.isRegularFile(dist.resolve("index.html")) ? dist : null;
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        Path dist = distDir();
        if (dist == null) {
            return;
        }
        log.info("화면 파일 제공: {}", dist);
        Resource index = new FileSystemResource(dist.resolve("index.html"));
        // 빌드 파일은 이름에 해시가 붙어 오래 캐시해도 되고, index.html 은 새 빌드를 바로 받도록 캐시하지 않는다.
        registry.addResourceHandler("/assets/**")
                .addResourceLocations(dist.resolve("assets").toUri().toString())
                .setCacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic());
        registry.addResourceHandler("/**")
                .addResourceLocations(dist.toUri().toString())
                .setCacheControl(CacheControl.noCache())
                .resourceChain(true)
                .addResolver(new PathResourceResolver() {
                    @Override
                    protected Resource getResource(String path, Resource location) throws IOException {
                        Resource found = super.getResource(path, location);
                        if (found != null) {
                            return found;
                        }
                        // API·문서 주소는 화면으로 돌리지 않는다(없는 API 는 404 그대로).
                        boolean server = path.startsWith("api/") || path.startsWith("v3/")
                                || path.startsWith("swagger-ui") || path.startsWith("actuator");
                        return server ? null : index;
                    }
                });
    }
}
