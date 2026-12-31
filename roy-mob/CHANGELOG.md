# RoyMob CHANGELOG

`roy-mob` 모듈(RoyMob)의 버전별 변경 이력을 최신순으로 정리한 문서입니다. 현재 기능·설정·API 문서는 [`README.md`](README.md)를 참고하세요.

전체 모듈 통합 변경 이력은 루트 [`CHANGELOG.md`](../CHANGELOG.md)에 있습니다.

---

## 0.2.2 — 보스 리쉬 · 처치 보상 안내/PDC 복원 · 패턴 밸런스 (`config-version 4`)

인게임 피드백 반영: “네더라이트에 마법부여된 셋트로 혼자 잡기 쉽더라고... 보스는 스킬을 좀 자주 쓰게하고 피해도 살짝 올리면 될듯” · “인벤토리 비워져 있는데 뇌신 필드보스 잡고 아무것도 안 들어옴!”. 리소스팩 **`v2.5.0`**(정예 `elite_crest` 추가 — 기존 파일 100% 보존)과 짝을 이룹니다. RoyCore 1.7.5 · RoyVisual 0.2.1 무변경.

| 항목 | 내용 |
|---|---|
| 보스 리쉬 | 스폰 지점(`origin`)에서 **48블록(3D) 이탈** 또는 마지막 피해/공격 후 **15초 비전투** → **초당 최대 체력 5%씩 서서히 회복**(10틱 주기 누적 · 최대 체력 상한 · 즉시 풀피 아님 · 지형 파괴/위험한 텔레포트 없음). 회복 시작 시 근처 48블록 플레이어에게 **1회 채팅 안내**(`⚠ {boss}가 전장을 벗어나 체력을 회복합니다!`) + 회복 중 1초마다 **액션바**(`⚠ {boss} 체력 회복 중 (N%)`) · 사운드 · 리쉬 회차당 안내 1회(중복 스팸 방지). `return-home: false` 기본(켜면 스폰 지점 주변 안전한 자리로만 조용히 복귀). **`exclude-sources: [tower]`** 로 무한의 탑 보스(`source=tower`)는 리쉬 비활성. 전투 표시는 `BossListener.onBossEntityDamage` → `BossManager.markCombat` (플레이어 피해/공격 · 패턴 피해 모두 포함). 진단: `isLeashing`·`leashDistance`·`leashHealed`·`isLeashAnnounced`·`leashAnnounceCount`·`debugSetLastCombatTick`. |
| 처치 보상 안내 · 지급 방식 | `drop.mode` 신규 — `inventory`(기본: 인벤토리 직행 · RoyCore `grantItemsSafely` → 인벤 가득 차면 대기 보관함 폴백 · `/royrpg ego claim`) 또는 `ground`(보스 위치 바닥 드롭). **어느 방식이든 채팅 안내 + 사운드/반짝임**: 인벤토리 `🎁 보상 획득: {재료} x{수량} (인벤토리)` · 대기 보관함 `📦 인벤토리가 가득 차 {재료} x{수량}이(가) 대기 보관함에 보관되었습니다! /royrpg ego claim` · 바닥 `🎁 보스 재료가 바닥에 떨어졌습니다: {재료} x{수량} (x, y, z)`. 재료 이름은 장식 이모지를 뺀 순수 이름(`뇌신의 정수` 등). `killer == null` 이면 마지막 플레이어 공격자(`lastDamager`·Player 참조)에게 지급, 그것도 없으면 바닥 드롭(유실 0). 기존 `boss-defeated`(`☠ {boss} 처치 완료!`) 방송 유지. |
| PDC 기반 보상 복원 (누락 버그 수정) | `active` 맵은 인메모리뿐이라 청크 언로드·재시작·리로드 뒤 보스를 처치하면 `b == null` 로 조용히 리턴해 보상·알림이 0건이 되던 문제를 수정 — `BossManager.handleDeath` 가 `b == null` 이어도 엔티티 PDC(`roymc:mob_boss` · 별칭 `roymc:mob_boss_id` · `roymc:mob_source` · 신규 `roymc:drop_reward` `"1"/"0"`)로 `BossType`·보상 여부를 복원해 **보상 지급 + 처치 알림 100% 실행**(`drop_reward=0` 인 탑 보스는 보상 없음). 스폰 시 `drop_reward` PDC 저장. |
| 패턴 밸런스 | 기본 스펙(HP 600 · ATK 14 · ARMOR 8 · scale 2.6 · follow 48) 유지 · **`patterns.interval-ticks` 70 → 46틱**(약 34% 단축 · `MobConfig` 기본값도 46) · **패턴 피해 25~33% 상향**: flame-wave 8→10.5 · eruption 5→6.5 · inferno 10→13 · ground-slam 10→13 · rock-throw/quake/chain-lightning 7→9 · thunder-field 9→12 · storm 4→5 · ice-spear 6→8 · freeze-zone 5→6.5 · blizzard 3→4 (`BossPatterns`·`BossManager` 폴백 기본값도 동일 갱신). 지형 변경·화재 0 유지. |
| API | `RoyMobApi.isBossBarVisibleTo(UUID)` · `hasActiveBossBarFor(Player)` 추가 — RoyRPG `XpBossBarService` 가 보스전 중 경험치 보스바를 숨기고 보스바가 사라지면 복귀시킬 때 사용. `BossKeys.PDC_DROP_REWARD`·`PDC_BOSS_ALIAS` 추가. |
| 설정 | **`config-version 3 → 4`**(0.2.1 config 는 **`config-v0.2.1.bak.yml`** 자동 백업 후 교체 · 0.2.0 은 `config-v0.2.0.bak.yml`, 0.1.0 은 `config-v0.1.0.bak.yml` 그대로) · 새 키 `boss.leash.*` · `drop.mode` · `messages.boss-leash`·`boss-leash-actionbar`·`boss-reward-received`·`boss-reward-pending`·`boss-reward-ground`. 기동 로그에 `리쉬=ON(48.0m/15.0s/5.0%s) / 보상=inventory` 추가. |
| 자동 검증 | Paper 26.3 build 278 · 4모듈 동시 **`T022Test` 107/107 PASS**(리쉬 기본값·52m 이탈 1초 ~+30/2초 ~+60 서서히 회복·안내 회차당 1회·풀피 상한/해제·비전투 14s/15s 경계·`markCombat` 해제·`tower` 비활성 · 보스바 가시성 API · 보상 인벤토리/대기 보관함/`ground`/`killer==null` lastDamager·바닥 · active 맵 제거 후 PDC 복원 보상+메시지 · 지형 0 diff·FIRE 0) · **`T022OldCfg` 13/13 PASS**(0.2.1 config 바이트 동일 백업 SHA-256 + `config-version 4` + 새 키) · **`T021Test` 회귀 129/135**(실패 6건은 고정 버전·config-version 단정뿐) · `./gradlew clean build --offline` 경고·에러 0건(`RoyMob-0.2.2.jar`). |

