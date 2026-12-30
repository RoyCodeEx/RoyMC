# roy-rpg — RoyRPG 0.12.2 (Paper 26.3 / Java 25)

`RoyMC` 모노레포의 2차 모듈입니다. `RoyCore` **1.5.0**의 공개 API(`DatabaseManager`, `AttendanceService`, `AttendanceShop`, `PortalService`, `RoyCoreKeys`, `SoundResolver`, **`TownService`·`TownBoardInteractEvent`·`TowerService`·`TowerBoardInteractEvent`·월드 매핑 헬퍼**) 위에 붙습니다.
**구현 범위**는 007 확정안의 MVP 18종(기본 스킬 8 + 무기 인챈트 6 + 방어구 인챈트 4), 008-1 보조직업 4종(Lv.1~10), 0.2.0의 **B안 입력·스킬 HUD·이펙트 강화·승천/견인 수정·ENCHANTED_BOOK 특수 인챈트 북**, 0.2.1의 **EliteMobs식 F 커맨드 체인 입력(기본값)·견인 A안(target-distance 2.6)**, 0.3.0의 **2차 특수 인챈트 10종(총 20종)·대기 목록 5건**, 0.4.0의 **`/roy` 통합 GUI 허브 · 우측 3줄 사이드바 · XP 보스바 · 레벨업 타이틀 · 5번째 보조직업 농부 · 벌목꾼 잎 드롭 묘목 가로채기 · 관리자 초기화(`/royrpg reset`, `/roy` 2단계 확인)**, 0.5.0의 **개인 일일 퀘스트 2개(사냥 고정 + 채집/농사 랜덤, 05:00 KST) · 등록된 마을 게시판 독서대 GUI 수동 수령 · 등록 마을 반경 보호 연동 · 분리 월드 기능 비활성 가드**, 0.5.1의 **`/roy` 달력·상점 뒤로가기 + 사이드바 항목별 토글 4개**, 0.6.0의 **파티 시스템(`/party` · 팀킬 방지 · 1타 인정 처치 XP 공유 · 사냥 퀘스트 합산 · 사이드바 파티원 줄 · `/roy → 🤝 파티` GUI) · Frontier 전용 동적 몬스터 난이도(`MobScalingService`)**, 그리고 **0.7.0의 정예 몬스터 생성기(ELITE/BOSS · 역할 5종 · 속성 4종 — Frontier 전용) · Frontier 야생 자연 스폰 4% 정예 승격(반경 64m 2마리 상한) · 현상수배 퀘스트 `ELITE_HUNT` + `🧭 토벌 나침반`(CompassMeta 로데스톤 · 액션바 8방위/거리 · 30m 발광 · 재추적 60초 · `royrpg_bounties`), 추가 확정 UX(스킬 모드 최초 접속 OFF·마지막 저장값 유지 · `f_chain` 매핑 `F→좌클릭`=1번 스킬·`F→우클릭`=2번 스킬·`F→F` 보류 · `/roy → 🤝 파티` 21번 `[➕ 유저 초대]` 온라인 유저 목록 GUI)**, 0.7.1의 **무기 숙련도 XP 월드 제한(`weapon.frontier-only-xp: true` — Frontier에서만 무기 숙련도 XP, Homestead·Haven·분리 월드 0)**, 0.8.0의 **Frontier Wave 이벤트(C-1: 도전장의 뿔피리 · 5웨이브 · 동시 생존 24마리 상한 · BOSS 웨이브 · 파티 자동 참여 · 안전 정리 · 출석 코인·무기 XP 보너스 · RoyVisual 연동 커스텀 이벤트 4종 · XP 보스바 억제/복귀 · 일일 퀘스트 WAVE_CLEAR)**, **0.9.0의 무한의 탑(C-2 v1.0: 5층 1세트 반복 NORMAL·MID_BOSS·REST·BOSS · 테마 4종 로테이션 · 16×16×8 자동 생성 아레나 · 로비 탑 독서대 GUI(솔로/파티 · 1층/체크포인트) · 입장권·부활 티켓(PDC) · 일일 2회 · 체크포인트 · KeepInventory 사망→SPECTATOR 관전→쉼터 티켓 부활 · WIPE/LEAVE/ABORT/SHUTDOWN 복구 · 탑 XP 예외 · 커스텀 이벤트 4종)**, **0.9.1의 농사 퀘스트·괭이 우클릭 수확 패치(맨손·아무 도구 수확도 일일 `농사` 퀘스트 집계 · 괭이 우클릭 1칸 수확 · Shift+우클릭 3×3 범위 수확)**, 그리고 **0.9.2의 무한의 탑 사망 리스폰 복귀 버그 수정(사망 화면 참가자를 `pendingReturns`에 확실히 등록 → `PlayerRespawnEvent`·`onParticipantRespawn`에서 로비 복귀 보장 · 탑 방 내부 복귀 좌표는 기본 로비로 폴백)** 입니다.

> **중요 정정**: 008-1 요청 문서 3번의 `10초 되돌리기(undo)`는 **로이 확정에 따라 제외**했습니다(문서 오기재).
> 대신 `Shift` 필수 발동 · 사전 검증(Dry-run) · 청크 TTL 캐시 · `ProtectionGuard` · 내구도 보호로 방어합니다.

---

## 0-00. 0.12.2 패치 요약 (0.12.1 → 0.12.2 — 빙월궁 화살 0개 수정 · 얼음 연발 레이캐스트 · Shift+좌클릭 표기 · 장판 파티클 · 진천 스킬명/사운드 · 에고 5종 밸런스 · 대장장이 GUI item_model · NPC/블록 개편 · config-version 17)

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

## 0-00. 0.12.1 패치 요약 (0.12.0 → 0.12.1 — 일일 퀘스트 SHA-256 날짜 시드 수정 · 슬롯 2 하루 1회 무료 리롤 · config-version 16)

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

## 0-00. 0.12.0 패치 요약 (0.11.0 → 0.12.0 — 5번째 에고 무기 [에고] 갓이터 · 대장장이 GUI 5종 · config-version 15)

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

## 0-00. 0.11.0 패치 요약 (0.10.3 → 0.11.0 — 에고 무기 4종 확장 · 강화 모루 제목 · 대장장이 GUI 54칸)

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

## 0-00. 0.10.3 패치 요약 (0.10.2 → 0.10.3 — [에고] 적염도 · 등급: 에고 · NPC Shift+우클릭)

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

## 0-00. 0.10.2 패치 요약 (0.10.1 → 0.10.2 — OP 숙련도 레벨 무시 · NPC 디바운스/진단 로그 · /roy 무기 계열 개별 조정)

**RoyCore 1.5.2**(상점 NPC 500ms 디바운스 + `[NPC-DEBUG]` 로그)와 함께 배포합니다. `config-version: 12`와 DB 스키마는 그대로입니다.

| 항목 | 내용 |
|---|---|
| OP 레벨 무시 — 기본 무기 스킬 | `player.isOp()`이면 무기 숙련도 레벨이 낮아도(Lv.1) 8종 스킬 모두 사용 가능. `SkillService.tryCast`, `SkillInputDispatcher.castChainSlot`, `SkillSelectionService.effectiveSlot/toggle`, `SkillHudService`(해금 표시) 전부 `!player.isOp() && level < unlock` 조건으로 통과합니다. 일반 유저의 해금(Lv.5/Lv.12) 제한은 그대로. |
| OP 레벨 무시 — 화염 에고 검 | `EgoService.allowUse`의 `required-sword-level`(Lv.20) 검사가 `player.isOp()`이면 통과(`LEVEL_LOW` 미발행). **타인 귀속 `NOT_OWNER` 규칙과 일반 유저 Lv.20 제한은 그대로 유지**하며, 미귀속 검의 OP 귀속·XP/레벨 데이터도 정상 동작합니다. |
| 대장장이 NPC 500ms 디바운스 + `[NPC-DEBUG]` | `EgoNpcService.REOPEN_DEBOUNCE_MS = 500` · `EgoNpcService.onQuit` 정리 · 콘솔 로그 `[NPC-DEBUG] ego event=... skipped=<cooldown\|offhand\|ok>` 1줄. `config.yml` `debug.npc-interact-log: false`로 끌 수 있습니다(기본 `true`, config-version 12 유지). |
| `/roy` 관리자 — 무기 계열 개별 조정 | `/roy → 관리자 메뉴 → 플레이어 관리`의 **0번 슬롯 `무기 계열 개별 조정`(GOLDEN_SWORD)** → 새 `ADMIN_WEAPON_INDIVIDUAL` 화면. 10 검 · 12 도끼·철퇴 · 14 활·석궁 · 16 창·삼지창 (18 뒤로 · 4 대상 머리). **좌클릭 +1 · Shift+클릭 +5 · 우클릭 Lv.20(최대)**, 다른 3계열은 그대로. `WeaponProficiencyService.addLevels(uuid, category, delta)` 추가. 기존 4계열 일괄 +1/+5/Lv.10/초기화 버튼(9·10·11·12)은 유지. 관리자(OP/`royrpg.admin`) 권한 검사 유지. |
| 자동 검증 | Paper 26.3 build 278 신규 서버 **117/117 PASS** — 비-OP Lv.1 잠김/LEVEL_LOW 거부 vs OP Lv.1 스킬 8종·에고 스킬·평타 통과, NOT_OWNER 유지, 계열별 레벨 조정/권한, 기존 일괄 버튼 회귀 포함 (RoyCore 1.5.2와 합산) |

## 0-00. 0.10.1 패치 요약 (0.10.0 → 0.10.1 — 대장장이 NPC: 무한의 탑 입장권 + OP 무료 테스트 4칸)

**RoyCore 1.5.1**(출석 상점 고정 NPC `/roycore shop setnpc` · 출석 상점 OP 무료 구매)과 함께 배포합니다. DB 스키마 변경은 없습니다.

