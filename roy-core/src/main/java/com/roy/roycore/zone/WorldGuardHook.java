package com.roy.roycore.zone;

import com.roy.roycore.RoyCorePlugin;
import java.lang.reflect.Method;
import java.util.Map;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.plugin.Plugin;

/**
 * 1.7.0 WorldGuard 소프트 연동(선택적 리플렉션 조회).
 *
 * <p>WorldGuard가 서버에 설치되어 있을 때만 동작하고, 없거나 API가 달라도 예외를 밖으로 던지지 않습니다.
 * (plugin.yml {@code softdepend: [WorldGuard]} — 나중에 WorldGuard를 빼도 RoyCore는 정상 동작)</p>
 *
 * <p>겹침 판정은 X·Z 바운딩 박스로 하며, 월드 전체 기본 영역인 {@code __global__}(GlobalRegion)은
 * 제외합니다. 일반 WorldGuard 보호 영역과 겹칠 때만 그 영역 id를 돌려줍니다.</p>
 */
public final class WorldGuardHook {
    private final RoyCorePlugin plugin;
    private boolean warnedFailure;

    public WorldGuardHook(RoyCorePlugin plugin) {
        this.plugin = plugin;
    }

    /** WorldGuard 플러그인이 설치·활성 상태인지 (조회 성공 여부와 무관). */
    public boolean isWorldGuardPresent() {
        try {
            Plugin wg = Bukkit.getPluginManager().getPlugin("WorldGuard");
            return wg != null && wg.isEnabled();
        } catch (Throwable ignored) {
            return false;
        }
    }

    /**
     * 구역 사각형(같은 월드)과 X·Z가 겹치는 WorldGuard 보호 영역이 있으면 그 id를, 없으면 {@code null}을 돌려줍니다.
     * {@code __global__} 영역은 절대 겹침으로 보지 않습니다.
     */
    public String findOverlappingRegion(World world, int minX, int minZ, int maxX, int maxZ) {
        if (world == null) {
            return null;
        }
        if (!plugin.configManager().getBoolean("zones.worldguard-check", true)) {
            return null;
        }
        try {
            Plugin wg = Bukkit.getPluginManager().getPlugin("WorldGuard");
            if (wg == null || !wg.isEnabled()) {
                return null;
            }
            Method getRegionManager = wg.getClass().getMethod("getRegionManager", World.class);
            Object regionManager = getRegionManager.invoke(wg, world);
            if (regionManager == null) {
                return null;
            }
            Method getRegions = regionManager.getClass().getMethod("getRegions");
            Object regionsObj = getRegions.invoke(regionManager);
            if (!(regionsObj instanceof Map<?, ?> regions)) {
                return null;
            }
            for (Map.Entry<?, ?> entry : regions.entrySet()) {
                String id = entry.getKey() == null ? "" : String.valueOf(entry.getKey());
                if (id.equalsIgnoreCase("__global__")) {
                    continue; // 월드 전체 기본 영역은 제외
                }
                Object region = entry.getValue();
                if (region == null) {
                    continue;
                }
                String className = region.getClass().getName();
                if (className.endsWith("GlobalRegion") || region.getClass().getSimpleName().equals("GlobalRegion")) {
                    continue;
                }
                Object min = invokeNoArg(region, "getMinimumPoint");
                Object max = invokeNoArg(region, "getMaximumPoint");
                if (min == null || max == null) {
                    continue;
                }
                int rMinX = toInt(invokeNoArg(min, "getX"));
                int rMinZ = toInt(invokeNoArg(min, "getZ"));
                int rMaxX = toInt(invokeNoArg(max, "getX"));
                int rMaxZ = toInt(invokeNoArg(max, "getZ"));
                if (minX <= rMaxX && maxX >= rMinX && minZ <= rMaxZ && maxZ >= rMinZ) {
                    return id.isEmpty() ? "WorldGuard" : id;
                }
            }
            return null;
        } catch (Throwable t) {
            if (!warnedFailure) {
                warnedFailure = true;
                plugin.getLogger().warning("WorldGuard 겹침 조회 실패 — WorldGuard 연동 없이 계속 진행합니다: " + t);
            }
            return null;
        }
    }

    private static Object invokeNoArg(Object target, String name) throws Exception {
        Class<?> type = target.getClass();
        while (type != null) {
            try {
                Method method = type.getMethod(name);
                return method.invoke(target);
            } catch (NoSuchMethodException ignored) {
                type = type.getSuperclass();
            }
        }
        // 인터페이스 기본 구현(예: WorldGuard ProtectedRegion)까지 확인
        for (Class<?> iface : target.getClass().getInterfaces()) {
            try {
                Method method = iface.getMethod(name);
                return method.invoke(target);
            } catch (NoSuchMethodException ignored) {
                // 다음 인터페이스 확인
            }
        }
        return null;
    }

    private static int toInt(Object value) {
        if (value instanceof Number number) {
            return number.intValue();
        }
        return 0;
    }
}
