# RoyCore — Paper 26.3 포탈 + 출석 달력 + 마을 등록 + 탑 게시판 + 개인 금고 + 개인 구역 보호 코어 플러그인 (v1.7.2)

Paper **26.3** / **Java 25** / **Gradle Kotlin DSL** 기준으로 만든 RoyCore 플러그인입니다.
포탈과 출석부(1~30일 달력 GUI)를 한 플러그인으로 묶고, 앞으로 만들 **RoyRPG · RoyVisual**이 `depend: [RoyCore]`로 그대로 붙을 수 있도록 SQLite·잔액 서비스·공용 NamespacedKey·상점 확장 훅을 public API로 열어 두었습니다.

> **소속 모듈**: 이 문서는 `RoyMC` 모노레포의 1차 코어 모듈 **`roy-core/`** 문서입니다. 저장소 전체 구조·공통 빌드·새 모듈 활성화 방법은 루트 [`README.md`](../README.md)를 참고하세요.

---

## 0. 1.7.2 변경 요약 (1.7.1 → 1.7.2 — 상점/퀘스트 장식 NPC(상호작용 OFF · 이름) + 아무 블록 상점 + 금고 이동)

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

## 0-0. 1.7.1 변경 요약 (1.7.0 → 1.7.1 — 개인 금고 ItemDisplay 3D 모델)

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

## 0-1. 1.7.0 변경 요약 (1.6.0 → 1.7.0 — 개인 구역 보호 Personal Zone / Claim)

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

## 0-2. 1.6.0 변경 요약 (1.5.2 → 1.6.0 — 공용 개인 금고 + 상점 NPC Shift+우클릭)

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

## 0. 1.5.2 변경 요약 (1.5.1 → 1.5.2 — 상점 NPC 500ms 재오픈 디바운스 + [NPC-DEBUG] 진단 로그)

**RoyRPG 0.10.2**와 함께 배포합니다. NPC 상점이 커서만 대도 반복 열린다는 제보를 진단하기 위한 최소 변경이며, `config-version: 11`과 DB 스키마는 그대로입니다.

| 항목 | 내용 |
|---|---|
| 500ms 재오픈 디바운스 | `ShopNpcService.REOPEN_DEBOUNCE_MS = 500` — 플레이어 UUID별 마지막 오픈 시각(`lastOpenMs`, 인메모리 맵)을 기록해 500ms 안의 연속 우클릭/호버 이벤트는 GUI를 다시 열지 않습니다. `PlayerQuitEvent`와 10초 만료 정리로 맵 누수를 막습니다. |
| `[NPC-DEBUG]` 1줄 로그 | 상점 NPC `PlayerInteractEntityEvent`마다 콘솔에 `[NPC-DEBUG] shop event=<Event> player=<name> hand=<hand> sneak=<bool> held=<Material> entity=<uuid> loc=<x,y,z> skipped=<cooldown\|offhand\|ok>` 한 줄을 찍습니다. 오프핸드는 `skipped=offhand`, 500ms 내 재호출은 `skipped=cooldown`, 정상 오픈은 `skipped=ok`. |
| 끄기 | `config.yml` `debug.npc-interact-log: false` (기본 `true`). 키가 없어도 기본값 `true`로 동작합니다. `config-version`은 11 유지. |
| 자동 검증 | Paper 26.3 build 278 신규 서버 **117/117 PASS** — 디바운스·로그·offhand·500ms 후 재오픈·로그 끄기·종료 정리 10건 + 기존 1.5.1 회귀 + RoyRPG 0.10.2 검증 동시 |

---

## 0. 1.5.1 변경 요약 (1.5.0 → 1.5.1 — 출석 상점 고정 NPC + 상점 OP 무료 구매)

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

## 0. 1.5.0 변경 요약 (1.4.2 → 1.5.0 — 출석 상점 7칸 + 무한의 탑 게시판)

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

## 0. 1.4.2 변경 요약 (1.4.1 → 1.4.2 — 출석 상점 Wave 소환 아이템 50코인 슬롯)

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

