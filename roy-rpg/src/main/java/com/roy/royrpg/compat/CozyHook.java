package com.roy.royrpg.compat;

import com.roy.roycore.RoyCorePlugin;
import java.lang.reflect.Method;
import java.util.UUID;

/**
 * RoyRPG 0.15.4 — RoyCore 1.8.0 아늑함({@code CozyApi}) 연동 훅.
 *
 * <p>의존 방향은 <b>RoyRPG → RoyCore 조회만</b>입니다. RoyCore가 구버전(1.7.6 이하)이거나
 * {@code getCozyApi()}가 없어도 예외 없이 안전 폴백합니다(모닥불 배율 1.0 · 탑 입장 해제 무시).</p>
 *
 * <ul>
 *   <li>{@link #campfireMultiplier(UUID)} — {@code CozyApi.getCampfireMultiplier(UUID)} (모닥불 휴식 회복 배율).</li>
 *   <li>{@link #clearActiveBoon(UUID)} — {@code CozyApi.clearActiveBoon(UUID)} (탑 입장 시 외출 보너스 해제).</li>
 * </ul>
 */
public final class CozyHook {
    private static volatile boolean resolved;
    private static volatile Object api;
    private static volatile Method campfireMultiplierMethod;
    private static volatile Method clearActiveBoonMethod;

    private CozyHook() {
    }

    private static synchronized void resolve() {
        if (resolved) {
            return;
        }
        resolved = true;
        try {
            RoyCorePlugin core = RoyCorePlugin.instanceOrNull();
            if (core == null) {
                return;
            }
            Method getter = core.getClass().getMethod("getCozyApi");
            Object value = getter.invoke(core);
            if (value == null) {
                return;
            }
            Class<?> apiClass = value.getClass();
            Method multiplier = apiClass.getMethod("getCampfireMultiplier", UUID.class);
            Method clear = apiClass.getMethod("clearActiveBoon", UUID.class);
            campfireMultiplierMethod = multiplier;
            clearActiveBoonMethod = clear;
            api = value;
        } catch (Throwable ignored) {
            // RoyCore 구버전 또는 아늑함 API 없음 → 1.0 폴백
            api = null;
            campfireMultiplierMethod = null;
            clearActiveBoonMethod = null;
        }
    }

    /** 테스트용 — 캐시된 해석 결과를 초기화합니다. */
    public static synchronized void resetCache() {
        resolved = false;
        api = null;
        campfireMultiplierMethod = null;
        clearActiveBoonMethod = null;
    }

    /** 아늑함 API 사용 가능 여부. */
    public static boolean available() {
        resolve();
        return api != null && campfireMultiplierMethod != null && clearActiveBoonMethod != null;
    }

    /** 모닥불 휴식 회복 배율 — RoyCore 미설치/비활성/구버전이면 1.0. */
    public static double campfireMultiplier(UUID playerId) {
        if (playerId == null) {
            return 1.0;
        }
        resolve();
        Object target = api;
        Method method = campfireMultiplierMethod;
        if (target == null || method == null) {
            return 1.0;
        }
        try {
            Object result = method.invoke(target, playerId);
            if (result instanceof Number number) {
                double value = number.doubleValue();
                return value > 0.0 ? value : 1.0;
            }
        } catch (Throwable ignored) {
            // 실패 시 1.0 폴백
        }
        return 1.0;
    }

    /** 탑 입장 시 외출 보너스 해제 — RoyCore 미설치/구버전이면 아무 일도 하지 않습니다. */
    public static void clearActiveBoon(UUID playerId) {
        if (playerId == null) {
            return;
        }
        resolve();
        Object target = api;
        Method method = clearActiveBoonMethod;
        if (target == null || method == null) {
            return;
        }
        try {
            method.invoke(target, playerId);
        } catch (Throwable ignored) {
            // 해제 실패가 탑 입장을 막지 않습니다.
        }
    }
}
