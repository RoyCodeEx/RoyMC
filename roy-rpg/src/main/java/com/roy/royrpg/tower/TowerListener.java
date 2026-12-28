package com.roy.royrpg.tower;

import com.roy.royrpg.RoyRPGPlugin;
import com.roy.royrpg.util.Msg;
import java.util.Map;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.EquipmentSlot;

/**
 * 0.9.0 무한의 탑 리스너 — 쉼터 독서대 상호작용 · 탑 몹 사망 · 참가자 사망(KeepInventory/KeepLevel) ·
 * 리스폰(관전/로비 복귀) · 연결 끊김 정리.
 */
public final class TowerListener implements Listener {
    private final RoyRPGPlugin plugin;
    private final TowerService towerService;
    private final TowerRestGui restGui;

    public TowerListener(RoyRPGPlugin plugin, TowerService towerService, TowerRestGui restGui) {
        this.plugin = plugin;
        this.towerService = towerService;
        this.restGui = restGui;
    }

    /** 쉼터(모닥불 층) 방 안의 독서대 우클릭 → 쉼터 GUI (다음 층 출발 · 부활 · 탑 나가기). */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onRestLecternInteract(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        Block block = event.getClickedBlock();
        if (block == null || block.getType() != Material.LECTERN) {
            return;
        }
        TowerService.TowerSession session = towerService.restSessionAt(block);
        if (session == null) {
            return;
        }
        // 바닐라 책 열기/블록 사용을 막습니다.
        event.setCancelled(true);
        if (event.getHand() != null && event.getHand() != EquipmentSlot.HAND) {
            return;
        }
        Player player = event.getPlayer();
        if (player == null) {
            return;
        }
        if (!session.equals(towerService.sessionOfPlayer(player.getUniqueId()))
                || session.isDead(player.getUniqueId())) {
            Msg.send(player, plugin, "tower-not-participant", Map.of());
            return;
        }
        restGui.open(player, session);
    }

    /** 탑 몹 사망 → 생존 목록 제거 · 마지막 몹이면 층 클리어(보상·다음 층). */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onEntityDeath(EntityDeathEvent event) {
        LivingEntity entity = event.getEntity();
        if (!TowerItemFactory.isTowerMob(entity)) {
            return;
        }
        towerService.onTowerMobDeath(entity, entity.getKiller());
    }

    /**
     * 탑 내부 참가자 사망: KeepInventory=true · KeepLevel=true (기존 무덤 플러그인 회피 · 드롭 없음).
     * 파티원이 남아 있으면 관전 대기, 전원이 쓰러졌으면 WIPE 종료.
     */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPlayerDeath(PlayerDeathEvent event) {
        Player player = event.getEntity();
        if (player == null || !towerService.isParticipant(player.getUniqueId())) {
            return;
        }
        event.setKeepInventory(true);
        event.setKeepLevel(true);
        event.setDroppedExp(0);
        try {
            event.getDrops().clear();
        } catch (RuntimeException ignored) {
            // 무시
        }
        towerService.handleParticipantDeath(player);
    }

    /** 리스폰: 관전자는 탑 방으로, WIPE 등으로 끝난 참가자는 로비로. */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPlayerRespawn(PlayerRespawnEvent event) {
        Player player = event.getPlayer();
        if (player == null) {
            return;
        }
        Location target = towerService.respawnLocationFor(player);
        if (target != null) {
            event.setRespawnLocation(target);
        }
        plugin.getServer().getScheduler().runTask(plugin, () -> towerService.onParticipantRespawn(player));
    }

    /** 연결 끊김 — 탑 참가자는 SURVIVAL 복구 + 로비 귀환 후 런을 LEAVE로 정리합니다. */
    @EventHandler(priority = EventPriority.HIGH)
    public void onQuit(PlayerQuitEvent event) {
        towerService.onPlayerQuit(event.getPlayer());
    }

    /** 0.9.2: 살아서 재접속한 플레이어에게 남아 있던 리스폰 복귀 예약(누수)을 정리합니다. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        towerService.clearStalePendingReturn(event.getPlayer());
    }
}
