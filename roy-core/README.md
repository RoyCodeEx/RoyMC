# RoyCore — Paper 26.3 포탈 + 출석부 코어 플러그인 (v1.1.0)

Paper **26.3** / **Java 25** / **Gradle Kotlin DSL** 기준으로 만든 RoyCore 플러그인입니다.
포탈과 출석부를 한 플러그인으로 묶고, 앞으로 만들 **RoyRPG · RoyVisual**이 `depend: [RoyCore]`로 그대로 붙을 수 있도록 SQLite·잔액 서비스·공용 NamespacedKey·상점 확장 훅을 public API로 열어 두었습니다.

> **소속 모듈**: 이 문서는 `RoyMC` 모노레포의 1차 코어 모듈 **`roy-core/`** 문서입니다. 저장소 전체 구조·공통 빌드·새 모듈 활성화 방법은 루트 [`README.md`](../README.md)를 참고하세요.

---

## 1. 1.1.0 변경 요약 (1.0.0 → 1.1.0)

| 항목 | 1.0.0 | 1.1.0 |
|---|---|---|
| 포탈 아이템 | `ENDER_EYE` 블록 설치형(흑요석 설치) 영구 포탈 1종 | **귀환 주문서**(`PAPER`, 1회용) + **마을 포탈**(`ENDER_EYE`, 1인 1개 재사용) 2종 |
| 블록 설치 | `CRYING_OBSIDIAN` 블록 설치·캐기 드롭 | **없음** — 블록을 설치/파괴하지 않고 Display 엔티티 + 파티클로만 연출 |
| 양방향 이동 | 설치한 블록끼리 | **마을 포탈**이 현장 ↔ 마을 슬롯을 잇는 양방향 포탈을 180초간 개방 (누구나 이용 가능) |
| 로비 복귀 | 없음 | **고정 복귀 포탈 영역**(`/roycore portal setreturn pos1/pos2`)에 들어가면 마지막 출발 위치로 자동 복귀 |
| 출석 완료 | 채팅 메시지 + 7일 마일스톤 효과음 | 채팅 + **1초 뒤 화면 중앙 대형 타이틀** + 효과음(일반/마일스톤) |
| 명령어 | `/roycore setspawn`, `/roycore portal give` | `/roycore portal setdest`, `/roycore portal settownspot`, `/roycore portal setreturn`, `/roycore portal list|closeall`, `/roycore give scroll|townportal` (구 명령어는 호환 별칭으로 유지) |
| 상점 | 마을 포탈 30코인 | **마을 포탈 15코인**, **귀환 주문서 10코인** (금액·슬롯·enabled 모두 config) |
| config.yml | `config-version` 없음 | `config-version: 2` — **1.0.0 config는 자동 백업(`config-v1.0.0.bak.yml`) 후 1.1.0 기본값으로 교체** |

> **업그레이드 참고**: 1.0.0 서버에 설치된 `CRYING_OBSIDIAN` 포탈 블록은 일반 흑요석처럼 남습니다(이제 캐도 아이템이 나오지 않으며, 엔티티 연출은 서버 시작 시 고아 정리 루틴이 지웁니다). 기존 복귀 좌표(`roycore_portal_returns`, `roycore_portal_last_origin`)와 출석 데이터는 그대로 이어집니다.

---

## 2. 3단 로드맵

| 단계 | 모듈 폴더 | 플러그인 | 담당 기능 | 의존 관계 |
|---|---|---|---|---|
| 1차 | `roy-core` | **RoyCore** | 공통 PDC·SQLite, 출석부, 포탈(귀환 주문서·마을 포탈·복귀 영역) | 없음 |
| 2차 | `roy-rpg` | **RoyRPG** | 보조 직업, 스킬, 특수 인챈트 북 | `compileOnly(project(":roy-core"))` + `depend: [RoyCore]` |
| 3차 | `roy-visual` | **RoyVisual** | 계절, 코스튬 (리소스팩·패킷 의존) | `compileOnly(project(":roy-core"))` + `depend: [RoyCore]` |

RoyRPG / RoyVisual의 `plugin.yml`에는 아래처럼 선언하면 됩니다.

