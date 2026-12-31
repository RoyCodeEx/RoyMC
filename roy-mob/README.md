# roy-mob — RoyMob 0.1.0 (Paper 26.3 / Java 25)

`RoyMC` 모노레포의 4차 모듈입니다. **필드 보스 4종**(염화의 군주 이그니스 · 대지의 거신 기간토스 · 뇌신 라그나르 · 설원의 여왕 니베아)과 **전용 강화재료 4종**, **Frontier 바이옴 가중치 필드 스폰**, `RoyRPG` 무한의 탑 5/10층 연동용 공개 API(`RoyMobApi`)를 담당합니다.

| 항목 | 내용 |
|---|---|
| 모듈 이름 | `roy-mob` (Gradle 프로젝트 `:roy-mob`) |
| 플러그인 이름 (`plugin.yml` `name`) | **RoyMob** |
| 현재 버전 | **0.1.0** (`roy-mob/build.gradle.kts` → `plugin.yml`의 `${version}` 치환) |
| 의존 | `compileOnly(project(":roy-core"))` · `plugin.yml` `softdepend: [RoyCore, RoyRPG, RoyVisual]` (하드 의존 없음 — 단독 기동 가능) |
| 서버 설치 | `plugins/`에 `RoyMob-0.1.0.jar` (+ `RoyCore-1.7.4.jar` · `RoyRPG-0.14.0.jar` · `RoyVisual-0.2.1.jar` · 리소스팩 `v2.3.0`) |
| DB | 없음 (모든 상태는 PDC·메모리·`config.yml`) |

> **지형 보호 원칙**: 모든 패턴·최종 페이즈는 **파티클·사운드·투사체·임시 낙하 블록(착지 시 취소)·`strikeLightningEffect`(실제 번개 아님·화재 없음)** 만 사용합니다. **블록 영구 파괴/변경/점화 0건** — 낙하 암석은 `EntityChangeBlockEvent` 취소, 보스는 환경 피해 면역·보스끼리/일반 몹 간 피해 차단.

---

## 1. 보스 4종 (동급 기본 스펙)

**기본 스펙 공통**: `max-health 600` · `attack-damage 14` · `armor 8` · `knockback-resistance 0.7` · `movement-speed 0.28` · `GENERIC_SCALE 2.6` · `follow-range 48` (무기별 계급 없음 — 배율만 공통 적용).
**배율**: HP = `min(1024, 600 × 배율)` (바닐라 `MAX_HEALTH` 상한 1024) · 공격력 = `14 × (1 + (배율−1) × 0.5)`.
**최종 페이즈**: HP ≤ 30% 진입 시 알림 + 패턴 간격 `×0.7` · 효과 범위 `×1.35`.

| 보스 | id | 바닐라 기반 | 보스바 | 핵심 패턴 3종 | 최종 페이즈 (HP ≤ 30%) | 전용 재료 (`item_model`) | 에고 무기 |
|---|---|---|---|---|---|---|---|
| **염화의 군주 이그니스** | `ignis` | `WITHER_SKELETON` | 빨강 | ① 장판 예고 후 **화염 파동** ② **용암 분출** 파티클/화염 장판 ③ **광역 화염** | 전신 발화(`setVisualFire`, 블록 불 없음) + 공격 범위 증가 | **염화의 핵** `ember_core` | 적염도 |
| **대지의 거신 기간토스** | `gigantos` | `IRON_GOLEM` | 노랑 | ① **지면 강타** 장판 예고 ② **암석 투척**(임시 FallingBlock · 착지 블록 설치 취소) ③ **지진파** 넉백 | 지형 붕괴 **파티클 연출만** + 공격 속도 증가 | **거신의 심장** `colossus_heart` | 진천 |
| **뇌신 라그나르** | `ragnar` | `VINDICATOR` | 파랑 | ① **연쇄 번개**(`strikeLightningEffect`) ② **장판 예고 낙뢰**(지형 화재 OFF) ③ **폭풍 소환** | 전장 다중 낙뢰 패턴 | **뇌신의 정수** `storm_essence` | 천뢰부 |
| **설원의 여왕 니베아** | `nivea` | `STRAY` | 흰색 | ① **얼음 창 투사체**(눈덩이 기반 · 적중 시 둔화) ② **빙결 지대** 예고 ③ **눈보라** 둔화 | 전장 빙결 **파티클/임시 효과만** + 광역 빙결(둔화) | **빙결의 결정** `frost_crystal` | 빙월궁 |

