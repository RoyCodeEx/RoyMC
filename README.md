# RoyMC — Paper 26.3 멀티 모듈 모노레포

Paper **26.3** / **Java 25** / **Gradle Kotlin DSL** 기반 RoyMC 서버 플러그인 3단 로드맵을 하나의 저장소에서 관리하는 **Gradle 멀티 프로젝트 모노레포**입니다.

- 저장소: <https://github.com/RoyCodeEx/RoyMC> (구 `RoyMC-Core`, 2026-12-26 이름 변경)
- 루트 프로젝트 이름: `RoyMC`
- 현재 빌드 대상: `roy-core` (RoyCore 1.5.2) + `roy-rpg` (RoyRPG 0.10.2) + `roy-visual` (RoyVisual 0.1.0)
- 예정 모듈: `roy-visual` (3차) — 폴더와 문서만 준비되어 있고 `settings.gradle.kts`에서 주석 처리되어 있습니다.

---

## 1. 모듈 구성

| 단계 | 모듈 폴더 | 플러그인 (`plugin.yml` name) | 상태 | 담당 기능 | 의존 관계 |
|---|---|---|---|---|---|
| 1차 | `roy-core` | **RoyCore** | 구현 완료 · v1.5.2 | 공통 PDC·SQLite API, 1~30일 출석 달력·상점(**1.5.0: 7칸 슬롯 10~16 — `tower_ticket` 12·30코인 + `tower_revive_ticket` 14·20코인 추가 · `wave_horn` 13·50코인 · scroll 11 · golden_apple 15**), 포탈(귀환 주문서 FILLED_MAP 그림·마을 포탈·복귀 영역), 관리자 플레이어 초기화(`/roycore reset`), 마을 등록(`roycore_town`·독서대 게시판·`/roycore town register|unregister|info`·`TownBoardInteractEvent`), **1.5.0 무한의 탑 게시판(`roycore_tower`·`/roycore tower register|unregister|info`·`TowerBoardInteractEvent`·`getTowerService()`), 월드 매핑(`worlds.*`·Haven 블록 보호·분리 월드), `/portal back` 월드 제한, 경제 재조정·조합 불가** | 없음 |
| 2차 | `roy-rpg` | **RoyRPG** | 구현 완료 · v0.10.2 | 무기 스킬 8종(F 커맨드 체인 기본·HUD), 특수 인챈트 20종, 보조직업 5종(**농부** 포함), `/roy` 통합 GUI 허브(1.4.2부터 17번 읽기 전용 Wave 상태·뿔피리 안내), 우측 사이드바(항목별 토글 5개), XP 보스바, 레벨업 타이틀, 개인 일일 퀘스트 2개(사냥 고정 + 채집/농사/웨이브 랜덤 · 05:00 KST · 마을 게시판 독서대 수동 수령), 마을 반경 보호 연동, 분리 월드 기능 비활성, **파티 시스템(`/party`·최대 4명·팀킬 방지·1타 인정 처치 XP 공유·사냥 퀘스트 합산·사이드바 파티원 줄·`/roy → 🤝 파티` GUI), Frontier 전용 동적 몬스터 난이도, 정예 몬스터(ELITE/BOSS · 역할 5종 · 속성 4종 — Frontier 전용), 현상수배 퀘스트 ELITE_HUNT + 🧭 토벌 나침반(`royrpg_bounties`), 무기 숙련도 XP Frontier 전용(`weapon.frontier-only-xp: true`) · **0.8.0 Frontier Wave 이벤트(C-1): 도전장의 뿔피리(PDC `roymc:wave_summon_item` · 상점 50코인 · 정예 20%/보스 100% 드롭 · 퀘스트 WAVE_CLEAR 1개 지급) · 5웨이브 · 동시 생존 24마리 상한(큐 대기) · 마지막 웨이브 BOSS+정예 · 파티 자동 참여 · 이탈(20초 유예)/전멸/시간 초과/취소/서버 종료 정리 · 출석 코인(일일 캡 `royrpg_wave_coins` 10) + 무기 XP 보너스 60 + 보스 드롭 · RoyVisual 연동 커스텀 이벤트 4종(`com.roy.royrpg.api.event.RoyWave{Start,Step,Boss,End}Event`) · XP 보스바 억제/복귀 · **0.9.0 무한의 탑(C-2 v1.0): 5층 1세트 반복(NORMAL·MID_BOSS·REST 쉼터·BOSS) · 테마 4종 로테이션 · 16×16×8 자동 생성 아레나(`tower.rooms.<theme>.origin`, `auto-generate`) · 로비 탑 독서대 GUI(솔로/파티 · 1층/체크포인트) · 입장권(PDC `roymc:tower_ticket`)/부활 티켓(`roymc:tower_revive_ticket`) · 일일 2회(`royrpg_tower_daily`) · 체크포인트(`royrpg_tower_progress` — 파티는 가장 낮은 체크포인트) · KeepInventory→SPECTATOR 관전→쉼터 부활 · WIPE/LEAVE/ABORT/SHUTDOWN 복구 · 출석 코인(일일 캡 `royrpg_tower_coins` 15)·무기 XP 25~40(탑 XP 예외)·보스 부활 티켓 25%·최초 돌파 보너스(`royrpg_tower_first_clear`) · 커스텀 이벤트 4종(`RoyTower{Start,Floor,Revive,End}Event`) · `/royrpg tower setroom|generate|stop|leave|give|status` · `/royrpg reset <닉> tower`** · **0.9.1 농사 퀘스트·괭이 우클릭 수확: 맨손·아무 도구 수확도 일일 `농사` 퀘스트 집계 + 괭이 우클릭 1칸 수확 + Shift+우클릭 3×3(Lv.8)** · **0.9.2 무한의 탑 사망 리스폰 복귀 수정** · **0.10.0 화염 에고 무기 v1.0: 화염 에고 검(`flame_sword` · NETHERITE_SWORD · PDC `roymc:ego_id/ego_type/ego_level/ego_uid/owner_uuid` · item_model 3단계 `ego_sword_01`/`_t1`/`_t2`) · 검 숙련도 Lv.20 착용 · 일반 공격 화염(발화 80틱 + 추가 +2) · **타격 사거리 +2.0블록(`ENTITY_INTERACTION_RANGE` MAINHAND ADD_NUMBER)** · F 체인 좌=화염의 길(전방 5블록·3초·불 블록 0) / 우=화염 휠윈드(2.5초 3바퀴·반경 3.5·Shift 취소) · 강화 0→5강(90/75/55/35/20% · 누적 +16 · 쿨감 -25% · 실패 현상유지) · 재료/파편/각성석 3종(`roymc:ego_item_type`) · 귀속(owner_uuid · `RoyEgoBindEvent` 1회) · 타인 공격/스킬/강화/상자 꺼내기·호퍼·줍기 차단 · 사망 미유실(PlayerDeathEvent HIGH → `royrpg_ego_pending` → 리스폰/재접속 복구 · GravesX 호환) · ego_uid 중복 제거 · Haven 대장장이 NPC(`/royrpg ego setnpc`) + 강화 모루(`/royrpg ego setanvil`) · 탑 5층 보스 파편 / 10층 재료5+각성석1 / 20층 에고검1(기존 특수북·뿔피리 유지) · 커스텀 이벤트 4종(`RoyEgo{Bind,Enhance,Skill,EquipDenied}Event`) · `/royrpg ego give|status` · DB `royrpg_ego_objects`·`royrpg_ego_pending` · config-version 11** | `compileOnly(project(":roy-core"))` + `depend: [RoyCore]` |
| 3차 | `roy-visual` | **RoyVisual** | 예정 (README만 있음) | 계절, 코스튬 (리소스팩·패킷 의존) | `compileOnly(project(":roy-core"))` + `depend: [RoyCore]` |

### 저장소 구조

