package com.roy.royrpg.armor;

import com.roy.royrpg.RoyRPGPlugin;
import com.roy.royrpg.config.RpgConfig;
import com.roy.royrpg.ego.EgoItemFactory;
import com.roy.royrpg.mob.RoyMobHook;
import com.roy.royrpg.util.Msg;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;

/**
 * 0.15.0 전설 방어구 4세트 시스템 — 세트 착용 수 계산 · 2/3/4 세트 효과 적용 · 4세트 풀셋 오라 · 제작.
 *
 * <h2>세트 효과 (착용 장비 변경/주기 검사로 정확히 갱신 · 중복 누적/누수 0)</h2>
 * <ul>
 *   <li><b>염화의 갑옷</b> (flame · 짝꿍 적염도) — 2셋 화염 저항 / 3셋 최대 체력 +2 / 4셋 적염도 화염 스킬 피해 +15%</li>
 *   <li><b>거신의 갑옷</b> (earth · 짝꿍 진천) — 2셋 넉백 저항 +0.4 / 3셋 최대 체력 +4 / 4셋 진천 충격파 범위·피해 +20%</li>
 *   <li><b>뇌신의 갑옷</b> (storm · 짝꿍 천뢰부) — 2셋 낙뢰 면역 + 이동속도 +5% / 3셋 최대 체력 +2 / 4셋 천뢰부 연쇄 번개 +1타</li>
 *   <li><b>설원의 갑옷</b> (frost · 짝꿍 빙월궁) — 2셋 동상·둔화 면역 / 3셋 최대 체력 +2 / 4셋 빙월궁 결빙·서리 지속 +50%</li>
 * </ul>
 *
 * <p>스탯 계열 효과(최대 체력·넉백 저항·이동속도)는 플레이어 AttributeInstance 의 transient 모디파이어로
 * 매 갱신마다 "있어야 하면 없을 때만 추가 · 없어야 하면 있을 때만 제거" 하므로 중복 누적이 없습니다.
 * 화염 저항·동상·둔화 면역은 갱신마다 상태를 다시 계산해 해제 시 즉시 되돌립니다.
 * 4세트 스킬 강화(피해·범위·연쇄 타수·지속시간)는 {@link com.roy.royrpg.ego.EgoSkillService} /
 * {@link com.roy.royrpg.ego.EgoFrostBowService} 가 이 서비스의 조회 메서드를 호출해 반영합니다.</p>
 */
public final class LegendaryArmorService {
    /** 스탯 모디파이어 키 — 세트·효과별로 고유해 서로 덮어쓰지 않습니다. */
    public static final NamespacedKey KEY_HEALTH_FLAME = new NamespacedKey("royrpg", "armor_flame_max_health");
    public static final NamespacedKey KEY_HEALTH_EARTH = new NamespacedKey("royrpg", "armor_earth_max_health");
    public static final NamespacedKey KEY_HEALTH_STORM = new NamespacedKey("royrpg", "armor_storm_max_health");
    public static final NamespacedKey KEY_HEALTH_FROST = new NamespacedKey("royrpg", "armor_frost_max_health");
    public static final NamespacedKey KEY_KNOCKBACK_EARTH = new NamespacedKey("royrpg", "armor_earth_knockback");
    public static final NamespacedKey KEY_SPEED_STORM = new NamespacedKey("royrpg", "armor_storm_speed");

    public static final double EARTH_TWO_SET_KNOCKBACK = 0.4;
    public static final double STORM_TWO_SET_SPEED = 0.05;
    public static final double FLAME_FOUR_SET_DAMAGE_MULTIPLIER = 1.15;
    public static final double EARTH_FOUR_SET_SHOCKWAVE_MULTIPLIER = 1.20;
    public static final int STORM_FOUR_SET_CHAIN_EXTRA_TARGETS = 1;
    public static final double FROST_FOUR_SET_DURATION_MULTIPLIER = 1.50;

    /** 제작 결과 상태. */
    public enum CraftStatus {
        SUCCESS,
        DISABLED,
        NEED_DIAMOND_ARMOR,
        NEED_FRAGMENT,
        NEED_MATERIAL,
        GIVE_FAILED
    }

