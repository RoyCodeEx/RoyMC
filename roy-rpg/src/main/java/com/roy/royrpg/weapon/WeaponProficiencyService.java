package com.roy.royrpg.weapon;

import com.roy.royrpg.RoyRPGPlugin;
import com.roy.royrpg.config.RpgConfig;
import com.roy.royrpg.db.RoyRpgDatabase;
import com.roy.royrpg.hud.LevelUpEffects;
import com.roy.royrpg.skill.SkillService;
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
        // 0.5.0: 분리 월드(Arcade·Atelier 등 worlds.disabled)에서는 무기 숙련도 XP를 주지 않습니다.
        if (com.roy.royrpg.protection.WorldGuard.isDisabled(plugin, player)) {
            return;
        }
        RpgConfig cfg = plugin.rpgConfig();
        // 0.7.1: 무기 숙련도 XP 월드 제한 — frontier-only-xp: true(기본)면 Frontier 월드에서만 XP를 획득합니다.
        //       타격 XP(addCombatXp)·처치 XP(addKillXp)·파티 공유 XP 모두 addXp를 거치므로 여기서 한 곳만 막습니다.
        // 0.9.0: 예외 — 무한의 탑(탑 월드 = Haven) 진행 중인 참가자가 탑 방 안에 있으면 Haven이어도 무기 숙련도 XP를 허용합니다.
        if (cfg.weaponFrontierOnlyXp() && !plugin.core().isFrontierWorld(player.getWorld())) {
            boolean towerException = plugin.towerService() != null && plugin.towerService().isInActiveTower(player);
            if (!towerException) {
                return;
            }
        }
        int maxLevel = cfg.weaponMaxLevel();
        Progress current = get(player.getUniqueId(), category);
        int level = current.level();
        int startLevel = level;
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
        // 0.4.0: XP 획득 상단 보스바 — ⚔ 검 Lv.5 · 34% (+15 XP) → duration-ticks 뒤 자동 숨김
        if (plugin.xpBossBar() != null) {
            double need = level >= maxLevel ? 0.0 : RpgConfig.weaponXpToNext(level);
            double ratio = need <= 0.0 ? 1.0 : Math.min(1.0, updated.xp() / need);
            plugin.xpBossBar().showWeaponXp(player, category, level, ratio, amount);
        }
        if (leveled) {
            // 0.4.0: 중앙 타이틀 + 축하 사운드 + 파티클 (Lv.5 / Lv.12 새 스킬 해금 표기)
            String unlockName = unlockedSkillName(cfg, category, startLevel, level);
            boolean grand = level >= maxLevel || level == cfg.skillUnlockLevel(2);
            LevelUpEffects.weaponLevelUp(plugin, player, category.displayName(), level, unlockName, grand);
        }
    }

    private static String unlockedSkillName(RpgConfig cfg, WeaponCategory category, int fromLevel, int toLevel) {
        int unlock1 = cfg.skillUnlockLevel(1);
        int unlock2 = cfg.skillUnlockLevel(2);
        if (fromLevel < unlock2 && toLevel >= unlock2) {
            return SkillService.skillDisplayName(SkillService.skillId(category, SkillService.SkillSlot.SECOND));
        }
        if (fromLevel < unlock1 && toLevel >= unlock1) {
            return SkillService.skillDisplayName(SkillService.skillId(category, SkillService.SkillSlot.FIRST));
        }
        return "";
    }

    public void addCombatXp(Player player, WeaponCategory category, double finalDamage) {
        if (player == null || category == null || finalDamage <= 0) {
            return;
        }
        addXp(player, category, finalDamage * plugin.rpgConfig().weaponXpPerDamage());
    }

    public void addKillXp(Player player, WeaponCategory category, EntityType type) {
        addKillXp(player, category, type, 1.0);
    }

    /**
     * 0.6.0: 처치 XP에 추가 배율을 곱합니다 — 파티 XP 배율(적격 공유 인원) × 동적 난이도 XP 배율.
     * {@code bonusMultiplier}가 1.0보다 작거나 비정상이면 1.0으로 처리합니다.
     */
    public void addKillXp(Player player, WeaponCategory category, EntityType type, double bonusMultiplier) {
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
        double bonus = Double.isFinite(bonusMultiplier) && bonusMultiplier > 0 ? bonusMultiplier : 1.0;
        addXp(player, category, cfg.weaponXpPerKill() * multiplier * bonus);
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

    // ------------------------------------------------------------------
    // 0.4.0 관리자 초기화 / 레벨 조정
    // ------------------------------------------------------------------

    /** 무기 숙련도 전체 초기화: 4계열 모두 Lv.1·XP 0, 연속 처치 감쇠 기록도 삭제. */
    public void resetWeapons(UUID playerId) {
        if (playerId == null) {
            return;
        }
        EnumMap<WeaponCategory, Progress> map = map(playerId);
        for (WeaponCategory category : WeaponCategory.values()) {
            map.put(category, new Progress(1, 0));
            dirty.remove(playerId + ":" + category.id());
            plugin.database().saveWeapon(playerId, category.id(), 1, 0);
        }
        killStreaks.remove(playerId);
    }

    /** 4계열 모두 레벨을 delta만큼 더합니다 (최대 레벨 상한, XP 0). */
    public void addLevelsToAll(UUID playerId, int delta) {
        if (playerId == null) {
            return;
        }
        int maxLevel = plugin.rpgConfig().weaponMaxLevel();
        for (WeaponCategory category : WeaponCategory.values()) {
            int next = Math.max(1, Math.min(maxLevel, level(playerId, category) + delta));
            setLevel(playerId, category, next);
        }
    }

    /** 4계열 모두 레벨을 level로 지정합니다 (Lv.10 최대 버튼, XP 0). */
    public void setLevelForAll(UUID playerId, int level) {
        if (playerId == null) {
            return;
        }
        for (WeaponCategory category : WeaponCategory.values()) {
            setLevel(playerId, category, level);
        }
    }

    /**
     * 0.10.2: 선택한 무기 계열 하나만 레벨을 delta만큼 더합니다 (최대 레벨 상한, XP 0).
     * 나머지 계열은 건드리지 않으며, 적용 후 해당 계열의 새 레벨을 돌려줍니다.
     */
    public int addLevels(UUID playerId, WeaponCategory category, int delta) {
        if (playerId == null || category == null) {
            return 1;
        }
        int maxLevel = plugin.rpgConfig().weaponMaxLevel();
        int next = Math.max(1, Math.min(maxLevel, level(playerId, category) + delta));
        setLevel(playerId, category, next);
        return next;
    }
}
