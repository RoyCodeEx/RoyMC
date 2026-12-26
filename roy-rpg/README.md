# roy-rpg — RoyRPG 0.1.0 (Paper 26.3 / Java 25)

`RoyMC` 모노레포의 2차 모듈입니다. `RoyCore` 1.1.0의 공개 API(`DatabaseManager`, `AttendanceService`, `AttendanceShop`, `PortalService`, `RoyCoreKeys`) 위에 붙습니다.
**1차 구현 범위**는 007 확정안의 MVP 18종(기본 스킬 8 + 무기 인챈트 6 + 방어구 인챈트 4)과 008-1 보조직업 4종(Lv.1~10)입니다.

> **중요 정정**: 008-1 요청 문서 3번의 `10초 되돌리기(undo)`는 **로이 확정에 따라 제외**했습니다(문서 오기재).
> 대신 `Shift` 필수 발동 · 사전 검증(Dry-run) · 청크 TTL 캐시 · `ProtectionGuard` · 내구도 보호로 방어합니다.

---

## 1. 1차 구현 완료 범위 (0.1.0)

### 1-1. 기본 스킬 8종 — 4계열 × 2

| 계열 | Lv.5 (Shift+F 기본) | Lv.12 (Shift+Q 기본) |
|---|---|---|
| 검 | **검기** — 전방 4블록 부채꼴 참격(공격력 80%, 벽 차단), 쿨 10초 | **발도** — 전방 대시 + 원호 베기, 쿨 18초, 보호 구역 대시 거리 30% |
| 도끼·철퇴 | **분쇄 일격** — 방어력 무시 한 방(인챈트 보호는 적용), 쿨 16초 | **대지 강타** — 반경 4 넉백+둔화, 보호 구역 비활성, 쿨 18초 |
| 활·석궁 | **꿰뚫는 일격** — 다음 1발 관통 4 + 피해 ×1.5, 쿨 14초 | **후방 사격** — 뒤로 도약 + 조준 방향 즉발 화살(석궁은 장전 화살 소모), 착지 후 3초 신속, 쿨 25초 |
| 창·삼지창 | **속박 찌르기** — 다음 적중 시 2.5초 이동 봉인(`MOVEMENT_SPEED` transient `-1.0 ADD_SCALAR`), 보스·비행은 둔화만, PvP 1초, 대상 내부 쿨 6초, 3.5블록 이상 적중 +0.5초, 쿨 14초 | **회오리** — 주변 밀아내기 넉백 + 속박 해제, 쿨 18초 |

- 입력은 `PlayerSwapHandItemsEvent`(Shift+F) / `PlayerDropItemEvent`(Shift+Q) + config 프리셋(`SHIFT_F`, `SHIFT_Q`, `SNEAK_JUMP`, `SNEAK_RIGHT_CLICK`)으로 바꿀 수 있습니다.
- 발동 성공·차단 시에만 이벤트를 취소합니다(무기 아님·미해금은 바닐라 동작 통과). 디바운스 기본 175ms.
- 차징 중(`isHandRaised`), 인벤토리 GUI 열림, 탈것, 크리에이티브/스펙테이터, 사망 시 무시합니다.
- 쿨타임은 자체 맵 + ActionBar(쿨타임 중일 때만 표시).
- 무기 숙련도 4계열 Lv.1~20: 필요 XP `round(100 × Lv^1.5)`, 처치 + 준 피해 비례, 같은 종 연속 처치 감쇠.

### 1-2. 무기 특수 인챈트 6종

| 인챈트 | 부여 | 효과 |
|---|---|---|
| 흡혈 | 검·도끼(철퇴 제외) | 타격당 +1 HP 회복, 내부 쿨 1초 |
| 번개 일격 | 검·도끼(철퇴 제외) | 20% 확률 `strikeLightningEffect`(피해 없음), 내부 쿨 3초, 스킬 피해 시 확률 절반 |
| 승천 | 철퇴 | 대상 띄움(0.9) + 낙하 피해, 보스·Warden·길들인 동물·주민·이름표·플레이어 제외, 대상당 내부 쿨 3초, 천장 체크 |
| 표식 | 활·석궁 | 맞힌 대상 발광(전원 공유) + 받는 피해 +10%, 8초 |
| 냉기 화살 | 활 | 착탄 지점 둔화 장판(`AreaEffectCloud`, 반경 2.5 · 5초 · 둔화 2초), 보호 구역 비활성 |
| 견인 | 창(삼지창 제외) | 적을 앞 2.5~3.0블록으로 끌어당김(벽 앞 정지·Spear 사각지대 방지 클램프), 보스·비행·중량(노크백 저항 ≥0.8) 제외, PvP 기본 제외 |

### 1-3. 방어구 특수 인챈트 4종

