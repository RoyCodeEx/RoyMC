# roy-mob — RoyMob 0.3.1 (Paper 26.3 / Java 25)

`RoyMC` 모노레포의 4차 모듈입니다. **필드 보스 4종**(염화의 군주 이그니스 · 대지의 거신 기간토스 · 뇌신 라그나르 · 설원의 여왕 니베아)과 **전용 강화재료 4종**, **Frontier 바이옴 가중치 필드 스폰**, `RoyRPG` 무한의 탑 5/10층 연동용 공개 API(`RoyMobApi`)를 담당합니다.

| 항목 | 내용 |
|---|---|
| 모듈 이름 | `roy-mob` (Gradle 프로젝트 `:roy-mob`) |
| 플러그인 이름 (`plugin.yml` `name`) | **RoyMob** |
| 현재 버전 | **0.3.1** (`roy-mob/build.gradle.kts` → `plugin.yml`의 `${version}` 치환) |
| 의존 | `compileOnly(project(":roy-core"))` · `plugin.yml` `softdepend: [RoyCore, RoyRPG, RoyVisual]` (하드 의존 없음 — 단독 기동 가능) |
| 서버 설치 | `plugins/`에 `RoyMob-0.3.1.jar` (+ `RoyCore-1.7.5.jar` · `RoyRPG-0.15.0.jar` · `RoyVisual-0.2.1.jar` · 리소스팩 `v2.6.0`) |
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

## 2-2. 보스 리쉬 · 처치 보상 안내 · 밸런스 (0.2.2)

| 항목 | 내용 |
|---|---|
| 보스 리쉬 (`boss.leash.*`) | 스폰 지점(`origin`)에서 **48블록(3D) 이상 이탈**했거나 마지막 피해/공격 후 **15초 이상 비전투**면 **초당 최대 체력의 5%씩 서서히 회복**(풀피 즉시 회복 아님 · 최대 체력 상한 · 10틱 주기 누적 계산 · 지형 파괴/위험한 텔레포트 없음). 회복 시작 시 근처 48블록 플레이어에게 **1회 채팅 안내**(`⚠ {boss}가 전장을 벗어나 체력을 회복합니다!`) + 회복 중 1초마다 **액션바**(`⚠ {boss} 체력 회복 중 (N%)`) + 사운드. **중복 스팸 방지**(리쉬 회차당 안내 1회 · 리쉬 해제 시 초기화). `return-home: false` 기본(켜면 스폰 지점 주변 안전한 자리로만 조용히 복귀). **`exclude-sources: [tower]`** — 무한의 탑 보스(`source=tower`)는 리쉬 비활성(정상 탑 전투 보호). `command`·`field` 스폰에 적용. |
| 처치 보상 방식 (`drop.mode`) | `inventory`(기본) = 인벤토리 직행(RoyCore 설치 시 `grantItemsSafely` → 인벤 가득 차면 대기 보관함 폴백 · `/royrpg ego claim`) / `ground` = 보스 위치 바닥 드롭. **어느 방식이든 채팅 안내 + 사운드/반짝임**: 인벤토리 `🎁 보상 획득: {재료} x{수량} (인벤토리)` · 대기 보관함 `📦 인벤토리가 가득 차 {재료} x{수량}이(가) 대기 보관함에 보관되었습니다!` · 바닥 `🎁 보스 재료가 바닥에 떨어졌습니다: {재료} x{수량} (x, y, z)`. 재료 이름은 장식 이모지를 뺀 순수 이름(`뇌신의 정수` 등). |
| `killer == null` 대비 | 마지막 플레이어 공격자(`lastDamager` · `BossListener.onBossEntityDamage`에서 기록)에게 지급, 그것도 없으면 **바닥 드롭(유실 0)**. |
| PDC 기반 보상 복원 | `active` 맵이 비워진 뒤(청크 언로드·재시작·리로드) 보스를 처치해도 엔티티 PDC(`roymc:mob_boss` · 별칭 `roymc:mob_boss_id` · `roymc:mob_source` · `roymc:drop_reward` `"1"/"0"`)로 `BossType`·보상 여부를 복원해 **보상 지급 + 처치 알림 100% 실행**. `drop_reward=0`(탑 보스)은 보상 없음. |
| 밸런스 (0.2.2 기본값) | 기본 스펙(HP 600 · ATK 14 · ARMOR 8 · scale 2.6) 유지 · **패턴 주기 `70 → 46`틱**(약 34% 단축 — 스킬을 더 자주) · **패턴 피해 25~33% 상향**: flame-wave 8→10.5 · eruption 5→6.5 · inferno 10→13 · ground-slam 10→13 · rock-throw/quake/chain-lightning 7→9 · thunder-field 9→12 · storm 4→5 · ice-spear 6→8 · freeze-zone 5→6.5 · blizzard 3→4. |
| API 추가 | `RoyMobApi.isBossBarVisibleTo(UUID playerUuid)` · `hasActiveBossBarFor(Player player)` — RoyRPG `XpBossBarService`가 보스전 중 경험치 보스바를 숨기고 보스바가 사라지면 복귀시킬 때 사용. `BossManager` 진단: `isLeashing` · `leashDistance` · `leashHealed` · `isLeashAnnounced` · `leashAnnounceCount` · `debugSetLastCombatTick`. |

