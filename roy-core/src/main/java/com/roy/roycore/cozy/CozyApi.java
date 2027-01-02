package com.roy.roycore.cozy;

import java.util.UUID;

/**
 * RoyCore 1.8.0 아늑함(Cozy) 공개 API — <b>RoyRPG → RoyCore 방향 조회만</b> 허용.
 *
 * <p>RoyCore는 RoyRPG를 참조하지 않는다. 다른 플러그인(RoyRPG · RoyVisual 등)은
 * {@code RoyCorePlugin.getInstance().getCozyApi()} 로 이 인터페이스를 얻어 사용한다.</p>
 *
 * <ul>
 *   <li>{@link #getHouseTier(UUID)} — 플레이어의 집 등급(0~5). 현재 서 있는 구역의 소유자·멤버면 그 구역,
 *       아니면 코지 월드(기본 Homestead)에서 소유한 구역의 등급. 없으면 0.</li>
 *   <li>{@link #getCampfireMultiplier(UUID)} — 모닥불 휴식 회복 배율(구역 소유자·멤버 중 <b>현재 위치 구역</b> 기준).
 *       Lv.1~5 = 1.10/1.15/1.20/1.30/1.40(설정 가능), 구역 밖·Lv.0·비활성 시 1.0.</li>
 *   <li>{@link #clearActiveBoon(UUID)} — 활성 외출 보너스를 해제하고 속성 보정을 제거한다(탑 입장 훅에서 RoyRPG가 호출).</li>
 * </ul>
 */
public interface CozyApi {
    /** 집 등급(0~5). 아늑함 비활성·구역 없음 → 0. */
    int getHouseTier(UUID playerId);

    /** 모닥불 휴식 회복 배율(기본 1.0). 현재 위치 구역의 소유자·멤버 기준. */
    double getCampfireMultiplier(UUID playerId);

    /**
     * 플레이어의 활성 외출 보너스를 해제하고 속성 보정을 제거합니다.
     *
     * @return 실제로 활성 보너스가 해제되었으면 true
     */
    boolean clearActiveBoon(UUID playerId);
}
