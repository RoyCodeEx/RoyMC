# roy-visual — RoyVisual (3차 모듈, 예정)

`RoyMC` 모노레포의 3차 모듈입니다. 아직 코드는 없고 **계획 범위와 활성화 방법만** 정리해 둔 상태입니다.
빈 플러그인 jar가 생기지 않도록 루트 `settings.gradle.kts`에서 `include("roy-visual")`가 주석 처리되어 있습니다.

---

## 계획 범위

- **계절(Season)** — 서버 월드의 계절 연출·변화
- **코스튬** — 플레이어 외형 코스튬

두 기능 모두 **리소스팩·패킷 의존** 요소(클라이언트 표시용 리소스팩, 패킷 리스너/채널)를 포함할 예정입니다. Paper 26.3 / 클라이언트 버전 호환성과 서버 성능을 확인한 뒤 범위를 확정합니다.

### RoyCore와의 관계

| 항목 | 내용 |
|---|---|
| 모듈 이름 | `roy-visual` (Gradle 프로젝트 `:roy-visual`) |
| 플러그인 이름 (`plugin.yml` `name`) | **RoyVisual** |
| 의존 | `compileOnly(project(":roy-core"))`, `plugin.yml`의 `depend: [RoyCore]` |
| 서버 설치 | `plugins/`에 `RoyCore-1.1.0.jar` + `RoyVisual-<version>.jar`를 함께 |

RoyCore가 열어 둔 공개 API를 사용합니다 ([`roy-core/README.md`](../roy-core/README.md) 9장):

- `RoyCorePlugin.getInstance()` — 코어 플러그인 인스턴스
- `core.getDatabaseManager()` — 공용 SQLite (`query` / `execute` / `transaction`) — 해금 상태·코스튬 보유 등 저장
- `core.getAttendanceService()` — 출석 코인 잔액 `getBalance` / `addCoins` / `trySpendCoins`, 아이템 안전 지급 `grantItemSafely`
- `core.getAttendanceShop()` — 출석 상점에 `royvisual:*` 핸들러/가드 등록 (`registerHandler`, `registerGuard`)
- `core.getKeys()` / `RoyCoreKeys.of(this, ...)` — 공용 NamespacedKey

---

## 활성화 방법

### 1) 루트 `settings.gradle.kts`에서 주석 해제

```kotlin
include("roy-visual") // RoyVisual — 계절, 코스튬 (리소스팩·패킷 의존)
```

### 2) `roy-visual/build.gradle.kts` 생성

```kotlin
plugins {
    java
}

group = "com.roy.royvisual"
version = "0.1.0"

dependencies {
    compileOnly(project(":roy-core"))                         // RoyCore 공개 API (jar에 번들하지 않음)
    compileOnly("io.papermc.paper:paper-api:26.3.build.+")
}

base {
    archivesName.set("RoyVisual")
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
- 패킷 처리에 추가 라이브러리(예: ProtocolLib 등)가 필요하면 `compileOnly`로 선언하고 서버 `plugins/`에도 함께 설치합니다.

### 3) `roy-visual/src/main/resources/plugin.yml`

```yaml
name: RoyVisual
version: '${version}'
main: com.roy.royvisual.RoyVisualPlugin
depend: [RoyCore]
api-version: '26.3'
```

`depend: [RoyCore]`로 서버 로드 순서가 보장됩니다(RoyCore가 먼저 활성화).

### 4) 빌드·배포

```bash
./gradlew :roy-visual:build       # 저장소 루트에서
./gradlew build                   # include된 모든 모듈 (roy-core + 활성화한 모듈)
```

→ `roy-visual/build/libs/RoyVisual-0.1.0.jar` 가 생성됩니다. Paper 26.3 서버 `plugins/`에 `RoyCore-1.1.0.jar`와 함께 넣고 서버를 재시작하세요.

---

## 참고

- 의존 방향은 항상 `roy-visual` → `roy-core` 한쪽입니다. `roy-core`는 `roy-visual`을 참조하지 않습니다.
- 리소스팩 배포 방식(서버 자동 적용 vs. 수동 설치)과 패킷 사용 여부는 구현 시작 시 Paper 26.3 문서·테스트 서버로 먼저 검증합니다.
