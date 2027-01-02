# roy-rpg — RoyRPG 0.15.4 (Paper 26.3 / Java 25)

`RoyMC` 모노레포의 2차 모듈입니다. `RoyCore` **1.7.2**의 공개 API(`DatabaseManager`, `AttendanceService`, `AttendanceShop`, `PortalService`, `RoyCoreKeys`, `SoundResolver`, **`TownService`·`TownBoardInteractEvent`·`TowerService`·`TowerBoardInteractEvent`·월드 매핑 헬퍼**) 위에 붙습니다.
**구현 범위**는 007 확정안의 MVP 18종(기본 스킬 8 + 무기 인챈트 6 + 방어구 인챈트 4), 008-1 보조직업 4종(Lv.1~10), 0.2.0의 **B안 입력·스킬 HUD·이펙트 강화·승천/견인 수정·ENCHANTED_BOOK 특수 인챈트 북**, 0.2.1의 **EliteMobs식 F 커맨드 체인 입력(기본값)·견인 A안(target-distance 2.6)**, 0.3.0의 **2차 특수 인챈트 10종(총 20종)·대기 목록 5건**, 0.4.0의 **`/roy` 통합 GUI 허브 · 우측 3줄 사이드바 · XP 보스바 · 레벨업 타이틀 · 5번째 보조직업 농부 · 벌목꾼 잎 드롭 묘목 가로채기 · 관리자 초기화(`/royrpg reset`, `/roy` 2단계 확인)**, 0.5.0의 **개인 일일 퀘스트 2개(사냥 고정 + 채집/농사 랜덤, 05:00 KST) · 등록된 마을 게시판 독서대 GUI 수동 수령 · 등록 마을 반경 보호 연동 · 분리 월드 기능 비활성 가드**, 0.5.1의 **`/roy` 달력·상점 뒤로가기 + 사이드바 항목별 토글 4개**, 0.6.0의 **파티 시스템(`/party` · 팀킬 방지 · 1타 인정 처치 XP 공유 · 사냥 퀘스트 합산 · 사이드바 파티원 줄 · `/roy → 🤝 파티` GUI) · Frontier 전용 동적 몬스터 난이도(`MobScalingService`)**, 그리고 **0.7.0의 정예 몬스터 생성기(ELITE/BOSS · 역할 5종 · 속성 4종 — Frontier 전용) · Frontier 야생 자연 스폰 4% 정예 승격(반경 64m 2마리 상한) · 현상수배 퀘스트 `ELITE_HUNT` + `🧭 토벌 나침반`(CompassMeta 로데스톤 · 액션바 8방위/거리 · 30m 발광 · 재추적 60초 · `royrpg_bounties`), 추가 확정 UX(스킬 모드 최초 접속 OFF·마지막 저장값 유지 · `f_chain` 매핑 `F→좌클릭`=1번 스킬·`F→우클릭`=2번 스킬·`F→F` 보류 · `/roy → 🤝 파티` 21번 `[➕ 유저 초대]` 온라인 유저 목록 GUI)**, 0.7.1의 **무기 숙련도 XP 월드 제한(`weapon.frontier-only-xp: true` — Frontier에서만 무기 숙련도 XP, Homestead·Haven·분리 월드 0)**, 0.8.0의 **Frontier Wave 이벤트(C-1: 도전장의 뿔피리 · 5웨이브 · 동시 생존 24마리 상한 · BOSS 웨이브 · 파티 자동 참여 · 안전 정리 · 출석 코인·무기 XP 보너스 · RoyVisual 연동 커스텀 이벤트 4종 · XP 보스바 억제/복귀 · 일일 퀘스트 WAVE_CLEAR)**, **0.9.0의 무한의 탑(C-2 v1.0: 5층 1세트 반복 NORMAL·MID_BOSS·REST·BOSS · 테마 4종 로테이션 · 16×16×8 자동 생성 아레나 · 로비 탑 독서대 GUI(솔로/파티 · 1층/체크포인트) · 입장권·부활 티켓(PDC) · 일일 2회 · 체크포인트 · KeepInventory 사망→SPECTATOR 관전→쉼터 티켓 부활 · WIPE/LEAVE/ABORT/SHUTDOWN 복구 · 탑 XP 예외 · 커스텀 이벤트 4종)**, **0.9.1의 농사 퀘스트·괭이 우클릭 수확 패치(맨손·아무 도구 수확도 일일 `농사` 퀘스트 집계 · 괭이 우클릭 1칸 수확 · Shift+우클릭 3×3 범위 수확)**, 그리고 **0.9.2의 무한의 탑 사망 리스폰 복귀 버그 수정(사망 화면 참가자를 `pendingReturns`에 확실히 등록 → `PlayerRespawnEvent`·`onParticipantRespawn`에서 로비 복귀 보장 · 탑 방 내부 복귀 좌표는 기본 로비로 폴백)** 입니다.

> **중요 정정**: 008-1 요청 문서 3번의 `10초 되돌리기(undo)`는 **로이 확정에 따라 제외**했습니다(문서 오기재).
> 대신 `Shift` 필수 발동 · 사전 검증(Dry-run) · 청크 TTL 캐시 · `ProtectionGuard` · 내구도 보호로 방어합니다.

---

## 0. 변경 이력

버전별 상세 패치 요약·config 변경 키·마이그레이션·자동 검증 결과는 [`roy-rpg/CHANGELOG.md`](CHANGELOG.md)에 분리해 두었습니다. (`config.yml` 변경 키 이력도 그곳 부록에 있습니다.)

