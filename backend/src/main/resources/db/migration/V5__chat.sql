-- 서비스 안 채팅(Claude Code). 대화는 Claude Code 세션(claude_session_id)으로 이어 가고, 화면에 다시 그리려고 메시지를 남긴다.
CREATE TABLE chat_session (
    id                  UUID         PRIMARY KEY,
    title               VARCHAR(100),
    claude_session_id   UUID,
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at          TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE chat_message (
    id                  BIGSERIAL    PRIMARY KEY,
    session_id          UUID         NOT NULL REFERENCES chat_session (id) ON DELETE CASCADE,
    role                VARCHAR(10)  NOT NULL,
    content             TEXT         NOT NULL,
    -- 사용자가 보내던 순간의 화면 맥락(JSON). 답을 다시 확인할 때 쓴다.
    page_context        JSONB,
    tools               TEXT[]       NOT NULL DEFAULT '{}',
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX idx_chat_message_session ON chat_message (session_id, id);
