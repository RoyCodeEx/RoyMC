# roy-mob — RoyMob 0.2.1 (Paper 26.3 / Java 25)

`RoyMC` 모노레포의 4차 모듈입니다. **필드 보스 4종**(염화의 군주 이그니스 · 대지의 거신 기간토스 · 뇌신 라그나르 · 설원의 여왕 니베아)과 **전용 강화재료 4종**, **Frontier 바이옴 가중치 필드 스폰**, `RoyRPG` 무한의 탑 5/10층 연동용 공개 API(`RoyMobApi`)를 담당합니다.

| 항목 | 내용 |
|---|---|
| 모듈 이름 | `roy-mob` (Gradle 프로젝트 `:roy-mob`) |
| 플러그인 이름 (`plugin.yml` `name`) | **RoyMob** |
| 현재 버전 | **0.2.1** (`roy-mob/build.gradle.kts` → `plugin.yml`의 `${version}` 치환) |
| 의존 | `compileOnly(project(":roy-core"))` · `plugin.yml` `softdepend: [RoyCore, RoyRPG, RoyVisual]` (하드 의존 없음 — 단독 기동 가능) |
| 서버 설치 | `plugins/`에 `RoyMob-0.2.1.jar` (+ `RoyCore-1.7.5.jar` · `RoyRPG-0.14.2.jar` · `RoyVisual-0.2.1.jar` · 리소스팩 `v2.4.2`) |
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

## 2. 보스 외형 — 전용 왕관/투구 · 염색 갑옷 · 전용 무기 + 상시 오라 (0.2.0)

보스를 소환하면 전용 외형 장비를 자동 장착하고 종류별 오라 파티클을 상시 방출합니다(클라이언트 모드 없이 `item_model`·파티클만 사용하는 **외형 1단계** — 관절형 `ItemDisplay` 3D 모델은 보류). **장비 슬롯 드랍 확률은 모두 `0.0f`** 이고 사망 드랍 목록에서도 한 번 더 걷어내므로 죽여도 장비가 떨어지지 않습니다. 장비 아이템의 `attribute_modifiers` 는 비워 두어 **보스 스펙(공격력 14·방어 8·HP 600)은 그대로**입니다.

| 보스 | 머리 | 갑옷 (염색 가죽) | 무기 (`item_model` 재사용) | 상시 오라 (기본 0.5초 간격) |
|---|---|---|---|---|
| `ignis` (WITHER_SKELETON · HumanoidMobRenderer) | `roymc:boss_crown_ignis` **염화의 왕관** — 머리 슬롯(CustomHeadLayer) | 상의 `#4A1010` · 하의 `#390C0C` · 부츠 `#2C0808` 적흑색 | `NETHERITE_SWORD` + `roymc:ego_sword_01_t2` **불타는 대검**(글로우) | `FLAME` + `LAVA` + `LARGE_SMOKE` |
| `gigantos` (IRON_GOLEM · IronGolemRenderer) | `roymc:boss_helm_gigantos` **거신의 투구** — **ItemDisplay 1개**를 머리 꼭대기에 부착(매 틱 추적 · 사망/제거 시 100% 삭제) | 없음 (IRON_GOLEM 렌더러에 갑옷 레이어 없음) | 없음 | 흙빛/금빛 `DUST`(`#D6B25E`·`#8B6B3B`) + `BLOCK`(COARSE_DIRT) 먼지 링 |
| `ragnar` (VINDICATOR · IllagerRenderer) | `roymc:boss_crown_ragnar` **뇌신의 관** — 머리 슬롯 | 상의 `#1D3B60` · 하의 `#17304E` · 부츠 `#122640` 남청 (장착은 되지만 바닐라 일리저 렌더러는 갑옷 레이어를 그리지 않음) | `NETHERITE_AXE` + `roymc:ego_thunder_axe_01_t2` **뇌전의 도끼**(글로우) | `ELECTRIC_SPARK` + 청백 `DUST`(`#7CE8FF`) |
| `nivea` (STRAY · HumanoidMobRenderer) | `roymc:boss_crown_nivea` **설원의 왕관** — 머리 슬롯 | 상의 `#D9F0FD` · 하의 `#C2E6FA` · 부츠 `#ABDAF4` 빙청색(**글로우**) | `BOW` + `roymc:ego_frost_bow_01_t2` **서리 활**(글로우) | `SNOWFLAKE` + `END_ROD` |

