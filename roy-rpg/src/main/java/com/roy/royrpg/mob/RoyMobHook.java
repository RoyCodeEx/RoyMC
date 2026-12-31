package com.roy.royrpg.mob;

import java.util.List;
import java.util.UUID;
import com.roy.royrpg.RoyRPGPlugin;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.inventory.ItemStack;

/**
 * RoyRPG → RoyMob 약한 연동(softdepend) 창구.
 *
 * <p>RoyMob 플러그인이 설치·활성화돼 있으면 {@code RoyMobApi}(Bukkit ServicesManager)를 통해
 * 무한의 탑 보스 소환·전용 재료 지급·각성석 대체 스위치를 사용하고, 없으면 모든 메서드가
 * 안전한 기본값(null/false)을 돌려줘 RoyRPG 단독 실행에서도 기존 바닐라 보스 흐름이 그대로 동작합니다.</p>
 *
 * <p>RoyMob 클래스를 직접 참조하는 코드는 {@link RoyMobBridge} 에만 두어, RoyMob 미설치 환경에서
 * 이 클래스의 시그니처만으로는 RoyMob 타입을 로드하지 않습니다.</p>
 */
public final class RoyMobHook {
    private static final boolean PRESENT = detect();

    private RoyMobHook() {
    }

    private static boolean detect() {
        try {
            return Bukkit.getPluginManager() != null && Bukkit.getPluginManager().getPlugin("RoyMob") != null;
        } catch (RuntimeException | LinkageError ex) {
            return false;
        }
    }

    public static boolean available() {
        if (!PRESENT) {
            return false;
        }
        try {
            return RoyMobBridge.api() != null;
        } catch (RuntimeException | LinkageError ex) {
            return false;
        }
    }

    public static String version() {
        if (!available()) {
            return null;
        }
        try {
            return RoyMobBridge.version();
        } catch (RuntimeException | LinkageError ex) {
            return null;
        }
    }

    public static List<String> bossIds() {
        if (!available()) {
            return List.of();
        }
        try {
            return RoyMobBridge.bossIds();
        } catch (RuntimeException | LinkageError ex) {
            return List.of();
        }
    }

    /** 보스 4종 중 랜덤 1종 (없으면 null). */
    public static String randomBossId() {
        List<String> ids = bossIds();
        if (ids.isEmpty()) {
            return null;
        }
        return ids.get(ThreadLocalRandom.current().nextInt(ids.size()));
    }

    public static UUID spawnBoss(String bossId, Location location, double multiplier, String source, boolean dropReward) {
        if (!available() || bossId == null) {
            return null;
        }
        try {
            return RoyMobBridge.spawnBoss(bossId, location, multiplier, source, dropReward);
        } catch (RuntimeException | LinkageError ex) {
            return null;
        }
    }

    /**
     * 0.14.4: 등급 지정 소환 — {@code tier} 가 "true" 면 진(眞) 보스(RoyMob 0.3.0+).
     * 구버전 RoyMob(오버로드 없음) · 미설치 · 오류 시 null (호출부에서 안내).
     */
    public static UUID spawnBoss(String bossId, Location location, double multiplier, String source, boolean dropReward, String tier) {
        if (!available() || bossId == null) {
            return null;
        }
        try {
            return RoyMobBridge.spawnBoss(bossId, location, multiplier, source, dropReward, tier);
        } catch (RuntimeException | LinkageError ex) {
            return null;
        }
    }

    /** 0.14.4: 진(眞) 보스 표시 이름(색 제거) — 구버전 RoyMob 이면 일반 이름으로 폴백. */
    public static String trueBossPlainName(String bossId) {
        if (!available() || bossId == null) {
            return "";
        }
        try {
            String name = RoyMobBridge.bossPlainName(bossId, true);
            return name == null || name.isBlank() ? bossPlainName(bossId) : name;
        } catch (RuntimeException | LinkageError ex) {
            return bossPlainName(bossId);
        }
    }

    /**
     * 0.14.4: RoyMob 0.3.0 이 진(眞) 보스 확정 보상(0강 에고 무기) · 일반 보스 각성석을 만들 수 있도록
     * EgoRewardApi 서비스를 등록합니다. RoyMob 미설치 시에는 Registrar 클래스 자체를 로드하지 않습니다.
     */
    public static boolean registerEgoRewardService(RoyRPGPlugin plugin) {
        if (!available() || plugin == null) {
            return false;
        }
        try {
            return RoyMobBridge.registerEgoRewardService(plugin);
        } catch (RuntimeException | LinkageError ex) {
            plugin.getLogger().warning("RoyMob EgoRewardApi 서비스 등록 중 오류 — " + ex);
            return false;
        }
    }