## 0-1. 1.4.1 변경 요약 (1.4.0 → 1.4.1 — 빠른 UX 패치)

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

## 0-A. 1.4.0 변경 요약 (1.3.0 → 1.4.0)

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

## 0-A. 1.3.0 변경 요약 (1.2.2 → 1.3.0)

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

## 1. 1.2.2 변경 요약 (1.2.1 → 1.2.2)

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

## 1-1. 1.2.1 변경 요약 (1.2.0 → 1.2.1)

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

## 1-2. 1.2.0 변경 요약 (1.1.0 → 1.2.0)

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

각 모듈의 `build.gradle.kts`에서는 `compileOnly(project(":roy-core"))`로 이 코어 모듈의 클래스를 참조합니다. 서버에는 `RoyCore-1.2.2.jar`와 각 모듈 jar를 함께 넣으면 됩니다. `roy-rpg` · `roy-visual` 설치는 루트 `README.md` 4장을 참고하세요.

---

## 3. 요구 사항 & 빌드

- **JDK 25** (Temurin/Adoptium 25 권장)
- 인터넷 연결: 첫 빌드 때 Gradle 9.8.1과 Paper API `26.3.build.+`(현재 `26.3.build.278-stable`)를 내려받습니다.
- 표준 Gradle Wrapper(`gradlew`, `gradlew.bat`, `gradle/wrapper/`)는 모노레포 루트에 있습니다.
- 공통 저장소(mavenCentral·PaperMC)와 Java 25 툴체인·UTF-8 인코딩은 루트 `build.gradle.kts`의 `subprojects` 블록에서 상속됩니다.

### Windows에서 한 번에 빌드
저장소 루트에서 **`build.bat` 더블클릭** → Java 25 확인 → `gradlew.bat clean build --no-daemon` → `roy-core\build\libs\RoyCore-1.2.2.jar`.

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
성공하면 **`roy-core/build/libs/RoyCore-1.2.2.jar`** 가 생성됩니다.

> 빌드 결과물(jar)은 저장소에 커밋하지 않습니다(`.gitignore`의 `*.jar` — Gradle wrapper jar만 예외).

> **이 저장소에서 확인한 것**: JDK 25.0.5.1 + Gradle 9.8.1 오프라인 컴파일·jar 빌드 성공(경고 0), Paper 26.3 build 278 테스트 서버에서 1.2.1 자동 검증 통과(마이그레이션 53건·신규 50건, 실패 0, 예외 0) — 1.2.0 config(`config-version: 3`) → `config-v1.2.0.bak.yml` 백업 후 v4 교체·DB 행 유지, `FILLED_MAP` 주문서 생성·`MapView`/`ScrollMapRenderer` 부착·잠금, 128×128 픽셀 검증(배경·테두리·모서리·마법진 링·포탈 소용돌이·도트 글자 `귀환` 마스크·그림자·색 수), 1회 렌더 플래그, SQLite map-id 저장과 **재부팅 후 같은 map-id 복원 + 새 렌더러 재장착**, 기존 `PAPER`+PDC 주문서 인식·채널링 시작, `custom-map: false`(PAPER·16장 스택) 분기. 게임 클라이언트 접속이 필요한 부분(지도 인게임 표시, 손에 든 지도 모습, 상점 구매·조합 결과물)은 아래 10장 체크리스트로 직접 확인해 주세요.

---

## 4. 서버 적용 & 첫 설정

1. Paper 26.3 서버의 `plugins/`에 `RoyCore-1.2.2.jar`를 복사하고 서버를 재시작합니다.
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

## 6. 명령어 & 권한

