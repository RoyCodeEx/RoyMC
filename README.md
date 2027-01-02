# RoyMC — Paper 26.3 멀티 모듈 모노레포

Paper **26.3** / **Java 25** / **Gradle Kotlin DSL** 기반 RoyMC 서버 플러그인 4단 구성(RoyCore · RoyRPG · RoyVisual · RoyMob)을 하나의 저장소에서 관리하는 **Gradle 멀티 프로젝트 모노레포**입니다.

- 저장소: <https://github.com/RoyCodeEx/RoyMC> (구 `RoyMC-Core`, 2026-12-26 이름 변경)
- 루트 프로젝트 이름: `RoyMC` (`settings.gradle.kts`에 `roy-core` · `roy-rpg` · `roy-visual` · `roy-mob` 4개 모듈 포함)

## 현재 버전

| 구성 | 모듈 폴더 | 플러그인 / 산출물 | 현재 버전 | 담당 |
|---|---|---|---|---|
| 1차 코어 | `roy-core` | **RoyCore** (`RoyCore-1.8.0.jar`) | **1.8.0** | **아늑함(Cozy) 등급(1.8.0 · Homestead Phase 1: `/roycore cozy` 27칸 GUI · 침대 앵커(발 위치·파괴/폭발 자동 해제) · 앵커 중심 25×13×25 분할 스캔(틱당 2,000블록 · 구역 클램프 · 언로드 건너뜀) · 지붕·채광 필수 10점(미달 Lv.0) + 조명 4×5 + 가구·수납·작업 3×10 + 장식·식물 2×10 + 구조 다양성 2×10 = 100 · Lv.0 터전~Lv.5 명가의 저택(20/38/54/70/85) · 가족 계열 정규화 · 모닥불 휴식 회복 배율 Lv.1~5 1.10/1.15/1.20/1.30/1.40(`CozyApi.getCampfireMultiplier`) · 외출 보너스 4종(ATTACK 공격력 +5% · DEFENSE 최대 체력 +2.0 & 피해 -5% · MOBILITY 이속 +5% & 허기 -20% · XP Lv.5 전용 경험치 +10%) — 취침 충전 + 하루 2회(05:00 KST) · 20분(Lv.5 30분) · 만료/사망/탑 입장 해제 · `CozyApi` · `roycore_cozy_status` · `config-version 15`) · ZoneGui에 명령어 기능 버튼 추가(CREATE `preview` · MAIN `show`/`info`/`guestbook`) · 출석 달력·상점(**9×5 45칸** · **일일 무료 귀환주문서 1.7.5**(29번) · **오늘의 식량 1.7.6**(33번 — 무료 음식 7종 랜덤 1종 × 10개 · 하루 1회) · 05:00 KST 초기화 · `roycore_daily_free_claims`), 포탈, 마을·탑 게시판, 개인 금고, 개인 구역 보호(+경계 미리보기 · 방문 알림 · 간단 방명록), 장식 NPC·아무 블록 상점 |
| 2차 RPG | `roy-rpg` | **RoyRPG** (`RoyRPG-0.15.4.jar`) | **0.15.4** | **아늑함(Cozy) 연동(0.15.4: 모닥불 휴식 최종 회복량에 RoyCore `CozyApi.getCampfireMultiplier` 배율 1줄 곱셈(Lv.1~5 1.10~1.40 · 구역 소유자·멤버 · 80틱 유지 · 구버전/미설치 시 1.0) · 무한의 탑 입장 시 참가자 전원 `CozyApi.clearActiveBoon` 호출 · 안전 리플렉션 `CozyHook` · `config-version 28`)** · **Frontier 유랑 상인(0.15.3: `frontier-trader.*` — Frontier 월드 전용 떠돌이 상인 · 서버 동시 1명 · 120~180분 랜덤 체크 · 반경 24~48m 안전 평지 · 서버 전체 출현 방송(월드·좌표·남은 시간) · 15분 체류 후 연기 파티클+퇴장 방송 · WanderingTrader `✦ 유랑 상인` 무적·PDC `roymc:wandering_trader` · 스폰 시 시드 1회 고정 품목 5칸 + 8% 희귀 보스 재료 슬롯(500코인·1개) · RoyCore 출석 코인 · UUID별 구매 한도 · 대기 보관함 폴백 · 에고 무기 선택 교환권 제외 · `/royrpg trader <spawn [--force]|despawn|info>` · OP 테스트 패널 48번) · 모닥불 휴식 회복 절반 속도(0.15.3: `heal-interval-ticks` 40 → 80틱 = 4초마다 +1.0 HP)** · **비전투 모닥불 휴식 회복(0.15.2: `campfire-rest.*` — 전투 태세(스킬 모드) OFF + 최근 10초 공격·피격 없음 + 반경 5블록(수직 ±2) 안 불 켜진 모닥불)** · 무기 스킬·특수 인챈트 20종, 보조직업 5종, `/roy` 허브, 일일 퀘스트, 파티, Frontier 난이도·정예·현상수배, Wave, 무한의 탑, 에고 무기 5종(+에고 도감 · OP 테스트 패널 · **에고 무기 선택 교환권**), **RoyMob 연동(무한의 탑 5/10층 보스) · 강화 재료 역할 분리 · 일일 퀘스트 리롤 하루 2회 · XP 보스바 ↔ RoyMob 보스바 충돌 해소 · 정예(ELITE) 외형(`elite_crest` · 0.15.1 발광 기본 OFF) · 정예 처치 마을 귀환 주문서 확률 드랍 · 웨이브 4종 개선 · 전설 방어구 4세트(0.15.0)** |
| 3차 연출 | `roy-visual` | **RoyVisual** (`RoyVisual-0.2.1.jar`) | **0.2.1** | 계절 파티클, Wave·Tower 연출, 에고 5종 고유 스킬·강화 연출, 개인 토글(`on|low|off`) |
| 4차 보스 | `roy-mob` | **RoyMob** (`RoyMob-0.3.1.jar`) | **0.3.1** | 필드 보스 4종(**염화의 군주 이그니스** · **대지의 거신 기간토스** · **뇌신 라그나르** · **설원의 여왕 니베아**) — 동급 기본 스펙 · 패턴 3종 + 최종 페이즈(HP ≤ 30%) · **지형 영구 파괴/변경/화재 OFF** · Frontier 바이옴 가중치 필드 스폰(Homestead 절대 금지) · 전용 강화재료 4종(`ember_core`·`colossus_heart`·`storm_essence`·`frost_crystal`) · **보스 외형 1단계(전용 왕관/투구·염색 가죽 갑옷·전용 무기 자동 장착 · 드랍 확률 0.0f · 상시 오라 파티클 · gigantos 투구 ItemDisplay 추적 · **보스 위치 표시 0.2.1: 빨간 발광 윤곽선(`roymob_boss_red`) · 붉은 수직 빛기둥 · 보스바 거리 `[42m]`** · **보스 리쉬 0.2.2: 48블록 이탈/15초 비전투 시 초당 최대 체력 5% 서서히 회복(1회 안내·액션바·탑 보스 제외) · 처치 보상 채팅 안내(`drop.mode: inventory|ground` · 대기 보관함 폴백 · killer==null 마지막 공격자/바닥 드롭 · PDC 복원으로 유실 0) · 밸런스(패턴 주기 70→46틱 · 패턴 피해 +25~33%) · `config-version 4`** · `RoyMobApi` 서비스(`isBossBarVisibleTo`·`hasActiveBossBarFor`) · **진(眞) 보스 0.3.0: `tier=true` 4종(HP 1024·공격 24·방어 14·SCALE 3.0·패턴 34틱·피해 ×1.35·`DARK_PURPLE` 발광 `roymob_boss_dpur`·보라 보스바·보라 빛기둥 `#9B30FF`·2배 오라) · 확정 0강 에고 무기(적염도·진천·천뢰부·빙월궁) · 필드 15% 승격 + 서버 전체 경고 · 일반 보스 25% 각성석 · `/roymob spawn <id> [배율] [true|normal]` · GUI 진 보스 버튼 · `config-version 5` · **진 보스 전설 방어구 확률 드랍 0.3.1(`true-boss.legendary-armor-drop-chance: 0.35` → 해당 보스 테마 전설 방어구 1부위 랜덤 지급 + 별도 획득 알림 `true-boss-armor-*` · `config-version 6`)** |
| 리소스팩 | `resourcepack/` | 리소스팩 (`resourcepack-v2.8.0` 태그) | **v2.8.0** | **통합 번들 — 에고 무기 5종 `64×64` 최종 시안 24장 + 진천 `display` translation + 전설 방어구 4종 최종 조합(017 시안 확정) — 자바 코드·JSON·`pack.mcmeta` 무변경: RoyCore 1.7.6 · RoyRPG 0.15.2 · RoyVisual 0.2.1 · RoyMob 0.3.1** — 에고 무기 24장(커밋 `786a4e5` 선반영 · t0/t1/t2 마스크 100% 동일 · 반투명 0%) + 진천 모델 3개 translation 재계산 · 인벤 아이콘 16장: **염화·거신 = 제미나이(017)안**(염화 4장 세트 공통 감마 0.96 → 평균 휘도 79.4/73.2/73.5/74.0 · 거신 114.7/106.7/91.1/94.9), **뇌신·설원 = 피클 v2.7.0 유지** · 3D 착용 레이어 8장: **염화 2장만 피클 v2.7.0 기반 크림슨/진홍 HSV 틴트**(판금 345~360° · 골드 트림 보존 · 고유 색 214/99 유지 · UV 26면·역할 면 0px 이탈) + 거신·뇌신·설원 6장 유지 · `tools/apply_armor_v280.py` 추가 · **v2.7.0 대비 변경 37파일(에고 27 + 방어구 10) · 나머지 126파일 100% 바이트 동일** · `check_textures.py` **PASS 423 · WARN 15(기존 레거시) · FAIL 0** · 이전: 전설 방어구 4세트 하이판타지 전면 교체(v2.7.0 · `tools/process_armor_icons_v270.py` · `tools/gen_legendary_armor_v270_layers.py`) · 에고 무기 5종 클린 `t1/t2` 16장 · `진천` 길쭉 대검(+20%) · `display` 확대(v2.6.1) · `elite_crest`(v2.5.0) · 에고 무기 5종 128×128 반투명 0% · 보스 왕관/투구 4종 · 강화재료 4종(v2.4.x) |

> **버전 갱신 규칙**: 새 버전을 낼 때 이 `README.md`에서는 위 버전 숫자만 1줄 바꾸고, 상세 변경 이력은 [`CHANGELOG.md`](CHANGELOG.md) 맨 위에 추가합니다.

## 빠른 시작

### 요구 사항
- **JDK 25** (Temurin/Adoptium 25 권장)
- Gradle Wrapper **9.8.1** 포함(`gradlew`, `gradlew.bat`, `gradle/wrapper/`)
- 첫 빌드 시 인터넷 연결(Paper API `26.3.build.+` — 현재 `26.3.build.278-stable` — 및 의존성 다운로드). 저장소·Java 25 툴체인·UTF-8 인코딩은 루트 `build.gradle.kts`의 `subprojects` 블록이 모든 모듈에 적용합니다.

### 빌드
```bat
:: Windows — 탐색기에서 build.bat 더블클릭 (JDK 25 확인 → clean build → dist\ 로 jar 복사)
build.bat
```
```bash
# Linux / macOS (저장소 루트에서)
export JAVA_HOME=/path/to/jdk-25
./gradlew clean build               # 4개 모듈 전체
./gradlew :roy-core:build           # 특정 모듈만
./gradlew clean build --offline     # 캐시 사용(오프라인) 빌드
```
- 결과물: `roy-core/build/libs/RoyCore-1.8.0.jar`, `roy-rpg/build/libs/RoyRPG-0.15.4.jar`, `roy-visual/build/libs/RoyVisual-0.2.1.jar`, `roy-mob/build/libs/RoyMob-0.3.1.jar` (`build.bat`은 `dist\`에도 복사)
- jar는 저장소에 커밋하지 않습니다(`.gitignore`의 `*.jar` — `gradle/wrapper/gradle-wrapper.jar`만 예외). 모듈 jar는 합쳐지지 않습니다.

### 서버 설치
1. Paper 26.3 서버의 `plugins/`에 네 jar(`RoyCore-1.8.0.jar` · `RoyRPG-0.15.4.jar` · `RoyVisual-0.2.1.jar` · `RoyMob-0.3.1.jar`)를 함께 넣습니다. (`RoyMob`은 `RoyRPG`의 `softdepend` — 미설치 시 `RoyRPG`는 기존 바닐라 보스로 안전 폴백합니다. 구버전 config 는 자동 백업 후 교체됩니다 — RoyRPG `config-v0.15.3.bak.yml` · RoyCore `config-v1.7.6.bak.yml` · RoyMob `config-v0.3.0.bak.yml`.)
2. 리소스팩을 서버/클라이언트에 적용합니다(`resourcepack/` → `resourcepack-v2.8.0`).
3. 서버를 재시작합니다. 첫 실행 후 `plugins/RoyCore/config.yml` · `plugins/RoyRPG/config.yml` · `plugins/RoyVisual/config.yml` · `plugins/RoyMob/config.yml`이 생성됩니다.
4. RoyCore 마을 포탈 목적지 등 초기 좌표는 서버에서 `/roycore portal setdest` 등으로 지정합니다.

의존 순서: `RoyCore` → `RoyRPG`(`depend: [RoyCore]`, `softdepend: [RoyMob]`) → `RoyVisual`(`depend: [RoyCore]` + `softdepend: [RoyRPG]`) · `RoyMob`(`softdepend: [RoyCore, RoyRPG, RoyVisual]` — RoyCore 없이도 단독 기동). `RoyRPG` 없이도 `RoyVisual`의 계절 파티클은 단독 동작하고, `RoyMob` 미설치 시에도 `RoyRPG`는 그대로 동작합니다.

### 자동 배포 (`deploy.sh`)

`build.sh`로 빌드한 `RoyCore`·`RoyRPG`·`RoyVisual`·`RoyMob` jar와 최신 리소스팩(`resourcepack-v*` GitHub Release)을 서버 `plugins/`·`ResourcePackManager/mixer/`로 **직전 버전 1개만 백업하면서** 자동 복사합니다(서버에서 한 번에 실행하는 원클릭 배포).

1. **환경 지정** — `.env`(저장소 루트, 권장) 또는 shell/profile 환경변수. 이미 shell/profile에 설정된 값이 `.env`보다 우선합니다.
   ```bash
   cp .env.example .env        # MC_PLUGINS_DIR=/srv/minecraft/plugins 만 채워도 동작 (.env 는 .gitignore 대상)
   # 또는
   export MC_PLUGINS_DIR=/srv/minecraft/plugins
   ```
2. **실행** — 저장소 루트에서
   ```bash
   ./deploy.sh                 # ./build.sh 실행 → 리소스팩 다운로드·검증 → 백업 → jar·리소스팩 교체
   ./deploy.sh --no-build      # 이미 빌드된 jar 로 백업·교체만
   ./deploy.sh --dry-run       # 파일을 바꾸지 않고 예정 작업만 출력
   ./build.sh --deploy         # 빌드 후 deploy.sh --no-build 자동 실행
   ```
3. **서버 재시작** — 새 jar와 리소스팩은 재시작 후 반영됩니다.

| 변수 (`.env` / 환경변수) | CLI 옵션 | 기본값 | 설명 |
|---|---|---|---|
| `MC_PLUGINS_DIR` (필수) | — | — | Paper 서버 `plugins/` 절대경로. 없으면 안내 메시지와 함께 종료(코드 1) |
| `MC_MIXER_DIR` | — | `${MC_PLUGINS_DIR}/ResourcePackManager/mixer` | 리소스팩 zip 저장 폴더(없으면 생성) |
| `MC_BACKUP_DIR` | — | `${MC_PLUGINS_DIR}/backup_roymc` | 직전 버전 1개만 보관하는 백업 폴더 |
| `ROYM_RP_TAG` | `--tag <tag>` | 비움 → 최신 `resourcepack-v*` 자동 조회 | 리소스팩 릴리스 태그 고정(예: `resourcepack-v2.8.0`, `v2.8.0` 도 가능). 자동 조회는 draft/prerelease 제외, 자산 `roymc-resourcepack-*.zip` |
| `SKIP_BUILD` | `--no-build` | `0` | `1`/옵션이면 `./build.sh` 생략 |
| `SKIP_RP` | `--no-rp` | `0` | `1`/옵션이면 리소스팩 다운로드·교체 생략 |
| `DRY_RUN` | `--dry-run` | `0` | `1`/옵션이면 이동·복사·삭제 없이 예정 작업만 출력 |
| — | `-h`, `--help` | — | 사용법 출력 |

**백업 1세대 규칙**: 배포할 때마다 `MC_PLUGINS_DIR`의 기존 `[Rr]oy*.jar`와 `MC_MIXER_DIR`의 `roymc-resourcepack-*.zip`을 `MC_BACKUP_DIR`로 **이동**하고 새 파일을 복사합니다. 백업 폴더의 이전 세대 백업(`[Rr]oy*.jar`·`roymc-resourcepack-*.zip`)은 먼저 비우므로 항상 **직전 버전 1개**만 남습니다 — 예: `1.7.5`→`1.7.6` 배포 뒤 백업에는 `1.7.5`만, 이어 `1.7.7` 배포 뒤에는 `1.7.6`만(버전명이 달라도 구버전 파일은 백업으로 옮겨지고 `plugins/`에는 새 버전만 남음).

**안전 순서**: ① `./build.sh` 실패 시 즉시 중단(기존 파일 무변경) ② 리소스팩을 임시 파일로 먼저 `curl` 다운로드 → 크기 > 0 · zip 시그니처 · zip 무결성(python3 `zipfile` 또는 `unzip -t`, `pack.mcmeta` 포함) 검증, 실패 시 기존 파일 무변경 중단 ③ 새 jar·리소스팩을 임시 이름(`.*.deploy-tmp.<pid>`)으로 먼저 복사(스테이징) ④ 그제서야 기존 파일을 백업 폴더로 이동하고 스테이징 파일을 최종 이름으로 rename. 릴리스 조회는 `python3` → `jq` → `awk` 폴백 순으로 동작합니다. 마지막에 복사된 jar 목록·백업된 직전 jar/zip 목록·리소스팩 태그/파일명/용량/SHA-1·재시작 안내를 출력합니다.

**되돌리기**: `MC_BACKUP_DIR`의 파일을 `MC_PLUGINS_DIR`(리소스팩 zip은 `MC_MIXER_DIR`)로 복사한 뒤 서버를 재시작합니다.

## 모듈 구조

```text
RoyMC/
├─ settings.gradle.kts        # include("roy-core", "roy-rpg", "roy-visual", "roy-mob")
├─ build.gradle.kts           # subprojects 공통: Java 25 툴체인 · UTF-8 · mavenCentral/PaperMC 저장소
├─ gradlew / gradlew.bat, gradle/wrapper/   # Gradle 9.8.1 Wrapper
├─ build.sh / build.bat       # 한 번에 빌드 (build.bat은 dist\ 복사 · build.sh --deploy 로 빌드 후 자동 배포)
├─ deploy.sh                  # 원클릭 배포 — build.sh 실행 → 리소스팩 다운로드·검증 → 직전 버전 1개 백업 → plugins/·mixer 교체
├─ .env.example               # deploy.sh 환경변수 예시 (cp .env.example .env 후 MC_PLUGINS_DIR 지정)
├─ README.md                  # 이 문서 (현재 버전·빠른 시작·명령어 요약)
├─ CHANGELOG.md               # 전체 버전별 변경 이력 (최신순)
├─ resourcepack/              # 리소스팩 소스 (v2.8.0 · tools/check_textures.py · tools/apply_armor_v280.py · tools/gen_legendary_armor_v270_layers.py · tools/process_armor_icons_v270.py · tools/armor_icons_v270_prompts.md · tools/gen_legendary_armor.py · tools/gen_ego_jincheon_v261.py · tools/gen_elite_crest.py · tools/gen_boss_crowns.py · tools/gen_mob_materials.py · tools/binarize_ego_alpha.py)
├─ roy-core/                  # RoyCore 1.8.0 — 상세: roy-core/README.md · roy-core/CHANGELOG.md
├─ roy-rpg/                   # RoyRPG 0.15.4 — 상세: roy-rpg/README.md · roy-rpg/CHANGELOG.md
├─ roy-visual/                # RoyVisual 0.2.1 — 상세: roy-visual/README.md · roy-visual/CHANGELOG.md
└─ roy-mob/                   # RoyMob 0.3.1 — 상세: roy-mob/README.md · roy-mob/CHANGELOG.md
```

## 핵심 명령어

| 명령어 | 권한 | 요약 |
|---|---|---|
| `/roy` (별칭 `/roygui`, `/roymenu`) | `royrpg.use` | RoyMC 통합 GUI 허브 — 출석 달력·상점, 숙련도·스킬, 보조직업, 파티, 일일 퀘스트 현황, 내 설정, 관리자 메뉴 |
| `/roycore` | `roycore.admin` (일부 `roycore.zone.use` 등) | 구역(`zone` · `guestbook`/`sign` 방명록)·상점(`shop`)·퀘스트(`quest`)·금고(`vault`)·마을(`town`)·탑 게시판(`tower`) 등록·관리, 포탈 설정, 리로드 |
| `/attendance` | `roycore.attendance.use` | 출석 달력 GUI·상태·상점·코인 출금 (`claim`/`give`는 관리자) |
| `/portal back` | `roycore.portal.use` | 귀환 주문서·마을 포탈 보조 명령(본 월드에서는 관리자만) |
| `/royrpg` | `royrpg.admin` (일부 `royrpg.use` · `ego codex`는 누구나) | 상태·토글·리로드·아이템 지급·초기화·`quest reroll`·`wave`·`tower`·`ego` 관리 · `ego codex`(에고 무기 도감) · `test`(OP 원클릭 테스트 패널) |
| `/job` | `royrpg.use` | 보조직업 상태·목록·선택·전환 (`벌목꾼·광부·발굴가·낚시꾼·농부`) |
| `/party` (별칭 `/p`) | `royrpg.use` | 파티 생성·초대·수락·거절·탈퇴·추방·해산·정보·채팅 (최대 4명) |
| `/royvisual` | `royvisual.admin`(계절 강제) | 계절 확인·강제 지정, 개인 연출 토글 `particles <on|low|off>` |
| `/roymob` | `roymob.admin` (OP) | 보스 관리 — `spawn <ignis\|gigantos\|ragnar\|nivea> [배율] [normal\|true]`(0.3.0 · `true`=진(眞) 보스) · `clear` · `list` · `gui`(OP 보스 테스트 GUI 36칸 · 진 보스 버튼) · `info` |

명령어·권한·설정 키·public API 전체는 각 모듈 README에 있습니다.

## 문서

- **전체 변경 이력(최신순)**: [`CHANGELOG.md`](CHANGELOG.md)
- **RoyCore (1.8.0)**: [`roy-core/README.md`](roy-core/README.md) · 상세 이력 [`roy-core/CHANGELOG.md`](roy-core/CHANGELOG.md)
- **RoyRPG (0.15.4)**: [`roy-rpg/README.md`](roy-rpg/README.md) · 상세 이력 [`roy-rpg/CHANGELOG.md`](roy-rpg/CHANGELOG.md)
- **RoyVisual (0.2.1)**: [`roy-visual/README.md`](roy-visual/README.md) · 상세 이력 [`roy-visual/CHANGELOG.md`](roy-visual/CHANGELOG.md)
- **RoyMob (0.3.1)**: [`roy-mob/README.md`](roy-mob/README.md) · 상세 이력 [`roy-mob/CHANGELOG.md`](roy-mob/CHANGELOG.md)
