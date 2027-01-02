## 0.15.5 패치 요약 (0.15.4 → 0.15.5 — RoyCore 1.8.2 자체 묘비 연동 훅 · `config-version 28` 유지)

`RoyCore 1.8.2 연동 · RoyVisual 0.2.2 · RoyMob 0.3.1 · DB 변경 없음 · 새 config 키 없음 · 리소스팩 무변경`.

- **`com.roy.royrpg.compat.GraveHook`**(약 40줄 · CozyHook 방식 안전 리플렉션) — `RoyCorePlugin.getGraveApi()` → `registerExclusion("royrpg:tower", TowerService::isParticipant)`(탑 참가 중 사망 묘비 미생성) + `registerTeleportBlocker("royrpg:tower", …)`(탑 참가 중 귀환 주문서 이동 차단). RoyCore 1.8.1 이하/API 없음 → 조용히 건너뜀.
- `RoyRPGPlugin.onEnable`에서 `TowerService` 생성 직후 `GraveHook.register(towerService::isParticipant)` · 성공 시 로그 1줄.
- **검증**: `T031Test` 190/190 PASS(GraveHook.available() · 탑 제외 훅 등록 확인) · `T031NoVisTest` 178/178 PASS.

## 0.15.4 패치 요약 (0.15.3 → 0.15.4 — 아늑함(Cozy) 연동: 모닥불 회복 배율 · 탑 입장 시 외출 보너스 해제 · `config-version 28`)

`RoyCore 1.8.0 연동 · RoyVisual 0.2.1 · RoyMob 0.3.1 무변경 · DB 변경 없음 · 리소스팩 무변경 · 새 config 키 없음`.

| 항목 | 내용 |
|---|---|
| 모닥불 회복 배율 | `CampfireRestService.tickPlayer` 최종 회복량 `heal *= CozyHook.campfireMultiplier(player.getUniqueId())` 1줄 — 구역 소유자·멤버 공유 · Lv.1~5 = 1.10/1.15/1.20/1.30/1.40 · 80틱 주기·`heal-amount 1.0` 유지 · 구역 밖/Lv.0/RoyCore 구버전·미설치 시 1.0 폴백 |
| 탑 입장 훅 | `TowerService.start` 성공 시 참가자 전원 `CozyHook.clearActiveBoon(uuid)` 호출(외출 보너스 해제 · `cozy.boon.remove-in-tower: false` 면 RoyCore가 no-op) |
| `com.roy.royrpg.compat.CozyHook` | `RoyCorePlugin.instanceOrNull().getCozyApi()` 안전 리플렉션(`getCampfireMultiplier` · `clearActiveBoon`) · 실패 시 예외 없이 1.0/무시 폴백 · `available()` · `resetCache()` |
| config | **`config-version 27 → 28`** — 0.15.3 config는 **`config-v0.15.3.bak.yml`** 자동 백업 후 교체 · 새 키 없음(`config.yml`은 0.15.4 문서 주석만) |
| 검증 | `./gradlew clean build --offline` 성공 · Paper 26.3 build 278 **`T029Test` 155/155 PASS · 예외 0**(모닥불 배율 6단계 실측 Lv.0 1.00~Lv.5 1.40 · 멤버 공유 1.40 · 방문객/구역 밖 1.00 · 실시간 80틱 Lv.5 +1.40 HP · `CozyHook.clearActiveBoon` 해제 · `remove-in-tower:false` no-op · `CozyHook.available()` true) · **`T029OldCfgTest` 23/23 PASS**(0.15.3 config-version 27 SHA-256 `567fe30a…` 동일 백업 · config-version 28 · campfire 80·frontier-trader 유지) |

---

## 0.15.3 패치 요약 (0.15.2 → 0.15.3 — Frontier 유랑 상인 `frontier-trader` + 모닥불 회복 절반 속도 80틱 · `config-version 27`)

`RoyCore 1.7.6 · RoyVisual 0.2.1 · RoyMob 0.3.1 무변경 · DB 변경 없음` · 리소스팩 무변경.

| 항목 | 내용 |
|---|---|
| 신규 패키지 `com.roy.royrpg.trader` | `FrontierTraderService`(출현·체류·퇴장·오라·구매·상호작용) · `TraderGui`(27칸 커스텀 상점 GUI) · `TraderItem`(품목 10종+보스 재료 생성/아이콘/이름) · `TraderOffer`(품목 불변 레코드). |
| 월드·출현 제한 | `RoyCore.isFrontierWorld(world)` 인 **Frontier 월드에서만 자동 출현**(Homestead·Haven·분리 월드 자동 스폰 금지 · OP `--force` 테스트만 예외) · 서버 전체 동시 1명 · `check-interval-ticks: 20`(1초) 체크 · 랜덤 간격 `spawn-interval-min/max-minutes` 기본 **120~180분** · Frontier 접속 플레이어 반경 `spawn-radius-min/max` **24~48블록** 안전 평지 지면(액체·용암·나뭇잎·나무·동굴 천장·급경사 제외, 최고 블록에서 아래 6칸 탐색, 4방향 높이 ±1). |
| 출현 알림 | 스폰 시 **서버 전체 방송** `messages.trader-spawn-broadcast` — 월드·좌표 `x, y, z`·남은 체류 시간(`{time}`, 예: 15분) 안내, MiniMessage(`Bukkit.broadcast(Component)`). |
| 엔티티 | `WanderingTrader` · 이름표 `<gold><bold>✦ 유랑 상인</bold></gold>` · `setInvulnerable(true)` · `setDespawnDelay(Integer.MAX_VALUE)` · `setRemoveWhenFarAway(false)` · AI OFF · 포션/우유 OFF · `setPersistent(false)` · PDC `roymc:wandering_trader=1` / `roymc:wandering_trader_seed`(LONG) / `roymc:wandering_trader_session`(STRING) · 은은한 반짝이 오라 `END_ROD` 10틱(`frontier-trader.aura.*`) · 바닐라 거래창 차단(우클릭 취소 + 250ms 디바운스) → 커스텀 GUI 오픈 · 피해 취소. |
| 체류·퇴장 | `stay-seconds: 900`(15분) 만료 시 연기 파티클(`CAMPFIRE_COSY_SMOKE`·`LARGE_SMOKE`·`POOF`·`CLOUD`) + 소화 사운드 + 퇴장 방송(`exit-broadcast: true` · `messages.trader-despawn-broadcast`) + 엔티티 제거 · 외부 제거 시 `tick()` 조용히 정리 · 플러그인 disable·서버 종료 `shutdown()` 시 방송 없이 제거 · `reloadRpg()` 재시작. |
| 판매 품목(시드 고정) | 스폰 시 **시드 1회 고정**(재접속·멀티계정 리셋 불가 · GUI 재오픈 동일 · PDC에 시드 저장) · 기본 랜덤 슬롯 `slots: 5`(가중치 `weight`) + **희귀 보너스 슬롯 1칸**(`rare-slot.chance: 0.08` = 8% · 보스 전용 재료 4종 중 랜덤 1종 · **500코인** · 1인당 1개 · **RoyMob 미설치/비활성 시 조용히 스킵**). 기본 10종: `scroll` 6/2/1 · `golden_apple` 15/2/5 · `tower_ticket` 20/1/1 · `tower_revive_ticket` 14/1/1 · `wave_horn` 35/1/1 · `exp_bottle` 25/2/16 · `phantom_membrane` 30/2/4 · `ancient_debris` 80/1/1 · `ego_fragment` 50/2/1 · `ego_awakening_stone` 130/1/1(가중치 0.3 ≈ 20% 등장) [가격/한도/수량]. **에고 무기 선택 교환권 절대 제외**. |
| 결제·구매 한도 | RoyCore **출석 코인** 전용(`getBalance` · `trySpendCoins`) · 구매 한도는 **플레이어 UUID별**로 이번 스폰 세션 동안 추적 · 지급은 `AttendanceService.grantItemsSafely`(인벤 가득 차면 **RoyCore 대기 보관함 폴백** · 지급 실패 시 코인 환불) · 잔액 부족·한도 초과·상인 퇴장 시 거부 메시지 + 거부음. GUI 27칸(안내 4 · 품목 10~15 · 희귀 16 · 닫기 22). |
| 관리 명령·OP 패널 | `/royrpg trader <spawn [--force]|despawn|info>`(OP·`royrpg.admin` · `--force` 월드 무관 현재 위치 강제 소환·기존 상인 교체 · `info` 좌표·남은 시간·시드·판매 품목 목록 · 탭 완성) · `/royrpg test` OP 테스트 패널 **48번 ✦ 유랑 상인 소환/제거** 토글 버튼. |
| 모닥불 회복 절반 속도 | `campfire-rest.heal-interval-ticks` 기본 **40 → 80틱(4초마다 +1.0 HP = 반 하트)** — `config.yml` · `RpgConfig.campfireRestHealIntervalTicks()` 기본값 80 · `heal-amount 1.0` 유지 · `CampfireRestService.activeIntervalTicks()` 로 실제 예약 간격 노출(자동 검증용 `debugRegisterPlayer` 추가). |
| config·메시지 | **`config-version 26 → 27`** — 0.15.2 config는 **`config-v0.15.2.bak.yml`** 자동 백업 후 교체 · DB 유지. 새 섹션 `frontier-trader.*`: `enabled` · `check-interval-ticks` · `spawn-interval-min/max-minutes` · `stay-seconds` · `spawn-radius-min/max` · `slots` · `name` · `exit-broadcast` · `exit-particles` · `aura.{enabled,interval-ticks,particle}` · `rare-slot.{enabled,chance,price,limit,amount,bosses}` · `items.<10종>.{enabled,price,limit,amount,weight}`. 새 메시지 `messages.trader-*`(usage · spawn-broadcast · despawn-broadcast · spawned · spawn-failed · no-location · frontier-only · already-active · despawned · none · gone · unavailable · limit-reached · insufficient · buy-failed · bought) · `test-trader-spawned/despawned`. `RpgConfig` 접근자 15종 + `TraderItemSetting` 레코드 · 기동 로그 `모닥불휴식=ON(80틱/+1.0HP/반경5.0)` · `유랑상인=ON(120.0~180.0분/900초/슬롯5/희귀0.08)`. |
| 검증 | `./gradlew :roy-rpg:build --offline` 성공(경고·에러 0) · Paper 26.3 build 278 4모듈 동시(RoyCore 1.7.6 · RoyRPG 0.15.3 · RoyVisual 0.2.1 · RoyMob 0.3.1) **`T028Test` 110/110 PASS · 예외 0**(17그룹: meta 6 · config-defaults 11 · world-restriction 7 · spawn-entity 13 · broadcast-format 4 · gui-fixed-seed 9 · purchase 10 · rare-slot 12 · select-ticket-excluded 4 · commands 10 · op-test-panel 4 · despawn-cleanup 5 · stats-weight-rare 4 · natural-expiry 5 · campfire-half-defaults 1 · campfire-half-60ticks 1 · campfire-half-90ticks 2) · 3000시드 희귀 8.47% · 각성석 20.63% · 모닥불 실측: 60틱(기존 40틱 주기 지점 경과)에도 14.0 유지 → 90틱(80틱 주기 도달)에 정확히 +1.0 HP(15.0) · **`T028NoMobTest` 12/12 PASS**(RoyMob 미설치 · chance 1.0 강제에도 5칸·희귀 0건·예외 0 · 희귀 오퍼 직접 생성 폴백 · 일반 품목 구매 정상 · `RoyMob연동=OFF`) · **`T028OldCfgTest` 13/13 PASS**(0.15.2 config-version 26 SHA-256 `ef3eed9ab68de10958d588cc7d530fb138a7760380ab5fc046afaed7a27f3c68` 동일 백업 `config-v0.15.2.bak.yml` · 백업에 26/40틱 원본 보존 · 새 config 27·80틱·frontier-trader 10종·trader 메시지 · 기존 0.15.2/0.15.1/0.15.0 설정 보존). |

---

## 0.15.2 패치 요약 (0.15.1 → 0.15.2 — 비전투 모닥불 휴식 회복 `campfire-rest` · `config-version 26`)

`RoyCore 1.7.6 · RoyVisual 0.2.1 · RoyMob 0.3.1 무변경 · DB 변경 없음` · 리소스팩 무변경.

| 항목 | 내용 |
|---|---|
| 신규 `CampfireRestService` | `com.roy.royrpg.rest.CampfireRestService` — 40틱(2초 · `campfire-rest.heal-interval-ticks`) 주기 태스크가 온라인 플레이어마다 `tickPlayer(Player)`로 판정. **발동 조건(모두 충족)**: `campfire-rest.enabled: true` · 생존/온라인(`!isDead()` · `getHealth() > 0`) · 체력 미만(`getHealth() < Attribute.MAX_HEALTH`) · **비전투 태세**(스킬 모드 F 체인 OFF — `SkillChainService.isEnabled(player)` 가 false. `CombatState` 는 스킬 피해 계산용 스레드 로컬 문맥이라 지속 태세가 아니어서 사용하지 않음 · `skills.input-mode: direct` 는 토글이 없어 최근 전투 시각으로만 판정) · **최근 전투 없음**(공격·피격 시각으로부터 `combat-cooldown-seconds` 기본 10초 경과) · **모닥불 근처**(반경 `radius` 기본 5블록 수평 · 수직 ±2블록 고정 안에 `Material.CAMPFIRE`/`SOUL_CAMPFIRE` + `BlockData instanceof Campfire && isLit()` 1개 이상). |
| 회복 처리 | `heal = campfire-rest.heal-amount`(기본 **1.0 HP = 반 하트**) · 영혼 모닥불(`SOUL_CAMPFIRE`)이면 `heal × soul-campfire-multiplier`(기본 1.0) · `Math.min(maxHealth, health + heal)` 적용(최대 체력 상한). 연출: 플레이어 머리 위(`+2.0`)에 부드러운 `Particle.HEART` **1개** + 액션바 `messages.campfire-rest-actionbar` = `🔥 모닥불의 온기로 체력이 회복되고 있습니다.` |
| 중단 조건 | 전투 태세(스킬 모드) ON · 공격/피격(`EntityDamageByEntityEvent` MONITOR ignoreCancelled — 공격자·피격자·**투사체 발사자** 플레이어 모두 기록 → 즉시 10초 쿨다운 갱신) · 모닥불 꺼짐/파괴/반경 이탈 · 최대 체력 도달 · `enabled: false`. |
| 메모리 정리 | `PlayerQuitEvent` + `RoyRPGPlugin.ConnectionListener.onQuit` 에서 플레이어별 마지막 전투 시각 제거 · `onDisable` 에서 `stop()` + `clearAll()`. `reloadRpg()` 에서 주기 태스크 재시작. |
| 검증 API | `tickPlayer(Player)` · `findLitCampfire(Location)` · `isInCombatCooldown(UUID)` · `isCombatStance(Player)` · `lastCombatAt(UUID)` · `markCombat(UUID)` · `markCombatAt(UUID, long)` · `debugSetLastCombat(UUID, long)` · `clearPlayer(UUID)` · `clearAll()` · `isRunning()` · `healCount()` · `trackedPlayers()` · `CampfireKind`/`CampfireHit` · `RoyRPGPlugin.campfireRest()` · 기동 로그 `모닥불휴식=ON(40틱/+1.0HP/반경5.0)`. |
| config | **`config-version 25 → 26`** — 0.15.1 config는 **`config-v0.15.1.bak.yml`**로 자동 백업 후 교체 · DB 유지. 새 키: `campfire-rest.enabled: true` · `heal-interval-ticks: 40` · `combat-cooldown-seconds: 10` · `radius: 5` · `heal-amount: 1.0` · `soul-campfire-multiplier: 1.0` · 새 메시지 `messages.campfire-rest-actionbar`. `RpgConfig`: `campfireRestEnabled()` · `campfireRestHealIntervalTicks()` · `campfireRestCombatCooldownMillis()` · `campfireRestRadius()` · `campfireRestHealAmount()` · `campfireRestSoulMultiplier()`. |
| 검증 | `./gradlew clean build --offline` 성공(`RoyRPG-0.15.2.jar` · 경고·에러 0) · Paper 26.3 build 278 4모듈 동시(RoyCore 1.7.6 · RoyRPG 0.15.2 · RoyVisual 0.2.1 · RoyMob 0.3.1) **`T027Test` 63/63 PASS · 예외 0**(버전·config-version 26 · 기본값 6종 · 액션바 문구 · 서비스 실행·리스너 등록 · 14.0→15.0(+1.0) → 40틱 뒤 15.0→16.0 → 17.0→18.0 반복 · HEART 1개(+2.0 높이)·액션바 · 꺼진 모닥불 `isLit=false` 무회복 → 다시 켜면 재개 · 반경 7.0블록 무회복/경계 5.0 회복 · 수직 ±2 회복/±3 무회복 · 스킬 모드 ON 무회복→OFF 재개 · 공격(플레이어)·피격(플레이어)·투사체 발사자 각각 쿨다운 + 9.9초 차단/10.1초 재개 · `combat-cooldown-seconds 2` 반영 · `PlayerQuitEvent` 정리 · `SOUL_CAMPFIRE` 기본 1.0→배율 2.0(+2.0)·최대 체력 클램프 · `enabled:false` 무회복→복구 재개 · 최대 체력/사망/체력 0 무회복 · 설정 복원·잔여 모닥불 0) · **`T027OldCfg` 12/12 PASS**(0.15.1 config-version 25 SHA-256 `a0058773…` 동일 백업 `config-v0.15.1.bak.yml` · config-version 26 · 새 키·메시지·런타임 접근자 · 기존 0.15.1 `special.elite.*`·0.15.0 `armor.*` 설정 보존). |

---

## 0.15.1 패치 요약 (0.15.0 → 0.15.1 — 정예(ELITE) 발광 기본 OFF · `elite_crest` 투구 유지 · `config-version 25`)

`RoyCore 1.7.5 · RoyVisual 0.2.1 · RoyMob 0.3.1 무변경 · DB 변경 없음` · 리소스팩 `resourcepack-v2.6.1` 동반 (에고 무기 5종 클린 `t1/t2` + 진천 대검 리셰이프 + `display` 확대).

| 항목 | 내용 |
|---|---|
| 정예 발광 기본 OFF | `special.elite.visual.glowing` 기본값 **`true → false`** (`config.yml` + `RpgConfig.specialEliteVisualGlowing()` 기본값). 지하·벽 뒤에 있는 정예가 벽을 뚫고 GOLD 발광하던 문제를 없앱니다 — `EliteVisualService.apply`는 `glowing=false`이면 `applyGlow()`를 호출하지 않아 `setGlowing(false)` 유지·`royrpg_elite_gold` 팀 엔트리 등록 없음. 기존 `customNameVisible` 디스플레이 네임(`[정예] …`)으로만 표시. |
| `elite_crest` 투구 유지 | 발광과 무관하게 전용 투구(`roymc:elite_crest` · PAPER + `item_model` · `attribute_modifiers` 비움 → 스탯 변동 0 · `setDropChance(HEAD, 0.0f)` + PDC `roymc:elite_equip` 사망 이중 제거 → 드랍 0%)는 그대로 장착됩니다. |
| 게이트(켜면 기존 동작) | `special.elite.visual.glowing: true`로 바꾸고 리로드하면 기존 GOLD 발광(`royrpg_elite_gold` 팀 + `setGlowing(true)` · 사망/제거/종료 시 팀 엔트리 100% 제거)이 그대로 동작합니다. `enabled: false`면 투구·발광 모두 미적용(기존 유지). |
| config | **`config-version 24 → 25`** — 0.15.0 config는 **`config-v0.15.0.bak.yml`**로 자동 백업 후 새 기본값(glowing `false`)으로 교체 · DB 유지 · 다른 키·메시지 변경 없음. |
| 검증 | `./gradlew clean build --offline` 성공(`RoyRPG-0.15.1.jar` · 경고·에러 0) · Paper 26.3 build 278 **`T026Test` 25/25 PASS · 예외 0**(버전·config-version 25 · glowing 기본 false · 정예 `isGlowing()==false`·팀 엔트리 없음·`trackedGlowCount()==0` · `elite_crest` PAPER+`item_model`+PDC+드랍 0.0f+attribute_modifiers 비움 유지 · 사망 드랍 제거 · `glowing=true` 토글 시 `setGlowing(true)`+`royrpg_elite_gold`(GOLD)+추적 1·사망 정리 · 되돌린 뒤 다시 OFF) · **`T026OldCfg` 7/7 PASS**(0.15.0 config SHA-256 동일 백업 `config-v0.15.0.bak.yml` + config-version 25 + glowing false + 기존 0.15.0 설정 보존). |

---

## 0.15.0 패치 요약 (0.14.4 → 0.15.0 — 전설 방어구 4세트: 염화·거신·뇌신·설원 × 4부위 = 16종 · 제작 공방 · 2/3/4세트 효과 · 4세트 풀셋 오라 · `config-version 24`)

- **아이템 16종** (`com.roy.royrpg.armor`): `LegendaryArmorSet`(flame 염화의 갑옷 · earth 거신의 갑옷 · storm 뇌신의 갑옷 · frost 설원의 갑옷) × `ArmorSlot`(helmet · chestplate · leggings · boots). 단일 부위 스펙은 **네더라이트와 동일**(방어력 투구 3 / 흉갑 8 / 레깅스 6 / 부츠 3 · 강인함 3.0) — 1~2부위만 섞어 입어도 바닐라 밸런스 유지. PDC `roymc:armor_set` · `roymc:armor_slot` · `roymc:armor_uid` · `roymc:armor_item = legendary` · `item_model roymc:{set}_{slot}` · **바닐라 공식 `equippable` 컴포넌트**(slot HEAD/CHEST/LEGS/FEET · `asset_id roymc:{set}` · equip_sound netherite · damageOnHurt/dispensable/swappable) · property `attribute_modifiers` 명시(네더라이트 기본값 제거 후 동일값) · 로어에 2/3/4세트 효과 · 짝꿍 에고 무기 · 제작식.
- **2/3/4세트 효과** (`LegendaryArmorService` — 10틱 주기 검사 + `PlayerArmorChangeEvent` 즉시 갱신 · transient 모디파이어 "없을 때만 추가/있을 때만 제거" 로 중복 누적·누수 0 · 3셋 해제 시 최대 체력 초과분 클램프):
  - **염화의 갑옷** (flame · 짝꿍 적염도): 2셋 **화염 저항** / 3셋 **최대 체력 +2** / 4셋 **적염도 화염 스킬 피해 +15%**
  - **거신의 갑옷** (earth · 짝꿍 진천): 2셋 **넉백 저항 +0.4** / 3셋 **최대 체력 +4** / 4셋 **진천 충격파 범위·피해 +20%**
  - **뇌신의 갑옷** (storm · 짝꿍 천뢰부): 2셋 **낙뢰 면역 + 이동속도 +5%** / 3셋 **최대 체력 +2** / 4셋 **천뢰부 연쇄 번개 +1타**
  - **설원의 갑옷** (frost · 짝꿍 빙월궁): 2셋 **동상·둔화 면역** / 3셋 **최대 체력 +2** / 4셋 **빙월궁 결빙·서리 지속 +50%**
  - **4세트 풀셋 전용 오라 파티클** (`armor.aura.enabled: true`, `interval-ticks: 12`): flame `FLAME`+`DUST #FF4500` · earth `DUST #D6B25E`+가벼운 먼지 · storm `ELECTRIC_SPARK`+`DUST #7CE8FF` · frost `SNOWFLAKE`+`END_ROD` — 바닐라 인챈트 보라 글린트와 구분되는 세트 색.
  - `LegendaryArmorListener`: 낙뢰 피해 면역(`EntityDamageEvent` LIGHTNING 취소) · 동상 피해 면역(FREEZE 취소 + `setFreezeTicks(0)`) · 둔화 부여 차단(`EntityPotionEffectEvent` SLOWNESS 취소 + 주기 제거) · 접속/리스폰/종료 정리.
