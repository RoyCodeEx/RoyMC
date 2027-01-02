# RoyCore CHANGELOG

`roy-core` 모듈(RoyCore)의 버전별 변경 요약·업그레이드 참고·자동 검증 결과를 최신순으로 정리한 문서입니다. 현재 기능·명령어·config·public API 문서는 [`README.md`](README.md)를 참고하세요.

전체 모듈 통합 변경 이력은 루트 [`CHANGELOG.md`](../CHANGELOG.md)에 있습니다.

---

## 1.8.2 변경 요약 (1.8.1 → 1.8.2 — 자체 묘비 시스템(GravesX 교체) · 귀환 주문서 · `config-version 17`)

`config-version: 16 → 17` — 1.8.1 `config.yml`은 **`config-v1.8.1.bak.yml`**로 자동 백업 후 1.8.2 기본 파일로 교체됩니다(DB 데이터 유지 · 신규 테이블 `roycore_graves`·`roycore_grave_audit` 2개만 추가 · 기존 테이블 변경 없음).

- **신규 패키지 `com.roy.roycore.grave`**: `GraveRecord` · `GraveState` · `ClaimPhase` · `GraveConfig` · `GraveRepository` · `GraveService`(GraveApi 구현) · `GraveListener` · `SafeSpotFinder` · `DeathCheckpointTracker` · `GraveHologram` · `GraveTracker` · `GraveCompass` · `GraveListGui` · `GraveReturnScroll` · `GraveApi` · `GraveTarget`.
- **사망 저장(MONITOR)**: `getKeepInventory()` 즉시 제외 · 게임룰 keepInventory 기본 제외(`override-keep-inventory: false`, `override-worlds` 화이트리스트) · `getItemsToKeep()` 동일 객체 제외 · `shouldDropExperience()` 반영 · 직렬화 4MB 상한 · 예외 시 바닐라 유지 · 성공 후에만 `drops.clear()` · XP 전용 묘비(`EXPERIENCE_BOTTLE`).
- **정원 5기 · 초과 `MOVE_OLDEST_TO_PENDING` · `pending.max-rows: 128` 가드 · `expire-hours: 72` → `PENDING_VAULT`(가득 시 60분 연기) · `purge-claimed-days: 30`.**
- **회수 3단계 체크포인트**(LOCKED → PENDING_COMMITTED → CLAIMED/DONE) · 기동 복구(PENDING_COMMITTED→CLAIMED · LOCKED→QUARANTINE) · 5분 스윕 · 관리자 `recover <id> pending|discard confirm`·`purge <id> confirm`·`scan`·`expire-now <id>` · 가족 대리 회수(PENDING_OWNER) · 3초 무적 · HAND 가드 · 미리보기.
- **안전 좌표**: 위험 블록 16종 3위치 · `allow-water` · 나선 탐색 8→16(2,000 후보) · 타인 구역 밖 margin 2 · 체크포인트(20틱, 60링) → `fixed-fallback` → `WORLD_SPAWN` 폴백 · 네더 지붕 127.
- **홀로그램 3엔티티**(BlockDisplay/ItemDisplay + TextDisplay 3줄 + Interaction) · `setPersistent(false)` · PDC `roycore:grave_display`/`roycore:grave_part` · 청크 로드/언로드 · 60초 갱신.
- **추적**: 부활 자동 추적 · 1초 actionbar · `/roycore grave track` · 옵션 나침반(기본 OFF) · `tracker.visual-hologram` 토글(RoyVisual 0.2.2가 담당).
- **귀환 주문서**: `attendance.shop.items.grave_return_scroll`(slot 17 · cost 20 · RECOVERY_COMPASS · PDC `roycore:grave_return_scroll`) · 우클릭 목록 GUI(TELEPORT) · **이동 성공 시에만 1장 차감** · 실패 사유별 미차감.
- **명령/권한/메시지**: `/roycore grave [list|claim|track|info|status|admin|reload]` · `roycore.grave.use`(true)·`family`(false)·`claim.other`·`bypass`·`admin`(op) · `grave-*` 메시지 80여 키 · `attendance-pending-remaining`.
- **검증**: `T031Test` 190/190 PASS · `T031OldCfgTest` 24/24 PASS · RoyVisual 없이 `T031NoVisTest` 178/178 PASS.

## 1.8.1 변경 요약 (1.8.0 → 1.8.1 — 낚시 대어(cm) 기록 & 깜짝 낚임 · 업적 칭호 GUI · `config-version 16`)

`config-version: 15 → 16` — 1.8.0 `config.yml`은 **`config-v1.8.0.bak.yml`**로 자동 백업 후 1.8.1 기본 파일로 교체됩니다(DB 데이터 유지 · 신규 테이블 4개만 추가 · 기존 테이블 변경 없음). `roy-rpg/` · `roy-visual/` · `roy-mob/` · `resourcepack/` 무변경(RoyRPG 0.15.4 · RoyVisual 0.2.1 · RoyMob 0.3.1 · resourcepack-v2.8.0 그대로 · 신규 텍스처 0장).

| 항목 | 내용 |
|---|---|
| 신규 패키지 `com.roy.roycore.fish` | `FishSpecies`(COD 대구 25~120 · SALMON 연어 30~130 · TROPICAL_FISH 열대어 5~35 · PUFFERFISH 복어 10~45cm) · `FishRarity`(일반/대어/전설어) · `FishRecord` · `ServerFishRecord` · `FishCatchResult` · `FishService` · `FishListener` · `FishGui`(27칸) |
| 길이·등급 | `min + (max-min) * u^exponent`(기본 2.0 제곱 편향 · 0.1cm 반올림) — 대어 약 5% · 전설어 약 1% · 범위 안 비율 `big-percentile` 0.90↑ = 대어 · `legendary-percentile` 0.98↑ = 전설어 |
| 아이템 표시 | 낚인 물고기에 PDC `fish_length_cm`(DOUBLE) · `fish_species` · `fish_catcher`(UUID) + 로어 `📏 크기: xx.x cm` · `등급: …`(기존 로어 유지 · 바닐라 드랍 유지) |
| DB `roycore_fish_records` | `(uuid, player_name, species, best_cm, best_at, catch_count)` · PK `(uuid, species)` — 개인 최고 기록·누적 마릿수 |
| DB `roycore_fish_server_records` | `(species PK, best_cm, holder_uuid, holder_name, achieved_at)` — 어종별 서버 최고 기록 보유자 1명 |
| 신기록 방송 | 어종별 서버 최고 경신 시 전체 방송 · `fishing.announce-server-record` · 첫 기록(1호)은 `announce-first-record`(기본 true) |
| 깜짝 낚임 | `fishing.bonus-drops` — `chance: 0.04` · `open-water: true`(`FishHook.isInOpenWater()`, false로 끔) · `bonus-cooldown-seconds: 30` · 가중치 `weights`(golden_apple 30 · return_scroll 25 · ego_fragment 10 · name_tag 15 · experience_bottle 10 · golden_carrot 10) · 에고 파편은 RoyRPG 안전 리플렉션(미설치/실패 시 네임태그 폴백) · 인벤 가득 참 → 출석 대기 보관함 폴백 |
| GUI·명령 | `/roycore fish` 27칸(어종 10~13 · 도움말 16 · 닫기 22 · 어종 클릭 시 TOP 5 채팅) · `/roycore fish top [어종]` · `roycore.fish.use`(기본 true) |
| 신규 패키지 `com.roy.roycore.title` | `TitleDefinition` · `TitleService` · `TitleListener` · `TitleGui`(27칸) |
| DB `roycore_player_titles` / `roycore_active_title` | `(uuid, title_id, unlocked_at)` PK `(uuid, title_id)` / `(uuid PK, title_id)` — 해금 목록과 현재 장착 칭호 1개 |
| 칭호 12종 | `titles.definitions.*` 편집 가능 — newcomer 🌱 새싹 모험가(기본 지급) · homeowner 🏡 마을의 주인(구역 생성) · cozy_starter 🕯️ 아늑한 집주인(Lv.1) · cozy_master 👑 명가의 건축가(Lv.5) · angler_first 🎣 낚시 입문자(첫 물고기 기록) · angler_big 🐟 대어 사냥꾼(대어) · angler_legend 🏆 전설의 강태공(서버 신기록) · attend_7 📅 성실한 주민(누적 7일) · attend_30 💎 개근상(누적 30일) · first_ticket 🎫 열린 대문(방문권 발행·사용) · lucky_fish 🍀 행운의 입질(깜짝 낚임) · veteran ⚔️ 베테랑(OP 지급·예비) |
| 자동 해금 | 접속 시 기본 칭호 + 상태(구역·아늑함 등급·누적 출석) 재점검 · ZoneService.create · CozyService 스캔/관리자 set-tier · AttendanceService.claimToday · FishService.recordCatch · 깜짝 낚임 · ZoneService.issueTicket/redeemTicket → 중복 해금 방지 + 축하 메시지·효과음 |
| 표시 | 채팅 `[칭호] ` — `AsyncChatEvent` 기존 렌더러를 그대로 두고 래핑(미착용 시 무변경) · 탭 리스트 `playerListName`(`titles.show-in-tablist`, 기본 true) · `titles.enabled` |
| GUI·명령 | `/roycore title` 27칸(칭호 9~20 · 해금 클릭 장착/해제 · 미해금 BARRIER+조건 로어 · [칭호 해제] 22 · [닫기] 24) · OP `/roycore title grant|revoke <플레이어> <칭호ID>` · `roycore.title.use`(기본 true) · `/roycore help`에 `roycore-help-15/16` |
| 새 메시지 | `fish-*`(usage · disabled · db-error · lore-length · lore-rarity · rarity-normal/big/legendary · personal-best · server-record-broadcast · bonus-drop · top-header/empty/entry/usage) · `title-*`(usage · disabled · db-error · unlocked · equipped · unequipped · not-unlocked · already-unlocked · unknown · grant-success · revoke-success · revoke-not-owned · grant-usage) · `roycore-help-15/16` |
| 자동 검증 | `./gradlew clean build --offline` 성공(경고·에러 0) · Paper 26.3 build 278 4모듈 동시 **`T030Test` 150/150 PASS · 예외 0**(11그룹) · **`T030OldCfgTest` 22/22 PASS**(1.8.0 config SHA-256 `a193e969…` → `config-v1.8.0.bak.yml` 동일 백업 · config-version 16 · 새 테이블 4개 · 기존 데이터 보존) |

## 1.8.0 변경 요약 (1.7.6 → 1.8.0 — 아늑함(Cozy) 등급 Homestead Phase 1 · 침대 앵커 · 모닥불 회복 배율 · 외출 보너스 4종 · ZoneGui 명령 버튼 · `config-version 15`)

`config-version: 14 → 15` — 1.7.6 `config.yml`은 **`config-v1.7.6.bak.yml`**로 자동 백업 후 1.8.0 기본 파일로 교체됩니다(DB 데이터 유지 · 신규 테이블 `roycore_cozy_status`만 추가 · 기존 테이블 변경 없음). `roy-rpg/`는 0.15.4(같은 날 별도 변경) 외 무변경 · `roy-visual/` · `roy-mob/` · `resourcepack/` 무변경(RoyVisual 0.2.1 · RoyMob 0.3.1 · resourcepack-v2.8.0 그대로 · 신규 텍스처 0장).

