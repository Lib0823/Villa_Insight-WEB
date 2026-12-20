#!/usr/bin/env bash
# 이 Mac에서 서비스를 외부에 연다.
# - .env 에 NGROK_DOMAIN 이 있으면 ngrok 고정 도메인(https://<NGROK_DOMAIN>, 주소가 안 바뀜)
# - 없으면 Cloudflare 임시 터널(https://*.trycloudflare.com, 실행할 때마다 주소가 바뀜)
# 백엔드(8080)가 떠 있어야 한다: scripts/serve.sh. 뜰 때까지 기다린 뒤 연다(재시동 자동 실행용).
# 브이월드 3D 지도는 키에 등록한 주소에서만 열리므로, ngrok 도메인을 브이월드 키의 서비스 URL 로 등록하고
# .env 의 VWORLD_DOMAIN 도 그 주소로 맞춰야 한다.
# ngrok 인증은 한 번만: ngrok config add-authtoken <토큰> (토큰은 ~/Library/Application Support/ngrok 에 저장, 저장소 밖)
set -euo pipefail
export PATH="/opt/homebrew/bin:/usr/local/bin:$PATH"
cd "$(dirname "$0")/.."

env_value() { grep -E "^$1=" .env 2>/dev/null | tail -1 | cut -d= -f2- | tr -d '"' || true; }

if [ -z "$(env_value APP_AUTH_PASSWORD)" ]; then
  echo "주의: .env 에 APP_AUTH_PASSWORD 가 없어 로그인 없이 누구나 접속할 수 있습니다." >&2
fi

echo "백엔드(8080) 대기 중…" >&2
for _ in $(seq 1 180); do
  curl -sf -o /dev/null http://localhost:8080/actuator/health && break
  sleep 5
done
curl -sf -o /dev/null http://localhost:8080/actuator/health || {
  echo "백엔드(8080)가 15분 동안 안 떴습니다. scripts/serve.sh 를 확인하세요." >&2
  exit 1
}

DOMAIN="$(env_value NGROK_DOMAIN)"
if [ -n "$DOMAIN" ]; then
  command -v ngrok >/dev/null || { echo "ngrok 이 없습니다: brew install ngrok" >&2; exit 1; }
  echo "공개 주소: https://$DOMAIN" >&2
  exec ngrok http --url="$DOMAIN" --log=stdout 8080
fi

command -v cloudflared >/dev/null || { echo "cloudflared 가 없습니다: brew install cloudflared" >&2; exit 1; }
exec cloudflared tunnel --no-autoupdate --url http://localhost:8080
