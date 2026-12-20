package com.villainsight.map;

import com.villainsight.common.config.AppProperties;
import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 브라우저 지도 설정. 브이월드 WebGL 3D 지도는 스크립트 URL 에 인증키를 넣어 불러야 해서 키를 내려 준다.
 * 이 키는 발급 때 등록한 도메인에서만 동작하는 브라우저용 키다.
 */
@RestController
@RequestMapping("/api/map")
@RequiredArgsConstructor
public class MapConfigController {

    private final AppProperties properties;

    public record Map3dConfig(boolean enabled, String apiKey, String domain) {
    }

    @Operation(summary = "브이월드 3D 지도 설정 (키가 없으면 enabled=false)")
    @GetMapping("/3d-config")
    public Map3dConfig map3d() {
        var v = properties.vworld();
        boolean enabled = v != null && v.apiKey() != null && !v.apiKey().isBlank();
        return new Map3dConfig(enabled, enabled ? v.apiKey() : null, enabled ? v.domain() : null);
    }
}