| 항목 | 내용 |
|---|---|
| 신규 패키지 `com.roy.roycore.cozy` | `CozyService`(DB·스캔·앵커·보너스·효과) · `CozyApi` · `CozyGui`(27칸) · `CozyListener` · `CozyClassifier` · `CozyStatus` · `CozyDetail` · `CozyBoon` |
| DB `roycore_cozy_status` | 구역당 1행(`zone_id` PK · FK `roycore_zones(id) ON DELETE CASCADE`): `owner_uuid`, `world`, `anchor_x/y/z`(nullable), `score`, `tier`(0~5), `has_roof`, `last_scan_at`, `boon_type`, `boon_expires_at`, `boon_day_key`, `boon_uses_today`, `boon_ready`, `detail_json`, `updated_at` |
| 침대 앵커 | 구역당 1개(발 위치 기준 · 머리 블록은 발로 정규화). 본인 구역 침대 취침 성공 시 미지정이면 자동 등록 · `/roycore cozy anchor` · GUI 「현재 침대 앵커 등록」. 머리/발 어느 쪽이든 플레이어 파괴·폭발(`BlockBreakEvent`·`BlockExplodeEvent`·`EntityExplodeEvent`) 시 즉시 자동 해제(`anchor_x/y/z = NULL`, `tier = 0`, `score = 0`, 소유자 안내) |
| 스캔 | 앵커 중심 X/Z ±12 · Y −4..+8(25×13×25 = 8,125블록) · 구역 밖 클램프 · 언로드 청크 건너뛰고 강제 로드 없음(`partial` 표시) · 틱당 `blocks-per-tick: 2000` 분할 · 상시·주기 스캔 없음 — ① 침대 취침 성공 직후 ② 수동 `/roycore cozy scan`·GUI 재측정(60초 쿨다운) ③ 하루 첫 Homestead 입장 1회 |
| 지붕·채광(필수 10점) | 앵커 열 `anchorY+1..+8` 고체 존재 + 반경 4(9×9=81열, 구역 밖 제외)의 60% 이상 덮임 + 앵커 블록광 ≥ 7 · **미달 시 Lv.0 고정** |
| 점수표(100점) | 지붕 10 + 조명 4×5=20 + 가구·수납·작업 3×10=30 + 장식·식물 2×10=20 + 구조 다양성 2×10=20 · 한 블록은 `조명 > 가구·수납·작업 > 장식·식물` 1범주만 |
| 계열 정규화 | 16색 접두사 제거 · `WALL_TORCH→TORCH` · `SOUL_WALL_TORCH→SOUL_TORCH` · `CHIPPED/DAMAGED_ANVIL→ANVIL` · `POTTED_*→POTTED` · `*_SIGN/*_HANGING_SIGN→SIGN` · `*_LEAVES→LEAVES` · `*_WALL_BANNER→BANNER` · 구조는 나무 수종·석재 계열 묶음(흙·풀·돌·모래·자갈 제외) · 같은 계열은 개수 무관 1종 |
| 장식 엔티티 | 스캔 시점마다 앵커 범위 안 살아 있는 내용물 있는 `ItemFrame`/`GlowItemFrame` · 장비 있는 `ArmorStand` 를 장식 1종으로 집계(부서지면 다음 스캔에서 점수 하락) |
| 등급 | Lv.0 터전 · Lv.1 오두막 20 · Lv.2 아늑한 집 38 · Lv.3 포근한 집 54 · Lv.4 정든 거처 70 · Lv.5 명가의 저택 85 |
| 모닥불 회복 배율 | Lv.1~5 = 1.10/1.15/1.20/1.30/1.40(소유자·멤버 공유) — `CozyApi.getCampfireMultiplier(UUID)` · `cozy.tiers.<n>.rest-heal-multiplier` |
| 외출 보너스 4종 | `ATTACK` 공격력 +5%(`ATTACK_DAMAGE` ADD_SCALAR) · `DEFENSE` 최대 체력 +2.0 HP & 받는 피해 −5% · `MOBILITY` 이동속도 +5% & 허기 감소 −20%(`EntityExhaustionEvent`) · `XP` **Lv.5 전용** 경험치 +10%(`PlayerExpChangeEvent` 소수점 누적) — Lv.2+ 본인 구역 침대 취침 충전(`boon_ready`) + `boon_uses_today < 2` 둘 다 만족 시 발동 · 05:00 KST 하루 2회 · 20분(1200초)/Lv.5 30분(1800초) · 만료·사망·탑 입장(`clearActiveBoon`) 해제·속성 제거 · 재접속 시 남은 시간만큼 유지 |
| GUI · 명령 · 권한 | `/roycore cozy` 27칸 GUI(정보 4 · 앵커 11 · 재측정 13 · 닫기 15 · 보너스 20~23) · `/roycore cozy [anchor|scan|info <player>|set-tier <player> <0-5>]` · `roycore.cozy.use`(기본 true) · `roycore.admin` children 포함 |
| ZoneGui 버튼(1.8.0) | CREATE `preview`(16번 · 선택 영역 경계 파티클) · MAIN `show`(19번 · 현재 구역 경계 보기) · MAIN `info`(21번 · 상세 수치 채팅 출력) · MAIN `guestbook`(23번 · 방명록 조회 + 서명 안내) — 기존 슬롯 유지 · `preview`/`show`는 인벤토리를 닫은 뒤 실행 · 새 메시지 `zone-guestbook-sign-hint` |
| CozyApi | `getHouseTier(UUID)` · `getCampfireMultiplier(UUID)` · `clearActiveBoon(UUID)` — `RoyCorePlugin.getCozyApi()` / `getCozyService()` / `getCozyGui()`. 의존 방향 RoyRPG → RoyCore 조회만 |
| 새 메시지 | `cozy-usage` · `cozy-disabled` · `cozy-db-error` · `cozy-anchor-no-zone` · `cozy-anchor-not-bed` · `cozy-anchor-registered` · `cozy-anchor-cleared` · `cozy-scan-no-anchor` · `cozy-scan-started` · `cozy-scan-cooldown` · `cozy-scan-done` · `cozy-scan-partial` · `cozy-boon-ready` · `cozy-boon-activated` · `cozy-boon-locked` · `cozy-boon-tier-locked` · `cozy-boon-not-charged` · `cozy-boon-limit` · `cozy-boon-expired` · `cozy-boon-cleared` · `cozy-info` · `cozy-set-tier-success` · `cozy-set-tier-usage` · `roycore-help-14` · `zone-guestbook-sign-hint` |
| 자동 검증 | `./gradlew clean build --offline` 성공 · Paper 26.3 build 278 4모듈 동시 **`T029Test` 155/155 PASS · 예외 0**(24그룹 — 분류기·앵커·Lv.5 점수 92·DB 재로드·동일 블록 1종/16색 1종/지형 0점·지붕 미달 4케이스 Lv.0 고정·언로드 청크 건너뜀(강제 로드 0)·액자 파손 92→90·CozyApi·보너스 4종 효과/해제/재접속/하루 2회/05:00 경계/XP Lv.5 전용·모닥불 배율 6단계+실시간 80틱·명령어·Cozy GUI·ZoneGui 신규 버튼 8건·침대 머리/발 파괴·폭발 자동 해제·취침 자동 앵커/충전) · **`T029OldCfgTest` 23/23 PASS**(1.7.6 config SHA-256 `1ccdcad0…` → `config-v1.7.6.bak.yml` · 0.15.3 config SHA-256 `567fe30a…` → `config-v0.15.3.bak.yml` · 새 기본값·`roycore_cozy_status` 생성) |

## 1.7.6 변경 요약 (1.7.5 → 1.7.6 — 출석 상점 `9×5(45칸)` 개편 · 일일 무료 귀환주문서 29번 이동 · `오늘의 식량 (일일 무료)` 무료 음식 7종 랜덤 × 10개 · `config-version 14`)

`config-version: 13 → 14` — 1.7.5 `config.yml`은 **`config-v1.7.5.bak.yml`**로 자동 백업 후 1.7.6 기본 파일로 교체됩니다(DB 유지 · `roycore_daily_free_claims` 스키마 변경 없음 · 기존 `free_return_scroll` 수령 기록 그대로 유효). 새 테이블 없음. `roy-rpg/` · `roy-visual/` · `roy-mob/` · `resourcepack/` 무변경(RoyRPG 0.15.0 · RoyVisual 0.2.1 · RoyMob 0.3.1 그대로).

| 항목 | 내용 |
|---|---|
| 출석 상점 9×5 (45칸) | `attendance.shop.rows: 3 → 5`. `AttendanceShop.open`이 45칸(0~44)을 만들고 빈 칸은 기존 `filler-material`(GRAY_STAINED_GLASS_PANE)로 채웁니다. 코드 기본값도 5로 변경(키가 없을 때). |
| 2줄(10~16) 유료 7종 유지 | `10` 마을 포탈 · `11` 귀환 주문서 · `12` 무한의 탑 입장권 · `13` 도전장의 뿔피리 · `14` 무한의 탑 부활 티켓 · `15` 황금 사과 · `16` 특수 인챈트 북 — 슬롯·가격·아이콘·로어 변동 없음. |
| 17번 비움 | 1.7.5의 무료 귀환주문서가 17번에서 빠져 빈 칸(테두리)으로 복원. |
| 4줄 29번 귀환주문서 (일일 무료) | 기존 `free_scroll` 기능 그대로 이동 (`slot: 29` · 2줄 11번 귀환주문서 바로 아래 · `cost: 0` · `action: free_return_scroll` · 하루 2회 · 05:00 KST · OP 동일 한도 · `shop.free-return-scroll.daily-limit: 2`). `AttendanceShop.FREE_RETURN_SCROLL_SLOT = 29`. |
| 4줄 33번 오늘의 식량 (일일 무료) | `attendance.shop.items.free_random_food` (`slot: 33` · 2줄 15번 황금사과 바로 아래 · `cost: 0` · `action: free_random_food` · `material: COOKED_BEEF`). `shop.free-random-food.enabled: true` · `daily-limit: 1`(0~10) · `amount: 10`(1~64) · `pool` 7종(`COOKED_BEEF` `COOKED_PORKCHOP` `COOKED_RABBIT` `COOKED_CHICKEN` `COOKED_SALMON` `COOKED_COD` `COOKED_MUTTON`) 중 무작위 1종 × 10개 지급, 하루 1회, 05:00 KST 초기화, OP 동일 한도. |
| 무료 음식 차감·지급 | 기존 `DailyFreeClaimService` 재사용(`item_key = "free_random_food"` · `roycore_daily_free_claims` 원자적 upsert `count < limit`) → `AttendanceService.grantItemSafely`(인벤 가득 참 → `roycore_pending_rewards` 대기 보관함 `/attendance claim` 폴백) → 실패 시 `rollback`으로 차감 1회 되돌리기. |
| 로어·채팅 | 로어 `{free-status}` = `오늘 남은 횟수: 1/1` → `오늘 무료 수령 완료 (0/1)` (스크롤과 같은 형식) · `{foods}` = 음식 7종 한글 이름 목록 · `{amount}` = 지급 개수 · `{food-count}` = 풀 개수. 지급 시 `attendance-shop-free-food-bought` = `🍗 {item} {amount}개 무료 수령 완료! (오늘 남은 횟수 {remaining}/{limit})` (실제로 받은 음식 이름·개수). 소진 후 클릭은 기존 `attendance-shop-free-limit`. |
| 5줄 36번 뒤로가기 | `resolveBackSlot`이 마지막 줄(36~44) 첫 빈 칸을 고르므로 `/roy` 허브 등 `onBack`이 있을 때만 36번에 `← 돌아가기`(ARROW)가 놓입니다. `onBack` 없는 `/attendance shop` 직접 열기에는 버튼 없음(45칸 전체 테두리). |
| 숨김 게이트 | `shop.free-random-food.enabled: false` · `daily-limit: 0`이면 `free_random_food` 품목이 상점 목록에서 빠지고 그 칸은 테두리로 채워집니다. `shop.free-return-scroll.enabled: false` · `daily-limit: 0`도 동일. |
| 새 코드 | `AttendanceShop.FREE_RANDOM_FOOD_ACTION`/`FREE_RANDOM_FOOD_SLOT`(33) · `DEFAULT_FREE_RANDOM_FOOD_POOL` · `freeRandomFoodEnabled()`/`freeRandomFoodDailyLimit()`/`freeRandomFoodAmount()`/`freeRandomFoodPool()`/`freeRandomFoodRemaining(player)`/`foodName(material)` · `DailyFreeClaimService.ITEM_FREE_RANDOM_FOOD` · 기동 로그 `무료 음식=ON(하루 1회 · 7종 랜덤 × 10개)`. |
| 새 메시지 | `attendance-shop-free-food-bought` (ConfigManager `DEFAULT_MESSAGES` + config.yml). |
| 자동 검증 | Paper 26.3 build 278 · 4모듈 동시(RoyCore 1.7.6 · RoyRPG 0.15.0 · RoyVisual 0.2.1 · RoyMob 0.3.1) **`T025Test` 139/139 PASS** — 45칸 · 2줄 10~16 유지·17번 빈 칸 · 29번/33번 아이콘·로어 · 36번 뒤로가기 콜백 · 29번 2회→3회차 차단 · 33번 랜덤 1종×10개→2회차 차단(30명 분포로 랜덤성 확인) · 인벤 가득 참 → 대기 보관함 1건 → `/attendance claim` 수령 · OP 동일 한도 · 05:00 KST 경계(04:59/05:00 dayKey · 날짜 키 이동으로 리셋) · enabled/daily-limit 게이트 · 유료 황금사과 회귀. 1.7.5 → 1.7.6 config 승계 **`T025OldCfgTest` 13/13 PASS**(`config-v1.7.5.bak.yml` 원본 SHA-256 일치 · DB 수령 기록 보존). 이전 `T024Test` 104건 중 버전 문자열 1건만 예외로 **103/103 PASS**. 빌드 `./gradlew clean build --offline` 경고·에러 0. |