---

## 0.2.1 — 보스 위치 가시성 강화 (빨간 발광 윤곽선 + 붉은 수직 빛기둥 + 보스바 거리 표시 · `config-version 3`)

Roy님 피드백: "보스가 위에 보스체력바는 보이는데 아래에도 빨간색 같은걸로 해서 위치를 찾아갈수 있으면 좋겠어. 잘 안보여서.." — 보스 위치를 멀리서도 찾아갈 수 있게 3가지를 더했습니다. 리소스팩(`v2.4.2`)·RoyCore/RoyRPG/RoyVisual 코드 변경 없음(이번 배포의 RoyCore 1.7.5·RoyRPG 0.14.2는 별도 항목). 지형 변경·화재는 여전히 0건입니다.

| 항목 | 내용 |
|---|---|
| 빨간 발광 윤곽선 | 스폰 시 메인 스코어보드의 전용 팀 **`roymob_boss_red`**(`visual.highlight.color`로 색 변경 가능 · 예 `GOLD` → `roymob_boss_gold`, 팀 이름 ≤16자)에 보스 엔티티 UUID를 등록하고 `livingEntity.setGlowing(true)`. 팀 색(`NamedTextColor`)이 윤곽선 색이 됩니다. **보스 사망(`EntityDeathEvent`) · `removeBoss` · `clearAll` · 무효화 틱 · 서버 종료 시 팀 엔트리를 100% 제거**하고(`setGlowing(false)` 포함), 기동 시 이전 실행에서 남은 `roymob_boss_*` 엔트리도 청소합니다. 장비 설정(`visual.equipment`)과 무관하게 동작. |
| 붉은 수직 빛기둥 | `BossVisualService`의 기존 1틱 태스크를 재사용 — `visual.highlight.interval-ticks`(기본 **20틱 = 1초** · 1~200)마다 보스 발밑 **+2 ~ +10블록**을 0.5블록 간격(17지점)으로 **`DUST` `Color.fromRGB(255, 45, 45)`**(size 1.6 · count 2) 수직 빔을 띄웁니다. 순수 파티클만 사용(블록 변경·화재 0). |
| 보스바 거리 표시 | 보스바를 **플레이어별 개별 `BossBar`**로 바꾸고(공유 1개 → viewer별 1개) 제목 끝에 그 플레이어와의 거리를 붙입니다 — 예: `🔥 염화의 군주 이그니스 [42m]`. `visual.bossbar.show-distance: true`(기본) · `visual.bossbar.distance-format: " <white>[{distance}m]</white>"`(MiniMessage · `{distance}` = 반올림 미터). `boss.bossbar.range`(64) 안의 플레이어만 표시, 범위 밖으로 나가면 `hideBossBar` 후 제거, 접속 종료(`PlayerQuitEvent`) 시 정리(재접속하면 새로 표시). 진행도·색·오버레이는 기존과 동일. |
| 설정 | **`config-version 2 → 3`** (0.2.0 config는 **`config-v0.2.0.bak.yml`** 자동 백업 후 교체 · 0.1.0은 `config-v0.1.0.bak.yml` 그대로) · `MobConfig.visualHighlightGlowing()/visualHighlightColorName()/visualHighlightColor()/visualHighlightPillarEnabled()/visualHighlightIntervalTicks()/bossbarShowDistance()/bossbarDistanceFormat()`. 기동 로그에 `발광=ON(RED) / 빛기둥=ON(20t) / 거리표시=ON` 추가. |
| 새 코드·진단 | `BossVisualService`: `highlightTeamName(color)` · `isGlowing(bossId)` · `glowTeamOf(bossId)` · `glowingBossCount()` · `highlightPillarPulses()` · `highlightPillarParticleCalls()` · `highlightGlowApplied()` · 상수 `HIGHLIGHT_PILLAR_RGB=0xFF2D2D`·`HIGHLIGHT_PILLAR_START_Y=2`·`HIGHLIGHT_PILLAR_END_Y=10`·`HIGHLIGHT_PILLAR_STEP=0.5`·`HIGHLIGHT_TEAM_PREFIX="roymob_boss_"` · `BossManager.updateViewers(ActiveBoss, Collection<? extends Player>)`(테스트용 공개) · `viewerBossBarTitle(bossId, viewerId)` · `bossBarViewerCount(bossId)` · `onPlayerQuit(player)` · `BossListener.onPlayerQuit`. |
| 자동 검증 | Paper 26.3 build 278 · 4모듈 동시 **`T021Test` 135/135 PASS** — 0.2.1 기본값 · 4종 소환 시 `roymob_boss_red`(RED) 등록 + `isGlowing()==true` + 팀 엔트리 4 + `glowingBossCount 4` · 빛기둥 46틱 ≥8펄스·`spawnParticle` 호출 = 펄스×17 · 거리 표시(20m `[20m]` · 45m `[45m]` · 30m로 이동 시 같은 bar 제목만 갱신 · 100m 범위 밖 hide+제거 · 접속 종료 정리 · bar 색 RED·진행도 1.0) · `removeBoss`/사망/`clearAll` 시 팀 엔트리 0 · config 게이트(`color: GOLD` → `roymob_boss_gold`(GOLD)·빨간 팀 엔트리 없음 · `pillar-enabled:false` → 26틱 펄스 0 · `show-distance:false` → `[..m]` 없음 → 복구 후 다시 `[42m]`) · 지형 0 diff·FIRE 0·잔여 ItemDisplay 0 · 예외 0건. **`T021OldCfg`(0.2.0 config-version 2 승계) 19/19 PASS** — `config-v0.2.0.bak.yml` 바이트 동일 백업 + config-version 3 + 새 키·접근자. **`T019Test` 회귀 80/85** — 실패 5건은 버전·config-version 고정 단정뿐(장비·오라·드랍 0·지형 회귀 0). `./gradlew clean build --offline` 경고·에러 0건. |

