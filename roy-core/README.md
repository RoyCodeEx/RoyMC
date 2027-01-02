# RoyCore — Paper 26.3 포탈 + 출석 달력 + 마을 등록 + 탑 게시판 + 개인 금고 + 개인 구역 보호(+방명록) + 아늑함(Cozy) 등급 + 낚시 도감 + 업적 칭호 코어 플러그인 (v1.8.1)

Paper **26.3** / **Java 25** / **Gradle Kotlin DSL** 기준으로 만든 RoyCore 플러그인입니다.
포탈과 출석부(1~30일 달력 GUI)를 한 플러그인으로 묶고, 앞으로 만들 **RoyRPG · RoyVisual**이 `depend: [RoyCore]`로 그대로 붙을 수 있도록 SQLite·잔액 서비스·공용 NamespacedKey·상점 확장 훅을 public API로 열어 두었습니다.

> **소속 모듈**: 이 문서는 `RoyMC` 모노레포의 1차 코어 모듈 **`roy-core/`** 문서입니다. 저장소 전체 구조·공통 빌드·새 모듈 활성화 방법은 루트 [`README.md`](../README.md)를 참고하세요.

---

## 1. 변경 이력

버전별 상세 변경 요약·업그레이드 참고·자동 검증 결과는 [`roy-core/CHANGELOG.md`](CHANGELOG.md)에 분리해 두었습니다.

- **현재 버전**: `1.8.1` — **낚시 대어(cm) 기록 & 깜짝 낚임 + 업적 칭호 GUI** — `/roycore fish` 27칸 낚시 도감 GUI(어종 4종 대구·연어·열대어·복어 · 내 최고/서버 최고/총 마릿수) · 제곱 편향 길이 분포 · 등급 일반/대어(90%↑)/전설어(98%↑) · 아이템 PDC(`fish_length_cm`·`fish_species`·`fish_catcher`)+로어 · `roycore_fish_records`/`roycore_fish_server_records` · 서버 신기록 방송 · 깜짝 낚임(기본 4% · 열린 물 · 30초 쿨다운 · 대기 보관함 폴백 · RoyRPG 에고 파편 안전 리플렉션) · `/roycore fish top [어종]` · `/roycore title` 27칸 칭호 GUI · 칭호 12종(config 편집) 자동 해금 · 채팅 접두사 `[칭호]`·탭 리스트·OP `grant`/`revoke` · `roycore_player_titles`/`roycore_active_title` · `config-version 16`. 상세는 [`CHANGELOG.md`의 1.8.1 절](CHANGELOG.md).
- **이전 버전**: `1.8.0` — 아늑함(Cozy) 등급(Homestead Phase 1) — `/roycore cozy` 27칸 GUI · 침대 앵커 · 25×13×25 분할 스캔 · 점수 100점 · 등급 Lv.0~5 · 모닥불 회복 배율 · 외출 보너스 4종 · `CozyApi` · ZoneGui 버튼 · `config-version 15`.
- **이전 버전**: `1.7.6` — 출석 상점 **9×5(45칸)** 레이아웃 개편 · `오늘의 식량 (일일 무료)` · `config-version 14`.

---

## 2. 3단 로드맵

| 단계 | 모듈 폴더 | 플러그인 | 담당 기능 | 의존 관계 |
|---|---|---|---|---|
| 1차 | `roy-core` | **RoyCore** | 공통 PDC·SQLite, 출석 달력·상점, 포탈(귀환 주문서·마을 포탈·복귀 영역) | 없음 |
| 2차 | `roy-rpg` | **RoyRPG** | 보조 직업, 스킬, 특수 인챈트 북 | `compileOnly(project(":roy-core"))` + `depend: [RoyCore]` |
| 3차 | `roy-visual` | **RoyVisual** | 계절, 코스튬 (리소스팩·패킷 의존) | `compileOnly(project(":roy-core"))` + `depend: [RoyCore]` |

RoyRPG / RoyVisual의 `plugin.yml`에는 아래처럼 선언하면 됩니다.

```yaml
depend: [RoyCore]
api-version: '26.3'
```

각 모듈의 `build.gradle.kts`에서는 `compileOnly(project(":roy-core"))`로 이 코어 모듈의 클래스를 참조합니다. 서버에는 `RoyCore-1.8.1.jar`와 각 모듈 jar를 함께 넣으면 됩니다. `roy-rpg` · `roy-visual` 설치는 루트 `README.md`의 ‘빠른 시작’을 참고하세요.

---

## 3. 요구 사항 & 빌드

- **JDK 25** (Temurin/Adoptium 25 권장)
- 인터넷 연결: 첫 빌드 때 Gradle 9.8.1과 Paper API `26.3.build.+`(현재 `26.3.build.278-stable`)를 내려받습니다.
- 표준 Gradle Wrapper(`gradlew`, `gradlew.bat`, `gradle/wrapper/`)는 모노레포 루트에 있습니다.
- 공통 저장소(mavenCentral·PaperMC)와 Java 25 툴체인·UTF-8 인코딩은 루트 `build.gradle.kts`의 `subprojects` 블록에서 상속됩니다.

### Windows에서 한 번에 빌드
저장소 루트에서 **`build.bat` 더블클릭** → Java 25 확인 → `gradlew.bat clean build --no-daemon` → `roy-core\build\libs\RoyCore-1.8.1.jar`.

### 명령줄에서 빌드 (저장소 루트에서 실행)
```bat
:: Windows
set JAVA_HOME=C:\Program Files\Eclipse Adoptium\jdk-25.0.5.1-hotspot
gradlew.bat :roy-core:build
:: 전체 모듈 빌드: gradlew.bat build
```
```bash
# Linux / macOS
export JAVA_HOME=/path/to/jdk-25
./gradlew :roy-core:build       # 이 모듈만 빌드
./gradlew clean build           # settings.gradle.kts에 include된 모든 모듈을 clean 후 빌드
```
성공하면 **`roy-core/build/libs/RoyCore-1.8.1.jar`** 가 생성됩니다.

> 빌드 결과물(jar)은 저장소에 커밋하지 않습니다(`.gitignore`의 `*.jar` — Gradle wrapper jar만 예외).

> **이 저장소에서 확인한 것**: JDK 25.0.5.1 + Gradle 9.8.1 오프라인 컴파일·jar 빌드 성공(경고 0), Paper 26.3 build 278 테스트 서버에서 1.2.1 자동 검증 통과(마이그레이션 53건·신규 50건, 실패 0, 예외 0) — 1.2.0 config(`config-version: 3`) → `config-v1.2.0.bak.yml` 백업 후 v4 교체·DB 행 유지, `FILLED_MAP` 주문서 생성·`MapView`/`ScrollMapRenderer` 부착·잠금, 128×128 픽셀 검증(배경·테두리·모서리·마법진 링·포탈 소용돌이·도트 글자 `귀환` 마스크·그림자·색 수), 1회 렌더 플래그, SQLite map-id 저장과 **재부팅 후 같은 map-id 복원 + 새 렌더러 재장착**, 기존 `PAPER`+PDC 주문서 인식·채널링 시작, `custom-map: false`(PAPER·16장 스택) 분기. 게임 클라이언트 접속이 필요한 부분(지도 인게임 표시, 손에 든 지도 모습, 상점 구매·조합 결과물)은 아래 10장 체크리스트로 직접 확인해 주세요.

---

## 4. 서버 적용 & 첫 설정

1. Paper 26.3 서버의 `plugins/`에 `RoyCore-1.8.1.jar`를 복사하고 서버를 재시작합니다.
2. `plugins/RoyCore/config.yml`과 `roycore.db`가 자동 생성됩니다.
   - 1.2.1에서 올라오면 기존 `config.yml`은 `config-v1.2.1.bak.yml`로 백업되고 새 1.2.2 기본 설정이 생성됩니다. (DB 유지)
   - 1.1.0에서 올라오면 `config-v1.1.0.bak.yml`, 1.0.0에서 올라오면 `config-v1.0.0.bak.yml`로 백업됩니다.
   - 서버 로그에 `귀환 주문서 커스텀 맵 생성 — map-id=N`(첫 부팅) 또는 `복원 — map-id=N`(재부팅)이 찍힙니다.
3. 서버 안에서 OP가 아래를 차례로 실행합니다.

```text
/roycore portal setdest          ← 마을 도착 지점 (구 /roycore setspawn)
/roycore portal settownspot      ← 마을 포탈 8+12 슬롯의 중심 (미설정 시 setdest 위치 사용)
/roycore portal setreturn pos1   ← (선택) 로비 고정 복귀 포탈 영역 모서리 1
/roycore portal setreturn pos2   ← (선택) 모서리 2
/roycore give scroll <플레이어> 5
/roycore give townportal <플레이어>
```

4. `/roycore portal setreturn status`로 복귀 영역이 `활성화됨`으로 표시되는지 확인합니다.
5. 서버에 접속해 달력이 자동으로 열리는지, 오늘 칸을 클릭해 보상이 한 번만 지급되는지 확인합니다.

---

## 5. 아이템과 사용 흐름

### 5.1 귀환 주문서 (1회용 개인 귀환)

- 재질 **`FILLED_MAP`** (1.2.1, `portal.scroll.custom-map: true` 기본), 인챈트 광택, PDC 태그 `roycore:portal_scroll = v1` (마을 포탈과 구분됨).
  - 지도 그림은 코드(`ScrollMapRenderer`)로 그리는 **128×128 귀환 주문서 픽셀 아트** — 양피지 배경, 보라/금색 테두리·모서리 다이아, 중앙 마법진·포탈 소용돌이, 16×16 도트 글자 `귀환`. 리소스팩·이미지 파일이 필요 없습니다.
  - 같은 map-id를 쓰는 지도이므로 어느 플레이어가 봐도, 서버를 재시작해도 같은 그림입니다. 지도 아이템이라 **한 칸에 1장**만 겹칩니다.
  - 1.1.0·1.2.0에 발급된 `PAPER` + PDC 주문서도 판별·사용·소모가 그대로 동작합니다(등록된 조합법 결과만 새 그림 주문서).
  - `portal.scroll.custom-map: false`로 두면 그림 없이 config의 `material`(예: `PAPER`)을 그대로 사용합니다(`max-stack-size` 적용).
- **우클릭(공중·블록 모두, 주 손) → 3초 채널링**(`portal.channel-seconds`).
  - 이동(`portal.channel-move-tolerance` 초과) 또는 피격 시 취소.
  - 전투 쿨타임(10초) 중에는 시작 불가.
  - 채널링 중 손에서 주문서가 사라져도 취소.
- 완료 시:
  1. **텔레포트 전에 주문서 1장을 먼저 손에서 차감** (크리에이티브 제외, `portal.scroll.consume-on-use: true`)
     - `Multiverse-Inventories`처럼 월드 이동 시점의 인벤토리를 저장·교체하는 플러그인에서도 주문서가 확실히 소모됩니다.
     - 텔레포트가 `false`를 반환하면 차감했던 1장을 **즉시 원래대로 되돌립니다(롤백)**.
  2. `/roycore portal setdest` 목적지로 텔레포트
  3. 출발 위치를 월드별로 SQLite에 저장 (`roycore_portal_returns` + `roycore_portal_last_origin`)
