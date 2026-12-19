package com.villainsight.chat.mcp;

import jakarta.servlet.http.HttpServletRequest;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * 채팅용 Claude Code 에게만 여는 MCP 서버 (Streamable HTTP, JSON 응답만, 서버 발신 스트림 없음).
 * initialize, tools/list, tools/call 만 다룬다.
 *
 * <p>이 PC 안에서 서버가 띄운 Claude Code 만 부를 수 있게 막는다.
 * <ul>
 *   <li>서버가 켜질 때 만든 토큰(Bearer)이 있어야 한다. 토큰은 Claude Code 실행 인자로만 건넨다.</li>
 *   <li>루프백 주소에서 온 요청만 받고, 터널·프록시를 거친 요청(X-Forwarded-For, Cf-Connecting-IP)은 거부한다.</li>
 * </ul>
 */
@Slf4j
@RestController
public class McpEndpoint {

    public static final String SERVER_NAME = "villa";
    public static final String PATH = "/mcp";
    private static final String DEFAULT_PROTOCOL = "2025-06-18";

    private final VillaTools tools;
    private final JsonMapper mapper;
    private final String token;
    private final int port;

    public McpEndpoint(VillaTools tools, JsonMapper mapper, @Value("${server.port:8080}") int port) {
        this.tools = tools;
        this.mapper = mapper;
        this.port = port;
        byte[] bytes = new byte[24];
        new SecureRandom().nextBytes(bytes);
        this.token = HexFormat.of().formatHex(bytes);
    }

    public String url() {
        return "http://127.0.0.1:" + port + PATH;
    }

    public String token() {
        return token;
    }

    @GetMapping(PATH)
    public ResponseEntity<Void> stream() {
        // 서버 발신 스트림은 쓰지 않는다(사양상 405 로 알린다).
        return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED).build();
    }

    @PostMapping(value = PATH, produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<String> handle(@RequestBody String body, HttpServletRequest request) {
        if (!allowed(request)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        JsonNode msg = mapper.readTree(body);
        if (msg.isArray()) {
            return ResponseEntity.badRequest().build();
        }
        if (!msg.has("id") || msg.path("id").isNull()) {
            // 알림(notifications/initialized 등)은 받기만 한다.
            return ResponseEntity.accepted().build();
        }
        ObjectNode response = mapper.createObjectNode();
        response.put("jsonrpc", "2.0");
        response.set("id", msg.path("id"));
        try {
            response.set("result", dispatch(msg.path("method").asString(""), msg.path("params")));
        } catch (UnknownMethod e) {
            ObjectNode err = response.putObject("error");
            err.put("code", -32601);
            err.put("message", e.getMessage());
        }
        return ResponseEntity.ok(mapper.writeValueAsString(response));
    }

    JsonNode dispatch(String method, JsonNode params) {
        return switch (method) {
            case "initialize" -> initialize(params);
            case "ping" -> mapper.createObjectNode();
            case "tools/list" -> list();
            case "tools/call" -> call(params);
            default -> throw new UnknownMethod("지원하지 않는 메서드: " + method);
        };
    }

    private JsonNode initialize(JsonNode params) {
        ObjectNode r = mapper.createObjectNode();
        r.put("protocolVersion", params.path("protocolVersion").asString(DEFAULT_PROTOCOL));
        r.putObject("capabilities").putObject("tools").put("listChanged", false);
        ObjectNode info = r.putObject("serverInfo");
        info.put("name", SERVER_NAME);
        info.put("version", "1.0.0");
        r.put("instructions", "Villa Insight 서비스 데이터(행정동 점수, 구역, 고시, 매물, 사용자 조건) 읽기 전용 조회 도구");
        return r;
    }

    private JsonNode list() {
        ObjectNode r = mapper.createObjectNode();
        var arr = r.putArray("tools");
        for (McpTool t : tools.all()) {
            ObjectNode n = arr.addObject();
            n.put("name", t.name());
            n.put("description", t.description());
            n.set("inputSchema", t.inputSchema());
            n.putObject("annotations").put("readOnlyHint", true);
        }
        return r;
    }

    private JsonNode call(JsonNode params) {
        String name = params.path("name").asString("");
        McpTool tool = tools.get(name);
        ObjectNode r = mapper.createObjectNode();
        var content = r.putArray("content");
        if (tool == null) {
            content.addObject().put("type", "text").put("text", "알 수 없는 도구: " + name);
            r.put("isError", true);
            return r;
        }
        try {
            Object result = tool.handler().apply(params.path("arguments"));
            String text = result instanceof String s ? s : mapper.writeValueAsString(result);
            content.addObject().put("type", "text").put("text", text);
        } catch (RuntimeException e) {
            log.warn("채팅 도구 {} 실패: {}", name, e.getMessage());
            content.addObject().put("type", "text").put("text", "조회 실패: " + e.getMessage());
            r.put("isError", true);
        }
        return r;
    }

    boolean allowed(HttpServletRequest request) {
        String auth = request.getHeader("Authorization");
        boolean tokenOk = auth != null && auth.startsWith("Bearer ") && MessageDigest.isEqual(
                auth.substring(7).getBytes(StandardCharsets.UTF_8), token.getBytes(StandardCharsets.UTF_8));
        String remote = request.getRemoteAddr();
        boolean loopback = "127.0.0.1".equals(remote) || "0:0:0:0:0:0:0:1".equals(remote) || "::1".equals(remote);
        boolean proxied = request.getHeader("X-Forwarded-For") != null || request.getHeader("Cf-Connecting-IP") != null;
        return tokenOk && loopback && !proxied;
    }

    static final class UnknownMethod extends RuntimeException {
        UnknownMethod(String message) {
            super(message);
        }
    }
}