| 항목 | 내용 |
|---|---|
| 대장장이 GUI 36칸 | `EgoNpcGui` 27 → **36칸**(4줄). 4 정보 · 11 에고 검 제작 · 15 각성석 교환(기존 유지) · **22 🎫 무한의 탑 입장권** · **28·30·32·34 OP 전용 테스트 4칸** · 35 닫기 |
| 🎫 무한의 탑 입장권 (모든 유저) | 클릭 시 `TowerItemFactory` 입장권 1장(PDC `roymc:tower_ticket`) 지급. 가격은 RoyCore `attendance.shop.items.tower_ticket.cost`(기본 30코인)를 그대로 따라가며, `AttendanceService`의 `getBalance/trySpendCoins/grantItemsSafely`를 그대로 사용(인벤 가득 차면 대기 보관함 · 실패 시 환불). 잔액 부족 안내 · 구매 완료 메시지. **OP(`player.isOp()`)** 는 코인 차감 없이 무료 1장 + lore/message에 **`[OP 무료 테스트]`**. GUI lore: 일반 유저 `가격: 30 코인 · 내 잔액: N 코인`, OP `[OP 무료 테스트] 무료 (코인 차감 없음)` |
| OP 전용 테스트 4칸 (`player.isOp()`만 표시) | 하단 줄 28 에고 재료 · 30 각성석 파편 · 32 각성석 · 34 화염 에고 검(미귀속). **클릭 1개 · Shift+클릭 5개**(검은 1자루). 코인·재료 차감 없음. non-OP에게는 회색 유리판(안 보임)으로 채우고, 강제 클릭 패킷이 와도 `handleClick`·`EgoService.grantOpTestItem`에서 `player.isOp()`를 다시 검증해 거부(`ego-op-only`). GUI lore `[OP 무료 테스트]` |
| 메시지 | `ego-ticket-bought` · `ego-ticket-bought-op` · `ego-ticket-insufficient` · `ego-ticket-failed` · `ego-ticket-failed-op` · `ego-ticket-unavailable` · `ego-op-given` · `ego-op-only` 추가 |
| `config-version` | **12** — 0.10.0(`config-version: 11`) 설정은 **`config-v0.10.0.bak.yml`**로 자동 백업 후 교체(DB 유지, 새 메시지만 추가) |
| 자동 검증 | Paper 26.3 build 278 신규 서버 **60/60 PASS**(RoyCore 1.5.1 + RoyRPG 0.10.1 + RoyVisual 0.1.0 + T101Test) · 1.5.0/0.10.0 승계 **8/8 PASS** · 예외 0건 · JDK 25 / Gradle 9.8.1 3모듈 클린 빌드 경고·에러 0건 (zip 미생성 · `roy-visual/` 무변경) |

## 0-00. 0.10.0 패치 요약 (0.9.2 → 0.10.0 — 화염 에고 무기 v1.0 · 대장장이 NPC · 강화 모루 · 탑 보상 확장)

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

## 0-00. 0.9.2 패치 요약 (0.9.1 → 0.9.2 — 무한의 탑 사망 리스폰 복귀 버그 수정)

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

## 0-00. 0.9.1 패치 요약 (0.9.0 → 0.9.1 — 농사 퀘스트 · 괭이 우클릭 수확)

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

## 0-00. 0.9.0 패치 요약 (0.8.0 → 0.9.0 — 무한의 탑 C-2 v1.0)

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

## 0-00. 0.8.0 패치 요약 (0.7.1 → 0.8.0 — Frontier Wave 이벤트 C-1)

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

## 0-0. 0.7.1 패치 요약 (0.7.0 → 0.7.1 — 무기 숙련도 XP Frontier 전용)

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

## 0. 0.7.0 변경 요약 (0.6.0 → 0.7.0 — 묶음 B: 정예 몬스터 + 현상수배 + 🧭 토벌 나침반)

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

## 0. 0.6.0 변경 요약 (0.5.1 → 0.6.0 — 묶음 A: 파티 + Frontier 동적 난이도)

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

## 0. 0.5.1 변경 요약 (0.5.0 → 0.5.1 — 빠른 UX 패치)

**/roy 달력·상점 뒤로가기 연결 + 우측 사이드바 항목별 ON/OFF 4토글 + 일일 퀘스트 2줄 통합** 패치입니다. RoyCore 1.4.1과 함께 배포합니다.

| 항목 | 내용 |
|---|---|
| `/roy` 뒤로가기 | `RoyMenu` MAIN에서 `RoyCore.openCalendar(player, () -> openMain(player))` / `openShop(player, () -> openMain(player))`로 호출 → 달력·상점 하단의 **`← 돌아가기`** 클릭 시 `/roy` MAIN 복귀 |
| 사이드바 항목 토글 4개 | `royrpg_player_settings`에 `sb_job`(보조직업)·`sb_skill`(스킬 모드)·`sb_coins`(출석 코인)·`sb_quests`(일일 퀘스트) 컬럼 추가(기본 `1`=ON). 기존 DB는 `PRAGMA table_info`로 빠진 컬럼만 `ALTER TABLE ADD COLUMN`(기존 행 무손실). `PlayerToggleService.SidebarItem`·`sidebarItemEnabled`·`toggleSidebarItem`·`anySidebarItemEnabled` |
| 사이드바 표시 | `SidebarHudService.buildLines` — 켜진 항목만 순서대로 `보조직업 → 스킬 모드 → 출석 코인 → 일일 퀘스트 2줄`. 전부 끄거나 사이드바 마스터 토글 OFF면 숨김(메인 스코어보드 복귀). 퀘스트 줄: 진행 중 `사냥 5/12` · 달성 `사냥 완료! 게시판` · 수령 `사냥 수령 완료`(짧은 이름: 사냥·광석·벌목·낚시·농사, 24자 이내) |
| 내 설정 GUI | 기존 3토글(10 스킬 모드 · 12 사이드바 전체 · 14 XP 보스바) 유지 + **19 보조직업 · 20 스킬 모드 · 24 출석 코인 · 25 일일 퀘스트**(LIME_DYE/GRAY_DYE, 22 뒤로가기 기준 좌우 대칭). 클릭 즉시 DB 저장 + 사이드바 즉시 갱신 |
| `config-version` | **6 유지**(새 설정 키 없음 — DB 컬럼만 자동 마이그레이션, 0.5.0 config 그대로 사용) |

---

## 0-A. 0.5.0 변경 요약 (0.4.0 → 0.5.0)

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

## 0-A. 0.4.0 변경 요약 (0.3.0 → 0.4.0)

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

## 0. 0.3.0 변경 요약 (0.2.1 → 0.3.0)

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

## 0-A. 0.2.1 변경 요약 (0.2.0 → 0.2.1)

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

## 0-B. 0.2.0 변경 요약 (1차 실전 테스트 피드백 반영)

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

## 1. 구현 범위 (0.1.0 + 0.2.0 + 0.2.1 + 0.3.0)

### 1-1. 기본 스킬 8종 — 4계열 × 2

| 계열 | 1번 스킬 (Lv.5 해금) | 2번 스킬 (Lv.12 해금) |
|---|---|---|
| 검 | **검기** — 전방 4블록 부채꼴 참격(공격력 80%, 벽 차단), 쿨 10초 | **발도** — 전방 대시 + 원호 베기, 쿨 18초, 보호 구역 대시 거리 30% |
| 도끼·철퇴 | **분쇄 일격** — 방어력 무시 한 방(인챈트 보호는 적용), 쿨 16초 | **대지 강타** — 반경 4 넉백+둔화, 보호 구역 비활성, 쿨 18초 |
| 활·석궁 | **꿰뚫는 일격** — 다음 1발 관통 4 + 피해 ×1.5, 쿨 14초 | **후방 사격** — 뒤로 도약 + 조준 방향 즉발 화살(석궁은 장전 화살 소모), 착지 후 3초 신속, 쿨 25초 |
| 창·삼지창 | **속박 찌르기** — 다음 적중 시 2.5초 이동 봉인(`MOVEMENT_SPEED` transient `-1.0 ADD_SCALAR`), 보스·비행은 둔화만, PvP 1초, 대상 내부 쿨 6초, 3.5블록 이상 적중 +0.5초, 쿨 14초 | **회오리** — 주변 밀어내기 넉백 + 속박 해제, 쿨 18초 |

- 입력: 위 0-1 참고. 발동 성공·차단 시에만 이벤트를 취소합니다(무기 아님·미해금은 바닐라 동작 통과). 디바운스 기본 175ms(발동), 전환 150ms.
- 차징 중(`isHandRaised`) 우클릭, 인벤토리 GUI 열림, 탈것, 스펙테이터/사망 시 무시합니다.
- 무기 숙련도 4계열 Lv.1~20: 필요 XP `round(100 × Lv^1.5)`, 처치 + 준 피해 비례, 같은 종 연속 처치 감쇠.

### 1-2. 무기 특수 인챈트 6종

| 인챈트 | 부여 | 효과 |
|---|---|---|
| 흡혈 | 검·도끼(철퇴 제외) | 타격당 +1 HP 회복, 내부 쿨 1초 |
| 번개 일격 | 검·도끼(철퇴 제외) | 20% 확률 `strikeLightningEffect`(피해 없음), 내부 쿨 3초, 스킬 피해 시 확률 절반 |
| 승천 | 철퇴 | 1틱 지연으로 대상 띄움(velocity 1.2) + 낙하 피해, 보스·Warden·길들인 동물·주민·이름표·플레이어 제외, 대상당 내부 쿨 3초, 천장 체크 |
| 표식 | 활·석궁 | 맞힌 대상 발광(전원 공유) + 받는 피해 +10%, 8초 |
| 냉기 화살 | 활 | 착탄 지점 둔화 장판(`AreaEffectCloud`, 반경 2.5 · 5초 · 둔화 2초), 보호 구역 비활성 |
| 견인 | 창(삼지창 제외) | 앞쪽 **2.6블록(0.2.1 A안)** 목표점으로 1틱 지연 끌어당김(2.85블록 이내면 밀어내지 않음, Y 보정 0.30), 보스·비행·중량(노크백 저항 ≥0.8) 제외, PvP 기본 제외 |

### 1-3. 방어구 특수 인챈트 4종

| 부위 | 인챈트 | 효과 |
|---|---|---|
| 투구 | 야간 투시 | 블록 밝기 < 7일 때만 야간 투시(파티클·아이콘 숨김) |
| 흉갑 | 생명력 | 최대 체력 +4 (+2하트) transient 모디파이어 |
| 바지 | 도약 | `JUMP_STRENGTH` +0.05 |
| 신발 | 신속 | 이동 속도 +8%, 피격 후 5초 비활성 |

