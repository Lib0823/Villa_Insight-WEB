# Villa Insight

빌라(연립·다세대) 매수 판단을 돕는 투자 대시보드입니다. 행정동 단위 점수 지도, 매물 분석(점수·리스크·6년 보유 시뮬레이션), 동·매물 나란히 비교, 투자 계산기(수익률·현금흐름, 전세 안전 진단, 대출 상환), 내 조건 기반 세금·대출·규제 안내, 관심 목록과 알림을 제공합니다.

API 키 없이도 **샘플 모드**로 모든 화면이 동작합니다. 키를 넣고 `APP_DATA_MODE=live` 로 바꾸면 국토부 실거래가 등 공공 API에서 데이터를 수집합니다.

## 구성

| 영역 | 기술 |
|------|------|
| Backend | Java 21, Spring Boot 4, JPA(Hibernate 7), Flyway, SpringDoc |
| Frontend | Vue 3 (Composition API, TS), Vite, Pinia, Leaflet(OSM), Chart.js |
| DB/검색/캐시 | PostgreSQL 16 + PostGIS, Elasticsearch 8 (nori), Redis 7 |
| 인프라 | Docker Compose (Colima 에서 확인) |

```
backend/   Spring Boot API + 수집 배치
  common/    설정, 공통 유틸, 예외 처리
  region/    행정동 경계·주소 해석
  trade/     실거래 수집(국토부 API, 중복 제거 키) · 적재
  ingest/    수집 실행 기록, 스케줄러, 부트스트랩, 관리 API
  sample/    키 없이 쓰는 결정적 샘플 데이터 생성기
  score/     동 점수(11개 항목 백분위 합산 − 감점), 지도 API
  listing/   매물, 외부 매물 소스(온비드·LH), 분석(점수·리스크·판정·시뮬레이션)
  rule/      내 조건 프로필, 취득세·대출 계산, 규정 DSL, 규제지역
  zone/      지도 구역 레이어(정비사업·토지거래허가·용도지역·건축 제한 등), 브이월드 수집기
  search/    규정 전문 검색(ES nori, 실패 시 DB 검색)
  watch/     관심 목록, 저장 검색, 알림
frontend/  Vue 3 화면 (지도 / 비교 / 매물 분석 / 관심·알림 / 투자 계산기 / 세금·규제)
infra/     Elasticsearch(nori 플러그인) 이미지
scripts/   행정동 경계 파일 내려받기
```

## 실행 방법

필요한 것: Docker(Colima 또는 Docker Desktop), Java 21, Node.js 20+.

```bash
# 1. 환경 변수 (기본값으로 샘플 모드)
cp .env.example .env

# 2. 인프라
colima start            # Colima 사용 시
docker compose up -d

# 3. 행정동 경계 파일 (약 35MB, 커밋하지 않음)
./scripts/download-boundaries.sh

# 4. 백엔드 (http://localhost:8080, Swagger: /swagger-ui.html)
cd backend && ./gradlew bootRun

# 5. 프론트엔드 (http://localhost:5173)
cd frontend && npm install && npm run dev
```

백엔드가 처음 뜨면 경계 적재 → 샘플(또는 실데이터) 수집 → 동 점수 계산이 백그라운드로 돌아갑니다. 진행 상황은 화면 상단 상태 표시나 `GET /api/admin/status` 로 볼 수 있습니다. 샘플 모드 첫 적재는 약 1분 걸립니다.

### 테스트

```bash
cd backend && ./gradlew test
cd frontend && npm test && npm run build
```

### DB 초기화

```bash
docker compose down -v && docker compose up -d
```

## 데이터 모드와 API 키

| 변수 | 용도 |
|------|------|
| `APP_DATA_MODE` | `sample`(기본) 또는 `live` |
| `DATA_GO_KR_SERVICE_KEY` | 공공데이터포털 인증키(Decoding 키). 국토부 실거래가, 온비드, LH |
| `SEOUL_OPEN_API_KEY` | 서울 열린데이터광장: 정비구역 현황, 결정고시, 고시공고 (선택) |
| `VWORLD_API_KEY`, `VWORLD_DOMAIN` | 브이월드 2D 데이터·3D 지도 API: 용도지역·지구 경계, 정비구역 실제 경계, 매물 "3D로 보기" (선택). 3D 지도는 키 발급 때 등록한 도메인에서만 열린다 |
| `KAKAO_REST_API_KEY` | 주소 → 좌표 (선택) |
| `COLLECT_LAWD_CODES` | 수집할 시군구 코드(5자리, 쉼표 구분). 비우면 서울 25개 구 |

