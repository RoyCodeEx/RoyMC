package com.roy.roymob;

import com.roy.roymob.api.ActiveBossInfo;
import com.roy.roymob.api.RoyMobApi;
import com.roy.roymob.boss.BossManager;
import com.roy.roymob.boss.BossType;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** RoyMobApi 구현 — RoyMobPlugin 이 ServicesManager 에 등록합니다. */
public final class RoyMobApiImpl implements RoyMobApi {
    private final RoyMobPlugin plugin;

    public RoyMobApiImpl(RoyMobPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String version() {
        return plugin.getPluginMeta().getVersion();
    }

    @Override
    public List<String> bossIds() {
        List<String> ids = new ArrayList<>();
        for (BossType type : BossType.values()) {
            ids.add(type.id());
        }
        return ids;
    }

    @Override
    public boolean isBossId(String bossId) {
        return BossType.byIdOrNull(bossId) != null;
    }

    @Override
    public UUID spawnBoss(String bossId, Location location, double multiplier, String source, boolean dropReward) {
        return plugin.bossManager().spawnBoss(BossType.byIdOrNull(bossId), location, multiplier, source, dropReward, BossManager.TIER_NORMAL);
    }

    @Override
    public UUID spawnBoss(String bossId, Location location, double multiplier, String source, boolean dropReward, String tier) {
        return plugin.bossManager().spawnBoss(BossType.byIdOrNull(bossId), location, multiplier, source, dropReward, tier);
    }

    @Override
    public String bossPlainName(String bossId, boolean trueBoss) {
        BossType type = BossType.byIdOrNull(bossId);
        return type == null ? bossId
                : com.roy.roymob.util.Msg.plain(plugin.mobConfig().bossName(type, trueBoss), java.util.Map.of());
    }

    @Override
    public String bossTier(UUID entityId) {
        return plugin.bossManager().tierOf(entityId);
    }

    @Override
    public boolean removeBoss(UUID entityId) {
        return plugin.bossManager().removeBoss(entityId);
    }

    @Override
    public int clearAll() {
        return plugin.bossManager().clearAll();
    }

    @Override
    public int activeCount() {
        return plugin.bossManager().activeCount();
    }

    @Override
    public List<ActiveBossInfo> activeBosses() {
        return plugin.bossManager().activeBosses();
    }

    @Override
    public ItemStack createMaterial(String bossId, int amount) {
        return plugin.items().createMaterial(bossId, amount);
    }

    @Override
    public boolean isMaterial(ItemStack item) {
        return plugin.items().isMaterial(item);
    }

    @Override
    public String materialBossId(ItemStack item) {
        return plugin.items().materialBossId(item);
    }

    @Override
    public String materialIdForBoss(String bossId) {
        return plugin.items().materialIdForBoss(bossId);
    }

    @Override
    public String materialPlainName(String bossId) {
        return plugin.items().materialPlainName(bossId);
    }

    @Override
    public String bossPlainName(String bossId) {
        BossType type = BossType.byIdOrNull(bossId);
        return type == null ? bossId : com.roy.roymob.util.Msg.plain(plugin.mobConfig().bossName(type), java.util.Map.of());
    }

    @Override
    public String materialForEgoWeapon(String egoId) {
        BossType type = BossType.byEgoWeaponOrNull(egoId);
        return type == null ? null : type.id();
    }

    @Override
    public boolean replaceAwakeningStone() {
        return plugin.mobConfig().replaceAwakeningStone();
    }

    @Override
    public boolean isEgoMaterial(ItemStack item, String egoId) {
        String bossForWeapon = materialForEgoWeapon(egoId);
        if (bossForWeapon == null) {
            return false;
        }
        String itemBoss = plugin.items().materialBossId(item);
        return bossForWeapon.equals(itemBoss);
    }

    @Override
    public boolean forcePattern(UUID entityId, int patternIndex) {
        return plugin.bossManager().forcePattern(entityId, patternIndex);
    }

    @Override
    public boolean forceFinalPhase(UUID entityId) {
        return plugin.bossManager().forceFinalPhase(entityId);
    }

    @Override
    public boolean isBossActive(UUID entityId) {
        return plugin.bossManager().activeOf(entityId) != null;
    }

    @Override
    public boolean isBossBarVisibleTo(UUID playerUuid) {
        return plugin.bossManager().isBossBarVisibleTo(playerUuid);
    }

    @Override
    public boolean hasActiveBossBarFor(Player player) {
        return plugin.bossManager().hasActiveBossBarFor(player);
    }
}