> **업그레이드 참고 (1.7.5 → 1.7.6)**
> - jar만 교체하면 `plugins/RoyCore/config.yml`(config-version 13)은 **`config-v1.7.5.bak.yml`**로 자동 백업되고 1.7.6 기본 config(config-version 14 · `attendance.shop.rows: 5` · `free_scroll` slot 29 · `free_random_food` slot 33 · `shop.free-random-food.*` · 새 메시지)가 생성됩니다. 직접 바꾼 값이 있으면 백업에서 옮겨 주세요. DB(출석·무료 수령 기록·구역·금고·포탈 등)는 그대로입니다.
> - 상점을 45칸보다 작게 쓰고 싶다면 `attendance.shop.rows`(1~6)를 낮추면 되지만, 33번(오늘의 식량)이 들어가려면 최소 4줄, 뒤로가기(36번)까지 보이려면 5줄이 필요합니다.
> - 무료 음식 설정은 `shop.free-random-food.enabled` · `daily-limit`(0~10) · `amount`(1~64) · `pool`만 바꾸고 `/roycore reload` 또는 재시작하면 됩니다.

---


## 1.7.5 변경 요약 (1.7.4 → 1.7.5 — 마을 출석 상점 `귀환주문서 (일일 무료)` · 하루 기본 2회 0코인 · `config-version 13`)

`config-version: 12 → 13` — 1.7.4 `config.yml`은 **`config-v1.7.4.bak.yml`**로 자동 백업 후 1.7.5 기본 파일로 교체됩니다(DB 유지). DB: **`roycore_daily_free_claims (player_uuid, item_key, day_key, count, updated_at)`** 테이블 추가(`CREATE TABLE IF NOT EXISTS` · 기존 데이터 유지). 이 모듈 변경 외에 같은 배포에 **RoyMob 0.2.1**(보스 위치 표시) · **RoyRPG 0.14.2**(일일 퀘스트 리롤 2회)가 포함되며 리소스팩(`v2.4.2`)·RoyVisual(0.2.1) 변경은 없습니다.

| 항목 | 내용 |
|---|---|
| 마을 출석 상점 `귀환주문서 (일일 무료)` | `attendance.shop.items.free_scroll` — **슬롯 17**(기존 10~16 칸·뒤로가기 18번과 겹치지 않는 빈 칸) · **`cost: 0`** · **`action: free_return_scroll`** · `amount: 1` · `material: FILLED_MAP`(기존 그려진 귀환 주문서 지도 아이콘). 기존 7종 슬롯(10 town_portal · 11 scroll · 12 tower_ticket · 13 wave_horn · 14 tower_revive_ticket · 15 golden_apple · 16 skill_book_example)은 그대로이며 상점 상품은 8종이 됩니다. |
| 하루 무료 횟수 (기본 2회) | **`shop.free-return-scroll.enabled: true`** · **`shop.free-return-scroll.daily-limit: 2`**(0~10). `enabled: false` 또는 `daily-limit: 0`이면 상점에서 `free_scroll` 품목이 숨겨집니다. 하루 2회 모두 0코인 무료(코인 차감 없음)이며 **OP도 같은 일일 한도**를 따릅니다. |
| 05:00 KST 일일 초기화 | 날짜 키 `day_key = (KST 현재 시각 − 5시간)의 날짜(YYYY-MM-DD)` — RoyRPG 일일 퀘스트 경계와 같은 05:00 KST 규칙. 04:59 KST는 전날 키, 05:00 KST부터 당일 키라 05:00에 자동으로 0/2로 채워집니다. |
| 영구 기록 (DB) | `roycore_daily_free_claims (player_uuid, item_key, day_key, count, updated_at)` · PK `(player_uuid, item_key, day_key)` · `item_key = free_return_scroll`. SQLite upsert(`count < limit`일 때만 `count + 1`)로 **원자적 차감** — 재접속·재시작 후에도 유지, 동시 클릭에도 한도 초과 없음. |
| 로어·안내 | 상점 GUI 로어 `{free-status}` = **`오늘 남은 횟수: 2/2` → `1/2` → `오늘 무료 수령 완료 (0/2)`** · `가격: 무료 (0 코인 · 하루 {limit}회)`. 구매 시 `attendance-shop-free-bought`(`{item} 무료 수령 완료! (오늘 남은 횟수 {remaining}/{limit})`), 소진 후 클릭은 `attendance-shop-free-limit`(`오늘의 무료 수령 횟수({limit}회)를 모두 사용했습니다. 내일 05:00 KST에 다시 채워집니다.`)로 차단. |
| 인벤토리 가득 참 안전 처리 | 지급은 기존 **`AttendanceService.grantItemsSafely`** 재사용 — 가득 차면 `roycore_pending_rewards` 대기 보관함으로 넘어가 `/attendance claim`으로 수령(분실 없음). 차감은 시도 1회만 일어나 중복 증가 0, 대기 보관함 저장 자체가 실패하면 `rollback`으로 차감 1회를 되돌립니다. |
| 새 코드 | `com.roy.roycore.attendance.DailyFreeClaimService`(`dayKey(epochMillis[, resetHour])` · `used` · `remaining` · `tryClaim` · `rollback`) · `AttendanceShop.FREE_RETURN_SCROLL_ACTION`/`FREE_RETURN_SCROLL_SLOT` · `freeReturnScrollEnabled()`/`freeReturnScrollDailyLimit()`/`freeReturnScrollRemaining(player)` · `RoyCorePlugin.getDailyFreeClaimService()` · 기동 로그 `무료 귀환주문서=ON(하루 2회)` · DB `roycore_daily_free_claims`. |
| 새 메시지 | `attendance-shop-free-bought` · `attendance-shop-free-limit` (ConfigManager `DEFAULT_MESSAGES` + config.yml). |
| 자동 검증 | Paper 26.3 build 278 · 4모듈 동시(RoyCore 1.7.5 · RoyRPG 0.14.2 · RoyVisual 0.2.1 · RoyMob 0.2.1) **`T021Test` 135/135 PASS** — 상점 8종·슬롯 10~16 유지·`free_scroll` 17번/0코인/FILLED_MAP/지도 아이콘 · 로어 2/2 → 1/2 → 0/2 · 1회(스크롤 1·잔액 0·DB 1) → 2회(DB 2) → 3회차 차단(스크롤·DB 변화 0 + 안내 메시지) · `dayKey` 05:00 KST 경계(04:59→전날·05:00→당일) · **인벤 가득 참**(대기 보관함 1건·카운트 1회만 증가·자리 확보 후 수령 시 카운트 유지) · OP도 일일 한도 적용 · `daily-limit 3` 변경 반영(3/3→2/3→1/3→0/3→4회차 차단) · `enabled:false`/`daily-limit:0` 시 상점에서 숨김(7종·17번 filler) · 예외 0건. **`T021Restart`(같은 서버 재시작) 13/13 PASS** — DB `count 2` 유지·재기동 후 로어 0/2·3회차 계속 차단·오늘 행을 어제 키로 옮긴 '다음 날' 시뮬레이션에서 2/2로 초기화·`daily-limit` 3 반영·재기동 시 config 재승계 없음. **`T021OldCfg`(1.7.4 config-version 12 승계) 19/19 PASS** — `config-v1.7.4.bak.yml` 원본과 바이트 동일 백업 + config-version 13 · 새 키·메시지·테이블·런타임 값 확인(RoyRPG 0.14.1 → 0.14.2 · RoyMob 0.2.0 → 0.2.1 승계도 같은 실행에서 확인). **`T019Test` 회귀 80/85** — 실패 5건은 버전·config-version 고정 단정뿐(기능 회귀 0). |

> **업그레이드 참고 (1.7.4 → 1.7.5)**
> - jar만 교체하면 `plugins/RoyCore/config.yml`(config-version 12)은 **`config-v1.7.4.bak.yml`**로 자동 백업되고 1.7.5 기본 config(config-version 13 · `shop.free-return-scroll.*` · `attendance.shop.items.free_scroll` · 새 메시지 2개)가 생성됩니다. 직접 바꾼 값이 있으면 백업에서 옮겨 주세요. DB(출석·구역·금고·포탈 등)는 그대로이며 기동 시 `roycore_daily_free_claims` 테이블만 추가됩니다.
> - 무료 횟수를 바꾸려면 `shop.free-return-scroll.daily-limit`(0~10)만 수정하고 `/roycore reload` 또는 재시작하면 됩니다. 기능 자체를 숨기려면 `enabled: false`.
---


## 1.7.4 변경 요약 (1.7.3 → 1.7.4 — 개인 구역 방문 알림 + 간단 방명록)

`config-version: 12` 유지 — 기존 1.7.0~1.7.3 `config.yml`은 백업·교체 없이 그대로 사용합니다(새 설정 `zones.guestbook.*`·새 메시지 키 `zone-visit-*`·`zone-sign-*`·`zone-guestbook-*`·`zone-help-11` 은 코드 기본값으로 동작). **DB 스키마 2테이블 추가**(`roycore_zone_guestbook` · `roycore_zone_visit_log` — `CREATE TABLE IF NOT EXISTS`라 기존 DB에 자동 생성, 기존 데이터 유지). **RoyRPG 0.13.0 · RoyVisual 0.2.1 · 리소스팩 v2.2.1 관련 코드 변경 없음(roy-rpg는 별도 항목).**

