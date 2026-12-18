package com.villainsight.score.application;

import com.villainsight.common.config.CacheConfig;
import com.villainsight.common.json.Json;
import com.villainsight.ingest.IngestResult;
import com.villainsight.region.domain.Region;
import com.villainsight.region.domain.RegionRepository;
import com.villainsight.score.application.MetricQueries.TradeSummary;
import com.villainsight.score.domain.Metric;
import com.villainsight.score.domain.MetricValue;
import com.villainsight.score.domain.Penalty;
import com.villainsight.score.domain.ScoreCard;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 동 점수 재계산. 매일(실거래 적재 뒤) 돈다. 원값·점수·상단 통계를 저장한다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ScoreService {

    private static final double REDEVELOPMENT_AREA_RATIO = 0.3;
    private static final double ALREADY_RISEN_TOP = 0.9;

    private final MetricQueries queries;
    private final ScoreCalculator calculator;
    private final RegionRepository regionRepository;
    private final JdbcTemplate jdbc;
    private final Json json;

    @Transactional
    @CacheEvict(cacheNames = CacheConfig.MAP_SCORES, allEntries = true)
    public IngestResult recompute() {
        Map<String, TradeSummary> trades = queries.tradeSummaries();
        Map<String, Region> regions = regionRepository.findAllById(trades.keySet()).stream()
                .collect(Collectors.toMap(Region::getAdmCd, r -> r));
        Map<String, String> sidoByAdm = new HashMap<>();
        regions.values().forEach(r -> sidoByAdm.put(r.getAdmCd(), r.getSidoCd()));

        Map<Metric, Map<String, MetricValue>> values = queries.computeAll(trades, queries.neighbors());
        Map<String, List<Penalty>> penalties = penalties(trades, sidoByAdm);
        List<ScoreCard> cards = calculator.calculate(sidoByAdm, values, penalties);

        saveMetrics(values, cards, sidoByAdm);
        saveScores(cards, sidoByAdm);
        saveStats(trades);
        log.info("동 점수 재계산: {}곳", cards.size());
        return IngestResult.of(trades.size(), cards.size());
    }

    private Map<String, List<Penalty>> penalties(Map<String, TradeSummary> trades, Map<String, String> sidoByAdm) {
        Map<String, List<Penalty>> result = new HashMap<>();
        queries.lateStageZoneRatio().forEach((adm, ratio) -> {
            if (ratio >= REDEVELOPMENT_AREA_RATIO && sidoByAdm.containsKey(adm)) {
                result.computeIfAbsent(adm, k -> new ArrayList<>()).add(Penalty.REDEVELOPMENT);
            }
        });
        Map<String, Map<String, Double>> growthBySido = new HashMap<>();
        trades.forEach((adm, t) -> {
            if (t.villaPpm2() != null && t.villaPpm2Prev() != null && t.villaCount() >= Metric.MIN_SAMPLE
                    && sidoByAdm.containsKey(adm)) {
                growthBySido.computeIfAbsent(sidoByAdm.get(adm), k -> new HashMap<>())
                        .put(adm, t.villaPpm2() / t.villaPpm2Prev() - 1);
            }
        });
        growthBySido.values().forEach(group -> {
            List<Double> sorted = group.values().stream().sorted().toList();
            if (sorted.size() < 10) {
                return;
            }
            double threshold = sorted.get((int) Math.floor(sorted.size() * ALREADY_RISEN_TOP));
            group.forEach((adm, g) -> {
                if (g >= threshold) {
                    result.computeIfAbsent(adm, k -> new ArrayList<>()).add(Penalty.ALREADY_RISEN);
                }
            });
        });
        return result;
    }

    private void saveMetrics(Map<Metric, Map<String, MetricValue>> values, List<ScoreCard> cards,
                             Map<String, String> sidoByAdm) {
        Map<String, ScoreCard> byAdm = cards.stream().collect(Collectors.toMap(ScoreCard::admCd, c -> c));
        jdbc.update("DELETE FROM region_metric");
        List<Object[]> rows = new ArrayList<>();
        for (String adm : sidoByAdm.keySet()) {
            ScoreCard card = byAdm.get(adm);
            for (Metric metric : Metric.values()) {
                MetricValue v = values.getOrDefault(metric, Map.of()).get(adm);
                Double score = card == null ? null : card.itemScores().get(metric);
                rows.add(new Object[] {adm, metric.name(), v == null ? null : v.raw(),
                    v == null ? null : v.sampleSize(), score});
            }
        }
        jdbc.batchUpdate("INSERT INTO region_metric (adm_cd, metric, raw_value, sample_size, score) VALUES (?, ?, ?, ?, ?)",
                rows);
    }

    private void saveScores(List<ScoreCard> cards, Map<String, String> sidoByAdm) {
        Map<String, Integer> ranks = new HashMap<>();
        cards.stream().collect(Collectors.groupingBy(c -> sidoByAdm.get(c.admCd()))).values().forEach(group -> {
            group.sort(Comparator.comparingDouble(ScoreCard::total).reversed());
            for (int i = 0; i < group.size(); i++) {
                ranks.put(group.get(i).admCd(), i + 1);
            }
        });
        jdbc.update("DELETE FROM region_score");
        List<Object[]> rows = cards.stream().map(c -> new Object[] {
            c.admCd(), c.total(),
            c.groupScores().get(com.villainsight.score.domain.MetricGroup.PRICE),
            c.groupScores().get(com.villainsight.score.domain.MetricGroup.RENTAL),
            c.groupScores().get(com.villainsight.score.domain.MetricGroup.LOCATION),
            c.groupScores().get(com.villainsight.score.domain.MetricGroup.SUPPLY),
            c.penaltyPoints(), json.write(c.penalties()), ranks.get(c.admCd())
        }).toList();
        jdbc.batchUpdate("""
                INSERT INTO region_score (adm_cd, total, price_group, rental_group, location_group, supply_group,
                  penalty, penalty_reasons, rank_in_sido)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?::jsonb, ?)
                """, rows);
    }

    private void saveStats(Map<String, TradeSummary> trades) {
        Map<String, MetricValue> ratios = queries.publicPriceRatio();
        Map<String, Integer> zones = queries.zoneCounts();
        Map<String, Integer> listings = queries.listingCounts();
        jdbc.update("DELETE FROM region_stat");
        List<Object[]> rows = new ArrayList<>();
        trades.forEach((adm, t) -> {
            MetricValue ratio = ratios.get(adm);
            Double change = t.villaPpm2() != null && t.villaPpm2Prev() != null
                    ? (t.villaPpm2() / t.villaPpm2Prev() - 1) * 100 : null;
            rows.add(new Object[] {adm, t.medianPrice() == null ? null : Math.round(t.medianPrice()),
                ratio == null ? null : ratio.raw(), listings.getOrDefault(adm, 0), zones.getOrDefault(adm, 0), change});
        });
        jdbc.batchUpdate("""
                INSERT INTO region_stat (adm_cd, median_price, median_price_ratio, listing_count, zone_count, price_change_12m)
                VALUES (?, ?, ?, ?, ?, ?)
                """, rows);
    }
}