- **바이옴 매칭 가중치** (`field-boss.*`): `ignis`=네더/배드랜드/사막·용암 지대 · `gigantos`=산악/고지대/동굴 · `ragnar`=평원/고원(폭풍 ×2 · 천둥 ×3) · `nivea`=설원/빙하. 매칭 바이옴이 없으면 `fallback-random: true`면 랜덤 1종.
- **전용 재료**: PDC `roymc:mob_material = ember_core | colossus_heart | storm_essence | frost_crystal` · `item_model = roymc:<id>` (리소스팩 v2.3.0 아이콘). 보스 처치(필드/명령 소환 · `dropReward=true`) 시 1개 드랍(킬러가 있으면 RoyCore `grantItemsSafely`로 안전 지급). 탑 보스(`source=tower`)는 자체 드랍 없이 `RoyRPG`가 파티원 개인별 지급.

## 2. 필드 보스 스폰

- `field-boss.allowed-worlds: [Frontier]` · **`forbidden-worlds: [Homestead]`** — 금지 월드가 항상 우선(이중 방어선: 스폰 함수에서도 재검사). `Homestead`에는 **절대 스폰되지 않습니다**.
- 주기 타이머 `field-boss.interval-seconds: 3600` · 근처 반경 `nearby-radius: 64` 안에 허용 월드 플레이어가 있을 때만 · 동시 활성 상한 `max-active: 1` · 스폰 거리 `min-distance 24` ~ `max-distance 48` (지면·발/머리 통과 가능한 자리 탐색).
- 스폰 시 서버 전체 알림 + (좌표 힌트 ON이면) 좌표 안내 · 콘솔 로그.

## 3. 명령어

| 명령어 | 권한 | 요약 |
|---|---|---|
| `/roymob spawn <ignis\|gigantos\|ragnar\|nivea> [배율]` | `roymob.admin` (OP) | 보스 즉시 소환(배율 0.1~50, 기본 1.0) · 플레이어면 바라보는 곳 앞 8블록, 콘솔은 좌표 필요 시 API 사용 |
| `/roymob clear` | `roymob.admin` | 활성 보스 일괄 제거 |
| `/roymob list` | `roymob.admin` | 활성 보스 목록·좌표·체력 |
| `/roymob gui` | `roymob.admin` | OP용 보스 테스트 GUI(27칸 · 보스 4종 즉시 소환 · 일괄 제거 · 닫기) |
| `/roymob info` | `roymob.admin` | 버전·보스 4종·스펙·필드 설정·각성석 대체 스위치·재료 목록 |

## 4. config 핵심 키 (`roy-mob/config.yml`, `config-version: 1`)

| 키 | 기본값 | 의미 |
|---|---|---|
| `boss.base.*` | 600 / 14 / 8 / 0.7 / 0.28 / 2.6 / 48 | 동급 기본 스펙 (HP · 공격력 · 방어 · 넉백저항 · 이동속도 · 스케일 · 추적거리) |
| `multiplier-atk-factor` | `0.5` | 공격력 배율 계수 `1 + (배율−1)×factor` |
| `final-phase-hp-ratio` / `final-phase-interval-factor` / `final-radius-factor` | 0.30 / 0.7 / 1.35 | 최종 페이즈 진입 HP 비율 · 패턴 간격 · 범위 배율 |
| `bossbar.*` | enabled true · range 64 | 보스바 표시 |
| `patterns.*` | interval 70t · telegraph 30t · damage-multiplier 1.0 | 패턴 주기·예고 시간·피해 배율·반경/피해 수치 |
| `bosses.<id>.*` | entity · bar-color · material · biomes · name | 보스별 엔티티·보스바 색·재료 ID·바이옴·이름 |
| `materials.<materialId>.*` | material · model · name · lore | 전용 재료 4종 아이템 정의 (`model: roymc:ember_core` 등) |
| **`replace-awakening-stone`** | **`false`** | **기본 false = 기존 각성석과 병행**. `true`면 `RoyRPG` 강화 모루/`EgoService.enhance`에서 해당 무기의 전용 강화재료를 각성석 대신 소모 가능 |
| `field-boss.enabled` | `true` | 필드 보스 스폰 ON/OFF |
| `field-boss.interval-seconds` | `3600` | 스폰 주기(초) — 테스트 시 단축하거나 `/roymob spawn` |
| `field-boss.allowed-worlds` / `forbidden-worlds` | `[Frontier]` / `[Homestead]` | 허용/금지 월드 (금지 우선) |
| `field-boss.max-active` | `1` | 동시 활성 필드 보스 상한 (렉 방지) |
| `field-boss.nearby-radius` / `require-nearby-player` | 64 / true | 근처 플레이어가 있을 때만 |
| `field-boss.min-distance` / `max-distance` | 24 / 48 | 플레이어로부터 스폰 거리 |
| `field-boss.fallback-random` | `true` | 매칭 바이옴 없을 때 랜덤 1종 |
| `field-boss.storm-weight-multiplier` / `thunder-weight-multiplier` | 2.0 / 3.0 | 비/천둥 시 `ragnar` 가중치 배수 |
| `field-boss.multiplier` | `1.0` | 필드 보스 공통 배율 |
| `field-boss.announce` / `announce-coordinates` | true / true | 서버 전체 알림 · 좌표 힌트 |
| `messages.*` | MiniMessage | 모든 안내 문구 |

