package com.roy.royrpg.config;

import com.roy.royrpg.RoyRPGPlugin;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import org.bukkit.Material;
import org.bukkit.configuration.file.FileConfiguration;

/** Typed view over config.yml. Values are re-read on reload. */
public final class RpgConfig {
    private final RoyRPGPlugin plugin;

    public RpgConfig(RoyRPGPlugin plugin) {
        this.plugin = plugin;
    }

    private FileConfiguration cfg() {
        return plugin.getConfig();
    }

    private String path(String section, String key) {
        return section == null || section.isBlank() ? key : section + "." + key;
    }

    public double getDouble(String path, double def) {
        return cfg().getDouble(path, def);
    }

    public int getInt(String path, int def) {
        return cfg().getInt(path, def);
    }

    public long getLong(String path, long def) {
        return cfg().getLong(path, def);
    }

    public boolean getBoolean(String path, boolean def) {
        return cfg().getBoolean(path, def);
    }

    public String getString(String path, String def) {
        return cfg().getString(path, def);
    }

    public List<String> getStringList(String path) {
        return cfg().getStringList(path);
    }

    // --- protection ---
    public double safeRadius() {
        return getDouble("protection.safe-radius", 16.0);
    }

    // --- placed block cache ---
    public long placedCacheTtlMillis() {
        return Math.max(1L, getLong("placed-block-cache.ttl-minutes", 240L)) * 60_000L;
    }

    public long placedCacheCleanupMillis() {
        return Math.max(10L, getLong("placed-block-cache.cleanup-interval-seconds", 300L)) * 1000L;
    }

    // --- weapon ---
    public int weaponMaxLevel() {
        return Math.max(1, getInt("weapon.max-level", 20));
    }

    public double weaponXpPerDamage() {
        return getDouble("weapon.xp-per-damage", 0.25);
    }

    public double weaponXpPerKill() {
        return getDouble("weapon.xp-per-kill", 12.0);
    }

    public long sameMobDecayWindowMillis() {
        return Math.max(0L, getLong("weapon.same-mob-decay-window-seconds", 60L)) * 1000L;
    }

    public double sameMobDecayStep() {
        return getDouble("weapon.same-mob-decay-step", 0.25);
    }

    public double sameMobDecayFloor() {
        return getDouble("weapon.same-mob-decay-floor", 0.25);
    }

    public static double weaponXpToNext(int level) {
        return Math.round(100.0 * Math.pow(Math.max(1, level), 1.5));
    }

    // --- skills ---
    public int skillUnlockLevel(int slot) {
        return slot == 1 ? getInt("skills.unlock-skill1-level", 5) : getInt("skills.unlock-skill2-level", 12);
    }

    public long skillDebounceMillis() {
        return Math.max(0L, getLong("skills.debounce-ms", 175L));
    }

    public String skillInputPreset(int slot) {
        return getString("skills.inputs.skill" + slot, slot == 1 ? "SHIFT_F" : "SHIFT_Q").trim().toUpperCase(Locale.ROOT);
    }

    public int skillActionBarIntervalTicks() {
        return Math.max(1, getInt("skills.actionbar-update-ticks", 10));
    }

    public double skillCooldownSeconds(String skillId) {
        return Math.max(0.0, getDouble("skills.cooldowns-seconds." + skillId, 10.0));
    }

    public double skillDouble(String skillId, String key, double def) {
        return getDouble("skills." + skillId + "." + key, def);
    }

    public int skillInt(String skillId, String key, int def) {
        return getInt("skills." + skillId + "." + key, def);
    }

    public String skillString(String skillId, String key, String def) {
        return getString("skills." + skillId + "." + key, def);
    }

    // --- enchants ---
    public boolean markGlow() {
        return getBoolean("enchants.mark-glow", true);
    }

    public int enchantMaxTriggerPerItem() {
        return Math.max(1, getInt("enchants.max-trigger-per-item", 2));
    }

    public int enchantMaxTotalPerItem() {
        return Math.max(1, getInt("enchants.max-total-per-item", 4));
    }

    public double enchantDouble(String enchantId, String key, double def) {
        return getDouble("enchants." + enchantId + "." + key, def);
    }

    public long enchantLong(String enchantId, String key, long def) {
        return getLong("enchants." + enchantId + "." + key, def);
    }

    public int enchantInt(String enchantId, String key, int def) {
        return getInt("enchants." + enchantId + "." + key, def);
    }

    public int enchantTaskIntervalTicks() {
        return Math.max(5, getInt("enchants.task-interval-ticks", 20));
    }

    // --- jobs ---
    public int jobMaxLevel() {
        return Math.max(1, getInt("jobs.max-level", 10));
    }

    public double jobXpCurveBase() {
        return getDouble("jobs.xp-curve-base", 80.0);
    }

    public double jobXpCurveExponent() {
        return getDouble("jobs.xp-curve-exponent", 1.4);
    }

    public int jobXpRoundTo() {
        return Math.max(1, getInt("jobs.xp-round-to", 10));
    }

    public double jobSwitchCombatLockSeconds() {
        return getDouble("jobs.switch-combat-lock-seconds", 10.0);
    }

    public double jobSwitchCooldownMinutes() {
        return Math.max(0.0, getDouble("jobs.switch-cooldown-minutes", 15.0));
    }

    public int jobDailyCoinCap() {
        return Math.max(0, getInt("jobs.daily-coin-cap", 5));
    }

    public int jobXp(String key, int def) {
        return getInt("jobs.xp." + key, def);
    }

    public double jobDouble(String jobId, String key, double def) {
        return getDouble("jobs." + jobId + "." + key, def);
    }

    public int jobInt(String jobId, String key, int def) {
        return getInt("jobs." + jobId + "." + key, def);
    }

    public boolean jobBoolean(String jobId, String key, boolean def) {
        return getBoolean("jobs." + jobId + "." + key, def);
    }

    public List<String> jobStringList(String jobId, String key) {
        return getStringList("jobs." + jobId + "." + key);
    }

    public EnumSet<Material> materialSet(List<String> names) {
        EnumSet<Material> set = EnumSet.noneOf(Material.class);
        for (String name : names) {
            Material m = Material.matchMaterial(name.trim());
            if (m != null) {
                set.add(m);
            }
        }
        return set;
    }

    /** next-level XP requirement for a job at {@code level} (level -> level+1). 0 at max level. */
    public int jobXpToNext(int level) {
        if (level >= jobMaxLevel()) {
            return 0;
        }
        double raw = jobXpCurveBase() * Math.pow(Math.max(1, level), jobXpCurveExponent());
        int roundTo = jobXpRoundTo();
        return (int) (Math.round(raw / roundTo) * roundTo);
    }
}
