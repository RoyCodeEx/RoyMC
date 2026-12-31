package com.roy.royrpg.mob;

import com.roy.roymob.api.RoyMobApi;
import java.util.List;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.inventory.ItemStack;

/** RoyMob 클래스를 직접 참조하는 다리 — {@link RoyMobHook} 이 RoyMob 존재 확인 후에만 호출합니다. */
final class RoyMobBridge {
    private RoyMobBridge() {
    }

    static RoyMobApi api() {
        if (Bukkit.getPluginManager().getPlugin("RoyMob") == null) {
            return null;
        }
        return Bukkit.getServicesManager().load(RoyMobApi.class);
    }

    static String version() {
        RoyMobApi api = api();
        return api == null ? null : api.version();
    }

    static List<String> bossIds() {
        RoyMobApi api = api();
        return api == null ? List.of() : api.bossIds();
    }

    static UUID spawnBoss(String bossId, Location location, double multiplier, String source, boolean dropReward) {
        RoyMobApi api = api();
        return api == null ? null : api.spawnBoss(bossId, location, multiplier, source, dropReward);
    }

    static boolean removeBoss(UUID entityId) {
        RoyMobApi api = api();
        return api != null && api.removeBoss(entityId);
    }

    static int clearAll() {
        RoyMobApi api = api();
        return api == null ? 0 : api.clearAll();
    }

    static int activeCount() {
        RoyMobApi api = api();
        return api == null ? 0 : api.activeCount();
    }

    static ItemStack createMaterial(String bossId, int amount) {
        RoyMobApi api = api();
        return api == null ? null : api.createMaterial(bossId, amount);
    }

    static boolean isMaterial(ItemStack item) {
        RoyMobApi api = api();
        return api != null && api.isMaterial(item);
    }

    static String materialBossId(ItemStack item) {
        RoyMobApi api = api();
        return api == null ? null : api.materialBossId(item);
    }

    static String materialPlainName(String bossId) {
        RoyMobApi api = api();
        return api == null ? "" : api.materialPlainName(bossId);
    }

    static String bossPlainName(String bossId) {
        RoyMobApi api = api();
        return api == null ? "" : api.bossPlainName(bossId);
    }

    static String materialForEgoWeapon(String egoId) {
        RoyMobApi api = api();
        return api == null ? null : api.materialForEgoWeapon(egoId);
    }

    static boolean replaceAwakeningStone() {
        RoyMobApi api = api();
        return api != null && api.replaceAwakeningStone();
    }

    static boolean isEgoMaterial(ItemStack item, String egoId) {
        RoyMobApi api = api();
        return api != null && api.isEgoMaterial(item, egoId);
    }

    /** 0.14.1: 재료 ID(ember_core 등) → 그 재료를 주는 보스 ID(ignis 등). 없으면 null. */
    static String bossIdForMaterialId(String materialId) {
        RoyMobApi api = api();
        if (api == null || materialId == null || materialId.isBlank()) {
            return null;
        }
        for (String bossId : api.bossIds()) {
            String id = api.materialIdForBoss(bossId);
            if (id != null && id.equalsIgnoreCase(materialId.trim())) {
                return bossId;
            }
        }
        return null;
    }

    /** 0.14.1: 아이템이 해당 재료 ID(RoyMob materials.<id>)의 전용 강화재료인지. */
    static boolean isMaterialId(ItemStack item, String materialId) {
        RoyMobApi api = api();
        if (api == null || item == null || materialId == null || materialId.isBlank()) {
            return false;
        }
        if (!api.isMaterial(item)) {
            return false;
        }
        String bossId = api.materialBossId(item);
        if (bossId == null) {
            return false;
        }
        String id = api.materialIdForBoss(bossId);
        return id != null && id.equalsIgnoreCase(materialId.trim());
    }

    /** 0.14.3: 이 플레이어에게 RoyMob 보스바가 표시 중인지 (구버전 RoyMob 이면 AbstractMethodError → 호출부에서 false 처리). */
    static boolean isBossBarVisibleTo(UUID playerUuid) {
        RoyMobApi api = api();
        return api != null && playerUuid != null && api.isBossBarVisibleTo(playerUuid);
    }
}
