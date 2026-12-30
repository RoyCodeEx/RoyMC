package com.roy.royrpg.skill;

import com.roy.royrpg.RoyRPGPlugin;
import com.roy.royrpg.config.RpgConfig;
import com.roy.royrpg.skill.SkillService.SkillSlot;
import com.roy.royrpg.util.Msg;
import com.roy.royrpg.weapon.WeaponCategory;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

/**
 * 0.2.0 스킬 HUD: 무기를 들고 있을 때만 액션바(핫바 위)에 현재 선택 스킬명과 준비/쿨타임 상태를 표시합니다.
 * - refresh-ticks마다 갱신, 무기가 아닌 아이템으로 바꾸면 1회 비웁니다.
 * - 다른 actionbar 메시지(Msg.actionBar*)를 보낸 직후에는 message-hold-ticks 동안 HUD가 덮어쓰지 않습니다.
 * - actionbar-enabled: false면 HUD를 표시하지 않고 무기 해제 시 기존 표시만 정리합니다.
 */
public final class SkillHudService {
    private final RoyRPGPlugin plugin;
    private final Map<UUID, Long> holdUntil = new HashMap<>();
    private final Set<UUID> shown = new HashSet<>();
    private BukkitTask task;

    public SkillHudService(RoyRPGPlugin plugin) {
        this.plugin = plugin;
    }

    public void start() {
        restartTask();
    }