| 항목 | 내용 |
|---|---|
| 방문권 입장 알림 (온라인) | 방문권으로 구역에 들어온 외부인을 `ZoneService.handleVisitEntry`가 감지(`PlayerMoveEvent` 블록 X·Z 변경 시 · `PlayerTeleportEvent` · `VehicleMoveEvent` · 접속 시 구역 안) → 소유자·OP·멤버가 아니고 활성 방문권 보유자일 때만, 이전 위치가 같은 구역 밖 → 안 전환일 때만. 주인이 온라인이면 채팅 `🏠 {닉네임}님이 방문권으로 내 구역에 입장했습니다.` — 같은 방문권 기간(`expires_at`)에는 1회만(`visitNoticeSent`). |
| 방문 기록 (오프라인) | 주인이 오프라인이면 `roycore_zone_visit_log(zone_id, visitor_uuid, visitor_name, visited_at, notified)`에 기록 → 다음 접속(`PlayerJoinEvent` → `handleJoin`) 시 아직 안내하지 않은 기록 수를 1회 요약 `🏠 부재 중 방문 기록 N건이 있습니다. /roycore zone guestbook`로 알리고 `notified=1` 처리(두 번째 접속은 알림 없음). 구역 삭제 시 함께 삭제. |
| 간단 방명록 테이블 | `roycore_zone_guestbook (id, zone_id, writer_uuid, writer_name, message, created_at)` + 인덱스 `(zone_id, created_at, id)` · FK `roycore_zones(id) ON DELETE CASCADE`(구역 삭제 트랜잭션에서도 명시 삭제). |
| `/roycore zone sign <한 줄 메시지>` | 방문 중인 **타인 구역**(소유자·OP·멤버·활성 방문권 보유자 = `canEnter`)에서만 작성. **1~50자**(`codePointCount`, 앞뒤 공백 제거 · 줄바꿈/탭/제어문자는 공백 · `§` 제거) · **금칙어**(config `zones.guestbook.banned-words` 기본 20개, 대소문자·공백·특수문자 무시 비교) · **30초 쿨타임**(`zones.guestbook.cooldown-seconds`) · **구역당 최근 50건 유지**(`max-per-zone`, 오래된 글부터 정리) · MiniMessage 태그는 이스케이프(`Text.escapeTags`)해 글자 그대로 표시. 성공 시 주인 온라인이면 `📖 {닉네임}님이 방명록에 글을 남겼습니다: {메시지}` 알림. |
| `/roycore zone guestbook [페이지]` | 본인 구역(현재 월드) 방명록을 최신순 10건씩 조회 — `총 N건 · p/q페이지` 헤더, `번호. 작성자 날짜(KST MM-dd HH:mm) 메시지` 줄, 2페이지 이상이면 페이지 안내. 비어 있으면 안내 문구. 페이지 범위 밖은 마지막 페이지로 보정, 잘못된 숫자는 1페이지. |
| 명령어·탭·도움말 | `zone-usage` · `zone-help-11` 추가 · 탭 완성 `guestbook` · `sign` · `guestbook` 페이지 `1/2/3` · `sign` 한국어 별칭 `서명` · `guestbook` 별칭 `방명록`. |
| 메시지 기본값 | `zone-visit-entry-notify` · `zone-visit-offline-summary` · `zone-sign-usage` · `zone-sign-not-in-zone` · `zone-sign-own` · `zone-sign-no-permission` · `zone-sign-length` · `zone-sign-banned` · `zone-sign-cooldown` · `zone-sign-success` · `zone-guestbook-notify-owner` · `zone-guestbook-empty` · `zone-guestbook-header` · `zone-guestbook-entry` · `zone-guestbook-page-hint` · `zone-help-11` (ConfigManager `DEFAULT_MESSAGES` + config.yml). 실패 코드 `ZoneService.Code.SIGN_*` 6종 추가. |
| 기존 1.7.3 보존 | 구역 생성·확장·이전·보호(블록/간접)·방문권 발행/사용/만료·방문자 GUI·강제 퇴장·경계 미리보기(`/roycore zone show`)·OP GUI 100% 유지(T170 회귀 234/234 PASS · T016 153/153 PASS). |
| 자동 검증 | Paper 26.3 build 278 · 신규 서버 `T017Test` **205/205 PASS**(방문 알림 온라인/중복 방지/오프라인 기록/접속 요약/방명록 길이·금칙어·쿨타임·정리·페이징·이스케이프·설정 반영·DB 컬럼) · 1.7.3/0.12.2 구버전 config 승계 **207/207 PASS**(`zones.guestbook.*` 코드 기본값 · RoyCore config-version 12 유지) · 예외 0건 · 컴파일 경고 0건. |

## 1.7.3 변경 요약 (1.7.2 → 1.7.3 — 개인 구역 경계 파티클 미리보기)

`config-version: 12` 유지 — 기존 1.7.0~1.7.2 `config.yml`은 백업·교체 없이 그대로 사용합니다(새 설정 `zones.boundary.*`·새 메시지 키 `zone-boundary-shown`·`zone-boundary-cooldown` 은 코드 기본값으로 동작). DB 스키마 변경 없음. **roy-rpg/roy-visual·리소스팩 변경 중 이 기능과 관련된 것 없음(RoyVisual 0.2.1 · 리소스팩 v2.2.1은 별도 항목).**

| 항목 | 내용 |
|---|---|
| 자동 미리보기 | 구역 **생성(`create`)·확장(`expand`)·이전(`move`)** 직후 X·Z 4면 경계 벽을 **약 5초(100틱 · 10틱 간격 10프레임)** 동안 반짝이는 파티클로 자동 표시합니다. 플레이어 Y 기준 **±4칸 벽**(`zones.boundary.half-height`) + 4개 **모서리 기둥은 Y+8칸까지 솟아** Y 무제한 보호를 직관적으로 보여 줍니다(`zones.boundary.pillar-top`). |
| 수동 미리보기 | **`/roycore zone show`** (`roycore.zone.use` · 탭 완성 포함) — 이 월드의 **본인 구역**, 없으면 현재 서 있는 **방문 중인 구역**(`zoneAt`)의 경계를 5초간 표시. 구역이 없으면 `zone-not-found`. |
| 반짝임·파티클 | 짝수 프레임 `END_ROD`, 홀수 프레임은 `END_ROD` + `GLOW`(반짝임) · 모서리 기둥 꼭대기 3칸은 `GLOW` 강조. 테두리 간격 `zones.boundary.step`(기본 2블록). |
| 성능 안전장치 | ① 파티클은 `player.spawnParticle`로 **해당 플레이어 본인에게만** 전송(월드 전체 브로드캐스트 없음) ② 수동 show 쿨타임 `zones.boundary.cooldown-ms`(기본 **2000ms** — 남은 초를 `{seconds}`로 안내) ③ 같은 플레이어의 기존 선택 미리보기·경계 미리보기 태스크를 **취소 후 시작**(중복 실행·파티클 2배 없음) ④ 표시 종료·로그아웃·플러그인 종료 시 태스크 자동 정리. |
| 명령어·메시지 | `/roycore zone show` 추가 · `zone-usage`·`zone-help-10`·`plugin.yml` usage 갱신 · 새 메시지 `zone-boundary-shown`(구역 좌표·크기·Y 무제한) · `zone-boundary-cooldown`(`{seconds}초 남음`) · 새 결과 코드 `ZoneService.Code.PREVIEW_COOLDOWN`. |
| 공개 API | `ZoneService.showBoundary(Player)` · `showBoundary(Player, Zone)` · `startBoundaryPreview(Player, World, minX, minZ, maxX, maxZ)` · `drawBoundary(Player, World, minX, minZ, maxX, maxZ, baseY, frame)` · 상수 `BOUNDARY_DURATION_TICKS=100` · `BOUNDARY_PERIOD_TICKS=10` · `BOUNDARY_COOLDOWN_MS=2000`. |
| 자동 검증 | Paper 26.3 build 278(RoyCore 1.7.3 + RoyRPG 0.12.2 + RoyVisual 0.2.1 + T016Test) **153/153 PASS**, 예외 0건 — 생성 자동 미리보기(벽 Y±4 · 기둥 Y+8 · 테두리만 · 타인 0개) · 쿨타임 `PREVIEW_COOLDOWN` · 방문 중 구역 수동 show · 5초 후 자동 종료(태스크 제거·카운트 정지) · 쿨타임 후 재표시 · 중복 시작 시 태스크 1개·프레임 수 정확히 3프레임(2배 아님) · expand/move 자동 미리보기(새 경계 기준) · 탭 완성 `show` · 구역 없음 `NOT_FOUND`. 컴파일 경고·에러 0건. |

> **업그레이드 참고 (1.7.2 → 1.7.3)**
> - jar만 교체하면 됩니다. `config.yml`·DB·기존 구역·등록 데이터 그대로이며 새 설정은 기본값으로 동작합니다. (원한다면 `zones.boundary.*`·새 메시지 2개를 config.yml에 추가해 값을 바꿀 수 있습니다.)

---

## 1.7.2 변경 요약 (1.7.1 → 1.7.2 — 상점/퀘스트 장식 NPC(상호작용 OFF · 이름) + 아무 블록 상점 + 금고 이동)

`config-version: 12` 유지 — 기존 1.7.0~1.7.1 `config.yml`은 백업·교체 없이 그대로 사용합니다(새 메시지 키 `shop-block-*` · `quest-*` · `vault-move-*` 는 코드 `DEFAULT_MESSAGES` 기본값으로 동작 · `quest.npc.*`는 코드 기본값). DB: `roycore_shop_npc.custom_name` 컬럼 자동 추가(`ALTER TABLE` · 기존 행·좌표 유지), 신규 `roycore_quest_npc` · `roycore_shop_block` 테이블. **roy-rpg/roy-visual/resourcepack 변경 없음.**

| 항목 | 내용 |
|---|---|
| 출석 상점 NPC 상호작용 OFF | `ShopNpcService` NPC는 호버·우클릭(`PlayerInteractEntityEvent` · `PlayerInteractAtEntityEvent`)해도 **아무 창도 열지 않고 이벤트만 취소**합니다(주민 거래창도 차단). Shift 조건·힌트·디바운스 제거, 무적·무음·AI OFF·중력 OFF·충돌 OFF 장식 전용. |
| NPC 이름 설정 | `/roycore shop setnpcname <이름>` (공백 포함 · MiniMessage/색상 · 최대 256자) → DB `custom_name` 영구 저장 + 살아 있는 NPC 즉시 반영. 재시작·재소환 후에도 유지. 실패 안내: 미등록·빈 이름·저장 실패. |
| 마을 퀘스트 장식 NPC | `/roycore quest setnpc | setnpcname <이름> | removenpc | info (npcinfo)` — `NpcKind.QUEST`(`roycore_quest_npc`)를 같은 `ShopNpcService` 구조로 관리. 무적·무음·AI OFF·중력 OFF·충돌 OFF·상호작용 OFF·재시작 자동 복구·중복 소환 방지. 기존 퀘스트 독서대 우클릭 기능은 그대로 유지. |
| 출석 상점 오픈 블록 | `/roycore shop setblock`(바라보는 블록 6칸 이내 · **블록 종류 제한 없음** · 독서대/통/상자/표지판/종/나무판자 등) · `/roycore shop removeblock` · `/roycore shop blockinfo`(등록 목록 + 바라보는 블록 등록 여부). 등록 블록을 **그냥 우클릭(Shift 불필요)**하면 바닐라 동작(독서대 책·상자/통 UI·종·블록 설치 등)을 취소하고 출석 상점 GUI를 엽니다(`roycore.attendance.shop`). 등록 블록은 파괴·폭발 보호. DB `roycore_shop_block`, 재시작 유지. |
| 개인 금고 이동 | `/roycore vault move [번호]` — 금고가 1곳이면 바로, 여러 곳이면 `/roycore vault info` 번호(정렬: world→x→y→z) 지정. 바라보는 새 `REINFORCED_DEEPSLATE` 블록(6칸 이내 · 미등록 · 같은 블록 제외)으로 좌표만 이동 → 기존 위치 `TextDisplay`·`ItemDisplay` 제거 + 새 위치에 1개씩 재생성 · **보관 데이터(`roycore_vault_data`) 100% 보존** · 기존 블록은 일반 `REINFORCED_DEEPSLATE`로 유지. |
| 자동 검증 | Paper 26.3 build 278: 신규 서버 **72/72 PASS** + 같은 서버 재시작 **21/21 PASS** = **93/93 PASS**(상호작용 OFF·이름·재시작 유지·아무 블록 우클릭·바닐라 취소·블록 보호·금고 이동·보관 데이터 보존·재시작 유지·기존 금고/구역 회귀 없음), 예외 0건, 컴파일 경고·에러 0건. 1.7.1 DB 승계(`custom_name` 컬럼 `ALTER TABLE` 추가·기존 행 유지) 확인 |

> **업그레이드 참고 (1.7.1 → 1.7.2)**
> - jar만 교체하면 됩니다. `config.yml`(config-version 12)·DB·등록된 NPC·금고·보관 데이터는 그대로이며, 기동 시 `roycore_shop_npc.custom_name` 컬럼과 새 테이블 2개(`roycore_quest_npc` · `roycore_shop_block`)가 자동으로 준비됩니다.
> - **동작 변경**: 기존 출석 상점 NPC는 이제 우클릭해도 상점 창을 열지 않습니다(장식 전용). 상점은 `/attendance shop` · `/roy` 허브 · 새 **상점 오픈 블록**(`/roycore shop setblock` 후 그냥 우클릭)으로 엽니다.

---

## 1.7.1 변경 요약 (1.7.0 → 1.7.1 — 개인 금고 ItemDisplay 3D 모델)

`config-version: 12` 유지 — 기존 1.7.0 `config.yml`은 백업·교체 없이 그대로 사용합니다(새 키 없음 · 금고 표시 좌표·배율은 코드 상수). DB 스키마 변경 없음. **roy-rpg/roy-visual/resourcepack 변경 없음.**