| 부위 | 인챈트 | 효과 |
|---|---|---|
| 투구 | 야간 투시 | 블록 밝기 < 7일 때만 야간 투시(파티클·아이콘 숨김) |
| 흉갑 | 생명력 | 최대 체력 +4 (+2하트) transient 모디파이어 |
| 바지 | 도약 | `JUMP_STRENGTH` +0.05 |
| 신발 | 신속 | 이동 속도 +8%, 피격 후 5초 비활성 |

- 특수 인챈트 북: 일반 `BOOK` + 인챈트 글로우 + PDC(`royrpg:skill_book`). 모루에서 장비 + 책 합성(1회용 소모, XP 비용 0).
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
- **Chop Tree 방어**: 밑둥 자연 토양 + 자연 잎(`Leaves#isPersistent() == false`) 4개 이상 + 직상방·대각 상향 우선 BFS(수평 반경 2/3 + 잎 인접 줄기만) + 비자연 건축 블록 2개 이상 인접 시 차단 + 가공목(판자·벗긴 원목) 제외 + 설치 블록 제외 + 64/128칸 캡.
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
# 결과: roy-core/build/libs/RoyCore-1.1.0.jar, roy-rpg/build/libs/RoyRPG-0.1.0.jar
```

- 요구: **JDK 25**, Paper **26.3** (build 278 검증), `RoyCore 1.1.0` 동반 설치(`plugin.yml` `depend: [RoyCore]`).
- 서버 `plugins/`에 `RoyCore-1.1.0.jar` + `RoyRPG-0.1.0.jar`를 함께 넣고 재시작합니다.
- `roy-core/src/main/resources/config.yml`의 `attendance.shop.skill_book_example`은 0.1.0부터 `enabled: true`, `cost: 60`(일평균 11코인 기준 약 5.5일치)으로 기본 제공됩니다. **기존 서버**는 `plugins/RoyCore/config.yml`에서 해당 항목의 `enabled`를 `true`로 바꾸고 `action: "royrpg:skill_book"`을 유지하면 됩니다.

---

## 3. 명령어 · 권한

| 명령어 | 설명 |
|---|---|
| `/royrpg status` (또는 `/royrpg`) | 무기 숙련도 4계열·보조직업·장착 특수 인챈트 상태 |
| `/royrpg info` | 버전·구현 범위·DB 테이블·캐시 상태 |
| `/royrpg reload` | config 재로드 (admin) |
| `/royrpg givebook <플레이어> <인챈트id\|이름> [수량]` | 특수 인챈트 북 지급 (admin) |
| `/royrpg xp <플레이어> <weapon\|job> <계열\|직업> <수치>` | XP 지급 (admin) |
| `/royrpg setlevel <플레이어> <weapon\|job> <계열\|직업> <레벨>` | 레벨 설정 (admin) |
| `/job status` | 보조직업 상태 |
| `/job list` | 직업별 해금 목록 |
| `/job choose <벌목꾼\|광부\|발굴가\|낚시꾼>` / `/job switch <직업>` | 직업 선택·전환 |

- 권한: `royrpg.use`(기본 true), `royrpg.admin`(기본 op).
- 인챈트 id: `lifesteal`, `lightning`, `ascend`, `mark`, `frost_arrow`, `pull`, `night_vision`, `health`, `jump`, `speed`.
- 무기 계열 id: `sword`, `axe_mace`, `bow_crossbow`, `spear_trident`. 직업 id: `lumberjack`, `miner`, `excavator`, `fisher`.

---

## 4. config 핵심 키 (`roy-rpg/config.yml`)

| 키 | 기본값 | 의미 |
|---|---|---|
| `protection.safe-radius` | 16.0 | 마을 중심·목적지 반경 보호 구역 (RoyCore 복귀 영역은 별도 자동) |
| `placed-block-cache.ttl-minutes` | 240 | 설치 블록 TTL 캐시 만료(분) |
| `weapon.max-level` / `xp-per-damage` / `xp-per-kill` | 20 / 0.25 / 12 | 무기 숙련도 |
| `skills.unlock-skill1-level` / `unlock-skill2-level` | 5 / 12 | 스킬 해금 레벨 |
| `skills.inputs.skill1` / `skill2` | `SHIFT_F` / `SHIFT_Q` | 입력 프리셋 |
| `skills.debounce-ms` | 175 | 디바운스 |
| `skills.cooldowns-seconds.*` | 표 참조 | 8종 스킬 쿨타임 |
| `enchants.max-trigger-per-item` / `max-total-per-item` | 2 / 4 | 인챈트 개수 상한 |
| `enchants.<id>.*` | | 각 인챈트 수치 |
| `jobs.xp-curve-base` / `xp-curve-exponent` / `xp-round-to` | 80 / 1.4 / 10 | 보조직업 XP 곡선 |
| `jobs.switch-cooldown-minutes` / `switch-combat-lock-seconds` | 15 / 10 | 직업 전환 제약 |
| `jobs.daily-coin-cap` | 5 | 보조직업 코인 일일 캡 |
| `jobs.lumberjack.*` / `miner.*` / `excavator.*` / `fisher.*` | | 직업별 범위·확률·쿨타임 |
| `skill-book-shop.enchant` / `pool` | `random` / 1차 10종 | 출석 상점 `royrpg:skill_book` 지급 대상 |

---

## 5. SQLite 테이블 (`roycore.db`, `royrpg_` 접두사)

| 테이블 | 내용 |
|---|---|
| `royrpg_weapon_proficiency` | `(player_uuid, category)` → `level`, `xp`, `updated_at` |
| `royrpg_jobs` | `(player_uuid, job)` → `level`, `xp`, `mastered`, `updated_at` |
| `royrpg_player_job` | `player_uuid` → `active_job`, `last_switch_at` |
| `royrpg_daily_coins` | `(player_uuid, day)` → `coins` (Asia/Seoul 날짜 기준) |

- RoyCore의 `DatabaseManager` 연결을 공유합니다. 무기 숙련도 XP는 30초마다 묶어서 저장하고, 종료·퇴장 시 즉시 저장합니다.

---

## 6. 구현 메모

- 속박은 `Attribute.MOVEMENT_SPEED` transient 모디파이어(`royrpg:root`, `ADD_SCALAR -1.0`)입니다. `setAI(false)`는 사용하지 않습니다. 재시작·청크 언로드 시 자동 해제되며, 사망·제거·텔레포트·회오리·플러그인 종료 시 명시적으로 해제합니다.
- 후방 사격 화살은 `launchProjectile`로 생성하므로 화살 PDC(`royrpg:shot_kind`, `royrpg:shot_enchants`)에 인챈트를 실어 `ProjectileHitEvent`에서 판정합니다. 픽업은 `PickupStatus.DISALLOWED`입니다.
- 표식의 발광은 Paper API 제약으로 전원 공유(`Entity#setGlowing`)이며 `enchants.mark-glow`로 끌 수 있습니다(끄면 피해 증가만 적용).
- 보호 구역은 RoyCore `PortalService.getReturnRegion()` + `getTownSpot()`/`getDestination()` 반경입니다. 코어는 수정하지 않았습니다.
- 채굴 속도 증가(광부 Lv.3·발굴가 Lv.3)는 Haste 효과로 구현했습니다.