## 2-3. 진(眞) 보스 시스템 (0.3.0)

Roy님 확정 스펙 — 일반 보스(`tier=normal`)는 기존 그대로 두고, **진(眞) 보스(`tier=true` · 표시명 `[진] …`)** 를 추가했습니다. RoyCore 1.7.5 · RoyVisual 0.2.1 · 리소스팩 v2.5.0 무변경.

| 항목 | 내용 |
|---|---|
| 스펙 (`true-boss.*`) | **HP 1024**(바닐라 상한) · **공격력 24.0** · **방어 14.0** · **SCALE 3.0** · 넉백저항/이동속도/추적거리는 `boss.base` 사용(모두 설정 가능). 배율 적용: HP `1024×배율`(1024 클램프) · 공격력 `24×(1+(배율−1)×0.5)`. |
| 패턴 | **주기 34틱**(일반 46틱) · **피해 ×1.35**(`true-boss.pattern-damage-multiplier`). 최종 페이즈(HP ≤ 30%) 주기 감소는 동일. 지형 파괴/화재 0 유지. |
| 외형 | **DARK_PURPLE 발광 팀 `roymob_boss_dpur`** · **보라 보스바(PURPLE)** · **보라 빛기둥 `#9B30FF`** · **2배 오라**(기존 속성 파티클 count ×2 + `DRAGON_BREATH` 12 + `WITCH` 10 — ignis 18→58/펄스 · 4종 모두 정확히 2배 이상). 이름/보스바 제목은 `bosses.<id>.true-name` · `true-bar-title`(기본 `[진] <이름>`). |
| 필드 승격 | `field-boss.true-boss-chance: 0.15` — 필드 보스가 15% 확률로 진(眞) 보스로 승격 + **서버 전체 특별 경고 알림**(`field-true-boss-spawn` · `💜 [진] 진(眞) 보스 출현!!` + 위더 소환 사운드). |
| 확정 드랍 | 처치 시 **짝꿍 0강 에고 무기 1자루 확정** — `ignis→[에고] 적염도` · `gigantos→[에고] 진천` · `ragnar→[에고] 천뢰부` · `nivea→[에고] 빙월궁`(미귀속 0강 · `RoyRPG 0.14.4+` `EgoRewardApi` 경유) + 전용 재료 1개. 인벤토리 → 대기 보관함 폴백 → 바닥 드롭 순, **별도 획득 채팅 알림 100%**(`💜 진(眞) 보스 보상 획득: [에고] 적염도 (0강 에고 무기 · 인벤토리)`). PDC `roymc:mob_tier` 저장으로 `active` 맵이 비어도(청크 언로드·재시작·리로드) 복원 지급. `dropReward=false`(탑 보스)면 자체 지급 없음. RoyRPG 미설치·구버전이면 전용 재료만 지급(예외 0). |
| 일반 보스 각성석 | `boss.normal-awakening-stone-chance: 0.25` — 일반 보스(`dropReward=true`) 처치 시 25% 확률로 에고 각성석 1개 추가 지급 + `✨ 보상 획득: 각성석 x1 (인벤토리)` 계열 메시지. 진(眞) 보스는 확률 각성석 없음. |
| 전설 방어구 확률 드랍 (0.3.1) | `true-boss.legendary-armor-drop-chance: 0.35` — 처치 시 35% 확률로 해당 보스 테마 전설 방어구 완제품 1부위(랜덤)를 `EgoRewardApi.createLegendaryArmor(bossId, "random")`(RoyRPG 0.15.0+) 로 만들어 인벤→대기 보관함→바닥 순으로 지급 + 별도 채팅 알림 `🛡️ 진(眞) 보스 전설 방어구 획득: {armor}` · RoyRPG 미설치·구버전이면 안전 스킵 · 일반 보스·탑(`dropReward=false`)은 없음 |
| 진단 API | `api.bossTier(uuid)` · `api.bossPlainName(id, trueBoss)` · `visuals().auraParticleAmount(type, trueBoss)` · `highlightTruePillarPulses()` · `isTrueBossVisual(uuid)` · `bossManager().tierOf(uuid)` · `fieldBossService().rollTrueBoss()` · `setRewardRoll`/`setTrueBossRoll`(검증용). |