- **현재 버전**: `0.15.4` — **아늑함(Cozy) 연동** — ① 모닥불 휴식 최종 회복량에 RoyCore 1.8.0 `CozyApi.getCampfireMultiplier` 배율 1줄 곱셈(Lv.1~5 = 1.10/1.15/1.20/1.30/1.40 · 구역 소유자·멤버 공유 · 80틱 주기 유지 · 구역 밖/Lv.0/RoyCore 구버전·미설치 시 1.0 폴백) ② 무한의 탑 입장 시 참가자 전원 `CozyApi.clearActiveBoon` 호출(외출 보너스 해제) ③ `com.roy.royrpg.compat.CozyHook` 안전 리플렉션(RoyCore 1.7.6 이하에서도 예외 없음) · `config-version 28`(0.15.3 config는 `config-v0.15.3.bak.yml` 자동 백업 · 새 키 없음 · DB 변경 없음).
- **이전 버전**: `0.15.3` — **Frontier 유랑 상인(`frontier-trader.*`)** — Frontier 월드 전용 떠돌이 상인(서버 동시 1명 · 120~180분 랜덤 체크 · 반경 24~48블록 안전 평지 · 서버 전체 출현 방송(월드·좌표·남은 시간) · 15분 체류 후 연기 파티클+퇴장 방송 · `WanderingTrader` `✦ 유랑 상인` 무적·자연 소멸 방지·PDC `roymc:wandering_trader` · 스폰 시 시드 1회 고정 품목 5칸 + 8% 희귀 보스 재료 슬롯(500코인·1개) · RoyCore 출석 코인 · UUID별 구매 한도 · 대기 보관함 폴백 · 에고 무기 선택 교환권 제외 · `/royrpg trader <spawn [--force]|despawn|info>` · OP 테스트 패널 48번) + **모닥불 휴식 회복 절반 속도**(`campfire-rest.heal-interval-ticks` 40 → 80틱 = 4초마다 +1.0 HP) · `config-version 27`(0.15.2 config는 `config-v0.15.2.bak.yml` 자동 백업).
- **이전 버전**: `0.15.2` — **비전투 모닥불 휴식 회복(`campfire-rest.*`)** — 전투 태세(스킬 모드 F 체인) OFF + 최근 10초 공격·피격 없음(투사체 발사자 포함) + 반경 5블록(수직 ±2) 안 **불이 켜진 모닥불**(`CAMPFIRE`·`SOUL_CAMPFIRE` · `isLit()`)일 때 회복(0.15.2는 40틱 = 2초마다 → 0.15.3부터 80틱 = 4초마다) · 영혼 모닥불 배율(`soul-campfire-multiplier 1.0`) · 머리 위 `Particle.HEART` 1개 + 액션바(`messages.campfire-rest-actionbar`) · `config-version 26`(0.15.1 config는 `config-v0.15.1.bak.yml` 자동 백업).
- **더 이전 버전**: `0.15.1` — 정예(ELITE) 발광 기본 OFF(`special.elite.visual.glowing: true → false` — 지하·벽 뒤 정예가 벽을 뚫고 금색 발광하지 않게 · `elite_crest` 투구는 유지 · 기존 디스플레이 네임으로만 표시 · 켜면 기존 GOLD 발광+`royrpg_elite_gold` 팀 동작) · `config-version 25`(0.15.0 config는 `config-v0.15.0.bak.yml` 자동 백업).
- **더 이전 버전**: `0.15.0` — 전설 방어구 4세트(염화·거신·뇌신·설원 × 투구·흉갑·레깅스·부츠 = 16종) · 단일 부위 스펙 네더라이트와 동일(방어력 3/8/6/3 · 강인함 3.0) · 바닐라 공식 `equippable` 컴포넌트(`asset_id roymc:{set}`) · PDC `roymc:armor_set`/`armor_slot` · 다이아 방어구 인챈트 100% 승계 제작(파편 4 + 보스 재료 1 · `/royrpg armor` · 대장장이 NPC 47 · OP 테스트 46) · 2/3/4세트 효과(4세트 풀셋 오라 파티클) · `EgoRewardApi.createLegendaryArmor` · `config-version 24`.
- **더 이전 버전**: `0.14.4` — 0.14.4 요약(① **낮 햇빛 화상 면역**: 웨이브 몹 `EntityCombustEvent` 취소 + `Zombie`/`AbstractSkeleton`/`Phantom` `setShouldBurnInDay(false)` ② **나팔 위치 이탈 회복(리쉬)**: `wave.leash.{enabled:true, max-distance:48.0, heal-percent-per-second:5.0}` — 시작 위치 48블록 이상 이탈 시 초당 최대 체력 5% 서서히 회복(지형 변경·텔레포트 없음) ③ **뿔피리 드랍 하향**: `elite-horn-chance 0.20→0.05` · `boss-horn-chance 1.0→0.30` ④ **웨이브 전용 파티 난이도 배율**: `wave.party-hp-multiplier`(1:1.0·2:1.5·3:2.0·4:2.5) · `wave.party-atk-multiplier`(1:1.0·2:1.1·3:1.2·4:1.3) — 참가자 수로 계산해 몹 체력·공격력에 적용 + 시작 메시지 `난이도 HP ×N / 공격 ×N` ⑤ **`/royrpg test` 보스 테스트 36칸** + RoyMob 0.3.0 **진(眞) 보스 4종 소환 버튼** ⑥ **`EgoRewardApi` 서비스 등록** — RoyMob 0.3.0 진 보스 확정 0강 에고 무기 · 일반 보스 각성석 생성 지원 · `config-version 23` · 0.14.3 config는 `config-v0.14.3.bak.yml` 백업)은 [`CHANGELOG.md`의 0.14.4 절](CHANGELOG.md)을 참고하세요.
- `0.14.3` — XP 보스바 ↔ RoyMob 보스바 충돌 해소 · 정예 ELITE 외형(`elite_crest` + GOLD 발광) · 정예 귀환 주문서 확률 드랍 0.15 · `config-version 22`.

