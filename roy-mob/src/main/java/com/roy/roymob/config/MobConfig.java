package com.roy.roymob.config;

import com.roy.roymob.RoyMobPlugin;
import com.roy.roymob.boss.BossType;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.entity.EntityType;

/**
 * RoyMob config.yml 접근자 — 키가 없어도 코드 기본값으로 안전하게 동작합니다.
 * 보스 4종은 동급 기본 스펙(공통 {@code boss.base.*})만 사용합니다.
 */
public final class MobConfig {
    private final RoyMobPlugin plugin;

    public MobConfig(RoyMobPlugin plugin) {
        this.plugin = plugin;
    }

    private double getDouble(String path, double def) {
        double v = plugin.getConfig().getDouble(path, def);
        return Double.isFinite(v) ? v : def;
    }

    private int getInt(String path, int def) {
        return plugin.getConfig().getInt(path, def);
    }

    private boolean getBoolean(String path, boolean def) {
        return plugin.getConfig().getBoolean(path, def);
    }

    private String getString(String path, String def) {
        String v = plugin.getConfig().getString(path, def);
        return v == null ? def : v;
    }

    // ---------------------------------------------------------------- boss base (공통)

    public double bossBaseMaxHealth() {
        return Math.max(1.0, getDouble("boss.base.max-health", 600.0));
    }

    public double bossBaseAttackDamage() {
        return Math.max(0.0, getDouble("boss.base.attack-damage", 14.0));
    }

    public double bossBaseArmor() {
        return Math.max(0.0, getDouble("boss.base.armor", 8.0));
    }

    public double bossBaseKnockbackResistance() {
        return Math.max(0.0, Math.min(1.0, getDouble("boss.base.knockback-resistance", 0.7)));
    }

    public double bossBaseMovementSpeed() {
        return Math.max(0.05, getDouble("boss.base.movement-speed", 0.28));
    }

    public double bossBaseScale() {
        return Math.max(0.5, Math.min(8.0, getDouble("boss.base.scale", 2.6)));
    }

    public double bossBaseFollowRange() {
        return Math.max(8.0, getDouble("boss.base.follow-range", 48.0));
    }

    public double multiplierAtkFactor() {
        return Math.max(0.0, Math.min(2.0, getDouble("boss.multiplier-atk-factor", 0.5)));
    }

    public double finalPhaseHpRatio() {
        return Math.max(0.01, Math.min(0.99, getDouble("boss.final-phase-hp-ratio", 0.30)));
    }

    public double finalPhaseIntervalFactor() {
        return Math.max(0.2, Math.min(1.5, getDouble("boss.final-phase-interval-factor", 0.7)));
    }

    public double finalRadiusFactor() {
        return Math.max(1.0, Math.min(3.0, getDouble("boss.final-radius-factor", 1.35)));
    }

    public boolean bossbarEnabled() {
        return getBoolean("boss.bossbar.enabled", true);
    }

    public double bossbarRange() {
        return Math.max(8.0, getDouble("boss.bossbar.range", 64.0));
    }

    public int dropMaterialAmount() {
        return Math.max(1, Math.min(64, getInt("boss.drop-material-amount", 1)));
    }

    // ---------------------------------------------------------------- boss.leash (0.2.2 보스 리쉬)

    /** 보스 리쉬(거리 이탈/비전투 시 서서히 체력 회복) 사용 여부. */
    public boolean bossLeashEnabled() {
        return getBoolean("boss.leash.enabled", true);
    }

    /** 보스 스폰 지점(origin)에서 이 거리(블록 · 3D)를 벗어나면 리쉬 발동. */
    public double bossLeashMaxDistance() {
        return Math.max(4.0, getDouble("boss.leash.max-distance", 48.0));
    }

    /** 마지막 피해/공격 이후 이 시간(초)이 지나면 비전투 리쉬 발동 (0 이면 비활성). */
    public double bossLeashOutOfCombatSeconds() {
        return Math.max(0.0, getDouble("boss.leash.out-of-combat-seconds", 15.0));
    }

    /** 리쉬 중 초당 최대 체력의 이 비율(%) 만큼 서서히 회복 (5.0 = 5%). */
    public double bossLeashHealPercentPerSecond() {
        return Math.max(0.0, Math.min(100.0, getDouble("boss.leash.heal-percent-per-second", 5.0)));
    }

    /** 리쉬 중 스폰 지점으로 안전하게 복귀시킬지 (기본 false — 회복만). */
    public boolean bossLeashReturnHome() {
        return getBoolean("boss.leash.return-home", false);
    }