| 항목 | 내용 |
|---|---|
| ItemDisplay 3D 모델 | `/roycore vault register`(어떤 블록이든 · 기본 `REINFORCED_DEEPSLATE`) 시 기존 `TextDisplay`(+1.35 이름표)에 더해 **금고 블록 중앙(`x+0.5, y+0.5, z+0.5`)에 `ItemDisplay` 1개**를 함께 소환합니다. `ItemStack(REINFORCED_DEEPSLATE)`에 `item_model = roymc:personal_vault_01`(`ItemMeta.setItemModel`), `ItemDisplayTransform.FIXED`, 변환 `translation 0 · rotation 0 · scale 2.02`, 영구·무중력·무적·무음. |
| 크기(1.01배) 근거 | 리소스팩 모델 `roymc:block/personal_vault_01`은 `minecraft:block/cube_all` 상속이라 바닐라 `block/block`의 `display.fixed.scale = 0.5`가 적용됩니다. 따라서 엔티티 변환 스케일은 `1.01 / 0.5 = 2.02` → 화면 크기 `0.5 × 2.02 = 1.01배`로 1×1×1 정육면체가 금고 블록을 빈틈없이 덮습니다(`VaultService.ITEM_VISUAL_SCALE=1.01`, `VANILLA_FIXED_SCALE=0.5`, `ITEM_TRANSFORM_SCALE=2.02`). |
| PDC 태그 | 기존 키 `roycore:vault_display` 그대로. TextDisplay 값은 `world\|x\|y\|z\|MATERIAL`(불변), ItemDisplay 값은 `world\|x\|y\|z\|MATERIAL\|item` 접미사로 구분합니다. 다른 플러그인(GravesX 등)의 Display는 이 태그가 없어 불간섭. |
| 정리·재생성 | 기동 1초 뒤 + 5초 주기 점검 · `unregister` · `/roycore vault cleardisplays`가 TextDisplay·ItemDisplay를 **종류별로 따로** 0개→1개 생성 · 2개 이상→1개만 유지 · 등록 외 좌표/깨진 블록/재질 변경 유령 제거. 1.7.0에서 올라온 금고(TextDisplay만 있음)는 첫 점검 때 ItemDisplay를 자동 보충하고, 서버 재시작·청크 언로드→리로드 후에는 저장된 엔티티를 그대로 유지합니다(중복 생성 없음). |
| 공개 API | `VaultService.spawnItemDisplay(VaultBlock, World)` · `VaultService.isVaultDisplay(Entity)`(TextDisplay·ItemDisplay 모두 true) · 상수 `ITEM_MODEL_KEY`/`ITEM_VISUAL_SCALE`/`VANILLA_FIXED_SCALE`/`ITEM_TRANSFORM_SCALE`/`ITEM_TAG_MARKER` |
| 자동 검증 | Paper 26.3 build 278: 신규 서버 **59/59 PASS**(등록·속성·중복 방지·외부 Display 불간섭·1.7.0 승계 보충·`unregister`·`cleardisplays` 명령어·청크 언로드→리로드) + 같은 서버 재시작 **9/9 PASS**(영속성·기동 점검 중복 없음·5초 주기 자가 치유) = **68/68 PASS**, 예외 0건, 컴파일 경고·에러 0건 |

> **업그레이드 참고 (1.7.0 → 1.7.1)**
> - jar만 교체하고 서버를 재시작하면 됩니다. `config.yml`(config-version 12)·DB·등록된 금고·보관 데이터는 그대로이며, 첫 주기 점검(기동 1초 뒤)이 기존 금고에 `ItemDisplay`를 자동으로 붙입니다.
> - 클라이언트가 리소스팩(`resourcepack-v2.0.0` 이상, `roymc:personal_vault_01` 포함)을 적용해야 3D 금고 모델이 보입니다. 리소스팩을 거절하면 `roymc:personal_vault_01`을 찾지 못해 보라/검정 누락 모델이 금고 블록을 덮습니다(금고 기능·보관 데이터는 정상).

---

## 1.7.0 변경 요약 (1.6.0 → 1.7.0 — 개인 구역 보호 Personal Zone / Claim)

`config-version: 11 → 12` — 1.6.0 `config.yml`은 **`config-v1.6.0.bak.yml`**로 자동 백업 후 1.7.0 기본 파일로 교체됩니다(DB 유지). DB에 `roycore_zones` · `roycore_zone_members` · `roycore_zone_tickets` · `roycore_zone_visits` · `roycore_zone_settings` 5개 테이블이 `CREATE TABLE IF NOT EXISTS`로 추가됩니다. `softdepend: [WorldGuard]`(선택적 리플렉션 · WorldGuard 없이도 정상 동작).

| 항목 | 내용 |
|---|---|
| 적용 월드 · 개수 | `zones.worlds` 기본 `["Homestead", "Frontier"]`(Haven·탑·던전 제외) · 월드별 1인 1구역(`zones.per-world-limit: 1`, DB는 `(owner_uuid, world, slot)` 1:N 구조) · 스폰 반경 `zones.spawn-protect-radius: 24` 안 생성 금지 · WorldGuard 설치 시 일반 보호 영역과 X·Z 겹침 차단(`__global__` 제외 · `"기존 보호 구역(WorldGuard)과 겹칩니다"`) |
| 구역 형태 · 생성 | 2점 지정(`/roycore zone wand` 지정 막대 좌클릭=1번 · 우클릭=2번 또는 `pos1`/`pos2`) → 선택한 2점의 중앙 기준 `base-size: 16` 정사각형 · **Y 무제한 X·Z 사각형 기둥** · 지정/미리보기 시 `END_ROD` 파티클 경계 기둥(`zones.preview.height: 10`, `step: 2`) · 플레이어 간 X·Z 겹침 금지 |
| 크기 확장 | 기본 `base-size: 16`, `expand-step: 4`, `expand-cost: 10` 출석 코인, `max-size: 64` · 4면이 바깥으로 확장(다른 구역·스폰·WorldGuard와 겹치면 차감 없이 차단) · OP는 무료 테스트 · 확장으로 입구가 구역 안에 들어가면 자동 초기화 |
| 이전 · 삭제 | 이전은 확장한 `unlocked_size` 유지, 선택 2점의 중앙 기준 재배치, 겹침·스폰·WorldGuard 재검증, 입구가 새 구역과 겹치면 초기화 · 삭제는 GUI 확인 단계(CLI는 `/roycore zone delete confirm`) · 설치한 블록은 그대로 |
| 기본 보호 | 외부인(비소유자·비멤버·비OP): 블록 파괴·설치 불가, 상자·통·셜커박스·화로·호퍼·양조기·작업대·침대·액자·갑옷 거치대·상자 카트 등 상호작용 차단, 문·울타리 문 차단, 양동이·비료·경작지 밟기·압력판 차단 |
| 간접 파괴 방어 | 폭발(`EntityExplodeEvent`/`BlockExplodeEvent`, `zones.protect-explosions: true`) 내부 블록만 제거 · 피스톤(`BlockPistonExtendEvent`/`BlockPistonRetractEvent`) 경계 교차 취소 · 액체 유입(`BlockFromToEvent`) · 불 착화/번짐/연소(`BlockIgniteEvent`/`BlockSpreadEvent`/`BlockBurnEvent`) · 호퍼 아이템 유출(`InventoryMoveItemEvent`, 호퍼·호퍼 카트) |
| 경계 진입 자동 텔포 | 권한 없는 외부인이 구역 X·Z 진입 시 입구로 자동 텔포 + `"○○님의 구역입니다"` — `PlayerMoveEvent`(블록 X·Z가 바뀔 때만 검사) · `PlayerTeleportEvent`(엔더진주 등) · `PlayerJoinEvent` · **`VehicleMoveEvent`**(보트·말·마인카트 승객은 탑승 해제 후 텔포). 입구 미설정/불안전 시 구역 바로 밖 안전지대 → 월드 스폰 폴백 · **강제 텔포 1초 쿨타임 + 동일 안내 메시지 2초 쿨타임 별도** |
| 입구 검증 | 저장 시 구역 외부 + 다른 구역 외부 + 안전지대(발밑 고체·머리 2칸 공기) 필수, 위반 시 사유별 거부 |
| 구역 GUI | `/roycore zone` → 내 구역 GUI: 입구 지정 · 크기 확장 · 멤버·권한 · 방문권 발행 · 방문자 현황/강제 퇴장 · 이전(확인) · 삭제(확인). 멤버별 **문 열기 / 상자 열기** 각각 ON/OFF(영구) · 멤버는 권한과 무관하게 입장 가능 |
| 1회 소모형 임시 방문권 | 주인이 GUI에서 무료 발행(주인별 1일 KST `ticket-daily-limit: 5`장) · 아이템 PDC `roycore:zone_ticket` · `zone_ticket_zone`(zone_id) · `zone_ticket_issuer`(issuer_uuid) · `zone_ticket_uid`(ticket_uid) · 우클릭 시 **1장 소모 + `ticket-duration-minutes: 60`분 동안 입장 + 문 열기만**(일반 문·울타리 문·트랩도어 `ticket-trapdoor-allowed: true`) · 상자·설비·건축·레버·액자 등 차단 · 다른 구역·중복 사용 불가(DB 1회용 기록) · 보유만으로는 권한 없음 |
| 만료 · 재접속 | 5초 주기 스케줄러(`zones.expire-check-period-ticks: 100`) + DB 저장으로 재시작 안전 · 만료 시각 도래/`PlayerJoinEvent` 시 **플레이어가 실제로 해당 구역 안(같은 월드)에 있을 때만** 입구로 텔포, 밖/다른 월드면 권한만 조용히 회수 |
| OP 예외 · OP GUI | OP(`isOp()`)/`roycore.admin`은 진입·파괴·설치·상호작용 제한 예외 · `/roycore zone admin` GUI에서 기본 크기·확장 크기·확장 코인·최대 크기·일일 방문권 한도·방문권 유지 시간·스폰 보호 반경 조절(DB 저장, config보다 우선) + 전체 구역 목록/강제 삭제 + 설정 초기화 |
| 성능 | 구역이 걸친 **모든 `(chunkX, chunkZ)`**에 등록하는 2D 청크 인덱스 캐시(`zoneAt` O(1) 후 사각형 판정) — 생성·확장·이전·삭제 시 즉시 교체 |
| 명령어 | `/roycore zone [help\|wand\|pos1\|pos2\|preview\|clear\|create\|expand\|setentrance\|ticket [플레이어]\|move\|delete confirm\|members\|visitors\|info\|admin]` · 일반 플레이어 `roycore.zone.use`(기본 true) · `admin`만 `roycore.admin` · 탭 완성 · `/roycore info`에 `개인 구역: N곳` |
| 공개 API | `RoyCorePlugin.getZoneService()` → `ZoneService`(`zoneAt` · `zoneOwnedInWorld` · `create/expand/move/setEntrance/deleteOwned` · `issueTicket/redeemTicket` · `canEnter/canInteract/canInteractEntity` · `baseSize/expandStep/expandCost/maxSize/ticketDailyLimit/ticketDurationMinutes/spawnProtectRadius` · `adjustSetting/resetSettings` · `drawPreview`) · `RoyCorePlugin.getZoneGui()` · `RoyCoreKeys.zoneWand()/zoneTicket()/zoneTicketZone()/zoneTicketIssuer()/zoneTicketUid()` |
| 자동 검증 | Paper 26.3 build 278: 신규 서버 **234/234 PASS** · WorldGuard 소프트 연동(가짜 WG 플러그인으로 차단/`__global__` 제외/제거 안전) **238/238 PASS** · 1.6.0 config(`config-version: 11`)+DB 승계 **21/21 PASS** · 3모듈(RoyCore 1.7.0+RoyRPG 0.11.0+RoyVisual 0.1.1) 동시 기동 **234/234 PASS**, 예외 0건 |

> **업그레이드 참고 (1.6.0 → 1.7.0)**
> - 기존 `plugins/RoyCore/config.yml`(`config-version: 11`)은 **`config-v1.6.0.bak.yml`**로 백업되고 1.7.0 기본 config(`config-version: 12`, `zones.*` 섹션 포함)가 생성됩니다. 직접 바꾼 값이 있으면 백업에서 옮기세요.
> - DB에는 `roycore_zones` 등 5개 테이블만 추가되며 기존 출석부·개인 금고·포탈·마을·탑 데이터는 그대로입니다.
> - 첫 사용: `/roycore zone` → 지정 막대 받기 → 좌클릭 1번·우클릭 2번 꼭짓점 → 구역 생성. OP 설정은 `/roycore zone admin`.

---

## 1.6.0 변경 요약 (1.5.2 → 1.6.0 — 공용 개인 금고 + 상점 NPC Shift+우클릭)

