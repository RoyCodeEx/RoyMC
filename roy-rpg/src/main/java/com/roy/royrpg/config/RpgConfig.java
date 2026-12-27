package com.roy.royrpg.config;

import com.roy.royrpg.RoyRPGPlugin;
import com.roy.royrpg.skill.InputPreset;
import com.roy.royrpg.skill.SkillInputMode;
import com.roy.royrpg.weapon.WeaponCategory;
import java.util.EnumSet;
import java.util.List;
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

    /**
     * 0.2.0 B안: 무기군(melee/ranged)별 현재 선택 스킬 발동 프리셋.
     * 기본값은 근접 RIGHT_CLICK, 원거리 LEFT_CLICK (활·석궁·삼지창 우클릭은 절대 가로채지 않음).
     */
    public InputPreset skillCastPreset(WeaponCategory category) {
        String def = category != null && category.isRangedGroup() ? "LEFT_CLICK" : "RIGHT_CLICK";
        return readInputPreset(category, "cast", def);
    }

    /** 0.2.0 B안: 무기군별 스킬 1↔2 전환 프리셋. 기본값 Shift+우클릭. */
    public InputPreset skillSwitchPreset(WeaponCategory category) {
        return readInputPreset(category, "switch", "SHIFT_RIGHT_CLICK");
    }

    private InputPreset readInputPreset(WeaponCategory category, String action, String defaultRaw) {
        InputPreset fallback = InputPreset.parse(defaultRaw, InputPreset.COMMAND_ONLY);
        if (category == null) {
            return fallback;
        }
        String raw = getString("skills.inputs." + category.inputGroup() + "." + action, defaultRaw);
        return InputPreset.parse(raw, fallback);
    }

    /** 상자·문·작업대 같은 상호작용 블록 우클릭은 바닐라 동작에 넘김. */
    public boolean skillBlockInteractionGuard() {
        return getBoolean("skills.block-interaction-guard", true);
    }

    public long skillSwitchDebounceMillis() {
        return Math.max(0L, getLong("skills.switch-debounce-ms", 150L));
    }

    // --- skills.input-mode (0.2.1) ---
    /**
     * 0.2.1 입력 방식. 기본값 F_CHAIN(EliteMobs식 F 커맨드 체인).
     * DIRECT를 지정하면 0.2.0 B안(우클릭/좌클릭 발동·Shift+우클릭 전환)을 그대로 사용합니다.
     */
    public SkillInputMode skillInputMode() {
        return SkillInputMode.parse(getString("skills.input-mode", "f_chain"), SkillInputMode.F_CHAIN);
    }

    // --- skills.f-chain (0.2.1) ---
    public long fChainToggleDoubleTapMillis() {
        return Math.max(0L, getLong("skills.f-chain.toggle-double-tap-ms", 600L));
    }

    public long fChainWindowMillis() {
        return Math.max(50L, Math.min(10_000L, getLong("skills.f-chain.window-ms", 2000L)));
    }

    public boolean fChainDefaultEnabled() {
        return getBoolean("skills.f-chain.default-enabled", true);
    }

    public String fChainArmSound() {
        return getString("skills.f-chain.arm-sound", "BLOCK_NOTE_BLOCK_HAT");
    }

    public String fChainToggleSound() {
        return getString("skills.f-chain.toggle-sound", "BLOCK_NOTE_BLOCK_PLING");
    }

    public String fChainCancelSound() {
        return getString("skills.f-chain.cancel-sound", "BLOCK_NOTE_BLOCK_BASS");
    }

    public float fChainArmPitch() {
        return (float) getDouble("skills.f-chain.arm-pitch", 1.2);
    }

    public float fChainToggleOnPitch() {
        return (float) getDouble("skills.f-chain.toggle-on-pitch", 1.4);
    }

    public float fChainToggleOffPitch() {
        return (float) getDouble("skills.f-chain.toggle-off-pitch", 0.8);
    }

    public float fChainCancelPitch() {
        return (float) getDouble("skills.f-chain.cancel-pitch", 0.8);
    }

    public float fChainVolume() {
        return (float) Math.max(0.0, Math.min(1.0, getDouble("skills.f-chain.volume", 0.8)));
    }

    public String fChainFormatOff() {
        return getString("skills.f-chain.format-off", DEFAULT_FCHAIN_FORMAT_OFF);
    }

    public String fChainFormatOn() {
        return getString("skills.f-chain.format-on", DEFAULT_FCHAIN_FORMAT_ON);
    }

    public String fChainFormatArmed() {
        return getString("skills.f-chain.format-armed", DEFAULT_FCHAIN_FORMAT_ARMED);
    }

    public static final String DEFAULT_FCHAIN_FORMAT_OFF =
            "<gray>✦ 스킬 모드 OFF</gray> <dark_gray>·</dark_gray> <gray>Shift+F 2번으로 켜기</gray>";
    public static final String DEFAULT_FCHAIN_FORMAT_ON =
            "<aqua>✦ 스킬 모드 ON</aqua> <dark_gray>·</dark_gray> <gray>[F] 선택 | {first} / {second}</gray>";
    public static final String DEFAULT_FCHAIN_FORMAT_ARMED =
            "<yellow>▶</yellow> <white>[F] {first}</white> <dark_gray>·</dark_gray> <white>[좌] {second}</white> <dark_gray>·</dark_gray> <dark_gray>[우] {third}</dark_gray> <gray>({seconds}초)</gray>";

    // --- skills.hud (0.2.0) ---
    public boolean skillHudActionbarEnabled() {
        return getBoolean("skills.hud.actionbar-enabled", true);
    }

    public int skillHudRefreshTicks() {
        return Math.max(2, Math.min(200, getInt("skills.hud.refresh-ticks", 10)));
    }

    public int skillHudMessageHoldTicks() {
        return Math.max(0, Math.min(400, getInt("skills.hud.message-hold-ticks", 30)));
    }

    public String skillHudFormatReady() {
        return getString("skills.hud.format-ready", DEFAULT_FORMAT_READY);
    }

    public String skillHudFormatCooldown() {
        return getString("skills.hud.format-cooldown", DEFAULT_FORMAT_COOLDOWN);
    }

    public String skillHudFormatLocked() {
        return getString("skills.hud.format-locked", DEFAULT_FORMAT_LOCKED);
    }

    public boolean skillSwitchSound() {
        return getBoolean("skills.hud.switch-sound", true);
    }

    public boolean skillSwitchParticle() {
        return getBoolean("skills.hud.switch-particle", true);
    }

    public static final String DEFAULT_FORMAT_READY =
            "<aqua>✦ <bold>{skill}</bold> 준비됨</aqua> <dark_gray>·</dark_gray> <gray>전환 {other} ({key})</gray>";
    public static final String DEFAULT_FORMAT_COOLDOWN =
            "<yellow>✦ <bold>{skill}</bold></yellow> <white>{seconds}초</white> <dark_gray>·</dark_gray> <gray>전환 {other} ({key})</gray>";
    public static final String DEFAULT_FORMAT_LOCKED =
            "<gray>✦ {category} 스킬 해금 Lv.{unlock}</gray> <dark_gray>(현재 Lv.{level})</dark_gray>";

    // --- 견인 인챈트 (0.2.0, 0.2.1 A안 target-distance 2.6) ---
    public double pullTargetDistance() {
        return Math.max(0.5, enchantDouble("pull", "target-distance", 2.6));
    }

    public double pullGuardMargin() {
        return Math.max(0.0, enchantDouble("pull", "guard-margin", 0.25));
    }

    public double pullYLift() {
        return Math.max(0.0, enchantDouble("pull", "y-lift", 0.30));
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

    public boolean enchantBoolean(String enchantId, String key, boolean def) {
        return getBoolean("enchants." + enchantId + "." + key, def);
    }

    /**
     * 0.3.0 2차 인챈트 PvE 전용 정책: {@code enchants.<id>.allow-pvp} 기본값 false.
     * false면 플레이어(PvP) 대상에게는 그 인챈트 효과가 적용되지 않습니다.
     */
    public boolean enchantAllowPvp(String enchantId) {
        return getBoolean("enchants." + enchantId + ".allow-pvp", false);
    }

    /**
     * 0.3.0: 신속 ↔ 2단 점프·착지 충격파 상호 배타 옵션.
     * false(기본)면 모루 합성에서 함께 붙일 수 없고, true면 한 장비에 모두 붙일 수 있습니다.
     * (이미 합성된 장비는 소급 삭제하지 않고, 발동 시에도 이 값을 다시 확인합니다.)
     */
    public boolean allowSpeedWithDoubleJump() {
        return getBoolean("enchants.allow-speed-with-double-jump", false);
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