- **머리 착용 방식**: `ignis`·`ragnar`·`nivea` 는 리소스팩 모델의 `display.head` 로 머리 위에 얹힙니다. 값은 Minecraft 26.3 `CustomHeadLayer` 소스로 계산했습니다 — `translate(0,-0.25+yOffset,0)` → `rotateY(180)` → `scale(0.625,-0.625,-0.625)` 뒤 `ItemTransform.apply(head)`(translation/16 → Rx·Ry·Rz → scale → translate(-0.5)) 순서이므로, `display.head` `translation [0,11.2,-1.5]` · `scale [1.1,1.1,1.1]` = 머리 중심에서 `(0, -11.0, -0.94)px`(머리 꼭대기 -8px 위에 2.5px 물림)에 10.9px 폭으로 앉습니다(등급·보스 스케일 2.6은 머리 파트와 함께 자동 확대). 모델은 `parent: minecraft:item/generated`, `display.fixed` 는 항등(ItemDisplay 용).
- **기간토스 투구 부착 방식**: `IRON_GOLEM` 의 `IronGolemRenderer` 에는 `CustomHeadLayer`·`HumanoidArmorLayer` 가 없어 머리 슬롯에 넣어도 보이지 않습니다(일리저와 같은 이유). 그래서 `ItemDisplay` 1개를 소환해 `ItemDisplayTransform.FIXED` · `billboard FIXED` · 변환 스케일 `1.6`(투구 가시 폭 1.22블록 ≈ 기간토스 머리 폭 1.3블록)으로 **보스 바운딩박스(스케일 2.6 반영)의 머리 꼭대기 `maxY - vertical-offset + scale/2`** 로 매 틱 텔레포트하며 보스 yaw 를 따라갑니다. `visual.gigantos.helm-display.{scale,vertical-offset,forward-offset}` 로 인게임 미세 조정이 가능하고, 보스 사망·`clear`·`removeBoss`·서버 종료 시 100% 제거됩니다(`setPersistent(false)` — 재시작 유령 없음).
- **장비 식별 PDC**: 모든 외형 장비 아이템에 `roymc:mob_equip = <bossId>:<head|chest|legs|feet|hand>` — `BossListener` 가 `EntityDeathEvent`(MONITOR)에서 이 표식이 붙은 드랍을 제거합니다(드랍 확률 0 + 이중 방어). 기간토스 투구 `ItemDisplay` 엔티티에는 `roymc:mob_equip_display = gigantos`.
- **오라**: `visual.aura.enabled`(기본 true) · `visual.aura.interval-ticks`(기본 10틱 = 0.5초, 1~200). `BossVisualService` 1틱 태스크가 ItemDisplay 추적과 오라 펄스를 맡고, 활성 보스가 없으면 즉시 반환하며 보스가 사라지면 펄스도 멈춥니다(잔여 태스크·엔티티 누수 0). 오라·장비 모두 순수 파티클·`item_model` 만 사용합니다(블록 변경·화재 없음).
- **진단 API(테스트용)**: `RoyMobPlugin.bossManager().visuals()` → `visualCount()` · `trackedDisplayCount()` · `trackedDisplays(bossId)` · `auraPulses(type)` · `auraParticleCalls(type)`.

## 2-1. 보스 위치 표시 — 빨간 발광 윤곽선 · 붉은 수직 빛기둥 · 보스바 거리 (0.2.1)