- **4세트 스킬 강화 훅**: `EgoSkillService` — 적염도 `flame_path`·`flame_whirlwind` 피해 ×1.15 · 진천 `shockwave` 반경·피해 ×1.20 · 천뢰부 `chain_lightning` 최대 타수 +1 · 빙월궁 `frost_burst`·`frost_field` 둔화 지속 ×1.50 · `EgoFrostBowService.applyFrostHit(target, egoId, durationMultiplier)` 화살 둔화 ×1.50(4셋).
- **제작 (🛡️ 전설 방어구 공방)**: 해당 부위 **다이아몬드 방어구 1개(기존 인챈트 100% 승계 — 레벨 포함)** + **에고 파편 4개**(`armor.craft.fragment-cost`) + **해당 보스 전용 재료 1개**(`armor.craft.material-cost` · 염화의 핵/거신의 심장/뇌신의 정수/빙결의 결정) → 전설 방어구 1부위. 재료 부족 시 아무것도 소모하지 않고 이유 안내. 제작 결과는 인벤→바닥 드롭. `LegendaryArmorGui` 54칸(세트 4행 × 부위 4칸 · 재료 보유/충족 표시 · `handleClick`).
- **진입점**: `/royrpg armor`(별칭 `방어구` · 일반 플레이어) · **대장장이 NPC GUI 47번** `🛡️ 전설 방어구 공방` 버튼(기존 슬롯 보존) · **OP 테스트 패널 46번** `🛡️ 전설 방어구 테스트` → 27칸 서브페이지(4세트 풀셋 즉시 지급 `[10..13]` · 돌아가기 18 · 닫기 22 · 비-OP 거부) · `EgoRewardApiImpl` 에 `createLegendaryArmor(bossId, slotOrRandom)` · `legendaryArmorPlainName(ItemStack)` 구현.
- **config**: `config-version 23 → 24`(0.14.4 config는 `config-v0.14.4.bak.yml` 자동 백업) · `armor.enabled` · `armor.set-check.interval-ticks` · `armor.aura.{enabled, interval-ticks}` · `armor.craft.{fragment-cost, material-cost}` · 새 메시지 `armor-disabled` · `armor-craft-need-armor` · `armor-craft-need-fragment` · `armor-craft-need-material` · `armor-craft-success` · `test-armor-*`.
- **검증**: `./gradlew clean build --offline` 성공(`RoyRPG-0.15.0.jar` · 경고·에러 0) · **`T024Test` 104/104 PASS · 예외 0** · **`T024OldCfg` 12/12 PASS** · **`T024NoMob` 11/11 PASS** · `T023Test` 회귀 148/155(고정 버전 5건 + 진 보스 전설 방어구 신규 드랍으로 대기 보관함 2→3건 2건).

# RoyRPG CHANGELOG

`roy-rpg` 모듈(RoyRPG)의 버전별 패치 요약·config 변경 키·마이그레이션·자동 검증 결과를 최신순으로 정리한 문서입니다. 현재 기능·명령어·config·DB 문서는 [`README.md`](README.md)를 참고하세요.

전체 모듈 통합 변경 이력은 루트 [`CHANGELOG.md`](../CHANGELOG.md)에 있습니다.

---

## 0.14.4 패치 요약 (0.14.3 → 0.14.4 — 웨이브 4종 개선 · 보스 테스트 페이지 진(眞) 보스 버튼 · RoyMob 0.3.0 연동 서비스 · `config-version 23`)

`RoyMob 0.3.0`(진(眞) 보스 시스템)과 짝을 이루는 업데이트입니다. **RoyCore 1.7.5 · RoyVisual 0.2.1 · 리소스팩 `v2.5.0` 무변경 · DB 변경 없음.**

| 항목 | 내용 |
|---|---|
| ① 낮 햇빛 화상 면역 | 웨이브 몹(PDC `roymc:wave_mob`)은 태양에 타지 않습니다 — `WaveListener.onWaveMobCombust`가 **`EntityCombustEvent` 취소**(HIGHEST · 웨이브 몹만 · 일반 좀비는 그대로 탐) + `WaveService.spawnMob`에서 `Zombie`/`AbstractSkeleton`/`Phantom` 은 `setShouldBurnInDay(false)`(이중 차단). `EntityDeathEvent`·기존 추적 로직 변화 없음. |
| ② 나팔 위치 이탈 회복(리쉬) | `wave.leash.{enabled: true, max-distance: 48.0, heal-percent-per-second: 5.0}` — 웨이브 시작(나팔 분) 좌표(`session.center`)에서 **48블록(3D) 이상 이탈**한 웨이브 몹은 **초당 최대 체력의 5%씩 서서히 회복**(`tickSession`의 `tickLeash` — 실시간 경과 비례 누적 · 최대 체력 상한 · 범위 안으로 돌아오면 즉시 중지). **지형 변경·텔레포트 없음.** 진단 `WaveSession.leashHealed()`. |
| ③ 도전장의 뿔피리 드랍 확률 하향 | `wave.drops.elite-horn-chance: 0.20 → 0.05`(5%) · `wave.drops.boss-horn-chance: 1.0 → 0.30`(30%) — `RpgConfig` 기본값·`config.yml` 동시 갱신(정예/보스 처치 드랍 `SpecialMobListener.rollWaveHornDrop`). |
| ④ 웨이브 전용 파티 난이도 배율 | `wave.party-hp-multiplier: {"1":1.0, "2":1.5, "3":2.0, "4":2.5}` · `wave.party-atk-multiplier: {"1":1.0, "2":1.1, "3":1.2, "4":1.3}` (5인 이상은 4인 값 폴백 · `tower.scaling.party-hp-multiplier` 와 동일 패턴). 웨이브 시작 시 참가자(파티 자동 참여 포함) 수로 계산해 세션에 1회 고정 → `spawnMob`의 `applyPartyScaling`이 생성 몹의 `MAX_HEALTH`·`ATTACK_DAMAGE` 기본값에 곱하고 체력을 최대치로 채웁니다. **시작 안내 메시지에 배율 표시**: `🌊 Frontier Wave 시작! 총 {waves}웨이브 · 제한 {time}초 · 참가자 {participants}명 · 난이도 HP ×{hp_mult} / 공격 ×{atk_mult}` (합류 안내 `wave-joined`에도 동일 표시 · `WaveService.formatMultiplier`). 진단 `WaveSession.hpMultiplier()/atkMultiplier()`. |
| ⑤ `/royrpg test` 👹 보스 테스트 페이지 | 서브페이지 **36칸**으로 확대 + **진(眞) 보스 4종 즉시 소환 버튼 `[19..22]`**(ignis · gigantos · ragnar · nivea — `[진]` 이름 · 확정 0강 에고 무기 로어 · `RoyMobHook.spawnBoss(…, "true")` · 구버전 RoyMob 이면 실패 안내). 기존 일반 보스 `[10..13]` · 일괄 제거 `[15]` 유지, 돌아가기 `27` · 닫기 `31` 로 이동. `EgoTestPanelGui.trueBossIdForSlot(slot)` 공개. |
| ⑥ RoyMob 0.3.0 연동 (`EgoRewardApi`) | 새 `com.roy.roymob.api.EgoRewardApi` 구현 `com.roy.royrpg.ego.EgoRewardApiImpl`(0강 미귀속 에고 무기 `createEgoWeapon(egoId, level)` · 각성석 `createAwakeningStone(amount)` · 표시 이름 2종)을 `RoyMobEgoRewardRegistrar` 가 ServicesManager 에 등록합니다. RoyMob 은 softdepend 라 RoyRPG 다음에 활성화될 수 있어 **1틱 뒤부터 10틱 간격으로 최대 40회 재시도**(`registerEgoRewardWhenReady` · RoyMob 미설치면 첫 시도에서 중단 · Registrar/EgoRewardApi 클래스 자체를 로드하지 않아 안전). `onDisable`에서 `ServicesManager.unregisterAll(this)`. `RoyMobHook.spawnBoss(…, tier)` · `trueBossPlainName(bossId)` · `registerEgoRewardService(plugin)` 추가. |
| 설정·메시지 | **`config-version 22 → 23`**(0.14.3 config 는 **`config-v0.14.3.bak.yml`** 자동 백업 후 교체 · DB 유지) · 새 키 `wave.leash.*` · `wave.party-hp-multiplier` · `wave.party-atk-multiplier` · `wave.drops.elite-horn-chance: 0.05` · `boss-horn-chance: 0.30` · `wave-started`/`wave-joined` 메시지에 `{hp_mult}`/`{atk_mult}` 추가 · `RpgConfig` 접근자 `wavePartyHpMultiplier/AtkMultiplier` · `waveLeashEnabled/MaxDistance/HealPercentPerSecond`. |
| 자동 검증 | Paper 26.3 build 278 · 4모듈 동시 **`T023Test` 155/155 PASS**(웨이브: `shouldBurnInDay=false` · `EntityCombustEvent` 캔슬(웨이브 몹만) · 4인 파티 세션 hp 2.5/atk 1.3 + 시작 메시지 `난이도 HP ×2.5 / 공격 ×1.3` + 좀비 HP 20→50 · ATK ×1.3 · 60m 이탈 후 1초(~5%/s) 회복·텔레포트 없음 → 범위 복귀 후 회복 중지 · 뿔피리 기본 0.05/0.30·게이트(1.0/0.0)·표본 300/150 · `/royrpg test` 보스 서브페이지 36칸·진 보스 슬롯 19~22·클릭 소환 · `EgoRewardApi` 등록) · **`T023OldCfg` 16/16 PASS**(0.14.3 config-version 22 → `config-v0.14.3.bak.yml` SHA-256 동일 백업 + config-version 23 + 새 키 · RoyMob 0.2.2→0.3.0 승계 포함) · **`T022Test` 회귀 102/107**(실패 5건은 고정 버전·config-version 단정뿐) · **`T021Test` 회귀 129/135**(실패 6건은 고정 버전·config-version 단정뿐) · **RoyRPG 단독(RoyMob 미설치) 기동 예외 0** · `./gradlew clean build --offline` 성공(`RoyRPG-0.14.4.jar` · 경고·에러 0) |

> **업그레이드 참고 (0.14.3 → 0.14.4)**
> - jar 교체 + `RoyMob-0.3.0.jar` 동반. `plugins/RoyRPG/config.yml`(config-version 22)은 **`config-v0.14.3.bak.yml`** 로 자동 백업되고 0.14.4 기본 config 가 생성됩니다. 직접 바꾼 값이 있으면 백업에서 옮겨 주세요. DB는 그대로입니다.
> - 웨이브 난이도가 파티 인원에 따라 오르므로 혼자 하던 플레이어는 기존과 동일(`×1.0`), 4인 파티는 체력 2.5배·공격 1.3배가 됩니다. `wave.party-*-multiplier` 로 언제든 조정할 수 있습니다.

---

## 0.14.3 패치 요약 (0.14.2 → 0.14.3 — XP 보스바 ↔ RoyMob 보스바 충돌 해소 · 정예 ELITE 외형 · 정예 처치 시 마을 귀환 주문서 확률 드랍 · `config-version 22`)

인게임 피드백: “보스 잡을 때 경험치 보스바가 보스바랑 겹친다” · “정예가 보스랑 비슷해서 구분이 안 된다” · “정예 잡으면 가끔 뿔피리 같은 거 주잖아? 마을 귀환 주문서도 가끔 드랍되게 해줘”. 리소스팩 **`v2.5.0`**(정예 전용 투구 `roymc:elite_crest` 64×64 추가)과 짝을 이룹니다. **RoyCore 1.7.5 · RoyVisual 0.2.1 무변경 · DB 변경 없음.**

| 항목 | 내용 |
|---|---|
| ① XP 보스바 충돌 해소 | `RoyMob`(0.2.2)의 `RoyMobApi.isBossBarVisibleTo(uuid)` 를 `RoyMobHook`/`RoyMobBridge` 로 softdepend 조회(미설치·구버전 RoyMob·LinkageError 시 false → 기존과 100% 동일). `XpBossBarService`에 5틱 주기 감시 태스크 추가(`start()`/`stop()`/`isBossSuppressionTaskRunning()`): 보스바가 보이면 현재 경험치 보스바를 `hideBossBar` 로 숨기고(보던 문구·진행률 보관 · 보스전 중 획득 XP 는 최신 문구만 보관하고 표시 보류), 보스가 죽거나 플레이어가 64블록 밖으로 벗어나 보스바가 사라지면 `false` 가 되어 **보관해 둔 경험치 보스바를 자동으로 다시 표시**(`show` 재사용 · 60틱 타이머 재시작). `xp-bossbar.hide-during-boss: true`(기본) · 설정 OFF 면 숨기지 않음 · 진단 `isBossSuppressed(uuid)` · `refreshBossSuppression(player)` (public — 자동 검증용). Wave 보스바 억제(0.8.0)보다 뒤에 적용되며 Wave 참여 중이면 복구하지 않음. |
| ② 정예(ELITE) 외형 | 새 `com.roy.royrpg.special.EliteVisualService` — `ELITE` 승격 시(`SpecialMobFactory.promote`) **전용 투구 `roymc:elite_crest`**(base `PAPER` + `item_model` · `attribute_modifiers` 제거 → **스탯 변동 0** · `setDropChance(HEAD, 0.0f)` · PDC **`roymc:elite_equip`** 사망 드랍 목록 이중 제거 → 드랍 0% 절대 보장) + 메인 스코어보드 전용 팀 **`royrpg_elite_gold`**(`NamedTextColor.GOLD`) 등록 + `setGlowing(true)` — 보스 `RED` 와 색으로 구분. 팀 이름은 `royrpg_elite_<색 소문자>`(설정 색 변경 시). **사망(`handleSpecialDeath`) · 무효화 틱(`auraTick`) · 서버 종료(`stop` → `cleanupAll`) 시 팀 엔트리 100% 제거**, 기동 시 잔여 `royrpg_elite_*` 엔트리 청소, 청크 재로드(`registerIfSpecial`) 시 ELITE 외형 재적용. `BOSS` 등급엔 미적용. `special.elite.visual.{enabled: true, glowing: true, glow-color: GOLD, helm-model: "roymc:elite_crest"}`. |
| ③ 정예 처치 시 마을 귀환 주문서 확률 드랍 | `SpecialMobListener.handleSpecialDeath`(ELITE 한정) — `special.elite.return-scroll-chance`(기본 **0.15** · 0 이면 비활성) 확률로 `RoyCore` `PortalItemFactory.createScrolls(1)` 재사용한 마을 귀환 주문서 1장을 기존 뿔피리(`rollWaveHornDrop`)와 같은 드랍 목록에 추가(RoyCore 미초기화 시 안전 생략). 실제 `EntityDeathEvent` 경로와 `handleSpecialDeath` 직접 호출 모두 동작. |
| 설정·코드 | **`config-version 21 → 22`**(0.14.2 config 는 **`config-v0.14.2.bak.yml`** 자동 백업 후 교체 · DB 유지) · 새 키 `xp-bossbar.hide-during-boss` · `special.elite.return-scroll-chance` · `special.elite.visual.*` · `RpgConfig` 접근자 `xpBossBarHideDuringBoss()` · `specialEliteVisualEnabled()/Glowing()/GlowColorName()/GlowColor()/HelmModel()` · `specialEliteReturnScrollChance()`. `RoyRPGPlugin.specialMobListener()` 공개. |
| 자동 검증 | Paper 26.3 build 278 · 4모듈 동시 **`T022Test` 107/107 PASS**(xp 보스바: 보스바 표시 중 숨김 · 보스전 중 XP 획득 보류 · 보스 제거 시 최신 문구로 복구 · 64블록 이탈 시 복구 · 설정 OFF 시 숨기지 않음 · 태스크 동작 / 정예 외형: `elite_crest` item_model·이름·PDC·attribute_modifiers 빈값·HEAD 드랍확률 0.0f · `royrpg_elite_gold`(GOLD) 엔트리·setGlowing · 사망 시 장비 드랍 제거·팀 엔트리 100% 제거·cleanupAll · BOSS 등급 미적용 · 설정 OFF / 귀환 주문서: 확률 1.0 시 1장(`isScroll`·이름) · 0.0 시 0장 · 실제 사망 이벤트 드랍 Entity 1개) · **`T022NoMob` 10/10 PASS**(RoyMob 미설치 폴백 — XP 보스바 정상 표시·억제 안 함·예외 0) · **`T022OldCfg` 13/13 PASS**(0.14.2 config SHA-256 동일 백업 + `config-version 22` + 새 키) · **`T021Test` 회귀 129/135**(실패 6건은 고정 버전·config-version 단정뿐) · `./gradlew clean build --offline` 경고·에러 0건(`RoyRPG-0.14.3.jar`). |

---

## 0.14.2 패치 요약 (0.14.1 → 0.14.2 — 일일 퀘스트 리롤 횟수 1회 → 2회 상향 · `config-version 21`)

Roy님 요청: "하는김에 일일 퀘스트 리롤을 1회 -> 2회로 늘리는것도 같이" — 0.12.1에서 만든 슬롯 2 일일 리롤(`royrpg_daily_quest_meta` · 게시판 🔄 버튼 · `/royrpg quest reroll`)의 기본 하루 횟수를 **1 → 2회**로 올렸습니다. **RoyCore 1.7.5**(일일 무료 귀환주문서)·**RoyMob 0.2.1**(보스 위치 표시)은 이번 배포의 별도 항목이며 리소스팩(`v2.4.2`)·RoyVisual(0.2.1) 변경 없음. DB 스키마 변경 없음(테이블 20개 그대로).

| 항목 | 내용 |
|---|---|
| 기본 리롤 횟수 2회 | `quests.daily.reroll-limit` 기본값 **1 → 2** (`RpgConfig.questRerollLimit()` 기본 2 · 0~10 범위는 그대로라 config로 언제든 변경 가능). 0.12.1의 원자적 소모(`consumeDailyQuestReroll` — `reroll_count < limit`일 때만 +1) · 되돌리기(`refundDailyQuestReroll`) · OP 무제한(`reroll-op-bypass-limit: true`)은 그대로 동작해 하루 2회까지 성공하고 3회차부터 `ALREADY_USED`로 차단됩니다. |
| GUI 버튼 동적 표시 | 게시판 하단 🔄 버튼 제목이 `남은 횟수/한도`로 표시됩니다 — `🔄 오늘의 미션 리롤 (2/2)` → `(1/2)` → `(0/2)`(소진 시 GRAY_DYE). 로어에 `오늘 남은 리롤: 2/2` · 소진 시 `오늘 리롤 횟수(2회)를 모두 사용했습니다` · 게시판 안내 BOOK 줄도 `하루 2회 무료 리롤` 로 config 값을 따릅니다. |
| 안내 메시지 동적 표시 | `quest-reroll-success`에 `· 남은 리롤 {remaining}/{limit}` 추가(성공 시 `1/2` → `0/2`), `quest-reroll-used`를 `오늘의 리롤 횟수({limit}회)를 모두 사용했습니다. (다음 리롤은 05:00 KST)`로 변경 — `daily-limit`을 3으로 바꾸면 GUI·메시지·차단 기준이 모두 3회로 따라갑니다. |
| 기동 로그·정보 | 기동 로그 `하루 N회 리롤`(현재 limit 동적) · `/royrpg info`에 0.14.2 줄 추가 · 도움말 문구의 `하루 1회` → `하루 quests.daily.reroll-limit회 기본 2회`. |
| config·메시지 | **`config-version 20 → 21`** (0.14.1 config는 **`config-v0.14.1.bak.yml`** 자동 백업 후 교체 · DB 유지) · `quests.daily.reroll-limit: 2` · `messages.quest-reroll-success`/`quest-reroll-used` 갱신. |
| 자동 검증 | Paper 26.3 build 278 · 4모듈 동시(RoyCore 1.7.5 · RoyRPG 0.14.2 · RoyVisual 0.2.1 · RoyMob 0.2.1) **`T021Test` 135/135 PASS** — 기본값 `reroll-limit 2` · 디스크 config `config-version: 21`·`reroll-limit: 2` · 메시지 자리표시자 · **리롤 1회차(남은 1/2·DB count 1·버튼 LIME `(1/2)`) → 2회차(남은 0/2·DB count 2·버튼 GRAY `(0/2)`·로어 `오늘 리롤 횟수(2회)를 모두 사용했습니다`) → 3회차 차단(`ALREADY_USED`·메시지·퀘스트/DB 불변)** · 재접속 유지 · **GUI 클릭 3회차(2/2→1/2→0/2→차단, 리오픈 버튼 색·문구)** · `reroll-limit 3` 동적 변경(3/3→2/3→1/3→0/3→4회차 차단 메시지 `3회`) · 예외 0건. **`T021OldCfg`(0.14.1 config-version 20 승계) 19/19 PASS** — `config-v0.14.1.bak.yml` 바이트 동일 백업(old `reroll-limit: 1` 포함) + config-version 21 + `reroll-limit 2` · `questRerollLimit()==2`. `./gradlew clean build --offline` 경고·에러 0건. |

> **업그레이드 참고 (0.14.1 → 0.14.2)**
> - jar만 교체하면 `plugins/RoyRPG/config.yml`(config-version 20)은 **`config-v0.14.1.bak.yml`**로 자동 백업되고 0.14.2 기본 config(config-version 21 · `quests.daily.reroll-limit: 2` · 갱신된 `quest-reroll-*` 메시지)가 생성됩니다. 직접 바꾼 값이 있으면 백업에서 옮겨 주세요. DB(일일 퀘스트·리롤 기록 포함)는 그대로이며 `royrpg_daily_quest_meta.reroll_count`가 0·1인 플레이어는 0.14.2에서 하루 한 번 더 리롤할 수 있습니다. 백업 파일을 옮겨 쓰지 않고 예전 `reroll-limit: 1`을 유지하면 예전처럼 하루 1회로 동작합니다.

---


## 0.14.1 패치 요약 (0.14.0 → 0.14.1 — 에고 무기 강화 재료 역할 분리: 1~3강 각성석 전용 · 4~5강 보스 전용 재료 전용 · config-version 20)

**RoyCore 1.7.4 · RoyVisual 0.2.1 · RoyMob 0.2.0(설정 주석만 갱신 · 버전 유지) · 리소스팩 무변경** · 수정 모듈: `roy-rpg/`.

| 항목 | 내용 |
|---|---|
| 역할 분리 규칙 | **에고 파편** = 무기 제작(기존 유지) · **각성석** = **1~3강**(현재 0·1·2강 → 1·2·3강) 전용 · **보스 전용 재료 4종**(RoyMob) = **4~5강**(현재 3·4강 → 4·5강) 최종 각성 전용. 적염도→`ember_core`(염화의 핵) · 진천→`colossus_heart`(거신의 심장) · 천뢰부→`storm_essence`(뇌신의 정수) · 빙월궁→`frost_crystal`(빙결의 결정). **갓이터**는 `boss-material-id: ""` → 4~5강도 각성석(추후 ID를 넣으면 바로 전환). **RoyMob 미설치**·빈 ID·모르는 ID는 각성석으로 안전 폴백. |
| 검증 로직 (`EgoEnhanceRequirement` · `EgoService.enhance`) | 새 클래스 `EgoEnhanceRequirement`가 현재 단계에서 다음 강화에 필요한 재료(`Requirement(kind, materialId, plainName, cost, legacyDual)`)를 계산. 1~3강 목표는 각성석만, 4~5강 목표는 `boss-material-id` + RoyMob 설치 시 해당 재료만 소모(각성석·다른 무기 보스 재료 거부·소모 없음·`NO_STONE`). 실패 시에도 필요 재료 1회분 소모·단계 유지. RoyMob 재료 이름은 앞 이모지를 떼어 평문(`염화의 핵`)으로 표시. |
| 모드 스위치 | `ego.enhance.material-mode`: `tier-split`(기본) \| `legacy`(0.14.0 이전 — 전 단계 각성석 · RoyMob `replace-awakening-stone=true` 이면 해당 무기의 전용 재료 허용). tier-split 기본 모드에서는 RoyMob `replace-awakening-stone` 스위치를 무시(충돌 없음 · 하위 호환 유지 · RoyMob config 주석에 명시). |
| 강화 모루 GUI (`EgoAnvilGui`) | 안내 아이템·버튼 로어에 `필요 재료: 각성석 1개` / `필요 재료: 염화의 핵 1개` · `보유: N개`(가방+재료 칸) · `재료 칸: 1개 (염화의 핵)` / `비어 있음` / `…이(가) 아닙니다` 표시. 재료 칸 검증(`validateInputs`)이 단계별 재료를 강제하고 잘못된 재료는 돌려주며 `ego-enhance-wrong-material`(4~5강에는 {material}만 · 필요/보유) 또는 `ego-enhance-wrong-stone-tier`(이 단계에는 각성석만 · `{hint}`) 안내. 쉬프트 클릭도 각성석·보스 재료를 재료 칸으로 옮긴 뒤 다음 틱 검증. |
| 도감 · 무기 로어 | `EgoCodexGui`: `1~3강: 각성석 1개` · `4~5강 재료: 염화의 핵`(무기별) · 갓이터 `4~5강 재료: 각성석 1개 (전용 보스 없음)` · RoyMob 미설치 시 `(RoyMob 미설치 → 각성석)`. 무기 아이템 로어(`EgoItemFactory`): `강화: 1~3강 각성석 1개 · 4~5강 염화의 핵 1개 (최대 5강)`. 대장장이 각성석 교환 안내(`EgoNpcGui`)도 역할 분리 문구로 갱신. |
| RoyMob 연동 (`RoyMobHook`/`RoyMobBridge`) | `bossIdForMaterialId(materialId)` · `isMaterialId(item, materialId)` 추가(RoyMobApi의 `bossIds`·`materialIdForBoss`·`materialBossId`·`isMaterial`만 사용 · RoyMob 미설치 시 null/false). |
| config·메시지 | `config-version **19 → 20**`(0.14.0 config는 `config-v0.14.0.bak.yml` 자동 백업 후 교체 · DB 유지 · 테이블 20개 그대로) · `ego.enhance.material-mode: "tier-split"` · `ego.weapons.<id>.boss-material-id`(flame_sword `ember_core` · thunder_axe `storm_essence` · frost_bow `frost_crystal` · jincheon `colossus_heart` · god_eater `""`) · 새 메시지 `ego-enhance-need-material` · `ego-enhance-wrong-material` · `ego-enhance-wrong-stone-tier` · `ego-enhance-fail`에 `{material}`/`{cost}` 추가 · `/royrpg info`에 0.14.1 줄 추가. |
| 자동 검증 | Paper 26.3 build 278 · `./gradlew clean build --offline` 성공(`RoyRPG-0.14.1.jar` · 경고·에러 0건). **`T020Test`(4모듈 동시: RoyCore 1.7.4 · RoyRPG 0.14.1 · RoyVisual 0.2.1 · RoyMob 0.2.0) 153/153 PASS** — 설정·requirement 표(5종×5단계) · 4무기 0→3 각성석 성공/보스 재료 거부 · 3→5 보스 재료 성공/각성석·다른 재료 거부 · 실패 시 재료 소모·단계 유지 · 갓이터 0→5 각성석 · 모루 로어(필요 재료/보유/재료 칸)·검증 반려·attempt · 도감 5종 4~5강 재료 줄 · 무기 로어 · legacy 모드(양방향) · `/royrpg info` · **`T020NoMobTest`(RoyMob 미설치) 47/47 PASS** — 5종 4~5강 각성석 폴백·모루·도감 문구 · **`T020OldCfgTest`(0.14.0 config 승계) 12/12 PASS** — `config-v0.14.0.bak.yml` 백업·새 config 20 적용·동작 확인 · `T018Test` legacy 모드 회귀 200/206(실패 6건은 버전·config-version 고정 단정뿐 · 기능 실패 0 · 예외 0). |

