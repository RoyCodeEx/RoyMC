package com.roy.royrpg.wave;

import com.roy.royrpg.RoyRPGPlugin;
import com.roy.royrpg.util.Msg;
import java.util.Map;
import org.bukkit.GameMode;
import org.bukkit.Sound;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityCombustEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

/**
 * 0.8.0 Frontier Wave 리스너 — 뿔피리 우클릭 시작 / Wave 몹 사망 / 참가자 퇴장.
 */
public final class WaveListener implements Listener {
    private final RoyRPGPlugin plugin;

    public WaveListener(RoyRPGPlugin plugin) {
        this.plugin = plugin;
    }

    /** 도전장의 뿔피리 우클릭(공중·블록 모두) → Frontier + 보호 구역 밖이면 1개 소모 후 Wave 시작. */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInteract(PlayerInteractEvent event) {
        Action action = event.getAction();
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        Player player = event.getPlayer();
        if (player == null) {
            return;
        }
        ItemStack main = player.getInventory().getItemInMainHand();
        EquipmentSlot hand = event.getHand();
        ItemStack used = null;
        boolean mainHand = false;
        if (hand == EquipmentSlot.HAND || hand == null) {
            if (WaveItemFactory.isWaveHorn(main)) {
                used = main;
                mainHand = true;
            }
        } else if (hand == EquipmentSlot.OFF_HAND) {
            ItemStack off = player.getInventory().getItemInOffHand();
            if (!WaveItemFactory.isWaveHorn(main) && WaveItemFactory.isWaveHorn(off)) {
                used = off;
                mainHand = false;
            }
        }
        if (used == null) {
            return;
        }
        // 뿔피리 사용 이벤트 자체(염소 뿔 소리·쿨타임)는 항상 막고, 실패 안내만 보냅니다(아이템 미소모).
        event.setCancelled(true);
        WaveService service = plugin.waveService();
        if (service == null) {
            return;
        }
        WaveService.StartOutcome outcome = service.start(player);
        if (outcome == WaveService.StartOutcome.STARTED) {
            consumeOne(player, mainHand);
        } else {
            Msg.send(player, plugin, WaveService.outcomeMessageKey(outcome), Map.of());
            try {
                player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 1.0F, 0.8F);
            } catch (RuntimeException ignored) {
                // 무시
            }
        }
    }

    /** 사용 성공 시 손에 든 뿔피리 1개 소모 (크리에이티브 모드 제외). */
    private static void consumeOne(Player player, boolean mainHand) {
        if (player.getGameMode() == GameMode.CREATIVE) {
            return;
        }
        ItemStack stack = mainHand
                ? player.getInventory().getItemInMainHand()
                : player.getInventory().getItemInOffHand();
        if (stack == null || stack.getType().isAir()) {
            return;
        }
        if (stack.getAmount() <= 1) {
            if (mainHand) {
                player.getInventory().setItemInMainHand(null);
            } else {
                player.getInventory().setItemInOffHand(null);
            }
        } else {
            stack.setAmount(stack.getAmount() - 1);
            if (mainHand) {
                player.getInventory().setItemInMainHand(stack);
            } else {
                player.getInventory().setItemInOffHand(stack);
            }
        }
    }

    /**
     * 0.14.4: 웨이브 몹(PDC roymc:wave_mob)은 낮 햇빛에 타지 않습니다 — EntityCombustEvent 취소.
     * (Zombie/AbstractSkeleton/Phantom 은 WaveService.spawnMob 에서 shouldBurnInDay=false 이중 차단)
     */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onWaveMobCombust(EntityCombustEvent event) {
        if (event.getEntity() != null && WaveService.isWaveMob(event.getEntity())) {
            event.setCancelled(true);
        }
    }

    /** Wave 몹 사망 → 생존 목록에서 제거(처치 수 증가). */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onEntityDeath(EntityDeathEvent event) {
        LivingEntity entity = event.getEntity();
        if (!WaveService.isWaveMob(entity)) {
            return;
        }
        WaveService service = plugin.waveService();
        if (service != null) {
            service.onWaveMobDeath(entity);
        }
    }

    /** 참가자 퇴장 → 보스바 숨김(참가자 이탈 판정은 틱에서 유예 20초로 처리). */
    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        WaveService service = plugin.waveService();
        if (service != null) {
            service.onPlayerQuit(event.getPlayer());
        }
    }
}