```yaml
depend: [RoyCore]
api-version: '26.3'
```

각 모듈의 `build.gradle.kts`에서는 `compileOnly(project(":roy-core"))`로 이 코어 모듈의 클래스를 참조합니다. 서버에는 `RoyCore-1.1.0.jar`와 각 모듈 jar를 함께 넣으면 됩니다. `roy-rpg` · `roy-visual` 설치는 루트 `README.md` 4장을 참고하세요.

---

## 3. 요구 사항 & 빌드

- **JDK 25** (Temurin/Adoptium 25 권장)
- 인터넷 연결: 첫 빌드 때 Gradle 9.8.1과 Paper API `26.3.build.+`(현재 `26.3.build.278-stable`)를 내려받습니다.
- 표준 Gradle Wrapper(`gradlew`, `gradlew.bat`, `gradle/wrapper/`)는 모노레포 루트에 있습니다.
- 공통 저장소(mavenCentral·PaperMC)와 Java 25 툴체인·UTF-8 인코딩은 루트 `build.gradle.kts`의 `subprojects` 블록에서 상속됩니다.

### Windows에서 한 번에 빌드
저장소 루트에서 **`build.bat` 더블클릭** → Java 25 확인 → `gradlew.bat clean build --no-daemon` → `roy-core\build\libs\RoyCore-1.1.0.jar`.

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
성공하면 **`roy-core/build/libs/RoyCore-1.1.0.jar`** 가 생성됩니다.

> 빌드 결과물(jar)은 저장소에 커밋하지 않습니다(`.gitignore`의 `*.jar` — Gradle wrapper jar만 예외). 이 모듈의 jar는 JDK 25.0.5.1 + Paper 26.3 build 278 테스트 서버에 로드해 검증한 1.1.0 산출물과 동일합니다.

> **이 저장소에서 확인한 것**: JDK 25.0.5.1 + Gradle 9.8.1 컴파일·jar 빌드 성공, Paper 26.3 build 278 테스트 서버에 로드 성공. 서버 실기에서 플러그인 활성화, 신규 SQLite 테이블 생성, `/roycore info`, `/roycore reload`, 콘솔 명령, 두 조합법 등록, 상점 상품 로드, 공개 API(출석 잔액/상점 핸들러) 연동, 마을 포탈 Display/Interaction/TextDisplay 생성·제거·청크 재로드 정리까지 확인했습니다.
> 게임 클라이언트 접속이 필요한 부분(채널링·전투 쿨타임·걷기 판정·우클릭·GUI 구매·타이틀 표시)은 아래 10장 체크리스트로 직접 확인해 주세요.

---

## 4. 서버 적용 & 첫 설정

1. Paper 26.3 서버의 `plugins/`에 `RoyCore-1.1.0.jar`를 복사하고 서버를 재시작합니다.
2. `plugins/RoyCore/config.yml`과 `roycore.db`가 자동 생성됩니다.
   - 1.0.0에서 올라오면 기존 `config.yml`은 `config-v1.0.0.bak.yml`로 백업되고 새 1.1.0 기본 설정이 생성됩니다. (DB 유지)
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

---

## 5. 아이템과 사용 흐름

### 5.1 귀환 주문서 (1회용 개인 귀환)

- 재질 `PAPER`, 인챈트 광택, PDC 태그 `roycore:portal_scroll = v1` (마을 포탈과 구분됨).
- **우클릭(공중·블록 모두, 주 손) → 3초 채널링**(`portal.channel-seconds`).
  - 이동(`portal.channel-move-tolerance` 초과) 또는 피격 시 취소.
  - 전투 쿨타임(10초) 중에는 시작 불가.
  - 채널링 중 손에서 주문서가 사라져도 취소.
- 완료 시:
  1. 출발 위치를 월드별로 SQLite에 저장 (`roycore_portal_returns` + `roycore_portal_last_origin`)
  2. `/roycore portal setdest` 목적지로 텔레포트
  3. **주문서 1장 소모** (크리에이티브 모드 제외, `portal.scroll.consume-on-use: true`)
