package com.roy.royrpg.weapon;

import com.roy.royrpg.RoyRPGPlugin;
import com.roy.royrpg.config.RpgConfig;
import com.roy.royrpg.db.RoyRpgDatabase;
import com.roy.royrpg.util.Msg;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;

/** Per-player weapon proficiency for the 4 weapon categories (Lv.1~20). */
public final class WeaponProficiencyService {
    public record Progress(int level, int xp) {
    }

    private record KillStreak(EntityType type, int count, long lastAt) {
    }

    private final RoyRPGPlugin plugin;
    private final Map<UUID, EnumMap<WeaponCategory, Progress>> cache = new HashMap<>();
    private final Map<UUID, KillStreak> killStreaks = new HashMap<>();
    private final java.util.Set<String> dirty = java.util.concurrent.ConcurrentHashMap.newKeySet();

    public WeaponProficiencyService(RoyRPGPlugin plugin) {
        this.plugin = plugin;
    }

    public void load(Player player) {
        EnumMap<WeaponCategory, Progress> map = new EnumMap<>(WeaponCategory.class);
        for (WeaponCategory category : WeaponCategory.values()) {
            map.put(category, new Progress(1, 0));
        }
        for (RoyRpgDatabase.WeaponRow row : plugin.database().loadWeaponRows(player.getUniqueId())) {
            WeaponCategory category = WeaponCategory.fromId(row.category());
            if (category != null) {
                map.put(category, new Progress(Math.max(1, row.level()), Math.max(0, row.xp())));
            }
        }
        cache.put(player.getUniqueId(), map);
    }

    public void unload(Player player) {
        flushPlayer(player.getUniqueId());
        cache.remove(player.getUniqueId());
        killStreaks.remove(player.getUniqueId());
    }

    /** Writes all pending proficiency changes to SQLite (called on quit/disable/periodically). */
    public void flushPlayer(UUID playerId) {
        EnumMap<WeaponCategory, Progress> map = cache.get(playerId);
        if (map == null) {
            return;
        }
        for (WeaponCategory category : WeaponCategory.values()) {
            String key = playerId + ":" + category.id();
            if (dirty.remove(key)) {
                Progress progress = map.get(category);
                plugin.database().saveWeapon(playerId, category.id(), progress.level(), progress.xp());
            }
        }
    }

    public void flushAll() {
        for (UUID id : new java.util.ArrayList<>(cache.keySet())) {
            flushPlayer(id);
        }
    }

    private EnumMap<WeaponCategory, Progress> map(UUID playerId) {
        return cache.computeIfAbsent(playerId, id -> {
            EnumMap<WeaponCategory, Progress> created = new EnumMap<>(WeaponCategory.class);
            for (WeaponCategory category : WeaponCategory.values()) {
                created.put(category, new Progress(1, 0));
            }
            return created;
        });
    }

    public Progress get(UUID playerId, WeaponCategory category) {
        return map(playerId).get(category);
    }

    public int level(UUID playerId, WeaponCategory category) {
        return get(playerId, category).level();
    }

    public void addXp(Player player, WeaponCategory category, double amount) {
        if (player == null || category == null || amount <= 0) {
            return;
        }
        RpgConfig cfg = plugin.rpgConfig();
        int maxLevel = cfg.weaponMaxLevel();
        Progress current = get(player.getUniqueId(), category);
        int level = current.level();
        double xp = current.xp() + amount;
        boolean leveled = false;
        while (level < maxLevel) {
            double need = RpgConfig.weaponXpToNext(level);
            if (xp < need) {
                break;
            }
            xp -= need;
            level++;
            leveled = true;
        }
        if (level >= maxLevel) {
            level = maxLevel;
            xp = 0;
        }
        Progress updated = new Progress(level, (int) Math.floor(xp));
        map(player.getUniqueId()).put(category, updated);
        if (leveled) {
            plugin.database().saveWeapon(player.getUniqueId(), category.id(), updated.level(), updated.xp());
            dirty.remove(player.getUniqueId() + ":" + category.id());
        } else {
            dirty.add(player.getUniqueId() + ":" + category.id());
        }
        if (leveled) {
            Map<String, String> ph = Map.of(
                    "category", category.displayName(),
                    "level", String.valueOf(level));
            Msg.actionBarRaw(player,
                    "<gold><bold>" + category.displayName() + " 숙련도 Lv." + level + " 달성!</bold></gold>"
                            + (level >= 5 && level < 12 ? " <gray>새 스킬이 해금되었습니다.</gray>" : ""),
                    ph);
            player.playSound(player.getLocation(), org.bukkit.Sound.ENTITY_PLAYER_LEVELUP, 0.7f, 1.4f);
        }
    }

    public void addCombatXp(Player player, WeaponCategory category, double finalDamage) {
        if (player == null || category == null || finalDamage <= 0) {
            return;
        }
        addXp(player, category, finalDamage * plugin.rpgConfig().weaponXpPerDamage());
    }

    public void addKillXp(Player player, WeaponCategory category, EntityType type) {
        if (player == null || category == null) {
            return;
        }
        RpgConfig cfg = plugin.rpgConfig();
        long now = System.currentTimeMillis();
        KillStreak prev = killStreaks.get(player.getUniqueId());
        int count;
        if (prev != null && prev.type() == type && now - prev.lastAt() <= cfg.sameMobDecayWindowMillis()) {
            count = prev.count() + 1;
        } else {
            count = 0;
        }
        killStreaks.put(player.getUniqueId(), new KillStreak(type, count, now));
        double multiplier = Math.max(cfg.sameMobDecayFloor(), 1.0 - cfg.sameMobDecayStep() * count);
        addXp(player, category, cfg.weaponXpPerKill() * multiplier);
    }

    public void setLevel(UUID playerId, WeaponCategory category, int level) {
        int clamped = Math.max(1, Math.min(plugin.rpgConfig().weaponMaxLevel(), level));
        map(playerId).put(category, new Progress(clamped, 0));
        plugin.database().saveWeapon(playerId, category.id(), clamped, 0);
    }

    public void setProgress(UUID playerId, WeaponCategory category, int level, int xp) {
        map(playerId).put(category, new Progress(level, xp));
        plugin.database().saveWeapon(playerId, category.id(), level, xp);
    }
}
