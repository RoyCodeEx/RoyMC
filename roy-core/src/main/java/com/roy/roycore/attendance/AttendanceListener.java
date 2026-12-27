package com.roy.roycore.attendance;

import com.roy.roycore.RoyCorePlugin;
import java.util.Map;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

/**
 * 접속 시 출석 달력 상태 준비 + 자동 오픈 예약, 그리고 출석 코인 우클릭 입금 처리.
 *
 * <p>1.2.0부터 일일 보상은 접속 시 자동 적립되지 않고 달력 GUI에서 클릭해 받습니다.
 * (중복 지급 금지 — 접속 시에는 상태만 준비합니다)</p>
 */
public final class AttendanceListener implements Listener {
    private final RoyCorePlugin plugin;
    private final AttendanceService attendanceService;

    public AttendanceListener(RoyCorePlugin plugin, AttendanceService attendanceService) {
        this.plugin = plugin;
        this.attendanceService = attendanceService;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        // 첫 접속일(KST) 기준 30일 시즌을 준비하고, 지나간 미수령일은 X(MISSED)로 기록합니다.
        CalendarSnapshot snapshot = attendanceService.getCalendar(player);

        int claimed = attendanceService.claimPendingRewards(player);
        if (claimed > 0) {
            plugin.configManager().send(player, "attendance-pending-claimed", Map.of("count", String.valueOf(claimed)));
        }

        // 리소스팩 최종 로딩(또는 폴백/지연) 뒤, 오늘 아직 안 받았을 때만 달력 GUI를 한 번 엽니다.
        plugin.getAttendanceAutoOpen().onJoin(player, snapshot.todayClaimed());
    }

    /**
     * 출석 코인 우클릭 입금.
     *
     * <p>Paper에서 GOLD_NUGGET 같은 비사용 아이템의 RIGHT_CLICK_AIR 이벤트는 '이미 취소된 상태'로
     * 들어오기 때문에 {@code ignoreCancelled = false}로 받아야 합니다. 주 손(HAND)과 보조 손(OFF_HAND)
     * 모두에서 그 손의 실제 아이템을 차감합니다.</p>
     */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = false)
    public void onPlayerInteract(PlayerInteractEvent event) {
        EquipmentSlot slot = event.getHand();
        if (slot != EquipmentSlot.HAND && slot != EquipmentSlot.OFF_HAND) {
            return;
        }
        Action action = event.getAction();
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        ItemStack held = event.getItem();
        if (held == null || !attendanceService.isAttendanceCoin(held)) {
            return;
        }
        event.setCancelled(true);
        event.setUseInteractedBlock(Event.Result.DENY);
        event.setUseItemInHand(Event.Result.DENY);
        Player player = event.getPlayer();
        int deposited = attendanceService.depositHeldCoin(player, held, slot);
        if (deposited > 0) {
            plugin.configManager().send(player, "attendance-deposited", Map.of("amount", String.valueOf(deposited)));
            player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.8F, 1.3F);
        } else if (deposited < 0) {
            plugin.configManager().send(player, "attendance-deposit-failed", Map.of());
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 1.0F, 0.8F);
        }
    }
}
