#!/usr/bin/env bash
# Mac 에 로그인하면(재시동 포함) 서비스와 외부 터널이 자동으로 뜨게 launchd 에 등록한다.
#   com.villainsight.app    : scripts/serve.sh  (꺼지면 다시 띄움)
#   com.villainsight.tunnel : scripts/share.sh  (꺼지면 다시 띄움)
# 로그: ~/Library/Logs/villa-insight/{app,tunnel}.log
# 해제: scripts/install-autostart.sh --uninstall
set -euo pipefail
cd "$(dirname "$0")/.."
ROOT="$(pwd)"
AGENTS="$HOME/Library/LaunchAgents"
LOGS="$HOME/Library/Logs/villa-insight"
UID_NUM="$(id -u)"

unload() {
  for name in app tunnel; do
    launchctl bootout "gui/$UID_NUM/com.villainsight.$name" 2>/dev/null || true
    rm -f "$AGENTS/com.villainsight.$name.plist"
  done
}

if [ "${1:-}" = "--uninstall" ]; then
  unload
  echo "자동 실행을 해제했습니다."
  exit 0
fi

mkdir -p "$AGENTS" "$LOGS"
unload

write_plist() { # name script
  cat > "$AGENTS/com.villainsight.$1.plist" <<PLIST
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0">
<dict>
  <key>Label</key><string>com.villainsight.$1</string>
  <key>ProgramArguments</key>
  <array><string>/bin/bash</string><string>$ROOT/scripts/$2</string></array>
  <key>WorkingDirectory</key><string>$ROOT</string>
  <key>RunAtLoad</key><true/>
  <key>KeepAlive</key><true/>
  <key>ThrottleInterval</key><integer>30</integer>
  <key>StandardOutPath</key><string>$LOGS/$1.log</string>
  <key>StandardErrorPath</key><string>$LOGS/$1.log</string>
</dict>
</plist>
PLIST
  launchctl bootstrap "gui/$UID_NUM" "$AGENTS/com.villainsight.$1.plist"
}

write_plist app serve.sh
write_plist tunnel share.sh
echo "등록했습니다. 로그: $LOGS"