---

## 7. 인게임 수동 테스트 체크리스트 (핵심)

1. `/royrpg givebook <닉> lifesteal` → 책 지급 확인 → 모루에 `IRON_SWORD` + 책 → 결과 아이템에 `✦ 흡혈` 로어 + 글로우 + XP 비용 0 → 꺼내면 책 소모, 같은 책 재적용 시 "이미 같은 특수 인챈트" 차단.
2. 같은 검에 `lightning` 추가(발동형 1/2) → 다른 검에 발동형 3개째 시도 시 상한 차단.
3. `/royrpg setlevel <닉> weapon sword 5` → `Shift+F` 검기(전방 몹 피해·벽 뒤 무피해), `Shift+Q`는 Lv.12 전까지 바닐라 드롭(미해금 통과) 확인, Lv.12에서 발도 대시 확인.
4. 각 계열 Lv.5/Lv.12 스킬 8종 발동·쿨타임 ActionBar·보호 구역(마을 반경 16) 비활성 확인.
5. `Shift+Q` 스킬 발동 시 스택 드롭이 취소되는지, 차징 중 활에서 스킬이 무시되는지 확인.
6. `/job choose 광부` → `/job status` → Shift+곡괭이 광맥 연쇄(내구도 감소·1 남으면 중단), Lv.10 `Shift+우클릭` 탐지 펄스(개인 전용 파티클·방향 안내·쿨 18초).
7. `/job choose 벌목꾼` + `setlevel job lumberjack 5` → Shift+도끼로 자연 참나무 Chop Tree(64칸 캡), 나무로 지은 집(판자·문 인접)에서 차단 메시지, 보호 구역 비활성.
8. Lv.8 자동 묘목(인벤토리 묘목 소모), Lv.10 2×2 거대 참나무 128칸 캡.
9. `/job choose 발굴가` Lv.8 Shift+삽 3×3, Lv.5 보물/ Lv.10 희귀 보상, `/job choose 낚시꾼` 입질 단축·이중 입질·희귀 어획·일일 코인 캡.
10. 직업 전환: 전투 중 차단(10초), 쿨타임 15분 문구, 첫 선택 무료.
11. 출석 상점(`/attendance shop`)에서 `특수 인챈트 북` 60코인 구매 → 1차 10종 중 1종 책 지급 → 모루 합성.
12. 서버 재시작 후 숙련도·직업 레벨·활성 직업 유지 확인.
