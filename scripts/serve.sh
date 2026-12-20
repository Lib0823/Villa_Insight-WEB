#!/usr/bin/env bash
# 서비스 전체를 한 번에 띄운다: Colima → DB·Redis·ES(docker compose) → 화면 빌드 → 백엔드(8080, 화면+API).
# 재시동 자동 실행(launchd)에서도 이 스크립트를 쓴다. 백엔드는 포그라운드로 돌고, 꺼지면 launchd 가 다시 띄운다.
# 화면이나 백엔드 코드가 바뀌었으면 다음 실행 때 다시 빌드한다.
set -euo pipefail
export PATH="/opt/homebrew/bin:/usr/local/bin:$PATH"
cd "$(dirname "$0")/.."
ROOT="$(pwd)"

log() { echo "[$(date '+%F %T')] $*"; }

if ! colima status >/dev/null 2>&1; then
  log "Colima 시작"
  colima start
fi
for _ in $(seq 1 30); do docker info >/dev/null 2>&1 && break; sleep 2; done

log "DB·Redis·Elasticsearch 시작"
docker compose up -d

newer() { # $1 보다 새 파일이 $2.. 아래에 있으면 참
  [ ! -e "$1" ] && return 0
  [ -n "$(find "${@:2}" -newer "$1" -type f -not -path '*/node_modules/*' -print -quit 2>/dev/null)" ]
}

if newer frontend/dist/index.html frontend/src frontend/public frontend/index.html; then
  log "화면 빌드"
  (cd frontend && { [ -d node_modules ] || npm ci; } && npm run build)
fi

JAR="$(ls backend/build/libs/villa-insight-backend-*.jar 2>/dev/null | grep -v plain | head -1 || true)"
if [ -z "$JAR" ] || newer "$JAR" backend/src backend/build.gradle*; then
  log "백엔드 빌드"
  (cd backend && ./gradlew bootJar -q --console=plain < /dev/null)
  JAR="$(ls backend/build/libs/villa-insight-backend-*.jar | grep -v plain | head -1)"
fi

if lsof -ti tcp:8080 -sTCP:LISTEN >/dev/null 2>&1; then
  log "8080 이 이미 사용 중입니다. 다른 백엔드를 먼저 끄세요."
  exit 1
fi

log "백엔드 시작: $JAR"
cd "$ROOT/backend"   # application.yml 이 ../.env 를 읽는다
exec java -jar "$ROOT/$JAR"
