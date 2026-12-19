package com.villainsight.chat.api;

import com.villainsight.chat.api.ChatDtos.ChatSessionSummary;
import com.villainsight.chat.api.ChatDtos.ChatSessionView;
import com.villainsight.chat.api.ChatDtos.ChatStatus;
import com.villainsight.chat.api.ChatDtos.SendMessage;
import com.villainsight.chat.application.ChatService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import tools.jackson.databind.json.JsonMapper;

@Tag(name = "Chat", description = "Claude Code 기반 채팅 도우미")
@RestController
@RequestMapping("/api/chat")
@RequiredArgsConstructor
public class ChatController {

    private final ChatService chatService;
    private final JsonMapper mapper;

    @Operation(summary = "채팅 사용 가능 여부")
    @GetMapping("/status")
    public ChatStatus status(HttpServletRequest request) {
        return chatService.status(isRemote(request));
    }

    @Operation(summary = "최근 대화 목록")
    @GetMapping("/sessions")
    public List<ChatSessionSummary> sessions() {
        return chatService.recent();
    }

    @Operation(summary = "새 대화")
    @PostMapping("/sessions")
    @ResponseStatus(HttpStatus.CREATED)
    public ChatSessionView create(HttpServletRequest request) {
        guard(request);
        return chatService.create();
    }

    @Operation(summary = "대화 내용")
    @GetMapping("/sessions/{id}")
    public ChatSessionView get(@PathVariable UUID id) {
        return chatService.get(id);
    }

    @Operation(summary = "대화 삭제")
    @DeleteMapping("/sessions/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID id) {
        chatService.delete(id);
    }

    @Operation(summary = "메시지 보내기 (SSE: tool, delta, done)")
    @PostMapping(value = "/sessions/{id}/messages", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter send(@PathVariable UUID id, @RequestBody SendMessage body, HttpServletRequest request) {
        guard(request);
        String context = body.context() == null || !body.context().isObject() ? null
                : mapper.writeValueAsString(body.context());
        return chatService.send(id, body.text(), context);
    }

    /** 채팅은 이 PC 의 Claude 계정을 쓰므로, 로그인 없이 외부(터널)에서 들어온 요청은 막는다. */
    private void guard(HttpServletRequest request) {
        if (isRemote(request) && !chatService.remoteAllowed()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "외부 주소에서는 채팅을 쓸 수 없어요");
        }
    }

    static boolean isRemote(HttpServletRequest request) {
        if (request.getHeader("Cf-Connecting-IP") != null || request.getHeader("X-Forwarded-For") != null) {
            return true;
        }
        String remote = request.getRemoteAddr();
        return !("127.0.0.1".equals(remote) || "0:0:0:0:0:0:0:1".equals(remote) || "::1".equals(remote));
    }
}
