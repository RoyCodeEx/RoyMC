package com.roy.royrpg.config;

import com.roy.royrpg.RoyRPGPlugin;
import com.roy.royrpg.skill.InputPreset;
import com.roy.royrpg.skill.SkillInputMode;
import com.roy.royrpg.weapon.WeaponCategory;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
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

    /** 0.7.1: true(기본)면 Frontier 월드에서만 무기 숙련도 XP를 획득합니다 (Homestead·Haven·분리 월드는 0). */
    public boolean weaponFrontierOnlyXp() {
        return getBoolean("weapon.frontier-only-xp", true);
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
        return getBoolean("skills.f-chain.default-enabled", false);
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
            "<aqua>✦ 스킬 모드 ON</aqua> <dark_gray>·</dark_gray> <gray>[F] 선택 → [좌] {first} / [우] {second}</gray>";
    public static final String DEFAULT_FCHAIN_FORMAT_ARMED =
            "<yellow>▶</yellow> <white>[좌] {first}</white> <dark_gray>·</dark_gray> <white>[우] {second}</white> <dark_gray>·</dark_gray> <gray>[F] 보류 ({seconds}초)</gray>";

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

    public String jobString(String jobId, String key, String def) {
        return getString("jobs." + jobId + "." + key, def);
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

    // --- 0.4.0 sidebar (우측 3줄 미니 사이드바) ---
    public boolean sidebarEnabled() {
        return getBoolean("sidebar.enabled", true);
    }

    public int sidebarRefreshTicks() {
        return Math.max(5, Math.min(200, getInt("sidebar.refresh-ticks", 20)));
    }

    // --- 0.4.0 xp-bossbar (XP 획득 상단 보스바) ---
    public boolean xpBossBarEnabled() {
        return getBoolean("xp-bossbar.enabled", true);
    }

    public int xpBossBarDurationTicks() {
        return Math.max(10, Math.min(600, getInt("xp-bossbar.duration-ticks", 60)));
    }

    public String xpBossBarFormat() {
        return getString("xp-bossbar.format", "{icon} {name} Lv.{level} · {percent}% (+{xp} XP)");
    }

    public net.kyori.adventure.bossbar.BossBar.Color xpBossBarColor() {
        return com.roy.royrpg.hud.XpBossBarService.parseColor(getString("xp-bossbar.color", "BLUE"));
    }

    public net.kyori.adventure.bossbar.BossBar.Overlay xpBossBarOverlay() {
        return com.roy.royrpg.hud.XpBossBarService.parseOverlay(getString("xp-bossbar.overlay", "SOLID"));
    }

    /** 0.14.3: RoyMob 보스바가 보이는 동안 상단 경험치 보스바 숨김 (기본 true). */
    public boolean xpBossBarHideDuringBoss() {
        return getBoolean("xp-bossbar.hide-during-boss", true);
    }

    // --- 0.4.0 levelup (레벨업 중앙 타이틀 + 축하 연출) ---
    public boolean levelUpEnabled() {
        return getBoolean("levelup.enabled", true);
    }

    public int levelUpFadeInTicks() {
        return Math.max(0, Math.min(100, getInt("levelup.fade-in-ticks", 5)));
    }

    public int levelUpStayTicks() {
        return Math.max(1, Math.min(400, getInt("levelup.stay-ticks", 40)));
    }

    public int levelUpFadeOutTicks() {
        return Math.max(0, Math.min(100, getInt("levelup.fade-out-ticks", 10)));
    }

    // --- 0.5.0 일일 퀘스트 (quests.*) ---
    public boolean questsEnabled() {
        return getBoolean("quests.enabled", true);
    }

    /** 일일 퀘스트 하루 경계 시각(시, KST). 기본 5 = 새벽 05:00 KST. */
    public int questResetHour() {
        return Math.max(0, Math.min(23, getInt("quests.daily.reset-hour", 5)));
    }

    public int questInt(String questTypeId, String key, int def) {
        return getInt("quests.daily." + questTypeId.toLowerCase(java.util.Locale.ROOT) + "." + key, def);
    }

    public String questString(String questTypeId, String key, String def) {
        return getString("quests.daily." + questTypeId.toLowerCase(java.util.Locale.ROOT) + "." + key, def);
    }

    public List<String> questStringList(String questTypeId, String key) {
        return getStringList("quests.daily." + questTypeId.toLowerCase(java.util.Locale.ROOT) + "." + key);
    }

    // --- 0.6.0 파티 (party.*) ---
    /** party.persist: true(기본)면 파티를 DB(royrpg_parties·royrpg_party_members)에 저장해 재시작 후에도 유지합니다. */
    public boolean partyPersist() {
        return getBoolean("party.persist", true);
    }

    public int partyMaxSize() {
        return Math.max(1, Math.min(8, getInt("party.max-size", 4)));
    }

    /** party.friendly-fire: false(기본)면 같은 파티원 사이의 피해를 취소합니다. */
    public boolean partyFriendlyFire() {
        return getBoolean("party.friendly-fire", false);
    }

    public double partyShareRadius() {
        return Math.max(0.0, getDouble("party.share-radius", 48.0));
    }

    /** party.require-hit: true(기본)면 그 몹을 1대 이상 때린 파티원에게만 처치 XP를 공유합니다. */
    public boolean partyRequireHit() {
        return getBoolean("party.require-hit", true);
    }

    public long partyInviteExpireMillis() {
        return Math.max(1L, getLong("party.invite-expire-seconds", 60L)) * 1000L;
    }

    public boolean partyShareHuntQuest() {
        return getBoolean("party.share-hunt-quest", true);
    }

    public boolean partyShareGatherQuest() {
        return getBoolean("party.share-gather-quest", false);
    }

    /**
     * 파티 처치 XP 배율 — 적격 공유 인원(처치자 포함) 기준.
     * 기본: 1인 1.0 / 2인 0.75 / 3인 0.65 / 4인 이상 0.55 (party.xp-multipliers."N").
     */
    public double partyXpMultiplier(int members) {
        int count = Math.max(1, members);
        double fallback = count == 1 ? 1.0 : count == 2 ? 0.75 : count == 3 ? 0.65 : 0.55;
        return Math.max(0.0, getDouble("party.xp-multipliers." + count, fallback));
    }

    // --- 0.6.0 Frontier 전용 동적 난이도 (scaling.*) ---
    public boolean scalingEnabled() {
        return getBoolean("scaling.enabled", true);
    }

    public double scalingSearchRadius() {
        return Math.max(1.0, getDouble("scaling.search-radius", 64.0));
    }

    public double scalingMaxHpMultiplier() {
        return Math.max(1.0, getDouble("scaling.max-hp-multiplier", 2.5));
    }

    public double scalingMaxAtkMultiplier() {
        return Math.max(1.0, getDouble("scaling.max-atk-multiplier", 1.8));
    }

    public double scalingWeaponHpFactor() {
        return getDouble("scaling.weapon-hp-factor", 0.08);
    }

    public double scalingGearHpFactor() {
        return getDouble("scaling.gear-hp-factor", 0.12);
    }

    public double scalingWeaponAtkFactor() {
        return getDouble("scaling.weapon-atk-factor", 0.04);
    }

    public double scalingGearAtkFactor() {
        return getDouble("scaling.gear-atk-factor", 0.06);
    }

    public double scalingXpBonusFactor() {
        return getDouble("scaling.xp-bonus-factor", 0.5);
    }

    public double scalingMaxXpMultiplier() {
        return Math.max(1.0, getDouble("scaling.max-xp-multiplier", 1.8));
    }

    public double scalingShowNameMinScale() {
        return getDouble("scaling.show-name-min-scale", 1.25);
    }

    public boolean scalingNameVisible() {
        return getBoolean("scaling.name-visible", false);
    }

    public String scalingNameFormat() {
        return getString("scaling.name-format", "Lv.{level} {mob}");
    }

    public double scalingLevelPerScale() {
        return Math.max(0.1, getDouble("scaling.level-per-scale", 4.0));
    }

    public double scalingMaxGearScore() {
        return Math.max(0.0, getDouble("scaling.gear-score.max", 10.0));
    }

    public double scalingSpecialEnchantScore() {
        return getDouble("scaling.gear-score.special-enchant-score", 0.5);
    }

    public double scalingVanillaEnchantPerLevel() {
        return getDouble("scaling.gear-score.vanilla-enchant-per-level", 0.1);
    }

    public double scalingArmorScore(String tier) {
        return getDouble("scaling.gear-score.armor." + tier.toLowerCase(java.util.Locale.ROOT), 0.0);
    }

    public double scalingWeaponTierScore(String tier) {
        return getDouble("scaling.gear-score.weapon-tier." + tier.toLowerCase(java.util.Locale.ROOT), 0.0);
    }

    public String scalingMobName(org.bukkit.entity.EntityType type) {
        if (type == null) {
            return null;
        }
        return getString("scaling.mob-names." + type.name(), null);
    }

    // --- 0.6.0 사이드바 파티원 줄 ---
    public int sidebarPartyNameMaxLength() {
        return Math.max(1, Math.min(16, getInt("sidebar.party-name-max-length", 10)));
    }

    public String sidebarPartyFormat() {
        return getString("sidebar.party-format", "<white>{name}</white> <red>❤{hp}</red> <gray>{dist}m</gray>");
    }

    public String sidebarPartyOtherWorld() {
        return getString("sidebar.party-other-world", "<white>{name}</white> <gray>다른월드</gray>");
    }

    public String sidebarPartyOffline() {
        return getString("sidebar.party-offline", "<white>{name}</white> <gray>오프라인</gray>");
    }

    // --- 0.7.0 정예 몬스터 (special.*) ---
    public boolean specialEnabled() {
        return getBoolean("special.enabled", true);
    }

    /** B안: Frontier 자연 스폰(NATURAL) 몹을 정예로 승격할지 여부 (관리자 GUI 토글 special.wild-enabled). */
    public boolean specialWildEnabled() {
        return getBoolean("special.wild-enabled", true);
    }

    public double specialWildSpawnChance() {
        return Math.max(0.0, Math.min(1.0, getDouble("special.wild-spawn-chance", 0.04)));
    }

    public List<String> specialWildSpawnReasons() {
        return getStringList("special.wild-spawn-reasons");
    }

    public double specialWildCapRadius() {
        return Math.max(1.0, getDouble("special.wild-cap-radius", 64.0));
    }

    public int specialWildCapCount() {
        return Math.max(0, getInt("special.wild-cap-count", 2));
    }

    public boolean specialNameVisible() {
        return getBoolean("special.name-visible", true);
    }

    public String specialNameFormat() {
        return getString("special.name-format", "[{tier}] {element} {role} {mob}");
    }

    public double specialMaxTotalHpMultiplier() {
        return Math.max(1.0, getDouble("special.max-total-hp-multiplier", 3.0));
    }

    public int specialAuraIntervalTicks() {
        return Math.max(5, Math.min(200, getInt("special.aura-interval-ticks", 20)));
    }

    public double specialAuraNearRadius() {
        return Math.max(0.0, getDouble("special.aura-near-radius", 32.0));
    }

    public int specialAuraParticleCount() {
        return Math.max(1, Math.min(16, getInt("special.aura-particle-count", 2)));
    }

    public int specialMaxDailyCoins() {
        return Math.max(0, getInt("special.max-daily-coins", 6));
    }

    public double specialTierDouble(com.roy.royrpg.special.SpecialTier tier, String key, double def) {
        if (tier == null) {
            return def;
        }
        return getDouble("special." + tier.configKey() + "." + key, def);
    }

    public int specialTierInt(com.roy.royrpg.special.SpecialTier tier, String key, int def) {
        if (tier == null) {
            return def;
        }
        return getInt("special." + tier.configKey() + "." + key, def);
    }

    public double specialTierScale(com.roy.royrpg.special.SpecialTier tier) {
        double def = tier == com.roy.royrpg.special.SpecialTier.BOSS ? 1.40 : 1.15;
        return Math.max(0.5, Math.min(4.0, specialTierDouble(tier, "scale", def)));
    }

    public double specialTierHpMultiplier(com.roy.royrpg.special.SpecialTier tier) {
        double def = tier == com.roy.royrpg.special.SpecialTier.BOSS ? 3.0 : 1.5;
        return Math.max(1.0, specialTierDouble(tier, "hp-multiplier", def));
    }

    public double specialTierAtkMultiplier(com.roy.royrpg.special.SpecialTier tier) {
        double def = tier == com.roy.royrpg.special.SpecialTier.BOSS ? 1.5 : 1.25;
        return Math.max(1.0, specialTierDouble(tier, "atk-multiplier", def));
    }

    /** 정예/보스 처치 XP 배율 (ELITE 2.0 / BOSS 3.0). */
    public double specialTierXpMultiplier(com.roy.royrpg.special.SpecialTier tier) {
        double def = tier == com.roy.royrpg.special.SpecialTier.BOSS ? 3.0 : 2.0;
        return Math.max(1.0, specialTierDouble(tier, "xp-multiplier", def));
    }

    public int specialTierCoinMin(com.roy.royrpg.special.SpecialTier tier) {
        return Math.max(1, specialTierInt(tier, "coin-min", 1));
    }

    public int specialTierCoinMax(com.roy.royrpg.special.SpecialTier tier) {
        int min = specialTierCoinMin(tier);
        return Math.max(min, specialTierInt(tier, "coin-max", 2));
    }

    // --- 0.14.3 정예(ELITE) 외형(elite_crest 투구 + GOLD 발광) · 마을 귀환 주문서 확률 드랍 ---

    /** 정예 외형(전용 투구 + 발광) ON/OFF (special.elite.visual.enabled, 기본 true). */
    public boolean specialEliteVisualEnabled() {
        return getBoolean("special.elite.visual.enabled", true);
    }

    /** 정예 GOLD 발광 윤곽선 ON/OFF (special.elite.visual.glowing, 기본 false — 0.15.1 부터 OFF, 켜면 기존 GOLD 발광). */
    public boolean specialEliteVisualGlowing() {
        return getBoolean("special.elite.visual.glowing", false);
    }

    /** 정예 발광 색 이름 (special.elite.visual.glow-color, 기본 GOLD · NamedTextColor 이름). */
    public String specialEliteVisualGlowColorName() {
        String raw = getString("special.elite.visual.glow-color", "GOLD");
        return raw == null || raw.isBlank() ? "GOLD" : raw.trim().toUpperCase(java.util.Locale.ROOT);
    }

    /** 정예 발광 색 — NamedTextColor 로 해석하며 알 수 없는 이름이면 GOLD. */
    public net.kyori.adventure.text.format.NamedTextColor specialEliteVisualGlowColor() {
        net.kyori.adventure.text.format.NamedTextColor parsed =
                net.kyori.adventure.text.format.NamedTextColor.NAMES.value(specialEliteVisualGlowColorName().toLowerCase(java.util.Locale.ROOT));
        return parsed == null ? net.kyori.adventure.text.format.NamedTextColor.GOLD : parsed;
    }

    /** 정예 전용 투구 item_model (special.elite.visual.helm-model, 기본 roymc:elite_crest). */
    public String specialEliteVisualHelmModel() {
        String raw = getString("special.elite.visual.helm-model", "roymc:elite_crest");
        return raw == null || raw.isBlank() ? "roymc:elite_crest" : raw.trim();
    }

    /** 정예 처치 시 마을 귀환 주문서 드랍 확률 (special.elite.return-scroll-chance, 기본 0.15 · 0 이면 비활성). */
    public double specialEliteReturnScrollChance() {
        return Math.max(0.0, Math.min(1.0, getDouble("special.elite.return-scroll-chance", 0.15)));
    }

    public double specialRoleDouble(com.roy.royrpg.special.SpecialRole role, String key, double def) {
        if (role == null) {
            return def;
        }
        return getDouble("special.roles." + role.configKey() + "." + key, def);
    }

    public int specialRoleInt(com.roy.royrpg.special.SpecialRole role, String key, int def) {
        if (role == null) {
            return def;
        }
        return getInt("special.roles." + role.configKey() + "." + key, def);
    }

    public String specialRoleString(com.roy.royrpg.special.SpecialRole role, String key, String def) {
        if (role == null) {
            return def;
        }
        return getString("special.roles." + role.configKey() + "." + key, def);
    }

    public double specialElementDouble(com.roy.royrpg.special.SpecialElement element, String key, double def) {
        if (element == null) {
            return def;
        }
        return getDouble("special.elements." + element.configKey() + "." + key, def);
    }

    public int specialElementInt(com.roy.royrpg.special.SpecialElement element, String key, int def) {
        if (element == null) {
            return def;
        }
        return getInt("special.elements." + element.configKey() + "." + key, def);
    }

    // --- 0.7.0 현상수배 퀘스트(ELITE_HUNT) + 🧭 토벌 나침반 (bounty.*) ---
    /** quests.daily.elite-bounty-chance: 슬롯 2 랜덤 풀에 ELITE_HUNT가 포함될 확률 (기본 0.40). */
    public double eliteBountyChance() {
        return Math.max(0.0, Math.min(1.0, getDouble("quests.daily.elite-bounty-chance", 0.40)));
    }

    public boolean bountyEnabled() {
        return getBoolean("bounty.enabled", true);
    }

    public double bountyMinDistance() {
        return Math.max(16.0, getDouble("bounty.min-distance", 120.0));
    }

    public double bountyMaxDistance() {
        return Math.max(bountyMinDistance(), getDouble("bounty.max-distance", 250.0));
    }

    public int bountySpawnAttempts() {
        return Math.max(1, Math.min(128, getInt("bounty.spawn-attempts", 24)));
    }

    public String bountyCompassName() {
        return getString("bounty.compass-name", "<aqua><bold>🧭 토벌 나침반</bold></aqua>");
    }

    public int bountyActionbarIntervalTicks() {
        return Math.max(5, Math.min(100, getInt("bounty.actionbar-interval-ticks", 15)));
    }

    public String bountyActionbarFormat() {
        return getString("bounty.actionbar-format",
                "🧭 <yellow>[정예] {label}</yellow> <gray>·</gray> <white>{direction} {distance}m</white>");
    }

    public String bountyActionbarOtherWorldFormat() {
        return getString("bounty.actionbar-other-world-format",
                "🧭 <yellow>[정예] {label}</yellow> <gray>·</gray> <white>{world}</white>");
    }

    public String bountyActionbarMissingFormat() {
        return getString("bounty.actionbar-missing-format",
                "🧭 <yellow>[정예] {label}</yellow> <gray>·</gray> <red>대상 사라짐</red> <gray>(나침반 우클릭 재추적)</gray>");
    }

    public double bountyGlowRadius() {
        return Math.max(1.0, getDouble("bounty.glow-radius", 30.0));
    }

    public long bountyRetrackCooldownMillis() {
        return Math.max(0L, getLong("bounty.retrack-cooldown-seconds", 60L)) * 1000L;
    }

    // --- 0.8.0 Frontier Wave (wave.*) ---
    public boolean waveEnabled() {
        return getBoolean("wave.enabled", true);
    }

    public int waveTotalWaves() {
        return Math.max(1, Math.min(20, getInt("wave.total-waves", 5)));
    }

    /** 동시 생존 상한 (기본 24). 초과분은 큐에 대기하다가 처치되면 추가 스폰합니다. */
    public int waveMaxAliveMobs() {
        return Math.max(1, Math.min(64, getInt("wave.max-alive-mobs", 24)));
    }

    public int waveMaxActiveSessions() {
        return Math.max(1, Math.min(4, getInt("wave.max-active-sessions", 1)));
    }

    public int waveTimeLimitSeconds() {
        return Math.max(1, getInt("wave.time-limit-seconds", 300));
    }

    public int waveLeaveGraceSeconds() {
        return Math.max(0, Math.min(600, getInt("wave.leave-grace-seconds", 20)));
    }

    /** 시작 시 같은 월드·이 반경 안의 파티원이 자동 참여합니다. */
    public double waveParticipantRadius() {
        return Math.max(8.0, getDouble("wave.participant-radius", 48.0));
    }

    /** 참가자가 이 반경을 벗어나면 이탈로 판정합니다 (leave-grace-seconds 유예 후 전원 이탈 시 FAILED_LEFT). */
    public double waveLeaveRadius() {
        return Math.max(waveParticipantRadius(), getDouble("wave.leave-radius", 64.0));
    }

    public int waveTickIntervalTicks() {
        return Math.max(1, Math.min(100, getInt("wave.tick-interval-ticks", 5)));
    }

    public boolean waveForceLoadChunks() {
        return getBoolean("wave.force-load-chunks", true);
    }

    public int waveForceLoadChunkRadius() {
        return Math.max(0, Math.min(8, getInt("wave.force-load-chunk-radius", 2)));
    }

    public String waveBossbarColor() {
        return getString("wave.bossbar.color", "RED");
    }

    public String waveBossbarOverlay() {
        return getString("wave.bossbar.overlay", "NOTCHED_10");
    }

    public String waveBossbarFormat() {
        return getString("wave.bossbar.format", "🌊 웨이브 {wave}/{waves} · 남은 적 {remaining} · 남은 시간 {time}");
    }

    public double waveSpawnMinRadius() {
        return Math.max(1.0, getDouble("wave.spawn.min-radius", 12.0));
    }

    public double waveSpawnMaxRadius() {
        return Math.max(waveSpawnMinRadius(), getDouble("wave.spawn.max-radius", 24.0));
    }

    public int waveSpawnBatch() {
        return Math.max(1, Math.min(24, getInt("wave.spawn.batch-size", 4)));
    }

    public int waveSpawnAttempts() {
        return Math.max(1, Math.min(128, getInt("wave.spawn.attempts", 24)));
    }

    public int waveNormalBaseCount() {
        return Math.max(1, getInt("wave.waves.normal.base-count", 6));
    }

    public int waveNormalCountPerWave() {
        return Math.max(0, getInt("wave.waves.normal.count-per-wave", 2));
    }

    public double waveNormalEliteChance() {
        return Math.max(0.0, Math.min(1.0, getDouble("wave.waves.normal.elite-chance", 0.20)));
    }

    public List<String> waveNormalMobTypes() {
        return getStringList("wave.waves.normal.mob-types");
    }

    public int waveFinalBossCount() {
        return Math.max(0, Math.min(4, getInt("wave.waves.final.boss-count", 1)));
    }

    public int waveFinalEliteCount() {
        return Math.max(0, Math.min(32, getInt("wave.waves.final.elite-count", 2)));
    }

    public int waveFinalNormalCount() {
        return Math.max(0, Math.min(32, getInt("wave.waves.final.normal-count", 4)));
    }

    public String waveBossType() {
        return getString("wave.waves.final.boss-type", "ZOMBIE");
    }

    public String waveBossRole() {
        return getString("wave.waves.final.boss-role", "CHARGER");
    }

    public String waveBossElement() {
        return getString("wave.waves.final.boss-element", "IRON");
    }

    /** 정예 처치 시 도전장의 뿔피리 드롭 확률 (0.14.4: 0.20 → 0.05 = 5%). */
    public double waveDropEliteHornChance() {
        return Math.max(0.0, Math.min(1.0, getDouble("wave.drops.elite-horn-chance", 0.05)));
    }

    /** 보스 처치 시 도전장의 뿔피리 드롭 확률 (0.14.4: 1.0 → 0.30 = 30%). */
    public double waveDropBossHornChance() {
        return Math.max(0.0, Math.min(1.0, getDouble("wave.drops.boss-horn-chance", 0.30)));
    }

    // --- 0.14.4 웨이브 전용 파티 난이도 배율 (tower.scaling.party-hp-multiplier 와 동일 패턴) ---
    /** 웨이브 파티 인원별 체력 배율 (기본 1인 1.0 / 2인 1.5 / 3인 2.0 / 4인 2.5). */
    public double wavePartyHpMultiplier(int members) {
        int count = Math.max(1, Math.min(8, members));
        double fallback = count <= 1 ? 1.0 : count == 2 ? 1.5 : count == 3 ? 2.0 : 2.5;
        return Math.max(1.0, getDouble("wave.party-hp-multiplier." + count, fallback));
    }

    /** 웨이브 파티 인원별 공격력 배율 (기본 1인 1.0 / 2인 1.1 / 3인 1.2 / 4인 1.3). */
    public double wavePartyAtkMultiplier(int members) {
        int count = Math.max(1, Math.min(8, members));
        double fallback = count <= 1 ? 1.0 : count == 2 ? 1.1 : count == 3 ? 1.2 : 1.3;
        return Math.max(1.0, getDouble("wave.party-atk-multiplier." + count, fallback));
    }

    // --- 0.14.4 웨이브 나팔 위치 이탈 회복(리쉬) ---
    /** 웨이브 리쉬(나팔 위치에서 max-distance 이상 이탈한 웨이브 몹이 초당 heal-percent-per-second% 서서히 회복) ON/OFF. */
    public boolean waveLeashEnabled() {
        return getBoolean("wave.leash.enabled", true);
    }

    /** 웨이브 시작(나팔) 위치에서 이 거리(블록 · 3D)를 넘어가면 리쉬 발동 (기본 48.0). */
    public double waveLeashMaxDistance() {
        return Math.max(4.0, getDouble("wave.leash.max-distance", 48.0));
    }

    /** 웨이브 리쉬 중 초당 최대 체력의 이 비율(%) 만큼 서서히 회복 (기본 5.0 = 5%/s). */
    public double waveLeashHealPercentPerSecond() {
        return Math.max(0.0, Math.min(100.0, getDouble("wave.leash.heal-percent-per-second", 5.0)));
    }

    public int waveRewardCoinMin() {
        return Math.max(0, getInt("wave.rewards.coin-min", 5));
    }

    public int waveRewardCoinMax() {
        return Math.max(waveRewardCoinMin(), getInt("wave.rewards.coin-max", 8));
    }

    /** 웨이브 클리어 출석 코인 일일 캡 (별도 테이블 royrpg_wave_coins, 기본 10). */
    public int waveRewardDailyCoinCap() {
        return Math.max(0, getInt("wave.rewards.daily-coin-cap", 10));
    }

    /** 웨이브 클리어 시 참가자 전원에게 주는 무기 숙련도 XP 보너스 (Frontier 전용 규칙 준수). */
    public double waveRewardWeaponXpBonus() {
        return Math.max(0.0, getDouble("wave.rewards.weapon-xp-bonus", 60.0));
    }

    /** 0.8.0: 일일 퀘스트 슬롯 2 후보에 WAVE_CLEAR를 포함할지 (quests.daily.include-wave-quest, 기본 true). */
    public boolean waveQuestEnabled() {
        return waveEnabled() && getBoolean("quests.daily.include-wave-quest", true);
    }

    // --- 0.12.1 일일 퀘스트 무료 리롤 (quests.daily.reroll-*) · 0.14.2 하루 기본 2회 ---
    /** 0.12.1: 슬롯 2 랜덤 미션 무료 리롤 사용 여부 (quests.daily.reroll-enabled, 기본 true). */
    public boolean questRerollEnabled() {
        return getBoolean("quests.daily.reroll-enabled", true);
    }

    /** 0.12.1: 하루 리롤 횟수 (quests.daily.reroll-limit, 0.14.2부터 기본 2 · 0~10). */
    public int questRerollLimit() {
        return Math.max(0, Math.min(10, getInt("quests.daily.reroll-limit", 2)));
    }

    /** 0.12.1: OP(player.isOp()) 테스트 편의 — 리롤 횟수 제한 무시 (quests.daily.reroll-op-bypass-limit, 기본 true). */
    public boolean questRerollOpBypassLimit() {
        return getBoolean("quests.daily.reroll-op-bypass-limit", true);
    }

    // --- 0.9.0 무한의 탑 (tower.*) ---
    public boolean towerEnabled() {
        return getBoolean("tower.enabled", true);
    }

    /** 탑이 생성되는 월드 이름 (기본 "Haven"). */
    public String towerWorldName() {
        String raw = getString("tower.world", "Haven");
        return raw == null || raw.isBlank() ? "Haven" : raw.trim();
    }

    /** 동시 입장 세션 상한 (파티/솔로 1팀 = 1세션, 기본 1). */
    public int towerMaxParties() {
        return Math.max(1, Math.min(8, getInt("tower.max-parties", 1)));
    }

    /** 일일 도전 횟수 (기본 2 · royrpg_tower_daily). */
    public int towerDailyEntries() {
        return Math.max(1, Math.min(99, getInt("tower.daily-entries", 2)));
    }

    public int towerMaxAliveMobs() {
        return Math.max(1, Math.min(64, getInt("tower.max-alive-mobs", 24)));
    }

    public int towerTickIntervalTicks() {
        return Math.max(2, Math.min(100, getInt("tower.tick-interval-ticks", 10)));
    }

    /** tower.rooms.<theme>.origin 이 설정되어 있으면 {x,y,z} 를 돌려주고, 아니면 null. */
    public int[] towerRoomOrigin(String theme) {
        if (theme == null || theme.isBlank()) {
            return null;
        }
        String base = "tower.rooms." + theme.toLowerCase(java.util.Locale.ROOT) + ".origin";
        if (!cfg().contains(base + ".x") || !cfg().contains(base + ".y") || !cfg().contains(base + ".z")) {
            return null;
        }
        return new int[]{
                cfg().getInt(base + ".x"),
                cfg().getInt(base + ".y"),
                cfg().getInt(base + ".z")
        };
    }

    /** true면 다음 입장 때 아레나를 자동 생성하고, 생성 후 false로 바꿔 OP 꾸미기를 보호합니다. */
    public boolean towerAutoGenerate(String theme) {
        if (theme == null || theme.isBlank()) {
            return false;
        }
        return getBoolean("tower.rooms." + theme.toLowerCase(java.util.Locale.ROOT) + ".auto-generate", false);
    }

    public double towerHpPerFloor() {
        return Math.max(0.0, getDouble("tower.scaling.hp-per-floor", 0.15));
    }

    public double towerAtkPerFloor() {
        return Math.max(0.0, getDouble("tower.scaling.atk-per-floor", 0.08));
    }

    public double towerMaxHpMultiplier() {
        return Math.max(1.0, getDouble("tower.scaling.max-hp-multiplier", 8.0));
    }

    public double towerMaxAtkMultiplier() {
        return Math.max(1.0, getDouble("tower.scaling.max-atk-multiplier", 4.0));
    }

    /** 파티 인원별 체력 배율 (기본 1인 1.0 / 2인 1.5 / 3인 2.0 / 4인 2.5). */
    public double towerPartyHpMultiplier(int members) {
        int count = Math.max(1, Math.min(8, members));
        double fallback = count <= 1 ? 1.0 : count == 2 ? 1.5 : count == 3 ? 2.0 : 2.5;
        return Math.max(1.0, getDouble("tower.scaling.party-hp-multiplier." + count, fallback));
    }

    public double towerTierDouble(String tier, String key, double def) {
        return getDouble("tower.scaling." + tier + "." + key, def);
    }

    public int towerNormalBaseCount() {
        return Math.max(1, getInt("tower.floor.normal-base", 4));
    }

    public int towerNormalCountPerFloor() {
        return Math.max(0, getInt("tower.floor.normal-per-floor", 1));
    }

    public int towerMidBossAddsBase() {
        return Math.max(0, getInt("tower.floor.mid-boss-adds-base", 2));
    }

    public int towerMidBossAddsPerSet() {
        return Math.max(0, getInt("tower.floor.mid-boss-adds-per-set", 1));
    }

    public int towerBossAddsBase() {
        return Math.max(0, getInt("tower.floor.boss-adds-base", 2));
    }

    public int towerBossAddsPerSet() {
        return Math.max(0, getInt("tower.floor.boss-adds-per-set", 1));
    }

    public List<String> towerThemeMobTypes(String theme) {
        return getStringList("tower.themes." + theme.toLowerCase(java.util.Locale.ROOT) + ".mob-types");
    }

    public String towerThemeMidBossType(String theme) {
        return getString("tower.themes." + theme.toLowerCase(java.util.Locale.ROOT) + ".mid-boss-type", null);
    }

    public String towerThemeBossType(String theme) {
        return getString("tower.themes." + theme.toLowerCase(java.util.Locale.ROOT) + ".boss-type", null);
    }

    public int towerRewardFloorCoinMin() {
        return Math.max(0, getInt("tower.rewards.floor-coin-min", 1));
    }

    public int towerRewardFloorCoinMax() {
        return Math.max(towerRewardFloorCoinMin(), getInt("tower.rewards.floor-coin-max", 2));
    }

    public int towerRewardDailyCoinCap() {
        return Math.max(0, getInt("tower.rewards.daily-coin-cap", 15));
    }

    public int towerRewardFloorXpMin() {
        return Math.max(0, getInt("tower.rewards.floor-xp-min", 25));
    }

    public int towerRewardFloorXpMax() {
        return Math.max(towerRewardFloorXpMin(), getInt("tower.rewards.floor-xp-max", 40));
    }

    public double towerBossReviveTicketChance() {
        return Math.max(0.0, Math.min(1.0, getDouble("tower.rewards.boss-revive-ticket-chance", 0.25)));
    }

    /** tower.rewards.first-clear.<floor> 설정 섹션 (없으면 null). */
    public org.bukkit.configuration.ConfigurationSection towerFirstClearSection() {
        return plugin.getConfig().getConfigurationSection("tower.rewards.first-clear");
    }

    // --- 0.14.0 RoyMob 연동 (tower.boss.*) ---
    /** 무한의 탑 BOSS 층 RoyMob 보스 연동 사용 여부 (RoyMob 미설치 시 자동 폴백). */
    public boolean towerBossEnabled() {
        return getBoolean("tower.boss.enabled", true);
    }

    /** 5층 단위 보스 클리어 시 파티원 개인별 각성석 지급 수. */
    public int towerBossStoneReward() {
        return Math.max(0, Math.min(64, getInt("tower.boss.reward-awakening-stone", 1)));
    }

    /** 5층 단위 보스 클리어 시 파티원 개인별 전용 강화재료 지급 수. */
    public int towerBossMaterialReward() {
        return Math.max(0, Math.min(64, getInt("tower.boss.reward-boss-material", 1)));
    }

    /** 10층 최초 1회 클리어 시 지급하는 에고 무기 선택 교환권 수. */
    public int towerFloor10TicketAmount() {
        return Math.max(0, Math.min(64, getInt("tower.boss.floor-10-first-clear-ticket", 1)));
    }

    // --- 0.10.0 무한의 탑 에고 보상 (tower.rewards.ego-fragment.*) ---
    public double towerBossFragmentChance() {
        return Math.max(0.0, Math.min(1.0, getDouble("tower.rewards.ego-fragment.boss-chance", 1.0)));
    }

    public int towerBossFragmentMin() {
        return Math.max(0, getInt("tower.rewards.ego-fragment.boss-min", 1));
    }

    public int towerBossFragmentMax() {
        return Math.max(towerBossFragmentMin(), getInt("tower.rewards.ego-fragment.boss-max", 2));
    }

    // ------------------------------------------------------------------
    // 0.10.0 → 0.12.0 에고 무기 5종 (ego.* · ego.weapons.<id>.*)
    // ------------------------------------------------------------------
    public static final String EGO_FLAME_SWORD = "flame_sword";
    public static final String EGO_THUNDER_AXE = "thunder_axe";
    public static final String EGO_FROST_BOW = "frost_bow";
    public static final String EGO_JINCHEON = "jincheon";
    public static final String EGO_GOD_EATER = "god_eater";

    public static final String EGO_SKILL_FLAME_PATH = "flame_path";
    public static final String EGO_SKILL_FLAME_WHIRLWIND = "flame_whirlwind";
    public static final String EGO_SKILL_CHAIN_LIGHTNING = "chain_lightning";
    public static final String EGO_SKILL_THUNDER_STRIKE = "thunder_strike";
    public static final String EGO_SKILL_FROST_BURST = "frost_burst";
    public static final String EGO_SKILL_FROST_FIELD = "frost_field";
    public static final String EGO_SKILL_SHOCKWAVE = "shockwave";
    public static final String EGO_SKILL_CHEONBUNG = "cheonbung";
    public static final String EGO_SKILL_CORROSIVE_SLASH = "corrosive_slash";
    public static final String EGO_SKILL_DEVOUR = "devour";

    /** 0.12.0: 에고 스킬 키(스네이크) → config 키(케밥). */
    public static final java.util.Map<String, String> EGO_SKILL_CONFIG_KEYS = java.util.Map.ofEntries(
            java.util.Map.entry(EGO_SKILL_FLAME_PATH, "flame-path"),
            java.util.Map.entry(EGO_SKILL_FLAME_WHIRLWIND, "flame-whirlwind"),
            java.util.Map.entry(EGO_SKILL_CHAIN_LIGHTNING, "chain-lightning"),
            java.util.Map.entry(EGO_SKILL_THUNDER_STRIKE, "thunder-strike"),
            java.util.Map.entry(EGO_SKILL_FROST_BURST, "frost-burst"),
            java.util.Map.entry(EGO_SKILL_FROST_FIELD, "frost-field"),
            java.util.Map.entry(EGO_SKILL_SHOCKWAVE, "shockwave"),
            java.util.Map.entry(EGO_SKILL_CHEONBUNG, "cheonbung"),
            java.util.Map.entry(EGO_SKILL_CORROSIVE_SLASH, "corrosive-slash"),
            java.util.Map.entry(EGO_SKILL_DEVOUR, "devour"));

    private static final double[] EGO_DEFAULT_CHANCE = {0.90, 0.75, 0.55, 0.35, 0.20};
    private static final int[] EGO_DEFAULT_ATTACK_BONUS = {1, 2, 3, 4, 6};
    /** 0.12.2: 진천 전용 강화 증가분 기본값 (누적 +26 — 0→1 +2 · 1→2 +3 · 2→3 +5 · 3→4 +7 · 4→5 +9). */
    private static final int[] EGO_JINCHEON_ATTACK_BONUS = {2, 3, 5, 7, 9};
    /** 0.12.2: 천뢰부 전용 강화 증가분 기본값 (누적 +20 — 0→1 +1 · 1→2 +2 · 2→3 +4 · 3→4 +5 · 4→5 +8). */
    private static final int[] EGO_THUNDER_AXE_ATTACK_BONUS = {1, 2, 4, 5, 8};

    public boolean egoEnabled() {
        return getBoolean("ego.enabled", true);
    }

    public long egoDeniedCooldownMillis() {
        return Math.max(0L, getLong("ego.denied-message-cooldown-ms", 1500L));
    }

    public int egoDedupeIntervalTicks() {
        return Math.max(20, Math.min(1200, getInt("ego.dedupe-interval-ticks", 100)));
    }

    private String egoWeaponBase(String egoId) {
        String id = egoId == null || egoId.isBlank()
                ? EGO_FLAME_SWORD : egoId.toLowerCase(java.util.Locale.ROOT);
        return "ego.weapons." + id;
    }

    /** 0.11.0: ego ID의 코드 정의(없으면 적염도 기본값을 쓰도록 null). */
    private com.roy.royrpg.ego.EgoWeapon egoDef(String egoId) {
        return com.roy.royrpg.ego.EgoWeapon.byIdOrNull(egoId);
    }

    private com.roy.royrpg.ego.EgoWeapon egoDefOrFlame(String egoId) {
        com.roy.royrpg.ego.EgoWeapon def = egoDef(egoId);
        return def == null ? com.roy.royrpg.ego.EgoWeapon.FLAME_SWORD : def;
    }

    public boolean egoWeaponEnabled(String egoId) {
        return egoEnabled() && getBoolean(egoWeaponBase(egoId) + ".enabled", true);
    }

    public Material egoSwordMaterial(String egoId) {
        String fallback = egoDefOrFlame(egoId).defaultMaterial().name();
        String raw = getString(egoWeaponBase(egoId) + ".material", fallback);
        Material material = raw == null ? null : Material.matchMaterial(raw.trim());
        if (material == null) {
            material = Material.matchMaterial(fallback);
        }
        return material == null ? Material.NETHERITE_SWORD : material;
    }

    /** 착용/사용에 필요한 무기 숙련도 레벨 (기본 20 — 검·도끼·활 모두 공통). */
    public int egoRequiredLevel(String egoId) {
        return Math.max(1, getInt(egoWeaponBase(egoId) + ".required-sword-level",
                egoDefOrFlame(egoId).defaultRequiredLevel()));
    }

    public String egoSwordName(String egoId) {
        return getString(egoWeaponBase(egoId) + ".name", egoDefOrFlame(egoId).defaultName());
    }

    /** 0.12.2: config.yml {@code ego.npc.require-sneak} — 0.12.2에서 NPC 클릭 오픈을 없애 더는 쓰지 않습니다(호환용 getter만 유지). */
    public boolean egoNpcRequireSneak() {
        return getBoolean("ego.npc.require-sneak", false);
    }

    /** 0.12.2: 등록 블록 우클릭으로 대장장이 창 열기 ({@code ego.block.enabled}, 기본 true). */
    public boolean egoBlockEnabled() {
        return egoEnabled() && getBoolean("ego.block.enabled", true);
    }

    /** 단계(0~5)에 맞는 item_model 키 문자열 (tier 0: 0~2강 · tier 1: 3~4강 · tier 2: 5강). */
    public int egoModelTier(int level) {
        if (level >= 5) {
            return 2;
        }
        return level >= 3 ? 1 : 0;
    }

    public String egoItemModel(String egoId, int tier) {
        com.roy.royrpg.ego.EgoWeapon def = egoDefOrFlame(egoId);
        String base = egoWeaponBase(egoId) + ".item-models.";
        return switch (tier) {
            case 2 -> getString(base + "tier2", def.defaultTier2Model());
            case 1 -> getString(base + "tier1", def.defaultTier1Model());
            default -> getString(base + "tier0", def.defaultTier0Model());
        };
    }

    /** 타격 사거리 보너스 (블록). 0.0이면 미적용. */
    public double egoReachBonus(String egoId) {
        double def = egoDefOrFlame(egoId).defaultReachBonus();
        double value = getDouble(egoWeaponBase(egoId) + ".reach-bonus", def);
        return value > 0.0 && Double.isFinite(value) ? Math.min(16.0, value) : 0.0;
    }

    /** 0.10.3: 강화 단계별 오라(파티클) 사용 여부 — {@code ego.weapons.<id>.aura.enabled}, 기본 true (키가 없어도 true). */
    public boolean egoAuraEnabled(String egoId) {
        return egoEnabled() && getBoolean(egoWeaponBase(egoId) + ".aura.enabled", true);
    }

    /** 0.10.3: 오라 출력 간격(틱) — {@code ego.weapons.<id>.aura.interval-ticks}, 기본 10 · 4~40 범위로 제한. */
    public long egoAuraIntervalTicks(String egoId) {
        int raw = getInt(egoWeaponBase(egoId) + ".aura.interval-ticks", 10);
        return Math.max(4, Math.min(40, raw));
    }

    public int egoAttackFireTicks(String egoId) {
        int def = egoDefOrFlame(egoId).isFlameSword() ? 80 : 0;
        return Math.max(0, getInt(egoWeaponBase(egoId) + ".attack.fire-ticks", def));
    }

    public double egoAttackBonusDamage(String egoId) {
        return Math.max(0.0, getDouble(egoWeaponBase(egoId) + ".attack.bonus-damage",
                egoDefOrFlame(egoId).defaultAttackBonus()));
    }

    public boolean egoAttackAffectPlayers(String egoId) {
        return getBoolean(egoWeaponBase(egoId) + ".attack.affect-players", false);
    }

    /** 0.11.0: {@code ego.weapons.<id>.<path>} 실수 설정 (감전·방어무시·휩쓸기 등). */
    public double egoWeaponDouble(String egoId, String path, double def) {
        return getDouble(egoWeaponBase(egoId) + "." + path, def);
    }

    /** 0.11.0: {@code ego.weapons.<id>.<path>} 정수 설정. */
    public int egoWeaponInt(String egoId, String path, int def) {
        return getInt(egoWeaponBase(egoId) + "." + path, def);
    }

    /** 0.11.0: {@code ego.weapons.<id>.<path>} 불리언 설정. */
    public boolean egoWeaponBoolean(String egoId, String path, boolean def) {
        return getBoolean(egoWeaponBase(egoId) + "." + path, def);
    }

    private String egoSkillBase(String egoId, String skillKey) {
        String raw = skillKey == null ? "" : skillKey.trim().toLowerCase(java.util.Locale.ROOT);
        String key = EGO_SKILL_CONFIG_KEYS.getOrDefault(raw, raw.replace('_', '-'));
        return egoWeaponBase(egoId) + ".skills." + key;
    }

    /** 쿨타임 기본값(초) — 스킬별 0.12.0 기본 표 (config의 cooldown-seconds가 있으면 그 값 우선). */
    public double egoSkillCooldownSeconds(String egoId, String skillKey) {
        double def = switch (skillKey == null ? "" : skillKey) {
            case EGO_SKILL_FLAME_WHIRLWIND -> 15.0;
            case EGO_SKILL_CHAIN_LIGHTNING -> 10.0;
            case EGO_SKILL_THUNDER_STRIKE -> 15.0;
            case EGO_SKILL_FROST_BURST -> 8.0;
            case EGO_SKILL_FROST_FIELD -> 15.0;
            case EGO_SKILL_SHOCKWAVE -> 10.0;
            case EGO_SKILL_CHEONBUNG -> 18.0;
            case EGO_SKILL_CORROSIVE_SLASH -> 6.0;
            case EGO_SKILL_DEVOUR -> 8.0;
            default -> 10.0;
        };
        return Math.max(0.0, getDouble(egoSkillBase(egoId, skillKey) + ".cooldown-seconds", def));
    }

    public double egoSkillDouble(String egoId, String skillKey, String key, double def) {
        return getDouble(egoSkillBase(egoId, skillKey) + "." + key, def);
    }

    public int egoSkillInt(String egoId, String skillKey, String key, int def) {
        return getInt(egoSkillBase(egoId, skillKey) + "." + key, def);
    }

    public boolean egoSkillBoolean(String egoId, String skillKey, String key, boolean def) {
        return getBoolean(egoSkillBase(egoId, skillKey) + "." + key, def);
    }

    public int egoMaxLevel(String egoId) {
        return Math.max(0, Math.min(20, getInt(egoWeaponBase(egoId) + ".enhance.max-level", 5)));
    }

    /** 현재 단계에서 다음 단계로 갈 성공 확률 (0.0~1.0). */
    public double egoEnhanceChance(String egoId, int level) {
        double fallback = level >= 0 && level < EGO_DEFAULT_CHANCE.length ? EGO_DEFAULT_CHANCE[level] : 0.0;
        double value = getDouble(egoWeaponBase(egoId) + ".enhance.table." + level + ".chance", fallback);
        return Math.max(0.0, Math.min(1.0, value));
    }

    /** 현재 단계(level)에서 성공 시 오르는 공격력 보너스 (그 단계의 증가분). */
    public int egoEnhanceStepBonus(String egoId, int level) {
        int[] def = egoDefaultAttackBonus(egoId);
        int fallback = level >= 0 && level < def.length ? def[level] : 0;
        return Math.max(0, getInt(egoWeaponBase(egoId) + ".enhance.table." + level + ".attack-bonus", fallback));
    }

    /** 0.12.2: 무기별 전용 강화 증가분 기본값 — 진천 {2,3,5,7,9} · 천뢰부 {1,2,4,5,8} · 나머지 {1,2,3,4,6}. */
    private int[] egoDefaultAttackBonus(String egoId) {
        com.roy.royrpg.ego.EgoWeapon def = egoDef(egoId);
        if (def == null) {
            return EGO_DEFAULT_ATTACK_BONUS;
        }
        return switch (def) {
            case JINCHEON -> EGO_JINCHEON_ATTACK_BONUS;
            case THUNDER_AXE -> EGO_THUNDER_AXE_ATTACK_BONUS;
            default -> EGO_DEFAULT_ATTACK_BONUS;
        };
    }

    /** 0~level 강화의 누적 공격력 보너스 (기본 0강 0 · 1강 +1 · 2강 +3 · 3강 +6 · 4강 +10 · 5강 +16 / 0.12.2: 진천 +26 · 천뢰부 +20). */
    public int egoAttackBonusAt(String egoId, int level) {
        int total = 0;
        int max = egoMaxLevel(egoId);
        for (int i = 0; i < Math.min(level, max); i++) {
            total += egoEnhanceStepBonus(egoId, i);
        }
        return total;
    }

    public double egoCooldownReductionPerLevel(String egoId) {
        return Math.max(0.0, Math.min(0.5, getDouble(egoWeaponBase(egoId) + ".enhance.cooldown-reduction-per-level", 0.05)));
    }

    /** 강화 단계별 쿨타임 배율 (5강 = 1 - 5×0.05 = 0.75 → -25%). */
    public double egoCooldownMultiplier(String egoId, int level) {
        double raw = 1.0 - Math.max(0, level) * egoCooldownReductionPerLevel(egoId);
        return Math.max(0.25, Math.min(1.0, raw));
    }

    public int egoEnhanceStoneCost(String egoId) {
        return Math.max(1, getInt(egoWeaponBase(egoId) + ".enhance.stone-cost", 1));
    }

    /**
     * 0.14.1: 강화 재료 역할 분리 모드 — {@code ego.enhance.material-mode}.
     * <ul>
     *   <li>{@code tier-split} (기본) — 1~3강(0→1·1→2·2→3)은 각성석 전용,
     *       4~5강(3→4·4→5)은 해당 무기의 보스 전용 재료 전용(RoyMob 설치 + boss-material-id 존재 시 · 그 외 각성석 폴백).</li>
     *   <li>{@code legacy} — 0.14.0 이전 방식(모든 단계 각성석 · RoyMob replace-awakening-stone=true 면 전용 재료 허용).</li>
     * </ul>
     */
    public String egoEnhanceMaterialMode() {
        String raw = getString("ego.enhance.material-mode", "tier-split");
        String v = raw == null ? "" : raw.trim().toLowerCase(java.util.Locale.ROOT);
        if (v.equals("legacy") || v.equals("old") || v.equals("0.14.0")) {
            return "legacy";
        }
        return "tier-split";
    }

    /**
     * 0.14.1: 해당 무기의 4~5강 전용 보스 재료 ID ({@code ego.weapons.<id>.boss-material-id} · RoyMob materials ID).
     * 키가 없으면 무기 기본값(적염도 ember_core · 천뢰부 storm_essence · 빙월궁 frost_crystal · 진천 colossus_heart · 갓이터 "").
     * 빈 문자열이면 그 무기는 4~5강도 각성석으로 안전 폴백합니다.
     */
    public String egoBossMaterialId(String egoId) {
        com.roy.royrpg.ego.EgoWeapon def = egoDefOrFlame(egoId);
        String raw = getString(egoWeaponBase(egoId) + ".boss-material-id", def.defaultBossMaterialId());
        return raw == null ? "" : raw.trim().toLowerCase(java.util.Locale.ROOT);
    }

    // --- 에고 아이템 (ego.items.<material|fragment|stone|select_ticket>) ---
    public Material egoItemMaterial(String itemType) {
        String fallback = switch (itemType) {
            case "fragment" -> "AMETHYST_SHARD";
            case "stone" -> "NETHER_STAR";
            case "select_ticket" -> "PAPER";
            default -> "BLAZE_ROD";
        };
        String raw = getString("ego.items." + itemType + ".material", fallback);
        Material material = raw == null ? null : Material.matchMaterial(raw.trim());
        if (material == null) {
            material = Material.matchMaterial(fallback);
        }
        return material == null ? Material.BLAZE_ROD : material;
    }

    public String egoItemName(String itemType) {
        String fallback = switch (itemType) {
            case "fragment" -> "<light_purple><bold>✦ 각성석 파편</bold></light_purple>";
            case "stone" -> "<gradient:#f59e0b:#fde68a><bold>✦ 각성석</bold></gradient>";
            case "select_ticket" -> "<gradient:#a78bfa:#f472b6><bold>🎟 에고 무기 선택 교환권</bold></gradient>";
            default -> "<gold><bold>🔥 에고 무기 재료</bold></gold>";
        };
        return getString("ego.items." + itemType + ".name", fallback);
    }

    public String egoItemModel(String itemType) {
        String fallback = switch (itemType) {
            case "fragment" -> "roymc:ego_fragment_01";
            case "stone" -> "roymc:ego_awakening_stone_01";
            case "select_ticket" -> "";
            default -> "roymc:ego_material_01";
        };
        return getString("ego.items." + itemType + ".model", fallback);
    }

    public int egoSwordMaterialCost() {
        return Math.max(1, getInt("ego.craft.sword-material-cost", 5));
    }

    public int egoStoneFragmentCost() {
        return Math.max(1, getInt("ego.craft.stone-fragment-cost", 5));
    }

    public boolean egoNpcEnabled() {
        return egoEnabled() && getBoolean("ego.npc.enabled", true);
    }

    public String egoNpcType() {
        return getString("ego.npc.type", "VILLAGER");
    }

    public String egoNpcName() {
        return getString("ego.npc.name", "<gold><bold>⚒ 대장장이</bold></gold>");
    }

    public boolean egoAnvilEnabled() {
        return egoEnabled() && getBoolean("ego.anvil.enabled", true);
    }

    // ------------------------------------------------------------------
    // 0.15.0 전설 방어구 4세트 (armor.*)
    // ------------------------------------------------------------------

    /** 전설 방어구 시스템 ON/OFF (armor.enabled, 기본 true). */
    public boolean armorEnabled() {
        return getBoolean("armor.enabled", true);
    }

    /** 세트 효과 주기 검사 간격(틱) — armor.set-check.interval-ticks (기본 10틱 = 0.5초 · 1~200). */
    public int armorSetCheckIntervalTicks() {
        return Math.max(1, Math.min(200, getInt("armor.set-check.interval-ticks", 10)));
    }

    /** 4세트 풀셋 전용 오라 파티클 ON/OFF (armor.aura.enabled, 기본 true). */
    public boolean armorAuraEnabled() {
        return getBoolean("armor.aura.enabled", true);
    }

    /** 4세트 풀셋 오라 파티클 주기(틱) — armor.aura.interval-ticks (기본 12틱 = 0.6초 · 1~200). */
    public int armorAuraIntervalTicks() {
        return Math.max(1, Math.min(200, getInt("armor.aura.interval-ticks", 12)));
    }

    /** 전설 방어구 제작에 필요한 에고 파편 수 — armor.craft.fragment-cost (기본 4 · 0~64). */
    public int armorCraftFragmentCost() {
        return Math.max(0, Math.min(64, getInt("armor.craft.fragment-cost", 4)));
    }

    /** 전설 방어구 제작에 필요한 해당 보스 전용 재료 수 — armor.craft.material-cost (기본 1 · 0~64). */
    public int armorCraftMaterialCost() {
        return Math.max(0, Math.min(64, getInt("armor.craft.material-cost", 1)));
    }

    // ------------------------------------------------------------------
    // 0.15.2 비전투 모닥불 휴식 회복 (campfire-rest.*)
    // ------------------------------------------------------------------

    /** 모닥불 휴식 회복 시스템 ON/OFF (campfire-rest.enabled, 기본 true). */
    public boolean campfireRestEnabled() {
        return getBoolean("campfire-rest.enabled", true);
    }

    /** 회복 판정 주기(틱) — campfire-rest.heal-interval-ticks (0.15.3 기본 80틱 = 4초 · 1~1200 · 0.15.2의 40틱에서 절반 속도). */
    public int campfireRestHealIntervalTicks() {
        return Math.max(1, Math.min(1200, getInt("campfire-rest.heal-interval-ticks", 80)));
    }

    /** 공격·피격 후 회복 재개까지의 쿨다운(밀리초) — campfire-rest.combat-cooldown-seconds (기본 10초 · 0~600). */
    public long campfireRestCombatCooldownMillis() {
        double seconds = Math.max(0.0, Math.min(600.0, getDouble("campfire-rest.combat-cooldown-seconds", 10.0)));
        return Math.round(seconds * 1000.0);
    }

    /** 모닥불 인식 반경(수평 블록 · 수직은 ±2 고정) — campfire-rest.radius (기본 5 · 1~32). */
    public double campfireRestRadius() {
        return Math.max(1.0, Math.min(32.0, getDouble("campfire-rest.radius", 5.0)));
    }

    /** 1회 회복량(HP) — campfire-rest.heal-amount (기본 1.0 HP = 반 하트 · 0~100). */
    public double campfireRestHealAmount() {
        return Math.max(0.0, Math.min(100.0, getDouble("campfire-rest.heal-amount", 1.0)));
    }

    /** 영혼 모닥불 회복 배율 — campfire-rest.soul-campfire-multiplier (기본 1.0 · 0~100). */
    public double campfireRestSoulMultiplier() {
        return Math.max(0.0, Math.min(100.0, getDouble("campfire-rest.soul-campfire-multiplier", 1.0)));
    }

    // ------------------------------------------------------------------
    // 0.15.3 Frontier 유랑 상인 (frontier-trader.*)
    // ------------------------------------------------------------------

    /** 유랑 상인 판매 품목 1종의 config 설정. */
    public record TraderItemSetting(String id, boolean enabled, long price, int limit, int amount, double weight) {
    }

    private static final List<TraderItemSetting> DEFAULT_TRADER_ITEMS = List.of(
            new TraderItemSetting("scroll", true, 6L, 2, 1, 1.0),
            new TraderItemSetting("golden_apple", true, 15L, 2, 5, 1.0),
            new TraderItemSetting("tower_ticket", true, 20L, 1, 1, 1.0),
            new TraderItemSetting("tower_revive_ticket", true, 14L, 1, 1, 1.0),
            new TraderItemSetting("wave_horn", true, 35L, 1, 1, 1.0),
            new TraderItemSetting("exp_bottle", true, 25L, 2, 16, 1.0),
            new TraderItemSetting("phantom_membrane", true, 30L, 2, 4, 1.0),
            new TraderItemSetting("ancient_debris", true, 80L, 1, 1, 1.0),
            new TraderItemSetting("ego_fragment", true, 50L, 2, 1, 1.0),
            new TraderItemSetting("ego_awakening_stone", true, 130L, 1, 1, 0.3));

    private static final List<String> DEFAULT_TRADER_RARE_BOSSES = List.of("ignis", "gigantos", "ragnar", "nivea");

    /** 유랑 상인 마스터 스위치 — frontier-trader.enabled (기본 true). */
    public boolean frontierTraderEnabled() {
        return getBoolean("frontier-trader.enabled", true);
    }

    /** 자동 출현 체크 주기(틱) — frontier-trader.check-interval-ticks (기본 20틱 = 1초 · 1~1200). */
    public int frontierTraderCheckIntervalTicks() {
        return Math.max(1, Math.min(1200, getInt("frontier-trader.check-interval-ticks", 20)));
    }

    /** 자동 출현 간격 최소(분) — frontier-trader.spawn-interval-min-minutes (기본 120분 · 0.01~10080 · 소수 허용). */
    public double frontierTraderSpawnIntervalMinMinutes() {
        return Math.max(0.01, Math.min(10080.0, getDouble("frontier-trader.spawn-interval-min-minutes", 120.0)));
    }

    /** 자동 출현 간격 최대(분) — frontier-trader.spawn-interval-max-minutes (기본 180분 · 최소값 이상으로 보정). */
    public double frontierTraderSpawnIntervalMaxMinutes() {
        double min = frontierTraderSpawnIntervalMinMinutes();
        double max = Math.max(0.01, Math.min(10080.0, getDouble("frontier-trader.spawn-interval-max-minutes", 180.0)));
        return Math.max(min, max);
    }

    /** 체류 시간(초) — frontier-trader.stay-seconds (기본 900초 = 15분 · 1~86400). */
    public int frontierTraderStaySeconds() {
        return Math.max(1, Math.min(86400, getInt("frontier-trader.stay-seconds", 900)));
    }

    /** 스폰 거리 최소(블록) — frontier-trader.spawn-radius-min (기본 24 · 1~128). */
    public double frontierTraderSpawnRadiusMin() {
        return Math.max(1.0, Math.min(128.0, getDouble("frontier-trader.spawn-radius-min", 24.0)));
    }

    /** 스폰 거리 최대(블록) — frontier-trader.spawn-radius-max (기본 48 · 최소값 이상으로 보정). */
    public double frontierTraderSpawnRadiusMax() {
        double min = frontierTraderSpawnRadiusMin();
        double max = Math.max(1.0, Math.min(128.0, getDouble("frontier-trader.spawn-radius-max", 48.0)));
        return Math.max(min, max);
    }

    /** 기본 랜덤 판매 슬롯 수 — frontier-trader.slots (기본 5 · 1~6). */
    public int frontierTraderSlots() {
        return Math.max(1, Math.min(6, getInt("frontier-trader.slots", 5)));
    }

    /** 퇴장 방송 ON/OFF — frontier-trader.exit-broadcast (기본 true). */
    public boolean frontierTraderExitBroadcast() {
        return getBoolean("frontier-trader.exit-broadcast", true);
    }

    /** 퇴장 연기 파티클 ON/OFF — frontier-trader.exit-particles (기본 true). */
    public boolean frontierTraderExitParticles() {
        return getBoolean("frontier-trader.exit-particles", true);
    }

    /** 오라 파티클 ON/OFF — frontier-trader.aura.enabled (기본 true). */
    public boolean frontierTraderAuraEnabled() {
        return getBoolean("frontier-trader.aura.enabled", true);
    }

    /** 오라 파티클 주기(틱) — frontier-trader.aura.interval-ticks (기본 10틱 · 1~200). */
    public int frontierTraderAuraIntervalTicks() {
        return Math.max(1, Math.min(200, getInt("frontier-trader.aura.interval-ticks", 10)));
    }

    /** 오라 파티클 이름 — frontier-trader.aura.particle (기본 END_ROD · 잘못된 이름이면 END_ROD 폴백). */
    public String frontierTraderAuraParticle() {
        return getString("frontier-trader.aura.particle", "END_ROD");
    }

    /** 희귀 보너스 슬롯 ON/OFF — frontier-trader.rare-slot.enabled (기본 true). */
    public boolean frontierTraderRareSlotEnabled() {
        return getBoolean("frontier-trader.rare-slot.enabled", true);
    }

    /** 희귀 보너스 슬롯 등장 확률 — frontier-trader.rare-slot.chance (기본 0.08 = 8% · 0~1). */
    public double frontierTraderRareSlotChance() {
        return Math.max(0.0, Math.min(1.0, getDouble("frontier-trader.rare-slot.chance", 0.08)));
    }

    /** 희귀 보너스 슬롯 가격(코인) — frontier-trader.rare-slot.price (기본 500). */
    public long frontierTraderRarePrice() {
        return Math.max(0L, getLong("frontier-trader.rare-slot.price", 500L));
    }

    /** 희귀 보너스 슬롯 1인당 한도 — frontier-trader.rare-slot.limit (기본 1 · 1~64). */
    public int frontierTraderRareLimit() {
        return Math.max(1, Math.min(64, getInt("frontier-trader.rare-slot.limit", 1)));
    }

    /** 희귀 보너스 슬롯 수량 — frontier-trader.rare-slot.amount (기본 1 · 1~64). */
    public int frontierTraderRareAmount() {
        return Math.max(1, Math.min(64, getInt("frontier-trader.rare-slot.amount", 1)));
    }

    /** 희귀 보너스 슬롯 보스 ID 목록 — frontier-trader.rare-slot.bosses (기본 ignis·gigantos·ragnar·nivea). */
    public List<String> frontierTraderRareBosses() {
        List<String> raw = getStringList("frontier-trader.rare-slot.bosses");
        if (raw == null || raw.isEmpty()) {
            return DEFAULT_TRADER_RARE_BOSSES;
        }
        return List.copyOf(raw);
    }

    /**
     * 기본 판매 품목 10종 설정 — frontier-trader.items.<id>.{enabled,price,limit,amount,weight}.
     * 섹션이 없으면 0.15.3 기본값 목록을 돌려줍니다(구버전 config 안전 폴백).
     */
    public List<TraderItemSetting> frontierTraderItemSettings() {
        ConfigurationSection section = cfg().getConfigurationSection("frontier-trader.items");
        if (section == null) {
            return DEFAULT_TRADER_ITEMS;
        }
        List<TraderItemSetting> result = new ArrayList<>();
        for (String id : section.getKeys(false)) {
            ConfigurationSection item = section.getConfigurationSection(id);
            if (item == null) {
                continue;
            }
            TraderItemSetting fallback = defaultTraderItem(id);
            boolean enabled = item.getBoolean("enabled", true);
            long price = Math.max(0L, item.getLong("price", fallback == null ? 1L : fallback.price()));
            int limit = Math.max(1, Math.min(64, item.getInt("limit", fallback == null ? 1 : fallback.limit())));
            int amount = Math.max(1, Math.min(64, item.getInt("amount", fallback == null ? 1 : fallback.amount())));
            double weight = Math.max(0.0, item.getDouble("weight", fallback == null ? 1.0 : fallback.weight()));
            result.add(new TraderItemSetting(id, enabled, price, limit, amount, weight));
        }
        if (result.isEmpty()) {
            return DEFAULT_TRADER_ITEMS;
        }
        return List.copyOf(result);
    }

    private static TraderItemSetting defaultTraderItem(String id) {
        if (id == null) {
            return null;
        }
        for (TraderItemSetting setting : DEFAULT_TRADER_ITEMS) {
            if (setting.id().equalsIgnoreCase(id)) {
                return setting;
            }
        }
        return null;
    }
}
