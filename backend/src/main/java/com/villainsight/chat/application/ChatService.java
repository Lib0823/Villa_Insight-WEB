package com.villainsight.chat.application;

import com.villainsight.chat.agent.ChatAgent;
import com.villainsight.chat.agent.ChatListener;
import com.villainsight.chat.agent.ChatRequest;
import com.villainsight.chat.agent.ChatResult;
import com.villainsight.chat.agent.RunHandle;
import com.villainsight.chat.api.ChatDtos.ChatMessageView;
import com.villainsight.chat.api.ChatDtos.ChatSessionSummary;
import com.villainsight.chat.api.ChatDtos.ChatSessionView;
import com.villainsight.chat.api.ChatDtos.ChatStatus;
import com.villainsight.chat.mcp.VillaTools;
import com.villainsight.common.config.AppProperties;
import com.villainsight.common.web.NotFoundException;
import java.io.IOException;
import java.sql.Array;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Semaphore;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * 채팅 대화: 세션·메시지 저장, 시스템 프롬프트(서비스 지식 + 지금 화면) 만들기, 엔진 실행과 SSE 중계.
 * 동시에 도는 답은 app.chat.max-concurrent 개, 한 대화에서는 한 번에 하나다.
 */
@Slf4j
@Service
public class ChatService {

    /** 엔진 쪽 대화를 이어 가지 못했을 때 새 대화에 다시 넣어 줄 최근 메시지 수. */
    static final int HISTORY_ON_RESET = 8;

    private final Optional<ChatAgent> agent;
    private final VillaTools tools;
    private final JdbcTemplate jdbc;
    private final AppProperties properties;
    private final Semaphore slots;
    private final Set<UUID> busy = ConcurrentHashMap.newKeySet();

    public ChatService(ObjectProvider<ChatAgent> agent, VillaTools tools, JdbcTemplate jdbc,
            AppProperties properties) {
        this.agent = Optional.ofNullable(agent.getIfAvailable());
        this.tools = tools;
        this.jdbc = jdbc;
        this.properties = properties;
        this.slots = new Semaphore(Math.max(1, properties.chat().maxConcurrent()));
    }

    public ChatStatus status(boolean remote) {
        if (agent.isEmpty()) {
            return new ChatStatus(false, null, "채팅이 꺼져 있어요 (CHAT_ENGINE=none).");
        }
        if (remote && !remoteAllowed()) {
            return new ChatStatus(false, agent.get().name(),
                    "채팅은 이 PC 의 Claude 계정을 써서 외부 주소에서는 꺼 두었어요. 이 PC 에서 열어 주세요.");
        }
        ChatAgent.Health h = agent.get().health();
        return new ChatStatus(h.available(), agent.get().name(), h.detail());
    }

    public boolean remoteAllowed() {
        return properties.chat().allowRemote() || properties.web().authEnabled();
    }

    public ChatSessionView create() {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO chat_session (id) VALUES (?)", id);
        return new ChatSessionView(id.toString(), null, List.of());
    }

    /** 메시지가 있는 대화만, 최근 순. */
    public List<ChatSessionSummary> recent() {
        return jdbc.query("""
                SELECT s.id, s.title, s.updated_at,
                       (SELECT COUNT(*) FROM chat_message m WHERE m.session_id = s.id) AS cnt,
                       (SELECT LEFT(m.content, 120) FROM chat_message m WHERE m.session_id = s.id
                        ORDER BY m.id DESC LIMIT 1) AS preview
                FROM chat_session s
                WHERE EXISTS (SELECT 1 FROM chat_message m WHERE m.session_id = s.id)
                ORDER BY s.updated_at DESC LIMIT 50""",
                (rs, i) -> new ChatSessionSummary(rs.getString("id"), rs.getString("title"), rs.getString("preview"),
                        rs.getInt("cnt"), rs.getObject("updated_at", java.time.OffsetDateTime.class).toString()));
    }

    public ChatSessionView get(UUID id) {
        String title = jdbc.query("SELECT title FROM chat_session WHERE id = ?",
                rs -> rs.next() ? Optional.ofNullable(rs.getString(1)).orElse("") : null, id);
        if (title == null) {
            throw new NotFoundException("대화를 찾을 수 없습니다");
        }
        return new ChatSessionView(id.toString(), title.isEmpty() ? null : title, messages(id));
    }

    public void delete(UUID id) {
        jdbc.update("DELETE FROM chat_session WHERE id = ?", id);
    }

    private List<ChatMessageView> messages(UUID id) {
        return jdbc.query("SELECT role, content, tools, created_at FROM chat_message WHERE session_id = ? ORDER BY id",
                (rs, i) -> {
                    Array a = rs.getArray(3);
                    List<String> used = a == null ? List.of()
                            : List.of((String[]) a.getArray());
                    return new ChatMessageView(rs.getString(1), rs.getString(2), used, rs.getString(4));
                }, id);
    }