**RoyRPG 0.10.3**과 함께 배포합니다. `config-version: 11` 유지(기존 1.5.2 `config.yml`은 백업·교체 없이 그대로 사용 — 새 키는 없어도 기본값으로 동작) · DB에 `roycore_vault_blocks` · `roycore_vault_data` 2개 테이블이 `CREATE TABLE IF NOT EXISTS`로 추가됩니다.

| 항목 | 내용 |
|---|---|
| 공용 개인 금고 (54칸) | `/roycore vault register`(OP)가 바라보는 블록(6블록 이내 · 어떤 블록이든)을 등록. 등록된 블록을 **누가 우클릭하든 본인 전용 54칸 창고**가 열립니다(엔더상자 방식 · `VaultHolder`). 내용은 플레이어 UUID별 `roycore_vault_data`에 `ItemStack.serializeItemsAsBytes` / `deserializeItemsFromBytes`로 저장(PDC·인챈트·`item_model`·강화·`ego_uid` 완전 보존). `PlayerInteractEvent`(`RIGHT_CLICK_BLOCK` · 주손만 · `HIGHEST` · `ignoreCancelled=false`) — 호버 오발 0%. `InventoryCloseEvent`에서 즉시 저장 · `onDisable` 시 열린 금고 모두 저장 후 닫기. |
| 금고 보호 | `BlockBreakEvent` / `EntityExplodeEvent` / `BlockExplodeEvent`에서 등록 블록 보호(OP도 `unregister` 후 파괴). |
| 표시 + 유령 방지 | 블록 위 `+1.35`에 `TextDisplay` 1개(`✦ 개인 금고` / `우클릭 · 54칸 개인 보관함` · `CENTER` · 반투명 배경 · 영구). PDC `roycore:vault_display`(값 `world\|x\|y\|z\|MATERIAL`)가 붙은 엔티티만 관리 — **GravesX 등 다른 플러그인의 Display는 건드리지 않음**. 기동 1초 뒤 + 5초마다 로드된 청크 기준으로 0개면 생성·2개 이상이면 1개만 유지·등록 외 좌표/깨진 블록은 제거. |
| 명령어 | `/roycore vault register\|unregister\|info\|cleardisplays` (OP · `roycore.admin` · 도움말 `roycore-help-11` · 탭 완성 · `/roycore info`에 `개인 금고: N곳`). `cleardisplays`는 전 월드(로드된 청크)의 `roycore:vault_display` 표시 중 유령/중복을 정리하고 개수를 보고. |
| 상점 NPC Shift+우클릭 | `PlayerInteractEntityEvent`에서 `shop.npc.require-sneak`(기본 `true` · 키가 없어도 true)이고 웅크리지 않았으면 GUI를 열지 않고 `[NPC-DEBUG] shop ... skipped=no_sneak` 로그 + 액션바 힌트 `Shift + 우클릭으로 상점을 엽니다`(플레이어별 1.5초 쿨다운). Shift 상태면 기존 500ms 디바운스 후 정상 오픈(`skipped=ok`). |
| `config-version` | **11 유지** — 새 `shop.npc.require-sneak` · `vault.*` · `messages.vault-*`/`shop-npc-sneak-hint`/`info-vault`/`roycore-help-11` 키는 없어도 코드 내장 기본값으로 동작합니다. 새 기본 `config.yml`이 필요하면 기존 파일을 백업하고 삭제 후 재시작하세요. |
| 공개 API | `RoyCorePlugin.getVaultService()` → `VaultService`(`isVault(Block)` · `vaults()` · `count()` · `register/unregister` · `openVault` · `loadContents/saveContents` · `reconcile` · `clearDisplays`) · `RoyCoreKeys.vaultDisplay()` |
| 자동 검증 | Paper 26.3 build 278 신규 서버 **117/117 PASS** + 1.5.2·0.10.2 config/DB 승계 **15/15 PASS** (RoyRPG 0.10.3 unbreakable·오라 포함 · 예외 0건 · 컴파일 경고 0건) |

> **업그레이드 참고 (1.5.2 → 1.6.0)**
> - RoyCore `config.yml`은 그대로입니다(백업 없음). 새 금고/힌트 메시지는 코드 기본값으로 동작하며, 직접 바꾸려면 `plugins/RoyCore/config.yml`에 해당 키를 추가하세요.
> - DB에는 `roycore_vault_blocks` · `roycore_vault_data`만 추가되며 기존 데이터는 그대로입니다. OP가 금고로 쓸 블록을 바라보고 `/roycore vault register` → `TextDisplay` 1개 자동 생성.

---

## 1.5.2 변경 요약 (1.5.1 → 1.5.2 — 상점 NPC 500ms 재오픈 디바운스 + [NPC-DEBUG] 진단 로그)

**RoyRPG 0.10.2**와 함께 배포합니다. NPC 상점이 커서만 대도 반복 열린다는 제보를 진단하기 위한 최소 변경이며, `config-version: 11`과 DB 스키마는 그대로입니다.

| 항목 | 내용 |
|---|---|
| 500ms 재오픈 디바운스 | `ShopNpcService.REOPEN_DEBOUNCE_MS = 500` — 플레이어 UUID별 마지막 오픈 시각(`lastOpenMs`, 인메모리 맵)을 기록해 500ms 안의 연속 우클릭/호버 이벤트는 GUI를 다시 열지 않습니다. `PlayerQuitEvent`와 10초 만료 정리로 맵 누수를 막습니다. |
| `[NPC-DEBUG]` 1줄 로그 | 상점 NPC `PlayerInteractEntityEvent`마다 콘솔에 `[NPC-DEBUG] shop event=<Event> player=<name> hand=<hand> sneak=<bool> held=<Material> entity=<uuid> loc=<x,y,z> skipped=<cooldown\|offhand\|ok>` 한 줄을 찍습니다. 오프핸드는 `skipped=offhand`, 500ms 내 재호출은 `skipped=cooldown`, 정상 오픈은 `skipped=ok`. |
| 끄기 | `config.yml` `debug.npc-interact-log: false` (기본 `true`). 키가 없어도 기본값 `true`로 동작합니다. `config-version`은 11 유지. |
| 자동 검증 | Paper 26.3 build 278 신규 서버 **117/117 PASS** — 디바운스·로그·offhand·500ms 후 재오픈·로그 끄기·종료 정리 10건 + 기존 1.5.1 회귀 + RoyRPG 0.10.2 검증 동시 |

---

## 1.5.1 변경 요약 (1.5.0 → 1.5.1 — 출석 상점 고정 NPC + 상점 OP 무료 구매)

**RoyRPG 0.10.1**(대장장이 NPC: 무한의 탑 입장권 · OP 무료 테스트 4칸)과 함께 배포합니다. RoyCore는 ① 출석 상점 고정 NPC(`/roycore shop`)와 ② 출석 상점 OP 무료 구매를 추가합니다.

| 항목 | 내용 |
|---|---|
| 출석 상점 고정 NPC | `/roycore shop setnpc`(OP · `roycore.admin`)가 서 있는 위치에 Citizens 없이 **무적·무음·AI OFF·중력 OFF 고정 Villager**(PDC `roycore:shop_npc`)를 등록·소환합니다. `/roycore shop removenpc` 해제 · `/roycore shop info` 상태. 좌표는 SQLite **`roycore_shop_npc`**(id=1, `world/x/y/z/yaw/registered_by/registered_at`)에 저장되고, 기동 1초 뒤 + 5초마다 점검(`ensureNpc`)으로 재시작·청크 재로드에서도 유지됩니다. |
| 우클릭 → 출석 상점 GUI | 상점 NPC 우클릭(**주손만**)은 `PlayerInteractEntityEvent`를 취소하고 `/attendance shop`과 **똑같은 `AttendanceShop` GUI**를 엽니다(권한 `roycore.attendance.shop` 검사 동일 · 오프핸드 무시 · `EntityDamageEvent` 취소). `config.yml` `shop.npc.enabled/type/name`(기본 `VILLAGER` · `🛒 출석 상점 상인`). |
| 상점 OP 무료 구매 | `AttendanceShop.buy` — `player.isOp()`이면 **잔액 검사·코인 차감 없이** 모든 품목(7종)을 무료로 구매합니다. OP GUI lore 끝에 **`OP 테스트: 무료 (코인 차감 없음)`** 한 줄 추가(일반 유저 로어 변화 없음). 일반 유저는 기존 코인 차감·잔액 부족 차단·가드(마을 포탈 1개 한도) 그대로. OP도 마을 포탈 1개 한도 가드는 그대로 적용됩니다. 지급 실패 시 일반 유저는 기존처럼 환불(OP는 차감이 없어 환불 없음, `attendance-shop-failed-op`). |
| 명령어 · 메시지 | `/roycore shop <setnpc\|removenpc\|info>`(탭 완성 · `/roycore` 도움말 `roycore-help-10` · `/roycore info`에 `상점 NPC:` 줄) · 새 메시지 `shop-*` · `info-shop-npc` · `attendance-shop-bought-op` / `attendance-shop-failed-op`. |
| `config-version` | **11** — 1.5.0(`config-version: 10`) 설정은 **`config-v1.5.0.bak.yml`**로 자동 백업 후 교체(DB 유지). 새 `shop.npc.*` 섹션 + 위 메시지 추가. |
| 공개 API | `RoyCorePlugin.getShopNpcService()` → `ShopNpcService`(`hasNpc()` · `npcLocation()` · `registeredBy()` · `isShopNpc(Entity)` · `setNpc/removeNpc/load/ensureNpc`) · `RoyCoreKeys.shopNpc()` |
| 자동 검증 | Paper 26.3 build 278 · 신규 서버 **60/60** · 1.5.0/0.10.0 config·DB 승계 **8/8** ALL PASS, 예외 0건, 컴파일 경고 0건 |

> **업그레이드 참고 (1.5.0 → 1.5.1)**
> - 기존 `plugins/RoyCore/config.yml`(`config-version: 10`)은 `config-v1.5.0.bak.yml`로 백업되고 1.5.1 기본 config(`config-version: 11`)가 생성됩니다. 직접 바꾼 값이 있으면 백업에서 옮기세요.
> - DB에는 `roycore_shop_npc` 테이블만 `CREATE TABLE IF NOT EXISTS`로 추가되며 기존 데이터는 그대로입니다. NPC는 아직 미등록 상태 — 원하는 위치(예: 퀘스트 독서대 옆)에 서서 OP로 `/roycore shop setnpc`.

---

## 1.5.0 변경 요약 (1.4.2 → 1.5.0 — 출석 상점 7칸 + 무한의 탑 게시판)

**무한의 탑(RoyRPG 0.9.0)**을 위한 RoyCore 측 최소 변경입니다. 탑 로직은 RoyRPG 0.9.0에 있고, RoyCore는 ① 상점 입장권·부활 티켓 슬롯 2개와 ② 로비 탑 게시판 독서대(`/roycore tower register`)를 제공합니다.

| 항목 | 내용 |
|---|---|
| 상점 7칸 (슬롯 10~16) | 9칸 한 줄 가운데 열(13번) 기준 대칭 · **연속 7칸**: `town_portal` 10(300) · `scroll` 11(10) · **`tower_ticket` 12(30)** · `wave_horn` 13(50) · **`tower_revive_ticket` 14(20)** · `golden_apple` 15(5) · `skill_book_example` 16(100) — 기존 10·13·16 유지, scroll 12→11 · golden_apple 14→15 이동 |
| `tower_ticket` | **무한의 탑 입장권** — 30코인 · `action: "royrpg:tower_ticket"` · `PAPER` · glow · 로어 포함. RoyRPG 0.9.0이 PDC `roymc:tower_ticket` 아이템 지급 핸들러를 등록 |
| `tower_revive_ticket` | **무한의 탑 부활 티켓** — 20코인 · `action: "royrpg:tower_revive_ticket"` · `TOTEM_OF_UNDYING` · glow · 로어 포함. RoyRPG 0.9.0이 PDC `roymc:tower_revive_ticket` 아이템 지급 핸들러를 등록 |
| 탑 게시판 독서대 | 마을 게시판(`roycore_town`)과 **분리된** `roycore_tower` 테이블(id=1) · **`/roycore tower <register|unregister|info>`**(`roycore.admin` = OP 전용) · 등록된 독서대 우클릭 시 바닐라 책 열기를 막고 **`com.roy.roycore.tower.TowerBoardInteractEvent`** 발행(RoyRPG 0.9.0이 받아 탑 입장 GUI를 엶) · 일반 플레이어의 탑 게시판 파괴 차단 · Haven 블록 보호는 기존대로 `roycore.admin` 바이패스 유지 |
| 공개 API | `RoyCorePlugin.getTowerService()` → `TowerService`(`isTowerBoard(Block)` · `handleBoardInteract(Player, Block)` · `boardLocation()` · `register/unregister/load` · `Board` record) · `/roycore info`에 탑 게시판 줄 추가 |
| `config-version` | **10** — 1.4.2(`config-version: 9`) 설정은 **`config-v1.4.2.bak.yml`**로 자동 백업 후 교체(DB 유지). 새 `messages.tower-*`·`roycore-help-9`·`info-tower-board` 추가 |
| 자동 검증 | Paper 26.3 build 278 · 신규 서버 **142/142**(RoyCore 1.5.0 + RoyRPG 0.9.0 + RoyVisual 0.1.0 + T090Test) · 1.4.2 config·DB 승계 **14/14** ALL PASS, 예외 0건, 컴파일 경고 0건 |