| 명령어 | 설명 | 권한 |
|---|---|---|
| `/attendance` · `/attendance calendar` | **출석 달력 GUI 열기** (1.2.0부터 기본) | `roycore.attendance.use` |
| `/attendance status` (`info`) | 시즌/일차·오늘 수령 여부·연속·최고·누적·잔액 출력 | `roycore.attendance.use` |
| `/attendance shop` | 출석 상점 GUI (귀환 주문서·마을 포탈·황금 사과·특수 인챈트 북) | `roycore.attendance.shop` |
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
| **`/roycore zone create\|expand\|move`** | **1.7.0** 선택 2점(중앙 기준)으로 생성 · 출석 코인 확장 · 확장 크기 유지 이전 | `roycore.zone.use` |
| **`/roycore zone setentrance`** | **1.7.0** 현재 위치를 입구로 지정(구역 밖·타인 구역 밖·안전지대) | `roycore.zone.use` |
| **`/roycore zone ticket [플레이어]`** | **1.7.0** 1회용 방문권 발행(대상 생략 시 내 인벤토리 · 1일 한도) | `roycore.zone.use` |
| **`/roycore zone delete confirm`** | **1.7.0** 구역 삭제(확인 단계 · 멤버·방문권·방문 기록 삭제 · 블록 유지) | `roycore.zone.use` |
| **`/roycore zone members\|visitors\|info\|help`** | **1.7.0** 멤버 GUI · 방문자 현황/강제 퇴장 GUI · 상태 · 도움말 | `roycore.zone.use` |
| **`/roycore zone admin`** | **1.7.0** OP 구역 관리자 설정 GUI(기본 크기·확장 크기·확장 코인·최대 크기·일일 방문권 한도·유지 시간·스폰 반경 · 전체 구역 목록/강제 삭제 · 초기화) | `roycore.admin` |
| `/roycore setspawn` | (호환 별칭) `portal setdest`와 동일 + 안내 문구 | `roycore.admin` |
| `/roycore portal give <플레이어> [수량]` | (호환 별칭) 귀환 주문서 지급 | `roycore.admin` |
| `/roycore reload` | `config.yml` 다시 불러오기(활성 마을 포탈은 닫힘) | `roycore.admin` |
| `/roycore info` | 목적지·마을 중심·활성 포탈 수·복귀 영역·DB 상태 확인 | `roycore.admin` |
| `/portal back` | 마지막 출발 위치로 복귀. **1.4.0**: 본 월드 3개(`Haven`·`Homestead`·`Frontier`)에서는 일반 유저 **차단**(귀환 주문서·마을 포탈 사용 안내), 분리 월드(`Arcade`·`Atelier` 등)에서만 허용, `roycore.admin`은 `portal.command-return-admin-bypass: true`(기본)로 통과 | `roycore.portal.use` |

기본 권한: `roycore.admin`, `roycore.attendance.admin` = OP / `roycore.portal.use`, `roycore.attendance.use`, `roycore.attendance.shop`, `roycore.zone.use` = 모든 플레이어(true).

---

## 7. `config.yml` 핵심 항목

- `config-version`: **12** (1.7.0에서 12로 올림 · 1.7.1 유지) — 12 미만의 구버전 파일은 자동 백업 후 교체됩니다(11=`config-v1.6.0.bak.yml`, 10=`config-v1.5.0.bak.yml`, 9=`config-v1.4.2.bak.yml`, 8=`config-v1.4.1.bak.yml`, 7=`config-v1.4.0.bak.yml`, 6=`config-v1.3.0.bak.yml`, 5=`config-v1.2.2.bak.yml`, 4=`config-v1.2.1.bak.yml`, 3=`config-v1.2.0.bak.yml`, 2=`config-v1.1.0.bak.yml`, 1=`config-v1.0.0.bak.yml`, DB 유지).
- `zones.*` **(1.7.0 신규)**: `worlds: [Homestead, Frontier]`, `spawn-protect-radius: 24`, `per-world-limit: 1`, `base-size: 16`, `expand-step: 4`, `expand-cost: 10`, `max-size: 64`, `ticket-daily-limit: 5`, `ticket-duration-minutes: 60`, `ticket-trapdoor-allowed: true`, `protect-explosions: true`, `worldguard-check: true`, `teleport-cooldown-ms: 1000`, `message-cooldown-ms: 2000`, `expire-check-period-ticks: 100`, `preview.height: 10`, `preview.step: 2` — 단, OP GUI(`/roycore zone admin`)로 바꾼 값은 `roycore_zone_settings` 테이블에 저장되어 이 config 값보다 우선합니다.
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
- `attendance.withdraw.*`, `attendance.coin.*`, `attendance.milestones.*`(7일·30일 — 이제 **시즌 일차 기준**), `attendance.auto-convert.*`, `attendance.shop.*` (상품 `town_portal`, `scroll`, `golden_apple`, `skill_book_example`)
- `messages.*`: 모든 안내 메시지 (MiniMessage) — 1.2.0 추가: `attendance-claimed`. 변경: `attendance-info`, `attendance-command-usage`