- **블록 설치 없음** — 우클릭해도 블록을 설치/파괴하지 않습니다.
- 조합법(기본): `PEP / EOE / PEP` (P=엔더 진주, E=자수정 조각, O=엔더의 눈) → config `portal.scroll.recipe.*`에서 변경/비활성화 가능.
- 출석 상점에서 `10 코인`으로 구매 가능 (`attendance.shop.items.scroll`).
- **(1.7.5~1.7.6) 일일 무료 귀환주문서**: 출석 상점의 `free_scroll`(1.7.6부터 **4줄 29번** · 2줄 11번 귀환주문서 바로 아래 · `action: free_return_scroll` · `cost: 0`) — 하루 기본 **2회** 무료, **05:00 KST** 초기화(`shop.free-return-scroll.enabled: true`, `daily-limit: 2`). 수령 횟수는 DB `roycore_daily_free_claims(player_uuid, item_key, day_key, count)`에 영구 저장(재접속·재시작 유지). 로어 `오늘 남은 횟수: 2/2` → `1/2` → `오늘 무료 수령 완료 (0/2)`, 소진 후 클릭은 안내 메시지로 차단. 인벤토리가 가득 차면 기존 `grantItemsSafely` 대기 보관함으로 넘겨 분실 없이 지급하며, 지급 실패 시 차감한 1회를 되돌립니다. OP도 같은 일일 한도를 따릅니다(코인 0).
- **(1.7.6) 오늘의 식량 (일일 무료)**: 출석 상점 **4줄 33번**(2줄 15번 황금사과 바로 아래)의 `free_random_food`(`action: free_random_food` · `cost: 0`) — **하루 1회** 0코인, `shop.free-random-food.pool` **7종**(익힌 소고기·익힌 돼지고기·익힌 토끼고기·익힌 닭고기·익힌 연어·익힌 대구·익힌 양고기) 중 **무작위 1종 × `amount`(기본 10)개** 지급, **05:00 KST** 초기화. 기존 `DailyFreeClaimService`를 `item_key = free_random_food`로 재사용(원자적 차감 · 인벤 가득 참 → 대기 보관함 `/attendance claim` · 지급 실패 시 차감 되돌리기). 로어 `{free-status}` `오늘 남은 횟수: 1/1` → `오늘 무료 수령 완료 (0/1)` · 지급 시 채팅 `🍗 {item} {amount}개 무료 수령 완료! (오늘 남은 횟수 {remaining}/{limit})`. OP도 같은 한도.
- **(1.7.6) 출석 상점 9×5(45칸) 레이아웃**: `attendance.shop.rows: 5`. 1줄(0~8) 테두리 · **2줄(10~16) 기존 유료 7종 그대로** · 3줄(18~26) 여백 · **4줄(27~35) 일일 무료 2종**(29 무료 귀환주문서 · 33 오늘의 식량) · **5줄 36번 뒤로가기**(`/roy` 허브 등 `onBack`이 있을 때만 표시 · 기존 18번에서 이동)

### 5.2 마을 포탈 (디아블로식 양방향 포탈)

- 재질 `ENDER_EYE`, 인챈트 광택, PDC 태그 `roycore:town_portal = v1`.
- **최대 스택 1**, **개인당 1개 소지 한도**(`portal.town-portal.max-per-player: 1`).
  - 이미 1개를 소지하면 다음을 차단합니다: **줍기**(`EntityPickupItemEvent`), **제작**(`CraftItemEvent`), **출석 상점 구매**(구매 전 가드), **`/roycore give townportal`**(관리자가 `--force`를 붙이면 경고 로그와 함께 강제 지급).
  - 소지 판정은 인벤토리 36칸 + **오프핸드** + **커서(마우스에 든 아이템)** + 대기 보관함까지 확인합니다.
  - 잃어버리거나 파괴되면 조합이나 출석 상점(15 코인)으로 다시 만들 수 있습니다.
- **사용(우클릭, 공중·블록 모두, 주 손)**:
  - 즉시 두 지점을 잇는 양방향 포탈을 개방합니다. **블록은 설치/파괴하지 않습니다.**
    - **현장 끝**: 플레이어 앞(또는 발밑)의 안전한 공기 자리 1칸
    - **마을 끝**: `/roycore portal settownspot`(미설정 시 `setdest`) 중심에서 자동 배정되는 원형 슬롯
      - 안쪽 링: 반경 `3.5`칸 · `8`개 슬롯
      - 바깥쪽 링: 반경 `6.0`칸 · `12`개 슬롯 (안쪽이 다 찼을 때)
      - 슬롯마다 지면(서 있을 수 있는 자리)을 세로로 탐색하며, 모든 슬롯이 차 있으면 “빈 자리 없음” 안내
  - **1인 1포탈**: 새로 열면 같은 플레이어의 이전 포탈은 양쪽 끝 모두 깔끔하게 닫힙니다.
  - **유지 시간**: 기본 `180초` (`portal.town-portal.duration-seconds`). 만료 시 양쪽 끝 자동 정리 + 주인에게 안내.
  - **소모 여부**: 기본 **소모되지 않음**(재사용, `portal.town-portal.consume-on-use: false`). `true`로 바꾸면 **포탈을 여는 순간(텔레포트 전)** 주 손의 아이템 1개가 소모되므로, 월드별 인벤토리 플러그인과 무관하게 안전하게 차감됩니다.
  - **양방향 · 파티 공용**: 주인이 들어가기 전에도 **아무 플레이어**나 양쪽 끝 반경(`trigger-radius`, 기본 1.0블록) 안으로 걸어 들어오거나 우클릭(`Interaction` 히트박스)하면 반대쪽으로 이동합니다.
    - 전투 쿨타임(10초) 적용
    - 텔레포트 직후 **2초 재진입 쿨타임**(`reentry-cooldown-seconds`)으로 연속 왕복 방지
    - 도착 지점은 포탈 반경 밖(약 2블록 옆)의 안전한 서 있는 자리로 보정
    - 주인이 포탈을 연 직후에는 현장 끝에서 밖으로 한 번 나가기 전까지 주인에게 발동하지 않습니다.
  - **연출**: 양쪽 끝에 `BlockDisplay`(END_PORTAL 판) + `ItemDisplay`(엔더의 눈) + `TextDisplay`(“{플레이어이름}의 포탈” + 남은 시간) + 보이지 않는 `Interaction` 우클릭 판정. 모든 엔티티에 PDC 태그(`roycore:portal_display`, `roycore:portal_end`)가 붙고 **비영속(non-persistent)** 이라 청크 저장 데이터에 남지 않습니다.
  - **정리**: 만료, 새 포탈 열기, `/roycore portal closeall`, `/roycore reload`, 플러그인 종료, 청크 언로드/재로드, 서버 시작 시 고아 PDC 엔티티 정리.
- 조합법(기본): `GDG / DOD / GDG` (G=금 주괴, D=다이아몬드, O=엔더의 눈) → config `portal.town-portal.recipe.*`.
- 출석 상점 기본 상품: `15 코인` (`attendance.shop.items.town_portal`).

### 5.3 로비 고정 복귀 포탈 영역

- 관리자 명령:
  - `/roycore portal setreturn pos1` — 현재 블록 좌표를 모서리 1로 SQLite 저장
  - `/roycore portal setreturn pos2` — 모서리 2 저장 (모서리 1과 **같은 월드**인지 검증)
  - `/roycore portal setreturn clear` — 영역 삭제
  - `/roycore portal setreturn status` — 현재 좌표/월드/크기 표시
- 두 모서리가 모두 지정되면 그 직육면체(양 끝 포함)가 복귀 영역이 됩니다.
- 플레이어가 영역 안으로 걸어 들어오면(블록 좌표가 바뀔 때만 검사하는 `PlayerMoveEvent`) 자동으로 **마지막 출발 위치**(`roycore_portal_last_origin` + `roycore_portal_returns`)로 텔레포트합니다.
  - 전투 쿨타임(10초) 적용
  - 개인별 진입 쿨타임 기본 3초(`entry-cooldown-seconds`) — 출발 위치가 없거나 전투 중일 때 안내가 반복되지 않음
- 영역 안에는 `PORTAL`/`END_ROD` 파티클이 `particle-interval-ticks`(기본 10틱)마다 은은하게 뿌려지며, 반경 `particle-proximity-radius`(기본 32블록) 안에 플레이어가 있을 때만 동작합니다.

### 5.4 `/portal back` (보조 명령)

- 목적지/영역과 관계없이 마지막 출발 위치로 즉시 복귀합니다. 전투 쿨타임은 동일하게 적용됩니다.

### 5.5 출석 달력 (1~30일, 모바일게임식 GUI) — 1.2.0 신규

- **시즌 계산**: 개인 **첫 접속일(KST `Asia/Seoul`)** = 1시즌 1일차. `경과일 = 오늘 − 첫 접속일`, `시즌번호 = floor(경과일 / 30) + 1`, `일차 = 경과일 % 30 + 1`(1~30). 30일차 다음 날은 자동으로 2시즌 1일차입니다.
- **화면**: 6줄(54칸) 상자 GUI
  - 1~30일차: 5줄 × 6칸 **가운데 정렬** (각 줄의 1~6번 열, 슬롯 1~6 / 10~15 / 19~24 / 28~33 / 37~42)
  - 하단 줄(45~53): `45` 내 출석 현황(잔액·연속·최고·누적·시즌 진행·놓침), `49` **출석 상점 바로가기**(클릭 시 상점 GUI), `53` 시즌 기간 안내
  - 나머지 칸은 `filler-material`(기본 검은 유리판)
- **4가지 상태 아이콘** (`attendance.calendar.icons.*`, 모두 config로 변경 가능)
  - **수령 완료** `CLAIMED` — `LIME_STAINED_GLASS_PANE`(반짝임), 클릭 불가(무반응)
  - **놓친 날 X** `MISSED` — `BARRIER`(빨간 X 아이콘), 클릭 불가(실패음만)
  - **오늘 받을 수 있는 날** `TODAY` — `GOLD_INGOT`(반짝임), **클릭 시 당일 보상 수령**
  - **아직 안 온 날** `UPCOMING` — `GRAY_STAINED_GLASS_PANE`, 클릭 불가(무반응)
  - 7일차·30일차처럼 마일스톤이 있는 날은 `milestone-lore` 줄이 아이콘 설명에 자동으로 붙습니다.
- **지나간 미수령일 = X**: 접속/달력 열기/수령 시, 오늘 이전(1~dayNum-1)의 수령 행이 없는 날을 DB에 `MISSED`로 기록합니다. 자정이 지나면 전날 미수령은 자동으로 X가 됩니다.
- **오늘 보상 클릭 수령**: 같은 트랜잭션 안에서
  1. 오늘 일차 달력 행을 `CLAIMED`로 저장 (이미 `CLAIMED`면 `ALREADY_CLAIMED` — **지급 없음**)
  2. `attendance.daily-coins`(기본 5) + 마일스톤 조건을 만족하면 `bonus-coins`를 잔액에 적립
  3. 마일스톤 `bonus-items`는 대기 보관함에 넣고 즉시 인벤토리로 수령 시도 (`/attendance claim`으로 나중에 받을 수도 있음)
  4. `roycore_attendance`의 `last_attendance_date`·`streak`·`best_streak`·`total_days` 갱신 (어제 수령했으면 streak+1, 아니면 1)
  5. GUI 즉시 갱신 + 채팅 메시지 + 효과음 + `login-title` 타이틀(기본 60틱 뒤)