- **블록 설치 없음** — 우클릭해도 블록을 설치/파괴하지 않습니다.
- 조합법(기본): `PEP / EOE / PEP` (P=엔더 진주, E=자수정 조각, O=엔더의 눈) → config `portal.scroll.recipe.*`에서 변경/비활성화 가능.
- 출석 상점에서 `10 코인`으로 구매 가능 (`attendance.shop.items.scroll`).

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
  - **소모 여부**: 기본 **소모되지 않음**(재사용, `portal.town-portal.consume-on-use: false`). `true`로 바꾸면 열 때 1개가 소모됩니다.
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

### 5.5 출석 완료 타이틀 + 효과음

- 하루 첫 접속으로 출석이 적립(`result.awarded()`)되면 채팅 메시지와 함께 **20틱(1초) 뒤** 화면 중앙에 타이틀을 띄웁니다.
  - Title: `<gold><bold>출석 완료!</bold></gold>`
  - Subtitle: `+{totalCoins} 코인 지급 · 연속 {streak}일째` (마일스톤이면 `milestone-suffix`가 뒤에 붙음)
  - 표시 시간: fadeIn 300ms / stay 3000ms / fadeOut 700ms (모두 config)
  - 효과음: 일반 `ENTITY_EXPERIENCE_ORB_PICKUP`, 마일스톤 `ENTITY_PLAYER_LEVELUP`
- 모두 `attendance.login-title.*`에서 수정/비활성화할 수 있습니다. 접속 직후 `player.isOnline()`을 확인한 뒤 표시합니다.

---

## 6. 명령어 & 권한

| 명령어 | 설명 | 권한 |
|---|---|---|
| `/roycore portal setdest` | 현재 위치를 포탈 목적지로 저장 | `roycore.admin` |
| `/roycore portal settownspot` | 현재 위치를 마을 포탈 슬롯 중심으로 저장 | `roycore.admin` |
| `/roycore portal setreturn pos1\|pos2\|clear\|status` | 로비 복귀 영역 관리 | `roycore.admin` |
| `/roycore portal list` | 활성 마을 포탈 목록(주인·좌표·남은 시간) | `roycore.admin` |
| `/roycore portal closeall` | 활성 마을 포탈 모두 닫기 | `roycore.admin` |
| `/roycore give scroll <플레이어> [수량]` | 귀환 주문서 지급(1~64) | `roycore.admin` |
| `/roycore give townportal <플레이어> [--force]` | 마을 포탈 지급(1인 1개 제한, `--force`로 무시) | `roycore.admin` |
| `/roycore setspawn` | (호환 별칭) `portal setdest`와 동일 + 안내 문구 | `roycore.admin` |
| `/roycore portal give <플레이어> [수량]` | (호환 별칭) 귀환 주문서 지급 | `roycore.admin` |
| `/roycore reload` | `config.yml` 다시 불러오기(활성 마을 포탈은 닫힘) | `roycore.admin` |
| `/roycore info` | 목적지·마을 중심·활성 포탈 수·복귀 영역·DB 상태 확인 | `roycore.admin` |
| `/portal back` | 마지막 출발 위치로 복귀 | `roycore.portal.use` |
| `/attendance` | 내 출석·연속일수·잔액 확인 | `roycore.attendance.use` |
| `/attendance shop` | 출석 상점 GUI (귀환 주문서·마을 포탈·황금 사과) | `roycore.attendance.shop` |
| `/attendance withdraw <수량>` | 잔액을 실물 출석 코인으로 출금 | `roycore.attendance.use` |
| `/attendance claim` | 대기 보관함 수령 | `roycore.attendance.use` |
| `/attendance give <플레이어> <수량>` | (관리자) 출석 코인 잔액 지급 | `roycore.attendance.admin` |

기본 권한: `roycore.admin`, `roycore.attendance.admin` = OP / `roycore.portal.use`, `roycore.attendance.use`, `roycore.attendance.shop` = 모든 플레이어(true).

---

## 7. `config.yml` 핵심 항목

