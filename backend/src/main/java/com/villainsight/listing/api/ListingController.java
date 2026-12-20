package com.villainsight.listing.api;

import com.villainsight.ingest.IngestResult;
import com.villainsight.listing.analysis.AnalysisResult;
import com.villainsight.listing.analysis.SimulationRequest;
import com.villainsight.listing.analysis.VillaAnalysisService;
import com.villainsight.listing.api.dto.ListingDtos.ExternalLink;
import com.villainsight.listing.api.dto.ListingDtos.ListingCreate;
import com.villainsight.listing.api.dto.ListingDtos.ListingItem;
import com.villainsight.listing.api.dto.ListingDtos.ManualChecksUpdate;
import com.villainsight.listing.api.dto.ListingDtos.MemoUpdate;
import com.villainsight.listing.application.ListingService;
import com.villainsight.listing.application.ListingSyncService;
import com.villainsight.listing.domain.ListingSource;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "매물")
@RestController
@RequestMapping("/api/listings")
@RequiredArgsConstructor
public class ListingController {

    private final ListingService listingService;
    private final ListingSyncService syncService;
    private final VillaAnalysisService analysisService;
    private final com.villainsight.listing.application.DongVillaService dongVillaService;
    private final com.villainsight.listing.application.ListingTextParser textParser;

    public record BuildingPick(@jakarta.validation.constraints.NotBlank String sggCd,
                               @jakarta.validation.constraints.NotBlank String umdNm,
                               @jakarta.validation.constraints.NotBlank String jibun) {
    }

    @Operation(summary = "동의 빌라 건물 목록 (최근 3년 매매 실거래 건물, 건물별 시세·전세가율·정비구역 여부)")
    @GetMapping("/dong-villas")
    public List<com.villainsight.listing.application.DongVillaService.DongVilla> dongVillas(
            @RequestParam String admCd, @RequestParam(defaultValue = "300") int limit) {
        return dongVillaService.villas(admCd, Math.min(limit, 500));
    }

    @Operation(summary = "다른 사이트 매물 글·링크 붙여넣기를 등록 양식 값으로 읽기 (페이지는 가져오지 않음)")
    @PostMapping("/parse")
    public com.villainsight.listing.application.ListingTextParser.Draft parse(
            @RequestBody com.villainsight.listing.api.dto.ListingDtos.PasteRequest req) {
        return textParser.parse(req.text(), req.url());
    }

    @Operation(summary = "실거래 건물을 분석용 매물로 만들기 (같은 건물은 기존 매물 재사용)")
    @PostMapping("/from-building")
    public ListingItem fromBuilding(@Valid @RequestBody BuildingPick pick) {
        return listingService.fromBuilding(pick.sggCd(), pick.umdNm(), pick.jibun());
    }

    @Operation(summary = "매물 목록 (동·구·출처·최고가 필터)")
    @GetMapping
    public List<ListingItem> list(@RequestParam(required = false) String admCd,
                                  @RequestParam(required = false) String sggCd,
                                  @RequestParam(required = false) List<ListingSource> sources,
                                  @RequestParam(required = false) Long maxPrice,
                                  @RequestParam(defaultValue = "50") int limit) {
        return listingService.search(admCd, sggCd, sources, maxPrice, Math.min(limit, 1000));
    }

    @Operation(summary = "매물 직접 등록 또는 클립 저장")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ListingItem create(@Valid @RequestBody ListingCreate create) {
        return listingService.create(create);
    }

    @Operation(summary = "매물 분석 (판정, 리스크 체크, 빌라 점수, 6년 시뮬레이션)")
    @GetMapping("/{id}/analysis")
    public AnalysisResult analysis(@PathVariable Long id,
                                   @RequestParam(required = false) Long price,
                                   @RequestParam(required = false) Double ltv,
                                   @RequestParam(required = false) Double rate,
                                   @RequestParam(required = false) Long rentDeposit,
                                   @RequestParam(required = false) Long monthlyRent,
                                   @RequestParam(required = false) Double appreciation,
                                   @RequestParam(required = false) Boolean gap) {
        return analysisService.analyze(id,
                new SimulationRequest(price, ltv, rate, rentDeposit, monthlyRent, appreciation, gap));
    }

    @Operation(summary = "수동 리스크 항목 결과 기록 (PASS / CAUTION / BLOCK, 빈 값은 확인 필요)")
    @PutMapping("/{id}/checks")
    public void updateChecks(@PathVariable Long id, @RequestBody ManualChecksUpdate update) {
        listingService.updateManualChecks(id, update.checks());
    }

    @Operation(summary = "메모 저장")
    @PutMapping("/{id}/memo")
    public void updateMemo(@PathVariable Long id, @RequestBody MemoUpdate update) {
        listingService.updateMemo(id, update.memo());
    }

    @Operation(summary = "매물 숨기기")
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void hide(@PathVariable Long id) {
        listingService.hide(id);
    }

    @Operation(summary = "수집하지 않는 소스로 가는 외부 링크")
    @GetMapping("/external-links")
    public List<ExternalLink> externalLinks(@RequestParam(required = false) String q) {
        return listingService.externalLinks(q);
    }

    @Operation(summary = "자동 매물 소스 동기화 (온비드·LH)")
    @PostMapping("/sync")
    public IngestResult sync() {
        return syncService.syncAll();
    }
}
