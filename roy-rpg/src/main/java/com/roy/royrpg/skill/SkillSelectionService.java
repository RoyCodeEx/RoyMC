package com.roy.royrpg.skill;

import com.roy.royrpg.RoyRPGPlugin;
import com.roy.royrpg.skill.SkillService.SkillSlot;
import com.roy.royrpg.util.Msg;
import com.roy.royrpg.weapon.WeaponCategory;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Player;

/**
 * 0.2.0 플레이어별·무기군별 현재 선택 스킬 슬롯(1/2) 상태.
 * - 기본값은 FIRST, Shift+우클릭(또는 설정한 switch 프리셋)·/royrpg swap으로 FIRST ↔ SECOND 전환.
 * - 전환 대상 스킬이 아직 해금되지 않았으면 안내 메시지·실패음만 주고 선택은 유지합니다.
 * - 퇴장 시 맵에서 정리합니다(재접속하면 FIRST로 시작).
 */
public final class SkillSelectionService {
    public enum SwitchResult {
        /** 전환 성공 */
        SWITCHED,
        /** 대상 스킬 미해금 → 선택 유지 */
        SWITCH_LOCKED,
        /** 손에 스킬 무기가 없음 */
        NO_WEAPON,
        /** 짧은 간격의 중복 입력 */
        DEBOUNCED
    }

    private final RoyRPGPlugin plugin;
    private final Map<UUID, EnumMap<WeaponCategory, SkillSlot>> selection = new HashMap<>();
    private final Map<UUID, Long> lastSwitchNanos = new HashMap<>();

    public SkillSelectionService(RoyRPGPlugin plugin) {
        this.plugin = plugin;
    }

    public SkillSlot selected(UUID playerId, WeaponCategory category) {
        EnumMap<WeaponCategory, SkillSlot> map = selection.get(playerId);
        if (map == null || category == null) {
            return SkillSlot.FIRST;
        }
        SkillSlot slot = map.get(category);
        return slot == null ? SkillSlot.FIRST : slot;
    }

    /**
     * 실제로 유효한 선택 슬롯. 관리자 명령으로 레벨이 내려가 SECOND가 잠긴 상태면 FIRST로 되돌립니다.
     */
    public SkillSlot effectiveSlot(Player player, WeaponCategory category) {
        UUID id = player.getUniqueId();
        SkillSlot slot = selected(id, category);
        if (slot == SkillSlot.SECOND) {
            int level = plugin.weaponProficiency().level(id, category);
            // 0.10.2: OP는 숙련도 레벨과 무관하게 2번 스킬 선택을 유지합니다.
            if (!player.isOp() && level < plugin.rpgConfig().skillUnlockLevel(2)) {
                setSelected(id, category, SkillSlot.FIRST);
                return SkillSlot.FIRST;
            }
        }
        return slot;
    }

    public void setSelected(UUID playerId, WeaponCategory category, SkillSlot slot) {
        if (playerId == null || category == null || slot == null) {
            return;
        }
        selection.computeIfAbsent(playerId, key -> new EnumMap<>(WeaponCategory.class)).put(category, slot);
    }

    public SwitchResult toggle(Player player) {
        if (player == null) {
            return SwitchResult.NO_WEAPON;
        }
        WeaponCategory category = plugin.skills().mainWeaponCategory(player);
        if (category == null) {
            return SwitchResult.NO_WEAPON;
        }
        UUID id = player.getUniqueId();
        long now = System.nanoTime();
        Long last = lastSwitchNanos.get(id);
        long debounceNanos = Math.max(0L, plugin.rpgConfig().skillSwitchDebounceMillis()) * 1_000_000L;
        if (last != null && now - last < debounceNanos) {
            return SwitchResult.DEBOUNCED;
        }
        lastSwitchNanos.put(id, now);

        SkillSlot current = effectiveSlot(player, category);
        SkillSlot target = current == SkillSlot.FIRST ? SkillSlot.SECOND : SkillSlot.FIRST;
        int level = plugin.weaponProficiency().level(id, category);
        int unlock = plugin.rpgConfig().skillUnlockLevel(target.index() + 1);
        String targetSkill = SkillService.skillDisplayName(SkillService.skillId(category, target));

        if (!player.isOp() && level < unlock) {
            Msg.actionBar(player, plugin, "skill-locked", Map.of(
                    "skill", targetSkill,
                    "category", category.displayName(),
                    "level", String.valueOf(unlock),
                    "current", String.valueOf(level)));
            if (plugin.rpgConfig().skillSwitchSound()) {
                player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.7f, 0.6f);
            }
            return SwitchResult.SWITCH_LOCKED;
        }

        setSelected(id, category, target);
        Msg.actionBar(player, plugin, "skill-switched", Map.of(
                "skill", targetSkill,
                "category", category.displayName(),
                "slot", String.valueOf(target.index() + 1),
                "total", "2"));
        if (plugin.rpgConfig().skillSwitchSound()) {
            player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.6f,
                    target == SkillSlot.SECOND ? 1.25f : 0.95f);
        }
        if (plugin.rpgConfig().skillSwitchParticle()) {
            SkillEffects.safe(player.getWorld(), Particle.ENCHANT,
                    player.getLocation().add(0, 1.0, 0), 8, 0.35, 0.4, 0.35, 0.02);
        }
        return SwitchResult.SWITCHED;
    }

    public void clearPlayer(UUID playerId) {
        selection.remove(playerId);
        lastSwitchNanos.remove(playerId);
    }
}
