# RoyVisual CHANGELOG

`roy-visual` 모듈(RoyVisual)의 버전별 변경 이력을 최신순으로 정리한 문서입니다. 현재 기능·설정·빌드 문서는 [`README.md`](README.md)를 참고하세요.

전체 모듈 통합 변경 이력은 루트 [`CHANGELOG.md`](../CHANGELOG.md)에 있습니다.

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
