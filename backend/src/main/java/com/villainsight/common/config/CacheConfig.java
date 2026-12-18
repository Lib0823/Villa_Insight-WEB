package com.villainsight.common.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.Cache;
import org.springframework.cache.annotation.CachingConfigurer;
import org.springframework.cache.interceptor.CacheErrorHandler;
import org.springframework.context.annotation.Configuration;

/**
 * Redis 캐시는 사본이다. Redis 가 내려가도 원본(PostgreSQL)에서 바로 답하도록 오류를 삼킨다.
 */
@Slf4j
@Configuration
public class CacheConfig implements CachingConfigurer {

    public static final String MAP_BOUNDARIES = "mapBoundaries";
    public static final String MAP_SCORES = "mapScores";

    @Override
    public CacheErrorHandler errorHandler() {
        return new CacheErrorHandler() {
            @Override
            public void handleCacheGetError(RuntimeException e, Cache cache, Object key) {
                log.warn("cache get failed: {} {}", cache.getName(), e.getMessage());
            }

            @Override
            public void handleCachePutError(RuntimeException e, Cache cache, Object key, Object value) {
                log.warn("cache put failed: {} {}", cache.getName(), e.getMessage());
            }

            @Override
            public void handleCacheEvictError(RuntimeException e, Cache cache, Object key) {
                log.warn("cache evict failed: {} {}", cache.getName(), e.getMessage());
            }

            @Override
            public void handleCacheClearError(RuntimeException e, Cache cache) {
                log.warn("cache clear failed: {} {}", cache.getName(), e.getMessage());
            }
        };
    }
}