---

## 1. 구현 범위 (0.1.0 + 0.2.0 + 0.2.1 + 0.3.0)

### 1-1. 기본 스킬 8종 — 4계열 × 2

| 계열 | 1번 스킬 (Lv.5 해금) | 2번 스킬 (Lv.12 해금) |
|---|---|---|
| 검 | **검기** — 전방 4블록 부채꼴 참격(공격력 80%, 벽 차단), 쿨 10초 | **발도** — 전방 대시 + 원호 베기, 쿨 18초, 보호 구역 대시 거리 30% |
| 도끼·철퇴 | **분쇄 일격** — 방어력 무시 한 방(인챈트 보호는 적용), 쿨 16초 | **대지 강타** — 반경 4 넉백+둔화, 보호 구역 비활성, 쿨 18초 |
| 활·석궁 | **꿰뚫는 일격** — 다음 1발 관통 4 + 피해 ×1.5, 쿨 14초 | **후방 사격** — 뒤로 도약 + 조준 방향 즉발 화살(석궁은 장전 화살 소모), 착지 후 3초 신속, 쿨 25초 |
| 창·삼지창 | **속박 찌르기** — 다음 적중 시 2.5초 이동 봉인(`MOVEMENT_SPEED` transient `-1.0 ADD_SCALAR`), 보스·비행은 둔화만, PvP 1초, 대상 내부 쿨 6초, 3.5블록 이상 적중 +0.5초, 쿨 14초 | **회오리** — 주변 밀어내기 넉백 + 속박 해제, 쿨 18초 |

