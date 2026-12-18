package com.villainsight.region.application;

import com.villainsight.region.domain.LegalDong;
import com.villainsight.region.domain.LegalDongRepository;
import com.villainsight.region.domain.Region;
import com.villainsight.region.domain.RegionRepository;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 실거래의 (시군구, 법정동 이름)을 행정동 코드로 바꾼다.
 * 1) legal_dong 매핑 테이블, 2) 행정동 이름이 법정동 이름으로 시작하는 경우(예: 법정동 '봉천동' → 행정동 '봉천동') 순서로 찾는다.
 */
@Component
@RequiredArgsConstructor
public class RegionResolver {

    private final LegalDongRepository legalDongRepository;
    private final RegionRepository regionRepository;
    private final Map<String, Map<String, String>> cache = new ConcurrentHashMap<>();

    public Optional<String> resolve(String sggCd, String umdNm) {
        if (sggCd == null || umdNm == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(mappingFor(sggCd).get(umdNm.trim()));
    }

    public void evict() {
        cache.clear();
    }

    private Map<String, String> mappingFor(String sggCd) {
        return cache.computeIfAbsent(sggCd, this::loadMapping);
    }

    private Map<String, String> loadMapping(String sggCd) {
        Map<String, String> map = new HashMap<>();
        List<Region> regions = regionRepository.findBySggCd(sggCd);
        for (Region r : regions) {
            map.putIfAbsent(r.getAdmNm(), r.getAdmCd());
            String base = stripNumberSuffix(r.getAdmNm());
            map.putIfAbsent(base, r.getAdmCd());
        }
        for (LegalDong ld : legalDongRepository.findBySggCd(sggCd)) {
            map.put(ld.getUmdNm(), ld.getAdmCd());
        }
        return map;
    }

    /** '신림1동' → '신림동', '종로1.2.3.4가동' → '종로동' 처럼 숫자 구분을 뗀다. */
    static String stripNumberSuffix(String admNm) {
        String stripped = admNm.replaceAll("제?[0-9.·]+(가)?동$", "동");
        return stripped.isBlank() ? admNm : stripped;
    }
}
