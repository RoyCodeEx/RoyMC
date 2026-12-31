package com.roy.royrpg.special;

import com.roy.royrpg.RoyRPGPlugin;
import com.roy.royrpg.util.Msg;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.ScoreboardManager;
import org.bukkit.scoreboard.Team;

/**
 * RoyRPG 0.14.3 — 정예(ELITE) 몹 외형 서비스.
 *
 * <ul>
 *   <li><b>전용 투구</b>: {@code roymc:elite_crest}(리소스팩 v2.5.0) item_model 을 머리 슬롯에 장착.
 *       {@code attribute_modifiers} 를 비워 스탯 변동 0 · {@code setDropChance(HEAD, 0.0f)} + PDC {@code roymc:elite_equip} 이중 제거로
 *       <b>사망 시 장비 드랍 0% 절대 보장</b>.</li>
 *   <li><b>GOLD 발광</b>: 메인 스코어보드의 전용 팀 <b>{@code royrpg_elite_gold}</b>({@code NamedTextColor.GOLD})에 엔티티 UUID 를 등록하고
 *       {@code setGlowing(true)} — 보스의 RED 발광과 색으로 한눈에 구분됩니다.</li>
 *   <li>사망 · 제거 · 서버 종료 시 팀 엔트리를 100% 제거합니다.</li>
 * </ul>
 */
public final class EliteVisualService {
    /** 정예 발광 팀 이름 접두사 — GOLD → {@code royrpg_elite_gold}. */
    public static final String TEAM_PREFIX = "royrpg_elite_";
    public static final String DEFAULT_TEAM_GOLD = "royrpg_elite_gold";
    /** 정예 전용 장비 표식 PDC (RoyMob 보스 장비 roymc:mob_equip 와 별도). */
    public static final NamespacedKey PDC_ELITE_EQUIP = new NamespacedKey("roymc", "elite_equip");
    public static final String EQUIP_TAG = "elite_crest";
    public static final String DEFAULT_HELM_MODEL = "roymc:elite_crest";

    private final RoyRPGPlugin plugin;
    /** 엔티티 UUID → 발광 팀 이름 (정리 100% 보장용). */
    private final Map<UUID, String> glowTeams = new LinkedHashMap<>();

    public EliteVisualService(RoyRPGPlugin plugin) {
        this.plugin = plugin;
    }

    /** 색 이름(RED · GOLD…) → 정예 전용 팀 이름 (GOLD → royrpg_elite_gold). */
    public static String teamNameForColor(String colorName) {
        String key = colorName == null || colorName.isBlank() ? "gold" : colorName.trim().toLowerCase(Locale.ROOT);
        return TEAM_PREFIX + key;
    }

    /** 정예 1마리 외형 적용(ELITE 승격 직후 호출) — 전용 투구 장착 + GOLD 발광. */
    public void apply(LivingEntity entity) {
        if (entity == null) {
            return;
        }
        var cfg = plugin.rpgConfig();
        if (!cfg.specialEliteVisualEnabled()) {
            return;
        }
        if (cfg.specialEliteVisualGlowing()) {
            try {
                applyGlow(entity);
            } catch (RuntimeException ex) {
                plugin.getLogger().warning("정예 발광 적용 실패: " + entity.getType() + " — " + ex.getMessage());
            }
        }
        try {
            equipCrest(entity, cfg.specialEliteVisualHelmModel());
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("정예 투구 장착 실패: " + entity.getType() + " — " + ex.getMessage());
        }
    }