- 입력: §3 명령어의 `/royrpg toggle`·`skills.input-mode` 참고. 발동 성공·차단 시에만 이벤트를 취소합니다(무기 아님·미해금은 바닐라 동작 통과). 디바운스 기본 175ms(발동), 전환 150ms.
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
# 결과: roy-core/build/libs/RoyCore-1.8.0.jar, roy-rpg/build/libs/RoyRPG-0.15.4.jar, roy-mob/build/libs/RoyMob-0.3.1.jar (0.15.2 softdepend)
```

- 요구: **JDK 25**, Paper **26.3** (build 278 검증), `RoyCore 1.7.2+` 동반 설치(`plugin.yml` `depend: [RoyCore]` · `softdepend: [RoyMob]`).
- 서버 `plugins/`에 `RoyCore-1.8.0.jar` + `RoyRPG-0.15.4.jar`(+ 선택 `RoyMob-0.3.1.jar`)를 함께 넣고 재시작합니다. **RoyMob 미설치 시**: 무한의 탑 5층 단위 BOSS 층은 기존 바닐라 보스로 폴백하고(세션 보스 ID 없음), 새 각성석·전용 재료·선택 교환권 보상은 지급되지 않으며, OP 테스트 패널 44번 버튼은 설치 안내만 표시합니다.
- `roy-core/src/main/resources/config.yml`의 `attendance.shop.skill_book_example`은 `enabled: true`, `cost: 100`으로 기본 제공됩니다. **기존 서버**는 `plugins/RoyCore/config.yml`에서 해당 항목의 `enabled`를 `true`로 바꾸고 `action: "royrpg:skill_book"`을 유지하면 됩니다(이 상점에서 지급되는 북은 0.2.0부터 `ENCHANTED_BOOK` 아이콘).

---

## 3. 명령어 · 권한

| 명령어 | 설명 |
|---|---|
| `/royrpg status` (또는 `/royrpg`) | 무기 숙련도 4계열·보조직업·장착 특수 인챈트 상태 |
| `/royrpg skill` | `/royrpg status`와 동일 (`/royrpg skill swap`은 전환) |
| `/royrpg swap` | **0.2.0** 손에 든 무기의 선택 스킬 슬롯 1↔2 전환 (direct 모드용으로 유지) |
| `/royrpg toggle` | **0.2.1** F 커맨드 체인 스킬 모드 ON/OFF (`f_chain` 모드 전용) |
| `/royrpg info` | 버전·구현 범위·DB 테이블·캐시 상태 |
| **`/royrpg ego codex`** (탭 완성 · 별칭 `도감`) | **0.13.0** 에고 무기 도감 GUI — config 활성 무기 자동 순회(tier0 `item_model` 아이콘) · 착용 조건(Lv)·사거리·기본/5강 공격력·공속·패시브·좌/우클릭(빙월궁은 Shift+좌클릭) 스킬명·설명·쿨타임·각성 효과. 아이콘 클릭 → t0/t1/t2 외형 미리보기(뒤로가기 포함). 일반 플레이어도 사용 가능(대장장이 GUI 49번 📖 버튼과 동일) |
| **`/royrpg test`** | OP(또는 `royrpg.admin`) 전용 원클릭 테스트 패널 — **0.13.0**: 에고 5종 0강/5강 지급(10~14 · 19~23) · 에고 스킬 쿨타임 초기화(28) · 각성석 10개(30) · 에고 재료 10개(32) · 무한의 탑 입장권 5장(34) · 현재 월드 낮/밤(38) · 맑음/비(40) · 내 구역 경계 미리보기(42, RoyCore `showBoundary`) · 닫기(49). **0.14.0 추가**: **36번 `🎟 에고 무기 선택 교환권 1장 지급`** · **44번 `👹 보스 테스트 (소환/제거)`** → 27칸 서브페이지(10~13 보스 4종 `ignis·gigantos·ragnar·nivea` 즉시 소환 · 15 활성 보스 일괄 제거 · 18 돌아가기 · 22 닫기, RoyMob 미설치 시 안내). 일반 유저는 차단 메시지 |
| **`/royrpg armor`** (별칭 `방어구`) | **0.15.0** 일반 플레이어 — 🛡️ 전설 방어구 공방 GUI(54칸 · 4세트×4부위 제작 · 재료 보유/충족 표시). 대장장이 NPC GUI **47번** 버튼으로도 열림 |
| **`/royrpg ego claim`** | **0.14.0** 일반 플레이어 명령 — RoyCore 대기 보관함(인벤토리가 가득 차 넘친 보상)을 인벤토리로 수령 · `ego give <플레이어> ticket [수량]`으로 선택 교환권 지급(admin) |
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

## 4. config 핵심 키 (`roy-rpg/config.yml`, `config-version: 27`)

| 키 | 기본값 | 의미 |
|---|---|---|
| **`campfire-rest.enabled`** | `true` | **0.15.2** 비전투 모닥불 휴식 회복 마스터 스위치(false면 회복 없음) |
| **`campfire-rest.heal-interval-ticks`** | `80` | **0.15.3** 회복 판정 주기(틱 · 80틱 = 4초 · 0.15.2의 40틱(2초)에서 절반 속도 · 1~1200) |
| **`campfire-rest.combat-cooldown-seconds`** | `10` | **0.15.2** 공격·피격(투사체 발사자 포함) 후 회복 재개까지 쿨다운(초 · 0~600) |
| **`campfire-rest.radius`** | `5` | **0.15.2** 불 켜진 모닥불 인식 반경(수평 블록 · 수직은 ±2블록 고정 · 1~32) |
| **`campfire-rest.heal-amount`** | `1.0` | **0.15.2** 1회 회복량(HP · 1.0 HP = 반 하트 · 0~100 · 최대 체력 상한) |
| **`campfire-rest.soul-campfire-multiplier`** | `1.0` | **0.15.2** 영혼 모닥불(`SOUL_CAMPFIRE`) 회복 배율(`heal × 배율` · 0~100) |
| **`frontier-trader.enabled`** | `true` | **0.15.3** 유랑 상인 시스템 ON/OFF(false면 자동 출현 없음 · OP 명령 테스트는 가능) |
| **`frontier-trader.check-interval-ticks`** | `20` | **0.15.3** 자동 출현 체크 주기(틱 · 20틱 = 1초 · 1~1200) |
| **`frontier-trader.spawn-interval-min-minutes` / `max-minutes`** | `120` / `180` | **0.15.3** 자동 출현 랜덤 간격(분 · 소수 입력으로 테스트 가능 · 0.01~10080) |
| **`frontier-trader.stay-seconds`** | `900` | **0.15.3** 체류 시간(초 · 900초 = 15분 · 만료 시 연기 파티클 + 퇴장 방송 + 엔티티 정리) |
| **`frontier-trader.spawn-radius-min` / `max`** | `24` / `48` | **0.15.3** Frontier 플레이어 반경 스폰 거리(블록 · 액체·용암·나뭇잎·나무·동굴 천장·급경사 제외) |
| **`frontier-trader.slots`** | `5` | **0.15.3** 기본 랜덤 판매 슬롯 수(1~6 · weight 가중치로 중복 없이 뽑음) |
| **`frontier-trader.exit-broadcast` / `exit-particles`** | `true` / `true` | **0.15.3** 퇴장 방송·연기 파티클 ON/OFF |
| **`frontier-trader.aura.enabled` / `interval-ticks` / `particle`** | `true` / `10` / `END_ROD` | **0.15.3** 은은한 반짝이 오라 파티클 (잘못된 파티클 이름은 END_ROD 폴백) |
| **`frontier-trader.rare-slot.enabled` / `chance`** | `true` / `0.08` | **0.15.3** 희귀 보너스 슬롯(8%) — 보스 전용 재료 4종 중 1종 · **RoyMob 미설치/비활성 시 조용히 스킵** |
| **`frontier-trader.rare-slot.price` / `limit` / `amount` / `bosses`** | `500` / `1` / `1` / `[ignis, gigantos, ragnar, nivea]` | **0.15.3** 희귀 슬롯 가격·1인당 한도·수량·보스 ID 목록 |
| **`frontier-trader.items.<id>.{enabled,price,limit,amount,weight}`** | 10종(아래 표) | **0.15.3** 품목별 가격·한도·수량·가중치·활성 여부 — `scroll` 6코인(2) · `golden_apple` 15(2·×5) · `tower_ticket` 20(1) · `tower_revive_ticket` 14(1) · `wave_horn` 35(1) · `exp_bottle` 25(2·×16) · `phantom_membrane` 30(2·×4) · `ancient_debris` 80(1) · `ego_fragment` 50(2) · `ego_awakening_stone` 130(1·weight 0.3 ≈ 20% 등장) · **에고 무기 선택 교환권 제외** |
| **`armor.enabled`** | `true` | **0.15.0** 전설 방어구 4세트 시스템 마스터 스위치(false → 세트 효과·오라·제작·드랍 모두 OFF) |
| **`armor.set-check.interval-ticks`** | `10` | **0.15.0** 세트 효과 주기 검사 간격(틱 · 1~200 · 장비 변경은 `PlayerArmorChangeEvent` 로 즉시 갱신) |
| **`armor.aura.enabled` / `armor.aura.interval-ticks`** | `true` / `12` | **0.15.0** 4세트 풀셋 전용 오라 파티클 ON/OFF · 주기(틱) — flame `FLAME`+`DUST #FF4500` · earth `DUST #D6B25E`+먼지 · storm `ELECTRIC_SPARK`+`DUST #7CE8FF` · frost `SNOWFLAKE`+`END_ROD` |
| **`armor.craft.fragment-cost` / `armor.craft.material-cost`** | `4` / `1` | **0.15.0** 제작 비용 — 해당 부위 다이아몬드 방어구 1개(인챈트 100% 승계) + 에고 파편 + 해당 보스 전용 재료(염화의 핵/거신의 심장/뇌신의 정수/빙결의 결정) |
| **`tower.boss.enabled`** | `true` | **0.14.0** RoyMob 설치 시 5층 단위 BOSS 층을 RoyMob 보스 4종 랜덤(동급 스펙 × 층수 공통 배율)으로 소환. false 또는 RoyMob 미설치면 기존 바닐라 보스 |
| **`tower.boss.reward-awakening-stone` / `reward-boss-material`** | `1` / `1` | **0.14.0** 5층 단위 보스 클리어 시 참여 파티원 전원에게 개인별 각성석·해당 보스 전용 강화재료 |
| **`tower.boss.floor-10-first-clear-ticket`** | `1` | **0.14.0** 10층 최초 1회 클리어(플레이어별 영구 · DB `royrpg_tower_milestones.milestone=floor_10_ego_ticket`)에만 `에고 무기 선택 교환권` 지급. 재도전 시에는 각성석+전용 재료만 |
| **`ego.items.select_ticket`** | `PAPER` · `🎟 에고 무기 선택 교환권` · model `""` | **0.14.0** 선택 교환권 아이템 정의(우클릭 → 활성 에고 무기 5종 선택 GUI → 1장 소모 + 1자루 지급) |
| **`ego.enhance.material-mode`** | `"tier-split"` | **0.14.1** 강화 재료 역할 분리 모드 — `tier-split`(기본): 1~3강 각성석 전용 · 4~5강 보스 전용 재료 전용(RoyMob 미설치·boss-material-id 빈 무기는 각성석 폴백) / `legacy`: 0.14.0 이전 방식(전 단계 각성석 · RoyMob `replace-awakening-stone=true` 면 전용 재료 허용) |
| **`ego.weapons.<id>.boss-material-id`** | 적염도 `ember_core` · 천뢰부 `storm_essence` · 빙월궁 `frost_crystal` · 진천 `colossus_heart` · 갓이터 `""` | **0.14.1** 4~5강 최종 각성 전용 보스 재료(RoyMob materials ID). 빈 값이면 4~5강도 각성석(갓이터 · 추후 ID를 넣으면 바로 전환) |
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
| **`special.elite.visual.enabled` / `glowing`** | `true` / **`false`** | **(0.14.3 · 0.15.1)** 정예 전용 투구(`elite_crest`) 유지 + GOLD 발광 ON/OFF(기본 OFF — 지하 정예가 벽을 뚫고 발광하지 않게 · `true`면 기존 GOLD 발광 팀 `royrpg_elite_gold`) |
| **`special.elite.visual.glow-color` / `helm-model`** | `GOLD` / `roymc:elite_crest` | **(0.14.3)** 발광 색(NamedTextColor · 팀 이름 `royrpg_elite_<색 소문자>`) · 투구 item_model |
| **`special.elite.return-scroll-chance`** | `0.15` | **(0.14.3)** 정예 처치 시 마을 귀환 주문서 확률 드랍(0 = 비활성 · RoyCore 주문서 재사용) |
| **`xp-bossbar.hide-during-boss`** | `true` | **(0.14.3)** RoyMob 보스바가 보이는 동안 상단 경험치 보스바 숨김 · 사라지면 자동 복귀(RoyMob 미설치 시 무관) |
| **`wave.leash.enabled`** | `true` | **(0.14.4)** 웨이브 몹 나팔 위치 이탈 회복(리쉬) ON/OFF |
| **`wave.leash.max-distance` / `heal-percent-per-second`** | `48.0` / `5.0` | **(0.14.4)** 시작 위치에서 이 거리(3D) 이상 이탈 시 초당 최대 체력 이 %만큼 서서히 회복(지형 변경·텔레포트 없음) |
| **`wave.party-hp-multiplier` / `party-atk-multiplier`** | `1:1.0·2:1.5·3:2.0·4:2.5` / `1:1.0·2:1.1·3:1.2·4:1.3` | **(0.14.4)** 웨이브 전용 파티 난이도 배율(참가자 수 기준 · 5인 이상은 4인 값 폴백) |
| **`wave.drops.elite-horn-chance` / `boss-horn-chance`** | `0.05` / `0.30` | **(0.14.4)** 정예/보스 처치 시 도전장의 뿔피리 드랍 확률 (0.20/1.0 → 0.05/0.30) |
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
| **`royrpg_tower_milestones`** | **0.14.0** `(player_uuid, milestone)` PK → `claimed_at` — 무한의 탑 마일스톤 최초 1회 영구 기록. `milestone = floor_10_ego_ticket`(10층 최초 클리어 → 에고 무기 선택 교환권 1장). `/royrpg reset <플레이어> tower` 시 함께 삭제 |

