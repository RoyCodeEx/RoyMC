package com.roy.royrpg.scaling;

import com.roy.roycore.RoyCorePlugin;
import com.roy.royrpg.RoyRPGPlugin;
import com.roy.royrpg.party.PartyService;
import com.roy.royrpg.special.SpecialMobFactory;
import com.roy.royrpg.special.SpecialTier;
import com.roy.royrpg.util.Msg;
import com.roy.royrpg.weapon.WeaponCategory;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

/**
 * 0.6.0 <b>Frontier 전용</b> 동적 몬스터 난이도 서비스.
 *
 * <ul>
 *   <li><b>{@code RoyCore.isFrontierWorld(world)}일 때만 동작</b>합니다.
 *       Homestead · Haven · 분리 월드(Arcade·Atelier 등)는 100% 바닐라 그대로 둡니다.</li>
 *   <li>CreatureSpawnEvent에서 {@code scaling.spawn-reasons}(기본 NATURAL·SPAWNER·REINFORCEMENTS)의
 *       적대 {@link Monster} 스폰 시 1회만 적용합니다. PDC {@code roymc:mob_scale}가 이미 있으면 건너뜁니다(중복 방지).</li>
 *   <li>기준 플레이어: 반경 {@code scaling.search-radius}(64) 이내 가장 가까운 플레이어.
 *       그 플레이어가 파티 중이면 같은 반경·월드 안의 파티원 <b>평균</b> 점수를 씁니다.</li>
 *   <li>weaponScore = 보유 무기 숙련도 최고 레벨(1~max) · gearScore = 착용 갑옷(다이아=1, 네더라이트=2)
 *       + 주무기 티어·인챈트 점수(최대 max-gear-score 10).</li>
 *   <li>hpMult = clamp(1 + weaponScore×0.08 + gearScore×0.12, 1.0, 2.5) ·
 *       atkMult = clamp(1 + weaponScore×0.04 + gearScore×0.06, 1.0, 1.8) — 모두 config.yml에 노출.</li>
 *   <li>Attribute.MAX_HEALTH / ATTACK_DAMAGE에 transient {@link AttributeModifier}(ADD_SCALAR)를 붙이고
 *       현재 체력을 최대 체력으로 채웁니다.</li>
 *   <li>{@code scaling.show-name-min-scale}(1.25) 이상이면 이름표 {@code Lv.N 몹이름} (customNameVisible 기본 false).</li>
 *   <li>처치 XP 배율 = min(1 + (scale - 1) × 0.5, 1.8).</li>
 * </ul>
 */