---

## 0.14.0 패치 요약 (0.13.0 → 0.14.0 — RoyMob 연동: 무한의 탑 5/10층 보스 · 에고 무기 선택 교환권 · OP 테스트 패널 보스 소환 · 전용 재료 대체 강화 · config-version 19)

**RoyCore 1.7.4 · RoyVisual 0.2.1 무변경** · **RoyMob 0.1.0 신규**(`softdepend: [RoyMob]`) · 리소스팩 v2.3.0(전용 재료 4종 텍스처).

| 항목 | 내용 |
|---|---|
| 무한의 탑 5층 단위 BOSS (RoyMob softdepend) | `floor % 5 == 0` BOSS 층 → `RoyMobApi`로 보스 4종(`ignis`·`gigantos`·`ragnar`·`nivea`) 중 랜덤 1종 소환. 스탯은 동급 기본 스펙 × **층수/파티 공통 배율** `min(tower.max-hp-multiplier, 1+(floor-1)×tower.hp-per-floor) × tower.party-hp-multiplier(인원)` (HP는 바닐라 `MAX_HEALTH` 상한 1024 · 공격력 `14×(1+(배율-1)×0.5)`). 엔티티 PDC `roymc:tower_mob = sessionId`로 기존 `TowerListener` 처치 처리 재사용. **RoyMob 미설치/false/소환 실패 → 기존 바닐라 보스 폴백**(`currentBossId=null`). |
| 5층 단위 보상 (파티 개인별) | 클리어 시 참여 파티원 전원에게 **개인별** 각성석 `tower.boss.reward-awakening-stone`(1) + 해당 보스 전용 강화재료 `reward-boss-material`(1) 확정 지급(`RoyCore AttendanceService.grantItemsSafely` — 인벤 가득 차면 대기 보관함 → `/royrpg ego claim`). |
| 10층 최초 1회 클리어 교환권 | `floor == 10` 첫 클리어인 플레이어에게만 **`에고 무기 선택 교환권`** `tower.boss.floor-10-first-clear-ticket`(1)장. DB **`royrpg_tower_milestones(player_uuid, milestone, claimed_at)`**(`milestone=floor_10_ego_ticket`, `INSERT OR IGNORE` 원자 기록 · 플레이어별 영구 1회). 이미 받은 사람·재도전 시 각성석+전용 재료만 + "이미 받았습니다" 안내. (기존 `royrpg_tower_first_clear`와 별개 테이블 — 이름 충돌 때문에 `royrpg_tower_milestones`로 명명.) 기존 first-clear 보상(5/10/15/20)은 그대로 유지. |
| `에고 무기 선택 교환권` (`EgoSelectGui`) | 아이템: `ego.items.select_ticket`(PAPER · `🎟 에고 무기 선택 교환권` · PDC `roymc:ego_item_type=select_ticket`) · **우클릭** → 27칸 선택 GUI(활성 에고 무기 5종 `적염도·천뢰부·빙월궁·진천·갓이터` config 자동 순회, 11~15번) → 클릭 즉시 교환권 1장 소모 + 해당 무기 1자루(0강·미귀속). 교환권 없음/미활성/빈칸/닫기 처리. |
| 전용 재료 강화 대체 | `RoyMob` `replace-awakening-stone`(기본 false)이 true면 `EgoService.enhance`·강화 모루(`EgoAnvilGui`)에서 **해당 무기의 보스 재료**를 각성석 대신 소모 허용(각성석도 계속 사용 가능 · 다른 무기 재료·갓이터는 불가). 메시지 `ego-enhance-need-stone`을 `{cost}` 표기로 변경. |
| OP 테스트 패널 확장 | 54칸 레이아웃·기존 슬롯 전부 유지 + **36번 `🎟 에고 무기 선택 교환권 1장 지급`** · **44번 `👹 보스 테스트 (소환/제거)`** → 27칸 서브페이지(10~13 보스 4종 즉시 소환 · 15 활성 보스 일괄 제거 · 18 돌아가기 · 22 닫기, `RoyMob` 미설치 시 빨간 안내 + 클릭 시 `test-boss-unavailable`). |
| 명령어 | `/royrpg ego claim`(일반 플레이어 · RoyCore 대기 보관함 수령) · `/royrpg ego give <플레이어> ticket [수량]`(admin · 별칭 `교환권`/`select_ticket`) · `/royrpg info`에 0.14.0 줄·테이블 20개·`royrpg_tower_milestones` 추가 · 탭 완성 갱신 · `/royrpg reset <플레이어> tower`가 마일스톤도 삭제. |
| config·메시지 | `config-version **18 → 19**`(0.13.0 config는 `config-v0.13.0.bak.yml` 자동 백업 후 교체 · DB 유지) · `tower.boss.*`(enabled·reward-awakening-stone·reward-boss-material·floor-10-first-clear-ticket) · `ego.items.select_ticket` · 새 메시지 `tower-boss-reward`·`tower-boss-ticket`·`tower-boss-ticket-already`·`ego-select-ticket-*`·`ego-claim-*`·`test-select-ticket-given`·`test-boss-*`. |
| 자동 검증 | Paper 26.3 build 278 · `T018Test`(RoyCore 1.7.4 + RoyRPG 0.14.0 + RoyVisual 0.2.1 + RoyMob 0.1.0) **206/206 PASS**, 예외 0건 — 파티 2인 5층 보스 개인별 각성석+재료 · 10층 최초 1회 교환권(DB 행 2개)·재도전 시 교환권 0·각성석+재료 · 15층 교환권 없음 · 인벤 가득 참 → 대기 보관함 → `/royrpg ego claim` · 선택 GUI 우클릭→선택→1장 소모+무기 지급→교환권 없음 거부→비활성 제외 · 패널 36/44 버튼·서브페이지 소환/제거 · 강화 모루 false/true 대체 · `/royrpg info`·탭 · 도감·대장장이·제작 회귀. `T018NoMob`(RoyMob 미설치) **22/22 PASS** + 0.13.0 config 승계(백업 `config-v0.13.0.bak.yml`) **24/24 PASS** — 바닐라 보스 폴백·새 보상/교환권 없음·기존 first-clear 유지·패널 44 안내. 컴파일 경고·에러 0건. |

## 0.13.0 패치 요약 (0.12.2 → 0.13.0 — 에고 무기 도감 GUI · OP 원클릭 테스트 패널 · 기동 로그 버전 동적 출력 · config-version 18)

**RoyCore 1.7.4 · RoyVisual 0.2.1 · 리소스팩 v2.2.1은 함께 배포**합니다(수정 모듈: `roy-rpg/` 전용 · 리소스팩 파일 변경 없음).

| 항목 | 내용 |
|---|---|
| 에고 무기 도감 (`/royrpg ego codex`) | **탭 완성**(`ego` → `codex`) + 별칭 `도감` · **일반 플레이어도 사용 가능**(대장장이 GUI의 `📖 에고 무기 도감` 버튼과 같은 `EgoCodexGui`). 27칸 · config에서 활성화된 무기를 `EgoWeapon.values()` 순서로 자동 순회(`ego.weapons.<id>.enabled`) · 실제 `item_model` tier0 아이콘 · 로어에 **착용 조건(Lv)·사거리·기본/5강 공격력·공속·패시브·좌클릭/우클릭(빙월궁은 Shift+좌클릭) 스킬명·설명·쿨타임·각성 효과(3강 t1·5강 t2·누적 공격력·쿨감 -25%)**. 표시 수치는 모두 config에서 실시간 계산 — 적염도 10.0→26.0 / 천뢰부 14.0→34.0 / 빙월궁 활 드로우 비례(+16) / 진천 16.0→42.0·0.88회/s / 갓이터 9.0→25.0. |
| 외형 미리보기 | 도감에서 무기 아이콘 클릭 → 27칸 미리보기 GUI(`t0` 0~2강 · `t1` 3~4강 · `t2` 5강 외형을 각각의 `item_model`로 표시 · 강화 누적·쿨감 로어) · `◀ 도감으로 돌아가기`(18) · 닫기(22). |
| 대장장이 GUI | 54칸 레이아웃 유지 — 비어 있던 하단 중앙 **49번 칸**에 `📖 에고 무기 도감`(BOOK) 버튼 추가 → 클릭 시 도감 오픈. 기존 제작 9/11/13/15/17 · 각성석 교환 20 · 입장권 24 · OP 재료 28/30/32 · OP 무기 36/38/40/42/44 · 닫기 53 동작 100% 보존. |
| OP 원클릭 테스트 패널 (`/royrpg test`) | OP 또는 `royrpg.admin` 전용(일반 유저 차단 메시지 · GUI 직접 클릭도 서버단 재검증 · 콘솔은 player-only). 54칸 — `10~14` 에고 5종 **0강** 즉시 지급 · `19~23` **5강** 즉시 지급 · `28` 내 에고 스킬 쿨타임 즉시 초기화(`SkillCooldownService.clearPlayer`) · `30` 각성석 10개 · `32` 에고 재료 10개 · `34` 무한의 탑 입장권 5장(`TowerItemFactory.give`) · `38` 현재 월드 낮/밤 전환(낮→18000 · 밤→1000) · `40` 맑음/비 전환 · `42` 내 구역 경계 미리보기(RoyCore `ZoneService.showBoundary` · 없으면 `/roycore zone show` 안내) · `49` 닫기. 지급은 기존 `EgoService.grantOpTestItem(…, level)` 오버로드 재사용. |
| 표시 버그 수정 | 서버 기동 로그 `RoyRPG 활성화 완료 — 0.12.1 …` → **`getPluginMeta().getVersion()` 동적 출력**(0.13.0). 구버전 config 백업 로그의 고정 버전 문자열도 동적 출력으로 정리(RoyCore 1.7.4 포함). |
| config·메시지 | `config-version 17 → 18`(0.12.2 config는 `config-v0.12.2.bak.yml` 자동 백업 후 교체 · DB 유지) · 새 메시지 `messages.test-cooldown-reset` · `test-ticket-given` · `test-time-day` · `test-time-night` · `test-weather-clear` · `test-weather-rain` · `test-zone-unavailable` · `ego-usage-admin` 갱신 · `/royrpg info`에 0.13.0 줄 추가. |
| 자동 검증 | Paper 26.3 build 278 · 신규 서버 `T017Test` **205/205 PASS** + 0.12.2 config 승계 **207/207 PASS** — 도감 열기/권한/비활성 아님·5종 로어 전 수치·item_model tier0/t1/t2·미리보기/뒤로가기·대장장이 49 버튼+기존 슬롯/제작/교환/OP 지급/입장권 회귀·탭 완성·패널 권한(일반 유저 차단)·0강/5강 지급·쿨타임 초기화(본인만)·각성석/재료/입장권·낮밤/맑음비·구역 경계 미리보기(파티클)·강화 성공/실패·`/royrpg info` 회귀. 예외 0건 · 컴파일 경고 0건. 회귀: T016 153/153 · T170 234/234 PASS. |

## 0.12.2 패치 요약 (0.12.1 → 0.12.2 — 빙월궁 화살 0개 수정 · 얼음 연발 레이캐스트 · Shift+좌클릭 표기 · 장판 파티클 · 진천 스킬명/사운드 · 에고 5종 밸런스 · 대장장이 GUI item_model · NPC/블록 개편 · config-version 17)

**RoyCore 1.7.0 · RoyVisual 0.1.1은 변경 없이 그대로** 함께 배포합니다 (수정 모듈: `roy-rpg/` 전용).