- 특수 인챈트 북: **`ENCHANTED_BOOK`** + 인챈트 글로우 + PDC(`royrpg:skill_book`). 0.1.0의 `BOOK` 북도 호환. 모루에서 장비 + 책 합성(1회용 소모, XP 비용 0).
- 중복 불가 / 발동형(번개 일격·승천·표식·냉기 화살·견인) 아이템당 최대 2개 / 아이템당 특수 인챈트 총 4개 / 계열 제한을 모루에서 검사.
- 장비의 특수 인챈트는 PDC(`royrpg:enchants`)와 로어에 기록됩니다.

### 1-4. 보조직업 4종 (Lv.1~10, 순차 마스터리)

| 직업 (도구) | Lv.3 | Lv.5 | Lv.8 | Lv.10 (마스터) |
|---|---|---|---|---|
| **벌목꾼** (도끼) | 원목 드롭 +15% | **Chop Tree**(Shift+도끼, 최대 64칸) | 자동 묘목 심기(편의) | 2×2 거대 나무(최대 128칸) + 사과·막대기 보너스 |
| **광부** (곡괭이) | 석탄·구리·철 속도↑ + XP 50% | **광맥 연쇄**(Shift+곡괭이, 같은 광물 최대 12칸) | 행운 시너지(추가 드롭 1개 캡) | **탐지 펄스**(Shift+우클릭, 반경 8, 유무+대략 방향, 쿨 18초) |
| **발굴가** (삽) | 흙·모래·자갈 속도↑ | 보물 발굴(비경제 위주) | **3×3 범위 파기**(Shift+삽) | 희귀 고고학·장식 테이블(도자기 파편·칭호 토큰·코인 주머니) |
| **낚시꾼** (낚싯대) | 입질 단축 | 이중 입질 20% | 보물 확률 +10% | 희귀 어획(비경제 우선 + 코인 일일 캡) |

- **XP 곡선**: 다음 레벨 필요 XP `round10(80 × Lv^1.4)` → Lv.1→2 80, Lv.4→5 560, Lv.9→10 1730 (누적 약 7,200).
- **마스터리 이원화**: 편의 패시브(자동 묘목, 탐지 펄스, 입질 단축, 발굴 속도↑)는 Lv.10 마스터 후 영구 유지, 생산·범위 액티브(드롭 보너스, Chop Tree, 광맥, 3×3, 행운, 보물, 이중 입질 등)는 현재 활성 직업일 때만.
- **범위 채집 공통**: `Shift`를 누를 때만 발동, 실제 캔 칸수만큼 내구도 수동 소모(내구도 1 남으면 중단), 보호 구역 비활성, 설치 블록(TTL 캐시)은 XP 0·파괴 제외.
- **직업 전환**: 첫 선택 무료, 이후 비전투(피격·공격 후 10초) + 쿨타임 15분(config). `/job choose <직업>` / `/job switch <직업>`.
- **코인 상한**: 보조직업 희귀 보상 코인은 Asia/Seoul 날짜 기준 일일 5코인 하드 캡(`royrpg_daily_coins`).

### 1-5. 미구현(2차 보류) — 문서 명시

- 007 2차 보류 **10종**: 빙결, 검기 증폭, 파쇄, 화염폭, 급소, 보호막, 허기 절약, 2단 점프, 착지 충격파, 경보.
- **자동 제련**, **자석** 도구 인챈트.
- 추가 직업(농부·요리사·사냥꾼 등).
- **10초 되돌리기(undo)** — 구현하지 않음(확정 제외).
- `placed_blocks` DB 영구 저장 전환 검토(현재는 청크 인메모리 TTL 캐시).

---

## 2. 설치 · 빌드

```bash
# 저장소 루트(RoyMC)에서
./gradlew clean build            # roy-core + roy-rpg
# 결과: roy-core/build/libs/RoyCore-1.4.2.jar, roy-rpg/build/libs/RoyRPG-0.8.0.jar
```

- 요구: **JDK 25**, Paper **26.3** (build 278 검증), `RoyCore 1.4.1` 동반 설치(`plugin.yml` `depend: [RoyCore]`).
- 서버 `plugins/`에 `RoyCore-1.4.2.jar` + `RoyRPG-0.8.0.jar`를 함께 넣고 재시작합니다.
- `roy-core/src/main/resources/config.yml`의 `attendance.shop.skill_book_example`은 `enabled: true`, `cost: 60`으로 기본 제공됩니다. **기존 서버**는 `plugins/RoyCore/config.yml`에서 해당 항목의 `enabled`를 `true`로 바꾸고 `action: "royrpg:skill_book"`을 유지하면 됩니다(이 상점에서 지급되는 북은 0.2.0부터 `ENCHANTED_BOOK` 아이콘).

---

## 3. 명령어 · 권한

| 명령어 | 설명 |
|---|---|
| `/royrpg status` (또는 `/royrpg`) | 무기 숙련도 4계열·보조직업·장착 특수 인챈트 상태 |
| `/royrpg skill` | `/royrpg status`와 동일 (`/royrpg skill swap`은 전환) |
| `/royrpg swap` | **0.2.0** 손에 든 무기의 선택 스킬 슬롯 1↔2 전환 (direct 모드용으로 유지) |
| `/royrpg toggle` | **0.2.1** F 커맨드 체인 스킬 모드 ON/OFF (`f_chain` 모드 전용) |
| `/royrpg info` | 버전·구현 범위·DB 테이블·캐시 상태 |
| `/royrpg reload` | config 재로드 + HUD 갱신 주기 재적용 (admin) |
| `/royrpg givebook <플레이어> <인챈트id\|이름> [수량]` | 특수 인챈트 북 지급 (admin). 수량만큼 ENCHANTED_BOOK 단품 지급 |
| `/royrpg xp <플레이어> <weapon\|job> <계열\|직업> <수치>` | XP 지급 (admin) |
| `/royrpg setlevel <플레이어> <weapon\|job> <계열\|직업> <레벨>` | 레벨 설정 (admin) — 스킬 해금 테스트에 사용 |
| **`/royrpg reset <플레이어> [weapons\|jobs\|all\|full]`** | **0.4.0** 관리자 플레이어 초기화(기본 `all`). `full` = RoyCore 출석·코인 + RoyRPG 전체 원샷 리셋. 인벤토리 아이템은 유지 (admin) |
| **`/roy`** (별칭 `/roygui`, `/roymenu`, `/roy admin`) | **0.4.0** 통합 GUI 허브 — 출석 달력/상점·숙련도/스킬·보조직업(농부 포함)·내 설정·관리자 메뉴 · **0.5.0**: `📜 일일 퀘스트` 진행 현황(보상 수령은 독서대 전용 안내) · **0.6.0**: MAIN 16번 `🤝 파티` GUI · 내 설정 21번 `파티원` 토글 · 관리자 토글 16번 `동적 난이도(Frontier)` · **0.7.0**: 미달성 `ELITE_HUNT`(정예 토벌) 클릭 시 현상수배 시작(토벌 나침반 지급) · 관리자 토글 17번 `정예 몹 스폰(Frontier)` |
| **`/party`** (별칭 `/p`, 탭 완성) | **0.6.0** 파티 — `create` · `invite [플레이어]`(60초) · `accept` · `deny` · `leave` · `kick [플레이어]`(리더만) · `disband`(리더만) · `info` · `chat [메시지]` |
| `/job status` | 보조직업 상태 |
| `/job list` | 직업별 해금 목록 |
| `/job choose <벌목꾼\|광부\|발굴가\|낚시꾼\|농부>` / `/job switch <직업>` | 직업 선택·전환 |

- 권한: `royrpg.use`(기본 true), `royrpg.admin`(기본 op).
- 인챈트 id: `lifesteal`, `lightning`, `ascend`, `mark`, `frost_arrow`, `pull`, `night_vision`, `health`, `jump`, `speed`.
- 무기 계열 id: `sword`, `axe_mace`, `bow_crossbow`, `spear_trident`. 직업 id: `lumberjack`, `miner`, `excavator`, `fisher`, **`farmer`**(0.4.0).

---

## 4. config 핵심 키 (`roy-rpg/config.yml`, `config-version: 9`)