- **재오픈**: `/attendance`(기본) 또는 `/attendance calendar` — 당일 미수령이면 자정 전까지 다시 열어 클릭 수령 가능. 당일 이미 받았으면 초록 체크 상태로 보기만 됩니다.
- **연속 출석 마일스톤 조건** (`attendance.calendar.milestone-require-no-missed`)
  - `true` (기본): 이번 시즌 **1일차~오늘 사이에 X(놓침)가 없을 때만** 해당 일차(7일차·30일차) 보너스 지급 (예: 3일차를 놓쳤으면 7일차에 보너스 없음)
  - `false`: X가 있어도 **7일차·30일차 도달 시** 보너스 지급
- **접속 시 자동 오픈** (`attendance.calendar.auto-open`)
  - `mode: resource_pack` (기본): `PlayerResourcePackStatusEvent`의 **최종 상태**(`SUCCESSFULLY_LOADED` / `DECLINED` / `FAILED_DOWNLOAD` / `INVALID_URL` / `DISCARDED` / `FAILED_RELOAD` — 중간 상태 `ACCEPTED`·`DOWNLOADED`는 무시)가 처음 확정되면 `after-pack-delay-ticks`(기본 20틱 = 1초) 뒤 오픈. 같은 접속에서 상태 이벤트가 여러 번/뒤늦게 와도 **한 번만** 오픈합니다. 이벤트가 끝내 오지 않으면 `fallback-delay-ticks`(기본 200틱 = 10초) 뒤 오픈(`0`이면 폴백 없음).
  - `mode: delay`: 접속 후 `delay-ticks`(기본 80틱 = 4초) 뒤 오픈
  - `mode: off`: 자동 오픈 안 함
  - **당일 이미 받은 플레이어**에게는 자동 오픈하지 않으며, 퇴장·다른 화면(상자 등)을 보고 있을 때는 열지 않습니다.
- **출석 완료 타이틀** (`attendance.login-title.*`): 이제 **수령 클릭 후** `delay-ticks`(기본 60틱 = 3초) 뒤 표시됩니다. 리소스팩 강제 로딩으로 화면이 새로고침된 뒤 클릭하므로 타이틀이 지워지지 않습니다. `enabled: false`면 타이틀·효과음 없음(채팅·GUI 갱신은 유지).

### 5.6 출석 코인 (실물 아이템 ↔ 잔액)

- `/attendance withdraw <수량>`으로 꺼낸 `GOLD_NUGGET` PDC 태그 코인을 **우클릭(공중·블록 모두)** 하면 잔액에 입금됩니다.
  - 일반 우클릭: **1개**, 쉬프트+우클릭: **들고 있는 전부**
  - **주 손·보조 손 모두** 지원 — 보조 손에 들고 우클릭해도 그 손에서 정확히 차감됩니다.
  - Paper에서 `GOLD_NUGGET`의 공중 우클릭은 기본 취소 상태로 들어오기 때문에 `ignoreCancelled = false`로 처리합니다(1.2.0 수정).
  - 입금에 실패하면 차감했던 아이템을 원래 손에 그대로 되돌립니다.

---

### 5.10 아늑함(Cozy) 등급 — 1.8.0 신규 (Homestead Phase 1)

- **침대 앵커**: 구역당 1개(발 위치 기준). 본인 구역(`Homestead`) 침대에서 **취침 성공** 시 미지정이면 자동 등록 · GUI 「현재 침대 앵커 등록」 · `/roycore cozy anchor`(침대 위에 서 있거나 침대를 바라보고 실행). 앵커 침대(머리/발 어느 쪽이든)가 **플레이어 파괴·폭발**로 부서지면 즉시 자동 해제(`anchor_x/y/z = NULL`, `tier = 0`, `score = 0`, 소유자 안내).
- **스캔**: 앵커 중심 X/Z ±12 · Y −4..+8(25×13×25 = 8,125블록), 구역 밖 제외, **언로드 청크는 건너뛰고 강제 로드 금지**(`일부 청크 미확인` 표시). 틱당 `cozy.scan.blocks-per-tick`(기본 2,000)블록 분할. 상시·주기 스캔 없음 — ① 본인 구역 침대 취침 성공 직후 ② 수동 `/roycore cozy scan`·GUI 재측정(60초 쿨다운) ③ 하루 첫 코지 월드(`Homestead`) 입장 시 1회.
- **점수(총 100점, 종류 다양성만 — 개수 무관)**: **지붕·채광 10(필수)** — 앵커 열 `anchorY+1..+8`에 고체 블록 + 반경 4(9×9=81열, 구역 밖 제외)의 **60% 이상** 덮임 + 앵커 블록광 ≥ 7, **미달 시 Lv.0 고정** · **조명 4점×5종(20)** · **가구·수납·작업 3점×10종(30)** · **장식·식물 2점×10종(20)** · **구조 다양성 2점×10종(20)**. 한 블록은 `조명 > 가구·수납·작업 > 장식·식물` 우선순위 1범주만 카운트.
- **계열 정규화**: 16색 접두사 제거, `WALL_TORCH→TORCH`, `SOUL_WALL_TORCH→SOUL_TORCH`, `CHIPPED/DAMAGED_ANVIL→ANVIL`, `POTTED_*→POTTED`, `*_SIGN/*_HANGING_SIGN→SIGN`, `*_LEAVES→LEAVES`, `*_WALL_BANNER→BANNER`. 구조 계열은 나무 수종(OAK·SPRUCE·BIRCH·…·PALE_OAK)·석재(STONE_BRICK·TERRACOTTA·COPPER·QUARTZ·…)로 묶고 흙·풀·돌·모래·자갈은 제외.
- **장식 엔티티**: 스캔 시점마다 앵커 범위 안 살아 있는 **내용물 있는 `ItemFrame`/`GlowItemFrame`** 과 **장비 있는 `ArmorStand`** 를 장식 1종으로 집계(실수로 부서지면 다음 스캔에서 점수 하락).
- **등급**: Lv.0 터전 · Lv.1 오두막(20) · Lv.2 아늑한 집(38) · Lv.3 포근한 집(54) · Lv.4 정든 거처(70) · Lv.5 명가의 저택(85).
- **모닥불 회복 배율**: Lv.1~5 = **1.10 / 1.15 / 1.20 / 1.30 / 1.40**(소유자·멤버 공유 · RoyRPG `CampfireRestService`가 `CozyApi.getCampfireMultiplier` 로 곱함).
- **외출 보너스 4종**(현실 시간 05:00 KST 기준 하루 **2회**, 지속 20분=1200초 / Lv.5는 30분=1800초 · Lv.2+ 본인 구역 침대 취침 성공으로 충전된 '선택 가능' 플래그 + `boon_uses_today < 2` 둘 다 만족 시 발동):

| 종류 | 효과 | 비고 |
|---|---|---|
| `ATTACK` ⚔️ 용기의 발걸음 | 공격력 **+5%** (`ATTACK_DAMAGE` ADD_SCALAR · 에고·일반 무기 모두) | Lv.2+ |
| `DEFENSE` 🛡️ 든든한 휴식 | 최대 체력 **+2.0 HP**(1하트) & 받는 피해 **−5%** | Lv.2+ |
| `MOBILITY` 💨 가벼운 발걸음 | 이동속도 **+5%** & 허기 감소 **−20%** (`EntityExhaustionEvent`) | Lv.2+ |
| `XP` ✨ 맑은 정신 | 경험치 획득 **+10%** (`PlayerExpChangeEvent` · 소수점 누적) | **Lv.5 전용** |

- 만료·사망·**탑 입장**(RoyRPG가 `CozyApi.clearActiveBoon` 호출) 시 해제·속성 제거, 재접속 시 만료 전이면 남은 시간만큼 유지. GUI(`/roycore cozy`, 27칸): 상단 중앙 정보(등급/점수/범주별 내역/지붕·채광/앵커/마지막 측정/활성 보너스) · 「현재 침대 앵커 등록」 · 재측정(쿨타임 표시) · 하단 외출 보너스 4종 버튼(활성·남은 시간·오늘 남은 횟수 X/2).
- **ZoneGui 버튼 추가(1.8.0)**: CREATE 화면 **`preview`**(16번 · 선택 영역 경계 파티클) · MAIN 화면 **`show`**(19번 · 현재 구역 경계 보기) · **`info`**(21번 · 구역 상세 수치 채팅 출력) · **`guestbook`**(23번 · 방명록 조회 + 서명 안내). 기존 슬롯 유지, `preview`/`show`는 인벤토리를 닫은 뒤 실행됩니다.

### 5.11 낚시 도감 · 업적 칭호 — 1.8.1 신규

- **낚시 대어(cm) 기록**: 대상 어종 `COD` 대구(25~120) · `SALMON` 연어(30~130) · `TROPICAL_FISH` 열대어(5~35) · `PUFFERFISH` 복어(10~45). `min + (max-min)*u^exponent`(기본 2.0 제곱 편향)로 길이를 뽑고, 범위 안 비율 0.90 이상 = **대어**, 0.98 이상 = **전설어**. 낚인 아이템에 PDC `fish_length_cm`·`fish_species`·`fish_catcher`와 로어 `📏 크기: xx.x cm`·`등급: …`을 추가(바닐라 드랍 유지). DB `roycore_fish_records`(개인·어종별 최고 cm·누적 마릿수) · `roycore_fish_server_records`(어종별 서버 최고 1명). 서버 신기록 경신 시 전체 방송(`fishing.announce-server-record` · 1호 기록은 `announce-first-record`).
- **깜짝 낚임**: `fishing.bonus-drops.chance`(기본 0.04) 확률로 가중치 보상 1개 — 황금 사과 · 귀환 주문서 · 에고 파편(RoyRPG 안전 리플렉션, 미설치/실패 시 네임태그 폴백) · 네임태그 · 경험치 병 · 황금 당근. `open-water: true`면 `FishHook.isInOpenWater()`인 열린 물에서만, 플레이어별 `bonus-cooldown-seconds`(기본 30초). 인벤이 가득 차면 출석 대기 보관함으로 폴백.
- **업적 칭호**: `titles.definitions.*` 12종(표시 이름·조건·아이콘 편집 가능) — `newcomer`(기본 지급) · `homeowner`(구역 생성) · `cozy_starter`/`cozy_master`(아늑함 Lv.1/5) · `angler_first`/`angler_big`/`angler_legend`(첫 물고기 기록/대어/서버 신기록) · `attend_7`/`attend_30`(누적 출석) · `first_ticket`(방문권 발행·사용) · `lucky_fish`(깜짝 낚임) · `veteran`(OP 지급). 접속 시 상태 재점검 + 이벤트 시 자동 해금(중복 없음 · 축하 메시지·효과음). DB `roycore_player_titles` · `roycore_active_title`. 장착 시 채팅 접두사 `[칭호] `(AsyncChatEvent 렌더러 래핑 — 미착용 시 무변경)와 탭 리스트(`titles.show-in-tablist`).
- **명령·권한**: `/roycore fish [top [어종]]`(`roycore.fish.use`) · `/roycore title [grant|revoke <플레이어> <칭호ID>]`(`roycore.title.use` / 관리자 서브커맨드 `roycore.admin`).