> `royrpg_player_settings`는 0.4.0의 `sidebar`·`xp_bar`에 0.5.1 `sb_job`·`sb_skill`·`sb_coins`·`sb_quests`, 0.6.0 `sb_party`까지 자동 컬럼 마이그레이션(`PRAGMA table_info` + `ALTER TABLE ADD COLUMN ... DEFAULT 1`)을 거치고, **0.7.0** `skill_mode`(스킬 모드 마지막 저장값, `DEFAULT 0`=OFF)가 추가됩니다 — 기존 행은 그대로 유지.

- RoyCore의 `DatabaseManager` 연결을 공유합니다. 무기 숙련도 XP는 30초마다 묶어서 저장하고, 종료·퇴장 시 즉시 저장합니다.
- 0.2.0·0.2.1에서 DB 스키마 변경은 없습니다. 선택 스킬 슬롯·F 체인 스킬 모드/대기 상태는 메모리 상태입니다(재접속 시 선택 슬롯 `FIRST`, 스킬 모드는 `skills.f-chain.default-enabled`).

---

### 0.14.0 RoyMob 연동 · 에고 무기 선택 교환권

- **무한의 탑 5층 단위(5·10·15…층) BOSS**: `RoyMob` 설치 + `tower.boss.enabled` 이면 보스 4종(`ignis`·`gigantos`·`ragnar`·`nivea`) 중 랜덤 1종을 소환합니다. 스탯은 동급 기본 스펙(HP 600 · 공격력 14 · 스케일 2.6 · 방어 8)에 **공통 배율** = `min(tower.max-hp-multiplier, 1 + (floor-1) × tower.hp-per-floor) × tower.party-hp-multiplier(인원)` — HP는 바닐라 `MAX_HEALTH` 상한 1024로 고정, 공격력은 `14 × (1 + (배율-1) × 0.5)`. 보스 엔티티에 탑 표식(`roymc:tower_mob = sessionId`)을 붙여 기존 `TowerListener`가 처치를 처리합니다.
- **보상**: 클리어 시 참여 파티원 **전원에게 개인별** 각성석 1개 + 해당 보스 전용 강화재료 1개(`RoyCore` `AttendanceService.grantItemsSafely` — 인벤 가득 차면 대기 보관함 → `/royrpg ego claim`). **10층 최초 1회 클리어**인 플레이어에게만 `에고 무기 선택 교환권` 1장(DB `royrpg_tower_milestones(player_uuid, milestone, claimed_at)` · `INSERT OR IGNORE` 원자 기록 · 재도전/이미 수령 시 각성석+전용 재료만). 기존 `tower.first-clear` 보상은 그대로 유지.
- **`에고 무기 선택 교환권`**: 우클릭 → 27칸 선택 GUI(`config` 활성 에고 무기 자동 순회, 11~15번) → 클릭 즉시 교환권 1장 소모 + 해당 무기 1자루(0강 · 미귀속) 지급. 교환권 없음/비활성 무기는 거부 메시지.
- **전용 재료 강화 대체**: `RoyMob` `config.yml`의 `replace-awakening-stone`(기본 `false`, 각성석과 병행). `true` 이면 강화 모루·`EgoService.enhance`에서 해당 무기의 보스 재료를 각성석 대신 소모 가능(다른 무기 재료·갓이터는 불가). **0.14.1 부터는 아래 `tier-split` 규칙이 기본이며 이 스위치는 `ego.enhance.material-mode: legacy`일 때만 쓰입니다.**
- **DB**: `royrpg_tower_milestones`(20개 테이블) — 기존 `royrpg_tower_first_clear(player_uuid, floor, cleared_at)`와 별개.