```text
RoyMC/
├─ settings.gradle.kts        # rootProject.name = "RoyMC", include("roy-core", "roy-rpg")  (+ 주석 처리된 roy-visual)
├─ build.gradle.kts           # subprojects 공통: Java 25 툴체인, UTF-8 인코딩, mavenCentral·PaperMC 저장소
├─ gradle.properties          # org.gradle.jvmargs, parallel
├─ gradlew / gradlew.bat, gradle/wrapper/   # Gradle 9.8.1 Wrapper
├─ build.sh / build.bat       # 루트에서 한 번에 빌드
├─ .gitignore                 # build/, .gradle/, *.jar(wrapper 제외) 등
├─ README.md                  # 이 문서
├─ roy-core/                  # 1차 코어 모듈 (RoyCore 1.5.2)
│  ├─ build.gradle.kts        # group com.roy.roycore, version 1.5.2, archivesName RoyCore, Paper API 26.3 의존성
│  ├─ README.md               # RoyCore 상세 문서 (기능·명령어·config·public API·체크리스트)
│  └─ src/main/
│     ├─ java/com/roy/roycore/...
│     └─ resources/{plugin.yml, config.yml}
├─ roy-rpg/                   # 2차 모듈 (RoyRPG 0.10.2)
│  ├─ build.gradle.kts        # group com.roy.royrpg, version 0.10.2, archivesName RoyRPG
│  ├─ README.md               # RoyRPG 구현 범위·명령어·config·테스트 체크리스트
│  └─ src/main/
│     ├─ java/com/roy/royrpg/...
│     └─ resources/{plugin.yml, config.yml}
└─ roy-visual/
   └─ README.md               # 3차 RoyVisual 계획 범위와 활성화 방법
```

모듈별 상세 문서: [`roy-core/README.md`](roy-core/README.md) · [`roy-rpg/README.md`](roy-rpg/README.md) · [`roy-visual/README.md`](roy-visual/README.md)

---

## 2. 요구 사항

- **JDK 25** (Temurin/Adoptium 25 권장)
- Gradle Wrapper **9.8.1**이 저장소 루트에 포함되어 있습니다(`gradlew`, `gradlew.bat`, `gradle/wrapper/`).
- 인터넷 연결: 첫 빌드 때 Paper API `26.3.build.+`(현재 `26.3.build.278-stable`)와 의존성을 내려받습니다.
- 공통 저장소(`mavenCentral()`, PaperMC `https://repo.papermc.io/repository/maven-public/`)·Java 25 툴체인·UTF-8 인코딩은 루트 `build.gradle.kts`의 `subprojects` 블록이 모든 모듈에 적용합니다. 새 모듈의 `build.gradle.kts`에는 저장소/툴체인을 다시 적을 필요가 없습니다.

---

## 3. 빌드

모든 명령은 **저장소 루트**에서 실행합니다.

### Windows에서 한 번에 빌드
탐색기에서 루트의 **`build.bat` 더블클릭** → Java 25 확인 → `gradlew.bat clean build --no-daemon` → 활성화된 모든 모듈의 jar 출력.

### 명령줄에서 빌드
```bat
:: Windows
set JAVA_HOME=C:\Program Files\Eclipse Adoptium\jdk-25.0.5.1-hotspot
gradlew.bat clean build             :: include된 모든 모듈
gradlew.bat :roy-core:build         :: roy-core 모듈만
```
```bash
# Linux / macOS
export JAVA_HOME=/path/to/jdk-25
./gradlew clean build               # include된 모든 모듈
./gradlew :roy-core:build           # roy-core 모듈만
./gradlew clean build --no-daemon --offline   # 오프라인(캐시 사용) 빌드
```

### 빌드 결과물
- `roy-core/build/libs/RoyCore-1.5.2.jar`, `roy-rpg/build/libs/RoyRPG-0.10.2.jar`, `roy-visual/build/libs/RoyVisual-0.1.0.jar` — Paper 26.3 서버의 `plugins/`에 함께 넣습니다.
- jar 파일은 저장소에 커밋하지 않습니다(`.gitignore`의 `*.jar` — `gradle/wrapper/gradle-wrapper.jar`만 예외).
- 모듈 jar는 서로 합쳐지지 않습니다. 서버에는 `RoyCore-1.5.2.jar`와 (활성화한) `RoyRPG`·`RoyVisual` jar를 **각각** `plugins/`에 넣습니다.

---

## 4. 모듈 구성 (`roy-rpg` 활성화됨 · `roy-visual` 예정)

`roy-rpg`는 0.6.0으로 구현되어 `settings.gradle.kts`에 `include("roy-rpg")`가 활성화되어 있습니다. `roy-visual`은 빈 플러그인 jar가 생기지 않도록 아직 주석 처리되어 있으며, 구현을 시작할 때 아래 순서로 켭니다. (아래 예시는 새 모듈을 추가할 때의 참고입니다.)

### 1) `settings.gradle.kts`에서 include 주석 해제

```kotlin
include("roy-rpg")    // RoyRPG    — 보조 직업, 스킬, 특수 인챈트 북
include("roy-visual") // RoyVisual — 계절, 코스튬 (리소스팩·패킷 의존)
```

### 2) 모듈 `build.gradle.kts` 작성 (`roy-rpg/build.gradle.kts` 예시)

```kotlin
plugins {
    java
}

group = "com.roy.royrpg"
version = "0.1.0"

dependencies {
    compileOnly(project(":roy-core"))                         // RoyCore 공개 API 참조 (jar에 포함하지 않음)
    compileOnly("io.papermc.paper:paper-api:26.3.build.+")
}

base {
    archivesName.set("RoyRPG")
}
```

- 저장소·Java 25 툴체인·UTF-8 인코딩은 루트 `build.gradle.kts`에서 자동 적용됩니다.
- `compileOnly(project(":roy-core"))` — 서버에는 별도 플러그인 jar로 올라가므로 코어 클래스를 자기 jar에 번들하지 않습니다. Paper API 의존성도 `compileOnly`로 선언합니다(`roy-core`와 동일한 방식).
- `plugin.yml`의 `${version}` 치환이 필요하면 `roy-core/build.gradle.kts`의 `tasks.processResources` 블록을 그대로 복사해 모듈에 넣습니다.
- 비슷하게 `roy-visual`은 `group = "com.roy.royvisual"`, `archivesName.set("RoyVisual")`로 둡니다.

### 3) `src/main/resources/plugin.yml` 작성

```yaml
name: RoyRPG
version: '0.1.0'
main: com.roy.royrpg.RoyRPGPlugin
depend: [RoyCore]
api-version: '26.3'
```

로드 순서는 `depend: [RoyCore]`로 보장됩니다. 코어의 공개 API는 `RoyCorePlugin.getInstance()`에서 시작합니다 — [`roy-core/README.md`](roy-core/README.md) 9장 참고 (`DatabaseManager`, `AttendanceService`, `AttendanceShop.registerHandler/registerGuard`, `RoyCoreKeys`, `PortalService`, `PortalItemFactory` 등).

### 4) 빌드·배포

```bash
./gradlew :roy-rpg:build
```

→ `roy-rpg/build/libs/RoyRPG-0.10.2.jar` 가 생성됩니다. 서버 `plugins/`에 `RoyCore-1.5.2.jar`와 함께 넣고 서버를 재시작하세요.

---

## 5. 변경 이력