---


## 0.2.0 — 보스 4종 외형 1단계 (전용 왕관/투구 · 염색 가죽 갑옷 · 전용 무기 · 상시 오라 파티클 · `config-version 2`)

리소스팩 `resourcepack-v2.4.0`(보스 4종 전용 왕관/투구 64×64 4장 + `items/*.json`·`models/item/mob/*.json`)과 짝을 이루는 외형 업데이트입니다. 클라이언트 모드 없이 `item_model` + 파티클만 사용하며, 관절형 `ItemDisplay` 3D 모델은 보류했습니다.

| 항목 | 내용 |
|---|---|
| 전용 장비 자동 장착 | 보스 소환 시 **머리** · **염색 가죽 갑옷** · **전용 무기** 자동 장착. 모든 장비 슬롯 드랍 확률 `0.0f` + `BossListener` 가 `EntityDeathEvent`(MONITOR) 에서 PDC `roymc:mob_equip` 아이템을 한 번 더 제거(**죽어도 장비 드랍 0 절대 보장**). 장비의 `attribute_modifiers` 는 비워 보스 스펙(ARMOR 8 · ATTACK_DAMAGE 14 · HP 600) 불변. |
| `ignis` | 머리 `roymc:boss_crown_ignis`(염화의 왕관 · CustomHeadLayer) · 적흑 가죽 상의 `#4A1010` / 하의 `#390C0C` / 부츠 `#2C0808` · 손 `NETHERITE_SWORD` + `roymc:ego_sword_01_t2` 불타는 대검(글로우). |
| `gigantos` | `IRON_GOLEM` 렌더러에는 머리/갑옷 레이어가 없어 **ItemDisplay 1개**(`roymc:boss_helm_gigantos` 거신의 투구 · FIXED · billboard FIXED · 변환 스케일 1.6 · 비영속)를 머리 꼭대기(`bbox maxY − vertical-offset + scale/2`)로 **매 틱 추적** · 보스 yaw 따라감 · 사망/제거/종료 시 100% 삭제. 장비 슬롯은 비워 둠. |
| `ragnar` | 머리 `roymc:boss_crown_ragnar`(뇌신의 관) · 남청 가죽 상의 `#1D3B60` / 하의 `#17304E` / 부츠 `#122640`(장착은 되지만 바닐라 일리저 렌더러는 갑옷 레이어를 그리지 않음) · 손 `NETHERITE_AXE` + `roymc:ego_thunder_axe_01_t2` 뇌전의 도끼(글로우). |
| `nivea` | 머리 `roymc:boss_crown_nivea`(설원의 왕관) · 빙청색 가죽 상의 `#D9F0FD` / 하의 `#C2E6FA` / 부츠 `#ABDAF4`(+글로우) · 손 `BOW` + `roymc:ego_frost_bow_01_t2` 서리 활(글로우). |
| 상시 오라 파티클 | `BossVisualService` 1틱 태스크 · `visual.aura.enabled`(기본 true) · `interval-ticks`(기본 10틱 = 0.5초 · 1~200). `ignis` `FLAME`+`LAVA`+`LARGE_SMOKE` · `gigantos` 흙/금빛 `DUST`(`#D6B25E`·`#8B6B3B`)+`BLOCK`(COARSE_DIRT) 먼지 링 · `ragnar` `ELECTRIC_SPARK`+청백 `DUST`(`#7CE8FF`) · `nivea` `SNOWFLAKE`+`END_ROD`. 활성 보스가 없으면 즉시 반환 · 보스 사라지면 펄스 중단(누수 0) · 순수 파티클만(지형 변경·화재 0). |
| 설정 | **`config-version 1 → 2`** (0.1.0 config 는 `config-v0.1.0.bak.yml` 자동 백업 후 교체) · `visual.equipment.enabled: true` · `visual.aura.enabled: true` · `visual.aura.interval-ticks: 10` · `visual.gigantos.helm-display.{scale: 1.6, vertical-offset: 0.25, forward-offset: 0.0}` · `MobConfig` 접근자 · `replace-awakening-stone` 기본 false 유지. · **0.14.1 후속(같은 0.2.0 · 동작 무변경)**: `replace-awakening-stone` 주석에 RoyRPG 0.14.1 `tier-split` 기본 모드에서는 무시됨(legacy 전용) 안내 추가 · `config-version 2` 유지. |
| 새 코드 | `com.roy.roymob.visual.BossVisualService`(장비 장착·ItemDisplay 추적·오라 펄스·진단 카운터) · `MobItemFactory.createBossHeadgear/createBossArmor/createBossWeapon`·`isBossEquipment`·`bossEquipmentTag`·`itemModelOf`·PDC `roymc:mob_equip` · `BossKeys.PDC_MOB_EQUIP_DISPLAY` · `BossManager.visuals()`. |
| 자동 검증 | `T019Test`(4모듈 동시 · Paper 26.3 build 278) **85/85 PASS** (장비·드랍률 0·사망 비드랍·ItemDisplay 추적/정리·오라 펄스/중단·config 게이트 ON/OFF·지형 0 diff·FIRE 0) · `T018Test` 회귀 **203/206**(실패 3건은 0.1.0 고정 버전·config-version 단정뿐) · `T018SoloMob` 회귀 15/18(같은 3건) · 구버전 config 승계 확인 · `./gradlew clean build --offline` 경고·에러 0건. |

