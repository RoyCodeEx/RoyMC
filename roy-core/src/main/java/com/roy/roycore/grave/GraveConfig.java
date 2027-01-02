package com.roy.roycore.grave;

import com.roy.roycore.RoyCorePlugin;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.configuration.file.FileConfiguration;

/**
 * 1.8.2 {@code graves:} 설정 로더. 모든 값은 코드 기본값을 가지고 있어
 * 구버전 config(키 없음)에서도 기본값으로 동작합니다. {@code /roycore reload} 시 {@link #reload()}를 호출합니다.
 */
public final class GraveConfig {
    public static final List<String> DEFAULT_TEXT = List.of(
            "<red><bold>✝ 묘비</bold></red> <white>{owner}</white> <dark_gray>·</dark_gray> <aqua>{remaining}</aqua>",
            "<gray>{world} <white>{x}, {y}, {z}</white></gray>",
            "<yellow>{stacks}스택 · 경험치 {xp}</yellow> <dark_gray>· 우클릭 회수(Shift 미리보기)</dark_gray>");
    public static final String DEFAULT_XP_ONLY_THIRD = "<gold>경험치 {xp}만 보관</gold> <dark_gray>· 우클릭 회수</dark_gray>";
    public static final String DEFAULT_PROTECTED_SUFFIX = " <light_purple>· 소유자 전용</light_purple>";

    private static final Set<String> DEFAULT_HAZARDS = Set.of(
            "LAVA", "MAGMA_BLOCK", "FIRE", "SOUL_FIRE", "CAMPFIRE", "SOUL_CAMPFIRE", "CACTUS",
            "SWEET_BERRY_BUSH", "POWDER_SNOW", "WITHER_ROSE", "COBWEB", "POINTED_DRIPSTONE",
            "LAVA_CAULDRON", "SCULK_SENSOR", "SCULK_SHRIEKER", "DRIPSTONE_BLOCK");

    private final RoyCorePlugin plugin;

    private boolean enabled = true;
    private Set<String> worlds = new LinkedHashSet<>(List.of("Haven", "Homestead", "Frontier"));
    private Set<String> excludedWorlds = new LinkedHashSet<>(List.of("Arcade", "Atelier"));
    private int maxPerPlayer = 5;
    private double expireHours = 72.0;
    private String expireAction = "PENDING_VAULT";
    private int expiryDeferMinutes = 60;
    private String overflowPolicy = "MOVE_OLDEST_TO_PENDING";
    private boolean xpOnlyGrave = true;
    private boolean overrideKeepInventory = false;
    private Set<String> overrideWorlds = new LinkedHashSet<>();
    private boolean denyCreative = true;
    private boolean denySpectator = true;
    private String exemptPermission = "roycore.grave.bypass";
    private int claimRadius = 3;
    private long claimCooldownMs = 500L;
    private long maxBlobBytes = 4_194_304L;
    private boolean autoEquipArmor = true;
    private int claimGraceSeconds = 3;
    private boolean claimEffectEnabled = true;
    private String claimEffectSound = "BLOCK_BELL_USE";
    private String claimEffectParticle = "HAPPY_VILLAGER";
    private Set<UUID> familyUuids = new LinkedHashSet<>();
    private String familyPermission = "roycore.grave.family";
    private boolean moveOutOfZone = true;
    private int zoneMargin = 2;
    private int safeRadius = 8;
    private int safeMaxRadius = 16;
    private int maxCandidates = 2000;
    private boolean allowWater = true;
    private int netherRoofY = 127;
    private String fallbackMode = "CHECKPOINT";
    private Map<String, int[]> fixedFallback = new LinkedHashMap<>();
    private int checkpointTicks = 20;
    private int checkpointHistory = 60;
    private Set<Material> hazardBlocks = EnumSet.noneOf(Material.class);
    private int ownerOnlyHours = 12;
    private String afterHours = "ALL";
    private String otherPerm = "roycore.grave.claim.other";
    private String otherClaim = "PENDING_OWNER";
    private boolean hologramEnabled = true;
    private Material headstoneMaterial = Material.COBBLESTONE_WALL;
    private Material xpOnlyItem = Material.EXPERIENCE_BOTTLE;
    private float viewRange = 0.5F;
    private int refreshSeconds = 60;
    private List<String> textLines = new ArrayList<>(DEFAULT_TEXT);
    private String xpOnlyThirdLine = DEFAULT_XP_ONLY_THIRD;
    private String protectedSuffix = DEFAULT_PROTECTED_SUFFIX;
    private boolean compassOnRespawn = false;
    private boolean compassActionbarOtherWorld = true;
    private boolean compassGiveIfInventoryFull = false;
    private boolean trackerActionbar = true;
    private boolean trackerAutoTrackOnRespawn = true;
    private boolean trackerParticle = false;
    private boolean trackerVisualHologram = true;
    private boolean returnScrollEnabled = true;
    private long returnScrollCooldownMs = 1000L;
    private boolean returnScrollCombatBlock = true;
    private int fallbackLandingRadius = 3;
    private int maxLandingRadius = 8;
    private int pendingMaxRows = 128;
    private int claimLockTimeoutSeconds = 60;
    private int purgeClaimedDays = 30;
    private boolean auditEnabled = true;
    private boolean detectGravesX = true;