- **2026-12-29 (RoyCore 1.5.2 + RoyRPG 0.10.2 — NPC 디바운스/진단 로그 · OP 숙련도 레벨 무시 · 무기 계열 개별 숙련도 GUI + 리소스팩 v1.0.1 보조손 display)** — ① **RoyCore 1.5.2**: 상점 NPC 500ms 재오픈 디바운스(`REOPEN_DEBOUNCE_MS=500`, UUID별 `lastOpenMs`+종료/만료 정리) · `[NPC-DEBUG] shop event=... hand=... sneak=... held=... entity=... loc=... skipped=<cooldown|offhand|ok>` 1줄 콘솔 로그(`debug.npc-interact-log` 기본 true, config-version 11 유지) ② **RoyRPG 0.10.2**: OP(`player.isOp()`)는 숙련도 레벨이 낮아도 기본 무기 스킬 8종·화염 에고 검(Lv.20 `LEVEL_LOW`)을 사용 가능(일반 유저 제한·`NOT_OWNER` 그대로) · 대장장이 NPC 500ms 디바운스 + `[NPC-DEBUG] ego` 로그(기본 true) · `/roy → 관리자 → 플레이어 관리 → 0번 무기 계열 개별 조정`(10/12/14/16: 좌클릭 +1 · Shift +5 · 우클릭 Lv.20, 기존 일괄 버튼 유지) ③ **리소스팩 `resourcepack-v1.0.1`**: `ego_sword_01`·`_t1`·`_t2` 모델에 `firstperson_lefthand`/`thirdperson_lefthand` display 추가(보조손 미러). 자동 검증: Paper 26.3 build 278 **117/117 PASS**, 예외 0건, 컴파일 경고 0건. **zip 미생성 · roy-visual 무변경**. 자세한 내용은 [`roy-core/README.md`](roy-core/README.md) · [`roy-rpg/README.md`](roy-rpg/README.md).
- **2026-12-29 (RoyCore 1.5.1 + RoyRPG 0.10.1 — 출석 상점 고정 NPC + 대장장이 탑 입장권·OP 무료 테스트)** — ① **RoyCore 1.5.1**: 출석 상점 고정 NPC(`/roycore shop setnpc|removenpc|info` · `roycore_shop_npc` · 무적·무음·AI OFF 고정 Villager · 우클릭 주손 → `AttendanceShop` GUI · `config-version 11`) + 출석 상점 OP 무료 구매(`player.isOp()`이면 7종 모두 코인 차감 없이 무료 · GUI lore `OP 테스트: 무료 (코인 차감 없음)` · 일반 유저 가격·잔액·한도 그대로) ② **RoyRPG 0.10.1**: 대장장이 GUI 27 → 36칸 · 22 🎫 무한의 탑 입장권(일반 30코인 = RoyCore `attendance.shop.items.tower_ticket.cost` · OP 무료 · `AttendanceService` 재사용) · 하단 28·30·32·34 OP 전용 무료 테스트 4칸(에고 재료·각성석 파편·각성석 클릭 1개·Shift 5개 · 화염 에고 검 1자루 · non-OP 숨김 + 서버 재검증) · `config-version 12`. 자동 검증: 신규 **60/60 PASS**, 1.5.0/0.10.0 승계 **8/8 PASS**, 예외 0건, 컴파일 경고 0건. **zip 미생성 · roy-visual 무변경**. 자세한 내용은 [`roy-core/README.md`](roy-core/README.md) · [`roy-rpg/README.md`](roy-rpg/README.md).
- **2026-12-29 (RoyRPG 0.10.0 — 화염 에고 무기 v1.0 + Haven 대장장이 NPC + 강화 모루 + GravesX 호환 + 탑 보상 확장, RoyCore·RoyVisual 변경 없음)** — ① **화염 에고 검(`flame_sword`)**: `NETHERITE_SWORD` · PDC `roymc:ego_id/ego_type(sword)/ego_level(0~5)/ego_uid/owner_uuid` · `item_model` 3단계(0~2강 `ego_sword_01` · 3~4강 `_t1` · 5강 `_t2`) · 검 숙련도 **Lv.20** 착용(미달/타인 차단 + `RoyEgoEquipDeniedEvent` 쿨타임 과발행 방지) · 일반 공격 화염(발화 80틱 + 추가 피해 2 + 강화 누적 보너스) · **타격 사거리 +2.0블록**(`Attribute.ENTITY_INTERACTION_RANGE` · `EquipmentSlotGroup.MAINHAND` · `ADD_NUMBER` · config `ego.weapons.flame_sword.reach-bonus` 0.0이면 미적용 · Lore `사거리: +2블록` 표시) ② **스킬 2종**: F 체인 대기 중 좌클릭 **화염의 길**(`flame_path` · 전방 5블록 · 3초 · 10틱마다 1.5 피해 · 불 블록 설치 0) · 우클릭 **화염 휠윈드**(`flame_whirlwind` · 2.5초 자동 3바퀴 · 반경 3.5 · 10틱마다 2.0 피해 · **Shift 즉시 취소**) · `F→F` 기존 보류 유지(에고 검은 화염 스킬 이름 표시) · `RoyEgoSkillEvent` 발동당 1회 ③ **강화 0→5강**: 90/75/55/35/20% · 공격력 +1/+2/+3/+4/+6(누적 +16) · 쿨감 단계당 -5%(5강 -25% · 10초→7.5초 / 15초→11.25초) · 실패 시 현상유지 · 각성석 1개 소모 · `RoyEgoEnhanceEvent` 시도당 1회 ④ **아이템 3종**: 재료(`BLAZE_ROD` · `roymc:ego_material_01`) · 파편(`AMETHYST_SHARD` · `ego_fragment_01`) · 각성석(`NETHER_STAR` · `ego_awakening_stone_01`) — `roymc:ego_item_type` ⑤ **귀속·거래 보호**: 미귀속은 자유 · 첫 사용/공격/스킬/강화 시도에서 귀속(`RoyEgoBindEvent` 1회) · 타인은 공격/스킬/강화 차단 · 상자 꺼내기(클릭·쉬프트·숫자키·더블클릭·드래그)·호퍼 이동·드롭 줍기 차단 ⑥ **사망 미유실**: `PlayerDeathEvent` **HIGH**에서 드롭 목록의 에고 검을 먼저 분리(무덤 플러그인 MONITOR보다 앞섬) → 메모리+DB `royrpg_ego_pending` → 리스폰 다음 틱/재접속 복구 · 동일 `ego_uid` 중복 1개만 남김+경고 로그(주기 검사) ⑦ **Haven 대장장이 NPC + 강화 모루**: Citizens 없이 자체 관리 — `/royrpg ego setnpc|removenpc`(무적·무음·AI OFF Villager · 우클릭 제작 GUI: 재료 5→검 · 파편 5→각성석) · `/royrpg ego setanvil|removeanvil`(OP가 보는 `ANVIL` 블록 · 우클릭 시 바닐라 모루 대신 강화 전용 GUI(11 검 · 13 각성석 · 15 강화하기 · 4 미리보기) · 닫으면 반환) · `/royrpg ego give <닉> <sword|material|fragment|stone> [수량] [강화단계]` · `/royrpg ego status` ⑧ **무한의 탑 보상**: 5층 단위 보스 처치 시 각성석 파편 100% 1~2개 · 10층 최초 돌파 재료 5+각성석 1(기존 뿔피리 유지) · 20층 최초 돌파 에고 검 1자루(기존 뿔피리 유지 · 5/15층 특수 북 유지) ⑨ **커스텀 이벤트 4종**(`com.roy.royrpg.api.event.RoyEgo{Bind,Enhance,Skill,EquipDenied}Event` — 012-1 계약) ⑩ DB 2테이블 추가(`royrpg_ego_objects` · `royrpg_ego_pending`, 총 17) · config-version 10 → 11(`config-v0.9.0.bak.yml` 백업) · 자동 검증: 신규 **114/114 PASS**, v10 승계 **6/6 PASS**, 예외 0건, 컴파일 경고 0건. **zip 미생성 · roy-visual 무변경**. 자세한 내용은 [`roy-rpg/README.md`](roy-rpg/README.md).
- **2026-12-28 (RoyRPG 0.9.2 — 무한의 탑 사망 리스폰 복귀 긴급 버그픽스, RoyCore·RoyVisual 변경 없음)** — ① **증상**: 탑 솔로(또는 파티 전원) 사망 → 사망 화면 [리스폰] 클릭 시 로비로 안 가고 탑에 갇힘 ② **원인**: `handleParticipantDeath` → `finish(WIPE)` 시점에 `player.isDead()`가 아직 `false`면 `pendingReturns`에 로비가 저장되지 않고, 사망 중 `restoreToLobby`의 텔레포트·게임모드 변경도 리스폰 때 덮어쓰임 → `PlayerRespawnEvent`의 `respawnLocationFor`가 `null` ③ **수정**: `TowerSession.awaitingRespawn`(사망 화면 대기) 추가 — `finish()`는 `player.isDead()` 또는 `awaitingRespawn`이면 **무조건 `pendingReturns.put(id, lobby)`** 후 즉시 복원을 건너뛰고 `PlayerRespawnEvent` → `onParticipantRespawn`에서 로비 복귀+`SURVIVAL`+`resetPlayerBody` 실행. 관전 중이던 파티원·`LEAVE`/`ABORT`/`SHUTDOWN`의 살아 있는 참가자는 기존처럼 즉시 로비 복귀 ④ **방어**: `safeLobbyLocation` — `returnLocations`가 null이거나 탑 방 내부면 `defaultLobbyLocation()` 폴백(그마저 탑 방 내부면 탑 월드 스폰/일반 월드 스폰) ⑤ **누수 정리**: `onPlayerQuit`의 살아 있는 퇴장 시 `pendingReturns` 제거 + `TowerListener.onJoin`의 살아 있는 재접속 시 `clearStalePendingReturn` ⑥ `config-version: 10` 유지(키·DB 변경 없음) · `roy-rpg/build.gradle.kts` 0.9.2 · `/royrpg info` 0.9.2 줄. 자동 검증: Paper 26.3 build 278 **54/54 ALL PASS**, 예외 0건, 컴파일 경고 0건. **zip 미생성 · roy-visual 무변경**. 자세한 내용은 [`roy-rpg/README.md`](roy-rpg/README.md).
- **2026-12-28 (RoyRPG 0.9.1 — 농사 퀘스트 · 괭이 우클릭 수확 패치, RoyCore·RoyVisual 변경 없음)** — ① **도구 무관 농사 퀘스트**: `FarmerAbility.onBreak`에서 `CROPS` + `isMatureCrop` + `placedMature`(설치 완성 작물 30분 TTL 제외) 검사 후 **맨손·검·곡괭이 등 어떤 도구로 수확해도** 일일 `FARMING` 퀘스트 진행도 +1 (`QuestService.onFarming` 내부 `WorldGuard.isDisabled` 월드 가드 유지). 보조직업 `FARMER` XP·Lv.3 수확량 보너스·Lv.5 자동 재파종·Lv.8 3×3·Lv.10 희귀 보너스는 기존처럼 **괭이 전용** ② **괭이 우클릭 수확**: `PlayerInteractEvent`(`RIGHT_CLICK_BLOCK` · 주손만) 핸들러 추가 — 다 자란 작물에 괭이 **우클릭 = 1칸 수확**(Lv.5 재파종 · Lv.3/Lv.10 보너스 · XP 6 · 퀘스트 +1 · 내구도 1 · 내구도 1 보호), **Shift+우클릭 = Lv.8 3×3 범위 수확**(이하 기존 `areaHarvest` 그대로) · 미성숙 작물·빈 땅·맨손·보호 구역은 이벤트를 취소하지 않음 · 달콤한 열매는 `setCancelled(true)` + `useInteractedBlock/useItemInHand DENY`로 바닐라 중복 드롭 차단 ③ 기존 Shift+괭이 좌클릭 3×3 유지 · `config-version: 10` 유지(키·DB 변경 없음) · `roy-rpg/build.gradle.kts` 0.9.1 · `/royrpg info` 0.9.1 줄. 자동 검증: Paper 26.3 build 278 **50/50 ALL PASS**, 예외 0건, 컴파일 경고 0건. **zip 미생성 · roy-visual 무변경**. 자세한 내용은 [`roy-rpg/README.md`](roy-rpg/README.md).
- **2026-12-27 (RoyCore 1.5.0 + RoyRPG 0.9.0 — C-2: 무한의 탑 v1.0)** — ① **RoyCore 1.5.0**: 출석 상점 7칸(슬롯 10~16 연속 · 13 기준 대칭) — `town_portal` 10(300) · `scroll` 11(10) · **`tower_ticket` 12(30 · `royrpg:tower_ticket` · PAPER)** · `wave_horn` 13(50) · **`tower_revive_ticket` 14(20 · `royrpg:tower_revive_ticket` · TOTEM_OF_UNDYING)** · `golden_apple` 15(5) · `skill_book_example` 16(100) + **탑 게시판 독서대**(`roycore_tower` · `/roycore tower register|unregister|info` · `TowerBoardInteractEvent` · OP 전용 · 마을 게시판과 분리) · `config-version: 10`(v9는 `config-v1.4.2.bak.yml` 백업). ② **RoyRPG 0.9.0**: **무한의 탑(C-2 v1.0)** — 5층 1세트 반복(1·2 NORMAL · 3 MID_BOSS · 4 REST 모닥불 쉼터 · 5 BOSS) · 전투 테마 4종(stone→nether→ice→end) 로테이션 · `tower.rooms.<theme>.origin` 기준 **16×16×8 아레나 자동 생성**(`auto-generate` → 생성 후 false로 OP 꾸미기 보호) · `/royrpg tower setroom <theme>`·`generate` · 로비 탑 독서대 GUI(솔로/파티 · 1층/체크포인트 · 내 최고 층수/남은 일일 횟수) · 동시 1세션 예약제 · **일일 도전 2회**(`royrpg_tower_daily`) · 입장권 1장(파티는 전원 각 1장 + 도전 횟수 각 1회) · 티켓/횟수 부족 파티원 **닉네임+사유 차단**(미소모) · 오프라인 파티원은 **파티 유지 + 파티 입장만 차단 + 오프라인 안내 + [솔로 입장] 버튼** · 4층 등 쉼터 도착 시 **체크포인트 자동 저장**(`royrpg_tower_progress` — 솔로/파티 분리 · 파티는 가장 낮은 체크포인트 기준 재도전) · 층수 스케일링(HP/ATK/몹 수 · 파티 체력 배율 · **동시 24마리 상한**) · 탑 내부 사망 `KeepInventory`+`KeepLevel` → 파티원 생존 시 `SPECTATOR` 관전 → 쉼터 독서대 GUI에서 **부활 티켓 1장** 부활(SURVIVAL·체력/허기 회복) → `RoyTowerReviveEvent` · `WIPE`/`LEAVE`/`ABORT`/`SHUTDOWN` 모두 **SURVIVAL 복구 + 로비 귀환 + 정리** · 보상 출석 코인 1~2(일일 캡 15 `royrpg_tower_coins`) + 무기 숙련도 XP 25~40(**탑 내부 Haven XP 예외**) · 5층 보스 부활 티켓 25% 드롭 · 최초 돌파 보너스(5·15층 특수 북 / 10·20층 뿔피리 · `royrpg_tower_first_clear` · 설정화) · PDC 분리(`roymc:tower_ticket`/`roymc:tower_revive_ticket`/`roymc:tower_mob`) · **커스텀 이벤트 4종**(`com.roy.royrpg.api.event.RoyTower{Start,Floor,Revive,End}Event` — 011 계약: Start 1회 · Floor 층 시작 1회 · Revive 부활 1회 · End 종료 1회) · `/royrpg tower status|stop|leave|give` · `/royrpg reset <닉> tower`(all 포함) · `config-version: 10`(v9는 `config-v0.8.0.bak.yml` 백업) · DB 4테이블 추가(총 15). 자동 검증: 신규 **142/142**, 0.8.0 config·DB 승계 **14/14**, Paper 26.3 build 278 예외 0건, 컴파일 경고 0건. **zip 미생성 · roy-visual 무변경**.
- **2026-12-27 (RoyCore 1.4.2 + RoyRPG 0.8.0 — C-1: Frontier Wave 이벤트)** — ① **RoyCore 1.4.2**(최소 변경): 출석 상점 `attendance.shop.items.wave_horn` 추가(`enabled: true` · **`slot: 13`** · **`cost: 50`** · `action: "royrpg:wave_horn"` · GOAT_HORN) — 기존 4개(10/12/14/16) 유지 + 가운데 13 = **5개 대칭 10/12/13/14/16**. RoyCore에는 Wave 로직 없음(상점 액션 브리지만), `config-version: 9`(1.4.1 v8은 `config-v1.4.1.bak.yml` 백업 후 교체). ② **RoyRPG 0.8.0**: **도전장의 뿔피리**(PDC `roymc:wave_summon_item`) — Frontier + 마을 보호 반경 밖에서 우클릭 시 1개 소모 후 시작(그 외/Homestead/Haven/분리 월드/보호 구역/이미 진행 중/동시 상한 초과는 **소모 없이 안내**). 획득 3경로: 상점 50코인(`royrpg:wave_horn` 핸들러) · 정예 20%/보스 100% 드롭 · 일일 퀘스트 `WAVE_CLEAR` 1개 자동 지급(DB `royrpg_daily_quests.horn_granted` 플래그로 중복 방지, 인벤 가득 시 발밑 드롭). 진행: 총 5웨이브 · **동시 생존 24마리 상한**(초과분 큐 대기 후 처치 시 추가 스폰) · 12~24블록 안전 지면 스폰(용암·물·벽·공중·보호 구역 회피, 실패 시 시작자 폴백) · 모든 몹 `setTarget(최근접 참가자)` · 1~4 일반+정예 / 5 BOSS 1 + 정예 2 + 일반 4(`SpecialMobFactory` 재사용) · 같은 월드·48블록 내 파티원 자동 참여. 안전 정리: 전원 이탈(64블록 밖 20초 유예) / 전멸 / 시간 초과(300초) / 관리자 중지 / 서버 종료 → 잔여 몹 100% 제거 + 보스바 정리 + `RoyWaveEndEvent`. 보상: 출석 코인 5~8(하루 캡 10, `royrpg_wave_coins`) + 무기 숙련도 XP 보너스 60 + 보스 드롭. **커스텀 이벤트 4종** `com.roy.royrpg.api.event.RoyWave{Start,Step,Boss,End}Event`(End `Result`: CLEARED/FAILED_DEAD/FAILED_TIMEOUT/FAILED_LEFT/CANCELLED) — RoyVisual 연동, 미설치여도 기본 보스바+채팅으로 동작. 웨이브 중 XP 3초 보스바 억제 → 종료 시 자동 복귀. 관리자 `/royrpg wave give <닉> [수량]|start [닉]|stop`(`royrpg.admin`). `/roy` 17번은 읽기 전용 Wave 상태·보유 뿔피리 안내(소환 버튼 없음). `config-version: 9`(0.7.1 v8은 `config-v0.7.1.bak.yml` 백업). 자동 검증: 신규 **165/165**, 0.7.1 config·DB 승계 **17/17**, Paper 26.3 build 278 예외 0건, 컴파일 경고 0건.
- **2026-12-27 (RoyRPG 0.7.1 — 무기 숙련도 XP Frontier 전용, RoyCore·RoyVisual 변경 없음)** — ① **무기 숙련도 XP 월드 제한**: `weapon.frontier-only-xp: true`(기본) — `Frontier` 월드에서만 무기 숙련도 XP(타격 `addCombatXp` · 처치 `addKillXp` · 파티 공유 XP 모두 `WeaponProficiencyService.addXp` 한 곳에서 차단)를 획득하고 `Homestead` · `Haven` · 분리 월드(`Arcade` · `Atelier`) 및 그 외 월드는 0. `false`로 바꾸면 기존(0.7.0) 동작 복귀(분리 월드는 기존 `WorldGuard` 가드 유지) ② `config-version: 8` 유지 — 기존 0.7.0 `config.yml`에 키가 없어도 기본값 `true`로 안전 로드(백업·교체 없음) ③ `RpgConfig.weaponFrontierOnlyXp()` · `/royrpg info` 0.7.1 줄 · 시작 로그 `무기XP=Frontier전용` · 자동 검증: 신규 서버 **70/70** · 0.7.0 config 승계 **14/14** ALL PASS, Paper 26.3 build 278 예외 0건, 컴파일 경고 0건. 자세한 내용은 [`roy-rpg/README.md`](roy-rpg/README.md).
- **2026-12-27 (RoyRPG 0.7.0 — 묶음 B: 정예 몬스터 + 현상수배 + 🧭 토벌 나침반, RoyCore 변경 없음)** — ① **정예 몬스터 생성기** `SpecialMobFactory`·`SpecialMobListener`(`special.*`): **Frontier 월드 전용**(`RoyCore.isFrontierWorld` — Homestead·Haven·분리 월드는 100% 바닐라) · 등급 **ELITE**(`Attribute.SCALE 1.15` · HP 1.5x · ATK 1.25x) · **BOSS**(1.40 · 3.0x · 1.5x, 4·5단계 웨이브·탑용 공개 API `createBoss`) · PDC `roymc:special_tier`/`special_role`/`special_element`/`bounty_owner`/`special_summon`/`special_role_used` · 역할 5종 **CHARGER**(이속 +25% · 공격 넉백 +0.6 · 적중 추가 넉백 1.1) · **SNIPER**(원거리 몹 우선 · 투사체 1.25x) · **BOMBER**(HP 25% 이하 1회 · **블록 파괴 없는 폭발** `createExplosion(power, false, false)`) · **SUMMONER**(HP 50% 이하 1회 · 미니 몹 2마리 · 주변 `special_summon` 6마리 상한으로 무한 분열 방지) · **ARMORED**(ARMOR +6 · 피해 20% 감소 · 특수 인챈트 **파쇄** 도끼가 무시) · 속성 4종 **FIRE**(2초 연소) · **FROST**(2초 둔화) · **POISON**(3초 독) · **IRON**(넉백 저항 0.4 · ARMOR +4) · 장비 일부(가죽/금/철 2부위 · 드롭 0) · 경량 오라 파티클(20틱 · 32m 내 플레이어가 있을 때만 2개) · 이름표 `[정예] 화염 돌격병 좀비` · 기존 동적 난이도와 **곱 합산**(총 HP 3.0x 상한 · PDC `roymc:mob_scale` 중복 방지 · 이름표 유지) · 처치 보상 **XP 2.0x** · 출석 코인 **+1~2**(`special.max-daily-coins: 6` 별도 캡 · `royrpg_special_coins`) · 철/금/청금석 보너스 드롭 ② **B안 Frontier 야생 자연 스폰**: `CreatureSpawnEvent`(NATURAL) 적대 몹 `special.wild-spawn-chance: 0.04`(4%) 확률 ELITE 승격 · 반경 `special.wild-cap-radius: 64.0` 안 `special.wild-cap-count: 2`마리 상한 · `/roy → 관리자 → 핵심 설정 토글` **17번 `정예 몹 스폰(Frontier)`** ON/OFF(`special.wild-enabled`, 주석 보존 저장) ③ **A안 현상수배 `ELITE_HUNT` + `🧭 토벌 나침반`** `BountyService`(`bounty.*`): `quests.daily.elite-bounty-chance: 0.40` — 슬롯 2에 `ELITE_HUNT`(목표 1 · 보상 5~7코인) · 전용 소환 정예와 야생 정예 **둘 다** 처치 시 +1(파티 `share-hunt-quest` 동일) · `/roy → 📜 일일 퀘스트` 또는 마을 게시판에서 미달성 퀘스트 클릭 → Frontier에서 120~250블록 안전 지형(물·용암·베드록·비고체·보호 구역 회피 · 청크 안전 로드)에 전용 정예 1마리 + `🧭 토벌 나침반`(COMPASS · PDC `roymc:bounty_compass` · `CompassMeta.setLodestone`+`setLodestoneTracked(false)`) · 다른 월드면 Frontier 안내 · 나침반 소지 시 15틱 액션바 `🧭 [정예] 화염 좀비 · 북동쪽 142m`(8방위 한글 + m · 다른 월드는 `· Frontier`) · 30m 진입 시 발광 + 근처 알림 1회 · 처치/완료 시 자동 회수 + 타깃 정리 · 대상이 사라지면 나침반 우클릭으로 재추적(60초 쿨타임) · `royrpg_bounties` DB 영속(재시작·재접속·사망 대비) · `resetAll` 시 정리 ④ **추가 확정 UX**: 스킬 모드 최초 접속 **OFF**(`skills.f-chain.default-enabled: false`) + 전환할 때마다 `royrpg_player_settings.skill_mode`(기본 0) 저장 → 접속·재시작 시 **마지막 저장값** 유지(기존 DB 행은 컬럼만 추가·무손실) · `f_chain` 매핑 변경: `F → 좌클릭` = **1번 스킬**, `F → 우클릭` = **2번 스킬**(상호작용 블록은 보호 우선·대기 유지), `F → F` = **보류**(미발동, 대기 해제 + 짧은 안내 `skill-chain-deferred`, 구 `skill-chain-empty-slot` 삭제), HUD `format-on`/`format-armed`·`skill-chain-on/off/armed-hint` 문구 갱신 · `/roy → 🤝 파티` **21번 `[➕ 유저 초대]`(LIME_DYE)** — 빈자리 있을 때만 노출, 클릭 시 27칸 `🤝 파티 초대` 목록 GUI(본인·파티 중·오프라인 제외 온라인 유저 이름순 머리, 클릭 → `partyService.invite` + 결과 메시지 + 목록 갱신, 22번 `[← 뒤로]` → 파티 메뉴) ⑤ `config-version: 8`(v7 → `config-v0.6.0.bak.yml` 자동 백업) · README 갱신 · 자동 검증: 신규 서버 **247/247** · 재시작 유지 **9/9** · 마이그레이션(0.6.0 DB·config) **13/13** ALL PASS, Paper 26.3 build 278 예외 0건, 컴파일 경고 0건. 자세한 내용은 [`roy-rpg/README.md`](roy-rpg/README.md).
- **2026-12-27 (RoyRPG 0.6.0 — 묶음 A: 파티 + Frontier 동적 난이도, RoyCore 변경 없음)** — ① **파티 시스템**: `royrpg_parties`·`royrpg_party_members` 테이블(`party.persist: true`면 재시작·재접속 유지) · 최대 4명(`party.max-size`) · **`/party`** (별칭 `/p`, 탭 완성): `create`·`invite <플레이어>`(초대 60초 만료)·`accept`/`deny`·`leave`(리더 위임/혼자면 해산)·`kick`(리더만)·`disband`(리더만)·`info`·`chat`(`[파티] 닉네임: 내용`) · **팀킬 방지**(`party.friendly-fire: false`, 근접·투사체·스킬 피해 취소) · **1타 인정 처치 XP 공유**(`party.require-hit: true`, `WeakHashMap` 타격 기록, 같은 월드 + 반경 48블록, 배율 1인 1.0/2인 0.75/3인 0.65/4인 0.55) · **HUNT 퀘스트 합산**(`party.share-hunt-quest: true`)·채집 공유 옵션(`party.share-gather-quest: false`) · 사이드바 **파티원 줄**(`royrpg_player_settings.sb_party` 자동 컬럼 마이그레이션, `/roy → 내 설정` 21번 토글, 같은 월드 `이름 ❤HP 거리m`·다른 월드·오프라인) · `/roy` MAIN 16번 **`🤝 파티`** → `PartyMenu` 27칸(파티 없으면 `[파티 만들기]`, 있으면 파티원 머리·리더 👑·`[탈퇴]`·`[해산]`·`[뒤로]`) ② **Frontier 전용 동적 몬스터 난이도** `MobScalingService`(`scaling.*`): `RoyCore.isFrontierWorld`일 때만 동작(Homestead·Haven·분리 월드는 100% 바닐라), `CreatureSpawnEvent`(NATURAL·SPAWNER·REINFORCEMENTS)의 적대 `Monster`만, PDC `roymc:mob_scale` 중복 방지, 반경 64블록 가장 가까운 플레이어(파티면 같은 반경·월드 평균), `weaponScore`(최고 무기 숙련도 레벨) + `gearScore`(갑옷 다이아 1·네더라이트 2 + 주무기 티어·인챈트, 상한 10) → `hpMult = clamp(1 + w×0.08 + g×0.12, 1, 2.5)` · `atkMult = clamp(1 + w×0.04 + g×0.06, 1, 1.8)` transient 모디파이어 + 현재 체력 최대치로 충전, scale ≥ 1.25면 `Lv.N 몹이름` 이름표(`customNameVisible: false`), 처치 XP 배율 `min(1 + (scale-1)×0.5, 1.8)`, `/roy → 관리자 → 핵심 설정 토글` 16번 `동적 난이도(Frontier)` ON/OFF ③ `config-version: 7`(v6 → `config-v0.5.1.bak.yml` 자동 백업) · README 갱신 · 자동 검증: 신규 서버 254/254 · 재시작 유지 9/9 · 마이그레이션(0.5.1 DB·config) 19/19 ALL PASS, Paper 26.3 build 278 예외 0건, 컴파일 경고 0건. 자세한 내용은 [`roy-rpg/README.md`](roy-rpg/README.md).
- **2026-12-27 (빠른 UX 패치: RoyCore 1.4.1 + RoyRPG 0.5.1)** — ① **RoyCore 1.4.1**: `openCalendar(Player, Runnable)`·`openShop(Player, Runnable)` 오버로드(기존 1인자 호환) + `/roy`에서 열 때 하단 왼쪽 **`← 돌아가기`**(ARROW, lore `클릭하면 이전 메뉴(/roy)로 돌아갑니다`) — 달력 슬롯 46 · 상점 슬롯 18, 클릭 시 `onBack.run()` · 출석 상점 아이템 좌측 1칸 이동(**`town_portal` 11→10 · `scroll` 13→12 · `golden_apple` 15→14 · `skill_book_example` 17→16**, 가운데 열 4 기준 대칭) · 귀환 주문서 채널링 **3초 → 1.5초(30틱, `portal.channel-seconds: 1.5`)** · `config-version: 8`(v7 → `config-v1.4.0.bak.yml` 백업, DB 무손실) ② **RoyRPG 0.5.1**: `/roy` 달력·상점 뒤로가기 연결 · `royrpg_player_settings`에 `sb_job`·`sb_skill`·`sb_coins`·`sb_quests` 추가(`ALTER TABLE` 자동 마이그레이션, 기존 DB 손실 0) · 사이드바 항목별 ON/OFF 4토글(켜진 항목만 순서대로, 일일 퀘스트 2줄 `사냥 5/12`·`사냥 완료! 게시판`·`사냥 수령 완료`, 전부 끄거나 마스터 OFF면 숨김) · `/roy → 내 설정`에 토글 4개(19·20·24·25) 추가, 클릭 즉시 DB 저장 + 즉시 갱신 · `config-version: 6` 유지 · 자동 검증: 신규 서버 75/75 · 재시작 유지 8/8 · 마이그레이션(1.4.0/0.5.0 DB·config) 18/18 ALL PASS, Paper 26.3 build 278 예외 0건. 자세한 내용은 [`roy-core/README.md`](roy-core/README.md) · [`roy-rpg/README.md`](roy-rpg/README.md).
- **2026-12-27 (RoyCore 1.4.0 + RoyRPG 0.5.0 — 1단계: 마을·퀘스트·경제)** — ① **RoyCore 1.4.0**: 마을 등록(`roycore_town` 테이블·`TownService`·`getTownService()`) — 게시판은 **등록된 독서대(`LECTERN`) 1개만** 활성화(`isTownBoard`), `/roycore town register [반경]|unregister|info`(기본 반경 32), 등록 게시판 우클릭 시 바닐라 책 열기 취소 + `TownBoardInteractEvent` 발행, 비관리자 게시판 파괴 차단 · 월드 매핑 `worlds.haven/homestead/frontier/core-gameplay/disabled/haven-block-protect` + 공개 헬퍼(`isDisabledWorld`·`isFrontierWorld`·`isHomesteadWorld`·`isHavenWorld`·`isCoreGameplayWorld`) · Haven 블록 설치/파괴 차단(`roycore.admin` 바이패스) · **명령어 마을 이동 제한**: `/portal back`을 본 월드 3개(`Haven`·`Homestead`·`Frontier`)에서 일반 유저 차단·분리 월드(`Arcade`·`Atelier`)에서만 허용(`portal.command-return-admin-bypass: true`로 관리자 통과), 귀환 주문서·마을 포탈 아이템은 본 월드에서도 정상 동작 · 경제 재조정: 특수 인챈트 북 **100**·마을 포탈 **300**·귀환 주문서 **10**코인 · 조합 불가(`portal.scroll.craft-enabled: false`·`portal.town-portal.craft-enabled: false` 기본, 레시피 미등록 + 기존 등록 키 `Bukkit.removeRecipe` 정리) · `config-version: 7`(1.3.0 → `config-v1.3.0.bak.yml` 자동 백업, DB 무손실·`roycore_town` 추가) ② **RoyRPG 0.5.0**: 개인 일일 퀘스트 2개(슬롯 1 `HUNT` 사냥 고정 · 슬롯 2 `MINING`/`LUMBER`/`FISHING`/`FARMING` 랜덤, **05:00 KST 경계**·경계 지난 첫 접근 때 `Objects.hash(uuid, questDay)` 결정적 생성, `royrpg_daily_quests`) — 사냥·채집 3종은 **Frontier 월드 전용**(설치 블록 제외), 농사는 분리 월드 제외 전 허용 월드(다 자란 작물만) · 목표 달성 시 자동 지급 없이 `[완료 가능]` + 액션바/효과음 → **등록된 마을 게시판 독서대 우클릭 27칸 GUI에서 수동 수령**(출석 코인, 중복 수령 차단) · `/roy` 15번 슬롯 `📜 일일 퀘스트`(진행 현황만, 수령은 독서대 전용 안내) · `ProtectionGuard`가 등록 마을 반경도 보호 구역으로 판정 · 분리 월드 기능 비활성 가드(스킬·보조직업 XP/코인·무기 XP·퀘스트 집계) · `resetAll` 시 `royrpg_daily_quests` 삭제·즉시 재생성 · 설치 블록 캐시 삭제 순서 버그 수정(다음 틱으로 연기) · `config-version: 6`(0.4.0 → `config-v0.4.0.bak.yml` 자동 백업) · 자동 검증: 신규 서버 267/267 · 재시작 유지 8/8 · 마이그레이션(1.3.0/0.4.0 DB·config) 277/277 ALL PASS, Paper 26.3 build 278 예외 0건. 자세한 내용은 [`roy-core/README.md`](roy-core/README.md) · [`roy-rpg/README.md`](roy-rpg/README.md).
- **2026-12-27 (RoyRPG 0.4.0)** — `/roy` 통합 GUI 허브 · 가시성 개편 · 농부 · 관리자 초기화: ① **`/roy`**(별칭 `/roygui`·`/roymenu`) 27칸 상자 GUI — 일반 메뉴(출석 달력·출석 상점·내 숙련도/스킬·보조직업 선택/전환·내 설정) + 권한자 전용 **관리자 메뉴**(플레이어 관리 & 초기화 · 특수 인챈트 북 20종 지급 · 핵심 설정 토글 6종 · 플러그인 리로드) ② **5번째 보조직업 농부**(`farmer`·괭이 `*_HOE`, Lv.3 수확량 보너스 0.20 · Lv.5 **드롭 차감 자동 다시 심기**(인벤 씨앗 0개여도 작동·복사 0건) · Lv.8 **3×3 넓은 범위 수확**(Shift+괭이, 미성숙 보호·보호 구역 비활성·내구도 `per_crop`/`per_use`·내구도 1 자동 중단) · Lv.10 희귀 수확 보너스 0.03, `jobs.xp.crop: 6`) ③ **벌목꾼 자동 묘목 개선** — 인벤 우선 → 없으면 `FastLeafDecay` 잎 드롭의 첫 해당 묘목 1개를 가로채 밑둥에 자동 심기 → 둘 다 없을 때만 안내 ④ **XP 획득 상단 보스바**(`⛏ 광부 Lv.4 · 62% (+12 XP)`, 60틱 뒤 자동 숨김) · **레벨업 중앙 타이틀**(`레벨 업!` / `{대상} Lv.{N} 달성! · [검기] 해금`, 마스터는 `UI_TOAST_CHALLENGE_COMPLETE`) · 파티클 ⑤ **우측 3줄 미니 사이드바**(`✦ RoyMC` / 보조직업 / 스킬 모드 / 출석 코인, `sidebar.refresh-ticks: 20`, 개인별 ON/OFF는 `royrpg_player_settings` 테이블에 저장) ⑥ **관리자 초기화** — `/royrpg reset <플레이어> [weapons|jobs|all|full]`(full = RoyCore+RoyRPG 원샷), `/roy` 2단계 확인 GUI(`[확인]/[취소]`) — 코인·출석·무기 숙련도·보조직업/활성 직업/쿨타임 초기화, **인벤토리 아이템은 절대 삭제하지 않음** ⑦ `config-version: 5`(0.3.0 설정은 `config-v0.3.0.bak.yml` 자동 백업, DB 유지). Paper 26.3 build 278 자동 검증 173건(신규)·179건(마이그레이션, 마이그레이션 6건 포함) ALL PASS. 자세한 내용은 [`roy-rpg/README.md`](roy-rpg/README.md).
- **2026-12-27 (RoyCore 1.3.0)** — 관리자 플레이어 초기화 API/명령 + `/roy` 연결용 공개 헬퍼: ① **`AttendanceService.resetAttendance(UUID)`** — 출석 기록·달력 시즌 시작일·연속/누적 출석·오늘 수령 기록을 '오늘 처음 접속한 캐릭터'처럼 초기화(재조회 시 새 1시즌 1일차) · **`resetCoins(UUID)`** — 출석 코인 잔액 0 · **`resetAll(UUID)`** — 둘 다 실행. **대기 보관함·인벤토리 아이템은 건드리지 않음** ② **`/roycore reset <플레이어> [attendance|coins|all]`**(기본 all, `roycore.admin`, 탭 완성, 온라인·오프라인 캐시 플레이어 지원) ③ **`RoyCorePlugin.openCalendar(Player)` · `openShop(Player)` · `getBalance(UUID)`** 공개 헬퍼(RoyRPG `/roy` 허브에서 사용) ④ `config-version: 6`(1.2.2 설정은 `config-v1.2.2.bak.yml` 자동 백업, DB 유지), 메시지 `reset-usage`/`reset-success`/`reset-failed`/`roycore-help-7` 추가. 자세한 내용은 [`roy-core/README.md`](roy-core/README.md).

