# RoyMob CHANGELOG

`roy-mob` 모듈(RoyMob)의 버전별 변경 이력을 최신순으로 정리한 문서입니다. 현재 기능·설정·API 문서는 [`README.md`](README.md)를 참고하세요.

전체 모듈 통합 변경 이력은 루트 [`CHANGELOG.md`](../CHANGELOG.md)에 있습니다.

---

## 1. 0.1.0 — 신규 4번째 모듈 (필드 보스 4종 · 전용 강화재료 4종 · Frontier 바이옴 스폰 · `RoyMobApi`)

`roy-mob/` 모듈을 새로 만들었습니다. `softdepend: [RoyCore, RoyRPG, RoyVisual]` — 하드 의존 없이 단독 기동되며, `RoyRPG`에는 `softdepend: [RoyMob]`로 약하게 붙습니다.

| 항목 | 내용 |
|---|---|
| 보스 4종 (동급 기본 스펙) | `ignis` 염화의 군주 이그니스(`WITHER_SKELETON`·빨강) · `gigantos` 대지의 거신 기간토스(`IRON_GOLEM`·노랑) · `ragnar` 뇌신 라그나르(`VINDICATOR`·파랑) · `nivea` 설원의 여왕 니베아(`STRAY`·흰색). 공통 `max-health 600` · `attack-damage 14` · `armor 8` · `knockback-resistance 0.7` · `movement-speed 0.28` · `GENERIC_SCALE 2.6` · `follow-range 48`. 배율 공통: HP `min(1024, 600×배율)`(바닐라 상한) · 공격력 `14×(1+(배율−1)×0.5)`. |
| 패턴 3종 + 최종 페이즈 | 보스별 3패턴(장판 예고 → 발동 사이클, `interval-ticks 70`·`telegraph-ticks 30`) · HP ≤ 30%에서 최종 페이즈(패턴 간격 ×0.7 · 범위 ×1.35 · 보스별 전용 연출: 이그니스 전신 발화 `setVisualFire` · 기간토스 붕괴 파티클 + 공속 ↑ · 라그나르 다중 `strikeLightningEffect` · 니베아 전장 빙결 둔화). |
| 지형 무변경 보장 | 모든 연출은 파티클·사운드·투사체(눈덩이 얼음 창)·임시 FallingBlock(착지 `EntityChangeBlockEvent` 취소)·`strikeLightningEffect`만 사용 · 블록 파괴/설치/점화 코드 0 · 보스 환경 피해 면역(낙하·불·용암·익사·동결 등) · 보스는 플레이어만 노리고 보스끼리/일반 몹 간 피해 차단(`EntityTargetLivingEntityEvent`·`EntityDamageByEntityEvent`). |
| 전용 강화재료 4종 | `ember_core`(염화의 핵) · `colossus_heart`(거신의 심장) · `storm_essence`(뇌신의 정수) · `frost_crystal`(빙결의 결정) — PDC `roymc:mob_material` + `item_model roymc:<id>`(리소스팩 v2.3.0) + 글로우. 처치 시 1개 드랍(`dropReward` · 킬러가 있으면 RoyCore `grantItemsSafely`, 없거나 RoyCore 미설치면 월드 드랍 폴백). |
| 필드 보스 스폰 | `allowed-worlds: [Frontier]` · `forbidden-worlds: [Homestead]`(금지 우선 · 이중 검사) · 바이옴 가중치(ignis 네더/배드랜드/사막 · gigantos 산악/고지대/동굴 · ragnar 평원/고원 + 폭풍 ×2/천둥 ×3 · nivea 설원/빙하) · 매칭 없으면 `fallback-random` · `interval-seconds 3600` · 근처 플레이어(`nearby-radius 64`) 있을 때만 · 24~48블록 거리 · `max-active 1` · 서버 알림 + 좌표 힌트. |
| 교체 스위치 | **`replace-awakening-stone: false`**(기본 — 기존 각성석과 병행). `true`면 RoyRPG 강화 모루/`EgoService.enhance`에서 해당 무기의 전용 재료를 각성석 대신 소모 가능. `RoyMobApi.replaceAwakeningStone()`·`isEgoMaterial(item, egoId)` 제공. |
| 명령어·GUI | `/roymob spawn <id> [배율]` · `clear` · `list` · `gui`(OP 보스 테스트 27칸) · `info` (`roymob.admin` = OP). 탭 완성 지원. |
| 공개 API | `RoyMobApi`를 `ServicesManager`에 등록 — 소환/제거/목록/재료 생성/판정/에고 무기 매핑/강제 패턴·최종 페이즈. |
| 설정 | `config-version: 1` 신규 `config.yml` (`boss.base` · `multiplier-atk-factor` · `final-phase-*` · `bossbar` · `patterns` · `bosses` · `materials` · `replace-awakening-stone` · `field-boss` · `messages`). DB 없음. |
| 자동 검증 | Paper 26.3 build 278 · `T018Test`(4모듈 동시) **206/206 PASS**(보스·패턴·최종 페이즈·지형 0 diff·FIRE 0·드랍·필드·탑 연동·교환권·패널·강화 대체) · `T018SoloMob`(RoyMob 단독) **18/18 PASS** · `T018NoMob`(미설치 폴백) **22/22 PASS** + 0.13.0 config 승계 **24/24 PASS** · 컴파일 경고·에러 0건. |