공공데이터포털에서 활용 신청이 필요한 API:

- 국토교통부 연립다세대 매매 / 전월세 실거래가
- 국토교통부 아파트 매매 실거래가
- 국토교통부 오피스텔 매매 / 전월세 실거래가
- (선택) 한국자산관리공사_온비드 부동산 물건목록 조회서비스(data.go.kr/data/15157207), LH 분양임대 공고

수집 주기: 매일 04:30 최근 3개월 재수집(첫 실행은 24개월), 매시 5분 외부 매물 동기화, 매일 06:00 점수 재계산, 매주 일요일 05:00 규제·지정 구역 갱신.

### 지도 구역 레이어

지도 오른쪽 위 레이어 패널에서 그룹 단위로 켜고 끕니다. 기본으로는 정비사업만 켜져 있습니다.

| 그룹 | 구역 | 출처(live) |
|------|------|-----------|
| 정비사업 | 재개발, 재건축, 모아타운, 신속통합기획 (권리산정기준일·단계) | 서울 정비사업 현황 `upisRebuild` + 결정고시 |
| 거래 규제 | 토지거래허가구역 | 고시·공고 본문의 지정기간과 구역 이름 |
| 용도지역 | 제1·2·3종일반주거, 준주거, 기타 | 브이월드 `LT_C_UQ111` |
| 도시계획 | 지구단위계획구역, 개발행위허가제한지역 | `LT_C_UPISUQ161`, `LT_C_UPISUQ171` |
| 건축 제한 | 고도·경관·방화지구, 개발제한구역, 도시자연공원구역 | `LT_C_UQ123`, `LT_C_UQ121`, `LT_C_UQ124`, `LT_C_UD801`, `LT_C_UQ162` |
| 재해 | 재해위험지구 | `LT_C_UP201` |
| 신규 공급 | 입주 예정 단지 | 공급 테이블 |

색과 투자 의미는 `backend/.../zone/domain/ZoneLayer.java` 한곳에서 정합니다. 동을 고르면 그 동과 겹치는 구역과 면적 비율이 패널에 나옵니다.

### 실키 적용 시 확인할 것