    public static boolean removeBoss(UUID entityId) {
        if (!available() || entityId == null) {
            return false;
        }
        try {
            return RoyMobBridge.removeBoss(entityId);
        } catch (RuntimeException | LinkageError ex) {
            return false;
        }
    }

    public static int clearAll() {
        if (!available()) {
            return 0;
        }
        try {
            return RoyMobBridge.clearAll();
        } catch (RuntimeException | LinkageError ex) {
            return 0;
        }
    }

    public static int activeCount() {
        if (!available()) {
            return 0;
        }
        try {
            return RoyMobBridge.activeCount();
        } catch (RuntimeException | LinkageError ex) {
            return 0;
        }
    }

    public static ItemStack createMaterial(String bossId, int amount) {
        if (!available() || bossId == null) {
            return null;
        }
        try {
            return RoyMobBridge.createMaterial(bossId, amount);
        } catch (RuntimeException | LinkageError ex) {
            return null;
        }
    }

    public static boolean isMaterial(ItemStack item) {
        if (!available() || item == null) {
            return false;
        }
        try {
            return RoyMobBridge.isMaterial(item);
        } catch (RuntimeException | LinkageError ex) {
            return false;
        }
    }

    public static String materialBossId(ItemStack item) {
        if (!available() || item == null) {
            return null;
        }
        try {
            return RoyMobBridge.materialBossId(item);
        } catch (RuntimeException | LinkageError ex) {
            return null;
        }
    }

    public static String materialPlainName(String bossId) {
        if (!available() || bossId == null) {
            return "";
        }
        try {
            return RoyMobBridge.materialPlainName(bossId);
        } catch (RuntimeException | LinkageError ex) {
            return "";
        }
    }

    public static String bossPlainName(String bossId) {
        if (!available() || bossId == null) {
            return "";
        }
        try {
            return RoyMobBridge.bossPlainName(bossId);
        } catch (RuntimeException | LinkageError ex) {
            return "";
        }
    }

    /** 에고 무기 ID → 전용 강화재료를 주는 보스 ID (없으면 null). */
    public static String materialForEgoWeapon(String egoId) {
        if (!available() || egoId == null) {
            return null;
        }
        try {
            return RoyMobBridge.materialForEgoWeapon(egoId);
        } catch (RuntimeException | LinkageError ex) {
            return null;
        }
    }

    public static boolean replaceAwakeningStone() {
        if (!available()) {
            return false;
        }
        try {
            return RoyMobBridge.replaceAwakeningStone();
        } catch (RuntimeException | LinkageError ex) {
            return false;
        }
    }

    public static boolean isEgoMaterial(ItemStack item, String egoId) {
        if (!available() || item == null || egoId == null) {
            return false;
        }
        try {
            return RoyMobBridge.isEgoMaterial(item, egoId);
        } catch (RuntimeException | LinkageError ex) {
            return false;
        }
    }

    /**
     * 0.14.1: 재료 ID(ember_core 등) → 그 재료를 주는 보스 ID(ignis 등).
     * RoyMob 미설치 · 알 수 없는 ID면 null (강화 재료는 각성석으로 안전 폴백).
     */
    public static String bossIdForMaterialId(String materialId) {
        if (!available() || materialId == null || materialId.isBlank()) {
            return null;
        }
        try {
            return RoyMobBridge.bossIdForMaterialId(materialId);
        } catch (RuntimeException | LinkageError ex) {
            return null;
        }
    }

    /** 0.14.1: 아이템이 해당 재료 ID(RoyMob materials.<id>)의 전용 강화재료인지. */
    public static boolean isMaterialId(ItemStack item, String materialId) {
        if (!available() || item == null || materialId == null || materialId.isBlank()) {
            return false;
        }
        try {
            return RoyMobBridge.isMaterialId(item, materialId);
        } catch (RuntimeException | LinkageError ex) {
            return false;
        }
    }

    /**
     * 0.14.3: 이 플레이어에게 RoyMob 보스바(보스 HP 바)가 지금 표시 중인지.
     * RoyMob 미설치 · 구버전 RoyMob(메서드 없음) · 오류 시 false (→ 경험치 보스바 그대로 표시).
     */
    public static boolean isBossBarVisibleTo(UUID playerUuid) {
        if (!available() || playerUuid == null) {
            return false;
        }
        try {
            return RoyMobBridge.isBossBarVisibleTo(playerUuid);
        } catch (RuntimeException | LinkageError ex) {
            return false;
        }
    }
}