    public GraveConfig(RoyCorePlugin plugin) {
        this.plugin = plugin;
        reload();
    }

    public void reload() {
        FileConfiguration raw = plugin.configManager().raw();
        enabled = raw.getBoolean("graves.enabled", true);
        worlds = names(raw.getStringList("graves.worlds"), List.of("Haven", "Homestead", "Frontier"));
        excludedWorlds = names(raw.getStringList("graves.excluded-worlds"), List.of("Arcade", "Atelier"));
        // 구버전 config에 graves.worlds/excluded-worlds 키가 통째로 없으면 기본 월드 구성을 씁니다.
        if (!raw.contains("graves.worlds")) {
            worlds = new LinkedHashSet<>(List.of("Haven", "Homestead", "Frontier"));
        }
        if (!raw.contains("graves.excluded-worlds")) {
            excludedWorlds = new LinkedHashSet<>(List.of("Arcade", "Atelier"));
        }
        maxPerPlayer = clamp(raw.getInt("graves.max-per-player", 5), 1, 50);
        expireHours = Math.max(0.01, raw.getDouble("graves.expire-hours", 72.0));
        expireAction = raw.getString("graves.expire-action", "PENDING_VAULT").trim().toUpperCase(Locale.ROOT);
        if (!expireAction.equals("DELETE")) {
            expireAction = "PENDING_VAULT";
        }
        expiryDeferMinutes = clamp(raw.getInt("graves.expiry-defer-minutes", 60), 1, 1440);
        overflowPolicy = raw.getString("graves.overflow-policy", "MOVE_OLDEST_TO_PENDING").trim().toUpperCase(Locale.ROOT);
        if (!overflowPolicy.equals("VANILLA_DROP") && !overflowPolicy.equals("EXPIRE_OLDEST")) {
            overflowPolicy = "MOVE_OLDEST_TO_PENDING";
        }
        xpOnlyGrave = raw.getBoolean("graves.xp-only-grave", true);
        overrideKeepInventory = raw.getBoolean("graves.override-keep-inventory", false);
        overrideWorlds = names(raw.getStringList("graves.override-worlds"), List.of());
        denyCreative = raw.getBoolean("graves.deny-creative", true);
        denySpectator = raw.getBoolean("graves.deny-spectator", true);
        exemptPermission = raw.getString("graves.exempt-permission", "roycore.grave.bypass").trim();
        claimRadius = clamp(raw.getInt("graves.claim-radius", 3), 1, 8);
        claimCooldownMs = Math.max(0L, raw.getLong("graves.claim-cooldown-ms", 500L));
        maxBlobBytes = Math.max(1L, raw.getLong("graves.max-blob-bytes", 4_194_304L));
        autoEquipArmor = raw.getBoolean("graves.auto-equip-armor", true);
        claimGraceSeconds = clamp(raw.getInt("graves.claim-grace-seconds", 3), 0, 60);
        claimEffectEnabled = raw.getBoolean("graves.claim-effect.enabled", true);
        claimEffectSound = raw.getString("graves.claim-effect.sound", "BLOCK_BELL_USE").trim();
        claimEffectParticle = raw.getString("graves.claim-effect.particle", "HAPPY_VILLAGER").trim();
        familyUuids = new LinkedHashSet<>();
        for (String s : raw.getStringList("graves.family.uuids")) {
            try {
                familyUuids.add(UUID.fromString(s.trim()));
            } catch (RuntimeException ignored) {
                // 잘못된 UUID는 무시
            }
        }
        familyPermission = raw.getString("graves.family.permission", "roycore.grave.family").trim();
        moveOutOfZone = raw.getBoolean("graves.other-guest.move-out-of-zone", true);
        zoneMargin = clamp(raw.getInt("graves.other-guest.margin", 2), 0, 16);
        safeRadius = clamp(raw.getInt("graves.safe-spot.radius", 8), 0, 16);
        safeMaxRadius = clamp(raw.getInt("graves.safe-spot.max-radius", 16), safeRadius, 32);
        maxCandidates = clamp(raw.getInt("graves.safe-spot.max-candidates", 2000), 100, 100_000);
        allowWater = raw.getBoolean("graves.safe-spot.allow-water", true);
        netherRoofY = raw.getInt("graves.safe-spot.nether-roof-y", 127);
        fallbackMode = raw.getString("graves.safe-spot.fallback", "CHECKPOINT").trim().toUpperCase(Locale.ROOT);
        if (!fallbackMode.equals("WORLD_SPAWN")) {
            fallbackMode = "CHECKPOINT";
        }
        fixedFallback = new LinkedHashMap<>();
        if (raw.isConfigurationSection("graves.safe-spot.fixed-fallback")) {
            for (String key : raw.getConfigurationSection("graves.safe-spot.fixed-fallback").getKeys(false)) {
                int[] xyz = parseXyz(raw.getString("graves.safe-spot.fixed-fallback." + key, ""));
                if (xyz != null) {
                    fixedFallback.put(key, xyz);
                }
            }
        }
        checkpointTicks = clamp(raw.getInt("graves.safe-spot.checkpoint-ticks", 20), 5, 200);
        checkpointHistory = clamp(raw.getInt("graves.safe-spot.checkpoint-history", 60), 1, 600);
        hazardBlocks = EnumSet.noneOf(Material.class);
        List<String> hazardNames = raw.getStringList("graves.safe-spot.hazard-blocks");
        if (hazardNames == null || hazardNames.isEmpty()) {
            hazardNames = new ArrayList<>(DEFAULT_HAZARDS);
        }
        for (String name : hazardNames) {
            Material m = name == null ? null : Material.matchMaterial(name.trim());
            if (m != null) {
                hazardBlocks.add(m);
            }
        }
        ownerOnlyHours = clamp(raw.getInt("graves.protection.owner-only-hours", 12), 0, 24 * 30);
        afterHours = raw.getString("graves.protection.after-hours", "ALL").trim().toUpperCase(Locale.ROOT);
        if (!afterHours.equals("OWNER")) {
            afterHours = "ALL";
        }
        otherPerm = raw.getString("graves.protection.allow-other-permission", "roycore.grave.claim.other").trim();
        otherClaim = raw.getString("graves.protection.other-claim", "PENDING_OWNER").trim().toUpperCase(Locale.ROOT);
        if (!otherClaim.equals("CLAIMER_INVENTORY")) {
            otherClaim = "PENDING_OWNER";
        }
        hologramEnabled = raw.getBoolean("graves.hologram.enabled", true);
        headstoneMaterial = material(raw.getString("graves.hologram.headstone-material", "COBBLESTONE_WALL"), Material.COBBLESTONE_WALL);
        xpOnlyItem = material(raw.getString("graves.hologram.xp-only-item", "EXPERIENCE_BOTTLE"), Material.EXPERIENCE_BOTTLE);
        viewRange = (float) Math.max(0.1, Math.min(4.0, raw.getDouble("graves.hologram.view-range", 0.5)));
        refreshSeconds = clamp(raw.getInt("graves.hologram.refresh-seconds", 60), 5, 3600);
        List<String> lines = raw.getStringList("graves.hologram.text");
        textLines = lines == null || lines.isEmpty() ? new ArrayList<>(DEFAULT_TEXT) : new ArrayList<>(lines);
        xpOnlyThirdLine = raw.getString("graves.hologram.xp-only-third-line", DEFAULT_XP_ONLY_THIRD);
        protectedSuffix = raw.getString("graves.hologram.protected-suffix", DEFAULT_PROTECTED_SUFFIX);
        compassOnRespawn = raw.getBoolean("graves.compass.on-respawn", false);
        compassActionbarOtherWorld = raw.getBoolean("graves.compass.actionbar-other-world", true);
        compassGiveIfInventoryFull = raw.getBoolean("graves.compass.give-if-inventory-full", false);
        trackerActionbar = raw.getBoolean("graves.tracker.actionbar", true);
        trackerAutoTrackOnRespawn = raw.getBoolean("graves.tracker.auto-track-on-respawn", true);
        trackerParticle = raw.getBoolean("graves.tracker.particle", false);
        trackerVisualHologram = raw.getBoolean("graves.tracker.visual-hologram", true);
        returnScrollEnabled = raw.getBoolean("graves.return-scroll.enabled", true);
        returnScrollCooldownMs = Math.max(0L, raw.getLong("graves.return-scroll.cooldown-ms", 1000L));
        returnScrollCombatBlock = raw.getBoolean("graves.return-scroll.combat-block", true);
        fallbackLandingRadius = clamp(raw.getInt("graves.return-scroll.fallback-landing-radius", 3), 0, 8);
        maxLandingRadius = clamp(raw.getInt("graves.return-scroll.max-landing-radius", 8), fallbackLandingRadius, 16);
        pendingMaxRows = clamp(raw.getInt("graves.pending.max-rows", 128), 1, 100_000);
        claimLockTimeoutSeconds = clamp(raw.getInt("graves.concurrency.claim-lock-timeout-seconds", 60), 5, 3600);
        purgeClaimedDays = clamp(raw.getInt("graves.storage.purge-claimed-days", 30), 1, 3650);
        auditEnabled = raw.getBoolean("graves.audit.enabled", true);
        detectGravesX = raw.getBoolean("graves.coexist.detect-gravesx", true);
        if (overrideKeepInventory) {
            plugin.getLogger().warning("[Grave] graves.override-keep-inventory=true — keepInventory 월드에서도 '실제로 드랍되는 것(getDrops·유효 XP)'만 묘비로 보관합니다. 플레이어 인벤토리는 읽지 않습니다.");
        }
    }

