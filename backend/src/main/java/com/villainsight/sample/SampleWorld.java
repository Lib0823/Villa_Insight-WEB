package com.villainsight.sample;

import com.villainsight.common.config.AppProperties;
import com.villainsight.region.domain.Region;
import com.villainsight.region.domain.RegionRepository;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 키 없이 화면을 확인하기 위한 결정적 샘플 세계.
 * 같은 seed 면 항상 같은 동 특성·건물·실거래가 나오므로 다시 수집해도 중복키로 걸러진다.
 * 모든 값은 '샘플'이며 실제 시세가 아니다.
 */
@Component
@RequiredArgsConstructor
public class SampleWorld {

    /** 구별 빌라 ㎡당 매매가 기준(만 원). 동마다 ±25% 흔든다. */
    private static final Map<String, Integer> SGG_BASE_PPM2 = Map.ofEntries(
            Map.entry("11680", 1500), Map.entry("11650", 1400), Map.entry("11170", 1300),
            Map.entry("11710", 1100), Map.entry("11200", 1000), Map.entry("11440", 950),
            Map.entry("11215", 850), Map.entry("11740", 800), Map.entry("11590", 800),
            Map.entry("11560", 800), Map.entry("11110", 800), Map.entry("11140", 800),
            Map.entry("11470", 750), Map.entry("11410", 700), Map.entry("11290", 650),
            Map.entry("11230", 650), Map.entry("11380", 600), Map.entry("11500", 600),
            Map.entry("11620", 600), Map.entry("11530", 550), Map.entry("11260", 520),
            Map.entry("11545", 500), Map.entry("11350", 500), Map.entry("11320", 480),
            Map.entry("11305", 480));

    private static final String[] NAME_PREFIX = {"햇살", "그린", "한빛", "우성", "드림", "로얄", "청솔", "미래",
        "새솔", "은하", "하늘", "보람", "늘푸른", "다온", "해오름", "스카이"};
    private static final String[] NAME_SUFFIX = {"빌라", "하우스", "맨션", "타운", "빌", "캐슬", "팰리스"};

    private final RegionRepository regionRepository;
    private final AppProperties properties;
    private final AtomicReference<List<SampleDong>> dongs = new AtomicReference<>();

    public record SampleUnit(String ho, int floor, double area) {
    }

    public record SampleBuilding(
            String sggCd, String umdNm, String admCd, String jibun, String name, int buildYear,
            int households, int parkingSpaces, int elevators, int groundFloors, boolean basement,
            String mainUse, double siteArea, double lat, double lng, double slopePercent, boolean floodHistory,
            double officialRatio, List<SampleUnit> units) {
    }

    public record SampleDong(
            Region region, double villaPpm2, double aptMultiplier, double rentYield, double annualGrowth,
            double monthlyActivity, List<SampleBuilding> buildings) {

        /** monthsAgo 개월 전의 빌라 ㎡당 가격. */
        public double villaPpm2At(int monthsAgo) {
            return villaPpm2 / Math.pow(1 + annualGrowth, monthsAgo / 12.0);
        }
    }

    public List<SampleDong> dongs() {
        List<SampleDong> current = dongs.get();
        if (current == null || current.isEmpty()) {
            current = build();
            dongs.set(current);
        }
        return current;
    }

    public List<SampleDong> dongsInSgg(String sggCd) {
        return dongs().stream().filter(d -> d.region().getSggCd().equals(sggCd)).toList();
    }

    public void reset() {
        dongs.set(null);
    }

    public long seed() {
        return properties.sample().seed();
    }

    private List<SampleDong> build() {
        List<Region> regions = new ArrayList<>();
        for (String sido : properties.sample().sidoCodeList()) {
            regions.addAll(regionRepository.findBySidoCd(sido));
        }
        regions.sort((a, b) -> a.getAdmCd().compareTo(b.getAdmCd()));
        return Collections.unmodifiableList(regions.stream().map(this::buildDong).collect(Collectors.toList()));
    }