    /** 제작 결과 요약(자동 검증·로그용). */
    public record CraftOutcome(CraftStatus status, ItemStack item, int enchantmentsCopied,
                               int fragmentsSpent, int materialsSpent) {
        public boolean ok() {
            return status == CraftStatus.SUCCESS;
        }
    }

    /** 플레이어별 적용 상태(오라 틱 · 화염 저항 적용 여부). */
    public static final class PlayerState {
        public final Map<String, Long> lastAuraTick = new LinkedHashMap<>();
        public final Map<String, Long> auraSpawns = new LinkedHashMap<>();
        public boolean fireResistanceApplied;
        public long lastUpdateTick = -1L;
        public int lastUpdateCount;
    }

    private final RoyRPGPlugin plugin;
    private final ArmorItemFactory items;
    private final Map<UUID, PlayerState> states = new ConcurrentHashMap<>();
    private BukkitTask task;

    public LegendaryArmorService(RoyRPGPlugin plugin) {
        this.plugin = plugin;
        this.items = new ArmorItemFactory(plugin);
    }

    private RpgConfig cfg() {
        return plugin.rpgConfig();
    }

    public ArmorItemFactory items() {
        return items;
    }

    public boolean enabled() {
        return cfg().armorEnabled();
    }

    // ------------------------------------------------------------------
    // 주기 태스크
    // ------------------------------------------------------------------