## 6. 명령어 & 권한

| 명령어 | 설명 | 권한 |
|---|---|---|
| `/attendance` · `/attendance calendar` | **출석 달력 GUI 열기** (1.2.0부터 기본) | `roycore.attendance.use` |
| `/attendance status` (`info`) | 시즌/일차·오늘 수령 여부·연속·최고·누적·잔액 출력 | `roycore.attendance.use` |
| `/attendance shop` | 출석 상점 GUI (**9×5 = 45칸** · 2줄: 마을 포탈 · 귀환 주문서 · 무한의 탑 입장권 · 도전장의 뿔피리 · 무한의 탑 부활 티켓 · 황금 사과 · 특수 인챈트 북 / 4줄: **귀환 주문서 (일일 무료) 1.7.5** · **오늘의 식량 (일일 무료) 1.7.6**) | `roycore.attendance.shop` |
| `/attendance withdraw <수량>` | 잔액을 실물 출석 코인으로 출금 | `roycore.attendance.use` |
| `/attendance claim` | 대기 보관함 수령 | `roycore.attendance.use` |
| `/attendance give <플레이어> <수량>` | (관리자) 출석 코인 잔액 지급 | `roycore.attendance.admin` |
| `/roycore portal setdest` | 현재 위치를 포탈 목적지로 저장 | `roycore.admin` |
| `/roycore portal settownspot` | 현재 위치를 마을 포탈 슬롯 중심으로 저장 | `roycore.admin` |
| `/roycore portal setreturn pos1\|pos2\|clear\|status` | 로비 복귀 영역 관리 | `roycore.admin` |
| `/roycore portal list` | 활성 마을 포탈 목록(주인·좌표·남은 시간) | `roycore.admin` |
| `/roycore portal closeall` | 활성 마을 포탈 모두 닫기 | `roycore.admin` |
| `/roycore give scroll <플레이어> [수량]` | 귀환 주문서 지급(1~64) | `roycore.admin` |
| `/roycore give townportal <플레이어> [--force]` | 마을 포탈 지급(1인 1개 제한, `--force`로 무시) | `roycore.admin` |
| **`/roycore reset <플레이어> [attendance\|coins\|all]`** | **1.3.0** 플레이어 출석·코인 초기화(기본 `all` · 인벤토리 유지). `attendance`=달력·연속·누적·오늘 수령 기록(새 1일차), `coins`=잔액 0 | `roycore.admin` |
| **`/roycore town register [반경]`** | **1.4.0** 보고 있는 독서대(`LECTERN`)를 마을 게시판으로 등록(기본 반경 32, 최대 256) | `roycore.admin` |
| **`/roycore town unregister`** | **1.4.0** 마을 등록 해제(`registered_at=0` → 미등록/비활성) | `roycore.admin` |
| **`/roycore town info`** | **1.4.0** 마을 게시판 좌표·반경·등록자 확인 | `roycore.admin` |
| **`/roycore vault register`** | **1.6.0** 보고 있는 블록(6블록 이내)을 공용 개인 금고로 등록 + `TextDisplay` 1개 생성 · **1.7.1** `ItemDisplay`(`roymc:personal_vault_01`, 블록 중앙) 1개 함께 생성 | `roycore.admin` |
| **`/roycore vault unregister`** | **1.6.0** 보고 있는 등록 금고 해제 + 표시(`TextDisplay`+`ItemDisplay`) 제거(보관 데이터 유지) | `roycore.admin` |
| **`/roycore vault info`** | **1.6.0** 등록 금고 목록·좌표·개수 | `roycore.admin` |
| **`/roycore vault cleardisplays`** | **1.6.0** 유령/중복 `roycore:vault_display` 표시 정리(다른 플러그인 Display 제외 · **1.7.1** TextDisplay·ItemDisplay 각각 1개 유지, 유지 개수는 두 종류 합계) | `roycore.admin` |
| **`/roycore zone`** | **1.7.0** 내 구역 GUI 열기(없으면 구역 만들기 화면) | `roycore.zone.use` |
| **`/roycore zone wand`** | **1.7.0** 구역 지정 막대 지급(좌클릭=1번 · 우클릭=2번 꼭짓점) | `roycore.zone.use` |
| **`/roycore zone pos1\|pos2\|preview\|clear`** | **1.7.0** 꼭짓점 지정(보는 블록 6블록 이내, 없으면 발밑 블록) · 미리보기 · 선택 초기화 | `roycore.zone.use` |
| **`/roycore zone show`** | **1.7.3** 본인 구역(없으면 현재 서 있는 방문 중 구역)의 X·Z 4면 경계 벽 + 모서리 기둥을 약 5초간 반짝이며 미리보기(플레이어 본인에게만 · 쿨타임 2초) | `roycore.zone.use` |
| **`/roycore zone create\|expand\|move`** | **1.7.0** 선택 2점(중앙 기준)으로 생성 · 출석 코인 확장 · 확장 크기 유지 이전 | `roycore.zone.use` |
| **`/roycore zone setentrance`** | **1.7.0** 현재 위치를 입구로 지정(구역 밖·타인 구역 밖·안전지대) | `roycore.zone.use` |
| **`/roycore zone ticket [플레이어]`** | **1.7.0** 1회용 방문권 발행(대상 생략 시 내 인벤토리 · 1일 한도) | `roycore.zone.use` |
| **`/roycore zone delete confirm`** | **1.7.0** 구역 삭제(확인 단계 · 멤버·방문권·방문 기록 삭제 · 블록 유지) | `roycore.zone.use` |
| **`/roycore zone members\|visitors\|info\|help`** | **1.7.0** 멤버 GUI · 방문자 현황/강제 퇴장 GUI · 상태 · 도움말 | `roycore.zone.use` |
| **`/roycore zone guestbook [페이지]`** | **1.7.4** 본인 구역 간단 방명록 최근 10건(페이지당) 조회 · `총 N건 · p/q페이지` · 최신순 · MiniMessage 태그는 글자 그대로 표시 | `roycore.zone.use` |
| **`/roycore zone sign <한 줄 메시지>`** | **1.7.4** 방문 중인 타인 구역에 1~50자 방명록 작성 — 길이 · 금칙어 · 30초 쿨타임 · 구역당 최근 50건 유지 · 주인 온라인 시 알림 | `roycore.zone.use` |
| **`/roycore zone admin`** | **1.7.0** OP 구역 관리자 설정 GUI(기본 크기·확장 크기·확장 코인·최대 크기·일일 방문권 한도·유지 시간·스폰 반경 · 전체 구역 목록/강제 삭제 · 초기화) | `roycore.admin` |
| **`/roycore cozy`** | **1.8.0** 아늑함 27칸 GUI(등급·점수·범주 내역·앵커 등록·재측정·외출 보너스 4종) | `roycore.cozy.use` |
| **`/roycore cozy anchor`** | **1.8.0** 현재 서 있거나 바라보는 본인 구역 침대를 앵커로 등록(발 위치 기준) | `roycore.cozy.use` |
| **`/roycore cozy scan`** | **1.8.0** 수동 재측정(60초 쿨다운 · 틱당 2,000블록 분할) | `roycore.cozy.use` |
| **`/roycore cozy info <플레이어>`** | **1.8.0** (관리자) 아늑함 등급·점수·앵커·보너스 상태 | `roycore.admin` |
| **`/roycore cozy set-tier <플레이어> <0-5>`** | **1.8.0** (관리자) 아늑함 등급 강제 지정 | `roycore.admin` |
| **`/roycore fish`** | **1.8.1** 낚시 도감 27칸 GUI(어종 4종 내 최고/서버 최고/총 마릿수·도움말) | `roycore.fish.use` |
| **`/roycore fish top [어종]`** | **1.8.1** 어종별(또는 전체) 서버 TOP 5 채팅 출력 | `roycore.fish.use` |
| **`/roycore title`** | **1.8.1** 업적 칭호 27칸 GUI(해금 칭호 클릭 장착/해제 · 미해금 조건 표시 · [칭호 해제]·[닫기]) | `roycore.title.use` |
| **`/roycore title grant\|revoke <플레이어> <칭호ID>`** | **1.8.1** (관리자) 칭호 지급/회수 | `roycore.admin` |
| `/roycore setspawn` | (호환 별칭) `portal setdest`와 동일 + 안내 문구 | `roycore.admin` |
| `/roycore portal give <플레이어> [수량]` | (호환 별칭) 귀환 주문서 지급 | `roycore.admin` |
| `/roycore reload` | `config.yml` 다시 불러오기(활성 마을 포탈은 닫힘) | `roycore.admin` |
| `/roycore info` | 목적지·마을 중심·활성 포탈 수·복귀 영역·DB 상태 확인 | `roycore.admin` |
| `/portal back` | 마지막 출발 위치로 복귀. **1.4.0**: 본 월드 3개(`Haven`·`Homestead`·`Frontier`)에서는 일반 유저 **차단**(귀환 주문서·마을 포탈 사용 안내), 분리 월드(`Arcade`·`Atelier` 등)에서만 허용, `roycore.admin`은 `portal.command-return-admin-bypass: true`(기본)로 통과 | `roycore.portal.use` |

기본 권한: `roycore.admin`, `roycore.attendance.admin` = OP / `roycore.portal.use`, `roycore.attendance.use`, `roycore.attendance.shop`, `roycore.zone.use`, `roycore.cozy.use` = 모든 플레이어(true).

---

## 7. `config.yml` 핵심 항목