| 키 | 기본값 | 의미 |
|---|---|---|
| `protection.safe-radius` | 16.0 | 마을 중심·목적지 반경 보호 구역 (0.5.0부터 RoyCore 등록 마을 반경도 함께 적용) |
| **`party.persist`** | `true` | **0.6.0** 파티 DB 저장(재시작·재접속 유지). false면 파티를 저장하지 않고 기동 시 정리 |
| **`party.max-size`** | `4` | **0.6.0** 파티 최대 인원(1~8) |
| **`party.friendly-fire`** | `false` | **0.6.0** 같은 파티원 피해 허용 여부 (false=팀킬 방지) |
| **`party.share-radius`** | `48.0` | **0.6.0** 처치 XP·HUNT 퀘스트 공유 반경(블록) |
| **`party.require-hit`** | `true` | **0.6.0** 그 몹을 1대 이상 때린 파티원에게만 처치 XP 공유(1타 인정) |
| **`party.invite-expire-seconds`** | `60` | **0.6.0** 파티 초대 만료(초) |
| **`party.share-hunt-quest`** | `true` | **0.6.0** 같은 월드(Frontier) + 반경 이내 파티원의 HUNT 퀘스트 합산 |
| **`party.share-gather-quest`** | `false` | **0.6.0** 채집/농사 퀘스트 진행도 공유(추후 옵션) |
| **`party.xp-multipliers."1"~"4"`** | 1.0 / 0.75 / 0.65 / 0.55 | **0.6.0** 적격 공유 인원(처치자 포함) 기준 처치 XP 배율 |
| **`scaling.enabled`** | `true` | **0.6.0** Frontier 전용 동적 몬스터 난이도 ON/OFF |
| **`scaling.search-radius`** | `64.0` | **0.6.0** 기준 플레이어 탐색 반경 |
| **`scaling.spawn-reasons`** | `NATURAL, SPAWNER, REINFORCEMENTS` | **0.6.0** 스케일링을 적용할 CreatureSpawnEvent 사유 |
| **`scaling.max-hp-multiplier` / `max-atk-multiplier`** | `2.5` / `1.8` | **0.6.0** HP·공격력 배율 상한 |
| **`scaling.weapon-hp-factor` / `gear-hp-factor` / `weapon-atk-factor` / `gear-atk-factor`** | 0.08 / 0.12 / 0.04 / 0.06 | **0.6.0** 스케일 공식 계수 |
| **`scaling.xp-bonus-factor` / `max-xp-multiplier`** | 0.5 / 1.8 | **0.6.0** 처치 XP 보너스 계수·상한 |
| **`scaling.show-name-min-scale` / `name-visible` / `name-format` / `level-per-scale`** | 1.25 / false / `Lv.{level} {mob}` / 4.0 | **0.6.0** 이름표 표시 기준·형식·레벨 환산 |
| **`scaling.gear-score.{max,special-enchant-score,vanilla-enchant-per-level,armor.*,weapon-tier.*}`** | 10.0 / 0.5 / 0.1 / 다이아 1·네더라이트 2 등 | **0.6.0** 장비 점수(0~10) |
| **`scaling.mob-names.*`** | 좀비·해골·크리퍼 등 16종 | **0.6.0** 이름표용 몹 한글 이름(없으면 기본 이름) |
| **`sidebar.party-format` / `party-other-world` / `party-offline` / `party-name-max-length`** | 표 참조 | **0.6.0** 사이드바 파티원 줄 형식 (`{name}`, `{hp}`, `{dist}`) |
| **`special.enabled`** | `true` | **0.7.0** 정예 몬스터(ELITE/BOSS · 역할 5종 · 속성 4종) 마스터 ON/OFF — Frontier 전용 |
| **`special.wild-enabled`** | `true` | **0.7.0** B안 Frontier 야생 자연 스폰 정예 승격 ON/OFF (관리자 토글 17번) |
| **`special.wild-spawn-chance`** | `0.04` | **0.7.0** NATURAL 적대 몹 정예 승격 확률(4%) |
| **`special.wild-spawn-reasons`** | `[NATURAL]` | **0.7.0** 승격을 허용할 CreatureSpawnEvent 사유 |
| **`special.wild-cap-radius` / `wild-cap-count`** | `64.0` / `2` | **0.7.0** 반경 64m 안 정예 2마리 이상이면 승격 스킵 |
| **`special.name-visible` / `name-format`** | `true` / `[{tier}] {element} {role} {mob}` | **0.7.0** 이름표 `[정예] 화염 돌격병 좀비` · `customNameVisible` |
| **`special.max-total-hp-multiplier`** | `3.0` | **0.7.0** 등급 배율 × 동적 난이도 합산 총 HP 상한 |
| **`special.elite.{scale,hp-multiplier,atk-multiplier,xp-multiplier,coin-min,coin-max}`** | 1.15 / 1.5 / 1.25 / 2.0 / 1 / 2 | **0.7.0** ELITE 등급 배율·처치 XP·출석 코인 |
| **`special.boss.{scale,hp-multiplier,atk-multiplier,xp-multiplier}`** | 1.40 / 3.0 / 1.5 / 3.0 | **0.7.0** BOSS 등급 배율(`createBoss`) |
| **`special.max-daily-coins`** | `6` | **0.7.0** 정예 처치 출석 코인 일일 캡(보조직업 캡과 분리 · `royrpg_special_coins`) |
| **`special.aura-interval-ticks` / `aura-near-radius` / `aura-particle-count`** | 20 / 32.0 / 2 | **0.7.0** 경량 오라 파티클(근접 플레이어가 있을 때만) |
| **`special.roles.charger.{speed-bonus,attack-knockback,on-hit-knockback}`** | 0.25 / 0.6 / 1.1 | **0.7.0** 돌격병 이속·공격 넉백·적중 추가 넉백 |
| **`special.roles.sniper.projectile-damage-multiplier`** | 1.25 | **0.7.0** 저격수 화살 피해 배율 |
| **`special.roles.bomber.{health-threshold,explosion-power}`** | 0.25 / 2.0 | **0.7.0** 자폭형 체력 임계·폭발 세기(블록 파괴 없음) |
| **`special.roles.summoner.{health-threshold,summon-count,minion-type,minion-scale,minion-hp-multiplier,max-nearby-summoned,summon-radius}`** | 0.5 / 2 / ZOMBIE / 0.8 / 0.5 / 6 / 16.0 | **0.7.0** 소환사 미니 몹 소환·상한 보호 |
| **`special.roles.armored.{armor-bonus,damage-reduction}`** | 6.0 / 0.20 | **0.7.0** 철갑형 방어력·피해 감소(파쇄 도끼가 무시) |
| **`special.elements.fire/frost/poison/iron.*`** | fire 40틱 · frost 40틱 amp 1 · poison 60틱 amp 0 · iron kb 0.4/armor 4.0 | **0.7.0** 속성 근접 효과 |
| **`special.bonus-drops.<MATERIAL>.{chance,min,max}`** | IRON_INGOT 0.5(1~2) · GOLD_INGOT 0.35(1) · LAPIS_LAZULI 0.3(1~3) | **0.7.0** 정예 처치 보너스 드롭 |
| **`bounty.enabled`** | `true` | **0.7.0** 현상수배(ELITE_HUNT · 토벌 나침반) 활성화 |
| **`bounty.min-distance` / `max-distance`** | 120.0 / 250.0 | **0.7.0** 현상수배 소환 거리(블록) |
| **`bounty.spawn-attempts`** | 24 | **0.7.0** 안전 지형 탐색 시도 횟수 |
| **`bounty.compass-name`** | `<aqua><bold>🧭 토벌 나침반</bold></aqua>` | **0.7.0** 나침반 이름 |
| **`bounty.actionbar-interval-ticks`** | 15 | **0.7.0** 나침반 액션바 갱신 주기 |
| **`bounty.actionbar-format` / `actionbar-other-world-format` / `actionbar-missing-format`** | 표 참조 | **0.7.0** `🧭 [정예] {label} · {direction} {distance}m` / `· {world}` / `대상 사라짐` |
| **`bounty.glow-radius`** | 30.0 | **0.7.0** 대상 발광 + 근처 알림 반경 |
| **`bounty.retrack-cooldown-seconds`** | 60 | **0.7.0** 나침반 우클릭 재추적 쿨타임 |
| **`quests.daily.elite-bounty-chance`** | `0.40` | **0.7.0** 슬롯 2에 ELITE_HUNT가 포함될 확률(40%) |
| **`quests.daily.elite_hunt.{target-name,min-goal,max-goal,min-reward,max-reward}`** | 정예 몬스터, 1~1, 5~7 | **0.7.0** 현상수배 정예 토벌 목표·보상 |
| **`quests.enabled`** | `true` | **0.5.0** 일일 퀘스트 활성화 |
| **`quests.daily.reset-hour`** | `5` | **0.5.0** 하루 경계 시각(KST, 0~23) — 05:00 KST |
| **`quests.daily.hunt.{target-name,mobs,min-goal,max-goal,min-reward,max-reward}`** | `적대 몬스터`, 10종, 8~15, 3~5 | **0.5.0** 슬롯 1 사냥(고정, Frontier 전용) |
| **`quests.daily.mining.*`** | 광석 19종, 10~20, 3~4 | **0.5.0** 슬롯 2 채집(광석, Frontier 전용) |
| **`quests.daily.lumber.*`** | 원목, 12~24, 3~4 | **0.5.0** 슬롯 2 채집(원목, Frontier 전용) |
| **`quests.daily.fishing.*`** | 물고기, 5~10, 3~5 | **0.5.0** 슬롯 2 채집(낚시, Frontier 전용) |
| **`quests.daily.farming.*`** | 다 자란 작물, 10~20, 3~4 | **0.5.0** 슬롯 2 농사(분리 월드 제외 전 허용 월드) |
| `placed-block-cache.ttl-minutes` | 240 | 설치 블록 TTL 캐시 만료(분) |
| `weapon.max-level` / `xp-per-damage` / `xp-per-kill` | 20 / 0.25 / 12 | 무기 숙련도 |
| **`weapon.frontier-only-xp`** | `true` | **0.7.1** `true`면 Frontier 월드에서만 무기 숙련도 XP 획득(Homestead·Haven·분리 월드 0) · `false`면 0.7.0 동작(분리 월드 제외 전 월드) |
| `skills.unlock-skill1-level` / `unlock-skill2-level` | 5 / 12 | 스킬 해금 레벨 |
| **`skills.input-mode`** | `"f_chain"` | **0.2.1** 스킬 입력 방식 — `f_chain`(기본, F 커맨드 체인) / `direct`(0.2.0 B안) |
| **`skills.f-chain.toggle-double-tap-ms`** / **`window-ms`** / **`default-enabled`** | 600 / 2000 / **false** | **0.2.1** Shift+F 두 번 간격 · F 대기 시간 · **0.7.0** 최초 접속(DB 저장값 없음) 스킬 모드 초기값은 **OFF(`false`)** — 이후에는 플레이어별 마지막 저장값(`royrpg_player_settings.skill_mode`)을 따름 |
| **`skills.f-chain.arm-sound` / `toggle-sound` / `cancel-sound` + `volume`/`*pitch`** | `BLOCK_NOTE_BLOCK_HAT` / `BLOCK_NOTE_BLOCK_PLING` / `BLOCK_NOTE_BLOCK_BASS`, 0.8, 1.2/1.4/0.8/0.8 | **0.2.1** F 체인 짧은 효과음 (빈 문자열=무음) |
| **`skills.f-chain.format-off` / `format-on` / `format-armed`** | 표 0-1 참조 | **0.2.1** F 체인 HUD 형식 (`{first}`,`{second}`,`{third}`,`{category}`,`{seconds}`) |
| **`skills.inputs.melee.cast` / `.switch`** | `RIGHT_CLICK` / `SHIFT_RIGHT_CLICK` | **0.2.0** (direct 모드) 근접(검·도끼·철퇴) 입력 |
| **`skills.inputs.ranged.cast` / `.switch`** | `LEFT_CLICK` / `SHIFT_RIGHT_CLICK` | **0.2.0** (direct 모드) 원거리·조준(활·석궁·삼지창) 입력 |
| **`skills.block-interaction-guard`** | `true` | **0.2.0** 상호작용 블록 우클릭은 바닐라 통과 |
| `skills.debounce-ms` / **`switch-debounce-ms`** | 175 / 150 | 발동·전환 디바운스 |
| **`skills.hud.actionbar-enabled`** / **`refresh-ticks`** / **`message-hold-ticks`** | true / 10 / 30 | **0.2.0** 스킬 HUD 액션바 |
| **`skills.hud.format-ready` / `format-cooldown` / `format-locked`** | 표 참조 | **0.2.0** HUD MiniMessage 형식 (`{skill}`,`{other}`,`{seconds}`,`{key}`,`{category}`,`{level}`,`{unlock}`) |
| **`skills.hud.switch-sound` / `switch-particle`** | true / true | **0.2.0** 전환 피드백 |
| `skills.cooldowns-seconds.*` | 표 참조 | 8종 스킬 쿨타임 |
| `enchants.max-trigger-per-item` / `max-total-per-item` | 2 / 4 | 인챈트 개수 상한 |
| `enchants.<id>.*` | | 각 인챈트 수치 |
| **`enchants.ascend.velocity`** | **1.2** (0.1.0: 0.9) | **0.2.0** 승천 상승 속도 |
| **`enchants.pull.target-distance` / `guard-margin` / `y-lift` / `speed`** | **2.6** / 0.25 / 0.30 / 0.9 | **0.2.1 A안** 견인 목표 거리(0.2.0: 1.8)·가까울 때 미작동 여유(2.85 이내)·Y 보정·속도 (`min-distance`/`max-distance` 삭제) |
| `jobs.xp-curve-base` / `xp-curve-exponent` / `xp-round-to` | 80 / 1.4 / 10 | 보조직업 XP 곡선 |
| `jobs.switch-cooldown-minutes` / `switch-combat-lock-seconds` | 15 / 10 | 직업 전환 제약 |
| `jobs.daily-coin-cap` | 5 | 보조직업 코인 일일 캡 |
| `jobs.lumberjack.*` / `miner.*` / `excavator.*` / `fisher.*` | | 직업별 범위·확률·쿨타임 |
| `skill-book-shop.enchant` / `pool` | `random` / 1차 10종 | 출석 상점 `royrpg:skill_book` 지급 대상 |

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

