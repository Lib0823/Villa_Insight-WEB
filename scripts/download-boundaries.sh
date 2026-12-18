#!/usr/bin/env bash
# 행정동 경계 GeoJSON(vuski/admdongkor) 내려받기. 약 35MB, 저장소에는 커밋하지 않는다.
set -euo pipefail

VERSION="${1:-ver20261001}"
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
DEST="$ROOT/data/raw/HangJeongDong_${VERSION}.geojson"
URL="https://raw.githubusercontent.com/vuski/admdongkor/master/${VERSION}/HangJeongDong_${VERSION}.geojson"

mkdir -p "$ROOT/data/raw"
if [[ -s "$DEST" ]]; then
  echo "이미 있습니다: $DEST"
  exit 0
fi
echo "내려받는 중: $URL"
curl -fL --retry 3 -o "$DEST.part" "$URL"
mv "$DEST.part" "$DEST"
echo "완료: $DEST"
if [[ "$VERSION" != "ver20261001" ]]; then
  echo "다른 버전을 쓰면 .env 에 BOUNDARY_GEOJSON_PATH=$DEST 를 넣으세요."
fi