public final class MobScalingService implements Listener {
    /** 0.6.0 몹 스케일 PDC 키 — 이미 스케일이 적용된 몹인지 판별(중복 적용 금지). */
    public static final NamespacedKey PDC_SCALE_KEY = new NamespacedKey("roymc", "mob_scale");
    private static final EquipmentSlot[] ARMOR_SLOTS = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };
    private static final String[] WEAPON_PREFIXES = {
            "WOODEN", "GOLDEN", "STONE", "COPPER", "IRON", "DIAMOND", "NETHERITE"
    };
    private static final String[] WEAPON_SUFFIXES = {"_SWORD", "_AXE", "_SPEAR", "_MACE", "_BOW", "_CROSSBOW", "_TRIDENT"};

    /** 적용 결과 요약(자동 검증·로그용). */
    public record ScaleResult(double scale, double atkMultiplier, double weaponScore, double gearScore,
                              int level, int players) {
        public boolean scaled() {
            return scale > 1.0 + 1e-9;
        }
    }

    private final RoyRPGPlugin plugin;
    private final NamespacedKey hpModifierKey;
    private final NamespacedKey atkModifierKey;
    /** 후보 플레이어 공급. 기본은 해당 월드의 온라인 플레이어(world.getPlayers()), 자동 검증에서는 가짜 플레이어로 교체합니다. */
    private volatile Function<World, Collection<? extends Player>> playerSource = world -> new ArrayList<>(world.getPlayers());

    public MobScalingService(RoyRPGPlugin plugin) {
        this.plugin = plugin;
        this.hpModifierKey = plugin.key("mob_scale_hp");
        this.atkModifierKey = plugin.key("mob_scale_atk");
    }

    /** 통합/자동 검증용 플레이어 공급 교체. null이면 기본(world.getPlayers())으로 되돌립니다. */
    public void setPlayerSource(Function<World, Collection<? extends Player>> source) {
        this.playerSource = source == null ? world -> new ArrayList<>(world.getPlayers()) : source;
    }

    // ------------------------------------------------------------------
    // CreatureSpawnEvent
    // ------------------------------------------------------------------

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onCreatureSpawn(CreatureSpawnEvent event) {
        if (!plugin.rpgConfig().scalingEnabled()) {
            return;
        }
        LivingEntity entity = event.getEntity();
        if (!(entity instanceof Monster)) {
            return;
        }
        RoyCorePlugin core = RoyCorePlugin.instanceOrNull();
        if (core == null || !core.isFrontierWorld(entity.getWorld())) {
            // Frontier가 아닌 월드(Homestead·Haven·분리 월드)는 100% 바닐라 그대로.
            return;
        }
        if (!allowedSpawnReason(event.getSpawnReason())) {
            return;
        }
        applyScaling(entity);
    }

    private boolean allowedSpawnReason(CreatureSpawnEvent.SpawnReason reason) {
        if (reason == null) {
            return false;
        }
        List<String> configured = plugin.rpgConfig().getStringList("scaling.spawn-reasons");
        if (configured == null || configured.isEmpty()) {
            return reason == CreatureSpawnEvent.SpawnReason.NATURAL
                    || reason == CreatureSpawnEvent.SpawnReason.SPAWNER
                    || reason == CreatureSpawnEvent.SpawnReason.REINFORCEMENTS;
        }
        for (String name : configured) {
            if (name != null && name.trim().equalsIgnoreCase(reason.name())) {
                return true;
            }
        }
        return false;
    }

    /**
     * 몹 하나에 동적 난이도를 적용합니다. Frontier 월드가 아니거나 이미 PDC 스케일이 있거나
     * 반경 안에 플레이어가 없으면 아무것도 바꾸지 않고 1.0을 돌려줍니다.
     */
    public double applyScaling(LivingEntity entity) {
        if (!(entity instanceof Monster)) {
            return 1.0; // 적용 대상은 적대 Monster만
        }
        RoyCorePlugin core = RoyCorePlugin.instanceOrNull();
        if (core == null || !core.isFrontierWorld(entity.getWorld())) {
            return 1.0;
        }
        if (hasScale(entity)) {
            return getScale(entity); // 이미 스케일된 몹 — 중복 적용 금지
        }
        List<Player> group = selectGroup(entity);
        if (group.isEmpty()) {
            return 1.0;
        }
        double weaponSum = 0.0;
        double gearSum = 0.0;
        for (Player member : group) {
            weaponSum += weaponScoreOf(member);
            gearSum += gearScoreOf(member);
        }
        double weaponScore = weaponSum / group.size();
        double gearScore = gearSum / group.size();
        double hpMult = hpMultiplier(weaponScore, gearScore);
        double atkMult = atkMultiplier(weaponScore, gearScore);
        // 0.7.0: 정예/보스 몹은 등급 HP 배율과 합산되되 총 HP 배율이 special.max-total-hp-multiplier(3.0x)를 넘지 않게 동적 배율을 제한합니다.
        SpecialTier specialTier = SpecialMobFactory.tierOf(entity);
        if (specialTier != null) {
            double tierHp = plugin.rpgConfig().specialTierHpMultiplier(specialTier);
            double cap = plugin.rpgConfig().specialMaxTotalHpMultiplier();
            double allow = Math.max(1.0, cap / Math.max(1.0, tierHp));
            hpMult = Math.min(hpMult, allow);
        }
        if (hpMult <= 1.0 + 1e-9 && atkMult <= 1.0 + 1e-9) {
            return 1.0;
        }
        applyAttributes(entity, hpMult, atkMult, specialTier);
        setScale(entity, hpMult);
        if (specialTier == null) {
            applyName(entity, hpMult); // 정예/보스는 SpecialMobFactory의 이름표 "[정예] …"를 유지합니다.
        }
        return hpMult;
    }

    // ------------------------------------------------------------------
    // 기준 플레이어 / 파티 평균
    // ------------------------------------------------------------------

    private List<Player> selectGroup(LivingEntity entity) {
        World world = entity.getWorld();
        Location loc = entity.getLocation();
        double radius = plugin.rpgConfig().scalingSearchRadius();
        double radiusSq = radius * radius;
        Collection<? extends Player> candidates;
        try {
            candidates = playerSource.apply(world);
        } catch (RuntimeException ex) {
            candidates = null;
        }
        if (candidates == null || candidates.isEmpty()) {
            return List.of();
        }
        Player nearest = null;
        double best = Double.MAX_VALUE;
        for (Player candidate : candidates) {
            if (!isEligible(candidate, world, loc, radiusSq)) {
                continue;
            }
            double distSq = candidate.getLocation().distanceSquared(loc);
            if (distSq < best) {
                best = distSq;
                nearest = candidate;
            }
        }
        if (nearest == null) {
            return List.of();
        }
        PartyService parties = plugin.partyService();
        PartyService.Party party = parties == null ? null : parties.partyOf(nearest.getUniqueId());
        if (party == null || party.size() <= 1) {
            return List.of(nearest);
        }
        // 파티 중: 같은 반경·월드 안의 파티원 평균 (가장 가까운 플레이어 포함).
        List<Player> group = new ArrayList<>();
        UUID nearestId = nearest.getUniqueId();
        group.add(nearest);
        for (UUID memberId : party.memberUuids()) {
            if (memberId.equals(nearestId)) {
                continue;
            }
            Player member = parties.lookupPlayer(memberId);
            if (member != null && isEligible(member, world, loc, radiusSq)) {
                group.add(member);
            }
        }
        return group;
    }

    private boolean isEligible(Player player, World world, Location center, double radiusSq) {
        if (player == null || !player.isOnline()) {
            return false;
        }
        World playerWorld = player.getWorld();
        if (playerWorld == null || !playerWorld.equals(world)) {
            return false;
        }
        try {
            if (player.getGameMode() == GameMode.SPECTATOR) {
                return false;
            }
        } catch (RuntimeException ignored) {
            // 프록시 등 게임모드 조회가 안 되면 무시
        }
        try {
            return player.getLocation().distanceSquared(center) <= radiusSq;
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    // ------------------------------------------------------------------
    // 점수 계산
    // ------------------------------------------------------------------

    /** weaponScore: 플레이어의 가장 높은 무기 숙련도 레벨(최소 1). */
    public double weaponScoreOf(Player player) {
        if (player == null) {
            return 1.0;
        }
        int best = 1;
        if (plugin.weaponProficiency() != null) {
            UUID id = player.getUniqueId();
            for (WeaponCategory category : WeaponCategory.values()) {
                best = Math.max(best, plugin.weaponProficiency().get(id, category).level());
            }
        }
        return best;
    }

    /** gearScore: 착용 갑옷(다이아=1, 네더라이트=2) + 주무기 티어/인챈트 점수 (0 ~ max-gear-score). */
    public double gearScoreOf(Player player) {
        if (player == null) {
            return 0.0;
        }
        double score = 0.0;
        try {
            var inventory = player.getInventory();
            if (inventory == null) {
                return 0.0;
            }
            for (EquipmentSlot slot : ARMOR_SLOTS) {
                ItemStack armor = inventory.getItem(slot);
                score += armorScore(armor);
            }
            ItemStack weapon = inventory.getItemInMainHand();
            if (weapon != null && !weapon.getType().isAir()) {
                score += weaponTierScore(weapon.getType());
                for (int level : weapon.getEnchantments().values()) {
                    score += Math.max(0, level) * plugin.rpgConfig().scalingVanillaEnchantPerLevel();
                }
                if (plugin.enchantBooks() != null) {
                    score += plugin.enchantBooks().enchantsOn(weapon).size() * plugin.rpgConfig().scalingSpecialEnchantScore();
                }
            }
        } catch (RuntimeException ignored) {
            // 장비 조회가 안 되는 환경은 그때까지 합산한 점수만 사용
        }
        return Math.max(0.0, Math.min(plugin.rpgConfig().scalingMaxGearScore(), score));
    }

    /** 갑옷 한 벌 점수: 예) DIAMOND_CHESTPLATE → scaling.gear-score.armor.diamond (다이아=1, 네더라이트=2). */
    public double armorScore(ItemStack armor) {
        if (armor == null || armor.getType().isAir()) {
            return 0.0;
        }
        String name = armor.getType().name();
        if (!name.endsWith("_HELMET") && !name.endsWith("_CHESTPLATE")
                && !name.endsWith("_LEGGINGS") && !name.endsWith("_BOOTS")) {
            return 0.0;
        }
        int cut = name.indexOf('_');
        if (cut <= 0) {
            return 0.0;
        }
        String tier = name.substring(0, cut).toLowerCase(Locale.ROOT);
        return plugin.rpgConfig().scalingArmorScore(tier);
    }

    /** 주무기 티어 점수: 예) DIAMOND_SWORD → tier "diamond" → scaling.gear-score.weapon-tier.diamond. */
    public double weaponTierScore(Material material) {
        if (material == null || material.isAir()) {
            return 0.0;
        }
        String name = material.name();
        if (name.equals("BOW")) {
            return plugin.rpgConfig().scalingWeaponTierScore("bow");
        }
        if (name.equals("CROSSBOW")) {
            return plugin.rpgConfig().scalingWeaponTierScore("crossbow");
        }
        if (name.equals("TRIDENT")) {
            return plugin.rpgConfig().scalingWeaponTierScore("trident");
        }
        if (name.equals("MACE")) {
            return plugin.rpgConfig().scalingWeaponTierScore("mace");
        }
        boolean weaponLike = false;
        for (String suffix : WEAPON_SUFFIXES) {
            if (name.endsWith(suffix)) {
                weaponLike = true;
                break;
            }
        }
        if (!weaponLike) {
            return 0.0;
        }
        for (String prefix : WEAPON_PREFIXES) {
            if (name.startsWith(prefix + "_")) {
                return plugin.rpgConfig().scalingWeaponTierScore(prefix.toLowerCase(Locale.ROOT));
            }
        }
        return 0.0;
    }

    /** hpMult = clamp(1 + weaponScore×0.08 + gearScore×0.12, 1.0, max-hp-multiplier 2.5). */
    public double hpMultiplier(double weaponScore, double gearScore) {
        var cfg = plugin.rpgConfig();
        double raw = 1.0 + weaponScore * cfg.scalingWeaponHpFactor() + gearScore * cfg.scalingGearHpFactor();
        return clamp(raw, 1.0, cfg.scalingMaxHpMultiplier());
    }

    /** atkMult = clamp(1 + weaponScore×0.04 + gearScore×0.06, 1.0, max-atk-multiplier 1.8). */
    public double atkMultiplier(double weaponScore, double gearScore) {
        var cfg = plugin.rpgConfig();
        double raw = 1.0 + weaponScore * cfg.scalingWeaponAtkFactor() + gearScore * cfg.scalingGearAtkFactor();
        return clamp(raw, 1.0, cfg.scalingMaxAtkMultiplier());
    }

    /** 이름표 레벨: round(scale × level-per-scale 4) — 1.25→5, 2.5→10. */
    public int levelForScale(double scale) {
        return Math.max(1, (int) Math.round(scale * plugin.rpgConfig().scalingLevelPerScale()));
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    // ------------------------------------------------------------------
    // 적용
    // ------------------------------------------------------------------

    private void applyAttributes(LivingEntity entity, double hpMult, double atkMult, SpecialTier specialTier) {
        double hpAmount = hpMult - 1.0;
        double atkAmount = atkMult - 1.0;
        if (specialTier != null) {
            // 0.7.0: 정예/보스는 등급 배율(ADD_SCALAR)이 이미 붙어 있고, ADD_SCALAR 연산은 합산(1 + a + b)됩니다.
            // 총 배율이 등급 × 동적이 되도록 동적 몫을 등급 배율만큼 확장합니다: (1 + (tier-1)) + tier×(dyn-1) = tier×dyn.
            double tierHp = plugin.rpgConfig().specialTierHpMultiplier(specialTier);
            double tierAtk = plugin.rpgConfig().specialTierAtkMultiplier(specialTier);
            hpAmount = tierHp * (hpMult - 1.0);
            atkAmount = tierAtk * (atkMult - 1.0);
        }
        AttributeInstance hp = entity.getAttribute(Attribute.MAX_HEALTH);
        if (hp != null) {
            if (hpAmount > 1e-9) {
                hp.removeModifier(hpModifierKey);
                hp.addTransientModifier(new AttributeModifier(hpModifierKey, hpAmount,
                        AttributeModifier.Operation.ADD_SCALAR));
            }
            double maxHealth = hp.getValue();
            try {
                entity.setHealth(maxHealth);
            } catch (RuntimeException ignored) {
                // 체력 설정이 막히는 특수 엔티티는 최대 체력만 올라갑니다.
            }
        }
        AttributeInstance atk = entity.getAttribute(Attribute.ATTACK_DAMAGE);
        if (atk != null && atkAmount > 1e-9) {
            atk.removeModifier(atkModifierKey);
            atk.addTransientModifier(new AttributeModifier(atkModifierKey, atkAmount,
                    AttributeModifier.Operation.ADD_SCALAR));
        }
    }

    private void applyName(LivingEntity entity, double scale) {
        if (scale + 1e-9 < plugin.rpgConfig().scalingShowNameMinScale()) {
            return;
        }
        int level = levelForScale(scale);
        String mobName = plugin.rpgConfig().scalingMobName(entity.getType());
        if (mobName == null || mobName.isBlank()) {
            mobName = entity.getName();
        }
        String raw = plugin.rpgConfig().scalingNameFormat()
                .replace("{level}", String.valueOf(level))
                .replace("{mob}", mobName);
        entity.customName(Msg.parse(raw, Map.of()));
        entity.setCustomNameVisible(plugin.rpgConfig().scalingNameVisible());
    }

    // ------------------------------------------------------------------
    // PDC roymc:mob_scale
    // ------------------------------------------------------------------

    public boolean hasScale(LivingEntity entity) {
        if (entity == null) {
            return false;
        }
        try {
            return entity.getPersistentDataContainer().has(PDC_SCALE_KEY, PersistentDataType.DOUBLE);
        } catch (RuntimeException ex) {
            return false;
        }
    }

    /** 몹에 붙은 스케일(HP 배율). 스케일이 없으면 1.0. */
    public double getScale(LivingEntity entity) {
        if (entity == null) {
            return 1.0;
        }
        try {
            PersistentDataContainer pdc = entity.getPersistentDataContainer();
            Double value = pdc.get(PDC_SCALE_KEY, PersistentDataType.DOUBLE);
            return value == null || value.isNaN() ? 1.0 : value;
        } catch (RuntimeException ex) {
            return 1.0;
        }
    }

    private void setScale(LivingEntity entity, double scale) {
        try {
            entity.getPersistentDataContainer().set(PDC_SCALE_KEY, PersistentDataType.DOUBLE, scale);
        } catch (RuntimeException ignored) {
            // PDC 쓰기가 막힌 특수 엔티티는 속성만 적용됩니다.
        }
    }

    /** 처치 XP 배율 = min(1.0 + (scale - 1.0) × 0.5, 1.8). scale ≤ 1이면 1.0. */
    public double xpMultiplier(LivingEntity entity) {
        double scale = getScale(entity);
        if (scale <= 1.0 + 1e-9) {
            return 1.0;
        }
        var cfg = plugin.rpgConfig();
        return Math.min(1.0 + (scale - 1.0) * cfg.scalingXpBonusFactor(), cfg.scalingMaxXpMultiplier());
    }

    /** 테스트·디버그용: 몹 하나를 지금 바로 스케일한 결과 요약. */
    public ScaleResult previewFor(LivingEntity entity) {
        List<Player> group = selectGroup(entity);
        if (group.isEmpty()) {
            return new ScaleResult(1.0, 1.0, 0, 0, 1, 0);
        }
        double w = group.stream().mapToDouble(this::weaponScoreOf).average().orElse(1.0);
        double g = group.stream().mapToDouble(this::gearScoreOf).average().orElse(0.0);
        double hp = hpMultiplier(w, g);
        return new ScaleResult(hp, atkMultiplier(w, g), w, g, levelForScale(hp), group.size());
    }
}
