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
}
