# roy-rpg — RoyRPG (2차 모듈, 예정)

`RoyMC` 모노레포의 2차 모듈입니다. 아직 코드는 없고 **계획 범위와 활성화 방법만** 정리해 둔 상태입니다.
빈 플러그인 jar가 생기지 않도록 루트 `settings.gradle.kts`에서 `include("roy-rpg")`가 주석 처리되어 있습니다.

---

## 계획 범위

- **보조 직업** — 서버 내 보조 직업(예: 채광 등)과 직업별 보상·성장 요소
- **스킬** — 직업별 스킬과 쿨타임·발동 조건
- **특수 인챈트 북** — 아이템에 특수 인챈트를 부여하는 소모품

### RoyCore와의 관계

| 항목 | 내용 |
|---|---|
| 모듈 이름 | `roy-rpg` (Gradle 프로젝트 `:roy-rpg`) |
| 플러그인 이름 (`plugin.yml` `name`) | **RoyRPG** |
| 의존 | `compileOnly(project(":roy-core"))`, `plugin.yml`의 `depend: [RoyCore]` |
| 서버 설치 | `plugins/`에 `RoyCore-1.1.0.jar` + `RoyRPG-<version>.jar`를 함께 |

RoyCore가 열어 둔 공개 API를 그대로 사용합니다 ([`roy-core/README.md`](../roy-core/README.md) 9장):

- `RoyCorePlugin.getInstance()` — 코어 플러그인 인스턴스
- `core.getDatabaseManager()` — 공용 SQLite (`query` / `execute` / `transaction`)
- `core.getAttendanceService()` — 출석 코인 잔액 `getBalance` / `addCoins` / `trySpendCoins`, 아이템 안전 지급 `grantItemSafely`
- `core.getAttendanceShop()` — 출석 상점에 `royrpg:*` 핸들러/가드 등록 (`registerHandler`, `registerGuard`)
- `core.getKeys()` / `RoyCoreKeys.of(this, ...)` — 공용 NamespacedKey (`royrpg_skill_cooldown` 등)

---

## 활성화 방법

### 1) 루트 `settings.gradle.kts`에서 주석 해제

```kotlin
include("roy-rpg")    // RoyRPG — 보조 직업, 스킬, 특수 인챈트 북
```

### 2) `roy-rpg/build.gradle.kts` 생성

```kotlin
plugins {
    java
}

group = "com.roy.royrpg"
version = "0.1.0"

dependencies {
    compileOnly(project(":roy-core"))                         // RoyCore 공개 API (jar에 번들하지 않음)
    compileOnly("io.papermc.paper:paper-api:26.3.build.+")
}

base {
    archivesName.set("RoyRPG")
}

tasks.processResources {
    val props = mapOf("version" to project.version.toString())
    inputs.properties(props)
    filesMatching("plugin.yml") {
        expand(props)
    }
}
```

- 저장소(`mavenCentral`, PaperMC)·Java 25 툴체인·UTF-8 인코딩은 루트 `build.gradle.kts`의 `subprojects` 블록이 자동 적용합니다. 다시 적지 않아도 됩니다.
- 다른 Paper API가 필요하면 `roy-core/build.gradle.kts`처럼 `compileOnly`로 추가합니다.

### 3) `roy-rpg/src/main/resources/plugin.yml`

```yaml
name: RoyRPG
version: '${version}'
main: com.roy.royrpg.RoyRPGPlugin
depend: [RoyCore]
api-version: '26.3'
```

`depend: [RoyCore]`로 서버 로드 순서가 보장됩니다(RoyCore가 먼저 활성화).

### 4) 빌드·배포

```bash
./gradlew :roy-rpg:build          # 저장소 루트에서
./gradlew build                   # include된 모든 모듈 (roy-core + roy-rpg)
```

→ `roy-rpg/build/libs/RoyRPG-0.1.0.jar` 가 생성됩니다. Paper 26.3 서버 `plugins/`에 `RoyCore-1.1.0.jar`와 함께 넣고 서버를 재시작하세요.

---

## 참고

- 의존 방향은 항상 `roy-rpg` → `roy-core` 한쪽입니다. `roy-core`는 `roy-rpg`를 참조하지 않습니다.
- 출석 코인 지급·상점 사용 예시는 `roy-core/README.md` 9장(public API)과 `config.yml`의 `attendance.shop` 항목을 참고하세요.