## 5. 공개 API — `com.roy.roymob.api.RoyMobApi`

Bukkit `ServicesManager`에 등록됩니다 (`Bukkit.getServicesManager().load(RoyMobApi.class)`).

- `version()` · `bossIds()` · `isBossId(id)`
- `spawnBoss(bossId, location, multiplier, source, dropReward)` → `UUID`(실패 null) · `removeBoss(uuid)` · `clearAll()` · `activeCount()` · `activeBosses()` · `isBossActive(uuid)`
- `createMaterial(bossId, amount)` · `isMaterial(item)` · `materialBossId(item)` · `materialIdForBoss(bossId)` · `materialPlainName(bossId)` · `bossPlainName(bossId)` · `materialForEgoWeapon(egoId)`
- `replaceAwakeningStone()` · `isEgoMaterial(item, egoId)` — RoyRPG 강화 모루가 사용
- `forcePattern(entityUuid, index)` · `forceFinalPhase(entityUuid)` — 자동 테스트용

엔티티 PDC: `roymc:mob_boss = <bossId>` · `roymc:mob_boss_uid` · `roymc:mob_source` · `roymc:mob_falling_block` · `roymc:mob_projectile` · 아이템 `roymc:mob_material`.

## 6. 자동 검증 요약 (Paper 26.3 build 278)

- **`T018Test`** (RoyCore 1.7.4 + RoyRPG 0.14.0 + RoyVisual 0.2.1 + RoyMob 0.1.0) **206/206 PASS** — 보스 4종 소환·동급 스펙 × 배율(HP 상한 1024 확인)·PDC·보스바 색/진행도/이름·패턴 3종×4 + 최종 페이즈(이그니스 `isVisualFire`, 화염 틱 0)·**지형 스냅샷(570~630 × 63~72) 0 diff · FIRE 0**·처치 재료 드랍(필드/명령) vs 탑 비드랍·`clearAll`·필드 가중치/폭풍 배수/바이옴 매칭 스폰/Homestead 차단/max-active·탑 5/10/15층 보스·파티 개인별 보상·10층 최초 1회 교환권·재도전 분기·`royrpg_tower_milestones`·인벤 가득 참 대기 보관→`/royrpg ego claim`·선택 교환권 GUI·OP 테스트 패널 36/44·전용 재료 대체 강화(false/true)·기존 기능 회귀.
- **`T018SoloMob`** (RoyMob 단독 — RoyCore·RoyRPG·RoyVisual 미설치) **18/18 PASS** — 단독 기동·소환·패턴 지형 무변경·최종 페이즈·처치 시 월드 드랍 폴백·콘솔 명령 3종.
- **`T018NoMob`** (RoyMob 미설치) **22/22 PASS** + 0.13.0 config 승계 **24/24 PASS** — RoyRPG 안전 폴백 확인.

## 7. 인게임 수동 확인 체크리스트

- [ ] `/roymob gui` → 4종 소환 버튼으로 각 보스 등장·보스바 색(빨/노랑/파랑/흰)·이름 확인, `clear`로 일괄 제거
- [ ] 각 보스와 전투: 장판 예고 후 패턴 발동, HP 30% 이하에서 최종 페이즈 메시지·연출(불/번개/얼음), **주변 블록·불 변화 0**
- [ ] 처치 시 전용 재료(염화의 핵/거신의 심장/뇌신의 정수/빙결의 결정) 드랍 + 리소스팩 v2.3.0 아이콘 표시
- [ ] Frontier에서 필드 보스 알림·좌표 힌트 확인, `Homestead`에서는 절대 스폰되지 않음
- [ ] 무한의 탑 5·10·15층 보스(4종 랜덤) 클리어 → 파티원 각자 각성석+전용 재료, 10층 최초 1회만 선택 교환권 → 우클릭 GUI에서 무기 1자루 교환
