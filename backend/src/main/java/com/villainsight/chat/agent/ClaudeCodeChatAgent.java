package com.villainsight.chat.agent;

import com.villainsight.chat.mcp.McpEndpoint;
import com.villainsight.common.config.AppProperties;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * 이 PC 의 Claude Code 를 한 차례씩 띄워 답한다 (`claude -p`, 사용자 Claude 계정 사용, 별도 API 키 없음).
 *
 * <p>읽기 전용 질의 세션으로 묶는다.
 * <ul>
 *   <li>내장 도구는 하나도 주지 않는다(`--tools ""`). 파일·셸·웹에 손대지 못한다.</li>
 *   <li>도구는 이 서버의 MCP 엔드포인트(데이터 조회) 하나뿐이고(`--strict-mcp-config`), 그 도구만 허용한다.</li>
 *   <li>`--permission-mode dontAsk`: 허용 목록 밖은 묻지 않고 거부한다.</li>
 *   <li>`--setting-sources ""`: 사용자·프로젝트 설정(훅, allow 규칙, CLAUDE.md)을 싣지 않는다.
 *       (`--safe-mode` 는 --mcp-config 로 준 MCP 서버까지 꺼서 쓰지 않는다.)</li>
 *   <li>빈 임시 폴더에서, 비밀값을 뺀 환경으로 띄운다.</li>
 * </ul>
 * 대화는 Claude Code 세션 id 로 이어 간다(첫 차례 `--session-id`, 다음부터 `--resume`).
 */
@Slf4j
@Component
@ConditionalOnProperty(prefix = "app.chat", name = "engine", havingValue = "claude-code", matchIfMissing = true)
public class ClaudeCodeChatAgent implements ChatAgent {

    private final AppProperties.Chat config;
    private final McpEndpoint mcp;
    private final JsonMapper mapper;
    private final Path workDir;
    private final AtomicReference<Health> cachedHealth = new AtomicReference<>();

    public ClaudeCodeChatAgent(AppProperties properties, McpEndpoint mcp, JsonMapper mapper) throws IOException {
        this.config = properties.chat();
        this.mcp = mcp;
        this.mapper = mapper;
        this.workDir = Files.createTempDirectory("villa-chat-");
    }

    @Override
    public String name() {
        return "Claude Code";
    }

    @Override
    public Health health() {
        Health h = cachedHealth.get();
        if (h == null || !h.available()) {
            h = probe();
            cachedHealth.set(h);
        }
        return h;
    }

    private Optional<Path> executable() {
        return ClaudeLocator.locate(config.claudeCommand(), System.getenv("PATH"), System.getProperty("user.home"));
    }

    private Health probe() {
        Optional<Path> exe = executable();
        if (exe.isEmpty()) {
            return new Health(false, "이 PC 에서 Claude Code 를 찾지 못했어요. 설치하거나 CLAUDE_EXE_COMMAND 에 경로를 넣어 주세요.");
        }
        try {
            Process p = new ProcessBuilder(exe.get().toString(), "--version").redirectErrorStream(true).start();
            String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8).trim();
            if (!p.waitFor(20, TimeUnit.SECONDS) || p.exitValue() != 0) {
                return new Health(false, "Claude Code 실행 확인 실패: " + out);
            }
            return new Health(true, out);
        } catch (IOException e) {
            return new Health(false, "Claude Code 실행 실패: " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new Health(false, "확인 중단");
        }
    }

