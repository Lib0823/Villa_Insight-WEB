package com.villainsight.listing.application;

import com.villainsight.common.json.Json;
import com.villainsight.common.web.NotFoundException;
import com.villainsight.listing.api.dto.ListingDtos.ExternalLink;
import com.villainsight.listing.api.dto.ListingDtos.ListingCreate;
import com.villainsight.listing.api.dto.ListingDtos.ListingItem;
import com.villainsight.listing.domain.Listing;
import com.villainsight.listing.domain.ListingRepository;
import com.villainsight.listing.domain.ListingSource;
import com.villainsight.listing.source.ListingDraft;
import com.villainsight.region.application.AddressParser;
import com.villainsight.region.application.RegionResolver;
import com.villainsight.region.domain.Region;
import com.villainsight.region.domain.RegionRepository;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ListingService {

    private final ListingRepository repository;
    private final AddressParser addressParser;
    private final com.villainsight.geo.KakaoGeocoder kakaoGeocoder;
    private final RegionResolver regionResolver;
    private final RegionRepository regionRepository;
    private final JdbcTemplate jdbc;
    private final Json json;

    @Transactional(readOnly = true)
    public List<ListingItem> search(String admCd, String sggCd, Collection<ListingSource> sources, Long maxPrice,
                                    int limit) {
        Collection<ListingSource> s = sources == null || sources.isEmpty() ? Arrays.asList(ListingSource.values())
                : sources;
        Set<String> watched = watchedIds();
        return repository.search(admCd, sggCd, s, maxPrice, PageRequest.of(0, limit)).stream()
                .map(l -> toItem(l, watched)).toList();
    }

    @Transactional(readOnly = true)
    public Listing get(Long id) {
        return repository.findById(id).orElseThrow(() -> new NotFoundException("매물을 찾을 수 없습니다: " + id));
    }

    @Transactional(readOnly = true)
    public ListingItem item(Long id) {
        return toItem(get(id), watchedIds());
    }

    @Transactional
    public ListingItem create(ListingCreate c) {
        if (c.auctionCaseNo() != null && !c.auctionCaseNo().isBlank()) {
            // 법원경매는 사건번호로 한 건만 둔다. 다시 붙여넣으면(유찰로 최저가가 내려감) 가격만 바꾼다.
            String key = c.auctionCaseNo().replaceAll("\\s+", "") + ":" + nvl(c.address(), "").replaceAll("\\s+", "");
            var existing = repository.findBySourceAndExternalId(ListingSource.AUCTION, key);
            if (existing.isPresent()) {
                if (c.askingPrice() != null) {
                    existing.get().updateAskingPrice(c.askingPrice());
                }
                return toItem(existing.get(), watchedIds());
            }
            return create(c, ListingSource.AUCTION, key);
        }
        return create(c, c.clip() ? ListingSource.CLIP : ListingSource.MANUAL, UUID.randomUUID().toString());
    }

    /**
     * 동 빌라 목록에서 고른 실거래 건물을 분석용 매물로 만든다. 같은 건물은 한 번만 만들고 다시 쓴다.
     * 가격·면적·층은 가장 최근 매매 신고 기준이다(호가가 아님).
     */
    @Transactional
    public ListingItem fromBuilding(String sggCd, String umdNm, String jibun) {
        String key = sggCd + ":" + umdNm + ":" + jibun;
        var existing = repository.findBySourceAndExternalId(ListingSource.BUILDING, key);
        if (existing.isPresent()) {
            return toItem(existing.get(), watchedIds());
        }
        List<Map<String, Object>> last = jdbc.queryForList("""
                SELECT building_name, build_year, exclusive_area, floor, price FROM real_trade
                WHERE kind = 'VILLA_SALE' AND NOT cancelled AND sgg_cd = ? AND umd_nm = ? AND jibun = ? AND price > 0
                ORDER BY deal_date DESC LIMIT 1
                """, sggCd, umdNm, jibun);
        if (last.isEmpty()) {
            throw new IllegalArgumentException("이 건물의 매매 실거래가 없습니다: " + umdNm + " " + jibun);
        }
        Map<String, Object> t = last.getFirst();
        String address = (sggName(sggCd) + " " + umdNm + " " + jibun).trim();
        var c = new ListingCreate(address, (String) t.get("building_name"), (java.math.BigDecimal) t.get("exclusive_area"),
                (Integer) t.get("floor"), (Integer) t.get("build_year"), ((Number) t.get("price")).longValue(), null,
                "동 빌라 목록에서 추가. 가격은 최근 실거래가(호가 아님)", false, null);
        return create(c, ListingSource.BUILDING, key);
    }

    private ListingItem create(ListingCreate c, ListingSource source, String externalId) {
        var kakao = kakaoGeocoder.resolve(c.address());
        var parsed = kakao.map(k -> new AddressParser.ParsedAddress(k.sggCd(), sggName(k.sggCd()), k.umdNm(), k.jibun()))
                .or(() -> addressParser.parse(c.address()))
                .orElseThrow(() -> new IllegalArgumentException("주소를 찾지 못했습니다: " + c.address()));
        String admCd = kakao.flatMap(k -> admAt(k.lng(), k.lat()))
                .orElseGet(() -> parsed.umdNm() == null ? null
                        : regionResolver.resolve(parsed.sggCd(), parsed.umdNm()).orElse(null));
        Region region = admCd == null ? null : regionRepository.findById(admCd).orElse(null);
        Map<String, Object> building = new java.util.HashMap<>(buildingAt(parsed.sggCd(), parsed.umdNm(), parsed.jibun()));
        kakao.ifPresent(k -> {
            building.putIfAbsent("lat", k.lat());
            building.putIfAbsent("lng", k.lng());
            if (k.buildingName() != null) {
                building.putIfAbsent("name", k.buildingName());
            }
        });
        String title = (source == ListingSource.AUCTION ? "[경매 " + c.auctionCaseNo() + "] " : c.clip() ? "[클립] " : "") + parsed.sggNm() + " " + nvl(parsed.umdNm(), "") + " "
                + nvl(c.buildingName(), nvl((String) building.get("name"), ""));
        Listing listing = Listing.builder()
                .source(source)
                .externalId(externalId)
                .title(title.replaceAll("\\s+", " ").trim())
                .sggCd(parsed.sggCd()).umdNm(parsed.umdNm()).admCd(admCd).jibun(parsed.jibun())
                .address(c.address())
                .buildingName(nvl(c.buildingName(), (String) building.get("name")))
                .exclusiveArea(c.exclusiveArea()).floor(c.floor())
                .buildYear(c.buildYear() != null ? c.buildYear() : (Integer) building.get("build_year"))
                .askingPrice(c.askingPrice()).url(c.url()).memo(c.memo())
                .lat(building.get("lat") != null ? (Double) building.get("lat") : region == null ? null : region.getCenterLat())
                .lng(building.get("lng") != null ? (Double) building.get("lng") : region == null ? null : region.getCenterLng())
                .build();
        return toItem(repository.save(listing), watchedIds());
    }

    /** 자동 소스 초안을 반영한다. 새로 들어온 매물 수를 돌려준다. */
    @Transactional
    public int upsertDrafts(ListingSource source, List<ListingDraft> drafts) {
        int created = 0;
        for (ListingDraft d : drafts) {
            var existing = repository.findBySourceAndExternalId(source, d.externalId());
            if (existing.isPresent()) {
                if (existing.get().getStatus() != Listing.Status.HIDDEN) {
                    existing.get().refresh(d.title(), d.askingPrice(), d.closesAt(), d.floor());
                }
                continue;
            }
            String sgg = d.sggCd();
            String umd = d.umdNm();
            String jibun = d.jibun();
            if (sgg == null && d.address() != null) {
                var parsed = addressParser.parse(d.address());
                if (parsed.isPresent()) {
                    sgg = parsed.get().sggCd();
                    umd = parsed.get().umdNm();
                    jibun = parsed.get().jibun();
                }
            }
            String admCd = sgg == null || umd == null ? null : regionResolver.resolve(sgg, umd).orElse(null);
            Region region = admCd == null ? null : regionRepository.findById(admCd).orElse(null);
            repository.save(Listing.builder()
                    .source(source).externalId(d.externalId()).title(d.title())
                    .sggCd(sgg).umdNm(umd).admCd(admCd).jibun(jibun).address(d.address())
                    .buildingName(d.buildingName()).exclusiveArea(d.exclusiveArea()).floor(d.floor())
                    .buildYear(d.buildYear()).askingPrice(d.askingPrice()).url(d.url())
                    .lat(d.lat() != null ? d.lat() : region == null ? null : region.getCenterLat())
                    .lng(d.lng() != null ? d.lng() : region == null ? null : region.getCenterLng())
                    .closesAt(d.closesAt())
                    .build());
            created++;
        }
        return created;
    }

    /** 이번 수집에 안 온 자동 수집 매물을 닫는다(낙찰·마감·취소). 사람이 숨긴 것은 그대로 둔다. */
    @Transactional
    public int closeMissing(ListingSource source, Collection<String> seenExternalIds) {
        Set<String> seen = new java.util.HashSet<>(seenExternalIds);
        int closed = 0;
        for (Listing l : repository.findBySourceAndStatus(source, Listing.Status.ACTIVE)) {
            if (!seen.contains(l.getExternalId())) {
                l.changeStatus(Listing.Status.CLOSED);
                closed++;
            }
        }
        return closed;
    }

    @Transactional
    public void updateManualChecks(Long id, Map<String, String> checks) {
        get(id).updateManualChecks(json.write(checks));
    }

    @Transactional
    public void updateMemo(Long id, String memo) {
        get(id).updateMemo(memo);
    }

    @Transactional
    public void hide(Long id) {
        get(id).changeStatus(Listing.Status.HIDDEN);
    }

    /** 수집하지 않는 소스는 해당 동 페이지로 가는 외부 링크만 준다. */
    public List<ExternalLink> externalLinks(String query) {
        String q = URLEncoder.encode(query == null ? "" : query, StandardCharsets.UTF_8);
        return List.of(
                new ExternalLink("네이버부동산", "https://new.land.naver.com/search?ms=&sk=" + q),
                new ExternalLink("KB부동산", "https://kbland.kr/search?keyword=" + q),
                new ExternalLink("법원경매정보", "https://www.courtauction.go.kr"),
                new ExternalLink("온비드", "https://www.onbid.co.kr"),
                new ExternalLink("국토부 실거래가", "https://rt.molit.go.kr"));
    }

    Map<String, Object> buildingAt(String sggCd, String umdNm, String jibun) {
        if (sggCd == null || umdNm == null || jibun == null) {
            return Map.of();
        }
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT name, extract(year FROM approval_date)::int AS build_year, lat, lng
                FROM building WHERE sgg_cd = ? AND umd_nm = ? AND jibun = ?
                """, sggCd, umdNm, jibun);
        if (!rows.isEmpty()) {
            return rows.getFirst();
        }
        // 건축물대장이 없으면 같은 지번 실거래(건물명·건축연도)와 지번 좌표로 채운다.
        List<Map<String, Object>> trades = jdbc.queryForList("""
                SELECT (SELECT building_name FROM real_trade t WHERE t.sgg_cd = ? AND t.umd_nm = ? AND t.jibun = ?
                          AND building_name IS NOT NULL AND building_name <> '' ORDER BY deal_date DESC LIMIT 1) AS name,
                       (SELECT max(build_year) FROM real_trade t WHERE t.sgg_cd = ? AND t.umd_nm = ? AND t.jibun = ?
                          AND build_year > 0) AS build_year,
                       p.lat, p.lng
                FROM (SELECT 1) one LEFT JOIN parcel_point p ON p.sgg_cd = ? AND p.umd_nm = ? AND p.jibun = ? AND p.found
                """, sggCd, umdNm, jibun, sggCd, umdNm, jibun, sggCd, umdNm, jibun);
        Map<String, Object> m = new java.util.HashMap<>();
        trades.getFirst().forEach((k, v) -> {
            if (v != null) {
                m.put(k, v);
            }
        });
        return m;
    }

    private java.util.Optional<String> admAt(double lng, double lat) {
        return jdbc.query("""
                SELECT adm_cd FROM region WHERE ST_Contains(geom, ST_SetSRID(ST_MakePoint(?, ?), 4326)) LIMIT 1
                """, rs -> rs.next() ? java.util.Optional.of(rs.getString(1)) : java.util.Optional.<String>empty(), lng, lat);
    }

    private String sggName(String sggCd) {
        List<String> names = jdbc.queryForList("SELECT sgg_nm FROM region WHERE sgg_cd = ? LIMIT 1", String.class, sggCd);
        return names.isEmpty() ? "" : names.getFirst();
    }

    private Set<String> watchedIds() {
        return Set.copyOf(jdbc.queryForList("SELECT target_id FROM watch_item WHERE target_type = 'LISTING'",
                String.class));
    }

    private ListingItem toItem(Listing l, Set<String> watched) {
        return new ListingItem(l.getId(), l.getSource().name(), l.getSource().label(), l.getTitle(), l.getAdmCd(),
                l.getAddress(), l.getBuildingName(), l.getExclusiveArea(), l.getFloor(), l.getBuildYear(),
                l.getAskingPrice(), l.getUrl(), l.getLat(), l.getLng(), l.getClosesAt(), l.getCreatedAt(),
                l.getStatus().name(), watched.contains(String.valueOf(l.getId())));
    }

    private static String nvl(String a, String b) {
        return a == null || a.isBlank() ? b : a;
    }
}