> 텍스트는 모두 MiniMessage 문법입니다. 예: `<gold>가격: {cost} 코인</gold>`

---

## 8. SQLite 데이터 구조 & 드라이버 처리

Paper 26.3 서버에는 SQLite JDBC(`org.sqlite.JDBC`)가 기본 번들되어 있습니다. `DatabaseManager`는 `Class.forName("org.sqlite.JDBC")`로 드라이버를 명시 로드하고 `plugins/RoyCore/` 아래 DB 파일을 엽니다. `build.gradle.kts`에도 `compileOnly("org.xerial:sqlite-jdbc:3.55.0.0")`를 명시해 두었습니다.

| 테이블 | 용도 |
|---|---|
| `roycore_attendance` | 플레이어별 마지막 출석일(KST), 연속/최고/누적 일수, 코인 잔액 (기존 데이터 유지) |
| `roycore_pending_rewards` | 인벤토리 부족으로 보류된 아이템(직렬화 바이트) |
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
RoyCoreKeys keys = core.getKeys();
NamespacedKey ticketKey = keys.zoneTicket(); // roycore:zone_ticket(+ _zone / _issuer / _uid)
```

- 1.2.0에서도 1.1.0 public 시그니처(`getBalance`, `addCoins`, `trySpendCoins`, `grantItemSafely`, `grantItemsSafely`, `countPendingItems`, `claimPendingRewards`, `withdrawCoins`, `createCoinItem`, `isAttendanceCoin`, `depositHeldCoin(Player, ItemStack)`, `AttendanceShop.registerHandler/registerGuard`, `PortalService`, `PortalItemFactory` 등)는 그대로 유지됩니다.
- `depositHeldCoin(Player, ItemStack, EquipmentSlot)` 오버로드가 추가되었습니다(주 손/보조 손 지정).
- `processDailyLogin(Player)`은 호환용으로만 남아 있으며 **1.2.0부터 보상을 지급하지 않습니다**(달력 상태만 준비). 일일 보상 지급은 `claimToday`를 사용하세요.
- 신규 타입(1.2.1): `ReturnScrollMapManager`, `ScrollMapRenderer`(픽셀 아트 + `paint(MapCanvas)`), `PortalItemFactory#scrollCustomMap()`, `RoyCorePlugin#getReturnScrollMapManager()`.
- 신규 타입(1.2.0): `CalendarSnapshot`, `CalendarDay`, `CalendarDayStatus`(`CLAIMED`/`MISSED`/`TODAY`/`UPCOMING`), `CalendarClaimResult`, `ClaimStatus`, `AttendanceCalendar`, `AttendanceCalendarAutoOpen`, `SoundResolver`.

---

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
- [ ] `RoyCore-1.2.2.jar` + `RoyRPG-0.3.0.jar` 동시 로드 시 예외 없음, `RoyRPG` 상점의 특수 인챈트 북(60코인) 정상 구매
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
├─ settings.gradle.kts (rootProject.name = "RoyMC", include("roy-core", "roy-rpg") + 주석 처리된 roy-visual)
├─ build.gradle.kts (subprojects 공통: Java 25 툴체인·UTF-8·mavenCentral·PaperMC 저장소)
├─ gradle.properties, gradlew / gradlew.bat, gradle/wrapper/
├─ build.bat / build.sh
├─ README.md
├─ roy-core/                           ← 이 모듈
│  ├─ build.gradle.kts (group com.roy.roycore, version 1.2.2, archivesName RoyCore)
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
└─ roy-visual/README.md (3차 예정 — 계절·코스튬)
```
