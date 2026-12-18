#!/usr/bin/env bash
# 이 Mac에서 서비스를 외부에 임시로 연다 (Cloudflare quick tunnel, 계정 불필요).
# 1) 화면을 빌드해 백엔드가 한 주소(8080)로 화면+API를 내보내게 하고
# 2) cloudflared 로 https://*.trycloudflare.com 주소를 만든다.
# 백엔드는 미리 띄워 두어야 한다(cd backend && ./gradlew bootRun). .env 의 APP_AUTH_PASSWORD 가 있으면 로그인이 걸린다(MVP 기간에는 비워 둠).
# 끄려면 Ctrl+C. Mac이 잠들거나 Colima가 멈추면 접속이 끊긴다. 주소는 실행할 때마다 바뀐다.
set -euo pipefail
cd "$(dirname "$0")/.."

if ! grep -qE '^APP_AUTH_PASSWORD=.+' .env 2>/dev/null; then
  echo "주의: .env 에 APP_AUTH_PASSWORD 가 없어 로그인 없이 누구나 접속할 수 있습니다." >&2
fi
command -v cloudflared >/dev/null || { echo "cloudflared 가 없습니다: brew install cloudflared" >&2; exit 1; }

(cd frontend && npm run build >/dev/null)
curl -sf -o /dev/null http://localhost:8080/actuator/health || {
  echo "백엔드(8080)가 꺼져 있습니다. 먼저 backend 에서 ./gradlew bootRun 을 실행하세요." >&2
  exit 1
}
exec cloudflared tunnel --no-autoupdate --url http://localhost:8080