- **2026-12-27 (RoyRPG 0.3.0)** — 2차 인챈트 10종 + 대기 목록 5건: ① **2차 특수 인챈트 10종 추가(총 20종)** — 무기 `빙결`·`검기 증폭`·`파쇄`·`화염폭`(석궁, 지형 파괴 없음, 다중 사격은 가운데 1발만)·`급소`(견인과 상호 배타), 방어구 `2단 점프`·`착지 충격파`(신속과 상호 배타 — `enchants.allow-speed-with-double-jump: false`, `true`로 허용)·`보호막`(30초마다 흡수 하트 2개)·`허기 절약`(소모 ×0.65)·`경보`(개인 전용 파티클·소리, 15초 침묵). 2차 인챈트는 **PvE 전용 기본**(각 `allow-pvp: false`) ② **대기 5건** — 창 `회오리` 소량 피해(공격력×0.4)+넉백 1.3+1틱 지연, `f_chain` 대기 중 몹 직접 좌클릭으로 2번 스킬, 보조직업 연쇄 파괴 개별 ON/OFF(`chop-tree.enabled`·`vein-mine.enabled`), 자동 묘목 개선(묘목 1개 소모 유지·부족 안내·효과음), 빠른 나뭇잎 제거(`fast-leaf-decay`, 자연 잎만·장식 잎/옆 나무 보호), 확률/패시브 발동 피드백(`jobs.feedback.enabled`) ③ 출석 상점 특수 인챈트 북·`/royrpg givebook` 20종 전체 지원, `config-version: 4`(0.2.1 설정은 `config-v0.2.1.bak.yml` 자동 백업, DB 유지). Paper 26.3 build 278 자동 검증 160건(마이그레이션)·158건(신규) 통과. 자세한 내용은 [`roy-rpg/README.md`](roy-rpg/README.md).
- **2026-12-27 (RoyCore 1.2.2)** — 출석 상점의 귀환 주문서 진열 아이콘 수정: ① `attendance.shop.items.scroll.material` `PAPER` → **`FILLED_MAP`**, 상점 GUI에서도 `portal.scroll.custom-map: true`면 실제 그려진 귀환 주문서 그림(`ReturnScrollMapManager`의 `MapView`)이 붙은 맵 아이콘으로 표시 ② 특수 인챈트 북 안내 문구 20종 기준 ③ `config-version: 5`(1.2.1 설정은 `config-v1.2.1.bak.yml` 자동 백업, DB·기존 주문서 유지). 자세한 내용은 [`roy-core/README.md`](roy-core/README.md).

