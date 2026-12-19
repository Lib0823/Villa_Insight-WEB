package com.villainsight.chat.agent;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Claude Code 실행 파일 찾기. 경로를 박아 두지 않는다.
 * 설정값(CLAUDE_EXE_COMMAND) → PATH → ~/.local/bin → Homebrew·/usr/local/bin → ~/.claude/local 순서.
 */
public final class ClaudeLocator {

    private ClaudeLocator() {
    }

    public static Optional<Path> locate(String configured, String pathEnv, String home) {
        if (configured != null && !configured.isBlank()) {
            Path p = Path.of(configured.trim());
            return Files.isExecutable(p) ? Optional.of(p) : Optional.empty();
        }
        List<Path> candidates = new ArrayList<>();
        if (pathEnv != null) {
            for (String dir : pathEnv.split(java.io.File.pathSeparator)) {
                if (!dir.isBlank()) {
                    candidates.add(Path.of(dir, "claude"));
                }
            }
        }
        if (home != null) {
            candidates.add(Path.of(home, ".local", "bin", "claude"));
        }
        candidates.add(Path.of("/opt/homebrew/bin/claude"));
        candidates.add(Path.of("/usr/local/bin/claude"));
        if (home != null) {
            candidates.add(Path.of(home, ".claude", "local", "claude"));
        }
        return candidates.stream().filter(Files::isExecutable).findFirst();
    }
}