- `config-version`: **16** (1.8.1에서 16으로 올림) — 16 미만의 구버전 파일은 자동 백업 후 교체됩니다(15=`config-v1.8.0.bak.yml`, 14=`config-v1.7.6.bak.yml`, 13=`config-v1.7.5.bak.yml`, 12=`config-v1.7.4.bak.yml`, 11=`config-v1.6.0.bak.yml`, 10=`config-v1.5.0.bak.yml`, 9=`config-v1.4.2.bak.yml`, 8=`config-v1.4.1.bak.yml`, 7=`config-v1.4.0.bak.yml`, 6=`config-v1.3.0.bak.yml`, 5=`config-v1.2.2.bak.yml`, 4=`config-v1.2.1.bak.yml`, 3=`config-v1.2.0.bak.yml`, 2=`config-v1.1.0.bak.yml`, 1=`config-v1.0.0.bak.yml`, DB 유지).
- **`cozy.*` (1.8.0 신규)**: `enabled: true` · `worlds: [Homestead]` · `day-reset-hour: 5` · `scan.{radius: 12, y-below: 4, y-above: 8, blocks-per-tick: 2000, cooldown-seconds: 60, scan-on-first-homestead-entry: true, skip-unloaded-chunks: true}` · `roof.{coverage-radius: 4, min-coverage: 0.6, min-block-light: 7}` · `points.{roof: 10, light{per-kind: 4, max-kinds: 5}, furniture{3, 10}, decoration{2, 10}, structure{2, 10}}` · `tiers."1"~"5".{min-score, rest-heal-multiplier}`(20/38/54/70/85 · 1.10/1.15/1.20/1.30/1.40) · `boon.{min-tier: 2, duration-seconds: 1200, max-tier-duration-seconds: 1800, daily-uses: 2, attack-percent: 5.0, defense-max-health: 2.0, defense-damage-reduction-percent: 5.0, mobility-speed-percent: 5.0, mobility-hunger-reduction-percent: 20.0, xp-percent: 10.0, xp-min-tier: 5, remove-in-tower: true}` · `categories.{light, furniture, decoration, decoration-entities, structure}`(Material 이름 또는 계열 키 · 구조는 계열 키 목록)
- **`shop.free-random-food.*` (1.7.6 신규)**: `enabled: true`(false · `daily-limit: 0`이면 상점에서 `free_random_food` 품목이 숨겨짐) · `daily-limit: 1`(0~10 · 하루 무료 수령 횟수 · 05:00 KST 초기화) · `amount: 10`(1~64 · 한 번에 지급하는 음식 개수) · `pool`(기본 7종 — `COOKED_BEEF` `COOKED_PORKCHOP` `COOKED_RABBIT` `COOKED_CHICKEN` `COOKED_SALMON` `COOKED_COD` `COOKED_MUTTON`, 잘못된 재질은 건너뛰고 비면 기본 7종)
- **`shop.free-return-scroll.*` (1.7.5 신규)**: `enabled: true`(false 또는 `daily-limit: 0`이면 상점에서 `free_scroll` 품목이 숨겨짐) · `daily-limit: 2`(0~10 · 하루 무료 수령 횟수 · 05:00 KST 초기화)
- **`attendance.shop.items.free_scroll` (1.7.5 · 1.7.6 슬롯 이동)**: `slot: 29`(4줄 27~35 · 2줄 11번 귀환주문서 바로 아래 · 17번은 빈 칸으로 복원) · `cost: 0` · `action: free_return_scroll` · `material: FILLED_MAP`(귀환 주문서 그림) · 로어 `{free-status}`(오늘 남은 횟수/한도 동적) · `{limit}`
- **`attendance.shop.items.free_random_food` (1.7.6 신규)**: `slot: 33`(4줄 27~35 · 2줄 15번 황금사과 바로 아래) · `cost: 0` · `action: free_random_food` · `material: COOKED_BEEF` · 로어 `{foods}`(음식 풀 이름 목록) · `{amount}`(지급 개수 · `shop.free-random-food.amount`) · `{free-status}` · `{food-count}`
- **`attendance.shop.rows`**: 1.7.6부터 **5** — 9×5 = 45칸 (기존 3 → 5, 슬롯이 더 큰 값이면 코드가 최대 6줄까지 자동 확장)
- `zones.*` **(1.7.0 신규)**: `worlds: [Homestead, Frontier]`, `spawn-protect-radius: 24`, `per-world-limit: 1`, `base-size: 16`, `expand-step: 4`, `expand-cost: 10`, `max-size: 64`, `ticket-daily-limit: 5`, `ticket-duration-minutes: 60`, `ticket-trapdoor-allowed: true`, `protect-explosions: true`, `worldguard-check: true`, `teleport-cooldown-ms: 1000`, `message-cooldown-ms: 2000`, `expire-check-period-ticks: 100`, `preview.height: 10`, `preview.step: 2`, **`boundary.half-height: 4` · `boundary.pillar-top: 8` · `boundary.step: 2` · `boundary.cooldown-ms: 2000` (1.7.3)** — 단, OP GUI(`/roycore zone admin`)로 바꾼 값은 `roycore_zone_settings` 테이블에 저장되어 이 config 값보다 우선합니다. `zones.boundary.*`는 코드 기본값이 같아 기존 config.yml에 없어도 동작합니다. **1.7.4**: `zones.guestbook.*` — `cooldown-seconds: 30`, `max-per-zone: 50`, `banned-words: [...]`(금칙어 20개 기본 · 대소문자·공백·특수문자 무시) 역시 코드 기본값이 같아 기존 `config.yml`(config-version 12)에 없어도 동작합니다.
- `vault.*` **(1.6.0 신규)**: `inventory-title`, `display.height`(1.35), `display.line1`, `display.line2` — 선택 키(없어도 기본값 동작) · 1.7.1 금고 3D 모델(`roymc:personal_vault_01`, FIXED, 변환 스케일 2.02, 블록 중앙)은 config 키 없이 코드 상수
- `shop.npc.*` **(1.5.1 / 1.6.0)**: `enabled`, `type`, `name`, **`require-sneak: true`**(1.6.0 — Shift 없이 우클릭 시 미오픈 + `skipped=no_sneak` + 액션바 힌트 1.5초 쿨다운)
- `worlds.*` **(1.4.0 신규)**: `haven: "Haven"`, `homestead: "Homestead"`, `frontier: "Frontier"`, `core-gameplay: ["Haven","Homestead","Frontier"]`, `disabled: ["Arcade","Atelier"]`(한 줄 추가로 분리 월드 즉시 제외), `haven-block-protect: true`(Haven 일반 유저 블록 설치/파괴 차단 · `roycore.admin` 바이패스)
- `town.*` **(1.4.0 신규)**: `default-radius: 32`, `max-radius: 256` — 게시판 좌표는 `roycore_town` 테이블(명령어로 등록)
- `portal.command-return-admin-bypass`: **true** (1.4.0 신규) — `/portal back` 같은 명령어 마을 복귀를 `roycore.admin`에게 허용
- `portal.scroll.craft-enabled` / `portal.town-portal.craft-enabled`: **false** (1.4.0 신규, 기본 조합 불가 = 상점 구매 전용) — false면 레시피 미등록 + 기존 등록 키 제거. `recipe.enabled`도 기본 false
- `attendance.shop.items` 가격 **(1.4.0)**: `scroll` **10**, `town_portal` **300**, `skill_book_example` **100**, `golden_apple` 5
- `portal.scroll.custom-map`: **true** (1.2.1 신규) — true면 `FILLED_MAP` + 코드로 그린 귀환 주문서 그림, false면 아래 `material` 그대로 사용
- `database.file-name`: SQLite 파일명 (기본 `roycore.db`)
- `portal.*`: 아래 항목 모두 1.1.0과 동일
  - `combat-cooldown-seconds`(10), `channel-seconds`(3), `channel-move-tolerance`(0.25)
  - `scroll.*`: 재질·이름·로어·스택·`consume-on-use`(true)·조합법
  - `town-portal.*`: 재질·이름·로어·스택·`consume-on-use`(false)·`max-per-player`(1)·조합법·`duration-seconds`(180)·`reentry-cooldown-seconds`(2)·`trigger-radius`(1.0)·`slots.*`·`label`·`label-timer`·`show-timer`
  - `return-region.*`: `enabled`, `entry-cooldown-seconds`(3), `particle-interval-ticks`(10), `particle-count`(4), `particle-proximity-radius`(32), `particle-types`
  - `visuals.*`: Display 엔티티 연출
- `attendance.daily-coins`: 달력에서 오늘 보상을 클릭 수령할 때 적립되는 기본 코인 (기본 5)
- `attendance.calendar.*` (1.2.0 신규)
  - `title` — `{cycle}`, `{day}` 사용 가능
  - `filler-material` — 빈 칸 재질 (기본 `BLACK_STAINED_GLASS_PANE`)
  - `milestone-require-no-missed` — `true`(기본): 시즌 1일차~오늘 X 없을 때만 마일스톤 지급 / `false`: X 있어도 일차 도달 시 지급
  - `milestone-lore` — 마일스톤 날 설명에 붙는 줄 (`{milestoneBonus}`)
  - `auto-open.mode` — `resource_pack`(기본) | `delay` | `off`
  - `auto-open.after-pack-delay-ticks`(20) · `delay-ticks`(80) · `fallback-delay-ticks`(200, 0=폴백 없음)
  - `icons.claimed` / `icons.missed` / `icons.today` / `icons.upcoming` — `material`, `glow`, `name`, `lore`, `custom-model-data`
  - `info` / `shop-button` / `season-info` — 하단 줄 3개 아이템 (`slot` 기본 45/49/53, `material`, `glow`, `name`, `lore`, `custom-model-data`)
  - 자리표시자: `{day}` `{date}` `{cycle}` `{cycleStart}` `{cycleEnd}` `{today}` `{balance}` `{streak}` `{best}` `{total}` `{claimed}` `{missed}` `{progress}` `{dailyCoins}` `{milestoneBonus}` `{player}`
- `attendance.login-title.*`: `enabled`, `delay-ticks`(**60** — 수령 클릭 후 지연), `title`, `subtitle`(`{totalCoins}`, `{day}`, `{streak}`), `milestone-suffix`(`{day}`, `{bonusCoins}`), `fade-in-ms`/`stay-ms`/`fade-out-ms`, `sound`, `milestone-sound`, `volume`, `pitch`
- `attendance.withdraw.*`, `attendance.coin.*`, `attendance.milestones.*`(7일·30일 — 이제 **시즌 일차 기준**), `attendance.auto-convert.*`, `attendance.shop.*` (상품 `town_portal`, `scroll`, `tower_ticket`, `wave_horn`, `tower_revive_ticket`, `golden_apple`, `free_scroll`(1.7.5), `free_random_food`(1.7.6), `skill_book_example` …) — 1.7.5 새 메시지 `attendance-shop-free-bought` · `attendance-shop-free-limit` · 1.7.6 새 메시지 `attendance-shop-free-food-bought`(`🍗 {item} {amount}개 무료 수령 완료! (오늘 남은 횟수 {remaining}/{limit})`)
- `messages.*`: 모든 안내 메시지 (MiniMessage) — 1.2.0 추가: `attendance-claimed`. 변경: `attendance-info`, `attendance-command-usage`

> 텍스트는 모두 MiniMessage 문법입니다. 예: `<gold>가격: {cost} 코인</gold>`

---

## 8. SQLite 데이터 구조 & 드라이버 처리

Paper 26.3 서버에는 SQLite JDBC(`org.sqlite.JDBC`)가 기본 번들되어 있습니다. `DatabaseManager`는 `Class.forName("org.sqlite.JDBC")`로 드라이버를 명시 로드하고 `plugins/RoyCore/` 아래 DB 파일을 엽니다. `build.gradle.kts`에도 `compileOnly("org.xerial:sqlite-jdbc:3.55.0.0")`를 명시해 두었습니다.