- `config-version`: 2 (1.0.0 파일은 자동 백업 후 교체)
- `database.file-name`: SQLite 파일명 (기본 `roycore.db`)
- `portal.combat-cooldown-seconds`: 전투 후 포탈 차단 시간(초, 기본 10)
- `portal.channel-seconds` / `portal.channel-move-tolerance`: 귀환 주문서 채널링 시간·이동 취소 거리
- `portal.scroll.*`: 귀환 주문서 재질·이름·로어·스택·`consume-on-use`·조합법
- `portal.town-portal.*`: 마을 포탈 재질·이름·로어·스택·`consume-on-use`(기본 false)·`max-per-player`·조합법·`duration-seconds`(180)·`reentry-cooldown-seconds`(2)·`trigger-radius`(1.0)·`slots.*`·`label`·`label-timer`·`show-timer`
- `portal.return-region.*`: `enabled`, `entry-cooldown-seconds`(3), `particle-interval-ticks`(10), `particle-count`(4), `particle-proximity-radius`(32), `particle-types`
- `portal.visuals.*`: Display 엔티티 연출 (`enabled`, `block-material`, `item-material`, `block-scale-width/height/depth`, `block-height-offset`, `item-scale`, `item-height-offset`, `text-height-offset`, `interaction-width/height`, `particles.*`)
- `attendance.login-title.*`: 출석 타이틀 (`enabled`, `delay-ticks`, `title`, `subtitle`, `milestone-suffix`, `fade-in-ms`, `stay-ms`, `fade-out-ms`, `sound`, `milestone-sound`, `volume`, `pitch`)
- `attendance.daily-coins`, `attendance.withdraw.*`, `attendance.coin.*`, `attendance.milestones.*`, `attendance.auto-convert.*`, `attendance.shop.*` (기존과 동일 + 상품 `town_portal`, `scroll`; `action: portal_item`은 귀환 주문서 호환 별칭)
- `messages.*`: 모든 안내 메시지 (MiniMessage)

> 텍스트는 모두 MiniMessage 문법입니다. 예: `<gold>가격: {cost} 코인</gold>`

---

## 8. SQLite 데이터 구조 & 드라이버 처리

Paper 26.3 서버에는 SQLite JDBC(`org.sqlite.JDBC`)가 기본 번들되어 있습니다. `DatabaseManager`는 `Class.forName("org.sqlite.JDBC")`로 드라이버를 명시 로드하고 `plugins/RoyCore/` 아래 DB 파일을 엽니다. `build.gradle.kts`에도 `compileOnly("org.xerial:sqlite-jdbc:3.55.0.0")`를 명시해 두었습니다.

| 테이블 | 용도 |
|---|---|
| `roycore_attendance` | 플레이어별 마지막 출석일(KST), 연속/최고/누적 일수, 코인 잔액 |
| `roycore_pending_rewards` | 인벤토리 부족으로 보류된 아이템(직렬화 바이트) |
| `roycore_portal_returns` | 플레이어별·출발 월드별 복귀 좌표 (귀환 주문서가 저장) |
| `roycore_portal_last_origin` | 플레이어별 마지막 출발 월드 |
| `roycore_portal_destination` | `/roycore portal setdest` 목적지 좌표 |
| `roycore_portal_town_spot` | `/roycore portal settownspot` 마을 슬롯 중심 좌표 (1.1.0 신규) |
| `roycore_portal_return_region` | `/roycore portal setreturn` 모서리 1·2 좌표 (1.1.0 신규) |

- 1.0.0의 `roycore_portals`(설치 블록 기록) 테이블은 더 이상 사용하지 않습니다(기존 DB에 남아 있어도 무해).
- DB 파일이 손상된 경우 `.corrupt-YYYYMMDD-HHmmss.bak`으로 백업하고 새 파일로 재시도합니다. 새 파일도 열 수 없으면 메모리 SQLite로 임시 전환하고 콘솔에 경고합니다.

---

## 9. RoyRPG · RoyVisual을 위한 public API

`com.roy.roycore.RoyCorePlugin`은 다음 public API를 제공합니다. (1.0.0 API 유지)

