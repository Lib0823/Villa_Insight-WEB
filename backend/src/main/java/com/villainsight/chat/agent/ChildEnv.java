package com.villainsight.chat.agent;

import java.util.HashMap;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Claude Code 에 넘길 환경 변수. 이 서비스의 비밀값(공공데이터·브이월드·서울 키, DB 비밀번호 등)은 빼고 넘긴다.
 * Claude Code 로그인 정보는 사용자 홈(~/.claude)에 있으니 HOME, PATH 같은 기본값만 있으면 된다.
 */
public final class ChildEnv {

    private static final Pattern SECRET = Pattern.compile(
            "(?i).*(KEY|TOKEN|SECRET|PASSWORD|PASSWD|CREDENTIAL|AUTH).*");
    /** Claude Code 자체가 쓰는 값은 남긴다(사용자가 일부러 넣은 설정). */
    private static final Pattern KEEP = Pattern.compile("^(CLAUDE_CONFIG_DIR|CLAUDE_CODE_.*)$");
    /** 이 서비스 설정은 넘기지 않는다. */
    private static final Pattern APP = Pattern.compile(
            "^(SPRING_.*|APP_.*|DB_.*|POSTGRES_.*|REDIS_.*|ELASTIC.*|SEOUL_.*|VWORLD_.*|KAKAO_.*|PUBLIC_DATA_.*|"
                    + "COLLECT_.*|CHAT_.*|FRONTEND_.*|BOUNDARY_.*)$");

    private ChildEnv() {
    }

    public static Map<String, String> clean(Map<String, String> env) {
        Map<String, String> out = new HashMap<>();
        env.forEach((k, v) -> {
            if (KEEP.matcher(k).matches() || (!SECRET.matcher(k).matches() && !APP.matcher(k).matches())) {
                out.put(k, v);
            }
        });
        return out;
    }
}
