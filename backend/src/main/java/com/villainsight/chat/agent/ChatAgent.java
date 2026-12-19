package com.villainsight.chat.agent;

/**
 * 채팅 엔진 포트. 서비스(ChatService)는 이 인터페이스만 안다. 엔진은 설정(app.chat.engine)으로 바꿔 끼운다.
 * 지금 구현은 이 PC 의 Claude Code 를 띄우는 {@link ClaudeCodeChatAgent} 하나다.
 */
public interface ChatAgent {

    /** 엔진 이름 (화면 표시용). */
    String name();

    /** 지금 쓸 수 있는가와 이유. */
    Health health();

    /**
     * 한 차례 답을 만든다. 끝날 때까지 막고, 그동안 listener 로 글 조각과 도구 사용을 알린다.
     * 취소는 handle.cancel() 로 한다.
     */
    ChatResult run(ChatRequest request, ChatListener listener, RunHandle handle);

    record Health(boolean available, String detail) {
    }
}