```java
RoyCorePlugin core = RoyCorePlugin.getInstance();

// 공용 SQLite (단일 연결, query/execute/transaction 사용; getConnection()은 닫지 말 것)
DatabaseManager db = core.getDatabaseManager();
long rows = db.query(conn -> { ... });
db.execute(conn -> { ... });
db.transaction(conn -> { ... return null; });

// 출석 코인 잔액 — RoyRPG 상점/보상에서 그대로 사용
AttendanceService attendance = core.getAttendanceService();
long balance = attendance.getBalance(player.getUniqueId());
boolean added = attendance.addCoins(player.getUniqueId(), player.getName(), 5L, "royrpg:mining");
boolean paid = attendance.trySpendCoins(player.getUniqueId(), 10L);

// 아이템 안전 지급(인벤토리 부족 시 대기 보관함으로)
attendance.grantItemSafely(player, itemStack, "royrpg:skill_book");

// 상점 커스텀 상품 액션·가드 등록
core.getAttendanceShop().registerHandler("royrpg:skill_book", (player, shopItem) -> true);
core.getAttendanceShop().registerGuard("royrpg:skill_book", (player, shopItem) -> true); // 코인 차감 전 검사

// 공용 NamespacedKey 헬퍼 (roycore 네임스페이스 캐시)
NamespacedKey key = core.getKeys().get("royrpg_skill_cooldown");
NamespacedKey scrollKey = core.getKeys().portalScroll();   // 1.1.0 신규
NamespacedKey townPortalKey = core.getKeys().townPortal(); // 1.1.0 신규
NamespacedKey ownKey = RoyCoreKeys.of(this, "skill_cooldown");

// 포탈 서비스
PortalService portals = core.getPortalService();
Location destination = portals.getDestination();
Location townSpot = portals.getTownSpot();
TownPortalService townPortals = portals.getTownPortalService();
int active = townPortals.activeCount();
```

`PortalItemFactory`도 public입니다: `isScroll(ItemStack)`, `isTownPortal(ItemStack)`, `createScroll(int)`, `createTownPortal()`, `hasTownPortal(Player)`, `countTownPortals(Player)`.
(`isPortalItem` / `createPortalItem` / `createPortalItems`는 1.0.0 호환을 위해 귀환 주문서 동작으로 남겨 둔 deprecated 별칭입니다.)

---

## 10. 테스트 체크리스트 — 관리자/서버 로드

- [ ] 서버 시작 로그에 `RoyCore 활성화 완료 — 귀환 주문서·마을 포탈 레시피, ...` 출력
- [ ] `plugins/RoyCore/config.yml` (`config-version: 2`) 생성, 1.0.0 설정이 있던 서버는 `config-v1.0.0.bak.yml` 자동 백업
- [ ] `roycore.db`에 `roycore_portal_town_spot`, `roycore_portal_return_region` 테이블 생성
- [ ] `/roycore info`에서 목적지·마을 중심·활성 마을 포탈 0개·복귀 영역·SQLite 표시
- [ ] `/roycore portal setdest` 저장 성공, `/roycore setspawn`은 같은 동작 + 사용 안내 문구 표시
- [ ] `/roycore portal settownspot` 저장 후 `/roycore info`의 마을 포탈 중심에 반영
- [ ] `/roycore portal setreturn pos1` → 다른 월드에서 `pos2` 시도 시 월드 불일치 안내
- [ ] `/roycore portal setreturn pos2` → `/roycore portal setreturn status`가 `복귀 영역 활성화됨` 표시
- [ ] `/roycore reload` 후 오류 없음 (활성 마을 포탈 닫힘, 복귀 영역·목적지 유지)
- [ ] 출석 상점에 `마을 포탈(15)`, `귀환 주문서(10)`, `황금 사과(5)` 노출

### 포탈 — 귀환 주문서
- [ ] 조합대에서 `PEP/EOE/PEP`(엔더 진주·자수정 조각·엔더의 눈)으로 귀환 주문서 제작
- [ ] 필드(목적지 반경 밖)에서 주문서 우클릭(공중·블록 모두) → ActionBar 3초 카운트다운, 블록 설치 없음
- [ ] 채널링 중 이동 → 취소 안내, 주문서 소모 없음
- [ ] 채널링 중 피격 → 취소 안내, 주문서 소모 없음
- [ ] 채널링 완료 → 목적지로 텔레포트 + 주문서 1장 감소 (크리에이티브는 감소 없음)
- [ ] 오버월드/네더/엔드에서 각각 사용 후 `/portal back`으로 월드별 원래 위치 복귀
- [ ] 피격·공격 직후 10초 동안 주문서 시작·`/portal back`·복귀 영역 차단

