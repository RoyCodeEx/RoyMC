package com.roy.roycore.fish;

import com.roy.roycore.RoyCorePlugin;
import org.bukkit.entity.FishHook;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.inventory.ItemStack;

/**
 * RoyCore 1.8.1 — 낚시 이벤트 처리.
 *
 * <p>바닐라 낚시 드랍은 그대로 두고(취소·치환 없음), 대상 어종(대구·연어·열대어·복어)이 낚이면
 * 길이(cm)를 뽑아 PDC·로어를 붙이고 개인·서버 기록을 저장합니다. 이어서 확률·열린 물·쿨다운을
 * 통과하면 깜짝 낚임 보상을 1개 지급합니다.</p>
 */
public final class FishListener implements Listener {
    private final RoyCorePlugin plugin;
    private final FishService service;

    public FishListener(RoyCorePlugin plugin, FishService service) {
        this.plugin = plugin;
        this.service = service;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlayerFish(PlayerFishEvent event) {
        if (event.getState() != PlayerFishEvent.State.CAUGHT_FISH) {
            return;
        }
        if (!service.enabled()) {
            return;
        }
        Player player = event.getPlayer();
        if (player == null) {
            return;
        }
        boolean inOpenWater = false;
        FishHook hook = event.getHook();
        if (hook != null) {
            try {
                inOpenWater = hook.isInOpenWater();
            } catch (RuntimeException ignored) {
                inOpenWater = false;
            }
        }
        try {
            if (event.getCaught() instanceof Item itemEntity) {
                ItemStack stack = itemEntity.getItemStack();
                FishSpecies species = FishSpecies.fromMaterial(stack.getType());
                if (species != null) {
                    double cm = service.rollCm(species);
                    service.recordCatch(player, species, cm);
                    ItemStack decorated = service.decorateCaughtFish(stack, species, cm, player);
                    itemEntity.setItemStack(decorated);
                }
            }
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("낚시 기록 처리 중 오류: " + ex.getMessage());
        }
        try {
            service.tryBonusDrop(player, inOpenWater);
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("깜짝 낚임 처리 중 오류: " + ex.getMessage());
        }
    }
}