    public void start() {
        stop();
        if (!enabled()) {
            return;
        }
        long interval = Math.max(1L, cfg().armorSetCheckIntervalTicks());
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, interval, interval);
    }

    public void stop() {
        if (task != null) {
            task.cancel();
            task = null;
        }
        for (Player player : Bukkit.getOnlinePlayers()) {
            cleanup(player);
        }
        states.clear();
    }

    private void tick() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            try {
                updatePlayer(player);
            } catch (RuntimeException ex) {
                plugin.getLogger().warning("전설 방어구 세트 효과 처리 오류: " + player.getName() + " — " + ex.getMessage());
            }
        }
    }

    /** reload 후 주기 태스크 간격 재적용. */
    public void restart() {
        start();
    }

    // ------------------------------------------------------------------
    // 착용 부위 계산 (지금 장착된 장비 기준 — 즉시 조회)
    // ------------------------------------------------------------------

    /**
     * 플레이어가 <b>올바른 부위 칸</b>에 착용 중인 지정 세트 전설 방어구 개수 (0~4).
     * helmet=머리, chestplate=흉갑, leggings=레깅스, boots=발 칸만 인정합니다.
     */
    public int countPieces(Player player, LegendaryArmorSet set) {
        if (player == null || set == null) {
            return 0;
        }
        PlayerInventory inv = player.getInventory();
        if (inv == null) {
            return 0;
        }
        int count = 0;
        for (ArmorSlot slot : ArmorSlot.values()) {
            ItemStack piece = inv.getItem(slot.inventoryIndex());
            if (items.isArmor(piece, set, slot)) {
                count++;
            }
        }
        return count;
    }

    /** 현재 2세트 이상 활성화된 세트 목록. */
    public List<LegendaryArmorSet> activeSets(Player player) {
        List<LegendaryArmorSet> out = new ArrayList<>();
        for (LegendaryArmorSet set : LegendaryArmorSet.values()) {
            if (countPieces(player, set) >= 2) {
                out.add(set);
            }
        }
        return out;
    }

    public boolean hasTwoSet(Player player, LegendaryArmorSet set) {
        return countPieces(player, set) >= 2;
    }

    public boolean hasThreeSet(Player player, LegendaryArmorSet set) {
        return countPieces(player, set) >= 3;
    }

    public boolean hasFourSet(Player player, LegendaryArmorSet set) {
        return countPieces(player, set) >= 4;
    }

    // ------------------------------------------------------------------
    // 다른 시스템이 호출하는 스킬·면역 조회 (실시간 착용 기준)
    // ------------------------------------------------------------------

    /** 4셋 염화의 갑옷 — 적염도 화염 스킬 피해 배율 (기본 1.0 · 4셋 1.15). */
    public double flameSkillDamageMultiplier(Player player) {
        return hasFourSet(player, LegendaryArmorSet.FLAME) ? FLAME_FOUR_SET_DAMAGE_MULTIPLIER : 1.0;
    }

    /** 4셋 거신의 갑옷 — 진천 충격파 범위·피해 배율 (기본 1.0 · 4셋 1.20). */
    public double jincheonShockwaveMultiplier(Player player) {
        return hasFourSet(player, LegendaryArmorSet.EARTH) ? EARTH_FOUR_SET_SHOCKWAVE_MULTIPLIER : 1.0;
    }

    /** 4셋 뇌신의 갑옷 — 천뢰부 연쇄 번개 추가 타수 (기본 0 · 4셋 +1). */
    public int thunderChainBonusTargets(Player player) {
        return hasFourSet(player, LegendaryArmorSet.STORM) ? STORM_FOUR_SET_CHAIN_EXTRA_TARGETS : 0;
    }

    /** 4셋 설원의 갑옷 — 빙월궁 결빙·서리 지속시간 배율 (기본 1.0 · 4셋 1.50). */
    public double frostDurationMultiplier(Player player) {
        return hasFourSet(player, LegendaryArmorSet.FROST) ? FROST_FOUR_SET_DURATION_MULTIPLIER : 1.0;
    }

    /** 2셋 뇌신의 갑옷 — 낙뢰 면역. */
    public boolean lightningImmune(Player player) {
        return hasTwoSet(player, LegendaryArmorSet.STORM);
    }

    /** 2셋 설원의 갑옷 — 동상·둔화 면역. */
    public boolean freezeSlowImmune(Player player) {
        return hasTwoSet(player, LegendaryArmorSet.FROST);
    }

    /** 2셋 염화의 갑옷 — 화염 저항(화상 피해 면역). */
    public boolean fireResistant(Player player) {
        return hasTwoSet(player, LegendaryArmorSet.FLAME);
    }

    /** 3세트 최대 체력 보너스 합계 (flame +2 · earth +4 · storm +2 · frost +2, 겹치면 합산). */
    public double maxHealthBonus(Player player) {
        double bonus = 0.0;
        for (LegendaryArmorSet set : LegendaryArmorSet.values()) {
            if (hasThreeSet(player, set)) {
                bonus += set.threeSetMaxHealthBonus();
            }
        }
        return bonus;
    }

    /** 2세트 넉백 저항 보너스 (earth 2셋 +0.4). */
    public double knockbackResistanceBonus(Player player) {
        return hasTwoSet(player, LegendaryArmorSet.EARTH) ? EARTH_TWO_SET_KNOCKBACK : 0.0;
    }

    /** 2세트 이동속도 보너스 (storm 2셋 +5% — ADD_SCALAR 0.05). */
    public double movementSpeedBonus(Player player) {
        return hasTwoSet(player, LegendaryArmorSet.STORM) ? STORM_TWO_SET_SPEED : 0.0;
    }

    // ------------------------------------------------------------------
    // 적용 (장비 변경 · 주기 검사 · 접속/리스폰)
    // ------------------------------------------------------------------

    /**
     * 플레이어 1명의 세트 효과를 현재 장비에 맞춰 정확히 갱신합니다.
     * (중복 누적 없음: 있어야 하면 없을 때만 추가, 없어야 하면 있을 때만 제거)
     */
    public void updatePlayer(Player player) {
        if (player == null || !player.isOnline() || !enabled()) {
            return;
        }
        PlayerState state = states.computeIfAbsent(player.getUniqueId(), id -> new PlayerState());
        int[] counts = new int[LegendaryArmorSet.values().length];
        for (LegendaryArmorSet set : LegendaryArmorSet.values()) {
            counts[set.ordinal()] = countPieces(player, set);
        }

        // 1) 3세트 최대 체력 (세트별 고유 키 → 여러 세트가 겹쳐도 합산 · 누수 없음)
        applyModifier(player, Attribute.MAX_HEALTH, KEY_HEALTH_FLAME, LegendaryArmorSet.FLAME.threeSetMaxHealthBonus(),
                AttributeModifier.Operation.ADD_NUMBER, counts[LegendaryArmorSet.FLAME.ordinal()] >= 3);
        applyModifier(player, Attribute.MAX_HEALTH, KEY_HEALTH_EARTH, LegendaryArmorSet.EARTH.threeSetMaxHealthBonus(),
                AttributeModifier.Operation.ADD_NUMBER, counts[LegendaryArmorSet.EARTH.ordinal()] >= 3);
        applyModifier(player, Attribute.MAX_HEALTH, KEY_HEALTH_STORM, LegendaryArmorSet.STORM.threeSetMaxHealthBonus(),
                AttributeModifier.Operation.ADD_NUMBER, counts[LegendaryArmorSet.STORM.ordinal()] >= 3);
        applyModifier(player, Attribute.MAX_HEALTH, KEY_HEALTH_FROST, LegendaryArmorSet.FROST.threeSetMaxHealthBonus(),
                AttributeModifier.Operation.ADD_NUMBER, counts[LegendaryArmorSet.FROST.ordinal()] >= 3);
        // 최대 체력이 줄어 현재 체력이 최대치를 넘으면 최대치로 맞춥니다.
        AttributeInstance maxHp = player.getAttribute(Attribute.MAX_HEALTH);
        if (maxHp != null) {
            try {
                double max = maxHp.getValue();
                if (player.getHealth() > max) {
                    player.setHealth(max);
                }
            } catch (RuntimeException ignored) {
                // 무시
            }
        }
        // 2) 2세트 넉백 저항 (earth) · 이동속도 +5% (storm)
        applyModifier(player, Attribute.KNOCKBACK_RESISTANCE, KEY_KNOCKBACK_EARTH, EARTH_TWO_SET_KNOCKBACK,
                AttributeModifier.Operation.ADD_NUMBER, counts[LegendaryArmorSet.EARTH.ordinal()] >= 2);
        applyModifier(player, Attribute.MOVEMENT_SPEED, KEY_SPEED_STORM, STORM_TWO_SET_SPEED,
                AttributeModifier.Operation.ADD_SCALAR, counts[LegendaryArmorSet.STORM.ordinal()] >= 2);

        // 3) 2세트 화염 저항 (flame) — 착용 중이면 넉넉한 지속시간으로 계속 갱신, 해제 시 우리가 건 것만 제거
        boolean fireRes = counts[LegendaryArmorSet.FLAME.ordinal()] >= 2;
        if (fireRes) {
            int refresh = (int) Math.max(60L, Math.max(1L, cfg().armorSetCheckIntervalTicks()) * 4L + 40L);
            try {
                player.addPotionEffect(new PotionEffect(PotionEffectType.FIRE_RESISTANCE, refresh, 0, true, false, true));
                state.fireResistanceApplied = true;
            } catch (RuntimeException ignored) {
                // 무시
            }
        } else if (state.fireResistanceApplied) {
            state.fireResistanceApplied = false;
            try {
                PotionEffect eff = player.getPotionEffect(PotionEffectType.FIRE_RESISTANCE);
                if (eff != null && eff.getAmplifier() == 0) {
                    player.removePotionEffect(PotionEffectType.FIRE_RESISTANCE);
                }
            } catch (RuntimeException ignored) {
                // 무시
            }
        }

        // 4) 2세트 동상·둔화 면역 (frost) — 얼음 틱 제거 + 둔화 즉시 해제
        if (counts[LegendaryArmorSet.FROST.ordinal()] >= 2) {
            try {
                if (player.getFreezeTicks() > 0) {
                    player.setFreezeTicks(0);
                }
            } catch (RuntimeException ignored) {
                // 무시
            }
            try {
                if (player.getPotionEffect(PotionEffectType.SLOWNESS) != null) {
                    player.removePotionEffect(PotionEffectType.SLOWNESS);
                }
            } catch (RuntimeException ignored) {
                // 무시
            }
        }

        // 5) 4세트 풀셋 전용 오라 파티클 (바닐라 인챈트 보라 글린트와 확실히 구분되는 세트 색)
        if (cfg().armorAuraEnabled()) {
            long now = Bukkit.getCurrentTick();
            long auraInterval = Math.max(1L, cfg().armorAuraIntervalTicks());
            for (LegendaryArmorSet set : LegendaryArmorSet.values()) {
                if (counts[set.ordinal()] < 4) {
                    continue;
                }
                long last = state.lastAuraTick.getOrDefault(set.id(), Long.MIN_VALUE / 2);
                if (now - last >= auraInterval || now < last) {
                    state.lastAuraTick.put(set.id(), now);
                    if (spawnAura(player, set)) {
                        state.auraSpawns.merge(set.id(), 1L, Long::sum);
                    }
                }
            }
        }

        state.lastUpdateTick = Bukkit.getCurrentTick();
        int active = 0;
        for (int c : counts) {
            if (c >= 2) {
                active++;
            }
        }
        state.lastUpdateCount = active;
    }

    private static void applyModifier(Player player, Attribute attribute, NamespacedKey key, double amount,
                                      AttributeModifier.Operation operation, boolean shouldHave) {
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance == null) {
            return;
        }
        boolean present = instance.getModifier(key) != null;
        if (shouldHave && !present) {
            instance.addTransientModifier(new AttributeModifier(key, amount, operation));
        } else if (!shouldHave && present) {
            instance.removeModifier(key);
        }
    }

    /** 4세트 풀셋 오라 파티클 1회 재생 — 세트 색으로 구분(염화=FLAME+DUST #FF4500 · 거신=DUST #D6B25E+먼지 · 뇌신=ELECTRIC_SPARK+DUST #7CE8FF · 설원=SNOWFLAKE+END_ROD). */
    private boolean spawnAura(Player player, LegendaryArmorSet set) {
        try {
            World world = player.getWorld();
            if (world == null) {
                return false;
            }
            Location base = player.getLocation();
            Location low = base.clone().add(0, 0.25, 0);
            Location mid = base.clone().add(0, 1.05, 0);
            Location high = base.clone().add(0, 1.8, 0);
            switch (set) {
                case FLAME -> {
                    world.spawnParticle(Particle.FLAME, low, 6, 0.5, 0.2, 0.5, 0.01);
                    world.spawnParticle(Particle.DUST, mid, 10, 0.55, 0.55, 0.55, 0.0,
                            new Particle.DustOptions(Color.fromRGB(0xFF, 0x45, 0x00), 1.0f));
                }
                case EARTH -> {
                    world.spawnParticle(Particle.DUST, low, 10, 0.6, 0.25, 0.6, 0.0,
                            new Particle.DustOptions(Color.fromRGB(0xD6, 0xB2, 0x5E), 1.1f));
                    world.spawnParticle(Particle.CLOUD, high, 4, 0.5, 0.15, 0.5, 0.01);
                }
                case STORM -> {
                    world.spawnParticle(Particle.ELECTRIC_SPARK, mid, 8, 0.55, 0.6, 0.55, 0.04);
                    world.spawnParticle(Particle.DUST, low, 8, 0.55, 0.3, 0.55, 0.0,
                            new Particle.DustOptions(Color.fromRGB(0x7C, 0xE8, 0xFF), 1.0f));
                }
                case FROST -> {
                    world.spawnParticle(Particle.SNOWFLAKE, mid, 8, 0.55, 0.6, 0.55, 0.02);
                    world.spawnParticle(Particle.END_ROD, low, 6, 0.5, 0.3, 0.5, 0.01);
                }
                default -> {
                    return false;
                }
            }
            return true;
        } catch (RuntimeException ex) {
            return false;
        }
    }

    /** 플레이어 접속 종료·사망·비활성화 시 남은 스탯 모디파이어 정리. */
    public void cleanup(Player player) {
        if (player == null) {
            return;
        }
        PlayerState state = states.remove(player.getUniqueId());
        removeModifier(player, Attribute.MAX_HEALTH, KEY_HEALTH_FLAME);
        removeModifier(player, Attribute.MAX_HEALTH, KEY_HEALTH_EARTH);
        removeModifier(player, Attribute.MAX_HEALTH, KEY_HEALTH_STORM);
        removeModifier(player, Attribute.MAX_HEALTH, KEY_HEALTH_FROST);
        removeModifier(player, Attribute.KNOCKBACK_RESISTANCE, KEY_KNOCKBACK_EARTH);
        removeModifier(player, Attribute.MOVEMENT_SPEED, KEY_SPEED_STORM);
        if (state != null && state.fireResistanceApplied) {
            try {
                PotionEffect eff = player.getPotionEffect(PotionEffectType.FIRE_RESISTANCE);
                if (eff != null && eff.getAmplifier() == 0) {
                    player.removePotionEffect(PotionEffectType.FIRE_RESISTANCE);
                }
            } catch (RuntimeException ignored) {
                // 무시
            }
        }
    }

    public void cleanup(UUID playerId) {
        Player player = playerId == null ? null : Bukkit.getPlayer(playerId);
        if (player != null) {
            cleanup(player);
        } else if (playerId != null) {
            states.remove(playerId);
        }
    }

    private static void removeModifier(Player player, Attribute attribute, NamespacedKey key) {
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance != null && instance.getModifier(key) != null) {
            instance.removeModifier(key);
        }
    }

    /** 진단용: 이 플레이어의 오라 재생 횟수(세트별). */
    public long auraSpawnCount(UUID playerId, LegendaryArmorSet set) {
        PlayerState state = playerId == null ? null : states.get(playerId);
        if (state == null || set == null) {
            return 0L;
        }
        return state.auraSpawns.getOrDefault(set.id(), 0L);
    }

    /** 진단용: 마지막 updatePlayer 에서 활성(2세트 이상)으로 계산된 세트 수. */
    public int lastActiveSetCount(UUID playerId) {
        PlayerState state = playerId == null ? null : states.get(playerId);
        return state == null ? 0 : state.lastUpdateCount;
    }

    /** 진단용: 화염 저항을 이 서비스가 걸어 두었는지. */
    public boolean isFireResistanceApplied(UUID playerId) {
        PlayerState state = playerId == null ? null : states.get(playerId);
        return state != null && state.fireResistanceApplied;
    }

    // ------------------------------------------------------------------
    // 제작 (전설 방어구 공방)
    // ------------------------------------------------------------------

    /** 보스 전용 재료 개수 (RoyMob PDC roymc:mob_material 기준). */
    public int countBossMaterial(Player player, String materialId) {
        if (player == null || materialId == null || materialId.isBlank()) {
            return 0;
        }
        PlayerInventory inv = player.getInventory();
        int total = 0;
        for (int i = 0; i < inv.getSize(); i++) {
            ItemStack stack = inv.getItem(i);
            if (stack != null && RoyMobHook.isMaterialId(stack, materialId)) {
                total += stack.getAmount();
            }
        }
        return total;
    }

    /** 보스 전용 재료 {@code amount}개 소모. 부족하면 false(변경 없음). */
    public boolean consumeBossMaterial(Player player, String materialId, int amount) {
        if (amount <= 0) {
            return true;
        }
        if (countBossMaterial(player, materialId) < amount) {
            return false;
        }
        int remaining = amount;
        PlayerInventory inv = player.getInventory();
        for (int i = 0; i < inv.getSize() && remaining > 0; i++) {
            ItemStack stack = inv.getItem(i);
            if (stack == null || !RoyMobHook.isMaterialId(stack, materialId)) {
                continue;
            }
            int take = Math.min(remaining, stack.getAmount());
            remaining -= take;
            if (take >= stack.getAmount()) {
                inv.setItem(i, null);
            } else {
                stack.setAmount(stack.getAmount() - take);
                inv.setItem(i, stack);
            }
        }
        return remaining == 0;
    }

    /** 인벤토리에서 지정 부위 다이아 방어구 첫 번째 칸 번호 (없으면 -1). */
    public int findDiamondArmorSlot(Player player, ArmorSlot slot) {
        if (player == null || slot == null) {
            return -1;
        }
        PlayerInventory inv = player.getInventory();
        for (int i = 0; i < inv.getSize(); i++) {
            ItemStack stack = inv.getItem(i);
            if (stack != null && ArmorItemFactory.isDiamondBase(stack, slot) && !items.isLegendaryArmor(stack)) {
                return i;
            }
        }
        return -1;
    }

    /**
     * 전설 방어구 제작: 해당 부위 <b>다이아몬드 방어구 1개</b>(인챈트 100% 승계) + <b>에고 파편</b>
     * ({@code armor.craft.fragment-cost}, 기본 4개) + <b>해당 보스 전용 재료</b>
     * ({@code armor.craft.material-cost}, 기본 1개) → 전설 방어구 1부위.
     */
    public CraftOutcome craft(Player player, LegendaryArmorSet set, ArmorSlot slot) {
        if (player == null || set == null || slot == null) {
            return new CraftOutcome(CraftStatus.DISABLED, null, 0, 0, 0);
        }
        if (!enabled()) {
            Msg.send(player, plugin, "armor-disabled", Map.of());
            return new CraftOutcome(CraftStatus.DISABLED, null, 0, 0, 0);
        }
        RpgConfig c = cfg();
        int fragCost = c.armorCraftFragmentCost();
        int matCost = c.armorCraftMaterialCost();
        String pieceName = ArmorItemFactory.piecePlainName(set, slot);
        EgoItemFactory egoItems = plugin.egoService() == null ? null : plugin.egoService().items();

        // 1) 다이아 방어구 확인
        int baseSlot = findDiamondArmorSlot(player, slot);
        if (baseSlot < 0) {
            Msg.send(player, plugin, "armor-craft-need-armor", Map.of(
                    "slot", slot.label(), "set", set.displayName(), "item", pieceName));
            playDenySound(player);
            return new CraftOutcome(CraftStatus.NEED_DIAMOND_ARMOR, null, 0, 0, 0);
        }
        // 2) 에고 파편 확인
        int haveFrag = egoItems == null ? 0 : egoItems.countItem(player, EgoItemFactory.ITEM_FRAGMENT);
        if (egoItems == null || haveFrag < fragCost) {
            Msg.send(player, plugin, "armor-craft-need-fragment", Map.of(
                    "cost", String.valueOf(fragCost), "have", String.valueOf(haveFrag), "item", pieceName));
            playDenySound(player);
            return new CraftOutcome(CraftStatus.NEED_FRAGMENT, null, 0, 0, 0);
        }
        // 3) 보스 전용 재료 확인
        int haveMat = matCost <= 0 ? 0 : countBossMaterial(player, set.materialId());
        if (matCost > 0 && haveMat < matCost) {
            Msg.send(player, plugin, "armor-craft-need-material", Map.of(
                    "material", set.materialName(), "cost", String.valueOf(matCost),
                    "have", String.valueOf(haveMat), "item", pieceName));
            playDenySound(player);
            return new CraftOutcome(CraftStatus.NEED_MATERIAL, null, 0, 0, 0);
        }

        // 4) 새 전설 방어구 생성 + 인챈트 100% 승계 (소모 전에 만들어 실패 시 원본 보존)
        ItemStack diamond = player.getInventory().getItem(baseSlot);
        ItemStack result = items.create(set, slot);
        int copied = items.copyEnchantments(diamond, result);

        // 5) 재료 소모 — 다이아 방어구 1개 → 파편 → 보스 재료 (하나라도 실패하면 되돌림)
        if (diamond == null || diamond.getType().isAir()) {
            return new CraftOutcome(CraftStatus.NEED_DIAMOND_ARMOR, null, 0, 0, 0);
        }
        ItemStack diamondBackup = diamond.clone();
        if (diamond.getAmount() <= 1) {
            player.getInventory().setItem(baseSlot, null);
        } else {
            diamond.setAmount(diamond.getAmount() - 1);
            player.getInventory().setItem(baseSlot, diamond);
        }
        boolean fragOk = fragCost <= 0 || (egoItems != null && egoItems.consumeItem(player, EgoItemFactory.ITEM_FRAGMENT, fragCost));
        if (!fragOk) {
            restoreStack(player, baseSlot, diamondBackup);
            Msg.send(player, plugin, "armor-craft-need-fragment", Map.of(
                    "cost", String.valueOf(fragCost), "have", String.valueOf(haveFrag), "item", pieceName));
            return new CraftOutcome(CraftStatus.NEED_FRAGMENT, null, 0, 0, 0);
        }
        boolean matOk = matCost <= 0 || consumeBossMaterial(player, set.materialId(), matCost);
        if (!matOk) {
            restoreStack(player, baseSlot, diamondBackup);
            if (fragCost > 0 && egoItems != null) {
                giveStacks(player, egoItems, EgoItemFactory.ITEM_FRAGMENT, fragCost);
            }
            Msg.send(player, plugin, "armor-craft-need-material", Map.of(
                    "material", set.materialName(), "cost", String.valueOf(matCost),
                    "have", String.valueOf(haveMat), "item", pieceName));
            return new CraftOutcome(CraftStatus.NEED_MATERIAL, null, 0, 0, 0);
        }

        // 6) 지급 + 안내
        if (plugin.egoService() != null) {
            plugin.egoService().giveToPlayer(player, List.of(result));
        } else {
            player.getInventory().addItem(result);
        }
        Msg.send(player, plugin, "armor-craft-success", Map.of(
                "item", pieceName, "set", set.displayName(), "slot", slot.label(),
                "enchants", String.valueOf(copied),
                "fragment_cost", String.valueOf(fragCost), "material_cost", String.valueOf(matCost)));
        playCraftSound(player, set);
        return new CraftOutcome(CraftStatus.SUCCESS, result, copied, fragCost, matCost);
    }

    private static void restoreStack(Player player, int slot, ItemStack stack) {
        if (stack == null) {
            return;
        }
        if (player.getInventory().getItem(slot) == null || player.getInventory().getItem(slot).getType().isAir()) {
            player.getInventory().setItem(slot, stack);
        } else {
            player.getInventory().addItem(stack);
        }
    }

    private void giveStacks(Player player, EgoItemFactory egoItems, String itemType, int amount) {
        ItemStack one = egoItems.createItem(itemType, amount);
        player.getInventory().addItem(one);
    }

    private static void playDenySound(Player player) {
        try {
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.7f, 0.7f);
        } catch (RuntimeException ignored) {
            // 무시
        }
    }

    private static void playCraftSound(Player player, LegendaryArmorSet set) {
        try {
            player.playSound(player.getLocation(), Sound.BLOCK_ANVIL_USE, 1.0f, 1.15f);
            switch (set) {
                case FLAME -> player.playSound(player.getLocation(), Sound.ITEM_FIRECHARGE_USE, 0.8f, 1.1f);
                case EARTH -> player.playSound(player.getLocation(), Sound.ENTITY_IRON_GOLEM_HURT, 0.7f, 0.6f);
                case STORM -> player.playSound(player.getLocation(), Sound.ENTITY_LIGHTNING_BOLT_IMPACT, 0.6f, 1.3f);
                case FROST -> player.playSound(player.getLocation(), Sound.BLOCK_POWDER_SNOW_PLACE, 0.9f, 1.2f);
            }
        } catch (RuntimeException ignored) {
            // 무시
        }
    }

    /** 색 없는 세트 이름 소문자 정규화 (GUI/명령어 보조). */
    public static String normalizeSetId(String raw) {
        LegendaryArmorSet set = LegendaryArmorSet.resolveAlias(raw);
        return set == null ? null : set.id();
    }

    /** 슬롯 텍스트(정규화). */
    public static String normalizeSlotId(String raw) {
        ArmorSlot slot = ArmorSlot.resolveAlias(raw);
        return slot == null ? null : slot.id().toLowerCase(Locale.ROOT);
    }
}
