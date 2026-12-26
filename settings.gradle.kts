rootProject.name = "RoyMC"

// 1차 코어 모듈 — RoyCore 1.1.0 (공통 SQLite/PDC API, 출석부, 포탈)
include("roy-core")

// 2·3차 모듈 — 각 폴더의 README에 계획 범위와 의존 설정을 정리해 두었습니다.
// 구현을 시작할 때 아래 주석을 해제하면 `./gradlew build`에 자동으로 포함됩니다.
// include("roy-rpg")    // RoyRPG    — 보조 직업, 스킬, 특수 인챈트 북
// include("roy-visual") // RoyVisual — 계절, 코스튬 (리소스팩·패킷 의존)