멀리서 보스가 잘 안 보여 위치를 찾기 어렵다는 피드백으로 0.2.1에서 3가지를 추가했습니다. **순수 파티클·팀 색·보스바만 사용**하며 지형 변경·화재는 0건입니다.

| 항목 | 내용 |
|---|---|
| 빨간 발광 윤곽선 | 스폰 시 메인 스코어보드의 전용 팀 **`roymob_boss_red`**(`visual.highlight.color`로 색 변경 · 예 `GOLD` → `roymob_boss_gold` · 팀 이름 ≤16자)에 보스 엔티티 UUID를 등록하고 `setGlowing(true)`. 팀 색이 윤곽선 색이 됩니다. **사망·`removeBoss`·`clearAll`·무효화·서버 종료 시 팀 엔트리를 100% 제거**하고 기동 시 이전 잔여 `roymob_boss_*` 엔트리를 청소합니다. `visual.equipment`와 무관하게 동작. |
| 붉은 수직 빛기둥 | `visual.highlight.interval-ticks`(기본 **20틱 = 1초**)마다 보스 발밑 **+2 ~ +10블록**을 0.5블록 간격(17지점)으로 **`DUST` rgb(255,45,45)**(size 1.6 · count 2) 수직 빔을 띄웁니다. `BossVisualService`의 기존 1틱 태스크를 재사용합니다. |
| 보스바 거리 표시 | 보스바를 **플레이어별 개별 `BossBar`**로 바꿔 제목 끝에 그 플레이어와의 거리를 붙입니다 — 예: `🔥 염화의 군주 이그니스 [42m]`. `boss.bossbar.range`(64) 안에서만 표시, 범위 밖은 `hideBossBar` 후 제거, 접속 종료 시 정리(재접속하면 새로 표시). `visual.bossbar.show-distance: false`면 기존처럼 이름만 표시. |
| 설정 키 | `visual.highlight.glowing: true` · `visual.highlight.color: RED` · `visual.highlight.pillar-enabled: true` · `visual.highlight.interval-ticks: 20` · `visual.bossbar.show-distance: true` · `visual.bossbar.distance-format: " <white>[{distance}m]</white>"` |
| 진단 API | `visuals().isGlowing(bossId)` · `glowTeamOf(bossId)` · `glowingBossCount()` · `highlightPillarPulses()` · `highlightPillarParticleCalls()` · `highlightGlowApplied()` · `bossManager().viewerBossBarTitle(bossId, viewerId)` · `bossBarViewerCount(bossId)` · `updateViewers(boss, candidates)` |

## 3. 필드 보스 스폰

- `field-boss.allowed-worlds: [Frontier]` · **`forbidden-worlds: [Homestead]`** — 금지 월드가 항상 우선(이중 방어선: 스폰 함수에서도 재검사). `Homestead`에는 **절대 스폰되지 않습니다**.
- 주기 타이머 `field-boss.interval-seconds: 3600` · 근처 반경 `nearby-radius: 64` 안에 허용 월드 플레이어가 있을 때만 · 동시 활성 상한 `max-active: 1` · 스폰 거리 `min-distance 24` ~ `max-distance 48` (지면·발/머리 통과 가능한 자리 탐색).
- 스폰 시 서버 전체 알림 + (좌표 힌트 ON이면) 좌표 안내 · 콘솔 로그.

## 4. 명령어

| 명령어 | 권한 | 요약 |
|---|---|---|
| `/roymob spawn <ignis\|gigantos\|ragnar\|nivea> [배율]` | `roymob.admin` (OP) | 보스 즉시 소환(배율 0.1~50, 기본 1.0) · 플레이어면 바라보는 곳 앞 8블록, 콘솔은 좌표 필요 시 API 사용 |
| `/roymob clear` | `roymob.admin` | 활성 보스 일괄 제거 |
| `/roymob list` | `roymob.admin` | 활성 보스 목록·좌표·체력 |
| `/roymob gui` | `roymob.admin` | OP용 보스 테스트 GUI(27칸 · 보스 4종 즉시 소환 · 일괄 제거 · 닫기) |
| `/roymob info` | `roymob.admin` | 버전·보스 4종·스펙·필드 설정·각성석 대체 스위치·재료 목록 |

