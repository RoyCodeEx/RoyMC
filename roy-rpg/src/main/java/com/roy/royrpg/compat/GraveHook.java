package com.roy.royrpg.compat;

import com.roy.roycore.RoyCorePlugin;
import java.lang.reflect.Method;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * RoyRPG 0.15.5 — RoyCore 1.8.2 자체 묘비({@code GraveApi}) 연동 훅(약 40줄).
 *
 * <p>의존 방향은 <b>RoyRPG → RoyCore 조회만</b>입니다. RoyCore가 구버전(1.8.1 이하)이거나
 * {@code getGraveApi()}가 없어도 예외 없이 조용히 건너뜁니다.</p>
 *
 * <ul>
 *   <li>{@code registerExclusion("royrpg:tower", towerService::isParticipant)} — 무한의 탑 참가 중 사망은 묘비 미생성.</li>
 *   <li>{@code registerTeleportBlocker("royrpg:tower", towerService::isParticipant)} — 탑 참가 중 귀환 주문서 이동 차단.</li>
 * </ul>
 */
public final class GraveHook {
    private static volatile boolean resolved;
    private static volatile boolean registered;
    private static volatile Object api;

    private GraveHook() {
    }

    /**
     * RoyCore GraveApi에 탑 제외·텔레포트 차단 훅을 등록합니다.
     *
     * @param isTowerParticipant {@code TowerService::isParticipant}
     * @return 등록 성공 여부(RoyCore 구버전이면 false)
     */
    public static synchronized boolean register(Predicate<UUID> isTowerParticipant) {
        if (registered) {
            return true;
        }
        resolved = true;
        try {
            RoyCorePlugin core = RoyCorePlugin.instanceOrNull();
            if (core == null) {
                return false;
            }
            Method getter = core.getClass().getMethod("getGraveApi");
            Object value = getter.invoke(core);
            if (value == null) {
                return false;
            }
            Method exclusion = value.getClass().getMethod("registerExclusion", String.class, Predicate.class);
            Method blocker = value.getClass().getMethod("registerTeleportBlocker", String.class, Predicate.class);
            exclusion.invoke(value, "royrpg:tower", isTowerParticipant);
            blocker.invoke(value, "royrpg:tower", isTowerParticipant);
            api = value;
            registered = true;
            return true;
        } catch (Throwable ignored) {
            // RoyCore 구버전(1.8.1 이하) 또는 API 없음 → 조용히 건너뜀
            api = null;
            registered = false;
            return false;
        }
    }

    /** 테스트용 — 캐시된 해석 결과를 초기화합니다. */
    public static synchronized void resetCache() {
        resolved = false;
        registered = false;
        api = null;
    }

    public static boolean available() {
        return registered && api != null;
    }
}