| 테이블 | 용도 |
|---|---|
| `roycore_attendance` | 플레이어별 마지막 출석일(KST), 연속/최고/누적 일수, 코인 잔액 (기존 데이터 유지) |
| `roycore_pending_rewards` | 인벤토리 부족으로 보류된 아이템(직렬화 바이트) |
| `roycore_cozy_status` | **(1.8.0 신규)** 구역당 1행 아늑함 상태 — `zone_id` PK(구역 FK `ON DELETE CASCADE`) · `owner_uuid` · `world` · `anchor_x/y/z`(nullable) · `score` · `tier`(0~5) · `has_roof` · `last_scan_at` · `boon_type` · `boon_expires_at` · `boon_day_key` · `boon_uses_today` · `boon_ready` · `detail_json`(범주별 점수 요약) · `updated_at` |
| `roycore_daily_free_claims` | **(1.7.5 신규 · 1.7.6 재사용)** 출석 상점 `일일 무료` 품목 수령 횟수 — `(player_uuid, item_key, day_key)` PK, `count`, `updated_at`. `item_key = free_return_scroll`(1.7.5) · `free_random_food`(1.7.6) · `day_key = (KST-5h) 날짜`(05:00 KST 경계) · 재접속·재시작 유지 |
| `roycore_attendance_calendar_state` | **(1.2.0 신규)** 플레이어별 첫 접속일(`first_join_date`, KST 날짜) — 달력 1시즌 1일차 기준 |
| `roycore_attendance_calendar` | **(1.2.0 신규)** 시즌별 일차 수령 기록 — `(player_uuid, cycle_start_date, day_num)` PK, `status` ∈ `CLAIMED`/`MISSED`, `claimed_at`. `day_num`은 1~30 CHECK |
| `roycore_portal_returns` | 플레이어별·출발 월드별 복귀 좌표 (귀환 주문서가 저장) |
| `roycore_portal_last_origin` | 플레이어별 마지막 출발 월드 |
| `roycore_portal_destination` | `/roycore portal setdest` 목적지 좌표 |
| `roycore_portal_town_spot` | `/roycore portal settownspot` 마을 슬롯 중심 좌표 |
| `roycore_portal_return_region` | `/roycore portal setreturn` 모서리 1·2 좌표 |
| `roycore_portal_scroll_map` | **(1.2.1 신규)** 귀환 주문서 `FILLED_MAP` 고정 `map-id` (한 행, `id = 1`). 재시작 후 같은 그림 복원용 |
| `roycore_vault_blocks` | **(1.6.0 신규)** 공용 개인 금고 블록 — `(world, x, y, z)` PK, `registered_by`, `registered_at` (여러 곳 등록 가능) |
| `roycore_vault_data` | **(1.6.0 신규)** 플레이어별 54칸 보관함 — `player_uuid` PK, `contents_blob`(`ItemStack.serializeItemsAsBytes`), `updated_at` |
| `roycore_zones` | **(1.7.0 신규)** 개인 구역 — `id` PK AUTOINCREMENT, `owner_uuid`, `owner_name`, `world`, `slot`(월드별 1:N), `min_x/min_z/max_x/max_z`(X·Z 사각형 · Y 무제한), `unlocked_size`, `entrance_world/x/y/z/yaw/pitch`(NULL=미설정), `created_at`, `updated_at`, `UNIQUE(owner_uuid, world, slot)` |
| `roycore_zone_members` | **(1.7.0 신규)** 구역 멤버 — `(zone_id, player_uuid)` PK, `player_name`, `can_open_doors`, `can_open_chests`, `updated_at` (FK zone_id → roycore_zones ON DELETE CASCADE) |
| `roycore_zone_tickets` | **(1.7.0 신규)** 방문권 발행/사용 기록 — `ticket_uid` PK, `zone_id`, `issuer_uuid`, `issued_at`, `issued_to`, `redeemed_at`, `redeemed_by` (일일 한도 집계 + 1회용 판정) |
| `roycore_zone_visits` | **(1.7.0 신규)** 방문권으로 열린 임시 문 열기 권한 — `(zone_id, player_uuid)` PK, `expires_at`, `ticket_uid` (재시작 안전) |
| `roycore_zone_settings` | **(1.7.0 신규)** OP GUI 설정 오버라이드 — `setting_key` PK, `value`, `updated_at` (`base_size`, `expand_step`, `expand_cost`, `max_size`, `ticket_daily_limit`, `ticket_duration_minutes`, `spawn_protect_radius`) |
| `roycore_town` | **(1.4.0 신규)** 마을 등록 — `id` PK(기본 마을 `1`, 향후 확장 가능), `world`, `board_x/board_y/board_z`(등록된 게시판 독서대 좌표 = 마을 중심), `radius`(기본 32), `registered_by`, `registered_at`(`0`이면 미등록/비활성) |

- 두 달력 테이블은 `CREATE TABLE IF NOT EXISTS`로 추가되므로 1.1.0 DB에 그대로 붙습니다. 기존 테이블·행은 수정하지 않습니다.
- 1.0.0의 `roycore_portals` 테이블은 더 이상 사용하지 않습니다(기존 DB에 남아 있어도 무해).
- DB 파일이 손상된 경우 `.corrupt-YYYYMMDD-HHmmss.bak`으로 백업하고 새 파일로 재시도합니다. 새 파일도 열 수 없으면 메모리 SQLite로 임시 전환하고 콘솔에 경고합니다.

---

## 9. RoyRPG · RoyVisual을 위한 public API

`com.roy.roycore.RoyCorePlugin`은 다음 public API를 제공합니다. (1.1.0 API 유지 + 1.2.0 달력 API 추가)

```java
RoyCorePlugin core = RoyCorePlugin.getInstance();

// 공용 SQLite (단일 연결, query/execute/transaction 사용; getConnection()은 닫지 말 것)
DatabaseManager db = core.getDatabaseManager();

// 출석 코인 잔액 — RoyRPG 상점/보상에서 그대로 사용
AttendanceService attendance = core.getAttendanceService();
long balance = attendance.getBalance(player.getUniqueId());
boolean added = attendance.addCoins(player.getUniqueId(), player.getName(), 5L, "royrpg:mining");
boolean paid = attendance.trySpendCoins(player.getUniqueId(), 10L);
attendance.grantItemSafely(player, itemStack, "royrpg:skill_book");

// (1.2.0) 출석 달력 API
CalendarSnapshot snap = attendance.getCalendar(player);           // 시즌/일차/30칸 상태/연속/잔액
boolean claimedToday = snap.todayClaimed();
CalendarClaimResult claim = attendance.claimToday(player);        // 오늘 보상 1회 수령
// 테스트·다른 날짜 계산용: attendance.claimToday(uuid, name, LocalDate today, LocalDate firstJoinHint)
AttendanceService.CyclePosition pos = AttendanceService.cyclePosition(firstJoinDate, today); // 순수 계산

// (1.2.0) 달력 GUI / 자동 오픈
AttendanceCalendar calendar = core.getAttendanceCalendar();
calendar.open(player);                                            // 달력 열기
Inventory preview = calendar.buildInventory(snap);                // 54칸 미리보기(오프라인 검증용)
AttendanceCalendarAutoOpen auto = core.getAttendanceAutoOpen();   // 접속 자동 오픈 상태 머신

// 상점 커스텀 상품 액션·가드 등록
core.getAttendanceShop().registerHandler("royrpg:skill_book", (player, shopItem) -> true);
core.getAttendanceShop().registerGuard("royrpg:skill_book", (player, shopItem) -> true);

// 공용 NamespacedKey 헬퍼
NamespacedKey scrollKey = core.getKeys().portalScroll();
NamespacedKey townPortalKey = core.getKeys().townPortal();
NamespacedKey ownKey = RoyCoreKeys.of(this, "skill_cooldown");

// 포탈 서비스
PortalService portals = core.getPortalService();
Location destination = portals.getDestination();
Location townSpot = portals.getTownSpot();
TownPortalService townPortals = portals.getTownPortalService();
int active = townPortals.activeCount();

// (1.3.0) 관리자 플레이어 초기화 — 처음 접속한 캐릭터처럼 (인벤토리·대기 보관함은 그대로)
boolean ok1 = attendance.resetAttendance(uuid);   // 출석 기록·달력 시즌 시작일·연속/누적/오늘 수령 → 새 1일차, 코인 유지
boolean ok2 = attendance.resetCoins(uuid);        // 출석 코인 잔액 0
boolean ok3 = attendance.resetAll(uuid);          // 위 둘 모두

// (1.3.0) /roy 통합 허브(RoyRPG)에서 쓰는 공개 헬퍼
boolean openedCalendar = core.openCalendar(player);
boolean openedShop = core.openShop(player);
long coins = core.getBalance(player.getUniqueId());

// (1.4.0) 마을 등록(독서대 게시판) + 월드 매핑
TownService town = core.getTownService();
boolean registered = town.isRegistered();
boolean isBoard = town.isTownBoard(block);                 // 등록된 마을 게시판 독서대만 true (일반 독서대 false)
boolean inTown = town.isInTownRadius(location);             // 마을 반경(게시판 중심 3D 거리)
boolean handled = town.handleBoardInteract(player, block);  // 등록 게시판이면 TownBoardInteractEvent 발행 후 true
TownService.Town t = town.getTown();                        // world, boardX/Y/Z, radius, registeredBy, registeredAt
// isTownBoard(block) + TownBoardInteractEvent(com.roy.roycore.town) — RoyRPG가 리스너로 받아 일일 퀘스트 GUI 오픈
boolean disabled = core.isDisabledWorld(worldOrName);       // worlds.disabled (Arcade, Atelier …)
boolean frontier = core.isFrontierWorld(worldOrName);
boolean homestead = core.isHomesteadWorld(worldOrName);
boolean haven = core.isHavenWorld(worldOrName);
boolean coreWorld = core.isCoreGameplayWorld(worldOrName);  // Haven·Homestead·Frontier(+core-gameplay)
boolean commandBlocked = core.isCommandReturnBlocked(player); // /portal back 제한 판정 (관리자 바이패스 포함)

// (1.4.0) 조합 가능 여부 (기본 false = 상점 구매 전용)
boolean scrollCraft = core.getPortalItemFactory().isScrollCraftEnabled();
boolean townPortalCraft = core.getPortalItemFactory().isTownPortalCraftEnabled();

// (1.2.1) 귀환 주문서 커스텀 맵 (FILLED_MAP)
ReturnScrollMapManager scrollMap = core.getReturnScrollMapManager();
MapView scrollMapView = scrollMap.mapView();          // 없으면 지연 생성
int scrollMapId = scrollMap.mapId();                   // DB에 저장된 고정 map-id
boolean customMap = core.getPortalItemFactory().scrollCustomMap();

// (1.6.0) 공용 개인 금고
VaultService vault = core.getVaultService();
vault.register(block, player.getName());         // OP 등록 (RegisterResult: SUCCESS / ALREADY / FAILED)
vault.unregister(block);                         // 해제 (보관 데이터 유지)
vault.isVault(block);                            // 등록 금고 블록인지
ItemStack[] contents = vault.loadContents(uuid); // 54칸 복원
vault.saveContents(uuid, contents);
VaultService.ClearResult clr = vault.clearDisplays(); // ghost / duplicate / kept
NamespacedKey vaultDisplayKey = core.getKeys().vaultDisplay(); // roycore:vault_display (TextDisplay=world|x|y|z|MATERIAL · ItemDisplay=...|item)
vault.spawnItemDisplay(vault.vaults().iterator().next(), Bukkit.getWorlds().get(0)); // 1.7.1 ItemDisplay(roymc:personal_vault_01) 소환

// (1.7.0) 개인 구역 보호
ZoneService zoneService = core.getZoneService();
Zone zone = zoneService.zoneAt(world, blockX, blockZ);        // 청크 인덱스 캐시 O(1) 조회
boolean inside = zoneService.canEnter(zone, player);          // 소유자·OP·멤버·활성 방문권
boolean canUse = zoneService.canInteract(zone, player, block); // 문 계열 / 상자·설비 화이트리스트
ZoneService.Result res = zoneService.expand(player);          // create/move/setEntrance/deleteOwned 동일 패턴
zoneService.adjustSetting(ZoneService.SettingKey.EXPAND_COST, 5); // OP GUI 설정(DB 저장)
int pts = zoneService.drawPreview(world, minX, minZ, maxX, maxZ, baseY); // 경계 기둥 파티클
zoneService.showBoundary(player);                            // 1.7.3 경계 벽 5초 미리보기(본인/방문 구역 · 2초 쿨타임)
zoneService.startBoundaryPreview(player, world, minX, minZ, maxX, maxZ); // 생성·확장·이전 자동 미리보기(본인에게만)
// (1.7.4) 구역 방문 알림 + 간단 방명록
ZoneGuestbookService guestbook = core.getZoneGuestbook();
guestbook.sign(player, "한 줄 메시지");                      // 1~50자 · 금칙어 · 30초 쿨타임 · 구역당 최근 50건 유지
guestbook.listEntries(zone.id(), 10, 0);                     // 최신순 10건 (페이지당)
guestbook.notifyVisitEntry(visitor, zone);                   // 주인 온라인 채팅 / 오프라인 DB(roycore_zone_visit_log) 기록
guestbook.handleOwnerJoin(owner);                            // 다음 접속 시 부재 중 방문 기록 1회 요약 알림
zoneService.handleVisitEntry(visitor, zone, from);           // PlayerMoveEvent·Teleport·Vehicle·Join 진입 감지(같은 방문권 기간 1회)
RoyCoreKeys keys = core.getKeys();
NamespacedKey ticketKey = keys.zoneTicket(); // roycore:zone_ticket(+ _zone / _issuer / _uid)
```

