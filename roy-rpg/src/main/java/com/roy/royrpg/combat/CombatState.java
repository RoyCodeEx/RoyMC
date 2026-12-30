package com.roy.royrpg.combat;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Shared transient combat state: skill damage markers, armed skill windows, cooldown gates. */
public final class CombatState {
    public enum SkillSource {
        SWORD_SLASH("sword_slash"), SWORD_DASH("sword_dash"),
        AXE_CRUSH("axe_crush"), AXE_QUAKE("axe_quake"),
        BOW_PIERCE("bow_pierce"), SPEAR_BIND("spear_bind"), SPEAR_WHIRL("spear_whirl"),
        FLAME_BLAST("flame_blast"), LANDING_SHOCKWAVE("landing_shockwave"),
        FLAME_PATH("flame_path"), FLAME_WHIRLWIND("flame_whirlwind"),
        CHAIN_LIGHTNING("chain_lightning"), THUNDER_STRIKE("thunder_strike"),
        FROST_BURST("frost_burst"), FROST_FIELD("frost_field"),
        SHOCKWAVE("shockwave"), CHEONBUNG("cheonbung"), JINCHEON_SWEEP("jincheon_sweep"),
        CORROSIVE_SLASH("corrosive_slash");

        private final String id;

        SkillSource(String id) {
            this.id = id;
        }

        public String id() {
            return id;
        }
    }

    private static final ThreadLocal<SkillSource> CURRENT_SKILL = new ThreadLocal<>();
    private static final ThreadLocal<Boolean> ARMOR_IGNORE = new ThreadLocal<>();

    private final Map<UUID, Long> pierceArmedUntil = new ConcurrentHashMap<>();
    private final Map<UUID, Long> bindArmedUntil = new ConcurrentHashMap<>();
    private final Map<UUID, Long> lastHitAt = new ConcurrentHashMap<>();
    private final Map<String, Long> gates = new ConcurrentHashMap<>();

    // --- skill damage thread-local context ---
    public static void enterSkill(SkillSource source, boolean armorIgnore) {
        CURRENT_SKILL.set(source);
        if (armorIgnore) {
            ARMOR_IGNORE.set(Boolean.TRUE);
        }
    }

    public static SkillSource currentSkill() {
        return CURRENT_SKILL.get();
    }

    public static boolean armorIgnoreActive() {
        return Boolean.TRUE.equals(ARMOR_IGNORE.get());
    }

    public static void exitSkill() {
        CURRENT_SKILL.remove();
        ARMOR_IGNORE.remove();
    }

    // --- armed skills ---
    public void armPierce(UUID playerId, long millis) {
        pierceArmedUntil.put(playerId, System.currentTimeMillis() + millis);
    }

    public boolean consumePierce(UUID playerId) {
        Long until = pierceArmedUntil.remove(playerId);
        return until != null && until >= System.currentTimeMillis();
    }

    public void armBind(UUID playerId, long millis) {
        bindArmedUntil.put(playerId, System.currentTimeMillis() + millis);
    }

    public boolean consumeBind(UUID playerId) {
        Long until = bindArmedUntil.remove(playerId);
        return until != null && until >= System.currentTimeMillis();
    }

    // --- hit timestamps (speed enchant combat lock) ---
    public void markHit(UUID playerId) {
        lastHitAt.put(playerId, System.currentTimeMillis());
    }

    public long lastHitAt(UUID playerId) {
        return lastHitAt.getOrDefault(playerId, 0L);
    }

    // --- generic internal cooldown gates ---
    /** Returns true and records now if the gate is not cooling. */
    public boolean tryGate(String key, long cooldownMillis) {
        long now = System.currentTimeMillis();
        Long last = gates.get(key);
        if (last != null && now - last < cooldownMillis) {
            return false;
        }
        gates.put(key, now);
        return true;
    }

    public long gateRemaining(String key, long cooldownMillis) {
        Long last = gates.get(key);
        if (last == null) {
            return 0L;
        }
        return Math.max(0L, cooldownMillis - (System.currentTimeMillis() - last));
    }

    public void clearPlayer(UUID playerId) {
        pierceArmedUntil.remove(playerId);
        bindArmedUntil.remove(playerId);
        lastHitAt.remove(playerId);
    }
}
