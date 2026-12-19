package com.villainsight.common.config;

import com.villainsight.sample.SampleTradeClient;
import com.villainsight.sample.SampleWorld;
import com.villainsight.trade.infra.MolitTradeApiClient;
import com.villainsight.trade.infra.PublicDataHttp;
import com.villainsight.trade.infra.TradeSourceClient;
import com.villainsight.listing.source.LhNoticeAdapter;
import com.villainsight.listing.source.ListingSourceAdapter;
import com.villainsight.listing.source.OnbidListingAdapter;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.databind.json.JsonMapper;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** 데이터 모드(sample/live)에 따라 외부 데이터 클라이언트 구현을 고른다. */
@Slf4j
@Configuration
public class DataSourceClientConfig {

    @Bean
    TradeSourceClient tradeSourceClient(AppProperties properties, SampleWorld world, PublicDataHttp http) {
        if (properties.isSampleMode()) {
            log.info("데이터 모드: SAMPLE (샘플 실거래 생성)");
            return new SampleTradeClient(world);
        }
        log.info("데이터 모드: LIVE (국토부 실거래가 API)");
        return new MolitTradeApiClient(http, properties.publicData().pageSize());
    }

    /** 자동 매물 소스. sample 모드는 시드한 샘플 매물을 쓰므로 비어 있다. */
    @Bean
    List<ListingSourceAdapter> listingSourceAdapters(AppProperties properties, PublicDataHttp http, JsonMapper mapper) {
        if (properties.isSampleMode()) {
            return List.of();
        }
        return List.of(new OnbidListingAdapter(http, mapper, List.of("서울특별시")), new LhNoticeAdapter(http, mapper));
    }
}