    private static Set<String> names(List<String> list, List<String> fallback) {
        Set<String> set = new LinkedHashSet<>();
        if (list != null) {
            for (String s : list) {
                if (s != null && !s.isBlank()) {
                    set.add(s.trim());
                }
            }
        }
        if (set.isEmpty() && fallback != null && !fallback.isEmpty()) {
            set.addAll(fallback);
        }
        return set;
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static Material material(String raw, Material fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        Material m = Material.matchMaterial(raw.trim());
        return m == null ? fallback : m;
    }

    static int[] parseXyz(String raw) {
        if (raw == null) {
            return null;
        }
        String[] parts = raw.trim().split(",");
        if (parts.length != 3) {
            return null;
        }
        try {
            return new int[]{Integer.parseInt(parts[0].trim()), Integer.parseInt(parts[1].trim()), Integer.parseInt(parts[2].trim())};
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static boolean nameIn(String worldName, Set<String> set) {
        if (worldName == null) {
            return false;
        }
        for (String s : set) {
            if (s.equalsIgnoreCase(worldName)) {
                return true;
            }
        }
        return false;
    }

    /** 월드 허용 여부 — worlds(빈 목록 = 전 월드)에 있고 excluded-worlds가 아님. */
    public boolean worldAllowed(World world) {
        return world != null && worldAllowed(world.getName());
    }

    public boolean worldAllowed(String worldName) {
        if (worldName == null) {
            return false;
        }
        if (!worlds.isEmpty() && !nameIn(worldName, worlds)) {
            return false;
        }
        return !nameIn(worldName, excludedWorlds);
    }

    public boolean overrideWorldAllowed(World world) {
        if (world == null || overrideWorlds.isEmpty()) {
            return true;
        }
        return nameIn(world.getName(), overrideWorlds);
    }

    public boolean isFamilyUuid(UUID uuid) {
        return uuid != null && familyUuids.contains(uuid);
    }

    public boolean isHazard(Material m) {
        return m != null && hazardBlocks.contains(m);
    }

    /** 남은 시간 표시: 3일 / 1일 3시간 / 30분 / 만료. */
    public static String formatRemaining(long millis) {
        if (millis <= 0) {
            return "만료";
        }
        long minutes = millis / 60_000L;
        long days = minutes / 1440L;
        long hours = (minutes % 1440L) / 60L;
        long mins = minutes % 60L;
        if (days > 0) {
            return hours > 0 ? days + "일 " + hours + "시간" : days + "일";
        }
        if (hours > 0) {
            return mins > 0 ? hours + "시간 " + mins + "분" : hours + "시간";
        }
        return Math.max(1, mins) + "분";
    }

    public boolean enabled() { return enabled; }
    public Set<String> worlds() { return worlds; }
    public Set<String> excludedWorlds() { return excludedWorlds; }
    public int maxPerPlayer() { return maxPerPlayer; }
    public double expireHours() { return expireHours; }
    public String expireAction() { return expireAction; }
    public int expiryDeferMinutes() { return expiryDeferMinutes; }
    public String overflowPolicy() { return overflowPolicy; }
    public boolean xpOnlyGrave() { return xpOnlyGrave; }
    public boolean overrideKeepInventory() { return overrideKeepInventory; }
    public boolean denyCreative() { return denyCreative; }
    public boolean denySpectator() { return denySpectator; }
    public String exemptPermission() { return exemptPermission; }
    public int claimRadius() { return claimRadius; }
    public long claimCooldownMs() { return claimCooldownMs; }
    public long maxBlobBytes() { return maxBlobBytes; }
    public boolean autoEquipArmor() { return autoEquipArmor; }
    public int claimGraceSeconds() { return claimGraceSeconds; }
    public boolean claimEffectEnabled() { return claimEffectEnabled; }
    public String claimEffectSound() { return claimEffectSound; }
    public String claimEffectParticle() { return claimEffectParticle; }
    public Set<UUID> familyUuids() { return familyUuids; }
    public String familyPermission() { return familyPermission; }
    public boolean moveOutOfZone() { return moveOutOfZone; }
    public int zoneMargin() { return zoneMargin; }
    public int safeRadius() { return safeRadius; }
    public int safeMaxRadius() { return safeMaxRadius; }
    public int maxCandidates() { return maxCandidates; }
    public boolean allowWater() { return allowWater; }
    public int netherRoofY() { return netherRoofY; }
    public String fallbackMode() { return fallbackMode; }
    public Map<String, int[]> fixedFallback() { return fixedFallback; }
    public int checkpointTicks() { return checkpointTicks; }
    public int checkpointHistory() { return checkpointHistory; }
    public Set<Material> hazardBlocks() { return hazardBlocks; }
    public int ownerOnlyHours() { return ownerOnlyHours; }
    public String afterHours() { return afterHours; }
    public String otherPerm() { return otherPerm; }
    public String otherClaim() { return otherClaim; }
    public boolean hologramEnabled() { return hologramEnabled; }
    public Material headstoneMaterial() { return headstoneMaterial; }
    public Material xpOnlyItem() { return xpOnlyItem; }
    public float viewRange() { return viewRange; }
    public int refreshSeconds() { return refreshSeconds; }
    public List<String> textLines() { return textLines; }
    public String xpOnlyThirdLine() { return xpOnlyThirdLine; }
    public String protectedSuffix() { return protectedSuffix; }
    public boolean compassOnRespawn() { return compassOnRespawn; }
    public boolean compassActionbarOtherWorld() { return compassActionbarOtherWorld; }
    public boolean compassGiveIfInventoryFull() { return compassGiveIfInventoryFull; }
    public boolean trackerActionbar() { return trackerActionbar; }
    public boolean trackerAutoTrackOnRespawn() { return trackerAutoTrackOnRespawn; }
    public boolean trackerParticle() { return trackerParticle; }
    public boolean trackerVisualHologram() { return trackerVisualHologram; }
    public boolean returnScrollEnabled() { return returnScrollEnabled; }
    public long returnScrollCooldownMs() { return returnScrollCooldownMs; }
    public boolean returnScrollCombatBlock() { return returnScrollCombatBlock; }
    public int fallbackLandingRadius() { return fallbackLandingRadius; }
    public int maxLandingRadius() { return maxLandingRadius; }
    public int pendingMaxRows() { return pendingMaxRows; }
    public int claimLockTimeoutSeconds() { return claimLockTimeoutSeconds; }
    public int purgeClaimedDays() { return purgeClaimedDays; }
    public boolean auditEnabled() { return auditEnabled; }
    public boolean detectGravesX() { return detectGravesX; }
}