- **2026-12-27 (RoyRPG 0.2.1)** — ① **스킬 입력 기본값을 EliteMobs식 F 커맨드 체인으로 변경**(`skills.input-mode: "f_chain"`) — `Shift+F` 두 번(600ms)으로 스킬 모드 ON↔OFF, 스킬 모드 ON에서 `F` 한 번 → 2초 대기 → `F`(1번 스킬)·좌클릭(2번 스킬)·우클릭(3번 예약 슬롯 안내). 스킬 모드 OFF·무기 미소지 시 F는 바닐라 그대로, 상호작용 블록 우클릭은 보호 우선, 2초 경과 시 조용히 해제. 새 클래스 `SkillInputMode`·`ChainSlot`·`SkillChainService`, HUD·효과음·`/royrpg toggle` 추가 ② **기존 0.2.0 B안 회귀 유지**(`skills.input-mode: "direct"`로 그대로 선택) ③ **창 `견인` A안** — `enchants.pull.target-distance` 1.8 → **2.6**(2.85 이내 미작동, 1틱 지연·y-lift 0.30 유지) ④ `config-version: 3`(0.2.0 설정은 `config-v0.2.0.bak.yml` 자동 백업, DB 유지). Paper 26.3 build 278 자동 검증 181+180건 통과. `roy-core/` 변경 없음. 자세한 내용은 [`roy-rpg/README.md`](roy-rpg/README.md).
- **2026-12-27 (RoyCore 1.2.1)** — 귀환 주문서가 일반 종이와 구분되지 않던 문제 해결: ① 귀환 주문서를 **코드로 그린 128×128 `FILLED_MAP`** 으로 변경(양피지 배경·보라/금색 테두리·중앙 마법진/포탈 소용돌이·16×16 도트 글자 `귀환`) — 신규 `ReturnScrollMapManager` + `ScrollMapRenderer`, 맵당 1회 렌더 플래그 ② 고정 `map-id`를 SQLite `roycore_portal_scroll_map`에 저장, 부팅 시 `Bukkit.getMap(id)` 복원·렌더러 재장착(없으면 새 맵 생성) ③ 기존 `PAPER`+PDC 주문서 호환 유지(판별은 PDC) ④ `portal.scroll.custom-map: true` 옵션·`material: "FILLED_MAP"` 기본값(지도는 1장씩) ⑤ `config-version: 4`(1.2.0 설정은 `config-v1.2.0.bak.yml` 자동 백업, DB 유지). Paper 26.3 build 278 자동 검증 53+50건 통과(재시작 map-id 복원 포함). `roy-rpg/` 변경 없음. 자세한 내용은 [`roy-core/README.md`](roy-core/README.md).
- **2026-12-27 (RoyRPG 0.2.0)** — 1차 실전 테스트 피드백 반영: ① **입력 B안 개편** — 근접(검·도끼·철퇴) 우클릭 발동 / 원거리·조준(활·석궁·삼지창) 좌클릭 발동 / `Shift+우클릭` 스킬 1↔2 전환 / `/royrpg swap` / `config.yml` 무기군별 `skills.inputs.<melee|ranged>.<cast|switch>` 프리셋(기본값에서 **F·Q 절대 미사용**, EliteMobs 충돌 방지; 상호작용 블록 우클릭은 바닐라 통과) ② **스킬 HUD 액션바**(무기 소지 시 현재 선택 스킬·준비/쿨타임 초·전환 키, `skills.hud.*`) ③ **승천·견인 1틱 지연 수정**(바닐라 넉백 덮어쓰기 해결, 승천 velocity 1.2, 견인은 앞쪽 1.8블록 목표점 + 가까우면 밀림 방지 + Y 보정 0.30 + 궤적 파티클/사슬음) ④ **전 스킬·인챈트 파티클·사운드 강화** ⑤ **특수 인챈트 북 ENCHANTED_BOOK 아이콘**(기존 0.1.0 `BOOK` + PDC 북 호환, 모루 판정 분리) ⑥ Paper 26.3 deprecated API 3건(`Flying`, `setShotFromCrossbow`, `setKnockbackStrength`) 제거. `config-version: 2`(0.1.0 설정은 `config-v0.1.0.bak.yml` 자동 백업 후 교체). `roy-core/` 변경 없음. 자세한 내용은 [`roy-rpg/README.md`](roy-rpg/README.md).
- **2026-12-27 (RoyCore 1.2.0)** — 1차 실전 테스트 피드백 반영: ① **1~30일 모바일게임식 출석 달력 GUI**(개인 첫 접속일 KST 기준 시즌, 30일 롤오버, 놓친 날 X 자동 기록, 클릭 수령 + 중복 지급 차단, 마일스톤 `milestone-require-no-missed` 옵션, `PlayerResourcePackStatusEvent` 기반 첫 접속 자동 오픈 + 폴백/delay/off 모드, `/attendance` 기본 = 달력 GUI) ② 출석 코인 허공 우클릭 무반응 수정(`ignoreCancelled = false`, 주 손/보조 손 입금) ③ Multiverse-Inventories 환경에서 귀환 주문서가 소모되지 않던 문제 수정(텔레포트 전 차감 + 실패 시 롤백). `config-version: 3`(1.1.0 설정은 `config-v1.1.0.bak.yml` 자동 백업), `roy-rpg/` 변경 없음(RoyRPG 0.1.0 호환 유지). 자세한 내용은 [`roy-core/README.md`](roy-core/README.md).
- **2026-12-26 (RoyRPG 0.1.0)** — `roy-rpg` 1차 구현 완료: 007 MVP 18종(기본 스킬 8 + 무기 인챈트 6 + 방어구 인챈트 4) + 008-1 보조직업 4종(Lv.1~10). `settings.gradle.kts`에 `roy-rpg` include 활성화, `roy-core` 기본 config의 `attendance.shop.skill_book_example`을 `enabled: true`(60코인, action `royrpg:skill_book`)로 변경. 10초 되돌리기(undo)는 미구현(제외), 2차 보류 목록은 `roy-rpg/README.md` 참고.
- **2026-12-26** — 저장소 이름 `RoyMC-Core` → **`RoyMC`** 변경. 소스를 `roy-core/` 모듈로 이동(`git mv`, 이전 커밋 `5e2f9cd` 히스토리 유지)하고 Gradle 멀티 모듈 레이아웃(`roy-core`, `roy-rpg`, `roy-visual`)으로 전환. `RoyCore 1.1.0` 소스·동작·패키지·public API 변경 없음(재빌드 jar가 기존 1.1.0 산출물과 동일).