    @Override
    public ChatResult run(ChatRequest request, ChatListener listener, RunHandle handle) {
        Optional<Path> exe = executable();
        if (exe.isEmpty()) {
            return new ChatResult("", null, List.of(), probe().detail());
        }
        List<String> command = command(exe.get(), request);
        ProcessBuilder pb = new ProcessBuilder(command).directory(workDir.toFile()).redirectErrorStream(false);
        Map<String, String> env = pb.environment();
        Map<String, String> cleaned = ChildEnv.clean(Map.copyOf(env));
        env.clear();
        env.putAll(cleaned);

        ClaudeStreamParser parser = new ClaudeStreamParser(mapper, listener);
        StringBuilder stderr = new StringBuilder();
        Process process;
        try {
            process = pb.start();
        } catch (IOException e) {
            return new ChatResult("", null, List.of(), "Claude Code 를 띄우지 못했어요: " + e.getMessage());
        }
        handle.attach(process);
        Thread errReader = Thread.ofVirtual().start(() -> drain(process, stderr));
        try (OutputStream in = process.getOutputStream()) {
            in.write(request.prompt().getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            log.debug("프롬프트 쓰기 실패: {}", e.getMessage());
        }
        Thread killer = Thread.ofVirtual().start(() -> {
            try {
                if (!process.waitFor(config.timeoutSeconds(), TimeUnit.SECONDS)) {
                    handle.cancel();
                }
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
        });
        try (BufferedReader out = new BufferedReader(
                new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = out.readLine()) != null) {
                parser.accept(line);
            }
            process.waitFor(10, TimeUnit.SECONDS);
            errReader.join(Duration.ofSeconds(2));
        } catch (IOException e) {
            log.debug("Claude Code 출력 읽기 중단: {}", e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            handle.cancel();
        } finally {
            killer.interrupt();
        }

        String sessionId = parser.sessionId() != null ? parser.sessionId() : request.sessionId().toString();
        if (handle.cancelled() && !parser.finished()) {
            return new ChatResult(parser.text(), sessionId, parser.tools(), "답이 너무 오래 걸려 멈췄어요. 다시 물어봐 주세요.");
        }
        if (!parser.finished()) {
            log.warn("Claude Code 가 결과 없이 끝남 exit={} stderr={}", process.exitValue(), tail(stderr));
            return new ChatResult(parser.text(), sessionId, parser.tools(), explain(tail(stderr)));
        }
        return new ChatResult(parser.text(), sessionId, parser.tools(), parser.error());
    }

    List<String> command(Path exe, ChatRequest request) {
        List<String> c = new ArrayList<>(List.of(exe.toString(), "-p",
                "--output-format", "stream-json", "--verbose", "--include-partial-messages",
                "--setting-sources", "",
                "--tools", "",
                "--strict-mcp-config", "--mcp-config", mcpConfig(),
                "--permission-mode", "dontAsk",
                "--max-turns", String.valueOf(config.maxTurns()),
                "--append-system-prompt", request.systemPrompt()));
        if (!request.tools().isEmpty()) {
            c.add("--allowedTools");
            c.add(String.join(",", request.tools().stream().map(t -> "mcp__" + McpEndpoint.SERVER_NAME + "__" + t)
                    .toList()));
        }
        if (config.model() != null && !config.model().isBlank()) {
            c.add("--model");
            c.add(config.model());
        }
        if (request.resume()) {
            c.add("--resume");
        } else {
            c.add("--session-id");
        }
        c.add(request.sessionId().toString());
        return c;
    }

    /** 이 서버 MCP 엔드포인트만 가리키는 설정. 토큰은 서버가 켜질 때마다 새로 만든다. */
    private String mcpConfig() {
        ObjectNode server = mapper.createObjectNode();
        server.put("type", "http");
        server.put("url", mcp.url());
        server.putObject("headers").put("Authorization", "Bearer " + mcp.token());
        ObjectNode root = mapper.createObjectNode();
        root.putObject("mcpServers").set(McpEndpoint.SERVER_NAME, server);
        return mapper.writeValueAsString(root);
    }

    private static void drain(Process p, StringBuilder sink) {
        try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getErrorStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                synchronized (sink) {
                    if (sink.length() < 8000) {
                        sink.append(line).append('\n');
                    }
                }
            }
        } catch (IOException ignored) {
            // 프로세스가 끝나면 닫힌다
        }
    }

    private static String tail(StringBuilder sb) {
        synchronized (sb) {
            String s = sb.toString().trim();
            return s.length() > 500 ? s.substring(s.length() - 500) : s;
        }
    }

    static String explain(String stderr) {
        String s = stderr.toLowerCase();
        if (s.contains("login") || s.contains("auth") || s.contains("credit") || s.contains("api key")) {
            return "Claude Code 로그인이 필요해요. 터미널에서 claude 를 한 번 실행해 로그인해 주세요.";
        }
        if (s.contains("limit")) {
            return "Claude 사용 한도에 걸렸어요. 잠시 뒤 다시 시도해 주세요.";
        }
        return "Claude Code 가 답을 만들지 못했어요." + (stderr.isBlank() ? "" : " (" + stderr.lines().reduce((a, b) -> b)
                .orElse("") + ")");
    }
}