## 2-4. 진(眞) 보스 전설 방어구 확률 드랍 (0.3.1)

- **확률**: `true-boss.legendary-armor-drop-chance: 0.35`(0이면 비활성 · 0~1 · 자동 검증용 `BossManager.setRewardRoll`). 진(眞) 보스(`tier=true` · `dropReward=true`) 처치 시 **에고 무기·전용 재료와 별개로** 1회 굴려 적중하면 전설 방어구 완제품 1부위를 추가 지급합니다.
- **테마**: `ignis→염화의 갑옷(flame)` · `gigantos→거신의 갑옷(earth)` · `ragnar→뇌신의 갑옷(storm)` · `nivea→설원의 갑옷(frost)` — 부위는 4종(투구·흉갑·레깅스·부츠) 중 균등 랜덤.
- **연동**: `EgoRewardApi.createLegendaryArmor(bossId, "random")` · `legendaryArmorPlainName(item)`(RoyRPG 0.15.0+ 구현). RoyRPG 0.14.4 이하(메서드 없음 → `LinkageError`)·미설치면 예외 없이 조용히 건너뜁니다(에고 무기·재료는 그대로 지급).
- **지급 경로**: 기존 `grantRewardItem` 재사용 — 인벤토리(가득 차면 RoyCore 대기 보관함 `/royrpg ego claim`) → 바닥 드롭(유실 0). 별도 획득 알림 `true-boss-armor-received` / `true-boss-armor-pending` / `true-boss-armor-ground` + 레벨업/토스트 사운드.
- **config**: `config-version 6`(0.3.0 config는 `config-v0.3.0.bak.yml` 자동 백업) · 새 메시지 3종. DB 없음.

## 3. 필드 보스 스폰

- `field-boss.allowed-worlds: [Frontier]` · **`forbidden-worlds: [Homestead]`** — 금지 월드가 항상 우선(이중 방어선: 스폰 함수에서도 재검사). `Homestead`에는 **절대 스폰되지 않습니다**.
- 주기 타이머 `field-boss.interval-seconds: 3600` · 근처 반경 `nearby-radius: 64` 안에 허용 월드 플레이어가 있을 때만 · 동시 활성 상한 `max-active: 1` · 스폰 거리 `min-distance 24` ~ `max-distance 48` (지면·발/머리 통과 가능한 자리 탐색).
- 스폰 시 서버 전체 알림 + (좌표 힌트 ON이면) 좌표 안내 · 콘솔 로그.