## 5. config 핵심 키 (`roy-mob/config.yml`, `config-version: 3` — 0.2.0 config-version 2 는 `config-v0.2.0.bak.yml`, 0.1.0 config-version 1 은 `config-v0.1.0.bak.yml` 자동 백업 후 교체)

| 키 | 기본값 | 의미 |
|---|---|---|
| `boss.base.*` | 600 / 14 / 8 / 0.7 / 0.28 / 2.6 / 48 | 동급 기본 스펙 (HP · 공격력 · 방어 · 넉백저항 · 이동속도 · 스케일 · 추적거리) |
| `multiplier-atk-factor` | `0.5` | 공격력 배율 계수 `1 + (배율−1)×factor` |
| `final-phase-hp-ratio` / `final-phase-interval-factor` / `final-radius-factor` | 0.30 / 0.7 / 1.35 | 최종 페이즈 진입 HP 비율 · 패턴 간격 · 범위 배율 |
| `bossbar.*` | enabled true · range 64 | 보스바 표시 |
| `patterns.*` | interval 70t · telegraph 30t · damage-multiplier 1.0 | 패턴 주기·예고 시간·피해 배율·반경/피해 수치 |
| `bosses.<id>.*` | entity · bar-color · material · biomes · name | 보스별 엔티티·보스바 색·재료 ID·바이옴·이름 |
| `materials.<materialId>.*` | material · model · name · lore | 전용 재료 4종 아이템 정의 (`model: roymc:ember_core` 등) |
| **`replace-awakening-stone`** | **`false`** | **하위 호환 유지**. `RoyRPG 0.14.1` 기본 `ego.enhance.material-mode: tier-split` 에서는 이 스위치를 무시하고 1~3강=각성석 전용 · 4~5강=해당 무기의 전용 강화재료 전용으로 동작합니다. RoyRPG config 를 `legacy` 로 둔 경우에만 0.14.0 이전처럼 `true`면 강화 모루/`EgoService.enhance`에서 전용 강화재료를 각성석 대신 소모 가능 |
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
| `visual.equipment.enabled` | `true` | 보스 소환 시 전용 왕관/투구·염색 갑옷·무기 자동 장착 (false 면 외형 장비 미적용 · 오라는 그대로) |
| `visual.aura.enabled` / `visual.aura.interval-ticks` | true / 10 | 상시 오라 파티클 ON/OFF · 펄스 간격(틱 · 1~200) |
| **`visual.highlight.glowing` / `color`** | `true` / `RED` | **(0.2.1)** 보스 전용 팀 색 발광 윤곽선(`roymob_boss_<색코드>` · RED → `roymob_boss_red` · NamedTextColor 이름) |
| **`visual.highlight.pillar-enabled` / `interval-ticks`** | `true` / `20` | **(0.2.1)** 붉은 수직 빛기둥 DUST(rgb 255,45,45) 발밑+2~10블록 · 간격 틱(1~200) |
| **`visual.bossbar.show-distance` / `distance-format`** | `true` / `" <white>[{distance}m]</white>"` | **(0.2.1)** 플레이어별 보스바 제목 거리 접미사 (`{distance}` = 반올림 미터) |
| `visual.gigantos.helm-display.scale` / `vertical-offset` / `forward-offset` | 1.6 / 0.25 / 0.0 | 기간토스 투구 ItemDisplay 미세 조정 (`vertical-offset` 양수 = 머리 안쪽으로 겹침 · `scale` 0.2~4.0) |

## 6. 공개 API — `com.roy.roymob.api.RoyMobApi`

