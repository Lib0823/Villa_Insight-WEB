package com.villainsight.watch.api;

import com.villainsight.watch.api.dto.WatchDtos.AlertView;
import com.villainsight.watch.api.dto.WatchDtos.SavedSearchCreate;
import com.villainsight.watch.api.dto.WatchDtos.SavedSearchView;
import com.villainsight.watch.api.dto.WatchDtos.WatchCreate;
import com.villainsight.watch.api.dto.WatchDtos.WatchOverview;
import com.villainsight.watch.application.AlertService;
import com.villainsight.watch.application.WatchService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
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

@Tag(name = "내 관심")
@RestController
@RequestMapping("/api/watch")
@RequiredArgsConstructor
public class WatchController {

    private final WatchService watchService;
    private final AlertService alertService;

    @Operation(summary = "내 관심 화면 전체 (알림, 관심 빌라·지역, 저장한 검색, 알림 규칙)")
    @GetMapping
    public WatchOverview overview() {
        return watchService.overview();
    }

    @Operation(summary = "관심 추가 (targetType: LISTING | REGION)")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Long> add(@Valid @RequestBody WatchCreate create) {
        return Map.of("id", watchService.add(create));
    }

    @Operation(summary = "관심 해제")
    @DeleteMapping("/{targetType}/{targetId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remove(@PathVariable String targetType, @PathVariable String targetId) {
        watchService.remove(targetType, targetId);
    }

    @Operation(summary = "비교함 담기/빼기")
    @PutMapping("/{watchId}/compare")
    public void compare(@PathVariable Long watchId, @RequestParam boolean value) {
        watchService.setCompare(watchId, value);
    }

    @Operation(summary = "검색 조건 저장")
    @PostMapping("/searches")
    @ResponseStatus(HttpStatus.CREATED)
    public SavedSearchView saveSearch(@Valid @RequestBody SavedSearchCreate create) {
        return watchService.saveSearch(create);
    }

    @Operation(summary = "저장한 검색 조건 삭제")
    @DeleteMapping("/searches/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteSearch(@PathVariable Long id) {
        watchService.deleteSearch(id);
    }

    @Operation(summary = "알림 목록")
    @GetMapping("/alerts")
    public List<AlertView> alerts() {
        return watchService.alerts();
    }

    @Operation(summary = "안 읽은 알림 수 (탭 배지)")
    @GetMapping("/alerts/unread-count")
    public Map<String, Long> unread() {
        return Map.of("count", alertService.unreadCount());
    }

    @Operation(summary = "알림 읽음")
    @PostMapping("/alerts/{id}/read")
    public void read(@PathVariable Long id) {
        alertService.markRead(id);
    }

    @Operation(summary = "알림 모두 읽음")
    @PostMapping("/alerts/read-all")
    public Map<String, Integer> readAll() {
        return Map.of("updated", alertService.markAllRead());
    }
}