    /** 정예 전용 투구 1개 — base PAPER + item_model, attribute_modifiers 제거(스탯 변동 0), PDC roymc:elite_equip. */
    public ItemStack createCrest(String model) {
        ItemStack item = new ItemStack(Material.PAPER);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(Msg.parse("<bold>정예 서클릿</bold>", Map.of())
                    .decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE));
            try {
                meta.setEnchantmentGlintOverride(false);
            } catch (RuntimeException ignored) {
                // 무시
            }
            String m = model == null || model.isBlank() ? DEFAULT_HELM_MODEL : model.trim();
            NamespacedKey key = NamespacedKey.fromString(m);
            if (key != null) {
                meta.setItemModel(key);
            }
            try {
                meta.setAttributeModifiers(com.google.common.collect.ImmutableMultimap.of());
            } catch (RuntimeException ignored) {
                // 무시
            }
            meta.getPersistentDataContainer().set(PDC_ELITE_EQUIP, PersistentDataType.STRING, EQUIP_TAG);
            item.setItemMeta(meta);
        }
        return item;
    }

    private void equipCrest(LivingEntity entity, String model) {
        EntityEquipment eq;
        try {
            eq = entity.getEquipment();
        } catch (RuntimeException ex) {
            eq = null;
        }
        if (eq == null) {
            return;
        }
        eq.setItem(EquipmentSlot.HEAD, createCrest(model));
        eq.setDropChance(EquipmentSlot.HEAD, 0.0F);
    }

    private void applyGlow(LivingEntity entity) {
        Scoreboard board = mainScoreboard();
        if (board == null) {
            return;
        }
        NamedTextColor color = plugin.rpgConfig().specialEliteVisualGlowColor();
        String teamName = teamNameForColor(plugin.rpgConfig().specialEliteVisualGlowColorName());
        Team team = board.getTeam(teamName);
        if (team == null) {
            try {
                team = board.registerNewTeam(teamName);
            } catch (IllegalArgumentException already) {
                team = board.getTeam(teamName);
            }
        }
        if (team == null) {
            return;
        }
        if (!team.hasColor() || team.color().value() != color.value()) {
            team.color(color);
        }
        team.addEntry(entity.getUniqueId().toString());
        entity.setGlowing(true);
        glowTeams.put(entity.getUniqueId(), teamName);
    }

    /** 사망/제거/무효화 시 호출 — 팀 엔트리 100% 제거 + (살아 있으면) 발광 해제. */
    public void cleanup(UUID entityId) {
        if (entityId == null) {
            return;
        }
        String teamName = glowTeams.remove(entityId);
        if (teamName != null) {
            Scoreboard board = mainScoreboard();
            Team team = board == null ? null : board.getTeam(teamName);
            if (team != null) {
                try {
                    team.removeEntry(entityId.toString());
                } catch (RuntimeException ignored) {
                    // 무시
                }
            }
        }
        try {
            Entity e = Bukkit.getEntity(entityId);
            if (e instanceof LivingEntity le && le.isValid() && !le.isDead()) {
                le.setGlowing(false);
            }
        } catch (RuntimeException ignored) {
            // 무시
        }
    }

    /** 서버 종료 — 모든 정예 발광 팀 엔트리 제거 + 빈 정예 팀 해제. */
    public void cleanupAll() {
        for (UUID id : new ArrayList<>(glowTeams.keySet())) {
            cleanup(id);
        }
        glowTeams.clear();
        unregisterEmptyTeams();
    }

    /** 플러그인 기동 시 이전 실행(크래시 포함)에서 남은 {@code royrpg_elite_*} 발광 팀 엔트리를 청소합니다. */
    public void cleanupStale() {
        Scoreboard board = mainScoreboard();
        if (board == null) {
            return;
        }
        for (Team team : new ArrayList<>(board.getTeams())) {
            if (!team.getName().startsWith(TEAM_PREFIX)) {
                continue;
            }
            for (String entry : new ArrayList<>(team.getEntries())) {
                try {
                    team.removeEntry(entry);
                } catch (RuntimeException ignored) {
                    // 무시
                }
            }
        }
        unregisterEmptyTeams();
    }

    private void unregisterEmptyTeams() {
        Scoreboard board = mainScoreboard();
        if (board == null) {
            return;
        }
        for (Team team : new ArrayList<>(board.getTeams())) {
            if (team.getName().startsWith(TEAM_PREFIX) && team.getSize() == 0) {
                try {
                    team.unregister();
                } catch (RuntimeException ignored) {
                    // 무시
                }
            }
        }
    }

    private static Scoreboard mainScoreboard() {
        try {
            ScoreboardManager manager = Bukkit.getScoreboardManager();
            return manager == null ? null : manager.getMainScoreboard();
        } catch (RuntimeException ex) {
            return null;
        }
    }

    /** 아이템이 정예 전용 장비(PDC {@code roymc:elite_equip})인지 — 사망 드랍 목록 이중 제거용. */
    public static boolean isEliteEquipment(ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) {
            return false;
        }
        try {
            ItemMeta meta = item.getItemMeta();
            if (meta == null) {
                return false;
            }
            return meta.getPersistentDataContainer().has(PDC_ELITE_EQUIP, PersistentDataType.STRING);
        } catch (RuntimeException ex) {
            return false;
        }
    }

    // ------------------------------------------------------------------
    // 진단·테스트용
    // ------------------------------------------------------------------

    public boolean isGlowing(UUID entityId) {
        if (entityId == null || !glowTeams.containsKey(entityId)) {
            return false;
        }
        Entity e = Bukkit.getEntity(entityId);
        return e instanceof LivingEntity le && le.isValid() && le.isGlowing();
    }

    public String glowTeamOf(UUID entityId) {
        return entityId == null ? null : glowTeams.get(entityId);
    }

    public int trackedGlowCount() {
        return glowTeams.size();
    }
}
