rootProject.name = "RoyMC"

// 1차 코어 모듈 — RoyCore 1.1.0 (공통 SQLite/PDC API, 출석부, 포탈)
include("roy-core")

// 2차 모듈 — RoyRPG 0.1.0 (무기 스킬·특수 인챈트 북·보조 직업)
include("roy-rpg")

// 3차 모듈 — 구현을 시작할 때 아래 주석을 해제하면 `./gradlew build`에 자동으로 포함됩니다.
include("roy-visual") // RoyVisual — 계절 파티클 (방글이 담당)

// 4차 모듈 — RoyMob 0.1.0 (필드 보스 4종 · 전용 강화재료 4종 · RoyRPG 무한의 탑 5/10층 연동)
include("roy-mob")