Bukkit `ServicesManager`에 등록됩니다 (`Bukkit.getServicesManager().load(RoyMobApi.class)`).

- `version()` · `bossIds()` · `isBossId(id)`
- `spawnBoss(bossId, location, multiplier, source, dropReward)` → `UUID`(실패 null) · `removeBoss(uuid)` · `clearAll()` · `activeCount()` · `activeBosses()` · `isBossActive(uuid)`
- `createMaterial(bossId, amount)` · `isMaterial(item)` · `materialBossId(item)` · `materialIdForBoss(bossId)` · `materialPlainName(bossId)` · `bossPlainName(bossId)` · `materialForEgoWeapon(egoId)`
- `replaceAwakeningStone()` · `isEgoMaterial(item, egoId)` — RoyRPG 강화 모루가 사용
- `forcePattern(entityUuid, index)` · `forceFinalPhase(entityUuid)` — 자동 테스트용

엔티티 PDC: `roymc:mob_boss = <bossId>` · `roymc:mob_boss_uid` · `roymc:mob_source` · `roymc:mob_falling_block` · `roymc:mob_projectile` · `roymc:mob_equip_display` · 아이템 `roymc:mob_material` · `roymc:mob_equip`.

## 7. 자동 검증 요약 (Paper 26.3 build 278)

- **`T021Test`** (RoyCore 1.7.5 + RoyRPG 0.14.2 + RoyVisual 0.2.1 + RoyMob 0.2.1) **135/135 PASS** — 0.2.1 위치 표시 검증: 기본값(`glowing true · color RED · pillar true · interval 20 · show-distance true`) · 4종 소환 시 `roymob_boss_red`(RED) 등록 + `isGlowing()` + 팀 엔트리 · 빛기둥 펄스·호출 수(펄스×17) · 플레이어별 보스바 거리(`[20m]`→`[30m]`→범위 밖 숨김→접속 종료 정리) · 사망/`removeBoss`/`clearAll` 팀 정리 · config 게이트(색 GOLD · 빛기둥 OFF · 거리 OFF → 복구) · 지형 0 diff·FIRE 0·잔여 ItemDisplay 0 (같은 실행에서 RoyCore 1.7.5·RoyRPG 0.14.2 검증 포함).
- **`T021OldCfg`** (0.2.0 config-version 2 승계) **19/19 PASS** — `config-v0.2.0.bak.yml` 원본 바이트 동일 백업 + config-version 3 기본 config + 새 키·접근자 확인.
- **`T019Test` 회귀** (0.2.1 jar) **80/85 PASS** — 실패 5건은 0.2.0 고정 버전·config-version 단정뿐(외형 장비·오라·드랍 0·지형 회귀 0).