### 0.14.1 강화 재료 역할 분리 (tier-split)

- **역할 분리 규칙**: **에고 파편**은 무기 제작(기존 유지) · **각성석**은 **1~3강**(현재 0·1·2강 → 1·2·3강) 전용 · **보스 전용 재료 4종**(RoyMob)은 **4~5강**(현재 3·4강 → 4·5강) 최종 각성 전용입니다.
  - 적염도(`flame_sword`) → **염화의 핵**(`ember_core`, 이그니스) · 진천(`jincheon`) → **거신의 심장**(`colossus_heart`, 기간토스) · 천뢰부(`thunder_axe`) → **뇌신의 정수**(`storm_essence`, 라그나르) · 빙월궁(`frost_bow`) → **빙결의 결정**(`frost_crystal`, 니베아).
  - **갓이터**(`god_eater`)는 전용 보스가 없어 `boss-material-id: ""` → 4~5강도 각성석으로 강화합니다(추후 config에 재료 ID를 넣으면 바로 전환).
  - **RoyMob 미설치** 또는 `boss-material-id`가 비어 있거나 RoyMob이 모르는 ID면 4~5강도 각성석으로 **안전 폴백**합니다.
- **검증 규칙**(`EgoService.enhance` · `EgoAnvilGui`): 1~3강 구간에 보스 재료만 있으면 거부 · 4~5강 구간에 각성석만 있거나 다른 무기의 보스 재료면 거부(소모 없음). 실패 시에도 필요한 재료 1회분은 소모되며 단계는 유지됩니다.
- **모드 스위치** `ego.enhance.material-mode`: `tier-split`(기본) | `legacy`. `legacy`로 두면 0.14.0 이전 방식(전 단계 각성석 + RoyMob `replace-awakening-stone=true` 이면 해당 무기의 전용 재료 허용)으로 돌아갑니다. tier-split 기본 모드에서는 RoyMob `replace-awakening-stone` 스위치가 무시됩니다(충돌 없음).
- **GUI 안내**: 강화 모루 안내 로어에 다음 강화에 필요한 정확한 재료 이름과 보유 수량(`필요 재료: 각성석 1개` / `필요 재료: 염화의 핵 1개` · `보유: N개` · `재료 칸: 1개 (염화의 핵)`)을 표시하고, 잘못된 재료를 재료 칸에 놓으면 돌려주며 이유를 안내합니다(`ego-enhance-wrong-material` · `ego-enhance-wrong-stone-tier`). 에고 도감에는 `1~3강: 각성석 1개` · `4~5강 재료: 염화의 핵` 줄이 표시되고, 무기 로어와 대장장이 각성석 교환 안내도 갱신됩니다.
- **config**: `config-version 19 → 20`(0.14.0 config는 `config-v0.14.0.bak.yml` 자동 백업 후 교체 · DB 변경 없음) · 새 메시지 `ego-enhance-need-material` · `ego-enhance-wrong-material` · `ego-enhance-wrong-stone-tier` · `ego-enhance-fail`의 `{material}`/`{cost}` 자리표시자.
- **자동 검증**: Paper 26.3 build 278 `T020Test`(4모듈 동시: RoyCore 1.7.4 · RoyRPG 0.14.1 · RoyVisual 0.2.1 · RoyMob 0.2.0) **153/153 PASS** · `T020NoMobTest`(RoyMob 미설치 폴백) **47/47 PASS** · `T020OldCfgTest`(0.14.0 config 승계) **12/12 PASS** · `T018Test` legacy 모드 회귀 200/206(실패 6건은 버전·config-version 고정 단정뿐, 기능 실패 0 · 예외 0).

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