---

## 5. SQLite 테이블 (`roycore.db`, `royrpg_` 접두사)

| 테이블 | 내용 |
|---|---|
| `royrpg_weapon_proficiency` | `(player_uuid, category)` → `level`, `xp`, `updated_at` |
| `royrpg_jobs` | `(player_uuid, job)` → `level`, `xp`, `mastered`, `updated_at` |
| `royrpg_player_job` | `player_uuid` → `active_job`, `last_switch_at` |
| `royrpg_daily_coins` | `(player_uuid, day)` → `coins` (Asia/Seoul 날짜 기준) |
| **`royrpg_player_settings`** | **0.4.0** `player_uuid` → `sidebar`, `xp_bar`(1=ON), `updated_at` — 개인별 UI 토글 |
| **`royrpg_daily_quests`** | **0.5.0** `(uuid, quest_day, slot)` PK → `quest_type`, `target_id`, `target_name`, `goal`, `progress`(기본 0), `reward`, `claimed`(기본 0). 하루 2개(슬롯 1 사냥 고정, 슬롯 2 채집/농사 랜덤), `quest_day`는 05:00 KST 경계 날짜 키(`YYYY-MM-DD`) |
| **`royrpg_parties`** | **0.6.0** `party_id` PK → `leader_uuid`, `created_at` (파티 `party.persist: true`일 때 유지) |
| **`royrpg_party_members`** | **0.6.0** `party_id`, `uuid` PK, `joined_at` — 한 플레이어는 파티 1개에만 속함 |
| **`royrpg_bounties`** | **0.7.0** `uuid` PK → `quest_day`, `mob_uuid`, `world`, `x`, `y`, `z`, `label`, `active` — 플레이어별 활성 현상수배 1건(재시작·재접속 유지) |
| **`royrpg_special_coins`** | **0.7.0** `(player_uuid, day)` PK → `coins` — 정예 처치 출석 코인 일일 캡(`special.max-daily-coins: 6`, 보조직업 캡과 분리) |

> `royrpg_player_settings`는 0.4.0의 `sidebar`·`xp_bar`에 0.5.1 `sb_job`·`sb_skill`·`sb_coins`·`sb_quests`, 0.6.0 `sb_party`까지 자동 컬럼 마이그레이션(`PRAGMA table_info` + `ALTER TABLE ADD COLUMN ... DEFAULT 1`)을 거치고, **0.7.0** `skill_mode`(스킬 모드 마지막 저장값, `DEFAULT 0`=OFF)가 추가됩니다 — 기존 행은 그대로 유지.

- RoyCore의 `DatabaseManager` 연결을 공유합니다. 무기 숙련도 XP는 30초마다 묶어서 저장하고, 종료·퇴장 시 즉시 저장합니다.
- 0.2.0·0.2.1에서 DB 스키마 변경은 없습니다. 선택 스킬 슬롯·F 체인 스킬 모드/대기 상태는 메모리 상태입니다(재접속 시 선택 슬롯 `FIRST`, 스킬 모드는 `skills.f-chain.default-enabled`).

---

## 6. 구현 메모

- 속박은 `Attribute.MOVEMENT_SPEED` transient 모디파이어(`royrpg:root`, `ADD_SCALAR -1.0`)입니다. `setAI(false)`는 사용하지 않습니다. 재시작·청크 언로드 시 자동 해제되며, 사망·제거·텔레포트·회오리·플러그인 종료 시 명시적으로 해제합니다.
- 후방 사격 화살은 `launchProjectile`로 생성하므로 화살 PDC(`royrpg:shot_kind`, `royrpg:shot_enchants`)에 인챈트를 실어 `ProjectileHitEvent`에서 판정합니다. 픽업은 `PickupStatus.DISALLOWED`, 무기는 `setWeapon(실제 무기)`로 기록합니다(석궁은 무기 아이템으로 구분).
- 표식의 발광은 Paper API 제약으로 전원 공유(`Entity#setGlowing`)이며 `enchants.mark-glow`로 끌 수 있습니다(끄면 피해 증가만 적용).
- 보호 구역은 RoyCore `PortalService.getReturnRegion()` + `getTownSpot()`/`getDestination()` 반경 + **(0.5.0) RoyCore `TownService.isInTownRadius()` 등록 마을 반경**입니다.
- (0.5.0) 일일 퀘스트 진행도는 인메모리 캐시 + dirty 플래그로 모았다가 완료·수령·퇴장 시 즉시, 그 외에는 30초 주기로 `royrpg_daily_quests`에 저장합니다. 보상 수령은 등록된 마을 게시판 독서대 GUI(`BoardHolder.fromBoard() == true`)에서만 가능하며 `claimed=0 → 1` 조건부 갱신으로 중복 수령을 막습니다.
- (0.5.0) 분리 월드(`RoyCore worlds.disabled`)에서는 스킬 발동·보조직업 XP/코인·무기 숙련도 XP·퀘스트 집계가 꺼집니다.
- (0.6.0) 파티 초대는 메모리에만 두고 60초 만료입니다. 파티 변경(생성·수락·탈퇴·추방·해산·리더 위임)은 즉시 DB에 반영되며, 종료 시에는 `party.persist: false`일 때만 남은 파티 기록을 정리합니다. 파티원 이름은 온라인 플레이어 → 파티 캐시 → 오프라인 프로필 → UUID 앞 8자 순으로 해석합니다.
- (0.6.0) 1타 인정 기록은 `Collections.synchronizedMap(new WeakHashMap<>())`로 몹 UUID → 타격자 UUID 집합을 유지하고, 몹 사망(`handleMobKill`) 때 `clearHits`로 정리합니다. 파티 처치 XP는 적격 공유 인원(처치자 포함)을 기준으로 `party.xp-multipliers`를 적용하고, 여기에 동적 난이도 XP 배율을 곱합니다.
- (0.6.0) 동적 난이도는 `CreatureSpawnEvent`(MONITOR, ignoreCancelled)에서 `Monster` + Frontier + 허용 스폰 사유 + PDC `roymc:mob_scale` 없음일 때만 적용합니다. 속성 모디파이어는 transient라 저장되지 않으며, 몹이 남아 있는 동안 유지됩니다. `MobScalingService.setPlayerSource`·`PartyService.setPlayerLookup`은 자동 검증용 조회 교체 훅입니다(기본값은 `world.getPlayers()` / `Bukkit.getPlayer`).
- (0.7.0) 정예 몹은 `CreatureSpawnEvent`(HIGHEST) 자연 승격과 `SpecialMobFactory` 공개 API(`spawnElite`·`createElite`·`createBoss`) 두 경로로만 만들어집니다. 등급·역할·속성 모두 `roymc:` PDC에 저장되어 청크 재로드·재시작 후에도 유지되고, 오라 추적은 `ChunkLoadEvent`에서 PDC를 보고 다시 등록합니다.
- (0.7.0) BOMBER·SUMMONER의 1회성 효과는 `EntityDamageEvent`(MONITOR)에서 `남은 체력 = 현재 체력 − 최종 피해`가 임계 이하일 때만 발동하고 `roymc:special_role_used`로 다시 발동하지 않습니다. 소환수는 `roymc:special_summon` 태그가 있어 정예 승격·재소환 대상이 아닙니다.
- (0.7.0) `MobScalingService`는 정예/보스의 등급 `ADD_SCALAR`와 겹치지 않게 동적 HP·ATK 몫을 `tier × (dyn − 1)`로 확장해 총 배율이 곱(tier × dyn)이 되게 합니다(총 HP 3.0x 상한, 보스는 동적 HP 1.0으로 고정). 정예/보스 이름표는 덮어쓰지 않습니다.
- (0.7.0) 현상수배 나침반 액션바는 `BountyService.tick()`(15틱)이 활성 현상수배가 있는 플레이어만 순회하며, 나침반을 주손/보조손에 들었을 때만 보냅니다. 로데스톤 좌표는 블록 좌표로 내림 저장(`CompassMeta` 제약)합니다.
- 승천·견인 속도는 `CombatImpulse.scheduleOneTickLater`로 1틱 뒤 적용합니다.
- 특수 인챈트 북의 PDC 키는 0.1.0과 동일한 `royrpg:skill_book`(STRING)이며, 아이콘만 `BOOK` → `ENCHANTED_BOOK`으로 바뀌었습니다.

