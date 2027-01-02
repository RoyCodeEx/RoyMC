package com.roy.roycore.cozy;

import com.roy.roycore.RoyCorePlugin;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityExhaustionEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerBedEnterEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerExpChangeEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

/**
 * RoyCore 1.8.0 — 아늑함 이벤트 리스너.
 *
 * <ul>
 *   <li>침대 취침 성공({@link PlayerBedEnterEvent} OK) → 앵커 자동 등록·스캔·외출 보너스 충전.</li>
 *   <li>침대 파괴(플레이어·폭발) → 앵커 자동 해제.</li>
 *   <li>접속·월드 변경 → 보너스 재적용 + 하루 첫 코지 월드 입장 스캔.</li>
 *   <li>사망 → 보너스 해제. 경험치 획득 → XP 보너스 +10%. 탈진 → 기동 보너스 허기 -20%. 피해 → 방어 보너스 -5%.</li>
 * </ul>
 */
public final class CozyListener implements Listener {
    private final RoyCorePlugin plugin;
    private final CozyService service;

    public CozyListener(RoyCorePlugin plugin, CozyService service) {
        this.plugin = plugin;
        this.service = service;
    }

    /** 침대 취침 성공 — 구역 보호(ZoneListener) 뒤 MONITOR에서 판정합니다. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBedEnter(PlayerBedEnterEvent event) {
        if (event == null || event.getPlayer() == null || event.getBed() == null) {
            return;
        }
        if (event.isCancelled()) {
            return;
        }
        boolean ok = event.getBedEnterResult() == PlayerBedEnterEvent.BedEnterResult.OK
                || event.useBed() == org.bukkit.event.Event.Result.ALLOW;
        if (!ok || event.useBed() == org.bukkit.event.Event.Result.DENY) {
            return;
        }
        try {
            service.handleBedSleep(event.getPlayer(), event.getBed());
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("아늑함 취침 처리 실패: " + ex.getMessage());
        }
    }

    /** 플레이어가 앵커 침대를 부쉈을 때 자동 해제. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        if (event == null || event.getBlock() == null) {
            return;
        }
        service.handleBlockRemoved(event.getBlock());
    }

    /** 블록 폭발(침대 폭발 등) 시 자동 해제. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onBlockExplode(BlockExplodeEvent event) {
        if (event == null || event.isCancelled() || event.blockList() == null) {
            return;
        }
        for (org.bukkit.block.Block block : event.blockList()) {
            service.handleBlockRemoved(block);
        }
    }

    /** 엔티티 폭발(TNT·크리퍼 등) 시 자동 해제. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onEntityExplode(EntityExplodeEvent event) {
        if (event == null || event.isCancelled() || event.blockList() == null) {
            return;
        }
        for (org.bukkit.block.Block block : event.blockList()) {
            service.handleBlockRemoved(block);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerJoin(PlayerJoinEvent event) {
        if (event != null && event.getPlayer() != null) {
            service.handleJoin(event.getPlayer());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerQuit(PlayerQuitEvent event) {
        if (event != null && event.getPlayer() != null) {
            service.handleQuit(event.getPlayer());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onChangedWorld(PlayerChangedWorldEvent event) {
        if (event != null && event.getPlayer() != null) {
            service.maybeFirstEntryScan(event.getPlayer());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDeath(EntityDeathEvent event) {
        if (event != null && event.getEntity() instanceof Player player) {
            service.handleDeath(player);
        }
    }

    /** 경험치 획득 +10% (XP 보너스 · Lv.5 전용). */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onExpChange(PlayerExpChangeEvent event) {
        if (event == null || event.getPlayer() == null) {
            return;
        }
        service.handleExpChange(event.getPlayer(), event);
    }

    /** 허기 감소 -20% (MOBILITY 보너스). */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onExhaustion(EntityExhaustionEvent event) {
        if (event == null || !(event.getEntity() instanceof Player player)) {
            return;
        }
        service.handleExhaustion(player, event);
    }

    /** 받는 피해 -5% (DEFENSE 보너스). */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        if (event == null || !(event.getEntity() instanceof Player player)) {
            return;
        }
        service.handleDamage(player, event);
    }
}