### 0.15.3 Frontier 유랑 상인(`frontier-trader`) + 모닥불 회복 절반 속도
- [ ] Frontier에서 `/royrpg trader spawn`(OP) → 반경 수 블록 안전 평지에 **`✦ 유랑 상인`**(`WanderingTrader`)이 나타나고 채팅에 `✦ 유랑 상인이 Frontier에 나타났습니다! · Frontier x, y, z · 15분 뒤 떠납니다` 방송이 뜨는지 · `/royrpg trader info` 로 좌표·남은 시간·판매 품목 5종(+8%면 ★ 희귀 보스 재료 1종)이 보이는지
- [ ] 우클릭 시 바닐라 거래창이 아닌 **27칸 떠돌이 상점 GUI**가 열리고, 닫았다 다시 열어도 품목·가격·한도가 그대로인지 · 유랑 상인이 때려도 피해가 없고(무적) 자연 소멸하지 않는지 · 발밑에 `END_ROD` 반짝이 오라가 도는지
- [ ] 출석 코인으로 품목을 사면 잔액이 차감되고 아이템이 들어오며, 같은 품목을 1인당 한도까지 사면 `1인당 N개까지 구매할 수 있습니다` 로 거부되는지(다른 계정 UUID는 별도 한도) · 코인이 부족하면 `출석 코인이 부족합니다` 로 거부되는지 · 인벤토리를 가득 채우고 사면 대기 보관함에 보관되고 `/royrpg ego claim` 으로 받아지는지
- [ ] `/royrpg trader despawn` 또는 15분 경과 시 연기 파티클과 함께 `✦ 유랑 상인이 짐을 챙겨 떠났습니다.` 방송이 뜨고 엔티티가 사라지는지 · 서버 종료·`/reload`(플러그인 disable) 시 남은 상인이 깨끗이 제거되는지
- [ ] **Homestead·Haven**에서는 자동 출현하지 않는지 · OP가 `/royrpg trader spawn --force` 로 Homestead 현재 위치에 강제 소환(기존 상인 교체)할 수 있는지 · `/royrpg test` **48번 ✦ 유랑 상인 소환/제거** 버튼이 토글되는지
- [ ](config) `frontier-trader.rare-slot.chance: 1.0` 으로 바꾸고 `/royrpg reload` → 희귀 슬롯(★ 보스 전용 재료 · 500코인 · 1개 한도)이 6번째 칸(16번)에 등장하고 500코인으로 구매되는지 · **RoyMob 없이** 서버를 띄워도 오류 없이 5칸만 나오는지
- [ ] **에고 무기 선택 교환권**은 어떤 구성에서도 판매 품목에 없는지
- [ ] 모닥불 휴식 회복이 **4초마다 반 하트(+1.0 HP)** 로 느려졌는지(기존 2초 → 4초) · 기동 로그 `모닥불휴식=ON(80틱/+1.0HP/반경5.0)` · `유랑상인=ON(120.0~180.0분/900초/슬롯5/희귀0.08)` · `config-version=27` · 구버전 config는 `config-v0.15.2.bak.yml` 로 백업되는지

### 0.15.2 비전투 모닥불 휴식 회복 (`campfire-rest`)
- [ ] 불 켜진 모닥불(일반 또는 영혼) **5블록 안(위아래 ±2블록)**에 서서 체력을 깎고 스킬 모드 OFF 상태로 기다리면 **2초마다 반 하트(+1.0 HP)**씩 차오르고 머리 위에 하트 파티클 1개 + 액션바 `🔥 모닥불의 온기로 체력이 회복되고 있습니다.`가 뜨는지
- [ ] 모닥불이 **꺼져 있거나** 5블록 밖(또는 위아래 3블록 이상)이면 회복되지 않는지 · 꺼진 모닥불을 다시 붙이거나 안으로 들어오면 바로 다시 회복되는지
- [ ] **스킬 모드(Shift+F 두 번 = 전투 태세) ON**이면 모닥불 옆에서도 회복되지 않고, OFF로 되돌리면 다시 회복되는지
- [ ] 몬스터를 때리거나(활·석궁·삼지창 등 **투사체 발사 포함**) 몬스터에게 맞은 직후 **10초 동안**은 회복되지 않고 10초가 지나면 다시 회복되는지
- [ ] **영혼 모닥불**에서도 회복되고 `campfire-rest.soul-campfire-multiplier: 2.0`으로 바꾸면 회복량이 2배(+2.0 HP)가 되는지 · 체력이 가득 차면 더 회복하지 않는지
- [ ] `campfire-rest.enabled: false`로 바꾸고 `/royrpg reload`하면 회복되지 않는지 · 업데이트 후 기동 로그 `모닥불휴식=ON(40틱/+1.0HP/반경5.0)` · `config-version=26` · 구버전 config는 `config-v0.15.1.bak.yml`로 백업되는지

