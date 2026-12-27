package com.roy.royrpg.party;

import com.roy.royrpg.RoyRPGPlugin;
import com.roy.royrpg.util.Msg;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.bukkit.entity.AreaEffectCloud;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;

/**
 * 0.6.0 파티 전투 이벤트.
 *
 * <ul>
 *   <li><b>팀킬 방지</b> — {@code party.friendly-fire: false}(기본)면 같은 파티원 사이의
 *       근접·투사체·스킬 피해를 취소합니다(공격자 액션바 안내, 1.5초 스팸 방지).</li>
 *   <li><b>1타 인정</b> — 몹을 때린 플레이어를 {@link PartyService#recordHit}에 기록합니다.
 *       처치 보상 분배는 몹 사망(EntityDeathEvent)에서 {@link PartyService#handleMobKill}이 처리합니다.</li>
 * </ul>
 */
public final class PartyListener implements Listener {
    private static final long NOTICE_COOLDOWN_MILLIS = 1500L;

    private final RoyRPGPlugin plugin;
    private final Map<UUID, Long> lastFriendlyNotice = new HashMap<>();

    public PartyListener(RoyRPGPlugin plugin) {
        this.plugin = plugin;
    }

    /** 투사체(화살·삼지창 등)나 스킬 피해의 실제 공격자 플레이어를 찾습니다. */
    public static Player attackerOf(Entity damager) {
        if (damager instanceof Player player) {
            return player;
        }
        if (damager instanceof Projectile projectile && projectile.getShooter() instanceof Player player) {
            return player;
        }
        if (damager instanceof AreaEffectCloud cloud && cloud.getSource() instanceof Player player) {
            return player;
        }
        return null;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onFriendlyFire(EntityDamageByEntityEvent event) {
        Player attacker = attackerOf(event.getDamager());
        if (attacker == null) {
            return;
        }
        if (!(event.getEntity() instanceof Player victim)) {
            return;
        }
        if (!plugin.partyService().shouldBlockFriendlyFire(attacker.getUniqueId(), victim.getUniqueId())) {
            return;
        }
        event.setCancelled(true);
        long now = System.currentTimeMillis();
        Long last = lastFriendlyNotice.get(attacker.getUniqueId());
        if (last == null || now - last >= NOTICE_COOLDOWN_MILLIS) {
            lastFriendlyNotice.put(attacker.getUniqueId(), now);
            Msg.actionBar(attacker, plugin, "party-friendly-fire-blocked", Map.of());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHitRecord(EntityDamageByEntityEvent event) {
        Player attacker = attackerOf(event.getDamager());
        if (attacker == null) {
            return;
        }
        Entity victim = event.getEntity();
        if (!(victim instanceof LivingEntity living) || victim instanceof Player) {
            return;
        }
        plugin.partyService().recordHit(living.getUniqueId(), attacker.getUniqueId());
    }
}