---

## 7. 인게임 수동 테스트 체크리스트 (핵심)

### 0.9.2 무한의 탑 사망 리스폰 복귀

- [ ] 솔로로 탑 입장 → 몬스터에게 사망 → 사망 화면 **[리스폰]** 클릭 → 마을(로비)로 복귀 + `SURVIVAL` + 체력/허기 회복, 탑에 갇히지 않음
- [ ] 파티 2인으로 입장 → 1명 사망 시 관전(`SPECTATOR`) 유지 → 나머지도 사망(WIPE) → [리스폰] 클릭 시 두 명 모두 각자 로비 위치로 복귀
- [ ] 탑에서 `/royrpg tower leave` · 관리자 `/royrpg tower stop` · 서버 종료 시 살아 있는 참가자는 즉시 로비 복귀
- [ ] 사망 화면에서 그냥 접속 종료 후 다시 접속해도 로비로 정상 복귀(살아서 재접속이면 탑 예약이 남지 않음)
- [ ] 업데이트 후 확인: 기동 로그 `RoyRPG 활성화 완료 — 0.9.2`, `/royrpg info` 0.9.2 줄 표시, `config-version=10` 유지(백업 없음)

### 0.9.1 농사 퀘스트 · 괭이 우클릭 수확

- [ ] 슬롯 2가 `농사`인 상태에서 **맨손·검·곡괭이**로 다 자란 밀·당근 등을 좌클릭 수확 → `/roy → 📜 일일 퀘스트` 진행도 +1, 보조직업 `농부` XP는 0
- [ ] 완성 상태로 직접 설치한 작물(`BlockPlaceEvent` 30분 TTL)·미성숙 작물 수확은 진행도 0, `Arcade`·`Atelier`(분리 월드)에서도 0
- [ ] 괭이를 들고 다 자란 작물 **우클릭** → 1칸만 수확(주변 3×3 그대로), Lv.5면 같은 자리 자동 재파종, `농부` XP +6·퀘스트 +1, 내구도 1 감소. 미성숙 작물·빈 경작지는 우클릭해도 바닐라 그대로(취소 없음)
- [ ] 괭이 **Shift+우클릭**(농부 Lv.8) → 3×3 다 자란 작물만 수확·미성숙 보호·Lv.5 재파종, `per_crop`/`per_use` 내구도와 내구도 1 보호, 기존 **Shift+괭이 좌클릭** 3×3도 그대로
- [ ] **달콤한 열매 덤불** 우클릭 → 열매가 한 번만(2~3개) 드롭되고 바닐라 우클릭 수확과 중복되지 않음, 마을 보호 반경 안에서는 우클릭 수확 미개입(취소 없음)
- [ ] 업데이트 후 확인: 기동 로그 `RoyRPG 활성화 완료 — 0.9.1`, `/royrpg info` 0.9.1 줄 표시, `config-version=10` 유지(백업 없음)

### 0.7.1 무기 숙련도 XP Frontier 전용

- [ ] (0.7.1) `Frontier`에서 몹 타격·처치 시 무기 숙련도 XP가 오르고, `Homestead`·`Haven`·`Arcade`·`Atelier`에서는 타격·처치 모두 0 XP(사이드바·XP 보스바·레벨업 없음).
- [ ] (0.7.1) `weapon.frontier-only-xp: false`로 바꾸고 리로드하면 `Homestead`·`Haven`에서 다시 XP 획득(분리 월드는 계속 0).
- [ ] (0.7.1) 0.7.0 `config.yml`을 그대로 두고 0.7.1을 올리면 백업 없이 그대로 로드되고 Frontier 전용 제한이 기본 적용됩니다.

### 0.7.0 정예 몬스터 · 현상수배 · 🧭 토벌 나침반

- [ ] 업데이트 후 확인(0.6.0 → 0.7.0): 첫 기동 로그 `구버전(config-version=7) config.yml을 config-v0.6.0.bak.yml(으)로 백업...` + `RoyRPG 활성화 완료 — 0.7.0 (... 정예몹=true/야생승격true, 현상수배=true), config-version=8`, `roycore.db`에 `royrpg_bounties`·`royrpg_special_coins` 생성
- [ ] Frontier에서 자연 스폰 몹(좀비·해골 등)에 가끔 `[정예] 화염 돌격병 좀비`처럼 이름표·장비·오라 파티클이 붙고, HP가 1.5배·공격력 1.25배로 세며, 장비가 좋은 플레이어 옆에서는 총 HP 3.0배를 넘지 않음
- [ ] 같은 Frontier에서 반경 64m 안 정예가 2마리 있으면 그 주변 자연 스폰은 정예로 승격되지 않음 · `/roy → 관리자 → 핵심 설정 토글` 17번 `정예 몹 스폰(Frontier)` OFF → 자연 스폰 정예 없음(주석 유지 저장)
- [ ] **Homestead·Haven·Arcade**에서는 어떤 몹도 정예가 되지 않음(100% 바닐라 · 정예 관련 PDC/이름표/체력 변화 없음)
- [ ] 역할 확인: 돌격병이 빠르게 달려오고 칠 때 더 밀림 · 저격수(해골 등) 화살이 1.25배 아픔 · 자폭형은 HP 25% 이하에서 폭발하되 **주변 블록이 깨지지 않음** · 소환사는 HP 50% 이하에서 미니 몹 2마리(1회) · 철갑형은 단단하고 **파쇄 도끼**로 때리면 20% 감소가 무시됨
- [ ] 속성 확인: 화염 = 맞으면 2초 연소 · 빙결 = 2초 둔화 · 맹독 = 3초 독 · 철갑 = 밀리지 않고 단단함
- [ ] 정예 처치 시 처치 XP 2배 · 출석 코인 +1~2(하루 최대 6, 보조직업 코인 캡과 별개) · 철/금/청금석 보너스 드롭
- [ ] `/roy → 📜 일일 퀘스트` 슬롯 2에 `정예 토벌`(보상 5~7코인)이 40% 확률로 등장 → Frontier에서 클릭 시 `🧭 토벌 나침반` 지급 + 주변 120~250m 안전 지형에 전용 정예 1마리 소환(다른 월드에서 클릭하면 Frontier 안내)
- [ ] 나침반을 손에 들면 액션바 `🧭 [정예] 화염 좀비 · 북동쪽 142m` · 다른 월드에선 `🧭 [정예] 화염 좀비 · Frontier` · 30m 안에 들어가면 대상 발광 + `✦ 토벌 대상이 근처에 있습니다!`
- [ ] 전용 정예 또는 야생 정예를 처치하면 `ELITE_HUNT 1/1` 달성 → 나침반 자동 회수 → 마을 게시판에서 5~7코인 수령. 대상이 사라졌으면 나침반 우클릭으로 재추적(60초 쿨타임), 재접속·재시작 후에도 현상수배 유지
- [ ] `/royrpg reset <닉> full` 시 현상수배 행·나침반·대상 정리
- [ ] **스킬 모드 최초 OFF**: 새 플레이어로 처음 접속 → 액션바 `✦ 스킬 모드 OFF · Shift+F 2번으로 켜기`(F는 바닐라 손 바꾸기) → `Shift+F` 2번(또는 `/royrpg toggle`)으로 ON → 재접속·재시작 후에도 **마지막 저장값(ON)** 유지, 다시 OFF로 두고 재접속하면 OFF 유지 (`royrpg_player_settings.skill_mode` 0/1)
- [ ] **새 f_chain 매핑**: 스킬 모드 ON에서 `F` → 액션바 `▶ [좌] 검기 · [우] 발도 · [F] 보류 (2.0초)` → **좌클릭 = 1번 스킬**(검기/분쇄 등) · **우클릭 = 2번 스킬**(발도/대지 강타 등) · **F = 보류**(발동 없음, 짧은 `F→F 스킬은 아직 보류 중입니다` 안내 후 대기 해제). 대기 중 상자·문 우클릭은 바닐라 동작 유지
- [ ] **파티 초대 버튼**: `/roy → 🤝 파티` 빈자리 있을 때 21번 `[➕ 유저 초대]`(초록 염료) → 27칸 `🤝 파티 초대` 목록(본인·파티 중·오프라인 제외 온라인 유저 머리) → 머리 클릭 시 60초 초대 발송 + 결과 메시지, `[← 뒤로]`(22) → 파티 메뉴. 파티가 가득 차면(4/4) 초대 버튼 사라짐

### 0.6.0 파티 · Frontier 동적 난이도

- [ ] 업데이트 후 확인(0.5.1 → 0.6.0): 첫 기동 로그 `구버전(config-version=6) config.yml을 config-v0.5.1.bak.yml(으)로 백업...` + `RoyRPG 활성화 완료 — 0.6.0 (... 파티최대=4, 파티저장=true, 동적난이도=true), config-version=7`, `roycore.db`에 `royrpg_parties`·`royrpg_party_members` 생성 + `royrpg_player_settings.sb_party` 자동 추가(기존 행 유지)
- [ ] A가 `/party create` → B에게 `/party invite B` → B `/party accept`(60초 안) → 2/4. 60초 지나면 초대 만료 안내. 최대 4명에서 5번째 초대는 `파티 인원이 가득 찼습니다. (최대 4명)`
- [ ] 같은 파티원끼리 검·화살·스킬로 때려도 피해 0 + `같은 파티원에게는 피해를 줄 수 없습니다.` / `party.friendly-fire: true`로 바꾸면 피해 정상
- [ ] Frontier에서 A가 몹을 처치 → 1대 이상 때린 반경 48블록 내 파티원도 처치 XP 획득(2인 0.75배), 반경 밖·미타격·다른 월드는 제외, 같은 적대 몹 처치로 파티원의 HUNT 퀘스트도 +1
- [ ] `/roy → 내 설정` 21번 `파티원: ON/OFF` → 사이드바에 다른 팀원 최대 3명(같은 월드 `철수 ❤18 24m` · 다른 월드 `다른월드` · 오프라인 `오프라인`). `/roy` 16번 `🤝 파티` → 만들기/탈퇴/해산(리더만)/뒤로. 서버 재시작 후 파티 유지
- [ ] **Frontier에서만** 몹 스폰 시 체력·공격력 스케일(장비 좋을수록 증가, HP ≤ 2.5배 · ATK ≤ 1.8배), scale ≥ 1.25면 `Lv.N 좀비` 이름표(조준 시 표시), 처치 XP 보너스(예: scale 1.8 → 1.4배)
- [ ] **Homestead·Haven·Arcade**에서 같은 조건으로 몹을 스폰해도 체력 20·공격력 기본값 그대로(100% 바닐라, 이름표 없음)
- [ ] `/roy → 관리자 → 핵심 설정 토글` 16번 `동적 난이도(Frontier): ON/OFF` 클릭 → `config.yml`의 `scaling.enabled`만 바뀌고 주석 유지, 끄면 Frontier 몹도 바닐라
- [ ] 파티 중 기준 플레이어가 파티면 같은 반경 파티원 평균 레벨로 스케일(예: Lv.10 + Lv.2 → 평균 6, HP 1.48배)