    public void restartTask() {
        if (task != null) {
            task.cancel();
            task = null;
        }
        long interval = Math.max(2, plugin.rpgConfig().skillHudRefreshTicks());
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, interval, interval);
    }

    public void stop() {
        if (task != null) {
            task.cancel();
            task = null;
        }
        holdUntil.clear();
        shown.clear();
    }

    /** 다른 actionbar 메시지를 내보낸 직후 HUD 갱신을 잠시 보류시킵니다. */
    public void hold(Player player) {
        if (player == null) {
            return;
        }
        long ticks = plugin.rpgConfig().skillHudMessageHoldTicks();
        if (ticks <= 0) {
            return;
        }
        holdUntil.put(player.getUniqueId(), System.currentTimeMillis() + ticks * 50L);
    }

    public boolean isHolding(Player player) {
        if (player == null) {
            return false;
        }
        UUID id = player.getUniqueId();
        Long until = holdUntil.get(id);
        if (until == null) {
            return false;
        }
        if (until <= System.currentTimeMillis()) {
            holdUntil.remove(id);
            return false;
        }
        return true;
    }

    public void clearPlayer(UUID playerId) {
        holdUntil.remove(playerId);
        shown.remove(playerId);
    }

    /** 즉시 1회 HUD를 갱신합니다(보류 중이어도 강제로 표시). */
    public void refreshNow(Player player) {
        if (player == null || !player.isOnline()) {
            return;
        }
        render(player);
    }

    public void tick() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (!player.isOnline() || isHolding(player)) {
                continue;
            }
            render(player);
        }
    }

    private void render(Player player) {
        UUID id = player.getUniqueId();
        if (!plugin.rpgConfig().skillHudActionbarEnabled() || player.isDead()) {
            clearShown(player, id);
            return;
        }
        WeaponCategory category = plugin.skills().mainWeaponCategory(player);
        if (category == null) {
            clearShown(player, id);
            return;
        }
        String raw = buildHudMiniMessage(player, category);
        if (raw == null || raw.isBlank()) {
            clearShown(player, id);
            return;
        }
        raw = appendGodEaterGauge(player, raw);
        shown.add(id);
        player.sendActionBar(Msg.parse(raw, Map.of()));
    }

    private void clearShown(Player player, UUID id) {
        if (shown.remove(id)) {
            player.sendActionBar(Component.empty());
        }
    }

    public Component buildHud(Player player, WeaponCategory category) {
        String raw = buildHudMiniMessage(player, category);
        if (raw == null) {
            return null;
        }
        return Msg.parse(appendGodEaterGauge(player, raw), Map.of());
    }

    /**
     * 0.12.0: 갓이터를 들고 있으면 액션바 HUD 끝에 포식 게이지(현재 누적 / 상한)를 붙입니다.
     * 예: {@code ✦ 스킬 모드 ON · ... | 포식 게이지: 8.5 / 20.0} (messages.ego-god-eater-gauge)
     */
    private String appendGodEaterGauge(Player player, String raw) {
        if (raw == null || raw.isBlank() || player == null || plugin.egoService() == null) {
            return raw;
        }
        org.bukkit.inventory.ItemStack hand = player.getInventory() == null
                ? null : player.getInventory().getItemInMainHand();
        if (!plugin.egoService().items().isEgoWeapon(hand, RpgConfig.EGO_GOD_EATER)) {
            return raw;
        }
        double max = Math.max(0.1, plugin.rpgConfig().egoSkillDouble(RpgConfig.EGO_GOD_EATER,
                RpgConfig.EGO_SKILL_DEVOUR, "max-stored-heal", 20.0));
        double stored = Math.min(max, plugin.egoService().items().devourStored(hand));
        String template = plugin.getConfig().getString("messages.ego-god-eater-gauge",
                "<dark_gray> | </dark_gray><dark_purple>포식 게이지: <white>{stored} / {max}</white></dark_purple>");
        String gauge = template
                .replace("{stored}", String.format(java.util.Locale.ROOT, "%.1f", stored))
                .replace("{max}", String.format(java.util.Locale.ROOT, "%.1f", max));
        return raw + gauge;
    }

    /** 테스트·문서용: 현재 HUD의 MiniMessage 원문을 계산합니다. 무기 계열이 null이면 null. */
    public String buildHudMiniMessage(Player player, WeaponCategory category) {
        if (player == null || category == null) {
            return null;
        }
        RpgConfig cfg = plugin.rpgConfig();
        if (cfg.skillInputMode() == SkillInputMode.F_CHAIN) {
            return buildChainHud(player, category, cfg);
        }
        UUID id = player.getUniqueId();
        SkillSlot slot = plugin.skillSelection().effectiveSlot(player, category);
        String skillId = SkillService.skillId(category, slot);
        String skillName = SkillService.skillDisplayName(skillId);
        int level = plugin.weaponProficiency().level(id, category);
        int unlockSelected = cfg.skillUnlockLevel(slot.index() + 1);
        // 0.12.2: 에고 무기를 들고 있으면 direct 모드 HUD도 그 무기의 스킬 이름·쿨타임을 표시합니다.
        com.roy.royrpg.ego.EgoWeapon egoDef = heldEgoWeapon(player, cfg);
        boolean egoHeld = egoDef != null;
        if (egoHeld) {
            String firstKey = egoDef.skillFirst();
            String secondKey = egoDef.skillSecond();
            String selectedKey = slot == SkillSlot.FIRST ? firstKey : secondKey;
            String otherKey = slot == SkillSlot.FIRST ? secondKey : firstKey;
            skillId = selectedKey;
            skillName = plugin.egoService().items().skillDisplayName(selectedKey);
            String otherNameEgo = plugin.egoService().items().skillDisplayName(otherKey);
            boolean cooling = plugin.skillCooldowns().isCooling(player, selectedKey);
            Map<String, String> phEgo = new HashMap<>();
            phEgo.put("skill", skillName);
            phEgo.put("other", otherNameEgo);
            phEgo.put("category", category.displayName());
            phEgo.put("slot", String.valueOf(slot.index() + 1));
            phEgo.put("other_slot", String.valueOf((slot == SkillSlot.FIRST ? SkillSlot.SECOND : SkillSlot.FIRST).index() + 1));
            phEgo.put("seconds", String.format("%.1f", plugin.skillCooldowns().remainingSeconds(player, selectedKey)));
            phEgo.put("key", cfg.skillSwitchPreset(category).displayName());
            phEgo.put("level", String.valueOf(level));
            phEgo.put("unlock", String.valueOf(unlockSelected));
            phEgo.put("key_first", "[좌]");
            phEgo.put("key_second", egoDef.isBow() ? "[Shift+좌]" : "[우]");
            return fill(applyBowKeyLabels(cooling ? cfg.skillHudFormatCooldown() : cfg.skillHudFormatReady(), egoDef.isBow()), phEgo);
        }

        if (!player.isOp() && level < unlockSelected) {
            return fill(cfg.skillHudFormatLocked(), Map.of(
                    "category", category.displayName(),
                    "skill", skillName,
                    "level", String.valueOf(level),
                    "unlock", String.valueOf(unlockSelected),
                    "slot", String.valueOf(slot.index() + 1)));
        }

        SkillSlot otherSlot = slot == SkillSlot.FIRST ? SkillSlot.SECOND : SkillSlot.FIRST;
        String otherName = SkillService.skillDisplayName(SkillService.skillId(category, otherSlot));
        int otherUnlock = cfg.skillUnlockLevel(otherSlot.index() + 1);
        String otherDisplay = player.isOp() || level >= otherUnlock ? otherName : otherName + " Lv." + otherUnlock;
        boolean cooling = plugin.skillCooldowns().isCooling(player, skillId);
        Map<String, String> ph = new HashMap<>();
        ph.put("skill", skillName);
        ph.put("other", otherDisplay);
        ph.put("category", category.displayName());
        ph.put("slot", String.valueOf(slot.index() + 1));
        ph.put("other_slot", String.valueOf(otherSlot.index() + 1));
        ph.put("seconds", String.format("%.1f", plugin.skillCooldowns().remainingSeconds(player, skillId)));
        ph.put("key", cfg.skillSwitchPreset(category).displayName());
        ph.put("level", String.valueOf(level));
        ph.put("unlock", String.valueOf(unlockSelected));
        return fill(cooling ? cfg.skillHudFormatCooldown() : cfg.skillHudFormatReady(), ph);
    }

    /**
     * 0.2.1 F 커맨드 체인 HUD.
     * OFF → {@code ✦ 스킬 모드 OFF · Shift+F 2번으로 켜기}
     * ON → {@code ✦ 스킬 모드 ON · [F] 선택 | 검기 / 발도}
     * 대기 중 → {@code ▶ [F] 검기 · [좌] 발도 · [우] — (2.0초)} (쿨타임·미해금 표시 포함)
     */
    private String buildChainHud(Player player, WeaponCategory category, RpgConfig cfg) {
        UUID id = player.getUniqueId();
        Map<String, String> ph = new HashMap<>();
        ph.put("category", category.displayName());
        com.roy.royrpg.ego.EgoWeapon egoDef = heldEgoWeapon(player, cfg);
        boolean bow = egoDef != null && egoDef.isBow();
        ph.put("key_first", "[좌]");
        ph.put("key_second", bow ? "[Shift+좌]" : "[우]");
        if (!plugin.skillChain().isEnabled(id)) {
            return fill(cfg.fChainFormatOff(), ph);
        }
        int level = plugin.weaponProficiency().level(id, category);
        ph.put("first", chainSkillLabel(player, category, SkillSlot.FIRST, level));
        ph.put("second", chainSkillLabel(player, category, SkillSlot.SECOND, level));
        ph.put("third", "—");
        ph.put("level", String.valueOf(level));
        ph.put("unlock1", String.valueOf(cfg.skillUnlockLevel(1)));
        ph.put("unlock2", String.valueOf(cfg.skillUnlockLevel(2)));
        long now = System.currentTimeMillis();
        if (plugin.skillChain().isArmed(id, now)) {
            long remaining = plugin.skillChain().armedRemainingMillis(player, now);
            ph.put("seconds", String.format("%.1f", Math.max(0.0, remaining / 1000.0)));
            return fill(applyBowKeyLabels(cfg.fChainFormatArmed(), bow), ph);
        }
        ph.put("seconds", String.format("%.1f", cfg.fChainWindowMillis() / 1000.0));
        return fill(applyBowKeyLabels(cfg.fChainFormatOn(), bow), ph);
    }

    /**
     * 0.12.2: 빙월궁은 우클릭 스킬이 없고 2번 스킬이 {@code Shift+좌클릭}이므로,
     * HUD·안내 문구의 {@code [우]} / {@code 우클릭} 표기를 구식 템플릿에서도 정확히 바로잡습니다.
     * (새 기본 템플릿은 {@code {key_first}}/{@code {key_second}} 자리표시자를 씁니다)
     */
    public static String applyBowKeyLabels(String template, boolean bow) {
        if (template == null || !bow) {
            return template;
        }
        return template.replace("[우]", "[Shift+좌]").replace("우클릭", "Shift+좌클릭");
    }

    /** 0.12.2: 주손에 든 에고 무기(활성 상태)의 정의, 없으면 null. */
    private com.roy.royrpg.ego.EgoWeapon heldEgoWeapon(Player player, RpgConfig cfg) {
        if (player == null || plugin.egoService() == null || player.getInventory() == null) {
            return null;
        }
        org.bukkit.inventory.ItemStack hand = player.getInventory().getItemInMainHand();
        if (!plugin.egoService().items().isEgoWeapon(hand)) {
            return null;
        }
        String egoId = plugin.egoService().items().egoId(hand);
        if (egoId == null || !cfg.egoWeaponEnabled(egoId)) {
            return null;
        }
        return com.roy.royrpg.ego.EgoWeapon.byId(egoId);
    }

    /** 대기 HUD용 스킬 이름. 미해금이면 {@code 이름 Lv.N}, 쿨타임 중이면 {@code 이름 (3.2초)}. */
    private String chainSkillLabel(Player player, WeaponCategory category, SkillSlot slot, int level) {
        // 0.10.0 → 0.12.0: 에고 무기를 들면 HUD에도 그 무기의 스킬 이름·쿨타임을 표시합니다.
        if (plugin.egoService() != null) {
            org.bukkit.inventory.ItemStack hand = player.getInventory().getItemInMainHand();
            String egoId = plugin.egoService().items().isEgoSword(hand) ? plugin.egoService().items().egoId(hand) : null;
            if (egoId != null && plugin.rpgConfig().egoWeaponEnabled(egoId)) {
                com.roy.royrpg.ego.EgoWeapon def = com.roy.royrpg.ego.EgoWeapon.byId(egoId);
                String key = slot == SkillSlot.FIRST ? def.skillFirst() : def.skillSecond();
                String egoName = plugin.egoService().items().skillDisplayName(key);
                if (plugin.skillCooldowns().isCooling(player, key)) {
                    return egoName + " (" + String.format("%.1f", plugin.skillCooldowns().remainingSeconds(player, key)) + "초)";
                }
                return egoName;
            }
        }
        String skillId = SkillService.skillId(category, slot);
        String name = SkillService.skillDisplayName(skillId);
        int unlock = plugin.rpgConfig().skillUnlockLevel(slot.index() + 1);
        // 0.10.2: OP는 레벨이 낮아도 스킬 이름만 표시합니다(실제 발동 허용과 일치).
        if (!player.isOp() && level < unlock) {
            return name + " Lv." + unlock;
        }
        if (plugin.skillCooldowns().isCooling(player, skillId)) {
            return name + " (" + String.format("%.1f", plugin.skillCooldowns().remainingSeconds(player, skillId)) + "초)";
        }
        return name;
    }

    private static String fill(String template, Map<String, String> placeholders) {
        String out = template == null ? "" : template;
        for (Map.Entry<String, String> entry : placeholders.entrySet()) {
            out = out.replace("{" + entry.getKey() + "}", entry.getValue() == null ? "" : entry.getValue());
        }
        return out;
    }
}