> **업그레이드 참고 (1.4.2 → 1.5.0)**
> - 기존 `plugins/RoyCore/config.yml`(`config-version: 9`)은 `config-v1.4.2.bak.yml`로 백업되고 1.5.0 기본 config(`config-version: 10`, 상점 7칸 + 탑 게시판 메시지)가 생성됩니다. 직접 바꾼 값이 있으면 백업에서 옮기세요.
> - RoyRPG 0.9.0이 함께 활성화되어야 `royrpg:tower_ticket`·`royrpg:tower_revive_ticket` 구매와 탑 게시판 GUI가 동작합니다. 로비 독서대는 OP가 서서 `/roycore tower register`로 등록합니다.
> - DB에는 `roycore_tower` 테이블만 새로 생기며 기존 테이블·데이터는 그대로입니다.

---

## 1.4.2 변경 요약 (1.4.1 → 1.4.2 — 출석 상점 Wave 소환 아이템 50코인 슬롯)

**최소 변경**: 출석 상점에 Frontier Wave 소환 아이템(도전장의 뿔피리) 구매 항목만 추가했습니다. **RoyCore에는 Wave 로직을 넣지 않았고**(RoyRPG 0.8.0이 담당), 상점의 액션 브리지(`royrpg:wave_horn`)로만 연결합니다.

| 항목 | 내용 |
|---|---|
| 새 상점 상품 | `attendance.shop.items.wave_horn` — `enabled: true` · **`slot: 13`** · **`cost: 50`** · `action: "royrpg:wave_horn"` · `material: "GOAT_HORN"` · `amount: 1` · 표시명 `도전장의 뿔피리` |
| 상점 슬롯 대칭 | 5개를 가운데 열(슬롯 % 9 == 4) 기준 대칭으로 정렬: **`town_portal` 10 · `scroll` 12 · `wave_horn` 13 · `golden_apple` 14 · `skill_book_example` 16** (기존 4개 10/12/14/16 위치는 그대로, 가운데 13에 뿔피리 추가). 상점 크기 27칸·뒤로가기 18번 그대로 |
| 액션 브리지 | `action: "royrpg:wave_horn"`은 기존 `royrpg:skill_book`과 같은 `AttendanceShop.registerHandler(...)` 규격 — RoyRPG 0.8.0이 활성화 시 등록하고 비활성화 시 해제합니다. 핸들러가 없으면 기존처럼 `attendance-shop-unavailable` 안내(코인 미차감) |
| `config-version` | **9** — 1.4.1(`config-version: 8`) 설정은 **`config-v1.4.1.bak.yml`**로 자동 백업 후 교체(DB 유지) |

> **업그레이드 참고 (1.4.1 → 1.4.2)**
> - 기존 `plugins/RoyCore/config.yml`(`config-version: 8`)은 `config-v1.4.1.bak.yml`로 백업되고 1.4.2 기본 config(`config-version: 9`, `wave_horn` 포함)가 생성됩니다. 직접 바꾼 값이 있으면 백업에서 옮기세요.
> - RoyRPG 0.8.0이 함께 활성화되어야 `royrpg:wave_horn` 구매가 동작합니다(0.7.1 이하에서는 ‘아직 사용할 수 없습니다’ 안내).

---

## 1.4.1 변경 요약 (1.4.0 → 1.4.1 — 빠른 UX 패치)

**달력·상점 뒤로가기 버튼 + 상점 아이템 가운데 정렬 + 귀환 주문서 채널링 1.5초** 패치입니다. RoyRPG 0.5.1과 함께 배포합니다.

| 항목 | 내용 |
|---|---|
| 뒤로가기 버튼 | `RoyCorePlugin.openCalendar(Player, Runnable onBack)` · `openShop(Player, Runnable onBack)` 오버로드 추가(기존 1인자 메서드는 `null` 전달로 호환 유지). `onBack != null`일 때만 하단 왼쪽에 `ARROW` 아이템 **`← 돌아가기`**(lore: `클릭하면 이전 메뉴(/roy)로 돌아갑니다`)를 그립니다 — **달력 슬롯 46**(45=현황·49=상점·53=시즌 안내를 피한 왼쪽 빈 칸), **상점 슬롯 18**(하단 줄 왼쪽, 상품이 있으면 다음 빈 칸). 클릭 시 `onBack.run()` 실행. 상점 구매 후 조용히 다시 열 때도 콜백 유지 |
| 상점 슬롯 정렬 | `attendance.shop.items` 4종을 좌측 1칸씩 이동 → **`town_portal` 11→10 · `scroll` 13→12 · `golden_apple` 15→14 · `skill_book_example` 17→16** (열 1·3·5·7, 9칸 줄 가운데 열 4 기준 좌우 대칭) |
| 귀환 주문서 채널링 | `portal.channel-seconds` **3 → 1.5**(소수 허용, 1.5초 = **30틱** = 1500ms). `PortalService.channelSeconds()`/`channelMillis()` 공개 |
| `config-version` | **8** — 1.4.0(`config-version: 7`) 설정은 `config-v1.4.0.bak.yml`로 자동 백업 후 교체(DB 유지) |

> **업그레이드 참고 (1.4.0 → 1.4.1)**
> - 기존 `plugins/RoyCore/config.yml`(`config-version: 7`)은 `config-v1.4.0.bak.yml`로 백업되고 1.4.1 기본 config가 생성됩니다. 직접 바꾼 값이 있으면 백업에서 옮겨 주세요.
> - 직접 슬롯을 바꿔 두었다면 새 값(10·12·14·16)과 `channel-seconds: 1.5`를 확인하세요.

---

## 1.4.0 변경 요약 (1.3.0 → 1.4.0)

**마을 등록(독서대 게시판) + 월드 매핑 + 경제 재조정·조합 불가 + 명령어 마을 이동 제한**을 넣은 버전입니다. RoyRPG 0.5.0(일일 퀘스트)과 함께 배포합니다.

| 항목 | 내용 |
|---|---|
| 마을 등록 (`roycore_town`) | SQLite `roycore_town` 테이블 추가(기본 마을 `id=1`, 향후 확장 가능) — `world`, `board_x/y/z`, `radius`(기본 32), `registered_by`, `registered_at`(`0`이면 미등록/비활성). 신규 **`TownService`** (`RoyCorePlugin.getTownService()`): `getTown()`, `isRegistered()`, `isTownBoard(Block)`, `isInTownRadius(Location)`, `register/unregister/handleBoardInteract` |
| 게시판 = **등록된 독서대만** | `/roycore town register [반경]`(보고 있는 **독서대(LECTERN)**을 마을 게시판으로 등록, 기본 반경 32·최대 256), `/roycore town unregister`, `/roycore town info`. 아무 독서대나 게시판이 되는 것은 막고 **등록된 마을 게시판 독서대 1개만 활성화**(`isTownBoard`는 등록 좌표 + 현재 블록이 `LECTERN`일 때만 true). 등록된 독서대 우클릭은 바닐라 책 열기를 취소하고 **`TownBoardInteractEvent`** 발행 → RoyRPG가 일일 퀘스트 GUI 오픈. 일반 독서대는 아무 반응 없음(바닐라 책 열기). 비관리자의 등록 게시판 파괴 차단 |
| 마을 반경 보호 연동 | `isInTownRadius(Location)` 공개 — RoyRPG `ProtectionGuard`가 기존 `safe-radius`에 더해 등록된 마을 반경(게시판 중심 3D 거리)도 보호 구역으로 판정 |
| 월드 구성 매핑 (`worlds:`) | `worlds.haven: "Haven"`(이동 통로 · `haven-block-protect: true`로 일반 유저 블록 설치/파괴 차단, `roycore.admin` 바이패스), `worlds.homestead: "Homestead"`(건축·마을), `worlds.frontier: "Frontier"`(탐험·사냥·채집), `worlds.disabled: ["Arcade", "Atelier"]`(분리 월드 — 한 줄 추가하면 바로 제외), `worlds.core-gameplay: ["Haven","Homestead","Frontier"]`. 공개 헬퍼 `isDisabledWorld`, `isFrontierWorld`, `isHomesteadWorld`, `isHavenWorld`, `isCoreGameplayWorld`(World/String 모두) |
| 명령어 마을 이동 제한 | **`/portal back`**은 본 월드 3개(`Haven`·`Homestead`·`Frontier`) 안의 일반 유저에게 차단 (`이 월드에서는 명령어로 마을에 이동할 수 없습니다. 귀환 주문서 또는 마을 포탈을 사용해 주세요.`) · 분리 월드(`Arcade`·`Atelier` 등)와 그 외 월드에서는 기존처럼 허용 · `roycore.admin` + `portal.command-return-admin-bypass: true`(기본 true)면 통과. **귀환 주문서(FILLED_MAP)·양방향 마을 포탈 아이템은 본 월드 안에서도 그대로 동작**(제한 대상 아님) |
| 경제 재조정 | `attendance.shop.items`: 특수 인챈트 북 `skill_book_example` **60 → 100코인**, 마을 포탈 `town_portal` **15 → 300코인**, 귀환 주문서 `scroll` **10코인 유지** |
| 조합(제작) 불가 — 상점 구매 전용 | `portal.scroll.craft-enabled: false`, `portal.town-portal.craft-enabled: false`(기본 false). `PortalItemFactory.registerRecipes()`는 두 플래그가 false면 레시피를 등록하지 않고, **이미 등록된 키(`roycore:portal_item`, `roycore:town_portal_recipe`)도 `Bukkit.removeRecipe`로 정리**. `isScrollCraftEnabled()` / `isTownPortalCraftEnabled()` 공개 |
| `config-version` | **7** — 1.3.0(`config-version: 6`) 설정은 `config-v1.3.0.bak.yml`로 자동 백업 후 교체 (DB 유지) |
| 메시지 | `command-return-blocked`, `haven-block-protected`, `town-*`(`town-register-success`/`town-register-replaced`/`town-register-failed`/`town-not-lectern`/`town-invalid-radius`/`town-unregister-success`/`town-unregister-empty`/`town-board-protected`/`town-info-none`/`town-info-registered`/`town-usage`), `info-town`, `roycore-help-8` 추가 |

> **업그레이드 참고 (1.3.0 → 1.4.0)**
> - 기존 `plugins/RoyCore/config.yml`(`config-version: 6`)은 `config-v1.3.0.bak.yml`로 백업되고 1.4.0 기본 config가 생성됩니다. 직접 바꾼 값이 있으면 백업에서 옮겨 주세요.
> - DB는 무손실입니다. 새 `roycore_town` 테이블만 `CREATE TABLE IF NOT EXISTS`로 추가됩니다(업그레이드 직후에는 미등록 상태 — `/roycore town register [반경]`으로 등록).
> - 1.4.0부터 귀환 주문서·마을 포탈은 **상점 구매 전용(조합 불가)**이고 가격은 북 100 · 마을 포탈 300 · 귀환 주문서 10코인입니다.
> - `/portal back`은 이제 본 월드 3개(`Haven`·`Homestead`·`Frontier`) 안에서 일반 유저에게 차단됩니다(관리자는 바이패스).

---

## 1.3.0 변경 요약 (1.2.2 → 1.3.0)