- 1.2.0에서도 1.1.0 public 시그니처(`getBalance`, `addCoins`, `trySpendCoins`, `grantItemSafely`, `grantItemsSafely`, `countPendingItems`, `claimPendingRewards`, `withdrawCoins`, `createCoinItem`, `isAttendanceCoin`, `depositHeldCoin(Player, ItemStack)`, `AttendanceShop.registerHandler/registerGuard`, `PortalService`, `PortalItemFactory` 등)는 그대로 유지됩니다.
- `depositHeldCoin(Player, ItemStack, EquipmentSlot)` 오버로드가 추가되었습니다(주 손/보조 손 지정).
- `processDailyLogin(Player)`은 호환용으로만 남아 있으며 **1.2.0부터 보상을 지급하지 않습니다**(달력 상태만 준비). 일일 보상 지급은 `claimToday`를 사용하세요.
- 신규 타입(1.2.1): `ReturnScrollMapManager`, `ScrollMapRenderer`(픽셀 아트 + `paint(MapCanvas)`), `PortalItemFactory#scrollCustomMap()`, `RoyCorePlugin#getReturnScrollMapManager()`.
- 신규 타입(1.2.0): `CalendarSnapshot`, `CalendarDay`, `CalendarDayStatus`(`CLAIMED`/`MISSED`/`TODAY`/`UPCOMING`), `CalendarClaimResult`, `ClaimStatus`, `AttendanceCalendar`, `AttendanceCalendarAutoOpen`, `SoundResolver`.

---

### 9.1 아늑함 `CozyApi` (1.8.0 · RoyRPG → RoyCore 조회 전용)

```java
RoyCorePlugin core = RoyCorePlugin.getInstance();
CozyApi cozy = core.getCozyApi(); // 비활성/미초기화면 null

int tier = cozy.getHouseTier(player.getUniqueId());                 // 0~5 (현재 위치 구역 소유·멤버 → 없으면 홈 구역)
double mult = cozy.getCampfireMultiplier(player.getUniqueId());     // 1.0 · Lv.1~5 = 1.10/1.15/1.20/1.30/1.40 (현재 위치 구역 소유·멤버)
boolean cleared = cozy.clearActiveBoon(player.getUniqueId());       // 탑 입장 시 외출 보너스 해제 (remove-in-tower:false 면 no-op)

CozyService cozyService = core.getCozyService();                    // GUI·스캔·상태 직접 접근(내부용)
```

> 의존 방향은 **RoyRPG → RoyCore 조회만** 입니다. RoyCore는 RoyRPG를 참조하지 않습니다. RoyRPG 0.15.4는 `CozyHook`(안전 리플렉션)으로 `getCozyApi()`를 호출하며, RoyCore 구버전/미설치 시 모닥불 배율 1.0으로 폴백합니다.

## 10. 테스트 체크리스트 — 관리자/서버 로드

- [ ] 서버 시작 로그에 `RoyCore 활성화 완료 — ... 조합 가능: 주문서=false, 마을 포탈=false ... 마을=미등록 ...` 출력
- [ ] `plugins/RoyCore/config.yml` (`config-version: 7`, `worlds.*`, `town.*`, `portal.scroll.craft-enabled: false`, `portal.town-portal.craft-enabled: false`, `portal.command-return-admin-bypass: true`) 생성, 1.3.0 설정이 있던 서버는 `config-v1.3.0.bak.yml` 자동 백업
- [ ] `roycore.db`에 `roycore_town` 테이블이 추가되고 기존 출석·달력·포탈 좌표·잔액이 그대로 유지
- [ ] 마을 게시판으로 쓸 독서대(`LECTERN`)를 보고 `/roycore town register` → 성공 메시지 + `/roycore town info`에 좌표·반경(32)·등록자 표시. 다른 독서대를 우클릭하면 책이 열리고(일반 독서대), 등록된 독서대를 우클릭하면 책이 열리지 않고 RoyRPG 일일 퀘스트 GUI(27칸)가 열림
- [ ] `/roycore town unregister` → 어떤 독서대도 게시판으로 동작하지 않음
- [ ] Haven 월드에서 일반 계정으로 블록 설치/파괴 시도 → 차단 메시지, 관리자(`roycore.admin`)는 가능
- [ ] 본 월드 3개(`Haven`·`Homestead`·`Frontier`) 안에서 `/portal back` → 차단 안내 메시지 / `Arcade`·`Atelier`에서 `/portal back` → 정상 복귀 / 관리자는 본 월드에서도 통과
- [ ] 귀환 주문서(`FILLED_MAP`)와 마을 포탈 아이템은 본 월드 3개 안에서도 정상 동작(귀환·포탈 열기)
- [ ] 출석 상점 가격: 특수 인챈트 북 **100**, 마을 포탈 **300**, 귀환 주문서 **10**코인, 조합대에 주문서·마을 포탈 레시피 없음

### (1.3.0 이하 기존 항목 — 회귀 확인)
- [ ] 서버 시작 로그에 `RoyCore 활성화 완료 — ... 출석 달력 자동오픈=resource_pack ...` 출력
- [ ] `plugins/RoyCore/config.yml` (`config-version: 5`, `portal.scroll.custom-map: true`, `material: "FILLED_MAP"`, 상점 `scroll.material: "FILLED_MAP"`) 생성, 1.2.1 설정이 있던 서버는 `config-v1.2.1.bak.yml` 자동 백업
- [ ] 서버 시작 로그에 `귀환 주문서 커스텀 맵 생성 — map-id=N` → 재시작 후 `귀환 주문서 커스텀 맵 복원 — map-id=N`(같은 숫자)
- [ ] `roycore.db`에 `roycore_portal_scroll_map` 테이블 생성, 기존 출석·달력·포탈 좌표·잔액 유지
- [ ] `/roycore info`에서 목적지·마을 중심·활성 마을 포탈 0개·복귀 영역·마을(1.4.0)·SQLite 표시, `/roycore reload` 오류 없음
- [ ] 출석 상점에 `마을 포탈(300)`, `귀환 주문서(10)`, `황금 사과(5)`, `특수 인챈트 북(100)` 노출 (1.4.0 가격)

### 출석 달력 GUI
- [ ] 접속 → (리소스팩 로딩이 끝난 뒤) 달력 GUI가 자동으로 한 번 열림
- [ ] 1~30일차가 5줄×6칸 가운데 정렬로 보이고, 6번째 줄에 `내 출석 현황`·`출석 상점`·`시즌 안내`가 있음
- [ ] 오늘 칸이 금색(반짝임)이고, 클릭하면 코인 적립 + 초록 체크로 즉시 바뀌며 `제 N일차 출석 보상 +5 코인` 메시지가 옴
- [ ] 같은 날 다시 클릭하면 `오늘 출석은 이미 완료했습니다.`만 나오고 코인·아이템은 **중복 지급 없음**
- [ ] 수령 클릭 후 약 3초(`delay-ticks: 60`) 뒤 화면 중앙 `출석 완료!` 타이틀 + 효과음
- [ ] 지난 날 중 못 받은 칸이 배리어(빨간 X)로 보이고 클릭해도 지급 없음
- [ ] 아직 안 온 날은 회색 유리판, 클릭해도 무반응
- [ ] GUI를 닫고 `/attendance`로 다시 열면 같은 날 자정 전까지 다시 수령 가능(이미 받았으면 초록 체크 상태)
- [ ] GUI 하단 `출석 상점` 버튼 클릭 → 출석 상점 GUI 열림
- [ ] 같은 날 재접속하면 달력이 자동으로 다시 열리지 않음
- [ ] 여분 계정으로 다음 날(또는 날짜를 어제로 바꾼 DB) 재접속 → 전날 미수령은 X, 오늘 칸 클릭 수령
- [ ] 7일차까지 하루도 놓치지 않고 수령 → 7일차에 보너스 +20 코인 + 7일 선물(대기 보관함 경유), 부제목에 보너스 문구 + 레벨업 효과음
- [ ] 3일차를 놓친 계정으로 7일차 수령 → 보너스 **없음** (`milestone-require-no-missed: true`)
- [ ] `milestone-require-no-missed: false`로 바꾸고 `/roycore reload` → 놓친 날이 있어도 7일차에 보너스 지급
- [ ] 30일차 수령 → 30일 보너스(100 코인 + 다이아 3개), 다음 날 접속 시 2시즌 1일차로 새 달력 + 모든 칸 새 상태
- [ ] `auto-open.mode: delay`(80틱)/`off` 동작 확인
- [ ] 리소스팩을 거절(`DECLINED`)하거나 다운로드 실패해도 `after-pack-delay-ticks` 뒤 달력이 열림
- [ ] `/attendance status`가 `N시즌 M일차 (수령 완료/미수령) · 연속 …` 형태로 출력

