package com.roy.royrpg.enchants;

import com.roy.royrpg.RoyRPGPlugin;
import com.roy.royrpg.skill.SkillEffects;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;

/**
 * 방어구 인챈트의 상시 패시브 처리.
 * 1차: 야간 투시·생명력·도약·신속 / 0.3.0 2차: 보호막(30초마다 흡수 하트 2개 = +4 HP).
 * 2단 점프·착지 충격파·허기 절약은 이벤트 기반이라 {@link ArmorEnchantListener}, 경보는 {@link AlertService}가 담당합니다.
 */
public final class ArmorEnchantTask {
    private final RoyRPGPlugin plugin;
    private final NamespacedKey healthKey;
    private final NamespacedKey jumpKey;
    private final NamespacedKey speedKey;
    private final NamespacedKey absorptionKey;
    private BukkitTask task;

    public ArmorEnchantTask(RoyRPGPlugin plugin) {
        this.plugin = plugin;
        this.healthKey = plugin.key("armor_health");
        this.jumpKey = plugin.key("armor_jump");
        this.speedKey = plugin.key("armor_speed");
        this.absorptionKey = plugin.key("armor_barrier");
    }

    public void start() {
        stop();
        long interval = plugin.rpgConfig().enchantTaskIntervalTicks();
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
    }

    private void tick() {
        long now = System.currentTimeMillis();
        for (Player player : Bukkit.getOnlinePlayers()) {
            tickPlayer(player, now);
        }
    }

    /**
     * 한 플레이어에 대해 방어구 상시 인챈트(야간 투시·생명력·도약·신속·보호막)를 적용합니다.
     * (0.3.0: 보호막 — {@code Attribute.MAX_ABSORPTION} transient 모디파이어 + {@code setAbsorptionAmount},
     *  30초 쿨타임마다 흡수 하트 2개 = +4 HP를 다시 채웁니다.)
     */
    public void tickPlayer(Player player, long now) {
        if (player == null) {
            return;
        }
        EnchantBookService books = plugin.enchantBooks();
        double healthBonus = plugin.rpgConfig().enchantDouble("health", "bonus-max-health", 4.0);
        double jumpBonus = plugin.rpgConfig().enchantDouble("jump", "bonus-jump-strength", 0.05);
        double speedPercent = plugin.rpgConfig().enchantDouble("speed", "bonus-percent", 0.08);
        double combatLockMillis = plugin.rpgConfig().enchantDouble("speed", "combat-lock-seconds", 5.0) * 1000.0;
        int lightThreshold = plugin.rpgConfig().enchantInt("night-vision", "light-threshold", 7);
        int nightRefresh = plugin.rpgConfig().enchantInt("night-vision", "refresh-ticks", 100);
        EntityEquipment equipment = player.getEquipment();
        if (equipment == null) {
            return;
        }
        ItemStack helmet = equipment.getItem(EquipmentSlot.HEAD);
        ItemStack chest = equipment.getItem(EquipmentSlot.CHEST);
        ItemStack legs = equipment.getItem(EquipmentSlot.LEGS);
        ItemStack boots = equipment.getItem(EquipmentSlot.FEET);

        if (books.hasEnchant(helmet, SpecialEnchant.NIGHT_VISION)
                && player.getLocation().getBlock().getLightLevel() < lightThreshold) {
            player.addPotionEffect(new PotionEffect(PotionEffectType.NIGHT_VISION, nightRefresh, 0, true, false, false));
        }
        boolean hasHealth = books.hasEnchant(chest, SpecialEnchant.HEALTH);
        applyModifier(player, Attribute.MAX_HEALTH, healthKey, healthBonus,
                AttributeModifier.Operation.ADD_NUMBER, hasHealth);
        if (!hasHealth) {
            AttributeInstance max = player.getAttribute(Attribute.MAX_HEALTH);
            if (max != null && player.getHealth() > max.getValue()) {
                player.setHealth(max.getValue());
            }
        }
        applyModifier(player, Attribute.JUMP_STRENGTH, jumpKey, jumpBonus,
                AttributeModifier.Operation.ADD_NUMBER, books.hasEnchant(legs, SpecialEnchant.JUMP));
        boolean combatLocked = now - plugin.combatState().lastHitAt(player.getUniqueId()) < combatLockMillis;
        applyModifier(player, Attribute.MOVEMENT_SPEED, speedKey, speedPercent,
                AttributeModifier.Operation.ADD_SCALAR, books.hasEnchant(boots, SpecialEnchant.SPEED) && !combatLocked);

        // 0.3.0 보호막(흉갑): 30초 쿨타임마다 흡수 하트 2개(+4 HP) 부여
        boolean hasBarrier = books.hasEnchant(chest, SpecialEnchant.BARRIER);
        double barrierAmount = plugin.rpgConfig().enchantDouble("barrier", "absorption", 4.0);
        long barrierCooldown = (long) (Math.max(1.0, plugin.rpgConfig().enchantDouble("barrier", "cooldown-seconds", 30.0)) * 1000.0);
        applyModifier(player, Attribute.MAX_ABSORPTION, absorptionKey, barrierAmount,
                AttributeModifier.Operation.ADD_NUMBER, hasBarrier);
        if (hasBarrier) {
            if (player.getAbsorptionAmount() + 1e-6 < barrierAmount
                    && plugin.combatState().tryGate("barrier:" + player.getUniqueId(), barrierCooldown)) {
                applyBarrier(player, barrierAmount);
            }
        } else if (player.getAbsorptionAmount() > 0) {
            AttributeInstance maxAbs = player.getAttribute(Attribute.MAX_ABSORPTION);
            if (maxAbs != null && player.getAbsorptionAmount() > maxAbs.getValue()) {
                player.setAbsorptionAmount(Math.max(0.0, maxAbs.getValue()));
            }
        }
    }

    /** 보호막 흡수 부여 + 이펙트. 실패해도 게임플레이를 막지 않습니다. */
    private void applyBarrier(Player player, double amount) {
        try {
            player.setAbsorptionAmount(amount);
            Location at = player.getLocation().add(0, 1.1, 0);
            SkillEffects.safe(player.getWorld(), Particle.HEART, at, 4, 0.35, 0.35, 0.35, 0.02);
            SkillEffects.safe(player.getWorld(), Particle.END_ROD, at, 6, 0.3, 0.35, 0.3, 0.02);
            SkillEffects.dustRing(player.getWorld(), player.getLocation(), 0.8, 14, 0.4, Color.fromRGB(120, 220, 255), 0.9f);
            player.playSound(player.getLocation(), Sound.ITEM_ARMOR_EQUIP_TURTLE, 0.7f, 1.4f);
            player.playSound(player.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.8f, 1.7f);
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("보호막 적용 실패: " + ex.getMessage());
        }
    }

    private void applyModifier(Player player, Attribute attribute, NamespacedKey key, double amount,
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

    public void cleanup(Player player) {
        remove(player, Attribute.MAX_HEALTH, healthKey);
        remove(player, Attribute.JUMP_STRENGTH, jumpKey);
        remove(player, Attribute.MOVEMENT_SPEED, speedKey);
        remove(player, Attribute.MAX_ABSORPTION, absorptionKey);
    }

    private void remove(Player player, Attribute attribute, NamespacedKey key) {
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance != null && instance.getModifier(key) != null) {
            instance.removeModifier(key);
        }
    }

    public void cleanup(UUID playerId) {
        Player player = Bukkit.getPlayer(playerId);
        if (player != null) {
            cleanup(player);
        }
    }
}