## 4. 명령어

| 명령어 | 권한 | 요약 |
|---|---|---|
| `/roymob spawn <ignis\|gigantos\|ragnar\|nivea> [배율] [true\|normal]` | `roymob.admin` (OP) | 보스 즉시 소환(배율 0.1~50, 기본 1.0 · 0.3.0 등급 선택 `true`=진(眞) 보스, 기본 normal · 기존 2인자 하위 호환) · 플레이어면 바라보는 곳 앞 8블록 |
| `/roymob clear` | `roymob.admin` | 활성 보스 일괄 제거 |
| `/roymob list` | `roymob.admin` | 활성 보스 목록·좌표·체력 |
| `/roymob gui` | `roymob.admin` | OP용 보스 테스트 GUI(0.3.0: 36칸 · 일반 보스 4종 `[10..13]` + **진(眞) 보스 4종 `[19..22]`** 즉시 소환 · 일괄 제거 · 닫기) |
| `/roymob info` | `roymob.admin` | 버전·보스 4종·스펙·필드 설정·각성석 대체 스위치·재료 목록 |

## 5. config 핵심 키 (`roy-mob/config.yml`, `config-version: 6` — 0.3.0 config-version 5 는 `config-v0.3.0.bak.yml`, 0.2.2 config-version 4 는 `config-v0.2.2.bak.yml`, 0.2.1 config-version 3 은 `config-v0.2.1.bak.yml`, 0.2.0 config-version 2 는 `config-v0.2.0.bak.yml`, 0.1.0 config-version 1 은 `config-v0.1.0.bak.yml` 자동 백업 후 교체)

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
| **`boss.leash.enabled`** | `true` | **(0.2.2)** 보스 리쉬 ON/OFF |
| **`boss.leash.max-distance` / `out-of-combat-seconds` / `heal-percent-per-second`** | 48.0 / 15 / 5.0 | **(0.2.2)** 이탈 거리(3D) · 비전투 경과(초 · 0이면 비활성) · 초당 최대 체력 회복 % |
| **`boss.leash.return-home` / `announce-leash` / `exclude-sources`** | false / true / `[tower]` | **(0.2.2)** 안전 복귀(기본 off) · 1회 안내 · 리쉬 제외 소환 출처(탑 보스 비활성) |
| **`drop.mode`** | `inventory` | **(0.2.2)** 처치 보상 `inventory`(인벤/대기 보관함) 또는 `ground`(바닥 드롭) |
| **`patterns.interval-ticks`** | `46` | **(0.2.2)** 70 → 46틱 (약 34% 단축) |
| **`patterns.values.*-damage`** | 표 참조 | **(0.2.2)** 패턴 피해 +25~33% (10.5/6.5/13/13/9/9/9/12/5/8/6.5/4) |
| **`messages.boss-reward-*` / `boss-leash*`** | MiniMessage | **(0.2.2)** `boss-reward-received` · `boss-reward-pending` · `boss-reward-ground` · `boss-leash` · `boss-leash-actionbar` |
| **`true-boss.*`** | 표 참조 | **(0.3.0)** `max-health 1024` · `attack-damage 24` · `armor 14` · `scale 3.0` · `pattern-interval-ticks 34` · `pattern-damage-multiplier 1.35` · `glow-color DARK_PURPLE` · `pillar-color "#9B30FF"` · `legendary-armor-drop-chance 0.35`(3단계 훅) |
| **`boss.normal-awakening-stone-chance`** | `0.25` | **(0.3.0)** 일반 보스 처치 시 각성석 확률 드랍 (0이면 비활성) |
| **`field-boss.true-boss-chance`** | `0.15` | **(0.3.0)** 필드 보스 진(眞) 보스 승격 확률 |
| **`bosses.<id>.true-name` / `true-bar-title` / `true-bar-color`** | `[진] …` / `💜 [진] …` / `PURPLE` | **(0.3.0)** 진(眞) 보스 표시명 · 보스바 제목 · 색 |
| **`messages.true-boss-reward-*` / `awakening-stone-*` / `field-true-boss-spawn*` / `gui-true-spawn-hint`** | MiniMessage | **(0.3.0)** 진 보스 확정 보상 3종 · 각성석 3종 · 필드 진 보스 경고 2종 · GUI 힌트 |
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
- **`isBossBarVisibleTo(playerUuid)` · `hasActiveBossBarFor(player)` — (0.2.2) 이 플레이어에게 보스 HP 보스바가 표시 중인지 (RoyRPG XP 보스바 숨김 연동)**
- **`spawnBoss(bossId, loc, multiplier, source, dropReward, String tier)` · `bossPlainName(bossId, boolean trueBoss)` · `bossTier(entityId)` — (0.3.0) 진(眞) 보스 소환·조회**
- **`com.roy.roymob.api.EgoRewardApi` (RoyRPG 0.14.4+ 구현·등록 · 0.3.1에서 `createLegendaryArmor(bossId, slotOrRandom)` · `legendaryArmorPlainName(item)` 추가) — `createEgoWeapon(egoId, level)` · `createAwakeningStone(amount)` · `egoWeaponPlainName` · `awakeningStonePlainName` (진 보스 확정 무기 · 일반 보스 각성석 생성 창구)**

