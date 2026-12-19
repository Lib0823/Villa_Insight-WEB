package com.villainsight.common.web;

import com.villainsight.common.config.AppProperties;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * 외부 공개용 최소 로그인: APP_AUTH_PASSWORD 가 있으면 모든 요청에 HTTP Basic 인증을 요구한다.
 * 개인 1인 사용 전제라 계정은 하나다. 헬스 체크만 열어 둔다.
 */
@Slf4j
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
@ConditionalOnExpression("'${app.web.auth-password:}' != ''")
public class BasicAuthFilter extends OncePerRequestFilter {

    private final byte[] expected;

    public BasicAuthFilter(AppProperties properties) {
        AppProperties.Web web = properties.web();
        this.expected = (web.authUser() + ":" + web.authPassword()).getBytes(StandardCharsets.UTF_8);
        log.info("로그인 사용: 계정 {}", web.authUser());
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        // /mcp 는 서버가 띄운 Claude Code 전용이고 자체 토큰으로 막는다(McpEndpoint).
        return "/actuator/health".equals(request.getRequestURI()) || "/mcp".equals(request.getRequestURI());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (matches(request.getHeader("Authorization"))) {
            chain.doFilter(request, response);
            return;
        }
        response.setHeader("WWW-Authenticate", "Basic realm=\"Villa Insight\", charset=\"UTF-8\"");
        response.sendError(HttpServletResponse.SC_UNAUTHORIZED);
    }

    boolean matches(String header) {
        if (header == null || !header.regionMatches(true, 0, "Basic ", 0, 6)) {
            return false;
        }
        byte[] given;
        try {
            given = Base64.getDecoder().decode(header.substring(6).trim());
        } catch (IllegalArgumentException e) {
            return false;
        }
        return MessageDigest.isEqual(expected, given);
    }
}