| 항목 | 내용 |
|---|---|
| 빙월궁 화살 0개 버그 수정 | 우클릭 시점 임시 화살 주입은 바닐라 클라이언트가 우클릭 순간 자기 인벤토리(화살 0)로 `BowItem.use → getProjectile`을 먼저 판정해 시위 당김 상태로 못 들어갑니다. → **빙월궁을 주손에 들고 있는 동안 PDC 태그 임시 화살 1개를 사전 유지**(`maintainFor`): 접속 · 슬롯 전환 · 손 바꾸기 · 우클릭 · 발사(`EntityShootBowEvent`) 다음 틱 · 인벤토리 닫기 · 10틱 주기 스윕에서 주입/보충, 실제 화살 보유 · 다른 무기 · 사망 · 종료 · 크리에이티브 시 즉시 회수, 드롭/줍기/인벤토리 클릭·드래그/호퍼 이동 차단(누수 0). |
| 얼음 연발 레이캐스트 3연발 | `frost_burst`(좌클릭) — **화살 엔티티 0개**. 눈 위치에서 조준선 레이캐스트(`range 24.0` · `hit-radius 0.55`), 2틱 간격 3발, 매 발마다 그 시점 조준선 재판정 → 적중 시 `6.0` 피해 + `SLOWNESS` 1.5초(amp 0). 연출은 DUST `#E0F2FE`/`#38BDF8`/`#FFFFFF` + SNOWFLAKE 냉기 광선, 블록/적중 지점 파티클 버스트, `ENTITY_BREEZE_SHOOT` 사운드. |
| Shift+좌클릭 표기 | 빙월궁 로어·HUD·액션바의 `우클릭` 표기를 `Shift+좌클릭`으로 정확히 교정 — HUD·메시지 템플릿에 `{key_first}`/`{key_second}` 자리표시자 도입(기본 `[좌]`/`[우]`, 빙월궁 `[좌]`/`[Shift+좌]`) + 구형 템플릿 자동 치환(`applyBowKeyLabels`). direct 모드 HUD도 에고 무기 스킬명·쿨타임 표시. |
| 얼음 장판 파티클 강화 | 착탄 순간: 삼중 DUST 링 + SNOWFLAKE 36 + `PACKED_ICE` BLOCK 파편 22 + ITEM_SNOWBALL/CLOUD/END_ROD. 유지(2틱 렌더, 파티클 상한 ≤ 60/렌더): 이중 DUST 링(`#38BDF8` 14 · `#E0F2FE` 10 · `#FFFFFF` 4) + SNOWFLAKE 3팔 소용돌이 12 + 상승 서리 기둥 4개(#E0F2FE DUST+SNOWFLAKE) + ITEM_SNOWBALL. 도트뎀 1.0×7펄스(10틱 간격 · 3.5초) · 둔화 amp 2 유지. |
| 진천 스킬명·사운드 | HUD·액션바·로어·메시지 전수 `충격파`/`천붕격` 확인(적염도 이름 0건). 모루(`BLOCK_ANVIL_LAND`)·종소리 계열 제거 → `ENTITY_IRON_GOLEM_HURT`(저음 0.5~0.55) + `ENTITY_PLAYER_ATTACK_STRONG` + `ENTITY_GENERIC_EXPLODE`(낮은 볼륨·피치) + `BLOCK_DEEPSLATE_BREAK`/`ENTITY_IRON_GOLEM_STEP`. |
| 에고 5종 밸런스 | **진천** `attack-speed-modifier -3.35 → -3.12`(0.88회/초) · 전용 강화 표 `0→1:+2, 1→2:+3, 2→3:+5, 3→4:+7, 4→5:+9`(누적 +26 · 0강 16.0 / 5강 42.0 · 확률 90/75/55/35/20%). **천뢰부** `bonus-damage 1.5 → 4.0`(0강 14.0) · 전용 표 `+1/+2/+4/+5/+8`(누적 +20 · 5강 34.0). **갓이터** `weakness-bonus-multiplier 1.15 → 1.10` · `reach-bonus 3.0 → 2.0`. **적염도**·**빙월궁** 기존 유지. |
| 대장장이 GUI | 제작 칸 5개(`9/11/13/15/17`)에 실제 에고 `item_model` tier0(`roymc:ego_sword_01`/`ego_thunder_axe_01`/`ego_frost_bow_01`/`ego_jincheon_01`/`ego_god_eater_01`) 적용. 강화 모루·제작 GUI 안내 문구의 `적염도` 하드코딩 제거 → 공용 표현(`에고 무기 5종 모두`/`에고 무기 5종 제작 · 각성석 교환`). |
| NPC · 블록 개편 | 대장장이 NPC는 호버/우클릭해도 창을 열지 않고 서 있기만(이벤트 취소만 · 바닐라 주민 거래 차단). `/royrpg ego setnpcname <이름>` — MiniMessage 또는 `&` 색상 코드 · 공백 포함 · DB `royrpg_ego_settings` 영구 저장 · 살아 있는 NPC 즉시 반영. `/royrpg ego setblock`(바라보는 블록 6칸 이내 · **종류 제한 없음**) / `removeblock` / `blockinfo` — 등록 블록을 **그냥 우클릭(Shift 불필요)**하면 바닐라 블록 동작을 취소하고 대장장이 GUI 오픈(DB `royrpg_ego_objects id='block'` · `ego.block.enabled`). 스킬 체인 대기 중에도 등록 블록은 상호작용 보호. |
| `config-version` | **16 → 17** — 0.12.1 `config.yml`은 **`config-v0.12.1.bak.yml`**로 자동 백업 후 교체(DB 유지 · `royrpg_ego_settings` 신규 테이블). `ego.npc.require-sneak` 제거 · `ego.block.enabled: true` · `frost-burst` 레이캐스트 키(`range`/`hit-radius`/`slow-ticks`/`slow-amplifier`, `arrow-speed`/`gravity` 제거) · 새 메시지 `ego-npc-name-*`/`ego-block-*`/`ego-status-npc-name`/`ego-status-block`. |
| 자동 검증 | Paper 26.3 build 278 신규 서버 **76/76 PASS** + 0.12.1 config/기존 DB 승계 **9/9 PASS** — 화살 0개 빙월궁 임시 화살(주입·멱등·실제 화살 시 회수·전환 회수·크리에이티브/사망 제외·발사 후 보충·슬롯 전환 다음 틱·드롭/줍기/호퍼 차단·종료 회수) · 얼음 연발 3연발 6.0×3·측면/후방/사거리 밖 무피해·벽 차단·hit-radius·SLOWNESS·화살 엔티티 0 · DUST 3색+SNOWFLAKE 광선 · 장판 착탄/유지 파티클·렌더 상한·7펄스·둔화 amp 2 · `Shift+좌` 표기(로어/HUD ON·armed/F→F 보류/스킬 모드 ON) · 5종 HUD 스킬명 교차 오염 0 · 진천 액션바/로어 이름·사운드(모루/종 0) · 밸런스 수치(무기 모디파이어·강화 표·확률·실제 평타 9.0/9.9/25.0/27.5/12.0/32.0/12.0/38.0) · 제작 칸 5개 item_model·모루 공용 문구 · NPC 비상호작용·이름(MM/`&`/공백/DB/재시작 복원)·setblock/블록 우클릭 오픈(Shift 무관)·removeblock/blockinfo/탭/usage/status · 정보 19테이블 · 경고 로그 0. 예외 0건 · 컴파일 경고 0건. |

## 0.12.1 패치 요약 (0.12.0 → 0.12.1 — 일일 퀘스트 SHA-256 날짜 시드 수정 · 슬롯 2 하루 1회 무료 리롤 · config-version 16)

**RoyCore 1.7.0 · RoyVisual 0.1.1은 변경 없이 그대로** 함께 배포합니다 (수정 모듈: `roy-rpg/` 전용).

| 항목 | 내용 |
|---|---|
| 날짜 시드 상관 버그 수정 | 0.12.0 이하 `Objects.hash(uuid, questDay)`는 연속 날짜 문자열 해시 차이가 `+1`뿐이라 `java.util.Random` 첫 `nextInt(5)`가 이웃 날짜끼리 뭉쳤습니다(2일 연속 동일 24.4% vs 정상 20%). **`SHA-256(uuid + ":" + questDay + ":" + salt)`의 앞 8바이트 big-endian `long` 시드**(`QuestService.dailySeed`)로 교체 — 같은 날 재접속하면 같은 2개가 유지되는 결정적 특성 그대로. **이미 DB에 저장된 오늘의 행은 덮어쓰지 않고**, 새로 생성될 때와 리롤에만 적용. 7일 × 2,000명 시뮬레이션: 2일 연속 동일 **20.7%**(±1.5% 기준 통과, 3일 연속 4.0%). |
| 하루 1회 무료 리롤 | `questDay`(05:00 KST 경계)마다 플레이어별 **1회**(`quests.daily.reroll-limit: 1`). 대상은 **슬롯 2 랜덤 미션** — `progress >= goal`(완료 가능) 또는 `claimed`(수령 완료)면 거절 안내. 리롤 결과는 **현재 슬롯 2와 다른 `QuestType` 보장**(현재 `WAVE_CLEAR`면 `WAVE_CLEAR` 제외, 현재 `ELITE_HUNT`면 `ELITE_HUNT` 제외, 일반 풀에서 `elite-bounty-chance`로 `ELITE_HUNT` 당첨). 시드는 `SHA-256(uuid:questDay:reroll:<n>:salt)`(`rerollSeed`). 진행도 0으로 새로 시작하며 DB `royrpg_daily_quests` 슬롯 2 행을 덮어 저장. |
| 중복 리롤 방지(DB) | 새 테이블 **`royrpg_daily_quest_meta(uuid, quest_day, reroll_used, reroll_count, PK(uuid, quest_day))`** 에 리롤 1회를 원자적(`ON CONFLICT ... DO UPDATE ... WHERE reroll_count < limit`)으로 소모 기록 — 재접속·서버 재시작 후에도 중복 리롤 불가. `resetAll`/`/royrpg reset`은 퀘스트·메타를 함께 삭제. |
| 뿔피리 규칙 | 슬롯 2가 `WAVE_CLEAR`였고 리롤로 다른 미션이 되어도 **이미 받은 도전장의 뿔피리는 회수하지 않음**(`horn_granted` 플래그를 새 슬롯 2 행에 승계, 중복 지급 없음). 반대로 리롤 결과가 `WAVE_CLEAR`이고 아직 오늘 뿔피리를 안 받았으면 기존 `ensureWaveQuestHorn()` 규칙대로 **1회만** 지급. 진행 중 `ELITE_HUNT`를 리롤하면 토벌 나침반 회수 + 추적 대상 정리. |
| UI · 명령어 | 마을 게시판 GUI(27칸) 하단 **20번 `🔄 오늘의 미션 리롤 (1/1)`** 버튼(사용 가능 시 `LIME_DYE`, 사용 완료/완료 가능/수령 완료/비활성 시 `GRAY_DYE`+잠금 사유 lore, OP는 `OP 무제한` 표시 · 클릭 성공 시 게시판 다시 그리기). **`/royrpg quest reroll`**(플레이어 본인 · 탭 완성 `quest` → `reroll`). 새 메시지 8종 `quest-reroll-{success,used,completed,claimed,disabled,not-found,error,usage}`. OP는 `reroll-op-bypass-limit: true`(기본)로 횟수 제한을 무시하되 사용 횟수는 DB에 계속 기록. |
| `config-version` | **15 → 16** — 0.12.0 `config.yml`은 **`config-v0.12.0.bak.yml`**로 자동 백업 후 교체(DB 유지). 새 키 `quests.daily.reroll-enabled: true` · `reroll-limit: 1` · `reroll-op-bypass-limit: true`, 메시지 `quest-reroll-*`. |
| 자동 검증 | Paper 26.3 build 278 신규 서버 **97/97 PASS** + 0.12.0 config/기존 DB 승계 **10/10 PASS** — 시드 분산(7일 × 2,000명 2일 연속 19.8%·3일 연속 4.2%)·최초 생성·같은 날 재접속 유지·기존 행 보존·부분 행 보충·리롤 1회 성공(다른 타입·진행도 0·DB/메타 기록)·2회째 거절·재접속 후 거절·완료 가능/수령 완료 거절·`WAVE_CLEAR`↔일반 리롤 뿔피리 중복 0·`ELITE_HUNT` 리롤·OP 무제한/해제·비활성 설정·`resetAll`·명령어/탭·GUI 버튼 상태·`config-v0.12.0.bak.yml` 백업. 예외 0건 · 컴파일 경고 0건. |

## 0.12.0 패치 요약 (0.11.0 → 0.12.0 — 5번째 에고 무기 [에고] 갓이터 · 대장장이 GUI 5종 · config-version 15)

**RoyCore 1.6.0 · RoyVisual 0.1.1은 변경 없이 그대로** 함께 배포합니다 (수정 모듈: `roy-rpg/` 전용).

| 항목 | 내용 |
|---|---|
| 🗡 갓이터 `god_eater` | `NETHERITE_SWORD` · 검(`SWORD`) Lv.20 · **사거리 +3.0**(`ENTITY_INTERACTION_RANGE` MAINHAND ADD_NUMBER · 적염도 `+2.0` 그대로) · `item_model` 3단계 `roymc:ego_god_eater_01`/`_t1`/`_t2`(리소스팩 미적용 시 바닐라 네더라이트 검 폴백) · `ego_type=weapon`. **기본 공격력**: 네더라이트 검 8 + `attack.bonus-damage 1.0` = **9.0** (적염도 8 + 2.0 = 10.0보다 1 낮음) · 강화 0→5강 표는 기존과 동일(+1/+2/+3/+4/+6 = 누적 +16 · 90/75/55/35/20% · 쿨감 -5%/강). |
| 평타 — 나약함/둔화 | 적중 시 대상에게 **`WEAKNESS` + `SLOWNESS` 2.5초**(`attack.weakness-ticks`/`slowness-ticks` 50틱 · amplifier 0) + 어둠 파티클(`SMOKE`+`WITCH`+보라 `DUST`)·사운드. **이미 나약함이 걸린 대상은 +15% 추가 피해**(`attack.weakness-bonus-multiplier: 1.15`) — 1타는 나약함이 없어 낮은 기본 피해, 2타부터 적용. |
| 좌클릭 `corrosive_slash` 부식의 참격 | **전방 5칸 부채꼴**(`range: 5.0` · `arc-degrees: 100.0` · 벽에 가린 대상 제외) 베기 · 적중한 모든 적에게 **`WITHER` 4.5초**(`wither-ticks: 90`) + 소량 피해(`damage: 4.0`) + 어둠/위더 파티클·사운드 · 쿨타임 **6초**(5강 4.5초). |
| 우클릭 `devour` 포식 | 갓이터로 **입힌 최종 피해의 15%**(`skills.devour.lifesteal-ratio: 0.15`)를 아이템 PDC(**`roymc:ego_devour_stored`**, DOUBLE)에 누적 — 평타 + 부식의 참격 포함, 다른 무기·다른 스킬·PvP 피해 제외 · 상한 **20.0 HP**(`max-stored-heal: 20.0`) · 우클릭 시 쌓인 만큼 즉시 회복(최대 체력 초과분 버림) + **게이지 초기화** + 쿨타임 **8초**(5강 6.0초) + 흡수 파티클/사운드 · **0이면 사용 불가 안내 + 쿨타임 미소모**. **액션바 HUD에 `포식 게이지: 8.5 / 20.0`** 표시(`messages.ego-god-eater-gauge`) · 강화/귀속/표시 갱신(`refreshWeapon`)·재접속에도 게이지 PDC 보존, 다른 갓이터로 스왑하면 그 아이템의 게이지만 사용. |
| 대장장이 NPC GUI (54칸 유지) | 제작 5칸 **`9/11/13/15/17`**(적염도·천뢰부·빙월궁·진천·갓이터) · OP 테스트 무기 5칸 **`36/38/40/42/44`** · 기존 각성석 교환 20 · 탑 입장권 24 · OP 재료 28/30/32 · 닫기 53 유지. |
| 명령어 | `/royrpg ego give <닉> god_eater\|godeater\|갓이터 [수량] [강화]` + 탭 완성(0~5) · `ego status` 5종 표시. **강화 모루 제목 `🔨 강화 모루 · 에고 무기 강화`·기존 4종 100% 보존.** |
| `config-version` | **14 → 15** — 0.11.0 `config.yml`은 **`config-v0.11.0.bak.yml`**로 자동 백업 후 교체(DB 유지). `ego.weapons.god_eater.*` · 새 스킬 메시지 `ego-skill-corrosive-slash`/`ego-skill-devour` · `ego-devour-empty`/`ego-devour-used`/`ego-god-eater-gauge`. |
| 자동 검증 | Paper 26.3 build 278 신규 서버 **159/159 PASS** + 0.11.0 config/기존 DB 승계 **9/9 PASS** — 지급·사거리(+3.0 / 적염도 +2.0 유지)·평타 나약함+둔화·나약함 대상 +15%·부식의 참격(부채꼴 5칸/시듬/피해/포식 누적)·포식(15% 누적·20HP 상한·회복·초과분 버림·초기화·0 미소모·스왑 격리)·내구도 무한·귀속·강화·GUI 5종·명령어/탭·HUD 게이지·오라(3/24/40)·기존 4종 회귀. 예외 0건 · 컴파일 경고 0건. |

## 0.11.0 패치 요약 (0.10.3 → 0.11.0 — 에고 무기 4종 확장 · 강화 모루 제목 · 대장장이 GUI 54칸)

**RoyCore 1.6.0 · RoyVisual 0.1.0은 변경 없이 그대로** 함께 배포합니다.

| 항목 | 내용 |
|---|---|
| 다중 에고 구조 | `EgoWeapon` 정의(4종: `flame_sword`·`thunder_axe`·`frost_bow`·`jincheon`) + `EgoItemFactory`/`EgoService`/`EgoSkillService`/`EgoAuraService`/`EgoNpcGui`/`EgoAnvilGui`/`RpgConfig`를 무기 ID 기준으로 일반화. 기존 적염도 PDC(`ego_type=sword`·`ego_id`·`ego_level`·`ego_uid`·`owner_uuid`)·강화·귀속·사망 복구·스킬 100% 호환. |
| ⚡ 천뢰부 `thunder_axe` | `NETHERITE_AXE` · 도끼·철퇴(`AXE_MACE`) Lv.20 · 사거리 +1.5. 평타: 짧은 감전(0.6초 SLOWNESS + 추가 1.5). **좌클릭 `chain_lightning`**: 플레이어→최대 4명을 2틱 간격 지그재그 전기 선(`#7CE8FF`·`#FFFFFF` DUST + `END_ROD`, 피해 5.0×0.85ⁿ, 감전)으로 연결(바닐라 낙뢰 없음). **우클릭 `thunder_strike`**: 바라보는 적/블록에 visual lightning + 반경 3 피해 8 + 둔화 1초. `item_model` `roymc:ego_thunder_axe_01`/`_t1`/`_t2`. |
| ❄ 빙월궁 `frost_bow` | `BOW` · 활·석궁(`BOW_CROSSBOW`) Lv.20 · 사거리 보너스 없음 · 투사체 속도 ×1.25. **화살 불필요 자체 무한**: 우클릭 시작 시 PDC 태그된 임시 화살 1개를 주입→바닐라가 당기고 발사(소모)→남은 태그 화살은 다음 틱·10틱 스윕·취소·손 전환·닫기·사망·접속 종료에서 회수(누수 0). 일반 우클릭은 당긴 시간 비례(얼음 화살 둔화 2초). **좌클릭 `frost_burst`**: 조준선 직선(gravity off) 2틱 간격 3연발(피해 6, 픽업 불가). **Shift+좌클릭 `frost_field`**: 직선 장판 화살 → 명중 위치 3.5초 서리 장판(초당 1.0 도트 + SLOWNESS II + 서리 링). `item_model` `roymc:ego_frost_bow_01`/`_t1`/`_t2`. |
| ⚔ 진천 `jincheon` | `NETHERITE_SWORD` · 검 Lv.20 · 사거리 +3.0. **보조손 봉인**: 주손에 진천을 들면 보조손 사용(`PlayerInteractEvent` OFF_HAND)·방패 막기(`BLOCKING` 감소 0)·토템(`EntityResurrectEvent`) 차단 + 1.5초 액션바 힌트. 느린 공속(`ATTACK_SPEED -3.35` → 초당 0.65회) + 높은 공격력(`ATTACK_DAMAGE +11` + 추가 4.0) · 방어 30% 무시 · 휩쓸기(반경 2.5 · 35%) · 묵직한 타격음. **파쇄(SHATTER) 진천 한정 허용** — `SpecialEnchant.matches(ItemStack)`·모루 판정·`EnchantCombatListener.shatterWeapon`·`SpecialMobListener.hasShatterAxe` 모두 `ego_id=jincheon`만 추가 허용(바닐라 검·적염도·천뢰부·빙월궁 차단 유지). **좌클릭 `shockwave`**: 반경 4 넉백(0.9+0.35)+피해 6. **우클릭 `cheonbung`**: 3초 도트 1.5/틱 + 중심 끌어당김 + 지면 균열/먼지. `item_model` `roymc:ego_jincheon_01`/`_t1`/`_t2`. |
| 공용 UI·명령어 | 강화 모루 제목 **`🔨 강화 모루 · 에고 무기 강화`**(4종 공용) · 대장장이 NPC GUI **54칸**(제작 10/12/14/16 · OP 재료 28/30/32 · OP 무기 37/39/41/43 · 기존 입장권 24·각성석 교환 20 유지) · `/royrpg ego give <닉> <sword\|axe\|bow\|greatsword\|thunder_axe\|frost_bow\|jincheon\|material\|fragment\|stone> [수량] [강화]` + 탭 완성. |
| 4종 공통 | 내구도 무한(`setUnbreakable` + `PlayerItemDamageEvent` 취소) · `owner_uuid` 1회 귀속 · GravesX 호환 사망 분리/복구 + `ego_uid` 중복 제거 · 최대 5강(90/75/55/35/20%, 실패 현상유지, 쿨감 -5%/강) · lore 첫 줄 `등급: 에고` · OP 숙련도 레벨 무시 · `RoyEgo*Event` 4종 · `item_model` 3단계 + 단계별 오라/glint(0~2 OFF · 3~4 ON+파티클 · 5 ON+전이 오라). |
| `config-version` | **13 → 14** — 0.10.3 `config.yml`은 **`config-v0.10.3.bak.yml`**로 자동 백업 후 교체(DB 유지). 새 `ego.weapons.{thunder_axe,frost_bow,jincheon}.*`·새 스킬 메시지 `ego-skill-*`·`ego-jincheon-offhand-sealed`·`ego-frost-no-space`·`ego-denied-level-low`에 `{category}`. |
| 자동 검증 | Paper 26.3 build 278 신규 서버 **162/162 PASS** + 0.10.3 config/기존 DB 승계 **9/9 PASS** — 4종 생성·PDC·lore·무한 내구도·glint·오라(3/24/40)·사거리·속성(진천 공속/공격력)·숙련도 계열·귀속·OP·강화 4종·모루 제목·대장장이 54칸·give/탭·천뢰부 체인/낙뢰/감전·빙월궁 화살 0개 주입/발사/연발/장판/누수 0·진천 보조손 봉인/부분 방어무시/휩쓸기/충격파/천붕격·파쇄 진천 예외 vs 바닐라 검 차단. 예외 0건 · 컴파일 경고 0건. |

## 0.10.3 패치 요약 (0.10.2 → 0.10.3 — [에고] 적염도 · 등급: 에고 · NPC Shift+우클릭)

**RoyCore 1.6.0**(공용 개인 금고 · 상점 NPC Shift+우클릭)과 함께 배포합니다.

| 항목 | 내용 |
|---|---|
| 에고 검 이름 변경 | `ego.weapons.flame_sword.name` 기본값·코드 기본값 → `<gradient:#f97316:#dc2626><bold>[에고] 적염도</bold></gradient>`. 내부 ID `flame_sword`와 모든 PDC 키(`roymc:*`)는 그대로(기존 검·DB·이벤트 100% 호환). **사거리 `reach-bonus: 2.0` 유지.** |
| 툴팁 등급 줄 | `EgoItemFactory.buildLore` 첫 줄에 `<gold>등급: <bold>에고</bold></gold>` 추가 — 나머지 강화·귀속·사거리·스킬 lore 그대로. |
| 고정 문구 정리 | 대장장이 GUI(`EgoNpcGui` 제작 칸·OP 테스트 칸 lore) · 강화 모루 GUI(`EgoAnvilGui` 제목·안내 책) · 재료 아이템 lore · `/royrpg info` 안내가 설정된 검 이름을 따릅니다. |
| 내구도 무한 | `EgoItemFactory.createSword` → `setUnbreakable(true)` + `Damageable` 피해 0. 기존에 만들어진 검도 `EgoService.allowUse`(평타·스킬) · `enhance` · `PlayerItemDamageEvent`에서 unbreakable=true·피해 0·단계별 glint를 제자리 보정합니다. `PlayerItemDamageEvent`는 에고 검이면 취소(2중 안전장치). |
| 강화 단계별 오라 | `EgoAuraService` 주기 스케줄러(기본 10틱 · 메인핸드 에고 검 보유자만) — **0~2강** glint OFF + 아주 가끔 `SMALL_FLAME` 1개 · **3~4강** glint ON + `FLAME` + 주황 `DUST`(#FF8C28) · **5강** glint ON + 금빛→붉은 `DUST_COLOR_TRANSITION`(#FFE6B4→#DC2626) + `FLAME` + 3펄스마다 `LAVA` 불티. 높이 0.9~1.3(시야 방해 최소). `ego.weapons.flame_sword.aura.enabled`(기본 true) · `aura.interval-ticks`(기본 10 · 4~40) — 키가 없어도 기본값 동작. |
| NPC Shift+우클릭 | `ego.npc.require-sneak: true`(기본 · 키가 없어도 true). 웅크리지 않으면 미오픈 + `[NPC-DEBUG] ego ... skipped=no_sneak` + 액션바 힌트 `Shift + 우클릭으로 대장장이를 엽니다`(1.5초 쿨다운). Shift면 기존 500ms 디바운스 후 정상 오픈(`skipped=ok`). |
| `config-version` | **12 → 13** — 기존 0.10.2 `config.yml`은 **`config-v0.10.2.bak.yml`**로 백업 후 0.10.3 기본값(새 이름·`ego.npc.require-sneak`·`messages.ego-npc-sneak-hint`)으로 교체(DB 유지). 이름 기본값이 기존 서버에도 반영되도록 올렸습니다. |
| 자동 검증 | Paper 26.3 build 278 신규 서버 **117/117 PASS** + 0.10.2 config/DB 승계 **15/15 PASS** (RoyCore 1.6.0 검증과 합산 · 예외 0건 · 컴파일 경고 0건 · unbreakable/glint 0·2=false·3·4·5=true/오라 스케줄러 예외 0건 포함) |

## 0.10.2 패치 요약 (0.10.1 → 0.10.2 — OP 숙련도 레벨 무시 · NPC 디바운스/진단 로그 · /roy 무기 계열 개별 조정)

**RoyCore 1.5.2**(상점 NPC 500ms 디바운스 + `[NPC-DEBUG]` 로그)와 함께 배포합니다. `config-version: 12`와 DB 스키마는 그대로입니다.

| 항목 | 내용 |
|---|---|
| OP 레벨 무시 — 기본 무기 스킬 | `player.isOp()`이면 무기 숙련도 레벨이 낮아도(Lv.1) 8종 스킬 모두 사용 가능. `SkillService.tryCast`, `SkillInputDispatcher.castChainSlot`, `SkillSelectionService.effectiveSlot/toggle`, `SkillHudService`(해금 표시) 전부 `!player.isOp() && level < unlock` 조건으로 통과합니다. 일반 유저의 해금(Lv.5/Lv.12) 제한은 그대로. |
| OP 레벨 무시 — 화염 에고 검 | `EgoService.allowUse`의 `required-sword-level`(Lv.20) 검사가 `player.isOp()`이면 통과(`LEVEL_LOW` 미발행). **타인 귀속 `NOT_OWNER` 규칙과 일반 유저 Lv.20 제한은 그대로 유지**하며, 미귀속 검의 OP 귀속·XP/레벨 데이터도 정상 동작합니다. |
| 대장장이 NPC 500ms 디바운스 + `[NPC-DEBUG]` | `EgoNpcService.REOPEN_DEBOUNCE_MS = 500` · `EgoNpcService.onQuit` 정리 · 콘솔 로그 `[NPC-DEBUG] ego event=... skipped=<cooldown\|offhand\|ok>` 1줄. `config.yml` `debug.npc-interact-log: false`로 끌 수 있습니다(기본 `true`, config-version 12 유지). |
| `/roy` 관리자 — 무기 계열 개별 조정 | `/roy → 관리자 메뉴 → 플레이어 관리`의 **0번 슬롯 `무기 계열 개별 조정`(GOLDEN_SWORD)** → 새 `ADMIN_WEAPON_INDIVIDUAL` 화면. 10 검 · 12 도끼·철퇴 · 14 활·석궁 · 16 창·삼지창 (18 뒤로 · 4 대상 머리). **좌클릭 +1 · Shift+클릭 +5 · 우클릭 Lv.20(최대)**, 다른 3계열은 그대로. `WeaponProficiencyService.addLevels(uuid, category, delta)` 추가. 기존 4계열 일괄 +1/+5/Lv.10/초기화 버튼(9·10·11·12)은 유지. 관리자(OP/`royrpg.admin`) 권한 검사 유지. |
| 자동 검증 | Paper 26.3 build 278 신규 서버 **117/117 PASS** — 비-OP Lv.1 잠김/LEVEL_LOW 거부 vs OP Lv.1 스킬 8종·에고 스킬·평타 통과, NOT_OWNER 유지, 계열별 레벨 조정/권한, 기존 일괄 버튼 회귀 포함 (RoyCore 1.5.2와 합산) |

## 0.10.1 패치 요약 (0.10.0 → 0.10.1 — 대장장이 NPC: 무한의 탑 입장권 + OP 무료 테스트 4칸)

**RoyCore 1.5.1**(출석 상점 고정 NPC `/roycore shop setnpc` · 출석 상점 OP 무료 구매)과 함께 배포합니다. DB 스키마 변경은 없습니다.

| 항목 | 내용 |
|---|---|
| 대장장이 GUI 36칸 | `EgoNpcGui` 27 → **36칸**(4줄). 4 정보 · 11 에고 검 제작 · 15 각성석 교환(기존 유지) · **22 🎫 무한의 탑 입장권** · **28·30·32·34 OP 전용 테스트 4칸** · 35 닫기 |
| 🎫 무한의 탑 입장권 (모든 유저) | 클릭 시 `TowerItemFactory` 입장권 1장(PDC `roymc:tower_ticket`) 지급. 가격은 RoyCore `attendance.shop.items.tower_ticket.cost`(기본 30코인)를 그대로 따라가며, `AttendanceService`의 `getBalance/trySpendCoins/grantItemsSafely`를 그대로 사용(인벤 가득 차면 대기 보관함 · 실패 시 환불). 잔액 부족 안내 · 구매 완료 메시지. **OP(`player.isOp()`)** 는 코인 차감 없이 무료 1장 + lore/message에 **`[OP 무료 테스트]`**. GUI lore: 일반 유저 `가격: 30 코인 · 내 잔액: N 코인`, OP `[OP 무료 테스트] 무료 (코인 차감 없음)` |
| OP 전용 테스트 4칸 (`player.isOp()`만 표시) | 하단 줄 28 에고 재료 · 30 각성석 파편 · 32 각성석 · 34 화염 에고 검(미귀속). **클릭 1개 · Shift+클릭 5개**(검은 1자루). 코인·재료 차감 없음. non-OP에게는 회색 유리판(안 보임)으로 채우고, 강제 클릭 패킷이 와도 `handleClick`·`EgoService.grantOpTestItem`에서 `player.isOp()`를 다시 검증해 거부(`ego-op-only`). GUI lore `[OP 무료 테스트]` |
| 메시지 | `ego-ticket-bought` · `ego-ticket-bought-op` · `ego-ticket-insufficient` · `ego-ticket-failed` · `ego-ticket-failed-op` · `ego-ticket-unavailable` · `ego-op-given` · `ego-op-only` 추가 |
| `config-version` | **12** — 0.10.0(`config-version: 11`) 설정은 **`config-v0.10.0.bak.yml`**로 자동 백업 후 교체(DB 유지, 새 메시지만 추가) |
| 자동 검증 | Paper 26.3 build 278 신규 서버 **60/60 PASS**(RoyCore 1.5.1 + RoyRPG 0.10.1 + RoyVisual 0.1.0 + T101Test) · 1.5.0/0.10.0 승계 **8/8 PASS** · 예외 0건 · JDK 25 / Gradle 9.8.1 3모듈 클린 빌드 경고·에러 0건 (zip 미생성 · `roy-visual/` 무변경) |

## 0.10.0 패치 요약 (0.9.2 → 0.10.0 — 화염 에고 무기 v1.0 · 대장장이 NPC · 강화 모루 · 탑 보상 확장)

- **화염 에고 검(`flame_sword`) 1종**: `NETHERITE_SWORD` · PDC `roymc:ego_id` / `ego_type=sword` / `ego_level 0~5` / `ego_uid` / `owner_uuid`
  - `item_model` 3단계: 0~2강 `roymc:ego_sword_01` · 3~4강 `roymc:ego_sword_01_t1` · 5강 `roymc:ego_sword_01_t2` (리소스팩 미적용 시 바닐라 검 폴백)
  - 착용: 검(SWORD) 숙련도 **Lv.20** 이상(`ego.weapons.flame_sword.required-sword-level`) — 미달 `LEVEL_LOW`, 타인 귀속 `NOT_OWNER` 차단 + `RoyEgoEquipDeniedEvent`(쿨타임 `ego.denied-message-cooldown-ms` 1500ms)
  - 일반 공격: 대상 발화 80틱 + 추가 피해 2.0 + **강화 누적 공격력 보너스** (0/+1/+3/+6/+10/+16)
  - **타격 사거리 +2.0블록**: `Attribute.ENTITY_INTERACTION_RANGE` · `AttributeModifier(roymc:ego_reach_bonus, +2.0, ADD_NUMBER, EquipmentSlotGroup.MAINHAND)` · config `ego.weapons.flame_sword.reach-bonus`(0.0이면 미적용) · Lore `사거리: +2블록` 표시. Lv.20 미만은 사거리 수치가 붙어 있어도 공격 이벤트가 취소되어 실효 없음(자동 검증 포함)
- **에고 스킬 2종** (`SkillInputDispatcher` f_chain/direct 앞단 분기 · 발동당 `RoyEgoSkillEvent` 1회)
  - **화염의 길** `flame_path` — F 체인 대기 중 좌클릭 · 전방 5블록 × 폭 1.6 · 3초 · 10틱마다 1.5 피해 · **불 블록 설치 없음**(파티클 + 히트박스)
  - **화염 휠윈드** `flame_whirlwind` — F 체인 대기 중 우클릭 · 2.5초 자동 3바퀴 회전 · 반경 3.5 · 10틱마다 2.0 피해 · **Shift(웅크리기) 즉시 취소** · 시작 시 이벤트 1회
  - `F→F`는 기존대로 보류(에고 검을 들면 안내 문구에 화염 스킬 이름 표시) · 쿨타임 = 기본(10s/15s) × (1 − 단계×0.05) → 5강 -25%(7.5s / 11.25s)
- **강화 0→5강** (`ego.weapons.flame_sword.enhance.table`): 성공률 90/75/55/35/20% · 성공 시 공격력 +1/+2/+3/+4/+6(누적 +16) · 실패 시 단계 유지 · 각성석 1개 소모 · 시도마다 `RoyEgoEnhanceEvent` 1회
- **아이템 3종** (`roymc:ego_item_type`): 재료 `BLAZE_ROD`/`roymc:ego_material_01` · 파편 `AMETHYST_SHARD`/`roymc:ego_fragment_01` · 각성석 `NETHER_STAR`/`roymc:ego_awakening_stone_01`
- **귀속(owner_uuid)**: 미귀속은 자유(드롭·보관·나눔) · 처음 사용/공격/스킬/강화 시도 시 본인 귀속 + `RoyEgoBindEvent` 1회 · 타인은 공격/스킬/강화 차단 · 상자에서 꺼내기(클릭·쉬프트·숫자키·더블클릭·드래그)·호퍼 이동(`InventoryMoveItemEvent`)·드롭 줍기(`EntityPickupItemEvent`) 차단
- **사망 미유실 + GravesX 호환**: `PlayerDeathEvent` **HIGH**에서 `getDrops()`의 에고 검을 먼저 분리 → 메모리 + DB `royrpg_ego_pending`(`ItemStack.serializeItemsAsBytes`) → `PlayerRespawnEvent` 다음 틱 복구 · `PlayerJoinEvent` 폴백 · 동일 `ego_uid` 중복은 1개만 남기고 제거 + 경고 로그(주기 검사 `ego.dedupe-interval-ticks` 100)
- **Haven 거점**: `/royrpg ego setnpc|removenpc` — Citizens 없이 자체 소환하는 무적·무음·AI OFF 고정 NPC(`VILLAGER`, PDC `roymc:ego_npc`) · 우클릭 GUI: 재료 5→에고 검(미귀속) · 파편 5→각성석 1 · `/royrpg ego setanvil|removeanvil` — OP가 보는 모루 블록 등록 · 우클릭 시 바닐라 모루 대신 강화 전용 GUI(슬롯 4 미리보기 · 11 에고 검 · 13 각성석 · 15 강화하기 · 22 닫기 · 닫으면 반환) · 좌표는 `royrpg_ego_objects`
- **관리자**: `/royrpg ego give <닉> <sword|material|fragment|stone> [수량] [강화단계]` · `/royrpg ego status`
- **무한의 탑 연동**: 5층 단위 보스 처치 → 각성석 파편 100% 1~2개(`tower.rewards.ego-fragment`) · 10층 최초 돌파 → 재료 5 + 각성석 1(기존 뿔피리 유지) · 20층 최초 돌파 → 에고 검 1자루(기존 뿔피리 유지 · 5/15층 특수 북 유지) — `first-clear.<층>.extra-items` 목록 지원
- **커스텀 이벤트 4종** (`com.roy.royrpg.api.event`, 012-1 계약): `RoyEgoBindEvent(Player, String egoId, UUID egoUid, int level)` · `RoyEgoEnhanceEvent(Player, String egoId, UUID egoUid, int beforeLevel, int afterLevel, boolean success)` · `RoyEgoSkillEvent(Player, String egoId, String skillKey, int level, Location origin)` · `RoyEgoEquipDeniedEvent(Player, String egoId, String reason)`
- **설정·DB**: `config-version: 10 → 11`(0.9.x config는 `config-v0.9.0.bak.yml` 자동 백업) · `ego.*` 추가 · DB `royrpg_ego_objects` · `royrpg_ego_pending`(총 17)
- **검증**: Paper 26.3 build 278 신규 서버 **114/114 PASS** · v10 승계 **6/6 PASS** · 예외 0건 · JDK 25 / Gradle 9.8.1 3모듈 클린 빌드 경고·에러 0건 (zip 미생성 · `roy-visual/` 무변경)

## 0.9.2 패치 요약 (0.9.1 → 0.9.2 — 무한의 탑 사망 리스폰 복귀 버그 수정)

**RoyCore · RoyVisual 변경 없음** — `roy-rpg/` 단독 긴급 버그픽스이며 `config-version: 10`을 유지합니다(새 키·DB 변경 없음).

| 항목 | 내용 |
|---|---|
| 버그 증상 | 무한의 탑 솔로(또는 파티 전원) 사망 → 사망 화면 **[리스폰]** 클릭 시 로비로 돌아가지 않고 탑에 갇힘 |
| 원인 | `handleParticipantDeath` → `finish(WIPE)` 시점에 `player.isDead()`가 아직 `false`라 `pendingReturns`에 로비 좌표가 저장되지 않았고, 사망 중 `restoreToLobby`의 `teleport`·게임모드 변경도 리스폰 때 덮어쓰기됨 → `PlayerRespawnEvent`에서 `respawnLocationFor`가 `null`을 돌려줌 |
| 리스폰 대기 추적 | `TowerSession.awaitingRespawn`(UUID 집합) 추가 — `handleParticipantDeath`에서 표시, `onParticipantRespawn`(관전 전환)·`revive`에서 해제. `finish()`는 `player.isDead() \|\| session.awaitingRespawn.contains(id)`이면 **무조건 `pendingReturns.put(id, lobby)`** 후 즉시 `restoreToLobby`를 건너뛰고, `PlayerRespawnEvent` → `onParticipantRespawn`에서 로비 복귀 + `SURVIVAL` + `resetPlayerBody`를 실행. 이미 관전 중이던 파티원(`awaitingRespawn` 해제됨)은 종료 시 기존처럼 즉시 로비 복귀 |
| 살아 있는 참가자 | `LEAVE` · `ABORT` · `SHUTDOWN` 대상은 기존처럼 즉시 `restoreToLobby(player, lobby)` 유지 |
| 방어 로직 | `safeLobbyLocation(session, id)` — `returnLocations`가 `null`이거나 탑 월드의 탑 방(설정된 테마 방 · 진행 중 세션 bounds, 여유 범위) 내부면 `defaultLobbyLocation()`으로 폴백. `defaultLobbyLocation()`도 탑 게시판 앞 → 탑 월드 스폰 → 일반 월드 스폰 순으로 탑 방 내부 좌표를 건너뜀 |
| 누수 정리 | `onPlayerQuit` — 살아 있는(또는 리스폰 대기 아닌) 플레이어의 `pendingReturns` 제거, 사망 화면에서 나간 경우엔 재접속 리스폰을 위해 유지. `TowerListener.onJoin` → `clearStalePendingReturn` — 살아서 재접속하면 남은 예약 제거 |
| 버전 · 검증 | `roy-rpg/build.gradle.kts` `0.9.2` · `plugin.yml` 설명 · 시작 로그 `RoyRPG 활성화 완료 — 0.9.2` · `/royrpg info` 0.9.2 줄 · 자동 검증: Paper 26.3 build 278 **54/54 ALL PASS**, 예외 0건, 컴파일 경고 0건 (솔로 WIPE `isDead=false/true` 타이밍 · 파티 관전→WIPE · LEAVE/ABORT/SHUTDOWN · 탑 방 내부 returnLocation 폴백 · quit/join 누수 정리) |

---

## 0.9.1 패치 요약 (0.9.0 → 0.9.1 — 농사 퀘스트 · 괭이 우클릭 수확)

**RoyCore · RoyVisual 변경 없음** — `roy-rpg/` 단독 패치이며 `config-version: 10`을 유지합니다(새 키·DB 변경 없음).

| 항목 | 내용 |
|---|---|
| 도구 무관 농사 퀘스트 | `FarmerAbility.onBreak` — 다 자란 작물(`CROPS` && `isMatureCrop`)을 **맨손·검·곡괭이 등 어떤 도구로 수확해도** 일일 퀘스트 슬롯 2의 `FARMING` 진행도 +1 (`placedMature` 완성 설치 작물은 30분 TTL 가드로 계속 제외 · `WorldGuard.isDisabled` 등 기존 월드 가드는 `QuestService.onFarming` 내부에서 그대로 유지). 보조직업 `FARMER` XP·Lv.3 수확량 보너스·Lv.5 자동 재파종·Lv.8 3×3·Lv.10 희귀 보너스는 기존처럼 **괭이(`*_HOE`) 전용**으로 유지 |
| 괭이 우클릭 수확 (실수 방지) | `FarmerAbility.onRightClick` (`PlayerInteractEvent`, `RIGHT_CLICK_BLOCK` · 주손 `HAND`만 · `NORMAL` · `ignoreCancelled`). 다 자란 작물 + 괭이일 때만 취소하고 1칸 수확: 블록을 `AIR`로 만들고 `computeDrops` → Lv.5 해금 시 드롭에서 씨앗 1개를 빼 같은 자리 `age=0` 재파종 → `dropAll` → Lv.3/Lv.10 `grantBonusAndRare` → `jobs.addXp` + `questService().onFarming` → 내구도 1 소모(내구도 1 보호 시 중단 + 파괴음). 미성숙 작물·빈 땅·맨손·보호 구역은 이벤트를 취소하지 않아 바닐라 동작 그대로 |
| Shift+괭이 우클릭 3×3 | 같은 핸들러에서 `player.isSneaking() && jobs.activeAt(player, FARMER, 8)`이면 기존 `areaHarvest(player, base, tool)`를 추가 호출 — 다 자란 작물만(미성숙 보호) · 설치 완성 작물 제외 · Lv.5 재파종 · 내구도 `per_crop`/`per_use` · 내구도 1 보호 그대로. 기존 **Shift+괭이 좌클릭 3×3**도 그대로 유지 |
| 달콤한 열매 중복 방지 | 괭이 우클릭 시 `setCancelled(true)` + `setUseInteractedBlock(DENY)` + `setUseItemInHand(DENY)`로 바닐라 우클릭 수확(달콤한 열매)과 경작지 상호작용을 막고 우리 로직이 한 번만 드롭 |
| 보호 구역 | `ProtectionGuard.isProtected`면 우클릭 핸들러는 개입하지 않음(취소 없음 · 수확/XP/내구도 변화 없음) — `onBreak`/`areaHarvest` 기준과 일관 |
| 버전 · 검증 | `roy-rpg/build.gradle.kts` `0.9.1` · `plugin.yml` 설명 · 시작 로그 `RoyRPG 활성화 완료 — 0.9.1` · `/royrpg info` 0.9.1 줄 · 자동 검증: Paper 26.3 build 278 **50/50 ALL PASS**, 예외 0건, 컴파일 경고 0건 |

---

## 0.9.0 패치 요약 (0.8.0 → 0.9.0 — 무한의 탑 C-2 v1.0)

`RoyCore 1.5.0`(상점 입장권 30코인·부활 티켓 20코인 슬롯 + 탑 게시판 독서대 `/roycore tower register`)과 함께 배포합니다. **RoyVisual 변경 없음**(Wave 연출 0.1.0은 그대로 동작하며, 탑 연출은 011_to뮤즈 계약대로 별도 진행).

| 항목 | 내용 |
|---|---|
| 위치 · 자동 생성 | `tower.world: "Haven"` · `tower.rooms.<theme>.origin`(방 바닥 중심 블록 · 기본 stone 0 / nether 64 / ice 128 / end 192 / rest 256, y=-40) · **16×16×8 아레나 자동 생성**(`auto-generate: true` → 생성 후 false로 바뀌어 OP 꾸미기 보호) · 쉼터 방엔 **모닥불(origin.x-4) + 쉼터 독서대(origin.x+4)** · 관리자 `/royrpg tower setroom <theme>`(현재 서 있는 좌표를 origin 저장 + 생성) · `/royrpg tower generate [theme|all]` |
| 입장 · 제한 | 동시 **1파티(또는 1솔로)** 예약제(`tower.max-parties: 1`) · 로비 탑 게시판 독서대 클릭 GUI(`TowerBoardGui` — 내 최고 층수·남은 일일 횟수·솔로 체크포인트, **[솔로 · 1층부터]/[솔로 · 체크포인트 N층부터]/[파티 · 체크포인트]/[파티 · 1층부터]**) · **일일 도전 2회**(`tower.daily-entries: 2`, `royrpg_tower_daily`) · **입장권 1장**(`roymc:tower_ticket` PDC — 솔로 본인 1장 / 파티는 전원 각 1장 + 도전 횟수 각 1회) · 부족한 파티원이 있으면 **닉네임+사유로 차단**(미소모) · 오프라인 파티원 있으면 **파티 강제 해제 없이** 파티 입장만 차단 + 오프라인 닉네임 안내, **[솔로 입장] 버튼은 그대로 동작** |
| 층 사이클 | **5층 1세트 반복**: 1·2층 `NORMAL` · 3층 `MID_BOSS`(중간보스 1 + 일반) · 4층 `REST` 모닥불 쉼터(도착 즉시 **체크포인트 자동 저장** `royrpg_tower_progress` — 솔로 `SOLO`/파티 `PARTY+partyId` 분리) · 5층 `BOSS`(보스 1 + 일반) → 6·7·8 → 9(쉼터) → 10(보스) … 무한 반복 · 전투 테마 4종(`stone → nether → ice → end`)이 세트마다 한 바퀴 · 층수 스케일링(HP +15%/층·ATK +8%/층·파티 체력 배율 1.0/1.5/2.0/2.5·중간보스 2.5x/보스 4.0x) · **동시 24마리 상한** · 재도전은 저장된 체크포인트 쉼터부터, **파티는 가장 낮은 체크포인트 기준** |
| 사망 · 부활 | 탑 내부 사망 시 `KeepInventory=true`·`KeepLevel=true`(드롭·경험치 없음) · 파티원이 1명이라도 살아 있으면 **SPECTATOR 관전**(방 이탈 방지 틱 감시) · 쉼터 독서대 GUI(`TowerRestGui`)에서 생존자가 **부활 티켓 1장**으로 사망자 1명 부활(체력·허기 회복, SURVIVAL) + `RoyTowerReviveEvent` 1회 · **[▶ 다음 층 출발]·[🚪 탑 나가기]** · 전원 전멸(`WIPE`) / 나가기·연결 끊김(`LEAVE`) / 관리자 중지(`ABORT`) / 서버 종료(`SHUTDOWN`) → **무조건 SURVIVAL 복구 + 로비 안전 귀환 + 잔여 몹 제거** |
| 보상 | 전투 층 클리어마다 출석 코인 1~2(**일일 캡 15** `royrpg_tower_coins`) + 무기 숙련도 XP 25~40(**탑 내부는 Haven이어도 XP 허용 예외** — `WeaponProficiencyService.addXp`가 `TowerService.isInActiveTower`) · 5층 보스 **부활 티켓 랜덤 드롭 25%**(`tower.rewards.boss-revive-ticket-chance`) · **최초 돌파 보너스**(`tower.rewards.first-clear`: 5·15층 특수 인챈트 북 1권 / 10·20층 도전장의 뿔피리 1개 · `royrpg_tower_first_clear`) |
| 커스텀 이벤트 4종 (011 계약) | 패키지 `com.roy.royrpg.api.event`: `RoyTowerStartEvent(List<Player> getParticipants, boolean isParty, int getStartFloor, String getModeLabel)` — 입장 시 1회 · `RoyTowerFloorEvent(List<Player> getParticipants, int getFloor, String getFloorType[NORMAL/MID_BOSS/REST/BOSS], String getTheme[stone/nether/ice/end/rest], int getEnemyCount, boolean isCheckpointSaved)` — 층 시작 시 1회(클리어 시 재발행 없음) · `RoyTowerReviveEvent(Player getReviver, Player getTarget, int getFloor)` — 부활 1회당 1회 · `RoyTowerEndEvent(List<Player> getParticipants, String getResult[WIPE/LEAVE/ABORT/SHUTDOWN], int getReachedFloor, boolean isNewRecord)` — 종료 시 1회 |
| 아이템 (PDC 분리) | `TowerItemFactory` — 입장권 `PAPER` + `roymc:tower_ticket` / 부활 티켓 `TOTEM_OF_UNDYING` + `roymc:tower_revive_ticket` / 탑 몹 `roymc:tower_mob = sessionId`. 일반 종이·토템은 절대 입장권으로 인정하지 않음 · 출석 상점 핸들러 `royrpg:tower_ticket`(30코인)·`royrpg:tower_revive_ticket`(20코인) 등록 |
| 관리자 명령 | `/royrpg tower <setroom <theme>|generate [theme|all]|stop|leave|give <ticket|revive> <플레이어> [수량]|status>` · `/royrpg reset <플레이어> [weapons|jobs|tower|all|full]`(**tower** = 탑 기록 4종 테이블 삭제, **all**에도 포함) · `reset <플레이어>`는 UUID 문자열도 허용 |
| 설정 · DB | `config-version` **10** — 0.8.0(`config-version: 9`)은 **`config-v0.8.0.bak.yml`** 백업 후 교체 · 새 `tower.*` 섹션 + `messages.tower-*` · 새 테이블 4개: `royrpg_tower_daily` · `royrpg_tower_progress(player_uuid, scope, scope_id, checkpoint_floor, best_floor, updated_at)` · `royrpg_tower_coins` · `royrpg_tower_first_clear` (기존 11개 + 4 = 15개) |
| 자동 검증 | Paper 26.3 build 278: 신규 서버 **142/142** · 0.8.0 config·DB 승계 **14/14** ALL PASS, 예외 0건, 컴파일 경고 0건 (상점 7칸·PDC 분리, 탑 게시판 이벤트, 입장권·일일 2회·파티 차단·오프라인 유지·솔로 버튼, 1~7층 사이클·체크포인트 재도전·보스 드롭·최초 돌파·코인 캡 15·24마리 상한, 사망→관전→쉼터 부활, WIPE/LEAVE/ABORT/SHUTDOWN, 커스텀 이벤트 4종 발행 횟수) |

---

## 0.8.0 패치 요약 (0.7.1 → 0.8.0 — Frontier Wave 이벤트 C-1)

**RoyVisual 변경 없음** — `RoyRPG` 단독 구현입니다. `RoyCore 1.4.2`의 상점 50코인 뿔피리 슬롯(`royrpg:wave_horn` 액션 브리지)과 함께 배포합니다.

| 항목 | 내용 |
|---|---|
| 소환 아이템 | **도전장의 뿔피리**(`Material.GOAT_HORN` · PDC **`roymc:wave_summon_item`** = `"1"`). Frontier 월드 + 마을 보호 반경 밖에서 우클릭 시 1개 소모하고 시작(크리에이티브 제외). Homestead/Haven/분리 월드 · 보호 구역 안 · 이미 진행 중(본인·같은 파티) · 동시 실행 상한 초과는 **소모 없이 안내만** |
| 획득 3경로 | ① **특수 몬스터 드롭** — `SpecialMobListener.handleSpecialDeath`: ELITE `wave.drops.elite-horn-chance`(기본 0.20) · BOSS `boss-horn-chance`(기본 1.0) ② **일일 퀘스트 `WAVE_CLEAR`** — `quests.daily.include-wave-quest: true`(기본)이면 슬롯 2 후보 5종(채집 3·농사·웨이브)에 포함. 생성·첫 접근 시 뿔피리 1개 자동 지급(인벤 가득 시 **발밑 드롭**), DB `royrpg_daily_quests.horn_granted` 플래그로 중복 지급 차단 ③ **출석 상점 50코인**(`royrpg:wave_horn` 핸들러 등록) |
| 진행 규칙 | 총 **5웨이브**(`wave.total-waves`) · **동시 생존 24마리**(`wave.max-alive-mobs`) — 초과분은 큐 대기 후 처치되면 배치(`batch-size: 4`)만큼 추가 스폰 · 스폰 위치 시작점 12~24블록 안전 지면(용암·물·벽·공중·보호 구역 회피, 실패 시 시작자 근처 폴백) · 모든 몹 `setTarget(최근접 참가자)` · 1~4웨이브 일반+정예(기본 6·8·10·12, 정예 20% 반올림) · **5웨이브 최종: BOSS 1(ZOMBIE·CHARGER·IRON, HP 3x · `SpecialMobFactory.createBoss`) + 정예 2 + 일반 4** · 시작 시 같은 월드·48블록 안 파티원 자동 참여 |
| 안전 정리 | 전원 이탈(64블록 밖·오프라인 20초 유예, `leave-grace-seconds`) · 전멸(전원 사망) · 시간 초과(300초) · 관리자 중지(`/royrpg wave stop`) · 서버 종료(`onDisable` → `WaveService.shutdown()`) → **잔여 웨이브 몹 100% 제거(추적 + PDC `roymc:wave_mob` 반경 스캔) + 보스바 정리 + 강제 로드 해제 + `RoyWaveEndEvent` 정확히 1회**. 기동 시 잔여 웨이브 몹 고아 정리. 세션 동안 중심 청크 ± 2 강제 로드 후 종료 시 해제 |
| 보상(클리어) | **출석 코인 5~8**(하루 캡 10, `wave.rewards.daily-coin-cap` · 별도 테이블 **`royrpg_wave_coins`**) + **참가자 전원 무기 숙련도 XP 보너스 60**(손에 든 무기 계열 · `WeaponProficiencyService.addXp`라 Frontier 전용 규칙 준수) + 보스 드롭 · `WAVE_CLEAR` 퀘스트 진행 +1 (`Frontier`에서만) |
| 커스텀 이벤트 4종 | 패키지 **`com.roy.royrpg.api.event`** (`Event` + `HandlerList` + `getHandlerList()`): `RoyWaveStartEvent(waveId, world, center, starterId, participants, totalWaves, timeLimitSeconds)` · `RoyWaveStepEvent(..., waveIndex, totalWaves, spawnedCount, remainingCount, isBossWave)` — 각 웨이브 **시작(remaining=스폰 수, spawned=0)**과 **클리어(spawned=스폰 수, remaining=0)** 2회 발행 · `RoyWaveBossEvent(..., boss, displayName, maxHp)` — 보스 실제 스폰 직후 · `RoyWaveEndEvent(..., Result result, clearedWaves, totalWaves)` (`Result`: `CLEARED`, `FAILED_DEAD`, `FAILED_TIMEOUT`, `FAILED_LEFT`, `CANCELLED`). RoyRPG는 RoyVisual에 의존하지 않으며 미설치여도 기본 보스바 + 채팅 알림으로 완전 동작 |
| HUD | `RoyRPG` 기본 보스바(`🌊 웨이브 1/5 · 남은 적 6 · 남은 시간 04:52` 형식) — 웨이브 진행 중 **참가자의 XP 3초 보스바 억제**(이미 떠 있으면 숨김) → 종료 시 자동 복귀 (`XpBossBarService.isSuppressedByWave`) |
| 관리자 명령 | `/royrpg wave give <닉> [수량]` · `/royrpg wave start [닉]` · `/royrpg wave stop` (`royrpg.admin`, default op) + 탭완성 |
| `/roy` 메뉴 | **소환/강제 시작 버튼 없음** — MAIN 17번(GOAT_HORN)은 읽기 전용 **Wave 진행 상태·보유 뿔피리 개수 안내**만 표시(클릭해도 시작 안 함) |
| 설정 | `config-version` **9** — 0.7.1/0.7.0(`config-version: 8`) 설정은 **`config-v0.7.1.bak.yml`** 자동 백업 후 교체. 새 `wave.*` 섹션 + `quests.daily.include-wave-quest` + `quests.daily.wave_clear.*` + `messages.wave-*`. DB: `royrpg_wave_coins` 테이블 생성, `royrpg_daily_quests.horn_granted` 컬럼 자동 추가(`ALTER TABLE`, 기존 행 무손실) |
| 자동 검증 | Paper 26.3 build 278: 신규 서버 **165/165** · 0.7.1 config·DB 승계 **17/17** ALL PASS, 예외 0건, 컴파일 경고 0건 (소환 아이템 3경로, Frontier 외 월드·보호 구역 차단 미소모, 5웨이브·24마리 상한·보스 웨이브, 실패·취소·onDisable 정리, 커스텀 이벤트 4종 수신, XP 보스바 억제/복귀, 파티 자동 참여) |

---

## 0.7.1 패치 요약 (0.7.0 → 0.7.1 — 무기 숙련도 XP Frontier 전용)

**RoyCore · RoyVisual 변경 없음** — RoyRPG 단독 초소형 패치입니다.

| 항목 | 내용 |
|---|---|
| 새 설정 키 | `weapon.frontier-only-xp: true` (0.7.1 기본값) — `true`면 **Frontier 월드에서만** 무기 숙련도 XP 획득 · `false`면 0.7.0 동작 복귀 |
| 차단 지점 | `WeaponProficiencyService.addXp` — 기존 `WorldGuard.isDisabled(plugin, player)` 검사 직후 `if (cfg.weaponFrontierOnlyXp() && !plugin.core().isFrontierWorld(player.getWorld())) return;` |
| 자동 적용 범위 | 타격 XP(`addCombatXp`) · 처치 XP(`addKillXp`) · 파티 공유 XP(`PartyService.handleMobKill` → 각 파티원 `addKillXp`) 모두 `addXp`를 거치므로 한 곳에서 차단 |
| 결과 | `Frontier`만 XP 상승(레벨업·XP 보스바·DB 저장 그대로) · `Homestead` · `Haven` · 분리 월드(`Arcade` · `Atelier`) · 그 외 월드는 **0 XP** |
| `frontier-only-xp: false` | 분리 월드(`worlds.disabled`) 제외 모든 월드에서 획득(0.7.0과 동일 · `WorldGuard` 가드는 그대로 유지) |
| config 호환 | `config-version: 8` **유지** — 기존 0.7.0 `config.yml`에 새 키가 없어도 `RpgConfig.weaponFrontierOnlyXp()` 기본값 `true`로 안전 로드(백업·교체 없음) |
| 기타 | `/royrpg info` 0.7.1 줄 · 시작 로그 `무기XP=Frontier전용` · 자동 검증: 신규 서버 **70/70** · 0.7.0 config 승계 **14/14** ALL PASS (Paper 26.3 build 278, 예외 0건) |

---

## 0.7.0 변경 요약 (0.6.0 → 0.7.0 — 묶음 B: 정예 몬스터 + 현상수배 + 🧭 토벌 나침반)

**RoyCore 변경 없음** — RoyRPG 단독 변경(0.7.0)입니다. **모든 정예 기능은 `RoyCore.isFrontierWorld(world)`일 때만 동작**하며 `Homestead` · `Haven` · 분리 월드(`Arcade`·`Atelier`)는 **100% 바닐라 그대로**입니다.

### 0-1. 정예 몬스터 생성기 (`SpecialMobFactory`, `SpecialMobListener`, `special.*`)

| 항목 | 내용 |
|---|---|
| PDC 태그 (`roymc` 네임스페이스) | `special_tier`(ELITE/BOSS) · `special_role`(CHARGER/SNIPER/BOMBER/SUMMONER/ARMORED) · `special_element`(FIRE/FROST/POISON/IRON) · `bounty_owner`(현상수배 전용 소환 몹의 소유 플레이어 UUID) · `special_summon`(소환사 미니 몹 표식 — 무한 분열 방지) |
| 등급 `ELITE` (정예) | `Attribute.SCALE` **1.15** · HP **1.5x** · ATK **1.25x** (config 조절). 기존 `MobScalingService` 배율과 **곱으로 합산**되되 **총 HP `special.max-total-hp-multiplier: 3.0x` 상한** — PDC `roymc:special_tier` + `roymc:mob_scale`로 중복 스케일링 금지. 장비 일부(가죽/금/철 2부위, 드롭 확률 0) + 오라 파티클(20틱 주기 · 32m 내 플레이어가 있을 때만 2개 — N95 부하 최소) + 이름표 **`[정예] {속성} {역할} {몹}`** (`customNameVisible: true`) |
| 등급 `BOSS` (보스) | `SCALE` **1.40** · HP **3.0x** · ATK **1.5x** — 4·5단계 웨이브·탑 재사용용 **공개 API `SpecialMobFactory#createBoss(Location, EntityType, SpecialRole, SpecialElement)`** |
| `CHARGER` 돌격병 | `MOVEMENT_SPEED` ADD_SCALAR **+0.25**(+25%) · `ATTACK_KNOCKBACK` +0.6 · 근접 적중 시 추가 넉백(`on-hit-knockback: 1.1`) · 주손 IRON_SWORD |
| `SNIPER` 저격수 | 원거리 몹(스켈레톤·스트레이·보그드·약탈자·블레이즈·마녀) 우선 — 근접 몹에 지정되면 돌격병으로 대체 · 화살/투사체 피해 **1.25x** · 주손 BOW |
| `BOMBER` 자폭형 | 체력 **25% 이하에서 1회** 점멸 파티클 + **블록을 파괴하지 않는 폭발** `createExplosion(loc, 2.0, setFire=false, breakBlocks=false, entity)` (`roymc:special_role_used`로 1회 제한) |
| `SUMMONER` 소환사 | 체력 **50% 이하에서 1회** 미니 몹 **2마리** 소환(SCALE 0.8 · HP 0.5x · PDC `roymc:special_summon`) — 주변 소환수 `max-nearby-summoned: 6` 상한 보호, 소환수는 정예 승격·재소환 대상에서 제외 |
| `ARMORED` 철갑형 | `ARMOR` **+6** · 받는 피해 **20% 감소**(`damage-reduction: 0.20`) — 특수 인챈트 **`파쇄`(도끼)는 이 감소를 무시**하는 카운터 · 주손 IRON_AXE |
| 속성 `FIRE` 화염 | 근접 피격/타격 시 **2초 연소**(40틱) + `FLAME` 파티클 |
| 속성 `FROST` 빙결 | **2초 둔화**(`SLOWNESS` 40틱 amp 1) + `SNOWFLAKE` 파티클 |
| 속성 `POISON` 맹독 | **3초 독**(`POISON` 60틱) + `ITEM_SLIME` · `ENTITY_EFFECT` 파티클 |
| 속성 `IRON` 철갑 | `KNOCKBACK_RESISTANCE` **+0.4** · `ARMOR` **+4** + `CRIT` 파티클 |
| 보상 | 정예 처치 시 **처치 XP 2.0x**(보스 3.0x) · 출석 코인 **+1~2** — 보조직업 캡(`royrpg_daily_coins`)과 **분리된 `special.max-daily-coins: 6` 일일 캡**(`royrpg_special_coins` 테이블) · 철/금/인챈트 재료 소량 보너스 드롭(`special.bonus-drops`: IRON_INGOT 50% 1~2 · GOLD_INGOT 35% 1 · LAPIS_LAZULI 30% 1~3) |

### 0-2. B안 — Frontier 야생 자연 스폰 정예 승격 (`SpecialMobListener`, `special.wild-*`)

- `CreatureSpawnEvent`에서 **Frontier 월드 + `special.wild-spawn-reasons`(기본 `NATURAL`)의 적대 `Monster`**일 때 `special.wild-spawn-chance: 0.04`(4%) 확률로 **ELITE 승격**(보호 구역·이미 특수 몹·소환수는 제외).
- **부하 방지 상한**: 반경 `special.wild-cap-radius: 64.0` 안에 이미 정예가 `special.wild-cap-count: 2`마리 이상이면 승격을 건너뜁니다.
- `/roy → 관리자 → 핵심 설정 토글` **17번 슬롯 `정예 몹 스폰(Frontier)`** ON/OFF — `special.wild-enabled`를 `ConfigFileEditor`로 **주석을 살린 채** 저장합니다(기존 토글 10~16 유지).

### 0-3. A안 — 현상수배 퀘스트 `ELITE_HUNT` + `🧭 토벌 나침반` (`BountyService`, `bounty.*`)

| 항목 | 내용 |
|---|---|
| 일일 퀘스트 연동 | `quests.daily.elite-bounty-chance: 0.40` — 슬롯 2 랜덤 풀에 40% 확률로 **`ELITE_HUNT` 정예 토벌** 포함(목표 1마리 · 보상 5~7코인 · `quests.daily.elite_hunt.*`). 0이면 기존 4종만 |
| 판정 | **현상수배 전용 소환 정예**(PDC `roymc:bounty_owner`)와 **야생 자연 스폰 정예**(ELITE) **둘 다** 처치 시 `ELITE_HUNT` +1 — 파티 `share-hunt-quest` 동일 적용(같은 월드·48m). BOSS·일반 몹·소환수·다른 월드는 제외 |
| 현상수배 시작 | `ELITE_HUNT`가 미달성일 때 `/roy → 📜 일일 퀘스트` 또는 **마을 게시판 독서대 GUI**에서 해당 퀘스트를 클릭 → **Frontier 월드**면 플레이어 주변 **120~250블록** 안전 지형(물·용암·용암/마그마·베드록/보이드·비고체·블록 내부·보호 구역 회피, `getChunkAt` 청크 안전 로드)에 **전용 정예 1마리 확정 소환** + 나침반 지급. 다른 월드면 `Frontier 월드에서 나침반을 사용하거나 다시 클릭하세요.` 안내 |
| `🧭 토벌 나침반` | `Material.COMPASS` · PDC `roymc:bounty_compass`(quest_day) · `CompassMeta#setLodestone(좌표)` + `setLodestoneTracked(false)`로 정확한 방향 지시. 이미 있으면 좌표·로어만 갱신 |
| 실시간 액션바 | 주손/보조손에 나침반을 들면 `bounty.actionbar-interval-ticks: 15`틱마다 **`🧭 [정예] 화염 좀비 · 북동쪽 142m`**(8방위 한글 + m). 다른 월드면 **`🧭 [정예] 화염 좀비 · Frontier`**, 대상이 사라졌으면 `대상 사라짐 · 나침반 우클릭 재추적` |
| 근접 연출 | 대상 정예 30블록(`bounty.glow-radius`) 이내 진입 시 `setGlowing(true)` + `✦ 토벌 대상이 근처에 있습니다!` 1회(범위 밖에서 해제, 재진입 시 다시 알림) |
| 처치/완료 처리 | 대상 처치(소유자 또는 파티 공유) 또는 `ELITE_HUNT` 달성(야생 정예 처치 포함) 시 **나침반 자동 회수 + 행 정리 + 잔여 타깃 제거**. 다른 플레이어가 대상을 처치하면 `토벌 대상이 다른 플레이어에게 처치되었습니다.` 안내 후 재클릭으로 새 대상 수령 |
| 재접속/사망 대비 | `royrpg_bounties(uuid PK, quest_day, mob_uuid, world, x, y, z, label, active)` 저장 — 재시작·재접속 후 유지, 접속/리스폰 시 나침반 재지급. 대상이 사라졌으면 **나침반 우클릭으로 새 안전 지점 재추적(재소환, 쿨타임 `bounty.retrack-cooldown-seconds: 60`)** |
| 관리자 초기화 | `resetAll`(`/royrpg reset <닉> all|full`, `/roy` 전체 초기화) 시 현상수배 행·나침반·대상 정리 |

### 0-4. 추가 확정 UX (Roy님 지시 — 0.7.0에 함께 반영)

- **스킬 모드 기본 OFF + 마지막 저장값 유지**
  - 최초 접속(DB 저장값 없음) 기본값은 **OFF** — `skills.f-chain.default-enabled: false`(0.7.0 변경, 이전 `true`).
  - 스킬 모드를 바꿀 때마다(`Shift+F` 두 번 · `/royrpg toggle` · `/roy → 내 설정 → 스킬 모드`) **`royrpg_player_settings.skill_mode`(INTEGER, 기본 0=OFF)** 에 저장하고, 다음 접속·재시작 때는 **마지막 저장값**을 따릅니다(`SkillChainService#loadFromSaved` · `PlayerToggleService#skillModeEnabled/setSkillMode`).
  - 기존 0.6.0 DB 행은 그대로 두고 `ALTER TABLE ... ADD COLUMN skill_mode INTEGER NOT NULL DEFAULT 0`만 추가합니다(다른 토글·기존 데이터 무손실).
- **`f_chain` 매핑 변경** — 스킬 모드 ON에서 `F` → 2초 대기 후:

| 입력 | 0.2.1~0.6.0 (구) | **0.7.0 (새)** |
|---|---|---|
| `F` → **좌클릭** (몹 직접 좌클릭 포함) | 2번 스킬 | **1번 스킬(FIRST)** |
| `F` → **우클릭** (상호작용 블록은 보호 우선·대기 유지) | 3번 예약 슬롯(빈 슬롯 안내) | **2번 스킬(SECOND)** — 우클릭 이벤트는 취소 |
| `F` → **F** | 1번 스킬 | **보류** — 미발동, 대기만 조용히 해제 + 짧은 안내(`skill-chain-deferred`) |

  - HUD `skills.f-chain.format-on` = `✦ 스킬 모드 ON · [F] 선택 → [좌] {first} / [우] {second}`, `format-armed` = `▶ [좌] {first} · [우] {second} · [F] 보류 ({seconds}초)`.
  - 메시지 `skill-chain-on`·`skill-chain-off`·`skill-chain-armed-hint` 문구 갱신, `skill-chain-empty-slot` 삭제 → **`skill-chain-deferred`** 추가.
- **`PartyMenu` 21번 `[➕ 유저 초대]` 버튼 (LIME_DYE)** — 파티에 속해 있고 빈자리가 있을 때(`size < party.max-size`)만 노출(가득 차면 21번은 회색 유리판, 클릭 무시). 기존 `19 탈퇴 / 22 뒤로 / 25 해산`과 겹치지 않는 빈 슬롯.
  - 클릭 → 27칸 **`🤝 파티 초대`** 목록 GUI(`PartyMenu.InviteHolder`): 본인·이미 파티 중인 유저·오프라인을 뺀 온라인 유저를 이름순 머리 아이콘(0~17번 슬롯)으로 표시, 4번 안내(인원/만료), 22번 **`[← 뒤로]`**(파티 메뉴로). 초대할 유저가 없으면 13번에 `초대할 유저가 없습니다` 안내.
  - 머리 클릭 → **`partyService.invite(player, target)`** 실행(결과 메시지는 `PartyService`가 전송 — 보냄/이미 초대/가득 참/이미 파티 등) 후 목록을 새로 고칩니다.

### 0-5. 버전·마이그레이션·검증

- `config-version: 8` — 0.6.0(`config-version: 7`)은 **`config-v0.6.0.bak.yml`**로 자동 백업 후 새 기본값 교체(DB 유지).
- 새 SQLite 테이블 2개(`royrpg_bounties` · `royrpg_special_coins`) — 기존 8개 + 2 = 총 **10개**.
- 새 클래스: `SpecialMobFactory`·`SpecialMobListener`·`SpecialTier`·`SpecialRole`·`SpecialElement`(special), `BountyService`(bounty).
- 새 메시지 13종: `special-coin-gained`, `special-coin-capped`, `bounty-disabled`, `bounty-frontier-required`, `bounty-received`, `bounty-already-active`, `bounty-retracked`, `bounty-retrack-cooldown`, `bounty-nearby-notify`, `bounty-complete`, `bounty-target-lost`, `bounty-not-active`, `bounty-spawn-failed`.
- **동적 난이도 합산 보정**: `MobScalingService`는 정예/보스에 이미 붙은 등급 `ADD_SCALAR` modifier와 합산(1+a+b)되지 않고 **곱(tier×dyn)**이 되도록 동적 몫을 `tierHp × (dyn − 1)`로 확장하고, 이름표(`[정예] …`)는 덮어쓰지 않습니다.
- 자동 검증(Paper 26.3 build 278): **신규 서버 247/247 · 재시작 유지 9/9 · 마이그레이션(0.6.0 DB·config) 13/13 ALL PASS**, 예외·오류 0건, 컴파일 경고 0건. (스킬 모드 최초 OFF·DB 저장·재접속 유지·새 `f_chain` 매핑·파티 초대 GUI 포함)

---

## 0.6.0 변경 요약 (0.5.1 → 0.6.0 — 묶음 A: 파티 + Frontier 동적 난이도)

**RoyCore 변경 없음** — RoyRPG 단독 변경(0.6.0)입니다.

### 0-1. 파티 시스템 (`PartyService`, `PartyListener`, `PartyCommand`, `PartyMenu`)

| 항목 | 내용 |
|---|---|
| DB | `royrpg_parties (party_id TEXT PK, leader_uuid TEXT, created_at INTEGER)` · `royrpg_party_members (party_id TEXT, uuid TEXT PK, joined_at INTEGER)`. `party.persist: true`(기본)면 재시작·재접속 후에도 파티 유지, `false`면 파티를 DB에 쓰지 않고 기동 시 남은 기록 정리 |
| 최대 인원 | `party.max-size: 4` (솔로 = 1인 파티, XP 배율 1.0) |
| 명령어 `/party` (별칭 `/p`, 탭 완성) | `create` · `invite <플레이어>`(초대 **60초** 만료, `party.invite-expire-seconds`) · `accept` / `deny` · `leave`(리더가 나가면 다음 멤버에게 위임, 혼자면 해산) · `kick <플레이어>`(리더만) · `disband`(리더만) · `info` · `chat <메시지>`(`[파티] 닉네임: 내용`) |
| 팀킬 방지 | `party.friendly-fire: false`(기본) — 같은 파티원 사이의 근접·투사체·스킬(`EntityDamageByEntityEvent`, `PartyListener` HIGHEST) 피해 취소 + 공격자 액션바 안내(1.5초 스팸 방지) |
| 1타 인정 · 처치 XP 공유 | `party.require-hit: true`(기본) — 몹을 1대 이상 때린 파티원만 공유(`WeakHashMap<UUID, Set<UUID>>` 타격 기록, 몹 사망 시 정리). 같은 월드(`worlds.disabled` 제외) + `party.share-radius: 48.0` 이내 적격 파티원에게 처치 XP 공유. 배율 `party.xp-multipliers`: **1인 1.0 / 2인 0.75 / 3인 0.65 / 4인 0.55** (적격 공유 인원 = 처치자 포함 기준) |
| 일일 퀘스트 합산 | `party.share-hunt-quest: true`(기본) — 같은 월드(Frontier) + 48블록 이내 파티원의 HUNT 퀘스트 진행도도 +1 (1타 조건 없음). `party.share-gather-quest: false`(기본) — true면 채집/농사 진행도도 반경 내 같은 종류 퀘스트 파티원에게 공유 |
| 처치 보상 일원화 | `EnchantCombatListener.onDeath` → `PartyService.handleMobKill(killer, entity)` — 공유 XP(파티 배율 × 동적 난이도 XP 배율) + HUNT/채집 퀘스트 집계. `WeaponProficiencyService.addKillXp(player, category, type, bonusMultiplier)` 오버로드 추가 |
| 사이드바 파티원 줄 | `royrpg_player_settings.sb_party INTEGER NOT NULL DEFAULT 1` 자동 마이그레이션(`PRAGMA table_info` + `ALTER TABLE`). `/roy → 내 설정` **21번 슬롯** `파티원` ON/OFF 토글(기존 19/20/24/25와 겹치지 않음). `SidebarHudService.partyLines` — 다른 팀원 최대 3명(리더 우선)을 1줄씩: 같은 월드 `김민수 ❤18 24m` · 다른 월드 `김민수 다른월드` · 오프라인 `김민수 오프라인` (이름 최대 10자, 평문 24자 이하로 잘라 Bedrock 안전) |
| `/roy` 연동 | MAIN **16번 슬롯 `🤝 파티`** → `PartyMenu`(27칸): 파티 없으면 13번 `[🤝 파티 만들기]` · 있으면 10~13번 파티원 머리(리더 👑) + 19번 `[탈퇴]` · 25번 `[해산]`(리더만 TNT, 아니면 BARRIER 안내) · 22번 `[뒤로]`(→ `/roy` MAIN) |

### 0-2. Frontier 전용 동적 몬스터 난이도 (`MobScalingService`, `scaling.*`)

- **`RoyCore.isFrontierWorld(world)`일 때만 동작** — `Homestead` · `Haven` · 분리 월드(`Arcade`·`Atelier`)는 **100% 바닐라 그대로**(속성·PDC·이름표 일절 변경 없음).
- 적용 대상: `CreatureSpawnEvent`에서 `scaling.spawn-reasons`(기본 `NATURAL` · `SPAWNER` · `REINFORCEMENTS`)의 적대 `Monster` 스폰 시 1회. PDC `roymc:mob_scale`(DOUBLE)가 이미 있으면 건너뜀(중복 방지). `scaling.enabled: true`.
- 기준 플레이어: `scaling.search-radius: 64.0` 이내 가장 가까운 플레이어. 그 플레이어가 파티 중이면 **같은 반경·월드 파티원 평균** 점수 사용.
- `weaponScore` = 보유 무기 숙련도 최고 레벨(1~20) · `gearScore` = 착용 갑옷(다이아=1, 네더라이트=2 …) + 주무기 티어·인챈트 점수(특수 인챈트 0.5/개, 바닐라 인챈트 레벨당 0.1) — 상한 `scaling.gear-score.max: 10.0`.
- `hpMult = clamp(1.0 + weaponScore×0.08 + gearScore×0.12, 1.0, 2.5)` · `atkMult = clamp(1.0 + weaponScore×0.04 + gearScore×0.06, 1.0, 1.8)`.
- `Attribute.MAX_HEALTH`·`ATTACK_DAMAGE`에 **transient** `AttributeModifier`(`royrpg:mob_scale_hp` / `royrpg:mob_scale_atk`, `ADD_SCALAR`) 적용 후 현재 체력을 최대 체력으로 채움.
- 이름표: `scaling.show-name-min-scale: 1.25` 이상일 때만 `Lv.{round(scale×4)} {몹 한글 이름}` (예: `Lv.10 좀비`), `customNameVisible = scaling.name-visible: false`(기본 — 조준할 때만 보임).
- 보상 연동: `scale > 1.0`인 몹 처치 시 처치 XP 보너스 `xpMult = min(1.0 + (scale - 1.0) × 0.5, 1.8)` (예: scale 1.8 → 1.4배).
- 관리자 토글: `/roy → 관리자 → 핵심 설정 토글` **16번 슬롯 `동적 난이도(Frontier)`** ON/OFF (`scaling.enabled`, `ConfigFileEditor` 주석 보존 저장).

### 0-3. 버전·마이그레이션·검증

- `config-version: 7` — 0.5.1/0.5.0(`config-version: 6`)은 `config-v0.5.1.bak.yml`로 자동 백업 후 새 기본값 교체(DB 유지).
- 새 SQLite 테이블 2개(`royrpg_parties` · `royrpg_party_members`) — 기존 6개 + 2 = 총 **8개**. `royrpg_player_settings.sb_party` 자동 컬럼 추가(기존 행 무손실, 기본 1).
- 새 클래스: `PartyService`·`PartyListener`·`PartyCommand`·`PartyMenu`(party), `MobScalingService`(scaling).
- 새 메시지: `party-*` 34종(`party-usage` … `party-friendly-fire-blocked`).
- 자동 검증(Paper 26.3 build 278): **신규 서버 254/254 · 재시작 유지 9/9 · 마이그레이션(0.5.1 DB·config) 19/19 ALL PASS**, 예외·오류 0건, 컴파일 경고 0건.

---

## 0.5.1 변경 요약 (0.5.0 → 0.5.1 — 빠른 UX 패치)

**/roy 달력·상점 뒤로가기 연결 + 우측 사이드바 항목별 ON/OFF 4토글 + 일일 퀘스트 2줄 통합** 패치입니다. RoyCore 1.4.1과 함께 배포합니다.

| 항목 | 내용 |
|---|---|
| `/roy` 뒤로가기 | `RoyMenu` MAIN에서 `RoyCore.openCalendar(player, () -> openMain(player))` / `openShop(player, () -> openMain(player))`로 호출 → 달력·상점 하단의 **`← 돌아가기`** 클릭 시 `/roy` MAIN 복귀 |
| 사이드바 항목 토글 4개 | `royrpg_player_settings`에 `sb_job`(보조직업)·`sb_skill`(스킬 모드)·`sb_coins`(출석 코인)·`sb_quests`(일일 퀘스트) 컬럼 추가(기본 `1`=ON). 기존 DB는 `PRAGMA table_info`로 빠진 컬럼만 `ALTER TABLE ADD COLUMN`(기존 행 무손실). `PlayerToggleService.SidebarItem`·`sidebarItemEnabled`·`toggleSidebarItem`·`anySidebarItemEnabled` |
| 사이드바 표시 | `SidebarHudService.buildLines` — 켜진 항목만 순서대로 `보조직업 → 스킬 모드 → 출석 코인 → 일일 퀘스트 2줄`. 전부 끄거나 사이드바 마스터 토글 OFF면 숨김(메인 스코어보드 복귀). 퀘스트 줄: 진행 중 `사냥 5/12` · 달성 `사냥 완료! 게시판` · 수령 `사냥 수령 완료`(짧은 이름: 사냥·광석·벌목·낚시·농사, 24자 이내) |
| 내 설정 GUI | 기존 3토글(10 스킬 모드 · 12 사이드바 전체 · 14 XP 보스바) 유지 + **19 보조직업 · 20 스킬 모드 · 24 출석 코인 · 25 일일 퀘스트**(LIME_DYE/GRAY_DYE, 22 뒤로가기 기준 좌우 대칭). 클릭 즉시 DB 저장 + 사이드바 즉시 갱신 |
| `config-version` | **6 유지**(새 설정 키 없음 — DB 컬럼만 자동 마이그레이션, 0.5.0 config 그대로 사용) |

---

## 0.5.0 변경 요약 (0.4.0 → 0.5.0)

**개인 일일 퀘스트(하루 2개) + 등록된 마을 게시판 독서대 GUI + 마을 반경 보호 연동 + 분리 월드 기능 비활성**을 넣은 버전입니다. RoyCore 1.4.0과 함께 배포합니다.

### 0-1. 개인 일일 퀘스트 (`QuestService`, `royrpg_daily_quests`)

| 항목 | 내용 |
|---|---|
| 하루 2개 구성 | **슬롯 1(고정) `HUNT` 사냥** — `Frontier` 월드에서만 집계(설정 `quests.daily.hunt.mobs`: 좀비·스켈레톤·크리퍼·거미 등 일반 적대 몹 10종, 목표 8~15, 보상 3~5코인) · **슬롯 2(랜덤)** `채집`(`MINING`/`LUMBER`/`FISHING`) 또는 `농사`(`FARMING`) 중 1개. `채집 3종은 Frontier 월드에서만`(자연 광물·자연 원목만 — `PlacedBlockCache` 설치 블록 제외, 낚시는 `CAUGHT_FISH`) · `농사는 분리 월드(worlds.disabled) 제외 전 허용 월드`에서 다 자란 작물 수확만(설치 완성 작물 제외) |
| 05:00 KST 경계 | `questDayKey(epochMillis)` = `(KST 현재 시각 - reset-hour시간, 기본 5)`의 날짜(`YYYY-MM-DD`). 서버가 새벽 5시에 꺼져 있어도 **경계가 지난 첫 접근 때 생성·저장**(누락 0건). 전날 미완료 퀘스트는 유지하지 않고 무조건 새 2개로 재생성 |
| 결정적 시드 | `Objects.hash(uuid, questDay)` 로 슬롯 2 종류·목표·보상을 결정 → 같은 날 재접속·재생성 시 같은 2개 유지 |
| 자동 지급 없음 · 수동 수령 | 목표 달성 시 `상태: 완료 가능 (게시판으로!)` + 액션바 `✦ 일일 퀘스트 달성! 마을 게시판(독서대)에서 보상을 받으세요.` + `UI_TOAST_CHALLENGE_COMPLETE` 효과음만 보냄. **등록된 마을 게시판 독서대**(`RoyCore.getTownService().isTownBoard(block)`)를 우클릭 → **27칸 일일 퀘스트 GUI**(`QuestBoardGui`) → 달성된 퀘스트 클릭 → `RoyCore.addCoins(uuid, name, reward, "royrpg:quest")` + `claimed=1` 저장 + 축하 효과음/액션바. **중복 수령 절대 차단**(DB `claimed=0` 조건부 1행 갱신 + 메모리 확인) |
| 게시판 활성화 | RoyCore가 등록된 독서대 우클릭 시에만 `TownBoardInteractEvent`를 발행(바닐라 책 열기 취소). `QuestBoardGui`가 이 이벤트를 받아 GUI를 엽니다. **아무 독서대나(미등록)는 열리지 않음** |
| `/roy` 연동 | MAIN 15번 슬롯에 `📜 일일 퀘스트` 추가 → `QUESTS` 화면에서 오늘의 2개 진행 현황 확인. **클릭해도 수령 불가** — `보상 수령은 마을 게시판(등록된 독서대)에서만 가능합니다.` 안내만 표시 |
| 관리자 초기화 | `RoyRPG.resetAll(UUID)`(`/royrpg reset <닉> full`) 시 `royrpg_daily_quests`의 해당 플레이어 행을 삭제하고 캐시를 비워 다음 접근 때 새 2개가 즉시 재생성 |
| 저장 방식 | 인메모리 캐시 + `dirty` 플래그 → 완료·수령·퇴장 시 즉시 저장, 그 외에는 30초 주기 `flushAll` |

### 0-2. 보호 구역·월드 가드

- **`ProtectionGuard`**: `RoyCore.getTownService().isInTownRadius(location)`를 먼저 확인해 **등록된 마을 반경(게시판 중심 3D 거리)** 도 보호 구역으로 판정(기존 `safe-radius`·복귀 영역과 함께). 마을 반경 내 범위 스킬·파괴·대시 제한 유지.
- **분리 월드 기능 비활성** (`WorldGuard`): `RoyCore.isDisabledWorld(world)`(`worlds.disabled`: `Arcade`, `Atelier`, 추가 한 줄)에서는 `JobService.addXp`·`grantJobCoins`·`WeaponProficiencyService.addXp`·`SkillService.tryCast`(BLOCKED + `world-disabled-blocked` 액션바)·퀘스트 집계가 모두 비활성됩니다.
- **설치 블록 캐시 순서 버그 수정(0.5.0)**: `PlacedBlockListener.onBreak`의 기록 삭제를 다음 틱으로 미뤄 같은 `BlockBreakEvent`의 `MONITOR` 단계에서 보조직업·퀘스트가 `isPlaced()`를 먼저 읽도록 했습니다(이전에는 설치 광석·원목이 자연 블록으로 오인되어 XP·퀘스트에 집계될 수 있었음).

### 0-3. 기타

- `config-version: 6` — 0.4.0(`config-version: 5`) 설정은 `config-v0.4.0.bak.yml`로 자동 백업 후 교체(DB 유지).
- 새 SQLite 테이블: `royrpg_daily_quests` (기존 5개 + 1 = 총 6개).
- 새 클래스: `QuestService`, `QuestType`, `DailyQuest`, `QuestBoardGui`(quest), `WorldGuard`(protection).
- 새 메시지: `quest-complete-notify`, `quest-complete-title`, `quest-complete-subtitle`, `quest-claimed`, `quest-claimed-actionbar`, `quest-already-claimed`, `quest-not-complete`, `quest-claim-at-board`, `quest-board-opened`, `world-disabled-blocked`.

---

## 0.4.0 변경 요약 (0.3.0 → 0.4.0)

### 0-1. `/roy` 통합 GUI 허브 (별칭 `/roygui`, `/roymenu`)

| 화면 | 내용 |
|---|---|
| **MAIN** (27칸) | `출석 달력` → RoyCore 달력 GUI 즉시 오픈 · `출석 상점` → RoyCore 상점 GUI 즉시 오픈 · `내 숙련도 / 스킬`(무기 4계열 Lv·XP·해금 스킬) · `보조직업 선택/전환`(5개 직업 아이콘 클릭 즉시 선택/전환, 현재 활성 표시) · `내 설정`(스킬 모드 ON/OFF · 사이드바 ON/OFF · XP 보스바 ON/OFF) · 권한자(`roycore.admin`/`royrpg.admin`/OP)에게만 우측 하단 **`관리자 메뉴`** |
| **ADMIN** | `플레이어 관리 & 초기화` · `특수 인챈트 북 20종 지급` · `핵심 설정 토글` · `플러그인 리로드`(RoyCore+RoyRPG 즉시 리로드) |
| **ADMIN_PLAYERS → ADMIN_PLAYER_ACTION** | 접속 중인 플레이어 머리 클릭 → 무기 4계열 / 보조직업 전체 **`+1` · `+5` · `Lv.10(최대)` · `초기화`** 버튼 + 빨간 **`전체 초기화 (코인·출석·레벨)`** → **2단계 확인 GUI(`[확인]` / `[취소]`)** → `RoyCore.resetAll` + `RoyRPG.resetAll` 동시 실행. **인벤토리 아이템은 절대 삭제하지 않음** |
| **ADMIN_BOOKS** | 특수 인챈트 북 20종 아이콘 목록 — 클릭 시 즉시 본인 인벤토리에 1권 지급 |
| **ADMIN_TOGGLES** | 클릭 즉시 ON/OFF + **`config.yml` 저장(주석 유지) + 리로드**: 입력 모드(`f_chain`↔`direct`) · `Chop Tree` · `VeinMine` · `FastLeafDecay` · `신속 ↔ 2단 점프 배타`(`allow-speed-with-double-jump`) · `사이드바` 전체 ON/OFF |

### 0-2. 5번째 보조직업 농부 (`JobType.FARMER`, 괭이 `*_HOE`)

| 레벨 | 효과 | 설정 |
|---|---|---|
| Lv.3 | **수확량 보너스** — 다 자란 작물 수확 시 확률로 +1개 + `JobFeedback`(액션바·소리·파티클) | `jobs.farmer.drop-bonus-chance: 0.20` |
| Lv.5 | **자동 다시 심기(드롭 차감 방식)** — `block.getDrops(tool, player)`에서 **씨앗 1개만 차감**(밀→`WHEAT_SEEDS`, 비트→`BEETROOT_SEEDS`, 당근→`CARROT`, 감자→`POTATO`, 네더 사마귀→`NETHER_WART`)하고 `setDropItems(false)` 후 나머지만 직접 드롭 → 같은 자리에 `age=0` 즉시 재파종. **인벤 씨앗 0개여도 작동 · 복사 0건**, 드롭에 씨앗이 없으면 재파종 건너뜀 | `jobs.xp.crop: 6` |
| Lv.8 | **3×3 넓은 범위 수확 (`Shift + 괭이` 좌클릭 또는 우클릭)** — **다 자란 작물만** 수확(덜 자란 작물 절대 보호) · 보호 구역 비활성 · 내구도는 실제 수확 칸수만큼 1씩(`per_crop`, 밑둥 포함 최대 9) 또는 1회당 1(`per_use`) · **내구도 1 자동 중단 보호**. Lv.5 자동 다시 심기가 해금돼 있으면 3×3 작물에도 동일 적용 | `jobs.farmer.area-radius: 1`, `jobs.farmer.area-durability-mode: "per_crop"`(`"per_use"`로 한 줄 전환) |
| Lv.10 | **희귀 수확 보너스** — 황금 당근 / 추가 씨앗 ×2 / 코인 캡 연동(`grantJobCoins`) + `job-rare-found` 피드백 | `jobs.farmer.rare-chance: 0.03`, `jobs.farmer.rare-coin-chance: 0.30` |

- **0.9.1 괭이 우클릭 수확**: 괭이를 들고 다 자란 작물을 **우클릭 = 1칸 수확** · **Shift+우클릭 = Lv.8 3×3 범위 수확**. 미성숙 작물·빈 땅·맨손·보호 구역은 이벤트를 취소하지 않아 바닐라 그대로(달콤한 열매는 우리 로직이 한 번만 드롭). 내구도 1 보호·Lv.5 재파종·보너스·XP·퀘스트는 좌클릭과 동일.
- **0.9.1 도구 무관 퀘스트**: 일일 `농사` 퀘스트 진행도는 맨손·다른 도구로 다 자란 작물을 수확해도 +1(설치 완성 작물·미성숙 작물·분리 월드 제외). 보조직업 XP·보너스·재파종·3×3은 괭이 전용.
- XP: 다 자란 작물 수확 시 `jobs.xp.crop: 6`(칸마다). 미성숙 작물 0 XP·0 보너스.
- 완성 상태로 플레이어가 직접 설치(`BlockPlaceEvent`)한 작물은 보상·재파종 대상에서 제외(설치/복사 악용 방지, 30분 TTL).

### 0-3. 벌목꾼 자동 묘목 개선 (0.4.0)

1. 밑둥을 캔 직후 인벤토리에 해당 묘목이 있으면 → **즉시 1개 소모해 심기**(기존 유지, `consume-item: true`).
2. 인벤토리에 없으면 → **`FastLeafDecay`가 잎을 부수며 떨어지는 첫 번째 해당 묘목 1개를 가로채**(드롭에서 1개만 제거, `JobSupport.takeOneItem`) 비어 있는 밑둥 자리에 자동 심기(풀 심기 소리 + 파티클).
3. 잎에서도 묘목이 나오지 않았을 때만 짧은 안내 액션바(`job-sapling-missing`) 1회.

### 0-4. 가시성 개편 — XP 보스바 · 레벨업 타이틀 · 우측 3줄 사이드바

- **XP 보스바** (`XpBossBarService`, adventure BossBar): 플레이어별 1개 재사용, XP 획득 시 `⛏ 광부 Lv.4 · 62% (+12 XP)` / `⚔ 검 Lv.5 · 34% (+15 XP)` 표시 후 `xp-bossbar.duration-ticks`(기본 60틱 = 3초) 뒤 자동 숨김. 액션바 스킬 HUD와 충돌 없음. 개인별 ON/OFF(`/roy` → 내 설정).
- **레벨업 연출** (`LevelUpEffects`): 중앙 타이틀 `레벨 업!` / `{대상} Lv.{N} 달성! · [검기] 해금`(새 스킬·직업 능력 해금 시) + `ENTITY_PLAYER_LEVELUP`(마스터: 직업 Lv.10 / 무기 Lv.12는 `UI_TOAST_CHALLENGE_COMPLETE`) + `TOTEM_OF_UNDYING`·`FIREWORK` 파티클.
- **사이드바** (`SidebarHudService`, A안): 제목 `✦ RoyMC`, 줄 1 `보조직업: 광부 Lv.4`(미선택 `없음`), 줄 2 `스킬 모드: ON`(OFF/`DIRECT`), 줄 3 `출석 코인: 45`(RoyCore 잔액). 기본 ON(`sidebar.enabled: true`), `sidebar.refresh-ticks: 20`, 개인별 ON/OFF는 `royrpg_player_settings` 테이블에 저장, 퇴장 시 정리, 다른 플러그인 스코어보드와 충돌하면 `sidebar.enabled: false`로 즉시 끄기.

### 0-5. 관리자 초기화 명령어

- `/royrpg reset <플레이어> [weapons|jobs|all|full]` (권한 `royrpg.admin`, 기본 `all`, 탭 완성)
  - `weapons` = 무기 숙련도 4계열 Lv.1·XP 0 (`WeaponProficiencyService.resetWeapons`)
  - `jobs` = 보조직업 5종 Lv.1·XP 0·마스터 해제·활성 직업 없음·전환 쿨타임/전투락·일일 코인 캡 초기화 (`JobService.resetJobs`)
  - `all` = RoyRPG 전체(무기+보조직업+스킬 쿨타임/선택/스킬 모드/전투 상태) (`JobService.resetAll` / `RoyRPGPlugin.resetAll`)
  - `full` = **RoyCore.resetAll(출석·코인) + RoyRPG.resetAll 를 함께 실행** — 처음 접속한 캐릭터 상태로 원샷 리셋
- 인벤토리 아이템·대기 보관함은 어떤 초기화에서도 삭제하지 않습니다.

### 0-6. 기타

- `config-version: 5` — 0.3.0(`config-version: 4`) 설정은 `config-v0.3.0.bak.yml`로 자동 백업 후 교체(DB 유지).
- 새 클래스: `FarmerAbility`, `XpBossBarService`, `LevelUpEffects`, `SidebarHudService`, `PlayerToggleService`(settings), `RoyMenu`(gui), `ConfigFileEditor`(util).
- 새 SQLite 테이블: `royrpg_player_settings (player_uuid, sidebar, xp_bar, updated_at)` — 기존 4개 + 1 = 총 5개.

---

## 0.3.0 변경 요약 (0.2.1 → 0.3.0)

### 0-1. 2차 특수 인챈트 10종 추가 (1차 10종 + 2차 10종 = 총 20종)

| 인챈트 (id) | 부여 | 효과 | 기본 정책 |
|---|---|---|---|
| **빙결** `frost` | 검·도끼 | 타격 시 둔화 1초(`SLOWNESS` 0) + 냉기 파편(`SNOWFLAKE`·청백 `DUST`) | **PvE 전용**(`allow-pvp: false`), 같은 대상 재적용 5초(`internal-cooldown-ms: 5000`) |
| **검기 증폭** `slash_amp` | 검 | 검기(`sword_slash`) 사거리 ×1.35 · 피해 ×1.25 · 폭 ×1.25 + 이중 호·색 DUST·돌풍 파티클 | PvE 전용 기본(플레이어 대상은 증폭 전 기본 수치) |
| **파쇄** `shatter` | 도끼 | PvE 추가 피해 +2.0 + 방어구 파편·묵직한 타격음 / PvP 허용 시 **방패 쿨다운 연장**(막지 않아도 +60틱, 막은 바닐라 100틱 위에 추가 → 160틱, 1틱 지연 적용) | PvE 전용 기본 |
| **화염폭** `flame_blast` | 석궁 | 착탄 반경 2.8블록 피해 6.0(`entity.damage(amount, shooter)`, **`world.createExplosion` 금지 — 지형 파괴 없음**) + `EXPLOSION_EMITTER`·`FLAME`·`LARGE_SMOKE`·폭발음 | PvE 전용 기본 · 보호 구역 비활성 · 아군(플레이어)·길들인 동물·주민 제외 · **다중 사격은 가운데 1발만**(`center-arrow-only: true`, 화살 PDC `royrpg:shot_center`) |
| **급소** `vital_point` | 창 | 시야~대상 히트박스 중심 거리 ≥ 3.5블록 적중 시 피해 ×1.35 + `CRIT`·붉은 DUST | PvE 전용 기본 · **견인과 상호 배타**(모루 합성 + 발동 시 이중 검사, 둘 다 있으면 견인 우선) |
| **2단 점프** `double_jump` | 신발 | 공중에서 점프 재입력(`PlayerInputEvent` 상승 에지) 시 Y 0.55 재도약, 착지 전 1회, 쿨 1.5초 + `CLOUD`·`GUST`·바람 소리 | **신속과 상호 배타**(`allow-speed-with-double-jump: false`) · 활공·탈것·물속 차단 |
| **착지 충격파** `landing_shockwave` | 신발 | 2단 점프 후 또는 3블록 이상 낙하 착지 시 반경 3.0 몹에게 피해 5.0 + 넉백 0.7(1틱 지연) + `CLOUD` 링·바닥 파편 | PvE 전용 기본 · 보호 구역 비활성 · 내부 쿨 1초 · 신속과 상호 배타 |
| **보호막** `barrier` | 흉갑 | 30초 쿨마다 흡수 하트 2개(+4 HP): `Attribute.MAX_ABSORPTION` transient +4 + `setAbsorptionAmount(4)` | 흉갑을 벗으면 모디파이어 제거·남은 흡수 클램프 |
| **허기 절약** `hunger_saver` | 바지 | `EntityExhaustionEvent`의 달리기·점프·점프달리기·걷기 소모 × 0.65 (취소하지 않고 배율만) | 상시 |
| **경보** `alert` | 투구 | 0.5초 주기로 반경 12블록의 적대 몹(`Enemy`) 감지 → **새로 들어온 몹만** `player.spawnParticle`+`player.playSound` 개인 전용 펄스 | **15초 침묵**(플레이어+몹 쌍) · `setGlowing` 미사용 |

- **PvE 전용 기본**: 2차 인챈트의 `enchants.<id>.allow-pvp`(기본 `false`)를 `true`로 바꾸면 플레이어(PvP) 대상에도 적용됩니다(빙결·검기 증폭·파쇄·화염폭·급소·착지 충격파 6종).
- **상호 배타**: `급소 ↔ 견인`은 항상 배타. `신속 ↔ 2단 점프/착지 충격파`는 `enchants.allow-speed-with-double-jump: false`(기본)일 때 배타, **`true`로 한 줄만 바꾸면 모루 합성에서 둘 다 허용**됩니다(이미 합성된 장비는 소급 삭제하지 않고, 발동 시에도 설정을 다시 확인). 신속과 2단 점프/착지가 함께 붙은 장비는 기본 설정에서 `신속`이 우선 동작합니다.
- **출석 상점·`/royrpg givebook`**: 특수 인챈트 북 핸들러와 명령어가 20종 전체를 지원(`skill-book-shop.pool` 20종, `/royrpg info` 문구 갱신).

### 0-2. 대기 목록 5건

1. **창 `회오리` 개선 + `f_chain` 몹 직접 좌클릭 보완**
   - `spear-whirl`: 소량 피해(공격력 × `damage-ratio: 0.4`) + 넉백 **1.3** + **1틱 지연**(`CombatImpulse`)으로 바닐라 넉백 덮어쓰기 방지.
   - `f_chain` 대기 중 **몹을 직접 좌클릭(`EntityDamageByEntityEvent`)해도 2번 스킬(SECOND)이 발동**합니다. 대기를 먼저 소비(disarm)하므로 같은 클릭의 `PlayerInteractEvent`와 중복 발동하지 않습니다.
2. **보조직업 연쇄 파괴 개별 ON/OFF** — `jobs.lumberjack.chop-tree.enabled: true`, `jobs.miner.vein-mine.enabled: true`. `false`면 속도·드롭·묘목·행운·탐지 펄스 등 다른 기능은 그대로 두고 연쇄 파괴만 꺼집니다.
3. **자동 묘목 심기 개선(묘목 1개 소모 유지)** — `jobs.lumberjack.auto-sapling.enabled: true`, `consume-item: true`. 묘목이 없으면 액션바 `묘목이 부족해 자동 심기를 건너뛰었습니다.`, 심으면 `Sound.BLOCK_GRASS_PLACE` + 반짝임 파티클.
4. **빠른 나뭇잎 제거(FastLeafDecay)** — `jobs.lumberjack.fast-leaf-decay.enabled: true`(`interval-ticks: 2`, `blocks-per-tick: 3`, `leaf-search-radius: 3`). Chop Tree가 끝난 나무에 인접했던 **자연 나뭇잎(`persistent == false`)만** 2틱마다 3개씩 `breakNaturally`(드롭 정상 지급 → 묘목 보충 시너지). 장식용 잎(`persistent == true`)과 다른 살아 있는 원목에 3×3×3으로 닿은 잎은 보호, 보호 구역 비활성.
5. **확률/패시브 발동 가시성 강화** — 벌목꾼(추가 드롭, 사과·막대기), 광부(행운 시너지), 발굴가(보물·희귀), 낚시꾼(이중 입질·보물·희귀) 발동 시 짧은 액션바 + 가벼운 효과음 + 반짝임 파티클(`HAPPY_VILLAGER`·`END_ROD`). `jobs.feedback.enabled: true`로 한 번에 끌 수 있습니다(낚시꾼 기존 액션바는 유지, 소리·파티클만 토글).

### 0-3. 기타

- `config-version: 4` — 0.2.1 설정(`config-version: 3`)은 `config-v0.2.1.bak.yml`로 자동 백업 후 교체(DB 유지).
- 새 클래스: `ArmorEnchantListener`(2단 점프·착지 충격파·허기 절약), `AlertService`(경보), `EnchantTargets`(AoE 제외 대상 판정), `JobFeedback`(발동 알림), `SkillDamage`(피해 적용 공통 헬퍼).
- `ArmorEnchantTask`에 보호막 추가, `SkillDamage` 경유로 스킬·2차 인챈트 피해 통일.

---

## 0.2.1 변경 요약 (0.2.0 → 0.2.1)

### 0-1. 스킬 발동 방식 기본값 = EliteMobs식 F 커맨드 체인 (`skills.input-mode: "f_chain"`)

| 입력 | 동작 |
|---|---|
| `Shift + F` 두 번 (600ms 이내, `toggle-double-tap-ms`) | **스킬 모드 ON ↔ OFF** 토글 (무기 소지 시). ON=높은 음(1.4) / OFF=낮은 음(0.8) |
| `Shift + F` 한 번 | 토글하지 않고 `Shift+F 한 번 더 → 스킬 모드 ON/OFF` 힌트만 (이벤트는 취소) |
| 스킬 모드 **OFF**일 때 `F` | 바닐라 손 바꾸기 그대로 통과 |
| 스킬 모드 **ON**, 평상시 `F` | 이벤트 취소 → **스킬 입력 대기** 진입 (`window-ms`, 기본 2초). 차임음 + 액션바 `▶ [F] 검기 · [좌] 발도 · [우] — (2.0초)` |
| 대기 중 `F` | **1번 스킬(FIRST)** 발동, 대기 종료 |
| 대기 중 `좌클릭` | **2번 스킬(SECOND)** 발동, 대기 종료 (좌클릭 이벤트는 취소하지 않아 블록 파괴·스윙 방해 없음) |
| 대기 중 `우클릭` | **3번 스킬(THIRD) 예약 슬롯** — 비어 있어 `3번 스킬 슬롯이 비어 있습니다.` + 낮은 실패음, 대기 종료. 상자·문·작업대 등 상호작용 블록 우클릭은 보호 우선으로 대기를 소비하지 않고 바닐라 동작 |
| 2초 경과 | 조용히 대기 해제, 액션바가 평상시 스킬 모드 ON HUD로 복귀 (별도 스팸 메시지 없음) |
| 무기 미소지 | `F`·`Shift+F` 모두 바닐라 손 바꾸기 그대로 (건축·생활 편의) |

- **스킬 모드 기본값**: `skills.f-chain.default-enabled: true` — 접속 직후부터 `F` 대기 사용 가능. `/royrpg toggle`로도 ON/OFF.
- **HUD 액션바** (`f_chain`):
  - OFF: `✦ 스킬 모드 OFF · Shift+F 2번으로 켜기`
  - ON: `✦ 스킬 모드 ON · [F] 선택 | 검기 / 발도`
  - 대기 중: `▶ [F] 검기 · [좌] 발도 · [우] — (1.9초)` — 미해금은 `발도 Lv.12`, 쿨타임은 `검기 (3.2초)`로 표시
  - 형식은 `skills.f-chain.format-off / format-on / format-armed`에서 변경 (`{first} {second} {third} {category} {seconds}`)
- **효과음**: `skills.f-chain.arm-sound`(`BLOCK_NOTE_BLOCK_HAT`) · `toggle-sound`(`BLOCK_NOTE_BLOCK_PLING`) · `cancel-sound`(`BLOCK_NOTE_BLOCK_BASS`), `volume`·`arm-pitch`·`toggle-on-pitch`·`toggle-off-pitch`·`cancel-pitch`. 빈 문자열이면 소리 없음.
- **기존 0.2.0 B안 유지**: `skills.input-mode: "direct"`로 바꾸면 우클릭/좌클릭 발동·Shift+우클릭 전환·HUD(`skills.hud.format-*`)·`/royrpg swap`이 0.2.0과 완전히 동일하게 동작합니다. `direct` 모드에서 `/royrpg toggle`을 쓰면 f_chain 전용이라고 안내합니다.
- 새 클래스: `SkillInputMode`, `ChainSlot`(FIRST=F / SECOND=좌클릭 / THIRD=우클릭 예약), `SkillChainService`(플레이어별 스킬 모드·대기·더블탭 상태). `SkillService.tryCastSlot(Player, ChainSlot)` — 향후 3번 스킬은 `ChainSlot.THIRD`의 `skillSlot()` 연결만 채우면 됩니다.

### 0-2. 창 `견인` A안 — 목표 거리 2.6

- `enchants.pull.target-distance` 기본값 **1.8 → 2.6** (창 2.0~4.5 스윗스팟). `guard-margin: 0.25`(→ 2.85 이내면 밀어내지 않음), `y-lift: 0.30`, 1틱 지연·궤적 이펙트는 그대로.
- 이미 앞쪽 2.85블록 안에 있으면 밀려나지 않고, 2.95블록부터 다시 2.6 지점으로 끌어옵니다. 멀수록 조금 더 강하게(최대 `speed` 0.9) 끌어옵니다.

### 0-3. 기타

- `/royrpg status`에 `입력 모드: f_chain · 스킬 모드 ON/OFF` 줄 추가, `/royrpg info` 0.2.1 표기.
- `config-version: 3`. 0.2.0(`config-version: 2`) 설정은 첫 실행 시 **`config-v0.2.0.bak.yml`** 로 자동 백업 후 0.2.1 기본 config로 교체(DB 유지). 0.1.0은 `config-v0.1.0.bak.yml`.
- 검증: Paper 26.3 build 278에서 자동 검증 통과(마이그레이션 서버 181건·재부팅 181건, 신규 서버 180건, 실패 0·예외 0) — F-chain 상태 머신 전체·HUD·사운드·타임아웃, direct 모드 0.2.0 회귀(발동·전환·F/Q 미간섭·HUD·swap·스킬 8종·인챈트 북·모루·상점), 견인 2.6 벡터, 0.2.0→0.2.1 config 백업.

---

## 0.2.0 변경 요약 (1차 실전 테스트 피드백 반영)

### 0-1. 입력 B안 — 스킬 선택 + 우클릭/좌클릭 발동

| 무기군 | 무기 | 선택 스킬 발동 (기본값) | 스킬 1↔2 전환 (기본값) |
|---|---|---|---|
| 근접 `melee` | 검 · 도끼 · 철퇴 | **우클릭** (`RIGHT_CLICK`) — 허공/비상호작용 블록 | **Shift + 우클릭** (`SHIFT_RIGHT_CLICK`) |
| 원거리·조준 `ranged` | 활 · 석궁 · 삼지창 | **좌클릭** (`LEFT_CLICK`) — 허공/블록 | **Shift + 우클릭** (`SHIFT_RIGHT_CLICK`) |

- **플레이어별·무기군별로 선택 슬롯(1/2)을 기억**합니다(`FIRST` 기본, 재접속 시 `FIRST`로 초기화). 선택한 스킬이 해금 전이면 발동하지 않고, 전환 시에는 안내 메시지·낮은 실패음만 내고 선택을 유지합니다.
- **F(손 바꾸기)·Q(아이템 버리기)는 기본값에서 전혀 가로채지 않습니다** — 서버의 EliteMobs가 `F`를 쓰므로 충돌 방지를 위해 프리셋에 `SHIFT_F`/`SHIFT_Q`를 **관리자가 직접 지정할 때만** 동작합니다.
- **상호작용 블록 보호**: 상자·문·작업대·화로·버튼·레버·침대·깃발·표지판·주크박스·사탕수수 등 상호작용 블록 우클릭은 스킬을 발동하지 않고 바닐라 동작에 맡깁니다(`skills.block-interaction-guard`, 기본 `true`).
- 원거리 무기의 우클릭(활 당기기·석궁 장전·삼지창 투척)은 **절대 취소하지 않습니다**. 좌클릭은 블록 파괴를 방해하지 않도록 이벤트를 취소하지 않습니다.
- **보조 명령어**: `/royrpg swap` (또는 `/royrpg skill swap`)으로도 손에 든 무기의 선택 슬롯을 1↔2 전환합니다.
- `config.yml`의 `skills.inputs.<melee|ranged>.<cast|switch>`에서 프리셋을 바꿀 수 있습니다: `RIGHT_CLICK`, `SHIFT_RIGHT_CLICK`, `LEFT_CLICK`, `SHIFT_LEFT_CLICK`, `SHIFT_F`, `SHIFT_Q`, `SNEAK_JUMP`, `SNEAK_RIGHT_CLICK`(0.1.0 별칭, `SHIFT_RIGHT_CLICK`과 동일), `COMMAND_ONLY`(명령어로만 전환). 알 수 없는 값은 기본값으로 안전하게 폴백하며, 같은 클릭에 `cast`와 `switch`가 겹치면 `cast`가 우선합니다.

### 0-2. 현재 선택 스킬 HUD (액션바)

- 무기를 들고 있을 때만 액션바(핫바 위)에 **현재 선택 스킬명 + 준비/쿨타임 남은 초 + 반대 슬롯 스킬 + 전환 키**를 표시합니다(`skills.hud.refresh-ticks`, 기본 10틱 = 0.5초).
  - 준비: `✦ 검기 준비됨 · 전환 발도 (Shift+우클릭)`
  - 쿨타임: `✦ 검기 3.2초 · 전환 발도 (Shift+우클릭)`
  - 미해금: `✦ 검 스킬 해금 Lv.5 (현재 Lv.1)`
- 무기가 아닌 아이템으로 바꾸면 액션바를 **1회만** 비웁니다. `skills.hud.actionbar-enabled: false`면 HUD를 쓰지 않습니다.
- 스킬 안내·직업 안내 등 다른 actionbar 메시지를 보낸 직후 `skills.hud.message-hold-ticks`(기본 30틱 = 1.5초) 동안 HUD가 덮어쓰지 않습니다.
- 전환 피드백: `Sound.UI_BUTTON_CLICK`(2번으로 갈 때 pitch 1.25, 1번으로 갈 때 0.95) + `Particle.ENCHANT` 미세 파티클 + 액션바 `스킬 전환 » 발도 (2/2)`. 미해금 전환 시 `Sound.BLOCK_NOTE_BLOCK_BASS`(0.6)와 해금 안내.
- BossBar는 추가하지 않았습니다.
- 스킬 해금 조건은 기존 그대로 Lv.5 / Lv.12이며, 테스트용 `/royrpg setlevel <플레이어> weapon <계열> <레벨>`, `/royrpg xp`도 그대로 동작합니다.

### 0-3. 승천·견인 버그 수정

- **승천(철퇴)**: `EntityDamageByEntityEvent` 안에서 바로 `setVelocity`를 부르면 바닐라 공격 넉백이 덮어쓰던 문제 → **1틱 지연(`runTaskLater(..., 1L)`)** 적용(`CombatImpulse`). `enchants.ascend.velocity` 기본값 `0.9 → 1.2`. 천장 체크(`ceiling-check-height`)·제외 대상 유지. 상승 시 나선형 `CLOUD` + `GUST` + `GUST_EMITTER_SMALL` + `ENTITY_BREEZE_WIND_BURST`/`PLAYER_ATTACK_KNOCKBACK`.
- **견인(창, 삼지창 제외)**: ① 1틱 지연 적용 ② 플레이어 앞쪽 **`target-distance`(0.2.0: 1.8블록 → 0.2.1: 2.6블록)** 지점으로 끌어당기는 벡터 ③ 대상이 `target-distance + guard-margin`(0.2.0: 2.05블록 → 0.2.1: 2.85블록) 이내면 **밀어내지 않음**(`PullVector.compute`가 `null`) ④ `y-lift`(기본 0.30, 공중 0.15)로 바닥 마찰 방지 ⑤ 벽이 있으면 목표 거리를 벽 앞으로 줄임 ⑥ 적→플레이어 직선 `SOUL_FIRE_FLAME`/`CRIT`/`SOUL` 궤적 + `ITEM_TRIDENT_RETURN`·`BLOCK_CHAIN_PLACE` 소리. 기존 `min-distance`/`max-distance` 키는 제거되었습니다.

### 0-4. 전체 스킬·인챈트 이펙트 강화 (순수 Paper API)

| 스킬/인챈트 | 0.2.0 이펙트 |
|---|---|
| 검기 | 부채꼴 호 궤적 `SWEEP_ATTACK` + `CRIT` + `ELECTRIC_SPARK`, 타격 `ENCHANTED_HIT`/`CRIT`, 강한 타격음 |
| 발도 | 돌진 경로 `END_ROD` + `CRIT` + `ELECTRIC_SPARK` 잔상 + 2틱 뒤 도착지 호 궤적 + `BREEZE_WIND_BURST` |
| 분쇄 일격 | 충격 `GUST` + `CLOUD` 링 + 바닥 재질 `BLOCK` 파편 + `CRIT`/`ENCHANTED_HIT` + `BLOCK_ANVIL_LAND` |
| 대지 강타 | 3중 동심원 `CLOUD` + `GUST` + `GUST_EMITTER_SMALL` + 바닥 재질 파편 + 폭발/모루 소리 |
| 꿰뚫는 일격 | 준비 시 `END_ROD`/`DUST` 링 + 전기 스파크, 발사 시 화살 궤적 `END_ROD` + `FLAME` + `SWEEP_ATTACK` |
| 후방 사격 | 화살 궤적 `FLAME`/`END_ROD` + `CRIT`, 회피 연기 `CLOUD` + `CAMPFIRE_COSY_SMOKE` |
| 속박 찌르기 | 준비 시 보라 `DUST` 링 + `WITCH`, 적중 시 `SNOWFLAKE` + 보라/붉은 `DUST` 링 + `WITCH` + 사슬/유리음 |
| 회오리 | 2회전 `CLOUD`/`WHITE_ASH` 소용돌이 + 8방향 `SWEEP_ATTACK` + `GUST` + `BREEZE_WHIRL` |
| 흡혈 | `HEART` + `TOTEM_OF_UNDYING` + 꿀병 소리 |
| 번개 일격 | `ELECTRIC_SPARK` + `FLASH` + 청백 `DUST` + `LIGHTNING_BOLT_IMPACT` |
| 표식 | `ENCHANT` + 금빛 `DUST` 링 + `END_ROD` + `ENCHANTMENT_TABLE_USE`/`ORB_PICKUP` |
| 냉기 화살 | 착탄 `SNOWFLAKE` + `ITEM_SNOWBALL` + `WHITE_ASH` + 청백 `DUST` 링 + `POWDER_SNOW_PLACE`/`HURT_FREEZE` |
| 승천 / 견인 | 위 0-3 참고 (나선형 `CLOUD`/`GUST`, `SOUL_FIRE_FLAME` 궤적) |

모든 파티클 호출은 `SkillEffects` 헬퍼를 거치며 예외를 삼켜 스킬 발동을 막지 않습니다.

### 0-5. 특수 인챈트 북 아이콘 `ENCHANTED_BOOK` + 기존 `BOOK` 호환

- 새로 만드는 특수 인챈트 북은 **`Material.ENCHANTED_BOOK`**(최대 스택 1) + 인챈트 글로우 + PDC(`royrpg:skill_book`)입니다. 수량 지급(상점·`/royrpg givebook ... [수량]`)은 스택하지 않고 **단품 목록**으로 지급합니다(`EnchantBookService.createBooks`).
- **기존 0.1.0의 일반 `BOOK` + PDC 특수 북도 그대로 인식**합니다(`parseBook`은 `BOOK`·`ENCHANTED_BOOK` 모두 허용하고 PDC로만 판별). 일반 `BOOK`·일반(바닐라) `ENCHANTED_BOOK`은 특수 북으로 취급하지 않습니다.
- 모루(`AnvilListener`)는 특수 북일 때만 결과를 덮어쓰고, 일반 인챈트 북 합성은 건드리지 않습니다.
  - 결과 = 첫 칸 장비 복사본 + 특수 인챈트 PDC/로어 추가(기존 특수 인챈트 PDC 보존, 바닐라 인챈트로 덮이지 않음).
  - 비용은 레벨 0, 소모 수량 `1`로 설정해 **정확히 1권만 소모**합니다(비정상적으로 쌓인 2권 스택이어도 1권만 차감).
  - 특수 북이 첫 칸에 오면(북+북, 북+장비) 결과를 비우고 `enchant-anvil-book-input` 안내를 띄웁니다 → 바닐라 인챈트 북 합성으로 새지 않음.
  - 중복·적용 대상 아님·발동형 상한·총개수 상한 차단은 기존과 동일합니다.

### 0-6. 기타

- Paper 26.3 deprecated API 3건 정리: `org.bukkit.entity.Flying` → `FlightTargets.isFlying()`(Ghast·Phantom), `AbstractArrow#setShotFromCrossbow` 제거(실제 무기 아이템 `setWeapon`으로 석궁/활 기록), `AbstractArrow#setKnockbackStrength(0)` 제거(기본값 0). `Material.isInteractable`/`BlockType.isInteractable` deprecated API도 쓰지 않고 BlockData 인터페이스·태그·재질 목록으로 판정합니다.
- `config-version: 2`. 0.1.0(`config-version: 1`) `config.yml`은 첫 실행 시 **`config-v0.1.0.bak.yml`로 자동 백업** 후 0.2.0 기본 config로 교체됩니다(DB 유지).

---

## 부록. 버전별 config 변경 키

### 0.7.0 → 0.7.1 config 변경 키

- **신규 키**: `weapon.frontier-only-xp` (기본 `true`) — `true`면 Frontier 월드에서만 무기 숙련도 XP 획득(Homestead·Haven·분리 월드 0)
- **값 변경 없음**: `config-version` **8 유지** — 기존 0.7.0 `config.yml`은 백업·교체 없이 그대로 사용하며, 키가 없으면 기본값 `true`가 적용됩니다

### 0.6.0 → 0.7.0 config 변경 키

- **값 변경**: `config-version` 7→8
- **신규 정예 몬스터**: `special.{enabled,wild-enabled,wild-spawn-chance,wild-spawn-reasons,wild-cap-radius,wild-cap-count,name-visible,name-format,max-total-hp-multiplier,aura-interval-ticks,aura-near-radius,aura-particle-count,max-daily-coins}` · `special.elite.{scale,hp-multiplier,atk-multiplier,xp-multiplier,coin-min,coin-max}` · `special.boss.{scale,hp-multiplier,atk-multiplier,xp-multiplier}` · `special.roles.{charger,sniper,bomber,summoner,armored}.*` · `special.elements.{fire,frost,poison,iron}.*` · `special.bonus-drops.*`
- **신규 현상수배**: `bounty.{enabled,min-distance,max-distance,spawn-attempts,compass-name,actionbar-interval-ticks,actionbar-format,actionbar-other-world-format,actionbar-missing-format,glow-radius,retrack-cooldown-seconds}` · `quests.daily.elite-bounty-chance` · `quests.daily.elite_hunt.{target-name,min-goal,max-goal,min-reward,max-reward}`
- **값 변경(추가 확정 UX)**: `skills.f-chain.default-enabled` true→**false** · `skills.f-chain.format-on` · `skills.f-chain.format-armed`(새 좌/우/F 보류 매핑) · 메시지 `skill-chain-on` · `skill-chain-off` · `skill-chain-armed-hint` 문구 · `skill-chain-empty-slot` 삭제 → **`skill-chain-deferred`** 추가
- **신규 메시지**: `special-coin-gained`, `special-coin-capped`, `bounty-disabled`, `bounty-frontier-required`, `bounty-received`, `bounty-already-active`, `bounty-retracked`, `bounty-retrack-cooldown`, `bounty-nearby-notify`, `bounty-complete`, `bounty-target-lost`, `bounty-not-active`, `bounty-spawn-failed`, `skill-chain-deferred`
- 마이그레이션: 0.6.0(`config-version: 7`) → `config-v0.6.0.bak.yml` 자동 백업 후 교체(DB 유지), 새 테이블 `royrpg_bounties` · `royrpg_special_coins` 생성(기존 행 무손실)

### 0.5.1 → 0.6.0 config 변경 키

- **값 변경**: `config-version` 6→7
- **신규 파티**: `party.{persist,max-size,friendly-fire,share-radius,require-hit,invite-expire-seconds,share-hunt-quest,share-gather-quest}` · `party.xp-multipliers."1"~"4"` · `sidebar.party-format` · `sidebar.party-other-world` · `sidebar.party-offline` · `sidebar.party-name-max-length`
- **신규 동적 난이도**: `scaling.{enabled,search-radius,spawn-reasons,max-hp-multiplier,max-atk-multiplier,weapon-hp-factor,gear-hp-factor,weapon-atk-factor,gear-atk-factor,xp-bonus-factor,max-xp-multiplier,show-name-min-scale,name-visible,name-format,level-per-scale}` · `scaling.gear-score.{max,special-enchant-score,vanilla-enchant-per-level,armor.*,weapon-tier.*}` · `scaling.mob-names.*`
- **신규 메시지**: `party-usage`, `party-created`, `party-already-in`, `party-not-in`, `party-invite-sent`, `party-invite-received`, `party-invite-already`, `party-invite-self`, `party-target-not-found`, `party-target-in-party`, `party-full`, `party-no-invite`, `party-invite-expired`, `party-invite-gone`, `party-joined`, `party-join-notify`, `party-denied`, `party-deny-notify`, `party-left`, `party-left-disbanded`, `party-leave-notify`, `party-promoted`, `party-disbanded`, `party-disband-notify`, `party-leader-only`, `party-cannot-kick-self`, `party-target-not-member`, `party-kicked`, `party-kicked-notify`, `party-info-header`, `party-info-entry`, `party-info-hint`, `party-chat-format`, `party-friendly-fire-blocked`
- 마이그레이션: 0.5.1/0.5.0(`config-version: 6`) → `config-v0.5.1.bak.yml` 자동 백업 후 교체(DB 유지), `royrpg_player_settings.sb_party` 자동 컬럼 추가

### 0.4.0 → 0.5.0 config 변경 키

- **값 변경**: `config-version` 5→6
- **신규 퀘스트**: `quests.enabled: true` · `quests.daily.reset-hour: 5` · `quests.daily.hunt.{target-name,mobs,min-goal,max-goal,min-reward,max-reward}` · `quests.daily.mining.{target-name,materials,min-goal,max-goal,min-reward,max-reward}` · `quests.daily.lumber.*` · `quests.daily.fishing.*` · `quests.daily.farming.*`
- **신규 메시지**: `world-disabled-blocked`, `quest-complete-notify`, `quest-complete-title`, `quest-complete-subtitle`, `quest-claimed`, `quest-claimed-actionbar`, `quest-already-claimed`, `quest-not-complete`, `quest-claim-at-board`, `quest-board-opened`
- 마이그레이션: 0.4.0(`config-version: 5`) → `config-v0.4.0.bak.yml` 자동 백업 후 교체(DB 유지)

### 0.3.0 → 0.4.0 config 변경 키

- **값 변경**: `config-version` 4→5
- **신규 농부**: `jobs.xp.crop: 6` · `jobs.farmer.drop-bonus-chance: 0.20` · `jobs.farmer.area-radius: 1` · `jobs.farmer.area-durability-mode: "per_crop"` · `jobs.farmer.rare-chance: 0.03` · `jobs.farmer.rare-coin-chance: 0.30`
- **신규 사이드바**: `sidebar.enabled: true` · `sidebar.refresh-ticks: 20` · `sidebar.title` · `sidebar.line-1/2/3` · `sidebar.job-none` · `sidebar.mode-on/off/direct`
- **신규 XP 보스바**: `xp-bossbar.enabled: true` · `xp-bossbar.duration-ticks: 60` · `xp-bossbar.color: "BLUE"` · `xp-bossbar.overlay: "SOLID"` · `xp-bossbar.format: "{icon} {name} Lv.{level} · {percent}% (+{xp} XP)"`
- **신규 레벨업**: `levelup.enabled: true` · `levelup.title` · `levelup.subtitle` · `levelup.unlock-format` · `levelup.fade-in-ticks/stay-ticks/fade-out-ticks: 5/40/10`
- **신규 메시지**: `job-feedback-crop-bonus`, `reset-usage`, `reset-success`, `reset-success-full`, `reset-failed` (`job-unknown` 문구에 농부 추가)
- 마이그레이션: 0.3.0(`config-version: 4`) → `config-v0.3.0.bak.yml` 자동 백업 후 교체(DB 유지)

### 0.2.1 → 0.3.0 config 변경 키

- **값 변경**: `config-version` 3→4, `skills.spear-whirl.knockback` 0.9→**1.3**, `skills.spear-whirl.damage-ratio` 신규 **0.4**
- **신규**: `enchants.allow-speed-with-double-jump: false` (신속↔2단 점프/착지 충격파 배타 옵션)
- **신규 2차 인챈트**: `enchants.frost.*`(allow-pvp, slow-seconds, pvp-slow-seconds, slow-amplifier, internal-cooldown-ms) · `enchants.slash-amp.*`(allow-pvp, range/damage/arc-multiplier) · `enchants.shatter.*`(allow-pvp, bonus-damage, shield-extend-ticks) · `enchants.flame-blast.*`(allow-pvp, radius, damage, center-arrow-only) · `enchants.vital-point.*`(allow-pvp, distance-threshold, damage-multiplier) · `enchants.double-jump.*`(velocity, cooldown-ms, forward-boost) · `enchants.landing-shockwave.*`(allow-pvp, radius, damage, knockback, min-fall-blocks, internal-cooldown-ms) · `enchants.barrier.*`(absorption, cooldown-seconds) · `enchants.hunger-saver.*`(multiplier) · `enchants.alert.*`(radius, poll-ticks, silence-seconds, particles, sound, volume, pitch)
- **신규 보조직업**: `jobs.feedback.enabled: true` · `jobs.lumberjack.chop-tree.enabled: true` · `jobs.lumberjack.auto-sapling.enabled: true` / `consume-item: true` · `jobs.lumberjack.fast-leaf-decay.enabled: true` / `interval-ticks: 2` / `blocks-per-tick: 3` / `leaf-search-radius: 3` · `jobs.miner.vein-mine.enabled: true`
- **신규 메시지**: `job-sapling-missing`, `job-feedback-log-bonus`, `job-feedback-apple-bonus`, `job-feedback-fortune`, `job-feedback-treasure`
- **`skill-book-shop.pool`**: 1차 10종 → **20종 전체**
- 마이그레이션: 0.2.1(`config-version: 3`) → `config-v0.2.1.bak.yml` 자동 백업 후 교체(DB 유지), 0.2.0 → `config-v0.2.0.bak.yml`, 0.1.0 → `config-v0.1.0.bak.yml`

### 0.2.0 → 0.2.1 config 변경 키

- **추가**: `skills.input-mode`, `skills.f-chain.{toggle-double-tap-ms,window-ms,default-enabled,arm-sound,toggle-sound,cancel-sound,volume,arm-pitch,toggle-on-pitch,toggle-off-pitch,cancel-pitch,format-off,format-on,format-armed}`
- **값 변경**: `config-version` 2→3, `enchants.pull.target-distance` 1.8→**2.6**
- **메시지 추가**: `skill-chain-on`, `skill-chain-off`, `skill-chain-shift-hint`, `skill-chain-empty-slot`, `skill-chain-armed-hint`, `skill-chain-direct-mode` / `unknown-command` 문구에 `toggle` 추가
- 0.2.0 `config.yml`은 첫 실행 시 `config-v0.2.0.bak.yml`로 자동 백업되고 새 기본 config로 교체됩니다(DB 유지).

### 0.1.0 → 0.2.0 config 변경 키

- **삭제**: `skills.inputs.skill1`, `skills.inputs.skill2`, `skills.actionbar-update-ticks`, `enchants.pull.min-distance`, `enchants.pull.max-distance`
- **추가**: `skills.inputs.melee.{cast,switch}`, `skills.inputs.ranged.{cast,switch}`, `skills.block-interaction-guard`, `skills.switch-debounce-ms`, `skills.hud.{actionbar-enabled,refresh-ticks,message-hold-ticks,switch-sound,switch-particle,format-ready,format-cooldown,format-locked}`, `enchants.pull.target-distance`, `enchants.pull.guard-margin`, `enchants.pull.y-lift`
- **값 변경**: `config-version` 1→2, `enchants.ascend.velocity` 0.9→1.2
- **메시지 추가**: `messages.skill-switched`, `messages.skill-no-weapon`, `messages.enchant-anvil-book-input` / `messages.unknown-command` 문구에 `swap` 추가
- 0.1.0 `config.yml`은 첫 실행 시 `config-v0.1.0.bak.yml`로 자동 백업되고 새 기본 config로 교체됩니다. 직접 바꾼 값이 있으면 백업에서 옮겨 주세요(DB 유지).