엔티티 PDC: `roymc:mob_boss = <bossId>` (별칭 읽기 `roymc:mob_boss_id`) · `roymc:mob_boss_uid` · `roymc:mob_source` · **`roymc:drop_reward`("1"/"0")** · **`roymc:mob_tier`("true"/"normal" · 0.3.0)** · `roymc:mob_falling_block` · `roymc:mob_projectile` · `roymc:mob_equip_display` · 아이템 `roymc:mob_material` · `roymc:mob_equip` · RoyRPG 정예 `roymc:elite_equip`.

## 7. 자동 검증 요약 (Paper 26.3 build 278)

- **`T024Test`** (RoyCore 1.7.5 + RoyRPG 0.15.0 + RoyVisual 0.2.1 + RoyMob 0.3.1) **104/104 PASS** · 예외 0 — 0.3.1 검증: 진 보스 4종 roll 0.0(0.35 적중) → 해당 테마 전설 방어구 1부위 인벤 지급 + `🛡️ 진(眞) 보스 전설 방어구 획득: … (전설 방어구 · 인벤토리)` 별도 알림 + 에고 무기·재료 동시 지급 · roll 0.99 → 드랍 없음 · 일반 보스·탑(`dropReward=false`) → 없음 · 인벤 가득 참 → 대기 보관함 3건(재료+에고 무기+전설 방어구) + 대기 알림 → claim 수령. (전설 방어구 자체 16종·세트 효과·제작·GUI 검증 포함)
- **`T024OldCfg`** (0.3.0 config-version 5 → 0.3.1 · 0.14.4 → 0.15.0) **12/12 PASS** — `config-v0.3.0.bak.yml`·`config-v0.14.4.bak.yml` 원본 SHA-256 동일 백업 + config-version 6/24 + 새 키·메시지.
- **`T024NoMob`** (RoyMob 미설치 · RoyRPG 0.15.0 단독) **11/11 PASS** — 전설 방어구 16종 생성·세트 효과·공방 GUI 정상, RoyMob 연동은 안전 폴백(예외 0).
- **`T023Test` 회귀** (0.3.1 jar) **148/155 PASS** — 실패 7건은 고정 버전·config-version 단정 5건 + 진 보스 전설 방어구 신규 드랍(랜덤 35%)으로 대기 보관함이 2→3건이 된 2건, 기능 실패 0.
- **`T023Test`** (RoyCore 1.7.5 + RoyRPG 0.14.4 + RoyVisual 0.2.1 + RoyMob 0.3.0) **155/155 PASS** · 예외 0 — 0.3.0 검증: 진 보스 4종 스폰(HP 1024 · ATK 24 · ARMOR 14 · SCALE 3.0 · `[진]` 이름 · PDC tier · `roymob_boss_dpur`(DARK_PURPLE) 발광·제거 정리 · 보라 보스바 PURPLE+`[진]`+`[10m]` · 2배 오라(ignis 18→58 · 4종 ≥2배 · DRAGON_BREATH/WITCH 유효) · 보라 빛기둥 0x9B30FF) · 패턴 주기 34/46·피해 ×1.35 · 확정 드랍 4종(0강·미귀속·ego_level 0 + 재료 + 채팅 알림 · 인벤 가득 참 → 대기 보관함 2개 → claim · PDC 복원) · 일반 보스 각성석 roll 0.0/0.99/chance 0 · 필드 15% 승격(경계 0.10/0.20 · 실제 스폰 tier true/normal) · `/roymob gui` 진 보스 버튼 4종 클릭 소환 · 지형 FIRE 0·잔여 ItemDisplay 0. (같은 실행에서 RoyRPG 0.14.4 웨이브 4종·보스 테스트 페이지 검증 포함)
- **`T023OldCfg`** (0.2.2 config-version 4 → 0.3.0 · 0.14.3 → 0.14.4) **16/16 PASS** — `config-v0.2.2.bak.yml`·`config-v0.14.3.bak.yml` 원본 SHA-256 동일 백업 + config-version 5/23 + 새 키.
- **`T022Test` 회귀** (0.3.0 jar) **102/107 PASS** — 실패 5건은 고정 버전·config-version 단정뿐.
- **`T021Test` 회귀** (0.3.0 jar) **129/135 PASS** — 실패 6건은 고정 버전·config-version 단정뿐(발광 윤곽선·빛기둥·보스바 거리·게이트·지형 회귀 0).
- **RoyRPG 단독(RoyMob 미설치)** — RoyRPG 0.14.4 정상 활성화·예외 0(softdepend 폴백).
- **`T022Test`** (RoyCore 1.7.5 + RoyRPG 0.14.3 + RoyVisual 0.2.1 + RoyMob 0.2.2) **107/107 PASS** · 예외 0 — 0.2.2 검증: 리쉬 기본값(enabled·48·15s·5%/s·return-home false·announce true·exclude tower) · 밸런스(간격 46틱·12패턴 피해 +25~33%·기본 스탯 불변) · 52블록 이탈 후 1초 ~+30 / 2초 ~+60 서서히 회복(즉시 풀피 아님·상한 600·안내 1회·재발동 시 회차당 1회) · 범위 복귀+전투 리쉬 해제 · 비전투 14초 미발동 / 15초 발동 + 1초 회복 · `markCombat` 즉시 해제 · `tower` 보스 리쉬 비활성(52m+30s에도 0) · 보스바 가시성 API(범위 안/밖·제거) · 처치 보상 인벤토리(뇌신의 정수 x1 + `🎁 보상 획득: 뇌신의 정수 x1 (인벤토리)` + 사운드) · 인벤 가득 참 → RoyCore 대기 보관함 폴백 + `📦 … 대기 보관함에 보관되었습니다!` + `/royrpg ego claim` 수령 · `drop.mode: ground` 바닥 드롭 + 좌표 메시지 · `killer==null` lastDamager 지급 / lastDamager 없음 바닥 드롭(유실 0) · **active 맵 수동 제거(재시작/리로드 시뮬레이션) 후 PDC 복원 보상 1개 + 메시지**(`mob_boss_id` 별칭 포함 · `drop_reward=0` 탑 보스는 보상 0) · 지형 0 diff·FIRE 0·잔여 ItemDisplay 0. (같은 실행에서 RoyRPG 0.14.3 검증 포함)
- **`T022OldCfg`** (0.2.1 config-version 3 승계) **13/13 PASS** — `config-v0.2.1.bak.yml` 원본 SHA-256 동일 백업 + `config-version 4` + 새 키(`boss.leash.*`·`drop.mode`·밸런스·메시지).
- **`T021Test` 회귀** (0.2.2 jar) **129/135 PASS** — 실패 6건은 고정 버전·config-version 단정뿐(발광 윤곽선·빛기둥 17지점·플레이어별 보스바 거리·정리·게이트·지형 회귀 0).
- **`T022NoMob`** (RoyMob 미설치 · RoyRPG 0.14.3 폴백) **10/10 PASS** — RoyMob 없이 XP 보스바 정상 표시·억제 안 함·태스크 예외 0.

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
- [ ] (0.3.0) `/roymob gui` 의 보라색 **진(眞) 보스** 버튼(또는 `/roymob spawn ignis 1 true`)으로 소환: 이름 `[진] …`·보라 보스바·`DARK_PURPLE` 발광·보라 빛기둥·2배 오라(드래곤 브레스+마녀 파티클) 확인 · 체력이 1024로 가득 차고 패턴이 더 자주·아프게 들어오는지
- [ ] (0.3.0) 진 보스를 처치하면 `💜 진(眞) 보스 보상 획득: [에고] 적염도 (0강 에고 무기 · 인벤토리)`가 뜨고 인벤에 0강 에고 무기(미귀속)와 전용 재료가 함께 들어오는지 · 4종 각각 짝꿍 무기(적염도·진천·천뢰부·빙월궁)가 맞는지 · 인벤이 가득 차면 대기 보관함 → `/royrpg ego claim`
- [ ] (0.3.0) 일반 보스를 잡으면 가끔(25%) 각성석이 추가로 들어오는지 · 필드에서 `💜 [진] 진(眞) 보스 출현!!` 경고가 뜨면 진 보스가 실제로 등장하는지
- [ ] (0.3.1) 진(眞) 보스를 잡을 때 가끔(35%) `🛡️ 진(眞) 보스 전설 방어구 획득: 염화의 투구 (전설 방어구 · 인벤토리)` 알림과 함께 그 보스 테마 전설 방어구 1부위가 추가로 들어오는지(보스 색: ignis 불/ragnar 번개/gigantos 대지/nivea 얼음 테마) · 인벤이 가득 차면 대기 보관함 알림 → `/royrpg ego claim`
- [ ] (0.2.2) 보스를 48블록 밖으로 끌고 가거나 15초 이상 때리지 않으면 "⚠ … 체력을 회복합니다!" 안내가 **1번** 뜨고 체력이 **1초에 5%씩 천천히** 차오르는지 · 액션바에 `체력 회복 중 (N%)` 표시 · 범위 안에서 다시 치면 회복이 멈추는지 · 무한의 탑 보스는 회복하지 않는지
- [ ] (0.2.2) 필드 보스 처치 시 채팅에 `🎁 보상 획득: 뇌신의 정수 x1 (인벤토리)`가 뜨고 인벤에 들어오는지 · 인벤이 가득 차면 `📦 … 대기 보관함에 보관되었습니다!` → `/royrpg ego claim` 수령 · `drop.mode: ground`면 바닥 드롭 + 좌표 안내
- [ ] (0.2.2) 패턴이 이전보다 자주(46틱≈2.3초) 나오고 피해가 체감상 살짝 아픈지(네더라이트 풀 세트로도 방심하면 위험) · 지형 파괴·불 0 유지
- [ ] Frontier에서 필드 보스 알림·좌표 힌트 확인, `Homestead`에서는 절대 스폰되지 않음
- [ ] 무한의 탑 5·10·15층 보스(4종 랜덤) 클리어 → 파티원 각자 각성석+전용 재료, 10층 최초 1회만 선택 교환권 → 우클릭 GUI에서 무기 1자루 교환