    /** 회복 시작 시 근처 플레이어에게 1회 안내할지. */
    public boolean bossLeashAnnounce() {
        return getBoolean("boss.leash.announce-leash", true);
    }

    /** 리쉬를 적용하지 않는 소환 출처 목록 (기본 [tower] — 무한의 탑 보스는 리쉬 비활성). */
    public List<String> bossLeashExcludedSources() {
        List<String> list = new ArrayList<>();
        for (String raw : plugin.getConfig().getStringList("boss.leash.exclude-sources")) {
            if (raw != null && !raw.isBlank()) {
                list.add(raw.trim().toLowerCase(Locale.ROOT));
            }
        }
        if (list.isEmpty() && !plugin.getConfig().contains("boss.leash.exclude-sources")) {
            list.add("tower");
        }
        return list;
    }

    // ---------------------------------------------------------------- drop (0.2.2 처치 보상 지급 방식)

    /** 처치 보상 지급 방식 — "inventory"(기본 · 인벤토리/대기 보관함) 또는 "ground"(바닥 드롭). */
    public String dropMode() {
        String raw = getString("drop.mode", "inventory");
        String v = raw == null ? "inventory" : raw.trim().toLowerCase(Locale.ROOT);
        return "ground".equals(v) ? "ground" : "inventory";
    }

    public boolean dropModeGround() {
        return "ground".equals(dropMode());
    }

    // ---------------------------------------------------------------- patterns

    public long patternIntervalTicks() {
        return Math.max(20, Math.min(600, getInt("patterns.interval-ticks", 46)));
    }

    public long telegraphTicks() {
        return Math.max(5, Math.min(200, getInt("patterns.telegraph-ticks", 30)));
    }

    public double damageMultiplier() {
        return Math.max(0.0, getDouble("patterns.damage-multiplier", 1.0));
    }

    public double patternValue(String key, double def) {
        return Math.max(0.0, getDouble("patterns.values." + key, def));
    }

    public double patternRadius(String key, double def) {
        return Math.max(0.5, getDouble("patterns.radii." + key, def));
    }

    // ---------------------------------------------------------------- bosses.<id>

    public EntityType bossEntity(BossType type) {
        String raw = getString("bosses." + type.id() + ".entity", type.defaultEntity().name());
        try {
            EntityType parsed = EntityType.valueOf(raw == null ? type.defaultEntity().name()
                    : raw.trim().toUpperCase(Locale.ROOT));
            Class<? extends org.bukkit.entity.Entity> cls = parsed.getEntityClass();
            if (cls != null && org.bukkit.entity.LivingEntity.class.isAssignableFrom(cls)) {
                return parsed;
            }
        } catch (IllegalArgumentException ignored) {
            // 폴백
        }
        return type.defaultEntity();
    }

    public String bossName(BossType type) {
        return bossName(type, false);
    }

    /** 0.3.0: 등급별 보스 표시 이름 — 진(眞) 보스는 bosses.<id>.true-name (기본 {@code [진] <이름>}). */
    public String bossName(BossType type, boolean trueBoss) {
        if (trueBoss) {
            return getString("bosses." + type.id() + ".true-name",
                    "<bold>[진] " + type.defaultName() + "</bold>");
        }
        return getString("bosses." + type.id() + ".name",
                "<bold>" + type.defaultName() + "</bold>");
    }

    public String bossBarTitle(BossType type) {
        return bossBarTitle(type, false);
    }

    /** 0.3.0: 등급별 보스바 제목 — 진(眞) 보스는 bosses.<id>.true-bar-title (기본 보라색 💜 [진] …). */
    public String bossBarTitle(BossType type, boolean trueBoss) {
        if (trueBoss) {
            return getString("bosses." + type.id() + ".true-bar-title",
                    "<gradient:#c084fc:#7c3aed><bold>💜 [진] " + type.defaultName() + "</bold></gradient>");
        }
        return getString("bosses." + type.id() + ".bar-title", bossName(type, false));
    }

    public BossBar.Color bossBarColor(BossType type) {
        return bossBarColor(type, false);
    }

