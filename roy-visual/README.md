# roy-visual — RoyVisual 0.1.1 (Paper 26.3 / Java 25)

`RoyMC` 모노레포의 3차 모듈입니다. **계절 파티클**과 RoyRPG가 발행하는 **Frontier Wave 연출**, **무한의 탑 연출**을 담당합니다.
연출은 타이틀·파티클·사운드만 실행하며 게임 상태(웨이브·탑 진행)는 판단하지 않습니다.

| 항목 | 내용 |
|---|---|
| 모듈 이름 | `roy-visual` (Gradle 프로젝트 `:roy-visual`) |
| 플러그인 이름 (`plugin.yml` `name`) | **RoyVisual** |
| 현재 버전 | **0.1.1** (`roy-visual/build.gradle.kts` → `plugin.yml`의 `${version}` 치환) |
| 의존 | `compileOnly(project(":roy-core"))`, `compileOnly(project(":roy-rpg"))`, `plugin.yml`의 `depend: [RoyCore]` + `softdepend: [RoyRPG]` |
| 서버 설치 | `plugins/`에 `RoyCore-1.6.0.jar` · `RoyRPG-0.11.0.jar` · `RoyVisual-0.1.1.jar`를 함께 |

RoyRPG가 설치되지 않아도 계절 파티클은 정상 동작하며, RoyRPG가 있으면 Wave/Tower 연출 리스너가 함께 등록됩니다.

---

## 1. 기능

### 계절 파티클 (0.1.0)
- 게임 14일 = 1계절(56일 순환), `Haven` · `Homestead` · `Frontier` 월드에서만 동작합니다.
- 1초마다 플레이어 주변 반경 12블록에 플레이어당 최대 6개를 띄웁니다. 머리 위 최고 블록이 플레이어보다 높으면(실내) 생략합니다.
- 봄(낮에만 `CHERRY_LEAVES`) · 여름(밤에만 `FIREFLY`) · 가을(`FALLING_SPORE_BLOSSOM`) · 겨울(`SNOWFLAKE`, 비/눈 날씨엔 1/2).

### Wave 연출 (RoyRPG `RoyWave{Start,Step,Boss,End}Event`)
- 시작: 타이틀 `웨이브가 몰려옵니다` + 레이드 뿔피리 + 중심 반경 6블록 링 `FLAME`.
- 단계: 클리어 시점(`remainingCount == 0`)은 생략, 보스 웨이브는 `마지막 웨이브`, 일반은 `제 N / M 웨이브` 타이틀 + 링 `SOUL_FIRE_FLAME`.
- 보스: `보스 등장` 타이틀 + 엔더드래곤 포효 + 보스 위치 `EXPLOSION`·`SOUL`.
- 종료: `CLEARED`일 때만 `웨이브 클리어!` 타이틀 + 축하음 + `FIREWORK`.

### 무한의 탑 연출 (RoyRPG `RoyTower{Start,Floor,Revive,End}Event`)
- 시작: 사운드(`BLOCK_END_PORTAL_SPAWN`) + `PORTAL`(타이틀은 첫 `Floor`가 담당).
- 층 진입(`NORMAL` / `MID_BOSS` / `REST` / `BOSS`): 층 타이틀 + 테마 파티클. 테마별 파티클은 `nether`=FLAME · `ice`=SNOWFLAKE · `end`=PORTAL · `rest`=FLAME · 그 외=SOUL_FIRE_FLAME.
  `REST`는 `FLAME` + 캠프파이어 소리, `BOSS`는 `EXPLOSION` + 테마 파티클 + 엔더드래곤 포효.
- 부활: 대상 `부활!` 타이틀 + 토템 소리 + `TOTEM_OF_UNDYING`, 부활시킨 사람(대상과 다를 때)은 종소리 + `HEART`.
- 종료: 결과별 타이틀·사운드, `신기록!`이면 `FIREWORK`.

### 개인 토글 (유지)
- `/royvisual particles <on|low|off>` — 플레이어 PDC `royvisual:season_particles`에 저장(기본값 1).
  - `on`(1): 강화된 count 그대로. `low`(2): count의 1/2. `off`(0): 연출(타이틀·사운드·파티클) 0.
- `/royvisual season [set spring|summer|autumn|winter|auto]` — 현재 계절 확인 / 관리자(`royvisual.admin`) 강제 지정.

---

## 2. 0.1.1 — Tower/Wave 파티클 3배 강화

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

## 3. 설정 (`roy-visual/src/main/resources/config.yml`)

```yaml
season:
  days-per-season: 14
  worlds: [Haven, Homestead, Frontier]
particles:
  per-player-per-second: 6
  radius: 12
```

Tower/Wave 파티클 count는 설정 파일이 아니라 리스너의 `PARTICLE_MULTIPLIER = 3` 상수로 관리합니다.

---

## 4. 빌드·배포

```bash
./gradlew :roy-visual:build     # 저장소 루트에서
./gradlew clean build           # 3개 모듈 전체 (roy-core + roy-rpg + roy-visual)
```

→ `roy-visual/build/libs/RoyVisual-0.1.1.jar`가 생성됩니다. Paper 26.3 서버 `plugins/`에 `RoyCore-1.6.0.jar` · `RoyRPG-0.11.0.jar`와 함께 넣고 서버를 재시작하세요. jar는 저장소에 커밋하지 않습니다(zip 미생성).

---

## 5. 변경 이력

- **0.1.1 (2026-12-29)** — Tower/Wave 연출 파티클 count 3배 강화(`PARTICLE_MULTIPLIER = 3`, 개인 토글 유지). `roy-core/` · `roy-rpg/` · `resourcepack/` 무변경. 자동 검증: Paper 26.3 build 278 T014Test **67/67 ALL PASS**, 예외 0건.
- **Tower 연출 (2026-12-28, 0.1.0 유지)** — `RoyTower{Start,Floor,Revive,End}Event` 4종 타이틀·파티클·사운드, 개인 토글. Start 타이틀 제거(첫 `Floor` 타이틀에 덮이던 문제 수정).
- **Wave 연출 (2026-12-27, 0.1.0 유지)** — `RoyWave{Start,Step,Boss,End}Event` 4종 타이틀·파티클·사운드, 개인 토글. 클리어 Step 중복 타이틀 수정.
- **0.1.0 (2026-12-27)** — 계절 파티클(게임 14일 주기, 본 월드 3개, 개인 토글 `on|low|off`).
