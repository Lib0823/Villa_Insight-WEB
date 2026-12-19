package com.villainsight.chat.agent;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ChatAgentSupportTest {

    @TempDir
    Path dir;

    @Test
    void 설정값이_있으면_그_경로만_보고_없으면_PATH에서_찾는다() throws IOException {
        Path exe = Files.createFile(dir.resolve("claude"),
                PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rwxr-xr-x")));

        assertThat(ClaudeLocator.locate(exe.toString(), null, null)).contains(exe);
        assertThat(ClaudeLocator.locate(dir.resolve("none").toString(), dir.toString(), null)).isEmpty();
        assertThat(ClaudeLocator.locate("", "/nowhere:" + dir, null)).contains(exe);
    }

    @Test
    void 서비스_비밀값은_넘기지_않고_기본_환경은_남긴다() {
        Map<String, String> env = ChildEnv.clean(Map.of(
                "HOME", "/Users/a", "PATH", "/bin", "LANG", "ko_KR.UTF-8",
                "SEOUL_OPEN_API_KEY", "x", "VWORLD_API_KEY", "x", "DB_PASSWORD", "x", "GITHUB_TOKEN", "x",
                "APP_AUTH_PASSWORD", "x", "SPRING_PROFILES_ACTIVE", "x", "CLAUDE_CONFIG_DIR", "/c"));

        assertThat(env).containsOnlyKeys("HOME", "PATH", "LANG", "CLAUDE_CONFIG_DIR");
    }
}