### 포탈 — 마을 포탈
- [ ] 조합대에서 `GDG/DOD/GDG`로 마을 포탈 제작
- [ ] 마을 포탈을 1개 가진 상태에서: 조합 불가 안내, 바닥에 떨어진 마을 포탈 줍기 차단, 상점 구매 차단, `/roycore give townportal <나>` 거부(`--force` 시 강제)
- [ ] 오프핸드/커서에 1개 들고 있어도 동일하게 차단되는지 확인
- [ ] 필드에서 마을 포탈 우클릭 → 현장(앞/발밑)과 마을 슬롯에 양쪽 포탈 연출(END_PORTAL 판 + 엔더의 눈 + “{이름}의 포탈” + 남은 시간) + 파티클, 블록 변화 없음
- [ ] 주인이 아니라도 다른 플레이어가 현장 포탈 안으로 걸어 들어가면 마을로, 마을 포탈에 들어가면 현장으로 이동
- [ ] 포탈 연출을 우클릭해도 양방향 이동
- [ ] 이동 직후 2초 안에 반대쪽 포탈에 들어가도 바로 되돌아가지 않음(2초 뒤 재이동 가능)
- [ ] 전투 중 포탈 진입/우클릭 시 차단 안내
- [ ] 같은 마을 중심에서 여러 명이 포탈을 열면 안쪽 8개 슬롯 → 바깥쪽 12개 슬롯에 겹치지 않게 배치(지면 높이 자동 보정)
- [ ] 포탈을 다시 열면 이전 포탈이 양쪽 모두 닫히고 새 포탈 1쌍만 남음
- [ ] 180초 경과 시 양쪽 포탈 자동 닫힘 + 주인에게 안내
- [ ] `/roycore portal list`에 주인·현장/마을 좌표·남은 시간 표시, `/roycore portal closeall`로 모두 닫힘
- [ ] 포탈이 보이는 상태에서 멀리 이동해 청크 언로드 → 다시 접근하면 연출이 한 쌍만 다시 나타남(중복 없음)
- [ ] 서버 재시작/플러그인 종료 후 포탈 엔티티가 남지 않음
- [ ] `consume-on-use: true`로 바꾼 뒤 열면 아이템 1개 소모 확인

### 로비 복귀 영역
- [ ] 영역 안에 들어가면 `PORTAL`/`END_ROD` 파티클이 은은하게 보임(가까이 있을 때만)
- [ ] 출발 위치가 없는 상태로 영역에 들어가면 안내가 3초에 한 번만 표시
- [ ] 귀환 주문서로 마을에 다녀온 뒤 영역에 들어가면 마지막 출발 위치로 자동 복귀
- [ ] 전투 중 영역에 들어가면 차단 안내(3초 쿨타임)

### 출석 완료 타이틀
- [ ] (날짜를 어제로 바꿔) 재접속 → 채팅 메시지 즉시 + 약 1초 뒤 화면 중앙 `출석 완료!` 타이틀, `+5 코인 지급 · 연속 N일째` 부제목
- [ ] 일반 출석 효과음 `ENTITY_EXPERIENCE_ORB_PICKUP`이 1초 시점에 들림
- [ ] 7일/30일 마일스톤: 부제목에 보너스 문구, `ENTITY_PLAYER_LEVELUP` 효과음
- [ ] 같은 날 재접속 시 타이틀·메시지·코인 중복 없음
- [ ] `attendance.login-title.enabled: false`면 타이틀/효과음 없음(채팅은 유지)

### 멀티 플러그인 API
- [ ] `RoyCore`를 `depend: [RoyCore]`로 참조하는 테스트 플러그인에서 `RoyCorePlugin.getInstance()` 접근 성공
- [ ] `addCoins` / `trySpendCoins` / `getBalance` 값 일치
- [ ] `registerHandler("royrpg:...")` 등록 후 상점 상품 구매 시 커스텀 처리 호출