    private SampleDong buildDong(Region r) {
        Random rnd = new Random(seed() ^ r.getAdmCd().hashCode());
        double base = SGG_BASE_PPM2.getOrDefault(r.getSggCd(), 450);
        double ppm2 = base * (0.75 + rnd.nextDouble() * 0.5);
        double aptMultiplier = 1.5 + rnd.nextDouble() * 1.1;
        double rentYield = 0.032 + rnd.nextDouble() * 0.028;
        double growth = -0.03 + rnd.nextDouble() * 0.12;
        double activity = 1.5 + rnd.nextDouble() * 9;
        int buildingCount = 6 + rnd.nextInt(14);
        List<SampleBuilding> buildings = new ArrayList<>();
        for (int i = 0; i < buildingCount; i++) {
            buildings.add(buildBuilding(r, rnd, i));
        }
        return new SampleDong(r, ppm2, aptMultiplier, rentYield, growth, activity, List.copyOf(buildings));
    }

    private SampleBuilding buildBuilding(Region r, Random rnd, int index) {
        String jibun = (100 + rnd.nextInt(900)) + "-" + (1 + rnd.nextInt(40));
        String name = NAME_PREFIX[rnd.nextInt(NAME_PREFIX.length)] + NAME_SUFFIX[rnd.nextInt(NAME_SUFFIX.length)]
                + (index % 3 == 0 ? "" : " " + (1 + rnd.nextInt(3)) + "차");
        int buildYear = 1988 + rnd.nextInt(37);
        int groundFloors = buildYear > 2010 ? 5 + rnd.nextInt(2) : 3 + rnd.nextInt(3);
        boolean basement = buildYear < 2003 && rnd.nextDouble() < 0.45;
        int perFloor = 2 + rnd.nextInt(3);
        int households = groundFloors * perFloor + (basement ? perFloor : 0);
        int parking = (int) Math.round(households * (buildYear > 2010 ? 0.7 + rnd.nextDouble() * 0.4
                : 0.2 + rnd.nextDouble() * 0.5));
        int elevators = buildYear > 2012 && rnd.nextDouble() < 0.7 ? 1 : 0;
        String mainUse = rnd.nextDouble() < 0.05 ? "제2종근린생활시설" : (rnd.nextDouble() < 0.2 ? "연립주택" : "다세대주택");
        double baseArea = 30 + rnd.nextDouble() * 40;
        List<SampleUnit> units = new ArrayList<>();
        int startFloor = basement ? -1 : 1;
        for (int floor = startFloor; floor <= groundFloors; floor++) {
            if (floor == 0) {
                continue;
            }
            for (int k = 1; k <= perFloor; k++) {
                double area = Math.round((baseArea + (k - 1) * 4.5 + rnd.nextDouble() * 3) * 100) / 100.0;
                String ho = (floor < 0 ? "B" + (100 + k) : String.valueOf(floor * 100 + k));
                units.add(new SampleUnit(ho, floor, area));
            }
        }
        double siteArea = Math.round(units.stream().mapToDouble(SampleUnit::area).sum() / (1.4 + rnd.nextDouble()) * 100)
                / 100.0;
        double lat = r.getCenterLat() + (rnd.nextDouble() - 0.5) * 0.006;
        double lng = r.getCenterLng() + (rnd.nextDouble() - 0.5) * 0.007;
        double officialRatio = 0.5 + rnd.nextDouble() * 0.32;
        return new SampleBuilding(r.getSggCd(), r.getAdmNm(), r.getAdmCd(), jibun, name, buildYear, households,
                parking, elevators, groundFloors, basement, mainUse, siteArea, lat, lng,
                Math.round(rnd.nextDouble() * 120) / 10.0, basement && rnd.nextDouble() < 0.3, officialRatio,
                List.copyOf(units));
    }
}