### 0.15.1 정예 발광 OFF · 에고 무기 클린 `t1/t2` · 진천 대검
- [ ] 리소스팩 v2.6.1 적용 후 지하·벽 뒤의 정예(ELITE)가 **금색 발광으로 벽을 뚫고 보이지 않는지** (금빛 `elite_crest` 투구는 그대로 쓰고 있는지 · 이름표 `[정예] …`만 표시)
- [ ] 정예를 처치했을 때 `elite_crest` 투구가 드랍되지 않고, 귀환 주문서는 그대로 확률 드랍되는지
- [ ] `plugins/RoyRPG/config.yml`의 `special.elite.visual.glowing: true`로 바꾸고 `/royrpg reload`(또는 재시작) → 예전처럼 GOLD 발광(보스 RED와 색 구분)이 돌아오는지
- [ ] 에고 무기 5종을 3강·5강으로 들었을 때 바깥 검은 덩어리/네모 박스 없이 **t0 실루엣 그대로 속성색 광택**만 보이는지 (적염도·갓이터 장검 · 천뢰부·빙월궁 확대 · 진천 대검)
- [ ] 진천이 손잡이 정중앙을 잡고 대검답게 길쭉하게(칼날 +20%) 보이는지 · 5강 `t2`은 매끈한 은백 대검 광택인지

### 0.15.0 전설 방어구 4세트 · 🛡️ 전설 방어구 공방
- [ ] 리소스팩 v2.6.0 적용 후 `/royrpg armor`(또는 대장장이 NPC 창 **47번 🛡️ 전설 방어구 공방**) → 4세트×4부위 아이콘이 세트 색·문양(염화=불꽃·주황 균열 · 거신=현무암+황금 균열 · 뇌신=남청+청백 번개 · 설원=빙청+얼음 결정)으로 보이는지
- [ ] 다이아 투구(보호 IV + 내구성 III) + 에고 파편 4 + 염화의 핵 1 → 제작 시 **염화의 투구**가 인챈트 그대로 나오고, 파편·핵·다이아가 차감되는지 · 재료 부족 시 아무것도 사라지지 않는지
- [ ] 2부위(투구+흉갑) 입으면 **화염 저항** · 3부위(＋레깅스) 입으면 최대 체력 +2(하트 1개 추가 → 11칸) · 4부위 모두 입으면 염화의 갑옷 오라(불꽃+붉은 입자) · 적염도 화염의 길/휠윈드 피해가 15% 더 아픈지 · 벗으면 즉시 원래대로 돌아오는지
- [ ] 거신의 갑옷: 2셋 넉백 저항(밀리지 않음) · 3셋 최대 체력 +4 · 4셋 진천 충격파 4.5블록까지 닿고 20% 더 아픈지 / 뇌신의 갑옷: 2셋 낙뢰 면역+이동속도 +5% · 3셋 체력 +2 · 4셋 천뢰부 연쇄 번개가 5번째 대상까지 이어지는지 / 설원의 갑옷: 2셋 동상·둔화 무시 · 3셋 체력 +2 · 4셋 빙월궁 둔화가 1.5배 오래가는지
- [ ] `/royrpg test`(OP) → **46번 🛡️ 전설 방어구 테스트** → 세트 4종 풀셋 즉시 지급 버튼 · 진(眞) 보스 처치 시 35% 확률로 전설 방어구 1부위(염화·거신·뇌신·설원 테마)가 별도 알림 `🛡️ 진(眞) 보스 전설 방어구 획득: …`과 함께 들어오는지

### 0.14.4 웨이브 4종 개선 · 진(眞) 보스 버튼
- [ ] 낮에 Frontier에서 웨이브를 시작했을 때 웨이브 몹(좀비·스켈레톤 등)이 **햇빛에 타지 않는지** · 일반 야생 좀비는 그대로 타는지
- [ ] 나팔 분 위치에서 48블록 넘게 떨어진 웨이브 몹의 체력이 **1초에 5%씩 서서히** 차오르는지(즉시 풀피 아님 · 텔레포트 없음) · 범위 안으로 돌아오면 회복이 멈추는지
- [ ] 정예·보스 처치 시 도전장의 뿔피리 드랍이 확실히 줄었는지(정예 ~5% · 보스 ~30%)
- [ ] 2인·3인·4인 파티로 웨이브 시작 시 메시지에 `난이도 HP ×1.5/2.0/2.5 · 공격 ×1.1/1.2/1.3`이 뜨고 몹이 그만큼 단단하고 아픈지 · 혼자는 `×1.0`
- [ ] `/royrpg test` → 👹 보스 테스트 36칸에서 보라색 **진(眞) 보스 4종 버튼**으로 소환되는지(이름 `[진] …` · RoyMob 0.3.0 필요)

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