---

## 11. 알려진 한계 · 참고

- **실제 게임 클라이언트 테스트는 제작 환경에서 수행하지 못했습니다.** 서버 부팅·플러그인 로드·명령어·SQLite·조합법 등록·Display/Interaction/TextDisplay 생성·제거·청크 재로드 정리·공개 API 연동은 Paper 26.3 build 278 서버에서 검증했지만, 플레이어 접속이 필요한 채널링·전투·걷기 판정·우클릭·GUI·타이틀 표시는 위 체크리스트로 확인해 주세요.
- 마을 포탈의 마지막 도착 자리 보정은 포탈 주변 8방향을 탐색합니다. 지형이 매우 좁거나 공중이면 포탈 발판 위치 그대로 도착할 수 있습니다.
- 복귀 영역 직육면체가 매우 큰 경우 파티클은 로드된 청크 안에서만 보입니다(성능 보호).
- 마을 포탈 끝이 복귀 영역과 겹치지 않도록 `settownspot` 위치를 잡아 주세요.
- Display 엔티티 연출 크기·높이·회전은 `portal.visuals.*`에서 조정할 수 있습니다. 클라이언트 시점에 따라 위치가 맞지 않으면 `block-height-offset`, `item-height-offset`, `text-height-offset`, `*-scale`을 조절하세요.
- Paper 26.3에서 Display 엔티티는 `isValid()`가 false로 보고되는 사례가 있어, 코드에서는 `isValid()` 대신 직접 참조 제거와 PDC 태그 기반 정리를 사용합니다.
- 리소스팩은 전혀 필요하지 않습니다.

---

## 12. 프로젝트 구조

```text
RoyMC/                                 ← 모노레포 루트 (문서: 루트 README.md)
├─ settings.gradle.kts (rootProject.name = "RoyMC", include("roy-core") + 주석 처리된 roy-rpg·roy-visual)
├─ build.gradle.kts (subprojects 공통: Java 25 툴체인·UTF-8·mavenCentral·PaperMC 저장소)
├─ gradle.properties, gradlew / gradlew.bat, gradle/wrapper/
├─ build.bat / build.sh
├─ README.md
├─ roy-core/                           ← 이 모듈
│  ├─ build.gradle.kts (group com.roy.roycore, version 1.1.0, archivesName RoyCore)
│  ├─ README.md (이 문서)
│  └─ src/main/
│     ├─ resources/
│     │  ├─ plugin.yml (version ${version} → 1.1.0)
│     │  └─ config.yml (config-version: 2)
│     └─ java/com/roy/roycore/
│        ├─ RoyCorePlugin.java
│        ├─ config/ConfigManager.java (구버전 config 자동 백업·교체)
│        ├─ database/DatabaseManager.java (신규 테이블 2종 추가)
│        ├─ util/RoyCoreKeys.java, Text.java, ItemUtil.java
│        ├─ portal/
│        │  ├─ PortalService.java (목적지·마을중심·복귀영역·주문서 채널링·/portal back)
│        │  ├─ TownPortalService.java (마을 포탈 쌍·슬롯·만료·트리거·파티클)
│        │  ├─ TownPortalVisual.java (BlockDisplay+ItemDisplay+TextDisplay+Interaction)
│        │  ├─ PortalItemFactory.java (귀환 주문서·마을 포탈·조합법·소지 한도)
│        │  ├─ PortalListener.java (우클릭·이동·전투·제작/줍기 제한·청크)
│        │  ├─ CombatTracker.java, ReturnPoint.java
│        ├─ attendance/
│        │  ├─ AttendanceService.java, AttendanceRecord.java, AttendanceResult.java
│        │  ├─ MilestoneReward.java, AttendanceShop.java, ShopItem.java, ShopPurchaseHandler.java
│        │  └─ AttendanceListener.java (출석 타이틀 + 효과음)
│        └─ command/
│           ├─ RoyCoreCommand.java, PortalCommand.java, AttendanceCommand.java
├─ roy-rpg/README.md (2차 예정 — 보조 직업·스킬·특수 인챈트 북)
└─ roy-visual/README.md (3차 예정 — 계절·코스튬)
```
