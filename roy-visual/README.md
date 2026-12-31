# roy-visual — RoyVisual 0.2.1 (Paper 26.3 / Java 25)

`RoyMC` 모노레포의 3차 모듈입니다. **계절 파티클**과 RoyRPG가 발행하는 **Frontier Wave 연출**, **무한의 탑 연출**, **에고 스킬·강화 연출**을 담당합니다.
연출은 타이틀·파티클·사운드만 실행하며 게임 상태(웨이브·탑 진행)는 판단하지 않습니다.

| 항목 | 내용 |
|---|---|
| 모듈 이름 | `roy-visual` (Gradle 프로젝트 `:roy-visual`) |
| 플러그인 이름 (`plugin.yml` `name`) | **RoyVisual** |
| 현재 버전 | **0.2.1** (`roy-visual/build.gradle.kts` → `plugin.yml`의 `${version}` 치환) |
| 의존 | `compileOnly(project(":roy-core"))`, `compileOnly(project(":roy-rpg"))`, `plugin.yml`의 `depend: [RoyCore]` + `softdepend: [RoyRPG]` |
| 서버 설치 | `plugins/`에 `RoyCore-1.7.3.jar` · `RoyRPG-0.12.2.jar` · `RoyVisual-0.2.1.jar`를 함께 |

RoyRPG가 설치되지 않아도 계절 파티클은 정상 동작하며, RoyRPG가 있으면 Wave/Tower/Ego 연출 리스너가 함께 등록됩니다.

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

### 에고 스킬·강화 연출 (RoyRPG `RoyEgo{Skill,Enhance}Event`, 0.2.0 → 0.2.1)
- 스킬(`RoyEgoSkillEvent`): 시전자 위치 `origin + (0,1,0)`에 **에고 5종 고유 연출**(파티클 종류·DUST 색·형태)을 1회 실행하고 `getSkillKey()`로 같은 무기의 두 스킬도 구분합니다.
  - 🔥 `flame_sword`(적염도): `FLAME`·`SOUL_FIRE_FLAME`·`LAVA` + 주황 DUST `#FF7A1A`/`#FFC24A` — `flame_path`는 전방 불길(FLAME+SMALL_FLAME), `flame_whirlwind`는 반경 3.0 불길 고리.
  - ⚡ `thunder_axe`(천뢰부): `ELECTRIC_SPARK`·`END_ROD` + 청백 DUST `#7CE8FF`/`#FFFFFF` — `chain_lightning`은 전방 지그재그 번개줄기, `thunder_strike`는 낙뢰 기둥 + 반경 3.0 고리.
  - ❄ `frost_bow`(빙월궁): `SNOWFLAKE`·`WHITE_ASH` + 서리 DUST `#E0F2FE`/`#38BDF8` — `frost_burst`는 전방 직선 연발, `frost_field`는 반경 3.0 서리 장판 고리.
  - ⚔ `jincheon`(진천): `CRIT`·`SWEEP_ATTACK`·`CLOUD` + 암금색 DUST `#C9A227`/`#8A6A12`·백색 `#F2F2F2` — `shockwave`는 반경 3.5 충격파 고리 + `EXPLOSION`, `cheonbung`은 중심으로 휘몰리는 회오리.
  - 🌑 `god_eater`(갓이터): `SMOKE`·`WITCH`·`SCULK_SOUL` + 보라 DUST `#7B3FE4`/`#B47CFF` — `corrosive_slash`(부식의 참격)는 전방 부채꼴 참격(`SWEEP_ATTACK`), `devour`(포식)는 회복 오라(`REVERSE_PORTAL`·`HEART`·연자주 DUST `#E2CCFF`).
  - 알 수 없는 `egoId`는 `CRIT` 폴백(60 + 강화단계×15).
- 강화(`RoyEgoEnhanceEvent`, 0.2.0 그대로): `isSuccess()`가 `true`면 `FIREWORK`, `false`면 `SMOKE`를 플레이어 위치 `+1.5`에 1회 버스트(on 120 / low 40 / off 0).
- 개인 토글(`/royvisual particles on|low|off`)을 그대로 존중합니다 — `off` 0개, `low` 각 count의 1/2(최소 1), `on` 전체. 파티클은 해당 플레이어에게만 표시됩니다.

### 개인 토글 (유지)
- `/royvisual particles <on|low|off>` — 플레이어 PDC `royvisual:season_particles`에 저장(기본값 1).
  - `on`(1): 강화된 count 그대로. `low`(2): count의 1/2. `off`(0): 연출(타이틀·사운드·파티클) 0.
- `/royvisual season [set spring|summer|autumn|winter|auto]` — 현재 계절 확인 / 관리자(`royvisual.admin`) 강제 지정.

---

## 2. 변경 이력

버전별 상세 변경 이력은 [`roy-visual/CHANGELOG.md`](CHANGELOG.md)에 분리해 두었습니다.

- **현재 버전**: `0.2.1` — 에고 5종 고유 스킬 연출(색·형태·스킬키 구분, 갓이터 `corrosive_slash`/`devour` 포함)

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

→ `roy-visual/build/libs/RoyVisual-0.2.1.jar`가 생성됩니다. Paper 26.3 서버 `plugins/`에 `RoyCore-1.7.3.jar` · `RoyRPG-0.12.2.jar`와 함께 넣고 서버를 재시작하세요. jar는 저장소에 커밋하지 않습니다(zip 미생성).

---
