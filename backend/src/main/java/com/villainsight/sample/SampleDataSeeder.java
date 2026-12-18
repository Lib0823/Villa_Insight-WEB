package com.villainsight.sample;

import com.villainsight.sample.SampleWorld.SampleBuilding;
import com.villainsight.sample.SampleWorld.SampleDong;
import com.villainsight.sample.SampleWorld.SampleUnit;
import java.sql.Date;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * 샘플 모드에서 실거래 외의 데이터(공시가, 건축물대장, 위치, 인구, 공급, 정비구역, 매물)를 채운다.
 * live 모드에서는 각 데이터의 파일 적재기(DatasetImportService)가 같은 테이블을 채운다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SampleDataSeeder {

    private static final DateTimeFormatter YM = DateTimeFormatter.ofPattern("yyyyMM");
    private static final String[] ZONE_STAGES = {"정비구역지정", "추진위원회", "조합설립인가", "사업시행인가", "관리처분인가"};
    private static final String[] ZONE_TYPES = {"재개발", "모아타운", "신속통합기획", "재건축"};

    private final SampleWorld world;
    private final JdbcTemplate jdbc;

    public boolean isSeeded() {
        Integer n = jdbc.queryForObject("SELECT count(*) FROM building", Integer.class);
        return n != null && n > 0;
    }

    @Transactional
    public void seed() {
        List<SampleDong> dongs = world.dongs();
        if (dongs.isEmpty()) {
            throw new IllegalStateException("샘플 대상 행정동이 없습니다. 경계를 먼저 적재하세요.");
        }
        seedBuildingsAndPrices(dongs);
        seedPopulation(dongs);
        seedPois(dongs);
        seedSupply(dongs);
        seedZones(dongs);
        seedListings(dongs);
        log.info("샘플 데이터 적재 완료: 행정동 {}곳", dongs.size());
    }

    private void seedBuildingsAndPrices(List<SampleDong> dongs) {
        List<Object[]> buildings = new ArrayList<>();
        List<Object[]> prices = new ArrayList<>();
        int year = LocalDate.now().getYear();
        for (SampleDong d : dongs) {
            for (SampleBuilding b : d.buildings()) {
                buildings.add(new Object[] {b.sggCd(), b.umdNm(), b.jibun(), b.admCd(), b.name(), b.mainUse(),
                    Date.valueOf(LocalDate.of(b.buildYear(), 3 + (b.jibun().hashCode() & 7), 15)),
                    b.groundFloors(), b.basement() ? 1 : 0, b.households(), b.parkingSpaces(), b.elevators(),
                    b.siteArea(), b.lat(), b.lng(), b.slopePercent(), b.floodHistory()});
                for (int y = year - 1; y <= year; y++) {
                    int monthsAgo = (year - y) * 12 + 8;
                    for (SampleUnit u : b.units()) {
                        double market = d.villaPpm2At(monthsAgo) * u.area() * (u.floor() < 0 ? 0.75 : 1);
                        long price = Math.round(market * b.officialRatio() / 10) * 100_000L;
                        prices.add(new Object[] {y, b.sggCd(), b.umdNm(), b.jibun(), b.name(), "", u.ho(),
                            u.area(), price});
                    }
                }
            }
        }
        jdbc.batchUpdate("""
                INSERT INTO building (sgg_cd, umd_nm, jibun, adm_cd, name, main_use, approval_date, ground_floors,
                  underground_floors, households, parking_spaces, elevators, site_area, lat, lng, slope_percent, flood_history)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) ON CONFLICT DO NOTHING
                """, buildings);
        jdbc.batchUpdate("""
                INSERT INTO official_price (base_year, sgg_cd, umd_nm, jibun, building_name, dong, ho, exclusive_area, price)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?) ON CONFLICT DO NOTHING
                """, prices);
    }

    private void seedPopulation(List<SampleDong> dongs) {
        List<Object[]> rows = new ArrayList<>();
        YearMonth now = YearMonth.now().minusMonths(1);
        for (SampleDong d : dongs) {
            Random rnd = rnd(d, "pop");
            int households = 6000 + rnd.nextInt(14000);
            double change = -0.04 + rnd.nextDouble() * 0.09;
            int past = (int) Math.round(households / (1 + change));
            double single = 0.25 + rnd.nextDouble() * 0.35;
            int moveIn = (int) (households * (0.12 + rnd.nextDouble() * 0.1));
            int moveOut = (int) (moveIn * (0.85 + rnd.nextDouble() * 0.3));
            rows.add(new Object[] {d.region().getAdmCd(), now.minusMonths(12).format(YM), (int) (past * 2.1), past,
                (int) (past * single * 0.98), null, null});
            rows.add(new Object[] {d.region().getAdmCd(), now.format(YM), (int) (households * 2.1), households,
                (int) (households * single), moveIn, moveOut});
        }
        jdbc.batchUpdate("""
                INSERT INTO region_population (adm_cd, base_ym, population, households, single_households, move_in, move_out)
                VALUES (?, ?, ?, ?, ?, ?, ?) ON CONFLICT DO NOTHING
                """, rows);
    }

    private void seedPois(List<SampleDong> dongs) {
        List<Object[]> rows = new ArrayList<>();
        int stationNo = 1;
        for (SampleDong d : dongs) {
            Random rnd = rnd(d, "poi");
            double lat = d.region().getCenterLat();
            double lng = d.region().getCenterLng();
            int stops = 3 + rnd.nextInt(6);
            for (int i = 0; i < stops; i++) {
                rows.add(new Object[] {"BUS_STOP", d.region().getAdmNm() + " 정류장 " + (i + 1),
                    lat + jitter(rnd, 0.006), lng + jitter(rnd, 0.007), 2 + rnd.nextInt(14), null, null});
            }
            if (rnd.nextDouble() < 0.45) {
                rows.add(new Object[] {"SUBWAY", "샘플역 " + stationNo++, lat + jitter(rnd, 0.008),
                    lng + jitter(rnd, 0.009), null, null, (1 + rnd.nextInt(9)) + "호선"});
            }
            if (rnd.nextDouble() < 0.25) {
                rows.add(new Object[] {"MART", d.region().getAdmNm() + " 마트", lat + jitter(rnd, 0.008),
                    lng + jitter(rnd, 0.009), null, 90 + rnd.nextDouble() * 20, null});
            }
            if (rnd.nextDouble() < 0.5) {
                rows.add(new Object[] {"SCHOOL", d.region().getAdmNm().replaceAll("[0-9]", "") + "초등학교",
                    lat + jitter(rnd, 0.006), lng + jitter(rnd, 0.007), null, null, null});
            }
        }
        jdbc.batchUpdate("""
                INSERT INTO poi (category, name, lat, lng, route_count, price_index, line_name)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """, rows);
    }

    private void seedSupply(List<SampleDong> dongs) {
        List<Object[]> rows = new ArrayList<>();
        for (SampleDong d : dongs) {
            Random rnd = rnd(d, "supply");
            if (rnd.nextDouble() < 0.3) {
                rows.add(new Object[] {d.region().getAdmNm() + " 신축 공동주택", 20 + rnd.nextInt(600),
                    YearMonth.now().plusMonths(rnd.nextInt(24)).format(YM),
                    d.region().getCenterLat() + jitter(rnd, 0.006), d.region().getCenterLng() + jitter(rnd, 0.007)});
            }
        }
        jdbc.batchUpdate("INSERT INTO supply_project (name, households, move_in_ym, lat, lng) VALUES (?, ?, ?, ?, ?)",
                rows);
    }

    private void seedZones(List<SampleDong> dongs) {
        List<Object[]> rows = new ArrayList<>();
        for (SampleDong d : dongs) {
            Random rnd = rnd(d, "zone");
            if (rnd.nextDouble() < 0.12) {
                String stage = ZONE_STAGES[rnd.nextInt(ZONE_STAGES.length)];
                String type = ZONE_TYPES[rnd.nextInt(ZONE_TYPES.length)];
                LocalDate baseDate = LocalDate.of(2019 + rnd.nextInt(6), 1 + rnd.nextInt(12), 1);
                rows.add(new Object[] {d.region().getAdmNm() + " " + type + "구역", type, stage, Date.valueOf(baseDate),
                    d.region().getCenterLng() + jitter(rnd, 0.003), d.region().getCenterLat() + jitter(rnd, 0.003),
                    250 + rnd.nextInt(350)});
            }
        }
        jdbc.batchUpdate("""
                INSERT INTO redevelopment_zone (name, zone_type, stage, rights_base_date, geom)
                VALUES (?, ?, ?, ?, ST_Multi(ST_Buffer(ST_SetSRID(ST_MakePoint(?, ?), 4326)::geography, ?)::geometry))
                """, rows);
    }

    private void seedListings(List<SampleDong> dongs) {
        List<Object[]> rows = new ArrayList<>();
        Random rnd = new Random(world.seed() ^ 77);
        for (int i = 0; i < 60; i++) {
            SampleDong d = dongs.get(rnd.nextInt(dongs.size()));
            SampleBuilding b = d.buildings().get(rnd.nextInt(d.buildings().size()));
            SampleUnit u = b.units().get(rnd.nextInt(b.units().size()));
            boolean onbid = i < 40;
            double market = d.villaPpm2() * u.area() * (u.floor() < 0 ? 0.75 : 1);
            long asking = Math.round(market * (onbid ? 0.7 + rnd.nextDouble() * 0.25 : 0.95 + rnd.nextDouble() * 0.2)
                    / 100) * 100;
            String source = onbid ? "ONBID" : "MANUAL";
            String title = (onbid ? "[공매] " : "") + d.region().getSggNm() + " " + b.umdNm() + " " + b.name() + " "
                    + u.ho() + "호";
            rows.add(new Object[] {source, "SAMPLE-" + source + "-" + i, title, b.sggCd(), b.umdNm(), b.admCd(),
                b.jibun(), d.region().getSidoNm() + " " + d.region().getSggNm() + " " + b.umdNm() + " " + b.jibun(),
                b.name(), u.area(), u.floor(), b.buildYear(), asking,
                onbid ? "https://www.onbid.co.kr" : null, b.lat(), b.lng(),
                onbid ? java.sql.Timestamp.valueOf(LocalDate.now().plusDays(3 + rnd.nextInt(20)).atTime(17, 0)) : null});
        }
        for (int i = 0; i < 6; i++) {
            SampleDong d = dongs.get(rnd.nextInt(dongs.size()));
            rows.add(new Object[] {"LH", "SAMPLE-LH-" + i, "[LH] " + d.region().getSggNm() + " 매입임대 매각 공고 " + (i + 1),
                d.region().getSggCd(), d.region().getAdmNm(), d.region().getAdmCd(), null,
                d.region().getFullNm(), null, null, null, null, null, "https://apply.lh.or.kr",
                d.region().getCenterLat(), d.region().getCenterLng(),
                java.sql.Timestamp.valueOf(LocalDate.now().plusDays(10 + rnd.nextInt(20)).atTime(18, 0))});
        }
        jdbc.batchUpdate("""
                INSERT INTO listing (source, external_id, title, sgg_cd, umd_nm, adm_cd, jibun, address, building_name,
                  exclusive_area, floor, build_year, asking_price, url, lat, lng, closes_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) ON CONFLICT DO NOTHING
                """, rows);
    }

    private Random rnd(SampleDong d, String salt) {
        return new Random(world.seed() ^ (d.region().getAdmCd() + salt).hashCode());
    }

    private static double jitter(Random rnd, double range) {
        return (rnd.nextDouble() - 0.5) * range;
    }
}
