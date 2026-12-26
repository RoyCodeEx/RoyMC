package com.roy.royrpg.enchants;

import com.roy.royrpg.RoyRPGPlugin;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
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

/** 방어구 인챈트 4종(야간 투시·생명력·도약·신속)의 상시 패시브 처리. */
public final class ArmorEnchantTask {
    private final RoyRPGPlugin plugin;
    private final NamespacedKey healthKey;
    private final NamespacedKey jumpKey;
    private final NamespacedKey speedKey;
    private BukkitTask task;

    public ArmorEnchantTask(RoyRPGPlugin plugin) {
        this.plugin = plugin;
        this.healthKey = plugin.key("armor_health");
        this.jumpKey = plugin.key("armor_jump");
        this.speedKey = plugin.key("armor_speed");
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
        EnchantBookService books = plugin.enchantBooks();
        double healthBonus = plugin.rpgConfig().enchantDouble("health", "bonus-max-health", 4.0);
        double jumpBonus = plugin.rpgConfig().enchantDouble("jump", "bonus-jump-strength", 0.05);
        double speedPercent = plugin.rpgConfig().enchantDouble("speed", "bonus-percent", 0.08);
        double combatLockMillis = plugin.rpgConfig().enchantDouble("speed", "combat-lock-seconds", 5.0) * 1000.0;
        int lightThreshold = plugin.rpgConfig().enchantInt("night-vision", "light-threshold", 7);
        int nightRefresh = plugin.rpgConfig().enchantInt("night-vision", "refresh-ticks", 100);
        for (Player player : Bukkit.getOnlinePlayers()) {
            EntityEquipment equipment = player.getEquipment();
            if (equipment == null) {
                continue;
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