### 0.5.0 일일 퀘스트 · 마을 게시판 독서대 · 월드 가드
- [ ] 업데이트 후 확인 (0.4.0 → 0.5.0): 첫 기동 로그에 `구버전(config-version=5) config.yml을 config-v0.4.0.bak.yml(으)로 백업...` + `RoyRPG 활성화 완료 — 0.5.0 (... 일일퀘스트=true), config-version=6` 확인. `roycore.db`에 `royrpg_daily_quests` 테이블 생성·기존 데이터 유지
- [ ] `Frontier`에서 적대 몹(Zombie/Skeleton/Creeper/Spider 등) 처치 → `/roy` → `📜 일일 퀘스트`에서 슬롯 1(사냥) 진행도 증가. `Homestead`·`Haven`·`Arcade`에서 같은 처치는 증가하지 않음
- [ ] 슬롯 2가 `채집 · 광석/벌목/낚시`면 **Frontier에서만** 진행도 증가(자연 광물·자연 원목·낚시 성공만, 플레이어가 설치한 블록은 제외), `농사`면 `Homestead`·`Frontier` 등 분리 월드 제외 전 허용 월드에서 다 자란 작물 수확 시 증가(덜 자란 작물·완성 설치 작물 제외)
- [ ] 목표 달성 순간: 코인이 **자동 지급되지 않고**, 액션바 `✦ 일일 퀘스트 달성! 마을 게시판(독서대)에서 보상을 받으세요.` + 효과음, 체크리스트 상태가 `[완료 가능]`으로 표시
- [ ] **등록되지 않은 일반 독서대** 우클릭 → 책이 열리거나 아무 일 없음(일일 퀘스트 GUI 안 열림)
- [ ] `/roycore town register`로 등록한 **마을 게시판 독서대** 우클릭 → 책이 열리지 않고 27칸 `📜 마을 게시판 · 오늘의 퀘스트` GUI 열림. `[완료 가능]` 퀘스트 클릭 → 출석 코인 지급 + 축하 효과음/액션바 + `[수령 완료]`로 변경
- [ ] 같은 퀘스트를 다시 클릭 → `이미 보상을 받은 퀘스트입니다.`만 나오고 **코인 중복 지급 없음**
- [ ] `/roy` → `📜 일일 퀘스트` 화면에서는 진행 현황만 보이고, 완료 퀘스트를 클릭해도 코인이 지급되지 않음(`보상 수령은 마을 게시판(등록된 독서대)에서만 가능합니다.` 안내만)
- [ ] `Arcade`·`Atelier`(worlds.disabled)에서 스킬 발동 차단(`이 월드에서는 사용할 수 없습니다.`), 보조직업 XP·코인·무기 숙련도 XP·퀘스트 집계 0
- [ ] 등록된 마을 반경 안에서 범위 스킬(Chop Tree·VeinMine·3×3 수확·회오리·대지 강타 등) 차단 확인
- [ ] `/royrpg reset <닉> full` 후 해당 플레이어 기록이 지워지고 다시 `/roy`를 열면 새 퀘스트 2개(진행도 0)가 재생성됨
- [ ] 같은 날 재접속·재시작 후에도 같은 2개 퀘스트 유지(진행도·수령 여부 포함), 다음 날 05:00 KST 이후 첫 접근 시 새 2개로 재생성

### 0.4.0 `/roy` GUI · 농부 · 초기화 · 가시성
- [ ] `/roy` → 27칸 통합 메뉴: 출석 달력/출석 상점 클릭 시 각각 RoyCore GUI가 바로 열림
- [ ] `보조직업 선택/전환` → 5개 직업(**농부** 포함) 아이콘, 현재 활성 표시, 클릭 즉시 선택/전환(쿨타임·전투락 중엔 안내 메시지)
- [ ] `내 설정` → 스킬 모드·사이드바·XP 보스바 클릭 토글(다시 열면 상태 아이콘 반영). 사이드바 끄면 우측 스코어보드 사라짐
- [ ] 권한자에게만 MAIN 우측 하단 `관리자 메뉴` 표시(일반 플레이어는 안 보임)
- [ ] 관리자 메뉴 → `플레이어 관리 & 초기화` → 플레이어 머리 → `+1/+5/Lv.10(최대)/초기화` 동작 확인 → `전체 초기화` → `[확인]` 시 코인·출석·무기·보조직업 모두 초기화되고 **인벤토리 아이템은 그대로**
- [ ] `특수 인챈트 북 20종 지급` → 아이콘 클릭 시 인벤에 1권 지급(이름·로어 확인)
- [ ] `핵심 설정 토글` → 각 버튼 클릭 시 안내 메시지 + `plugins/RoyRPG/config.yml` 값 변경(주석 유지) + 즉시 반영, `/royrpg reload`·`플러그인 리로드` 정상
- [ ] **농부**: `/job choose farmer` → 다 자란 밀·당근·감자·비트·네더 사마귀 수확 시 XP 6, Lv.3에서 확률 +1(액션바 "농부 수확 보너스!")
- [ ] 농부 Lv.5: 씨앗 없이 다 자란 작물 수확 → 같은 자리에 즉시 age 0 재파종, 드롭은 1개 줄어 있음(복사 없음)
- [ ] 농부 Lv.8: Shift+괭이로 3×3 수확 — 덜 자란 작물은 그대로, 내구도는 수확 칸수만큼 감소(`area-durability-mode: "per_use"`로 바꾸면 1회당 1), 내구도 1에서 멈춤
- [ ] 농부 Lv.10: 가끔 황금 당근/추가 씨앗/코인(일일 캡) 보상 + "희귀 발견!" 표시
- [ ] 벌목꾼 Lv.8: 인벤에 묘목 있으면 1개 소모해 심음 → 없으면 잎(빠른 나뭇잎 제거)에서 떨어진 첫 묘목을 밑둥에 자동 심기(묘목 드롭 1개 줄어듦) → 잎에서도 없을 때만 "묘목이 부족해…" 안내 1회
- [ ] XP를 얻으면 상단 보스바 `⛏ 광부 Lv.4 · 62% (+12 XP)` / `⚔ 검 Lv.5 · 34% (+15 XP)`가 3초간 뜨고 사라짐(액션바 스킬 HUD와 안 겹침)
- [ ] 레벨업 시 중앙 타이틀 `레벨 업!` / `{대상} Lv.{N} 달성! · [스킬] 해금` + 축하음 + 파티클(직업 Lv.10·무기 Lv.12는 더 화려한 소리)
- [ ] 우측 3줄 사이드바: `✦ RoyMC` / `보조직업: …` / `스킬 모드: ON|OFF|DIRECT` / `출석 코인: N` — 직업·코인 변경 시 1초 내 갱신, 재접속 후 개인 토글 유지
- [ ] `/royrpg reset <닉> weapons|jobs|all|full` 각각 동작, `full`은 출석·코인까지 초기화(달력 새 1일차)
- [ ] 업데이트 후 확인 (0.3.0 → 0.4.0): 첫 기동 로그에 `구버전(config-version=4) config.yml을 config-v0.3.0.bak.yml(으)로 백업...` + `RoyRPG 활성화 완료 — 0.4.0 (... 보조직업 5종...)` 확인


### 0.2.1 F 커맨드 체인 (기본값 `skills.input-mode: "f_chain"`)
- [ ] 검을 들면 액션바 `✦ 스킬 모드 ON · [F] 선택 | 검기 / 발도` (기본 `default-enabled: true`)
- [ ] **F** 한 번 → 손 바꾸기 대신 대기 진입: 차임음 + `▶ [F] 검기 · [좌] 발도 · [우] — (2.0초)` (초가 줄어듦)
- [ ] 대기 중 **F** → 검기 발동(쿨타임 10초, HUD에 `검기 (…초)` 표시) / 대기 중 **좌클릭** → 발도 대시 / 대기 중 **우클릭** → `3번 스킬 슬롯이 비어 있습니다.` + 낮은 실패음
- [ ] 대기 중 상자·문·작업대 우클릭 → 스킬을 소비하지 않고 상자·문이 정상 열림. 돌·허공 우클릭은 3번 빈 슬롯 안내
- [ ] 2초 동안 입력하지 않으면 안내 없이 액션바가 `✦ 스킬 모드 ON …`로 돌아가고, 이후 좌클릭은 일반 공격·블록 파괴
- [ ] **Shift+F 두 번**(빠르게) → `✦ 스킬 모드 OFF`, 낮은 음 / 다시 두 번 → ON, 높은 음. 한 번만 누르면 `Shift+F 한 번 더 → OFF/ON` 힌트만
- [ ] 스킬 모드 OFF에서 **F**는 바닐라 손 바꾸기(방패·횃불 스왑), 액션바는 `✦ 스킬 모드 OFF · Shift+F 2번으로 켜기`
- [ ] 맨손·비무기 상태에서 F·Shift+F는 바닐라 그대로(무기 소지 시에만 가로챔)
- [ ] `/royrpg setlevel <닉> weapon sword 5` → HUD에 `발도 Lv.12`, 대기 중 좌클릭 → 해금 안내·실패음. `/royrpg setlevel <닉> weapon sword 12`로 두 스킬 모두 확인
- [ ] 자루(비무기)로 바꾸면 액션바가 사라지고, 다시 무기를 들면 HUD가 돌아옴
- [ ] `/royrpg toggle`로 ON/OFF, `/royrpg status`에 `입력 모드: f_chain · 스킬 모드 ON` 표시
- [ ] (선택) `skills.input-mode: "direct"` + `/royrpg reload` → 아래 0.2.0 B안 체크리스트 그대로 동작, `/royrpg toggle`은 direct 안내만