### 출석 코인 입금 (1.2.0 수정)
- [ ] `/attendance withdraw 10` → 주 손에 든 출석 코인을 **허공(공중)에서 우클릭** → 1개 입금 + `출석 코인 1개를 잔액에 넣었습니다.`
- [ ] 출석 코인을 **블록을 보고 우클릭**, 또는 **쉬프트+우클릭** → 각각 1개 / 전부 입금
- [ ] **보조 손(오프핸드)**에 든 출석 코인으로 우클릭 → 보조 손에서 정확히 차감·입금
- [ ] 일반 아이템(GOLD_NUGGET 등) 우클릭은 영향을 받지 않음

### 포탈 — 귀환 주문서 (1.2.1 `FILLED_MAP` 그림)
- [ ] `/roycore give scroll <닉> 1` → 손에 든 귀환 주문서가 **종이가 아닌 지도(양피지·보라/금색 테두리·포탈 소용돌이·`귀환` 글자)** 로 보임, 이름·로어·반짝임 유지
- [ ] 주문서를 **우클릭(지도 사용으로 소비되지 않음)** 또는 손에 들고 F5 화면으로 봐도 같은 그림, 다른 플레이어가 봐도 같은 그림
- [ ] 조합대 `PEP/EOE/PEP` 결과와 `/attendance shop` 귀환 주문서(10코인) 구매 결과도 같은 그림 주문서(1장씩)
- [ ] 서버 재시작 후에도 같은 그림이 유지(로그의 map-id 동일), 기존에 받아 둔 `PAPER` 귀환 주문서도 그대로 우클릭→3초 채널링→귀환·1장 소모
- [ ] 주문서를 여러 장 받으면 인벤토리에서 겹치지 않고 한 칸에 1장씩 들어감
- [ ] `portal.scroll.custom-map: false` + `material: "PAPER"` + `/roycore reload` → 기존 종이 주문서·16장 스택으로 돌아감

### 포탈 — 귀환 주문서 (1.2.0 수정)
- [ ] 필드에서 주문서 우클릭 → 3초 채널링 → 목적지로 이동 + **주문서 1장 감소**
- [ ] **Multiverse-Inventories 사용 환경**: 인벤 공유가 없는 로비(월드 A)로 이동한 뒤, 다시 인벤 공유 월드(월드 B)로 돌아왔을 때 주문서가 **1장 줄어든 상태**로 남아 있음
- [ ] 채널링 중 이동/피격 시 취소, 주문서 소모 없음
- [ ] 크리에이티브 모드에서는 소모 없음
- [ ] 텔레포트 실패 시(목적지 월드 미로드 등) 주문서가 그대로 남아 있음

### 포탈 — 마을 포탈 / 복귀 영역 (1.1.0 기능 회귀 확인)
- [ ] 조합대에서 `PEP/EOE/PEP` 귀환 주문서, `GDG/DOD/GDG` 마을 포탈 제작
- [ ] 마을 포탈 1개 소지 중 조합·줍기·상점 구매·`/roycore give townportal` 차단(`--force` 강제), 오프핸드/커서 소지도 차단
- [ ] 마을 포탈 우클릭 → 현장↔마을 양방향 포탈 연출, 누구나 걸어 들어가 이동, 2초 재진입 쿨타임, 180초 만료, `/roycore portal list|closeall`
- [ ] `portal.town-portal.consume-on-use: true`로 바꾼 뒤 열면 **여는 순간** 1개 소모 (Multiverse-Inventories 환경에서도 유지)
- [ ] 로비 복귀 영역: 들어가면 마지막 출발 위치로 자동 복귀, 파티클 표시

### 멀티 플러그인 API
- [ ] `RoyCore-1.7.3.jar` + `RoyRPG-0.3.0.jar` 동시 로드 시 예외 없음, `RoyRPG` 상점의 특수 인챈트 북(60코인) 정상 구매
- [ ] `/attendance shop` 진열의 귀환 주문서 아이콘이 종이가 아니라 그려진 지도 그림으로 보이는지 확인
- [ ] (선택) `addCoins` / `trySpendCoins` / `getBalance` / `getCalendar` / `claimToday` 호출 결과 일치

---

## 11. 알려진 한계 · 참고

- 전통 Paper API만 사용: 인게임 지도는 `MapCanvas#setPixelColor`(java.awt.Color)로 그리며, 클라이언트에서는 맵 팔레트(기본 지도 색)로 가장 가까운 색으로 양자화되어 보입니다(보라·금색·크림·남보라 계열은 팔레트에 있어 구분 잘 됨).
- 지도 데이터(`world/data/map_<id>.dat`)와 `roycore_portal_scroll_map`의 map-id가 함께 있어야 재시작 후 그림이 유지됩니다. 월드 폴더를 지우거나 맵 파일을 삭제하면 다음 부팅 때 새 맵(새 map-id)이 만들어집니다.
- 지도는 `setLocked(true)`로 잠가 지도 확대·수정을 막습니다. `/give filled_map` 같은 외부 지도와 map-id가 겹치지 않도록 이 플러그인 전용 id를 씁니다.
- 실제 게임 클라이언트 테스트는 제작 환경에서 수행하지 못했습니다. 서버 부팅·플러그인 로드·명령어·SQLite·달력 로직·GUI 인벤토리 구성·자동 오픈 상태 머신·조합법 등록·Display 엔티티 정리는 Paper 26.3 build 278 서버에서 자동 검증했지만, 플레이어 접속이 필요한 GUI 클릭·타이틀 표시·우클릭 입금·Multiverse 월드 이동·지도 그림의 인게임 표시는 위 체크리스트로 확인해 주세요.
- **첫 접속일**: `Player#getFirstPlayed()`(서버가 기록한 그 플레이어의 첫 접속 시각)을 KST 날짜로 바꿔 사용합니다. 1.1.0에서 올라온 기존 플레이어는 첫 접속일이 과거라서, 이번 시즌의 지난 날들이 X로 보일 수 있습니다. 달력 시작일은 `roycore_attendance_calendar_state.first_join_date`에 저장되며, 나중에 바꾸려면 DB의 해당 값을 고치면 됩니다.
- **리소스팩 자동 오픈**: 리소스팩을 `server.properties`의 설정 단계(configuration phase)에서 보내는 서버에서는 플레이 단계의 `PlayerResourcePackStatusEvent`가 오지 않을 수 있습니다. 이 경우 `fallback-delay-ticks`(기본 10초) 폴백으로 열립니다. 너무 늦다면 `fallback-delay-ticks`를 줄이거나 `auto-open.mode: delay`로 `delay-ticks`를 조정하세요.
- 마을 포탈의 마지막 도착 자리 보정은 포탈 주변 8방향을 탐색합니다. 지형이 매우 좁거나 공중이면 포탈 발판 위치 그대로 도착할 수 있습니다.
- 복귀 영역 직육면체가 매우 큰 경우 파티클은 로드된 청크 안에서만 보입니다(성능 보호).
- 마을 포탈 끝이 복귀 영역과 겹치지 않도록 `settownspot` 위치를 잡아 주세요.
- Display 엔티티 연출 크기·높이·회전은 `portal.visuals.*`에서 조정할 수 있습니다.
- Paper 26.3에서 Display 엔티티는 `isValid()`가 false로 보고되는 사례가 있어, 코드에서는 `isValid()` 대신 직접 참조 제거와 PDC 태그 기반 정리를 사용합니다.
- 리소스팩은 전혀 필요하지 않습니다.

---

## 12. 프로젝트 구조

```text
RoyMC/                                 ← 모노레포 루트 (문서: 루트 README.md)
├─ settings.gradle.kts (rootProject.name = "RoyMC", include("roy-core", "roy-rpg", "roy-visual"))
├─ build.gradle.kts (subprojects 공통: Java 25 툴체인·UTF-8·mavenCentral·PaperMC 저장소)
├─ gradle.properties, gradlew / gradlew.bat, gradle/wrapper/
├─ build.bat / build.sh
├─ README.md · CHANGELOG.md
├─ roy-core/                           ← 이 모듈
│  ├─ build.gradle.kts (group com.roy.roycore, version 1.8.0, archivesName RoyCore)
│  ├─ README.md (이 문서)
│  └─ src/main/
│     ├─ resources/
│     │  ├─ plugin.yml (version ${version} → 1.2.2)
│     │  └─ config.yml (config-version: 5, 상점 scroll 아이콘 FILLED_MAP)
│     └─ java/com/roy/roycore/
│        ├─ RoyCorePlugin.java
│        ├─ config/ConfigManager.java (구버전 config 자동 백업·교체: v1.0.0/v1.1.0)
│        ├─ database/DatabaseManager.java (달력 테이블 2종 추가)
│        ├─ util/RoyCoreKeys.java, Text.java, ItemUtil.java, SoundResolver.java (1.2.0)
│        ├─ portal/
│        │  ├─ PortalService.java (텔레포트 전 주문서 차감 + 실패 시 롤백)
│        │  ├─ ReturnScrollMapManager.java (1.2.1 — FILLED_MAP 복원/생성·map-id SQLite 저장)
│        │  ├─ ScrollMapRenderer.java (1.2.1 — 128×128 귀환 주문서 픽셀 아트·도트 글자)
│        │  ├─ TownPortalService.java, TownPortalVisual.java, PortalItemFactory.java
│        │  ├─ PortalListener.java, CombatTracker.java, ReturnPoint.java
│        ├─ attendance/
│        │  ├─ AttendanceService.java (달력 시즌/수령 로직, depositHeldCoin HAND/OFF_HAND)
│        │  ├─ AttendanceCalendar.java (1.2.0 GUI 54칸), AttendanceCalendarAutoOpen.java (1.2.0)
│        │  ├─ CalendarSnapshot.java, CalendarDay.java, CalendarDayStatus.java,
│        │  │  CalendarClaimResult.java, ClaimStatus.java (1.2.0)
│        │  ├─ AttendanceListener.java (접속 준비 + 코인 우클릭 ignoreCancelled=false)
│        │  ├─ AttendanceRecord.java, AttendanceResult.java, MilestoneReward.java
│        │  ├─ AttendanceShop.java, ShopItem.java, ShopPurchaseHandler.java
│        ├─ town/ (1.4.0)
│        │  ├─ TownService.java (roycore_town · isTownBoard · isInTownRadius · register/unregister)
│        │  ├─ TownBoardInteractEvent.java (등록된 독서대 우클릭 커스텀 이벤트)
│        │  └─ TownListener.java (등록 독서대 바닐라 책 열기 취소 + 이벤트 발행 · 게시판 파괴 보호)
│        ├─ world/ (1.4.0)
│        │  └─ WorldProtectionListener.java (Haven 블록 설치/파괴 보호 · roycore.admin 바이패스)
│        └─ command/
│           ├─ RoyCoreCommand.java, PortalCommand.java, AttendanceCommand.java
├─ roy-rpg/README.md (2차 — 0.1.0 구현 완료)
└─ roy-visual/ (3차 — RoyVisual 0.2.0, README.md · CHANGELOG.md)
```
