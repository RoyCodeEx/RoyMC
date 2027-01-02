# RoyVisual CHANGELOG

`roy-visual` 모듈(RoyVisual)의 버전별 변경 이력을 최신순으로 정리한 문서입니다. 현재 기능·설정·빌드 문서는 [`README.md`](README.md)를 참고하세요.

전체 모듈 통합 변경 이력은 루트 [`CHANGELOG.md`](../CHANGELOG.md)에 있습니다.

---

## 3. 0.2.2 — 묘비 추적 개인 전용 방향 홀로그램

RoyCore 1.8.2의 `GraveApi.trackingTarget(UUID)`·`setTrackingHook(Consumer<UUID>)`를 사용해, GUI·명령으로 묘비를 추적하며 **걸어서 이동할 때** 본인 화면에만 보이는 방향 홀로그램을 띄웁니다.

- **`com.roy.royvisual.track.GraveTrackVisualService`** — 5틱(0.25초)마다 추적자별 갱신: 눈앞 `grave-tracking.distance: 4.0`블록(묘비 방향)에 `TextDisplay`(묘비 #id · 거리 m · 8방위) + `ItemDisplay`(ARROW, 묘비 방향으로 회전) · `billboard CENTER`(글자) · `setVisibleByDefault(false)` + `player.showEntity(plugin, entity)`로 **본인 전용** · `setPersistent(false)` + 태그 `roymc_grave_track_visual`(기동 시 잔여 정리).
- **즉시 제거**: 추적 해제·회수·만료(`setTrackingHook`), 묘비까지 `hide-distance: 5.0`블록 이하 도착, 다른 월드(→ actionbar 폴백), 로그아웃·사망·월드 변경·텔레포트.
- **config** `grave-tracking.{enabled,interval-ticks,distance,hide-distance,arrow,arrow-scale,text}` · RoyCore `graves.tracker.visual-hologram`·`GraveApi.isEnabled()`도 true일 때만 동작. RoyVisual이 없어도 RoyCore의 actionbar 추적·회수는 정상.
- **검증**: `T031Test` visual-hologram 14/14 PASS(본인만 표시·위치 4블록 전방·거리/방위 문구·이동 추적·도착/해제/회수/월드/종료 즉시 제거·config OFF) · RoyVisual 없이 `T031NoVisTest` 178/178 PASS.

## 2. 0.2.1 — 에고 5종 고유 스킬 연출 (색·형태·스킬키 구분)

`EgoVisualListener`(0.2.0)의 에고별 단일 파티클 버스트를 **에고 5종 고유 연출**로 확장했습니다. 이벤트 계약(`RoyEgoSkillEvent.getEgoId()/getSkillKey()/getLevel()/getOrigin()`, `RoyEgoEnhanceEvent.isSuccess()`)은 0.12.2 그대로이며 시그니처 변경이 없습니다. 파티클은 시전자 본인에게만 `player.spawnParticle`로 전송하고, 개인 토글(`/royvisual particles on|low|off` → PDC `royvisual:season_particles`)을 그대로 존중합니다(off 0개 · low 각 count의 1/2 최소 1 · on 전체). `getLevel()`(강화 단계 0~5)이 높을수록 count가 커집니다.

| 에고 (`getEgoId()`) | 파티클 | DUST 색 | 스킬키별 형태 |
|---|---|---|---|
| `flame_sword` (적염도) | `FLAME` `SOUL_FIRE_FLAME` `LAVA` | `#FF7A1A` `#FFC24A` | `flame_path` 전방 불길(FLAME+SMALL_FLAME) · `flame_whirlwind` 반경 3.0 불길 고리 |
| `thunder_axe` (천뢰부) | `ELECTRIC_SPARK` `END_ROD` | `#7CE8FF` `#FFFFFF` | `chain_lightning` 전방 지그재그 번개줄기 · `thunder_strike` 낙뢰 기둥 + 반경 3.0 고리 |
| `frost_bow` (빙월궁) | `SNOWFLAKE` `WHITE_ASH` | `#E0F2FE` `#38BDF8` | `frost_burst` 전방 직선 연발 · `frost_field` 반경 3.0 서리 장판 고리 |
| `jincheon` (진천) | `CRIT` `SWEEP_ATTACK` `CLOUD` | `#C9A227` `#8A6A12` `#F2F2F2` | `shockwave` 반경 3.5 충격파 고리 + `EXPLOSION` · `cheonbung` 회오리(CLOUD+암금 DUST 나선) |
| `god_eater` (갓이터) | `SMOKE` `WITCH` `SCULK_SOUL` | `#7B3FE4` `#B47CFF` | `corrosive_slash` 전방 부채꼴 참격(SWEEP_ATTACK) · `devour` 회복 오라(`REVERSE_PORTAL` `HEART` `#E2CCFF`) |
| 그 외/빈 값 | `CRIT` | — | 0.2.0 폴백 그대로 (`60 + 강화단계×15`, offset 1.2·0.8·1.2, extra 0.06) |

- 강화(`RoyEgoEnhanceEvent`)는 0.2.0 그대로입니다 — 성공 `FIREWORK` · 실패 `SMOKE`, 플레이어 위치 `+1.5`, on 120 / low 40 / off 0.
- 자동 검증: Paper 26.3 build 278(RoyCore 1.7.3 + RoyRPG 0.12.2 + RoyVisual 0.2.1 + T016Test) **153/153 ALL PASS**, 예외 0건(에고 5종×스킬 10종 시그니처·스킬키 구분, on/low/off/미설정/혼합 토글, 강화, 폴백, 타인 0개, DUST 색상 포함).
- 버전: `roy-visual/build.gradle.kts` `0.2.0 → 0.2.1`. `RoyRPG` 미설치 단독 로드에서는 0.2.0과 동일하게 `EgoVisualListener`를 등록하지 않습니다.

---

## 2. 0.2.0 — 에고 스킬·강화 연출

`EgoVisualListener`가 RoyRPG의 에고 이벤트 2종을 받아 발동 순간 1회성 버스트를 추가합니다. RoyRPG의 기존 상시 오라(`EgoAuraService`)·스킬 자체 파티클(`EgoSkillService`)과 겹치지 않게 짧은 버스트만 얹습니다. `RoyVisualPlugin.onEnable()`의 RoyRPG 활성 블록에서 `new EgoVisualListener(this::effectToggle)`로 등록합니다(`RoyRPG` 미설치 단독 로드에서는 등록하지 않음).

### 스킬 (`RoyEgoSkillEvent`)

| 에고 무기 (`getEgoId()`) | 파티클 | on(1) count | low(2) count | off(0) |
|---|---|---:|---:|---:|
| `flame_sword` (적염도) | `FLAME` | 60 + 강화단계×15 | 20 + 강화단계×15 | 0 |
| `thunder_axe` (천뢰부) | `ELECTRIC_SPARK` | 60 + 강화단계×15 | 20 + 강화단계×15 | 0 |
| `frost_bow` (빙월궁) | `SNOWFLAKE` | 60 + 강화단계×15 | 20 + 강화단계×15 | 0 |
| `god_eater` (갓이터) | `SMOKE` | 60 + 강화단계×15 | 20 + 강화단계×15 | 0 |
| `jincheon` (진천)·그 외 | `CRIT` | 60 + 강화단계×15 | 20 + 강화단계×15 | 0 |

- 위치는 `getOrigin() + (0, 1, 0)`(시전자 위치), offset 1.2 · 0.8 · 1.2, extra 0.06.
- `getSkillKey()` 10종(`flame_path` · `flame_whirlwind` · `chain_lightning` · `thunder_strike` · `frost_burst` · `frost_field` · `shockwave` · `cheonbung` · `corrosive_slash` · `devour`) 모두 같은 분기를 탑니다(파티클은 `getEgoId()` 기준).
- `getLevel()`(강화 단계 0~5)이 높을수록 count가 커집니다.

### 강화 (`RoyEgoEnhanceEvent`)

| 결과 | 파티클 | on(1) | low(2) | off(0) |
|---|---|---:|---:|---:|
| 성공 (`isSuccess() == true`) | `FIREWORK` | 120 | 40 | 0 |
| 실패 (`isSuccess() == false`) | `SMOKE` | 120 | 40 | 0 |

- 위치는 플레이어 위치 `+ (0, 1.5, 0)`, offset 1.0 · 1.0 · 1.0, extra 0.08.

---

## 2-1. 0.1.1 — Tower/Wave 파티클 3배 강화

`TowerVisualListener`·`WaveVisualListener`에 `PARTICLE_MULTIPLIER = 3`을 두고 모든 `spawnParticle` count를 3배로 올렸습니다. 개인 토글 가드(끄기 0, 줄이기 1/2)는 그대로입니다.

### Tower (`TowerVisualListener` — `burst`, 한 지점에서 터짐)

| 시점 | 조건 | 파티클 | 0.1.0 | **0.1.1 (on)** | low(2) |
|---|---|---|---:|---:|---:|
| Start | 참가자 | `PORTAL` | 40 | **120** | 60 |
| Floor | NORMAL(기본) | 테마 파티클 | 20 | **60** | 30 |
| Floor | REST | `FLAME` | 20 | **60** | 30 |
| Floor | MID_BOSS | 테마 파티클 | 30 | **90** | 45 |
| Floor | BOSS | `EXPLOSION` | 12 | **36** | 18 |
| Floor | BOSS | 테마 파티클 | 30 | **90** | 45 |
| Revive | 부활 대상 | `TOTEM_OF_UNDYING` | 40 | **120** | 60 |
| Revive | 부활시킨 사람(대상과 다를 때) | `HEART` | 10 | **30** | 15 |
| End | 신기록일 때 | `FIREWORK` | 40 | **120** | 60 |

### Wave (`WaveVisualListener` — `ring` / `burst`)

| 시점 | 조건 | 방식·파티클 | 0.1.0 | **0.1.1 (on)** | low(2) |
|---|---|---|---:|---:|---:|
| Start | 참가자 | 링 `FLAME` | 40 | **120** | 60 |
| Step | `remainingCount > 0` 참가자 | 링 `SOUL_FIRE_FLAME` | 24 | **72** | 36 |
| Boss | 참가자 | `EXPLOSION` | 12 | **36** | 18 |
| Boss | 참가자 | `SOUL` | 30 | **90** | 45 |
| End | `CLEARED` 참가자 | `FIREWORK` | 40 | **120** | 60 |

- `ring`은 중심(반경 6블록) 둘레에 점 하나씩(count 1) 뿌리는 방식이라, 3배는 점 개수가 3배가 됩니다(120점 ≈ 0.31블록 간격, low 60점은 기존 on과 같은 밀도).
- `off`(0)는 기존과 같이 타이틀·사운드·파티클 모두 0입니다.

---

## 버전별 요약


- **0.2.0 (2026-12-30)** — 에고 스킬·강화 연출 추가(`EgoVisualListener`, `RoyEgoSkillEvent`·`RoyEgoEnhanceEvent`, 개인 토글 on/low/off). `roy-core/` · `roy-rpg/` · `resourcepack/` 무변경. 자동 검증: Paper 26.3 build 278 T015Test **73/73 ALL PASS**, 예외 0건.
- **0.1.1 (2026-12-29)** — Tower/Wave 연출 파티클 count 3배 강화(`PARTICLE_MULTIPLIER = 3`, 개인 토글 유지). `roy-core/` · `roy-rpg/` · `resourcepack/` 무변경. 자동 검증: Paper 26.3 build 278 T014Test **67/67 ALL PASS**, 예외 0건.
- **Tower 연출 (2026-12-28, 0.1.0 유지)** — `RoyTower{Start,Floor,Revive,End}Event` 4종 타이틀·파티클·사운드, 개인 토글. Start 타이틀 제거(첫 `Floor` 타이틀에 덮이던 문제 수정).
- **Wave 연출 (2026-12-27, 0.1.0 유지)** — `RoyWave{Start,Step,Boss,End}Event` 4종 타이틀·파티클·사운드, 개인 토글. 클리어 Step 중복 타이틀 수정.
- **0.1.0 (2026-12-27)** — 계절 파티클(게임 14일 주기, 본 월드 3개, 개인 토글 `on|low|off`).