- **`T019Test`** (RoyCore 1.7.4 + RoyRPG 0.14.0 + RoyVisual 0.2.1 + RoyMob 0.2.0) **85/85 PASS** — 0.2.0 보스 외형·오라 검증: 버전·`config-version 2`·visual 기본값 / 4종 소환 시 ignis·ragnar·nivea 머리 왕관(`item_model`·PDC·`display` 슬롯·드랍확률 0.0f)·염색 가죽 3부위 색·전용 무기(재질·`item_model`·글로우)·nivea 갑옷 글로우·gigantos 장비 슬롯 비움+`ItemDisplay` 1개(FIXED·billboard·scale 1.6·비영속·머리 위치·PDC) / **장비 장착 후에도 ARMOR 8.0 · ATTACK_DAMAGE 14.0 · HP 600 불변**(base=value) / gigantos 텔레포트 후 3틱 내 ItemDisplay 추적·yaw 일치 / 오라 4종 펄스·파티클 호출 수(26틱 ≥2펄스) / **4종 처치 시 드랍 목록·바닥 아이템에 외형 장비 0**(재료 1개는 정상 드랍) + 추적 ItemDisplay·시각 상태 100% 정리 / 처치 후 26틱 오라 0 / `removeBoss`·`clearAll` 즉시 정리 / `reloadConfig` 로 `visual.equipment`·`visual.aura` OFF → 장비·ItemDisplay·오라 0, 복구 후 다시 착용 / **지형 스냅샷 0 diff · FIRE 0 · FallingBlock 0 · 잔여 ItemDisplay 0** / tower 소스 처치(재료·장비 모두 0) 및 API 회귀.
- **`T018Test` 회귀** (같은 서버 · 0.2.0 jar) **203/206 PASS** — 유일한 3건은 0.1.0 고정 단정(`RoyMob 0.1.0` · `config-version 1` · `api.version() 0.1.0`)뿐이고, 기능 206개 항목 중 기존 203개는 그대로 PASS(예외 0건).
- **`T018SoloMob` 회귀** (RoyMob 단독 — RoyCore·RoyRPG·RoyVisual 미설치) **15/18 PASS** — 실패 3건은 같은 버전·`config-version` 단정뿐, 단독 기동·소환·패턴 지형 무변경·처치 드랍·콘솔 명령은 모두 PASS.
- **구버전 config 승계**: `config-version: 1`(0.1.0) 파일로 기동 → `config-v0.1.0.bak.yml` 바이트 동일 백업 + `config-version: 2` 기본 config 생성 + 기동 로그 `외형 장비=ON / 오라=ON(10t)` 확인.

## 8. 인게임 수동 확인 체크리스트

- [ ] `/roymob gui` → 4종 소환 버튼으로 각 보스 등장·보스바 색(빨/노랑/파랑/흰)·이름 확인, `clear`로 일괄 제거
- [ ] 각 보스와 전투: 장판 예고 후 패턴 발동, HP 30% 이하에서 최종 페이즈 메시지·연출(불/번개/얼음), **주변 블록·불 변화 0**
- [ ] 처치 시 전용 재료(염화의 핵/거신의 심장/뇌신의 정수/빙결의 결정) 드랍 + 리소스팩 v2.4.0 아이콘 표시
- [ ] (0.2.0) 4종 소환 시 외형: ignis 불꽃 왕관·적흑 가죽·불타는 대검 / gigantos 머리 위 금빛 균열 투구가 따라다님 / ragnar 번개 관·뇌전 도끼 / nivea 얼음 티아라·빙청 글로우 가죽·서리 활 + 상시 오라 파티클
- [ ] (0.2.0) 보스를 죽여도 왕관·투구·갑옷·무기가 **드랍되지 않음**(재료 1개만 드랍) · `clear` 후 머리 위 투구 ItemDisplay 가 즉시 사라짐
- [ ] (0.2.0) 기간토스 투구가 머리에서 떠 보이거나 파묻히면 `config.yml` 의 `visual.gigantos.helm-display.scale / vertical-offset / forward-offset` 만 조정
- [ ] (0.2.1) 보스가 빨간 발광 윤곽선으로 빛나는지(팀 색 RED · 4종 모두) · 머리 위로 붉은 수직 빛기둥이 1초마다 보이는지 · 보스바 제목에 내 위치 기준 `[42m]`처럼 거리가 내 거리에 맞게 바뀌는지(64블록 밖에서는 보스바 사라짐)
- [ ] (0.2.1) 보스를 죽이거나 `/roymob clear` 후 남은 보스 외에는 발광이 사라지는지 · 색·끄기는 `visual.highlight.*`·`visual.bossbar.show-distance`만 조정
- [ ] Frontier에서 필드 보스 알림·좌표 힌트 확인, `Homestead`에서는 절대 스폰되지 않음
- [ ] 무한의 탑 5·10·15층 보스(4종 랜덤) 클리어 → 파티원 각자 각성석+전용 재료, 10층 최초 1회만 선택 교환권 → 우클릭 GUI에서 무기 1자루 교환