- 국토부 실거래 API는 공식 응답 필드명 기준으로 구현했고 XML 파싱 단위 테스트가 있습니다. 실제 키로 한 번 수집해 `GET /api/admin/runs` 의 결과를 확인하세요.
- 공시가 배수는 공동주택 공시가격 파일로 채웁니다(API 는 브이월드 전용). [국토교통부_주택 공시가격 정보](https://www.data.go.kr/data/3073746/fileData.do) zip 을 `data/raw/official-price/official_price_2026.zip` 에 두면 live 첫 기동 때 대상 시도분만 적재합니다(`OFFICIAL_PRICE_ZIP` 로 경로 변경, 수동 `POST /api/admin/ingest/official-prices`).
- 온비드 어댑터는 공공데이터포털 명세(OnbidRlstListSrvc2) 기준입니다. LH 어댑터는 응답 필드명을 문서 기준으로 추정해 작성해서 실키로 한 번 확인해야 합니다.
- 브이월드 수집기는 공식 API 문서(요청 파라미터, `uname`/`dgm_nm` 속성) 기준으로 작성했고 응답 파싱 단위 테스트가 있습니다. 실키로 한 번 수집해 `POST /api/admin/ingest/zones` 결과를 확인하세요.

### 서울시 정비구역·고시 수집

스크래핑 없이 서울 열린데이터광장 공식 Open API(이용 제한 없음) 세 가지를 씁니다. 서울시 누리집 게시판은 robots.txt 가 수집을 막아 쓰지 않습니다.

| 출처 (어댑터) | 서비스 | 쓰는 곳 |
|------|------|------|
| 정비사업 현황 (`SeoulUpisRebuildAdapter`) | `upisRebuild`, 일간 | 정비구역 목록·유형·면적·대표 지번 |
| 도시계획 결정고시 (`SeoulUpisAnnouncementAdapter`) | `upisAnnouncement`, 최신순 | 정비구역 지정·변경 고시. 사업 코드로 구역과 바로 이어짐 |
| 고시공고 (`SeoulNoticeAdapter`) | `tvvWcmBoardB0277New`, 최신순 | 토지거래허가 지정 공고, 권리산정기준일, 모아타운·신속통합기획 |

- 매일 07:10 수집하고, `POST /api/admin/ingest/notices` 로 바로 돌릴 수 있습니다.
- 고시는 키워드로 분류하고(`NoticeCategory`), 본문의 구역 이름·사업 코드로 구역과 잇습니다. 토지거래허가는 지정기간 만료일, 권리산정기준일은 날짜를 구역에 반영합니다. 만료된 허가구역은 자동으로 풉니다.
- 정비구역 공개 데이터에는 경계 좌표가 없습니다. 브이월드 주소 API로 대표 지번 좌표를 구하고 면적만큼의 원으로 그리며, 화면에 "위치 근사"로 표시합니다. 브이월드 키가 없으면 정비구역은 지도에 올라가지 않고 고시만 쌓입니다.
- 2010년 이전에 마지막으로 결정된 구역은 이미 끝난 사업으로 보고 뺍니다(`app.seoul.rebuild-since-year`). 데이터에 사업 단계가 없어 단계는 "정비구역지정"으로 둡니다.
- 새 출처(자치구 고시공고 API 등)는 `NoticeSourceAdapter` 또는 `ZoneSourceAdapter` 를 구현한 빈만 추가하면 됩니다.
- 실거래의 법정동 → 행정동 매핑은 법정동명 일치로 근사합니다. 한 법정동이 여러 행정동에 걸친 곳은 대표 행정동 하나로 묶입니다.
- 규제지역·세율·대출 규정은 2026-06-01 기준 시드 데이터입니다. 규제 화면의 "재확인 필요" 표시를 보고 갱신하세요.

## 채팅 도우미 (Claude Code)

PC 에서는 화면 오른쪽에 고정된 칸으로 늘 함께 보이고(접기 › 로 얇게 접을 수 있음, 상태 기억), 휴대폰에서는 오른쪽 아래 **물어보기** 버튼으로 전체 화면을 엽니다. 숫자·용어를 쉬운 말로 풀어 주는 도우미이고, 별도 모델이나 API 키 없이 **이 PC 에 설치·로그인된 Claude Code** 로 답합니다.

동작 방식
- 화면마다 "지금 보고 있는 것" 요약(선택한 동의 점수·구역·고시, 매물 분석 결과, 내 조건, 관심 목록 등)을 메시지와 함께 보냅니다. "이 동", "이 매물" 같은 말이 그 화면을 가리킵니다.
- 서버가 질문마다 `claude -p` 를 띄우고, 같은 대화는 Claude Code 세션을 이어 갑니다(`--resume`). 답은 SSE 로 흘려 화면에 바로 보입니다.
- Claude Code 는 서버의 **읽기 전용 MCP 도구**(`/mcp`)로 서비스 데이터를 직접 찾아본 뒤 답합니다. 도구는 화면이 쓰는 API 와 같은 코드를 불러 화면과 숫자가 같습니다: 지역 찾기, 동 점수·추이·구역·고시, 추천 순위, 지역 통계, 동 비교, 매물 목록·분석, 관심 목록, 내 조건, 세금·대출 요약, 규정 검색, 점수 설명서.
- 화면 요약만으로는 "서울에서 가장 ~한 곳" 같은 질문에 답할 수 없어서, 전체 데이터를 훑는 도구도 둡니다: 데이터 현황(`get_data_overview`), 서울 전체 동 조건 검색·정렬(`query_regions`, 11개 항목 원값·백분위와 점수·중위가 등으로 거르고 정렬), 구별 집계(`district_stats`), 고시·정비구역·매물·규정·지역 통합 키워드 검색(`search_all`). 미리 넣어 두는 RAG 대신, 질문마다 Claude Code 가 필요한 데이터를 직접 조회하는 방식입니다.
- 점수 항목·감점·구역 설명은 코드의 정의(enum)에서 만들어 프롬프트에 넣습니다.
- 지난 대화는 대화 목록(☰)에서 다시 열거나 지울 수 있습니다.

안전장치
- 내장 도구(파일·셸·웹)는 하나도 주지 않고(`--tools ""`), 이 서버 MCP 도구만 허용합니다(`--strict-mcp-config`, `--permission-mode dontAsk`).
- 사용자·프로젝트 설정(훅, CLAUDE.md, allow 규칙)은 싣지 않고(`--setting-sources ""`), 빈 임시 폴더에서, 서비스 비밀값(API 키·DB 비밀번호 등)을 뺀 환경으로 띄웁니다.
- `/mcp` 는 서버가 켜질 때 만든 토큰이 있어야 하고, 이 PC(루프백)에서 직접 온 요청만 받습니다.
- 채팅은 이 PC 의 Claude 계정을 쓰므로 터널 등 외부 주소에서는 꺼 둡니다(`CHAT_ALLOW_REMOTE`, 또는 로그인을 켜면 허용).
- 동시에 2개 답까지, 한 답에 최대 180초·도구 호출 12턴입니다(`app.chat.*`).

엔진 바꾸기: 채팅은 `ChatAgent` 인터페이스에만 기대고, Claude Code 구현은 `chat/agent/ClaudeCodeChatAgent` 에 모여 있습니다. 다른 엔진은 이 인터페이스를 구현한 빈을 추가하고 `CHAT_ENGINE` 으로 고르면 됩니다. Claude Code 가 없으면 버튼은 그대로 보이고 이유를 안내합니다.

## 주의

이 서비스의 점수와 세금·대출 계산은 참고용이며 법률·세무·투자 자문이 아닙니다.

## 외부에서 접속하기 (이 Mac에서)

1. 로그인이 필요하면 `.env` 에 `APP_AUTH_PASSWORD` 를 넣습니다(아이디는 `APP_AUTH_USER`, 기본 `villa`). 비워 두면 로그인 없이 열립니다(MVP 기본값).
2. 서비스 전체를 띄웁니다: `./scripts/serve.sh` (Colima, docker compose, 화면·백엔드 빌드, 백엔드 8080)
3. 다른 터미널에서 `./scripts/share.sh` 를 실행합니다.
   - `.env` 에 `NGROK_DOMAIN` 이 있으면 ngrok 고정 도메인(`https://<NGROK_DOMAIN>`)으로 엽니다. 처음 한 번 `brew install ngrok` 와 `ngrok config add-authtoken <토큰>` 이 필요합니다(토큰은 저장소 밖 ngrok 설정에 저장).
   - 없으면 Cloudflare 임시 주소(`https://….trycloudflare.com`, 실행할 때마다 바뀜)로 엽니다.
4. 브이월드 3D 지도는 키에 등록한 서비스 URL 에서만 열립니다. 고정 도메인을 브이월드 키에 등록하고 `.env` 의 `VWORLD_DOMAIN` 을 `https://<NGROK_DOMAIN>` 으로 맞추세요.

재시동 뒤에도 자동으로 뜨게 하려면 `./scripts/install-autostart.sh` 를 한 번 실행합니다(launchd 에 serve.sh, share.sh 등록, 꺼지면 다시 띄움). 로그는 `~/Library/Logs/villa-insight/`, 해제는 `./scripts/install-autostart.sh --uninstall`.

- 백엔드가 빌드된 화면(`frontend/dist`)과 API를 한 주소로 내보냅니다. 비밀번호를 넣으면 모든 요청에 로그인(HTTP Basic)을 요구합니다.
- 전원 연결 시 잠자기 방지를 켜 두면 화면이 꺼져도 계속 돕니다. 와이파이가 끊기면 터널은 다시 연결될 때까지 끊깁니다.