### 0.2.0 B안 (direct 모드) / 공통

1. **키 B안(근접)**: 검(또는 도끼·철퇴)을 들고 액션바에 `✦ 검기 준비됨 · 전환 발도 (Shift+우클릭)` 표시 확인 → **우클릭**으로 검기 발동·쿨타임 10초 → **Shift+우클릭**으로 `스킬 전환 » 발도 (2/2)`·클릭음(높은 피치) → 다시 **우클릭**으로 발도 대시 발동 → **Shift+우클릭**으로 1번 복귀(낮은 피치).
2. **해금 가드**: `/royrpg setlevel <닉> weapon sword 5` 상태에서 Shift+우클릭 → `발도은(는) 검 숙련도 Lv.12에서 해금됩니다. (현재 Lv.5)`와 낮은 실패음, 선택은 검기 유지. Lv.1에서는 우클릭해도 스킬 미발동(검 휘두름만). `/royrpg setlevel <닉> weapon sword 12` 후 두 스킬 모두 확인.
3. **F/Q 비충돌**: 위 상태에서 **F**(손 바꾸기)·**Shift+F**·**Q**(버리기)·**Shift+Q**가 모두 바닐라 그대로 동작하는지 확인(EliteMobs의 F 입력과 충돌 없음). `config.yml`에서 일부러 `SHIFT_F`를 지정했을 때만 동작하는 것도 확인.
4. **상호작용 블록**: 검을 들고 상자·문·작업대·화로·버튼을 우클릭 → 스킬이 발동하지 않고 블록이 정상 열림/작동. 돌·흙·허공 우클릭은 스킬 발동.
5. **키 B안(원거리)**: 활·석궁·삼지창을 들고 **우클릭**으로 당기기/장전/투척이 정상인지 확인(스킬·취소 없음) → **좌클릭**으로 꿰뚫는 일격 준비 → Shift+우클릭 → 좌클릭으로 후방 사격(뒤로 도약+화살) → 쿨타임 HUD 확인.
6. **HUD**: 무기를 들어 액션바 확인, 핫바에서 다른 아이템으로 바꾸면 액션바가 사라지는지, 스킬 안내 메시지(대상 없음·쿨타임 등)가 1.5초간 유지된 뒤 HUD로 돌아오는지 확인.
7. **`/royrpg swap`**: 명령어로도 1↔2 전환, 무기 없이 쓰면 안내 문구.
8. **승천(철퇴)**: 철퇴에 `ascend` 북 적용 → 몹 타격 시 1틱 뒤 나선형 구름·바람 이펙트와 함께 확실히 상승(기존보다 높이 1.2), 천장 있으면 미발동, 플레이어·보스·주민·길들인 동물은 제외.
9. **견인(창)**: 창에 `pull` 북 적용 → 5블록 거리 몹 타격 시 궤적 파티클과 함께 앞쪽 **2.6블록(0.2.1 A안)** 쪽으로 끌려옴, 이미 2.85블록(2.6+0.25) 이내로 가까운 몹은 밀려나지 않음, 3블록 전후 몹은 조금만 끌려오고 4~5블록 몹은 빠르게 끌려옴, 벽 뒤로는 과하게 당기지 않음.
10. **이펙트**: 8종 스킬 각각 발동 시 표 0-4의 파티클·사운드가 보이는지(검기 호 궤적, 대지 강타 동심원, 회오리 소용돌이 등), 흡혈·번개 일격·표식·냉기 화살 이펙트 확인.
11. **ENCHANTED_BOOK 특수 북**: `/royrpg givebook <닉> lifesteal` → 인챈트 책 아이콘(보라 빛 책)에 `특수 인챈트 북 · 흡혈` 이름·로어 확인, 2권 지급 시 2칸으로 따로 지급(스택 안 됨). 모루 왼쪽 검 + 오른쪽 특수 북 → 결과에 `✦ 흡혈` 로어 + 글로우, XP 비용 0레벨, 꺼내면 책 1권만 소모. 같은 북 재적용 시 "이미 같은 특수 인챈트" 차단, 검에 `ascend` 시도 시 "적용 대상 아님" 차단.
12. **구형 BOOK 북 호환**: 0.1.0에서 받아 둔 일반 책(이름 `특수 인챈트 북 · ...`)이 인벤에 있으면 그대로 모루에서 합성되는지 확인.
13. **바닐라 인챈트 북 미간섭**: 일반 마법부여 책(바닐라)으로 모루 합성 시 기존 바닐라 동작 그대로 동작하는지 확인. 특수 책을 왼쪽 칸·다른 책을 오른쪽 칸에 두면 차단 안내(`enchant-anvil-book-input`)가 뜨고 결과가 비워지는지 확인.
14. **출석 상점**: `/attendance shop`에서 `특수 인챈트 북` 60코인 구매 → ENCHANTED_BOOK 아이콘으로 지급 → 모루 합성.
15. **보조직업·기존 기능**: 0.1.0 체크리스트(직업 4종·전환·슬롯·재접속 유지) 그대로 정상 동작 확인.
16. **업데이트 후 확인 (0.2.0 → 0.2.1)**: 첫 기동 로그에 `구버전(config-version=2) config.yml을 config-v0.2.0.bak.yml(으)로 백업...`과 `RoyRPG 활성화 완료 — 0.2.1 (... 입력=f_chain, 견인 target-distance=2.6), config-version=3`이 찍히고, `plugins/RoyRPG/config.yml`이 `config-version: 3`·`skills.input-mode: "f_chain"`·`skills.f-chain.*`·`enchants.pull.target-distance: 2.6`으로 새로 생성되었는지 확인. 이전에 직접 바꾼 설정이 있으면 백업에서 옮기고 `/royrpg reload`.

### 0.3.0 2차 인챈트 · 대기 5건

1. **`/royrpg givebook <닉> frost` → 검에 모루 합성** → 몹 타격 시 둔화 + 냉기 파편, 같은 몹 5초 내 재적용 없음, 플레이어(PvP)에게는 기본 적용 안 됨(`enchants.frost.allow-pvp: true`면 적용)
2. **`slash_amp` 검으로 검기(Shift+F → F)** → 사거리·폭·피해가 커지고 이중 호 궤적, 플레이어 대상은 기본 수치
3. **`shatter` 도끼** → 몹에게 추가 피해 + 파편/묵직한 소리. `allow-pvp: true`면 플레이어 방패 쿨다운이 바닐라(5초) 위에 3초 더 연장(방패 안 들어도 3초)
4. **`flame_blast` 석궁** → 착탄 반경 폭발(지형 파괴·불 없음), 다중 사격(3발)은 가운데 1발만, 보호 구역·아군·길들인 동물·주민 제외
5. **`vital_point` 창** → 3.5블록 이상 거리에서 찌르면 피해 증가·CRIT 파티클. `pull`과는 모루에서 함께 붙지 않고, 이미 함께 붙은 장비면 견인 우선
6. **`double_jump` 신발** → 공중에서 점프 재입력 1회 재도약(착지 전 1회, 1.5초 쿨), 활공·물속·탈것 차단. `speed`와는 모루에서 배타, `enchants.allow-speed-with-double-jump: true`면 함께 붙이고 둘 다 동작
7. **`landing_shockwave` 신발** → 2단 점프 후 또는 3블록 이상 낙하 착지 시 주변 몹 피해 5 + 넉백, 보호 구역 비활성
8. **`barrier` 흉갑** → 착용 즉시 흡수 하트 2개(+4), 깨지면 30초 뒤 재충전, 벗으면 남은 흡수 제거
9. **`hunger_saver` 바지** → 달리기·점프·걷기 허기 소모 35% 감소(블록 채굴·공격·재생은 그대로)
10. **`alert` 투구** → 적대 몹이 12블록 안에 새로 들어오면 나에게만 보이는 스파크·소리, 같은 몹 15초 침묵(발광 없음)
11. **`/attendance shop` 특수 인챈트 북** → 20종 중 1종 지급, `/royrpg givebook` 탭 완성 20종
12. **회오리** → 창 `Shift+F → 좌클릭(2번)`: 주변 몹에 소량 피해(공격력×0.4) + 1틱 뒤 강한 넉백(1.3)
13. **f_chain 몹 직접 클릭** → 스킬 모드 ON, `F` 대기 중 **몹을 좌클릭**해도 2번 스킬 발동(같은 클릭에 두 번 발동하지 않음)
14. **연쇄 파괴 토글** → `jobs.lumberjack.chop-tree.enabled: false`면 Shift+도끼 Chop Tree 미발동(다른 기능 유지), `jobs.miner.vein-mine.enabled: false`면 Shift+곡괭이 광맥 연쇄 미발동
15. **자동 묘목** → Lv.8 벌목꾼이 묘목 없이 Chop Tree 시 `묘목이 부족해 자동 심기를 건너뛰었습니다.` 안내, 있으면 1개 소모하고 풀 심기 소리 + 반짝임
16. **빠른 나뭇잎 제거** → Chop Tree 후 그 나무의 자연 잎이 2틱마다 3개씩 빠르게 사라짐(드롭 정상), 장식용 잎·옆 나무 잎은 유지
17. **발동 피드백** → 벌목 추가 드롭·사과/막대기, 광부 행운 시너지, 발굴가 보물·희귀, 낚시꾼 이중 입질·보물·희귀 시 액션바 + 소리 + 반짝임 (`jobs.feedback.enabled: false`면 꺼짐)
18. **업데이트 후 확인 (0.2.1 → 0.3.0)**: 첫 기동 로그에 `구버전(config-version=3) config.yml을 config-v0.2.1.bak.yml(으)로 백업...` + `RoyRPG 활성화 완료 — 0.3.0 (... 인챈트 20종 ...)` 확인
