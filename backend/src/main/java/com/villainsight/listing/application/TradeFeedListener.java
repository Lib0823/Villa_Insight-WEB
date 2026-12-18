package com.villainsight.listing.application;

import com.villainsight.ingest.TradesCollectedEvent;
import com.villainsight.listing.domain.ListingSource;
import com.villainsight.listing.source.ListingDraft;
import com.villainsight.trade.domain.RealTrade;
import com.villainsight.trade.domain.RealTradeRepository;
import com.villainsight.trade.domain.TradeKind;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * 새로 들어온 연립다세대 매매 실거래를 '신규 실거래' 매물로 올린다(호가 아님, 참고용).
 * 계약일이 60일 넘은 거래는 올리지 않고, 90일 지난 피드는 닫는다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class TradeFeedListener {

    private static final int FEED_MAX_AGE_DAYS = 60;
    private static final int FEED_CLOSE_DAYS = 90;
    private static final int MAX_PER_RUN = 3000;

    private final RealTradeRepository tradeRepository;
    private final ListingService listingService;
    private final JdbcTemplate jdbc;

    @EventListener
    @org.springframework.core.annotation.Order(1)
    public void onTradesCollected(TradesCollectedEvent event) {
        LocalDate cutoff = LocalDate.now().minusDays(FEED_MAX_AGE_DAYS);
        List<RealTrade> trades = tradeRepository.findCreatedSince(TradeKind.VILLA_SALE, event.since(),
                PageRequest.of(0, MAX_PER_RUN));
        List<ListingDraft> drafts = trades.stream().filter(t -> t.getDealDate().isAfter(cutoff)).map(this::toDraft)
                .toList();
        int created = listingService.upsertDrafts(ListingSource.TRADE, drafts);
        int closed = jdbc.update("""
                UPDATE listing SET status = 'CLOSED', updated_at = now()
                WHERE source = 'TRADE' AND status = 'ACTIVE' AND created_at < now() - make_interval(days => ?)
                """, FEED_CLOSE_DAYS);
        log.info("신규 실거래 피드: {}건 추가, {}건 닫음", created, closed);
    }

    private ListingDraft toDraft(RealTrade t) {
        String area = t.getExclusiveArea().setScale(1, RoundingMode.HALF_UP).toPlainString();
        return ListingDraft.builder()
                .externalId(String.valueOf(t.getId()))
                .title("[실거래] " + t.getUmdNm() + " " + (t.getBuildingName() == null ? "" : t.getBuildingName() + " ")
                        + area + "㎡ " + t.getFloor() + "층 (" + t.getDealDate() + " 계약)")
                .sggCd(t.getSggCd()).umdNm(t.getUmdNm()).jibun(t.getJibun())
                .buildingName(t.getBuildingName()).exclusiveArea(t.getExclusiveArea()).floor(t.getFloor())
                .buildYear(t.getBuildYear()).askingPrice(t.getPrice())
                .url("https://rt.molit.go.kr")
                .build();
    }
}