관리자용 **플레이어 초기화**(처음 접속한 캐릭터처럼)와 RoyRPG `/roy` 통합 허브가 쓰는 **GUI 공개 헬퍼**를 추가한 버전입니다. **인벤토리 아이템과 대기 보관함은 절대 건드리지 않습니다.**

| 항목 | 내용 |
|---|---|
| `AttendanceService.resetAttendance(UUID)` | `roycore_attendance_calendar`·`roycore_attendance_calendar_state` 행을 지우고, `roycore_attendance`의 `last_attendance_date=NULL·streak=0·best_streak=0·total_days=0`으로 초기화하며 달력 첫 접속일을 **오늘(KST)로 다시 저장** → 재조회 시 새 1시즌 **1일차(TODAY, 미수령)**. 코인 잔액은 유지 |
| `AttendanceService.resetCoins(UUID)` | `roycore_attendance.balance = 0`. 출석 기록은 유지 |
| `AttendanceService.resetAll(UUID)` | 위 둘을 모두 실행 → 잔액 0 + 새 1일차 |
| 명령어 | `/roycore reset <플레이어> [attendance\|coins\|all]` (기본 `all`, 권한 `roycore.admin`, 탭 완성 — 플레이어·유형). 온라인 플레이어 → 오프라인 캐시 플레이어 순으로 찾습니다 |
| 공개 헬퍼 | `RoyCorePlugin.openCalendar(Player)`, `openShop(Player)`, `getBalance(UUID)` — RoyRPG `/roy` 허브가 달력·상점 GUI를 바로 열 때 사용 |
| 메시지 | `reset-usage`, `reset-success`, `reset-failed`, `roycore-help-7` 추가 (`/roycore` 도움말 7줄) |
| `config-version` | **6** — 1.2.2(`config-version: 5`) 설정은 `config-v1.2.2.bak.yml`로 자동 백업 후 교체 (DB 유지) |

> **업그레이드 참고 (1.2.2 → 1.3.0)**
> - 기존 `plugins/RoyCore/config.yml`은 `config-v1.2.2.bak.yml`로 백업되고 새 기본 config가 생성됩니다. 직접 바꾼 값이 있으면 백업에서 옮겨 주세요.
> - DB 스키마 변경은 없습니다(출석·달력·포탈·귀환 주문서 `map-id` 그대로).
> - 초기화 후에도 실물 출석 코인·귀환 주문서 등 인벤토리 아이템은 그대로 남습니다(코인 잔액만 0).

---

## 1.2.2 변경 요약 (1.2.1 → 1.2.2)

출석 상점의 귀환 주문서 진열 아이콘이 빈 종이(`PAPER`)로 보이던 문제를 고친 버전입니다.

| 항목 | 1.2.1 | 1.2.2 |
|---|---|---|
| 상점 귀환 주문서 아이콘 | `attendance.shop.items.scroll.material: "PAPER"` (빈 종이) | **`"FILLED_MAP"`** — 상점 GUI에서도 귀환 주문서 그림(맵)으로 표시 |
| 상점 아이콘 그림 | — | `AttendanceShop.buildDisplayItem`에서 `portal_scroll`/`portal_item` 상품이고 `portal.scroll.custom-map: true`면 실제 `ReturnScrollMapManager`의 `MapView`(128×128 그림)를 붙여 표시. 그릴 맵이 아직 없으면 일반 `FILLED_MAP`으로 표시 |
| 특수 인챈트 북 안내 | "특수 인챈트 10종 중 1종" | **"특수 인챈트 20종 중 1종"** (RoyRPG 0.3.0 2차 인챈트 10종 추가에 맞춤) |
| `config-version` | 4 | **5** — 1.2.1 설정은 `config-v1.2.1.bak.yml`로 자동 백업 후 교체 (DB 유지, `skill_book_example.enabled: true` 유지) |

> **업그레이드 참고 (1.2.1 → 1.2.2)**
> - 기존 `config.yml`(`config-version: 4`)은 `plugins/RoyCore/config-v1.2.1.bak.yml`로 백업되고 1.2.2 기본 config가 생성됩니다. 직접 바꾼 값이 있으면 백업에서 옮겨 주세요.
> - 기존 DB의 출석·달력·복귀 좌표·포탈 좌표·귀환 주문서 `map-id`(`roycore_portal_scroll_map`)와 이미 발급된 `PAPER`·`FILLED_MAP` 주문서는 그대로 이어집니다.
> - 상점 구매 결과 아이템(지급템)은 1.2.1과 동일하게 그림 `FILLED_MAP` 주문서입니다(바뀐 것은 상점 진열 아이콘).

---

## 1.2.1 변경 요약 (1.2.0 → 1.2.1)

귀환 주문서가 일반 종이(`PAPER`)와 구분되지 않던 문제를 해결한 버전입니다. 이제 귀환 주문서는 **코드로 그린 128×128 픽셀 그림이 들어간 `FILLED_MAP`** 입니다.

| 항목 | 1.2.0 | 1.2.1 |
|---|---|---|
| 귀환 주문서 재질 | `PAPER` + 글로우 + PDC | **`FILLED_MAP`** + 코드 자동 그림 + 글로우 + PDC |
| 그림 | 없음 | 128×128 픽셀 아트 — 양피지/크림 배경, 보라·금색 장식 테두리와 모서리 다이아, 중앙 마법진(16방향 룬 눈금·금색 링)과 보라 포탈 소용돌이, 16×16 도트 글자 **귀환** (금색 그림자) |
| 렌더링 | — | 신규 `ReturnScrollMapManager` + `ScrollMapRenderer` (`MapView`/`MapRenderer`). 맵당 **1회만** 그림(`isDrawn()` 플래그) |
| 재시작 유지 | — | 고정 `map-id`를 SQLite 테이블 `roycore_portal_scroll_map`에 저장, 부팅 시 `Bukkit.getMap(id)`로 복원 후 렌더러 재장착. 월드/맵이 없거나 ID가 유효하지 않으면 새 맵 생성 후 DB 갱신 |
| 기존 주문서 호환 | — | 주문서 판별은 재질이 아니라 PDC(`roycore:portal_scroll = v1`) 기준 그대로 — **기존 `PAPER` + PDC 귀환 주문서도 그대로 인식**·사용 가능 |
| 스택 | 최대 16장 | 지도 아이템은 겹칠 수 없어 **1장씩**(`createScrolls(n)`은 n개 단품 목록). `/roycore give scroll <플레이어> 5`는 5칸에 1장씩 지급 |
| 설정 | `portal.scroll.material: "PAPER"` | `portal.scroll.material: "FILLED_MAP"` + **`portal.scroll.custom-map: true`** 추가 (`false`면 지정한 material 그대로 사용 — 기존 PAPER로 돌리려면 `custom-map: false` + `material: "PAPER"`) |
| `config-version` | 3 | **4** — 1.2.0 설정은 `config-v1.2.0.bak.yml`로 자동 백업 후 교체 (DB 유지, `skill_book_example.enabled: true` 유지) |

> **업그레이드 참고 (1.2.0 → 1.2.1)**
> - 기존 `config.yml`(`config-version: 3`)은 `plugins/RoyCore/config-v1.2.0.bak.yml`로 백업되고 1.2.1 기본 config가 생성됩니다. 직접 바꾼 값이 있으면 백업에서 옮겨 주세요.
> - 새 기본 config에서도 `attendance.shop.items.skill_book_example.enabled: true`(RoyRPG 특수 인챈트 북, 60코인)와 `portal.scroll.consume-on-use: true`, `portal.scroll.glow: true`, 기존 이름/로어가 그대로 유지됩니다.
> - 기존 DB의 출석·달력·복귀 좌표·포탈 좌표와 이미 발급된 `PAPER` 주문서는 그대로 이어집니다. 새 `roycore_portal_scroll_map` 테이블은 `CREATE TABLE IF NOT EXISTS`로 추가됩니다.
> - 귀환 주문서 조합법(`PEP/EOE/PEP`)·출석 상점(`scroll`, 10코인)·`/roycore give scroll` 이 지급하는 아이템만 `FILLED_MAP` 그림 주문서로 바뀝니다(상점의 진열 아이콘은 config의 `material: "PAPER"` 그대로).

---

## 1.2.0 변경 요약 (1.1.0 → 1.2.0)

1차 실전 테스트에서 나온 피드백 3건(출석 달력, 출석 코인 우클릭 무반응, Multiverse-Inventories 귀환 주문서 미소모)을 반영한 버전입니다.

| 항목 | 1.1.0 | 1.2.0 |
|---|---|---|
| 출석 보상 | 하루 첫 접속 시 **자동 적립** + 1초 뒤 타이틀 | **1~30일 달력 GUI에서 오늘 칸을 클릭해 수령** (중복 지급 없음). 타이틀·효과음은 **수령 클릭 후** 표시 |
| 출석 달력 | 없음 | **6줄 상자 GUI** — 1~30일차(5줄×6칸 가운데 정렬) + 하단 정보바(잔액·연속·시즌 진행도, 출석 상점 바로가기, 시즌 기간) |
| 칸 상태 아이콘 | 없음 | **수령 완료**(초록 유리판) · **놓친 날 X**(배리어, 클릭 불가) · **오늘 받을 수 있는 날**(금괴, 클릭 수령) · **아직 안 온 날**(회색 유리판, 클릭 불가) — 모두 config로 변경 가능 |
| 시즌 기준 | 없음 | 개인 **첫 접속일(KST)** 기준 1일차, 30일 시즌. 30일이 지나면 다음 시즌 1일차로 **자동 롤오버** |
| 자정 처리 | 없음 | 지나간 미수령일은 자동으로 **MISSED(X)** 로 DB에 기록 |
| 마일스톤(7·30일) 보너스 | 연속 출석 일수 도달 시 | **시즌 일차(7·30일차)** 기준. `attendance.calendar.milestone-require-no-missed: true`(기본)면 **1일차~오늘 사이 X가 없을 때만** 지급, `false`면 X가 있어도 지급 |
| 첫 접속 자동 오픈 | 없음 | `PlayerResourcePackStatusEvent` 최종 상태 확정 뒤 `after-pack-delay-ticks`(기본 20틱) 후 오픈. 리소스팩 이벤트가 없으면 `fallback-delay-ticks`(기본 200틱) 폴백. `mode: delay`/`off` 지원 |
| `/attendance` | 내 출석 정보 출력 | **달력 GUI 오픈** (`/attendance calendar` 동일). `/attendance status`가 기존 정보 출력. `shop`·`withdraw`·`claim`·`give` 유지 |
| 출석 코인 우클릭 | 허공 우클릭 무반응 (`ignoreCancelled = true` + 주 손만) | `ignoreCancelled = false` + **주 손/보조 손 모두** 입금. 일반 우클릭 1개 / 쉬프트+우클릭 전부 |
| 귀환 주문서 소모 | 텔레포트 **후** 차감 → Multiverse-Inventories 월드별 인벤에서 미소모 | 텔레포트 **전** 차감, 텔레포트 실패 시 **즉시 롤백** |
| `config-version` | 2 | **3** — 1.1.0 설정은 `config-v1.1.0.bak.yml`로 자동 백업 후 새 기본값으로 교체 (DB 유지) |

> **업그레이드 참고 (1.1.0 → 1.2.0)**
> - 기존 `config.yml`(`config-version: 2`)은 `plugins/RoyCore/config-v1.1.0.bak.yml`로 백업되고 1.2.0 기본 config가 생성됩니다. 직접 바꾼 값이 있으면 백업에서 옮겨 주세요.
> - 새 기본 config에서도 `attendance.shop.items.skill_book_example.enabled: true`(RoyRPG 0.1.0 특수 인챈트 북, 60코인)와 `portal.scroll.consume-on-use: true`가 그대로 유지됩니다.
> - 기존 `roycore_attendance`(잔액·연속·누적)·대기 보관함·포탈 좌표는 그대로 이어집니다.
> - **달력 첫 접속일**: 기존 플레이어는 서버 기록의 **첫 접속 시각**(`Player#getFirstPlayed()`, KST 날짜)이 1일차로 계산됩니다. 1.2.0 이전 날짜는 수령 기록이 없으므로 그 시즌의 지난 날들은 X(놓침)로 표시될 수 있습니다. (신규 플레이어는 첫 접속일이 1일차)
