package com.roy.royrpg.enchants;

import com.roy.royrpg.RoyRPGPlugin;
import com.roy.royrpg.util.Msg;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.PrepareAnvilEvent;
import org.bukkit.inventory.AnvilInventory;
import org.bukkit.inventory.ItemStack;

/**
 * 특수 인챈트 북을 모루에서 장비와 합성하는 처리기.
 * 중복·계열 제한·발동형/총개수 상한을 검사하고, 통과하면 결과 아이템을 만듭니다.
 */
public final class AnvilListener implements Listener {
    private final RoyRPGPlugin plugin;
    private final EnchantBookService books;
    private final Map<UUID, String> lastMessage = new HashMap<>();
    private final Map<UUID, Long> lastMessageAt = new HashMap<>();

    public AnvilListener(RoyRPGPlugin plugin) {
        this.plugin = plugin;
        this.books = plugin.enchantBooks();
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPrepareAnvil(PrepareAnvilEvent event) {
        AnvilInventory inventory = event.getInventory();
        ItemStack first = inventory.getItem(0);
        ItemStack second = inventory.getItem(1);
        if (first == null || second == null) {
            return;
        }
        SpecialEnchant enchant = books.parseBook(second);
        if (enchant == null) {
            return;
        }
        if (!(event.getView().getPlayer() instanceof Player player)) {
            return;
        }
        Map<String, String> ph = Map.of("enchant", enchant.displayName(), "slots", enchant.slots());
        EnumSet<SpecialEnchant> existing = books.enchantsOn(first);

        String errorKey = null;
        if (!enchant.matches(first.getType())) {
            errorKey = "enchant-anvil-wrong-item";
        } else if (existing.contains(enchant)) {
            errorKey = "enchant-anvil-duplicate";
        } else if (enchant.isTrigger() && books.triggerCount(existing) >= plugin.rpgConfig().enchantMaxTriggerPerItem()) {
            errorKey = "enchant-anvil-trigger-limit";
            ph = Map.of("max", String.valueOf(plugin.rpgConfig().enchantMaxTriggerPerItem()));
        } else if (existing.size() >= plugin.rpgConfig().enchantMaxTotalPerItem()) {
            errorKey = "enchant-anvil-total-limit";
            ph = Map.of("max", String.valueOf(plugin.rpgConfig().enchantMaxTotalPerItem()));
        } else if (books.conflicts(enchant, existing)) {
            errorKey = "enchant-anvil-conflict";
        }

        if (errorKey != null) {
            event.setResult(null);
            notifyOnce(player, errorKey, ph);
            return;
        }

        ItemStack result = books.withEnchant(first, enchant);
        event.setResult(result);
        try {
            event.getView().setRepairCost(0);
            event.getView().setRepairItemCountCost(0);
        } catch (RuntimeException ignored) {
            // 비용 표시 초기화는 실패해도 결과 아이템은 유지합니다.
        }
        notifyOnce(player, "enchant-anvil-applied", ph);
    }

    private void notifyOnce(Player player, String key, Map<String, String> placeholders) {
        long now = System.currentTimeMillis();
        UUID id = player.getUniqueId();
        String last = lastMessage.get(id);
        Long at = lastMessageAt.get(id);
        if (key.equals(last) && at != null && now - at < 1500L) {
            return;
        }
        lastMessage.put(id, key);
        lastMessageAt.put(id, now);
        Msg.actionBar(player, plugin, key, placeholders);
    }
}