    /** 한 차례 답을 SSE 로 흘린다. 이벤트: tool {name}, delta {text}, done {text, tools, error}. */
    public SseEmitter send(UUID sessionId, String text, String pageContextJson) {
        SseEmitter emitter = new SseEmitter((long) (properties.chat().timeoutSeconds() + 30) * 1000);
        String question = text == null ? "" : text.strip();
        if (question.isEmpty() || question.length() > 4000) {
            return fail(emitter, "질문은 1~4000자로 보내 주세요.");
        }
        if (agent.isEmpty()) {
            return fail(emitter, "채팅이 꺼져 있어요.");
        }
        Map<String, Object> session = jdbc.query("SELECT claude_session_id, title FROM chat_session WHERE id = ?",
                rs -> rs.next() ? Map.<String, Object>of("claude", Optional.ofNullable(rs.getString(1)).orElse(""),
                        "title", Optional.ofNullable(rs.getString(2)).orElse("")) : null, sessionId);
        if (session == null) {
            return fail(emitter, "대화를 찾을 수 없어요. 새 대화를 시작해 주세요.");
        }
        if (!busy.add(sessionId)) {
            return fail(emitter, "이 대화에서 아직 답을 만드는 중이에요.");
        }
        if (!slots.tryAcquire()) {
            busy.remove(sessionId);
            return fail(emitter, "다른 답을 만드는 중이에요. 잠시 뒤 다시 보내 주세요.");
        }
        jdbc.update("INSERT INTO chat_message (session_id, role, content, page_context) VALUES (?, 'user', ?, ?::jsonb)",
                sessionId, question, validJson(pageContextJson));
        String claude = (String) session.get("claude");
        RunHandle handle = new RunHandle();
        emitter.onCompletion(handle::cancel);
        emitter.onTimeout(handle::cancel);
        emitter.onError(e -> handle.cancel());

        Thread.ofVirtual().name("chat-" + sessionId).start(() -> {
            try {
                String system = ChatPrompt.build(properties.isSampleMode(), pageContextJson);
                ChatListener listener = listener(emitter);
                boolean resume = !claude.isEmpty();
                UUID engineSession = resume ? UUID.fromString(claude) : UUID.randomUUID();
                ChatResult result = agent.get().run(
                        new ChatRequest(engineSession, resume, question, system, tools.names()), listener, handle);
                if (!result.ok() && resume && !handle.cancelled() && result.text().isBlank()) {
                    // 엔진 쪽 대화가 사라졌으면(기록 정리 등) 최근 대화를 붙여 새로 시작한다.
                    log.info("채팅 세션 이어 가기 실패, 새로 시작: {}", result.error());
                    engineSession = UUID.randomUUID();
                    result = agent.get().run(new ChatRequest(engineSession, false,
                            withHistory(sessionId, question), system, tools.names()), listener, handle);
                }
                finish(sessionId, session, question, result, emitter);
            } catch (RuntimeException e) {
                log.warn("채팅 실패", e);
                send(emitter, "done", Map.of("text", "", "tools", List.of(), "error", "답을 만들다 오류가 났어요."));
                emitter.complete();
            } finally {
                slots.release();
                busy.remove(sessionId);
            }
        });
        return emitter;
    }

    private void finish(UUID sessionId, Map<String, Object> session, String question, ChatResult result,
            SseEmitter emitter) {
        if (!result.text().isBlank()) {
            jdbc.update(con -> {
                var ps = con.prepareStatement("INSERT INTO chat_message (session_id, role, content, tools) "
                        + "VALUES (?, 'assistant', ?, ?)");
                ps.setObject(1, sessionId);
                ps.setString(2, result.text());
                ps.setArray(3, con.createArrayOf("text", result.tools().toArray()));
                return ps;
            });
        }
        String title = ((String) session.get("title")).isEmpty()
                ? (question.length() > 40 ? question.substring(0, 40) + "…" : question) : (String) session.get("title");
        UUID engine = parseUuid(result.sessionId());
        jdbc.update("UPDATE chat_session SET title = ?, claude_session_id = COALESCE(?, claude_session_id), "
                + "updated_at = now() WHERE id = ?", title, result.ok() ? engine : null, sessionId);
        send(emitter, "done", Map.of("text", result.text(), "tools", result.tools(),
                "error", result.error() == null ? "" : result.error()));
        emitter.complete();
    }

    private String withHistory(UUID sessionId, String question) {
        List<ChatMessageView> all = messages(sessionId);
        List<ChatMessageView> prev = all.subList(Math.max(0, all.size() - 1 - HISTORY_ON_RESET), Math.max(0,
                all.size() - 1));
        if (prev.isEmpty()) {
            return question;
        }
        String history = prev.stream().map(m -> ("user".equals(m.role()) ? "사용자: " : "도우미: ") + m.content())
                .collect(Collectors.joining("\n"));
        return "지금까지의 대화:\n" + history + "\n\n이어지는 질문: " + question;
    }

    private ChatListener listener(SseEmitter emitter) {
        return new ChatListener() {
            @Override
            public void onText(String delta) {
                send(emitter, "delta", Map.of("text", delta));
            }

            @Override
            public void onTool(String toolName) {
                send(emitter, "tool", Map.of("name", toolName));
            }
        };
    }

    private static void send(SseEmitter emitter, String event, Object data) {
        try {
            emitter.send(SseEmitter.event().name(event).data(data));
        } catch (IOException | IllegalStateException e) {
            // 화면이 닫혔다. onError/onCompletion 이 실행을 취소한다.
        }
    }

    private static SseEmitter fail(SseEmitter emitter, String message) {
        send(emitter, "done", Map.of("text", "", "tools", List.of(), "error", message));
        emitter.complete();
        return emitter;
    }

    private static String validJson(String json) {
        if (json == null || json.isBlank()) {
            return null;
        }
        String t = json.strip();
        return (t.startsWith("{") && t.endsWith("}") && t.length() <= 50_000) ? t : null;
    }

    private static UUID parseUuid(String s) {
        try {
            return s == null ? null : UUID.fromString(s);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
