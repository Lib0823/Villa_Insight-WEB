package com.villainsight.chat.api;

import java.util.List;
import tools.jackson.databind.JsonNode;

public final class ChatDtos {

    private ChatDtos() {
    }

    /** 채팅 사용 가능 여부. available=false 면 화면은 detail 을 보여 준다. */
    public record ChatStatus(boolean available, String engine, String detail) {
    }

    /** 대화 목록 한 줄. preview 는 마지막 메시지 앞부분. */
    public record ChatSessionSummary(String id, String title, String preview, int messageCount, String updatedAt) {
    }

    public record ChatSessionView(String id, String title, List<ChatMessageView> messages) {
    }

    public record ChatMessageView(String role, String content, List<String> tools, String createdAt) {
    }

    /**
     * 메시지 보내기.
     *
     * @param text    질문
     * @param context 사용자가 지금 보고 있는 화면 요약(화면이 만든 JSON 객체)
     */
    public record SendMessage(String text, JsonNode context) {
    }
}