    /** 0.3.0: 등급별 보스바 색 — 진(眞) 보스 기본 PURPLE (bosses.<id>.true-bar-color). */
    public BossBar.Color bossBarColor(BossType type, boolean trueBoss) {
        if (trueBoss) {
            String rawTrue = getString("bosses." + type.id() + ".true-bar-color", "PURPLE");
            try {
                return BossBar.Color.valueOf(rawTrue.trim().toUpperCase(Locale.ROOT));
            } catch (RuntimeException ex) {
                return BossBar.Color.PURPLE;
            }
        }
        String raw = getString("bosses." + type.id() + ".bar-color", type.defaultBarColor().name());
        try {
            return BossBar.Color.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (RuntimeException ex) {
            return type.defaultBarColor();
        }
    }

    /** 보스 전용 재료 ID (materials.<id> 키). */
    public String bossMaterialId(BossType type) {
        return getString("bosses." + type.id() + ".material", type.defaultMaterialId())
                .trim().toLowerCase(Locale.ROOT);
    }

    public List<String> bossBiomes(BossType type) {
        List<String> list = new ArrayList<>();
        for (String raw : plugin.getConfig().getStringList("bosses." + type.id() + ".biomes")) {
            if (raw != null && !raw.isBlank()) {
                list.add(raw.trim().toLowerCase(Locale.ROOT));
            }
        }
        return list;
    }

    // ---------------------------------------------------------------- materials.<id>

    public Material materialMaterial(String materialId) {
        String raw = getString("materials." + materialId + ".material", "FIRE_CHARGE");
        Material parsed = Material.matchMaterial(raw == null ? "" : raw.trim());
        if (parsed == null || parsed.isAir()) {
            parsed = Material.FIRE_CHARGE;
        }
        return parsed;
    }

    public String materialName(String materialId) {
        return getString("materials." + materialId + ".name", "<bold>" + materialId + "</bold>");
    }

    public String materialModel(String materialId) {
        return getString("materials." + materialId + ".model", "");
    }

    /** 재료 ID → 보스 (config {@code materials.<id>.boss} 우선, 없으면 기본 매핑). */
    public BossType bossOfMaterialId(String materialId) {
        String raw = getString("materials." + materialId + ".boss", "");
        BossType byConfig = BossType.byIdOrNull(raw);
        if (byConfig != null) {
            return byConfig;
        }
        return BossType.byDefaultMaterialOrNull(materialId);
    }

    // ---------------------------------------------------------------- replace-awakening-stone

    public boolean replaceAwakeningStone() {
        return getBoolean("replace-awakening-stone", false);
    }

    // ---------------------------------------------------------------- field-boss

    public boolean fieldEnabled() {
        return getBoolean("field-boss.enabled", true);
    }

    public long fieldIntervalSeconds() {
        return Math.max(1, getLong("field-boss.interval-seconds", 3600));
    }

    private long getLong(String path, long def) {
        return plugin.getConfig().getLong(path, def);
    }

    public List<String> fieldAllowedWorlds() {
        List<String> list = plugin.getConfig().getStringList("field-boss.allowed-worlds");
        if (list == null || list.isEmpty()) {
            list = List.of("Frontier");
        }
        return list;
    }

    public List<String> fieldForbiddenWorlds() {
        List<String> list = plugin.getConfig().getStringList("field-boss.forbidden-worlds");
        if (list == null || list.isEmpty()) {
            list = List.of("Homestead");
        }
        return list;
    }

    public int fieldMaxActive() {
        return Math.max(1, Math.min(16, getInt("field-boss.max-active", 1)));
    }

    public double fieldNearbyRadius() {
        return Math.max(4.0, getDouble("field-boss.nearby-radius", 64.0));
    }

    public boolean fieldRequireNearbyPlayer() {
        return getBoolean("field-boss.require-nearby-player", true);
    }

    public double fieldMinDistance() {
        return Math.max(4.0, getDouble("field-boss.min-distance", 24.0));
    }

    public double fieldMaxDistance() {
        return Math.max(fieldMinDistance(), getDouble("field-boss.max-distance", 48.0));
    }

    public boolean fieldFallbackRandom() {
        return getBoolean("field-boss.fallback-random", true);
    }

    public double fieldStormWeightMultiplier() {
        return Math.max(1.0, getDouble("field-boss.storm-weight-multiplier", 2.0));
    }

    public double fieldThunderWeightMultiplier() {
        return Math.max(1.0, getDouble("field-boss.thunder-weight-multiplier", 3.0));
    }

    public double fieldMultiplier() {
        return Math.max(0.1, Math.min(50.0, getDouble("field-boss.multiplier", 1.0)));
    }

    public boolean fieldAnnounce() {
        return getBoolean("field-boss.announce", true);
    }

    public boolean fieldAnnounceCoordinates() {
        return getBoolean("field-boss.announce-coordinates", true);
    }

    // ---------------------------------------------------------------- visual (0.2.0 보스 외형·오라)

    /** 보스 스폰 시 전용 왕관/투구·갑옷·무기 자동 장착 + (기간토스) 투구 ItemDisplay. */
    public boolean visualEquipmentEnabled() {
        return getBoolean("visual.equipment.enabled", true);
    }

    /** 보스 상시 오라 파티클 ON/OFF. */
    public boolean visualAuraEnabled() {
        return getBoolean("visual.aura.enabled", true);
    }

    /** 오라 펄스 간격(틱 · 기본 10 = 0.5초 · 1~200). */
    public long visualAuraIntervalTicks() {
        return Math.max(1, Math.min(200, getInt("visual.aura.interval-ticks", 10)));
    }

    /** 기간토스 투구 ItemDisplay 표시 배율 (1블록 스프라이트 기준 · 0.2~4.0). */
    public double gigantosHelmDisplayScale() {
        return Math.max(0.2, Math.min(4.0, getDouble("visual.gigantos.helm-display.scale", 1.6)));
    }

    /** 기간토스 투구를 머리 꼭대기(바운딩박스 maxY)에서 아래로 내리는 양(블록 · 기본 0.25). */
    public double gigantosHelmVerticalOffset() {
        return getDouble("visual.gigantos.helm-display.vertical-offset", 0.25);
    }

    /** 기간토스 투구를 보스 정면으로 당기는 양(블록 · 기본 0.0). */
    public double gigantosHelmForwardOffset() {
        return getDouble("visual.gigantos.helm-display.forward-offset", 0.0);
    }

    // ---------------------------------------------------------------- visual.highlight (0.2.1 보스 위치 표시)

    /** 보스 전용 팀 색 발광 윤곽선 (visual.highlight.glowing, 기본 true). */
    public boolean visualHighlightGlowing() {
        return getBoolean("visual.highlight.glowing", true);
    }

    /** 발광 윤곽선 색 이름 (visual.highlight.color, 기본 RED · NamedTextColor 이름). */
    public String visualHighlightColorName() {
        String raw = getString("visual.highlight.color", "RED");
        return raw == null || raw.isBlank() ? "RED" : raw.trim().toUpperCase(Locale.ROOT);
    }

    /** 발광 윤곽선 색 — NamedTextColor 로 해석하며 알 수 없는 이름이면 RED. */
    public NamedTextColor visualHighlightColor() {
        NamedTextColor parsed = NamedTextColor.NAMES.value(visualHighlightColorName().toLowerCase(Locale.ROOT));
        return parsed == null ? NamedTextColor.RED : parsed;
    }

    /** 붉은 수직 빛기둥 파티클 (visual.highlight.pillar-enabled, 기본 true). */
    public boolean visualHighlightPillarEnabled() {
        return getBoolean("visual.highlight.pillar-enabled", true);
    }

    /** 빛기둥 파티클 주기(틱) (visual.highlight.interval-ticks, 기본 20 = 1초 · 1~200). */
    public long visualHighlightIntervalTicks() {
        return Math.max(1, Math.min(200, getInt("visual.highlight.interval-ticks", 20)));
    }

    /** 보스바 제목에 플레이어별 거리 표시 (visual.bossbar.show-distance, 기본 true). */
    public boolean bossbarShowDistance() {
        return getBoolean("visual.bossbar.show-distance", true);
    }

    /** 보스바 거리 접미사 형식 (visual.bossbar.distance-format · {distance} = 미터 정수). */
    public String bossbarDistanceFormat() {
        return getString("visual.bossbar.distance-format", " <white>[{distance}m]</white>");
    }

    // ---------------------------------------------------------------- 0.3.0 진(眞) 보스 (true-boss.*)

    /** 진(眞) 보스 최대 체력 (기본 1024 = 바닐라 MAX_HEALTH 상한). */
    public double trueBossMaxHealth() {
        return Math.max(1.0, Math.min(1024.0, getDouble("true-boss.max-health", 1024.0)));
    }

    /** 진(眞) 보스 공격력 (기본 24.0). */
    public double trueBossAttackDamage() {
        return Math.max(0.0, getDouble("true-boss.attack-damage", 24.0));
    }

    /** 진(眞) 보스 방어력 (기본 14.0). */
    public double trueBossArmor() {
        return Math.max(0.0, getDouble("true-boss.armor", 14.0));
    }

    /** 진(眞) 보스 크기 배율 (기본 3.0). */
    public double trueBossScale() {
        return Math.max(0.5, Math.min(8.0, getDouble("true-boss.scale", 3.0)));
    }

    /** 진(眞) 보스 넉백 저항 (true-boss.knockback-resistance, 없으면 boss.base 값). */
    public double trueBossKnockbackResistance() {
        return Math.max(0.0, Math.min(1.0, getDouble("true-boss.knockback-resistance", bossBaseKnockbackResistance())));
    }

    /** 진(眞) 보스 이동 속도 (true-boss.movement-speed, 없으면 boss.base 값). */
    public double trueBossMovementSpeed() {
        return Math.max(0.05, getDouble("true-boss.movement-speed", bossBaseMovementSpeed()));
    }

    /** 진(眞) 보스 추적 범위 (true-boss.follow-range, 없으면 boss.base 값). */
    public double trueBossFollowRange() {
        return Math.max(8.0, getDouble("true-boss.follow-range", bossBaseFollowRange()));
    }

    /** 진(眞) 보스 패턴 주기(틱) — 일반 보스(46)보다 더 잦습니다 (기본 34). */
    public long trueBossPatternIntervalTicks() {
        return Math.max(10, Math.min(600, getInt("true-boss.pattern-interval-ticks", 34)));
    }

    /** 진(眞) 보스 패턴 피해 배율 (기본 1.35 = +35%). */
    public double trueBossPatternDamageMultiplier() {
        return Math.max(0.1, Math.min(10.0, getDouble("true-boss.pattern-damage-multiplier", 1.35)));
    }

    /** 진(眞) 보스 발광 윤곽선 색 이름 (true-boss.glow-color, 기본 DARK_PURPLE → 팀 roymob_boss_dpur). */
    public String trueBossGlowColorName() {
        String raw = getString("true-boss.glow-color", "DARK_PURPLE");
        return raw == null || raw.isBlank() ? "DARK_PURPLE" : raw.trim().toUpperCase(Locale.ROOT);
    }

    /** 진(眞) 보스 발광 윤곽선 색 — 알 수 없는 이름이면 DARK_PURPLE. */
    public NamedTextColor trueBossGlowColor() {
        NamedTextColor parsed = NamedTextColor.NAMES.value(trueBossGlowColorName().toLowerCase(Locale.ROOT));
        return parsed == null ? NamedTextColor.DARK_PURPLE : parsed;
    }

    /** 진(眞) 보스 빛기둥 색 (true-boss.pillar-color, 기본 "#9B30FF" = rgb 155,48,255). */
    public String trueBossPillarColorHex() {
        String raw = getString("true-boss.pillar-color", "#9B30FF");
        if (raw == null || raw.isBlank()) {
            return "#9B30FF";
        }
        return raw.trim();
    }

    /** 진(眞) 보스 빛기둥 RGB 정수 — 파싱 실패 시 0x9B30FF. */
    public int trueBossPillarRgb() {
        String hex = trueBossPillarColorHex();
        if (hex.startsWith("#")) {
            hex = hex.substring(1);
        }
        try {
            return Integer.parseInt(hex, 16) & 0xFFFFFF;
        } catch (NumberFormatException ex) {
            return 0x9B30FF;
        }
    }

    /** 일반 보스 처치 시 각성석 확률 드랍 (boss.normal-awakening-stone-chance, 기본 0.25 · 0 이면 비활성). */
    public double normalBossAwakeningStoneChance() {
        return Math.max(0.0, Math.min(1.0, getDouble("boss.normal-awakening-stone-chance", 0.25)));
    }

    /** 필드 보스 출현 시 진(眞) 보스 승격 확률 (field-boss.true-boss-chance, 기본 0.15). */
    public double fieldTrueBossChance() {
        return Math.max(0.0, Math.min(1.0, getDouble("field-boss.true-boss-chance", 0.15)));
    }

    /**
     * 0.3.1: 진(眞) 보스 처치 시 전설 방어구 완제품 1부위 확률 드랍 — true-boss.legendary-armor-drop-chance (기본 0.35).
     * 해당 보스 테마(ignis→flame · gigantos→earth · ragnar→storm · nivea→frost)의 4부위 중 랜덤 1부위를 RoyRPG 0.15.0+
     * {@code EgoRewardApi.createLegendaryArmor(bossId, "random")} 로 만들어 지급합니다(0이면 비활성 · RoyRPG 미설치 시 건너뜀).
     */
    public double trueBossLegendaryArmorDropChance() {
        return Math.max(0.0, Math.min(1.0, getDouble("true-boss.legendary-armor-drop-chance", 0.35)));
    }
}