---

## 1. 0.1.0 — 신규 4번째 모듈 (필드 보스 4종 · 전용 강화재료 4종 · Frontier 바이옴 스폰 · `RoyMobApi`)

`roy-mob/` 모듈을 새로 만들었습니다. `softdepend: [RoyCore, RoyRPG, RoyVisual]` — 하드 의존 없이 단독 기동되며, `RoyRPG`에는 `softdepend: [RoyMob]`로 약하게 붙습니다.

| 항목 | 내용 |
|---|---|
| 보스 4종 (동급 기본 스펙) | `ignis` 염화의 군주 이그니스(`WITHER_SKELETON`·빨강) · `gigantos` 대지의 거신 기간토스(`IRON_GOLEM`·노랑) · `ragnar` 뇌신 라그나르(`VINDICATOR`·파랑) · `nivea` 설원의 여왕 니베아(`STRAY`·흰색). 공통 `max-health 600` · `attack-damage 14` · `armor 8` · `knockback-resistance 0.7` · `movement-speed 0.28` · `GENERIC_SCALE 2.6` · `follow-range 48`. 배율 공통: HP `min(1024, 600×배율)`(바닐라 상한) · 공격력 `14×(1+(배율−1)×0.5)`. |
| 패턴 3종 + 최종 페이즈 | 보스별 3패턴(장판 예고 → 발동 사이클, `interval-ticks 70`·`telegraph-ticks 30`) · HP ≤ 30%에서 최종 페이즈(패턴 간격 ×0.7 · 범위 ×1.35 · 보스별 전용 연출: 이그니스 전신 발화 `setVisualFire` · 기간토스 붕괴 파티클 + 공속 ↑ · 라그나르 다중 `strikeLightningEffect` · 니베아 전장 빙결 둔화). |
| 지형 무변경 보장 | 모든 연출은 파티클·사운드·투사체(눈덩이 얼음 창)·임시 FallingBlock(착지 `EntityChangeBlockEvent` 취소)·`strikeLightningEffect`만 사용 · 블록 파괴/설치/점화 코드 0 · 보스 환경 피해 면역(낙하·불·용암·익사·동결 등) · 보스는 플레이어만 노리고 보스끼리/일반 몹 간 피해 차단(`EntityTargetLivingEntityEvent`·`EntityDamageByEntityEvent`). |
| 전용 강화재료 4종 | `ember_core`(염화의 핵) · `colossus_heart`(거신의 심장) · `storm_essence`(뇌신의 정수) · `frost_crystal`(빙결의 결정) — PDC `roymc:mob_material` + `item_model roymc:<id>`(리소스팩 v2.3.0) + 글로우. 처치 시 1개 드랍(`dropReward` · 킬러가 있으면 RoyCore `grantItemsSafely`, 없거나 RoyCore 미설치면 월드 드랍 폴백). |
| 필드 보스 스폰 | `allowed-worlds: [Frontier]` · `forbidden-worlds: [Homestead]`(금지 우선 · 이중 검사) · 바이옴 가중치(ignis 네더/배드랜드/사막 · gigantos 산악/고지대/동굴 · ragnar 평원/고원 + 폭풍 ×2/천둥 ×3 · nivea 설원/빙하) · 매칭 없으면 `fallback-random` · `interval-seconds 3600` · 근처 플레이어(`nearby-radius 64`) 있을 때만 · 24~48블록 거리 · `max-active 1` · 서버 알림 + 좌표 힌트. |
| 교체 스위치 | **`replace-awakening-stone: false`**(기본 — 기존 각성석과 병행). `true`면 RoyRPG 강화 모루/`EgoService.enhance`에서 해당 무기의 전용 재료를 각성석 대신 소모 가능. `RoyMobApi.replaceAwakeningStone()`·`isEgoMaterial(item, egoId)` 제공. |
| 명령어·GUI | `/roymob spawn <id> [배율]` · `clear` · `list` · `gui`(OP 보스 테스트 27칸) · `info` (`roymob.admin` = OP). 탭 완성 지원. |
| 공개 API | `RoyMobApi`를 `ServicesManager`에 등록 — 소환/제거/목록/재료 생성/판정/에고 무기 매핑/강제 패턴·최종 페이즈. |
| 설정 | `config-version: 1` 신규 `config.yml` (`boss.base` · `multiplier-atk-factor` · `final-phase-*` · `bossbar` · `patterns` · `bosses` · `materials` · `replace-awakening-stone` · `field-boss` · `messages`). DB 없음. |
| 자동 검증 | Paper 26.3 build 278 · `T018Test`(4모듈 동시) **206/206 PASS**(보스·패턴·최종 페이즈·지형 0 diff·FIRE 0·드랍·필드·탑 연동·교환권·패널·강화 대체) · `T018SoloMob`(RoyMob 단독) **18/18 PASS** · `T018NoMob`(미설치 폴백) **22/22 PASS** + 0.13.0 config 승계 **24/24 PASS** · 컴파일 경고·에러 0건. |
