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
 * 0.2.0: 특수 인챈트 북이 ENCHANTED_BOOK 아이콘이 되어도 바닐라 인챈트 북 처리와 섞이지 않도록
 * PDC(royrpg:skill_book)로만 특수 북을 판별하고, 결과 아이템을 첫 칸 장비의 복사본 + 특수 인챈트 PDC로 덮어씁니다.
 * - 일반 ENCHANTED_BOOK(PDC 없음)·일반 BOOK은 이 리스너가 건드리지 않아 바닐라 인챈트 합성이 그대로 동작합니다.
 * - 특수 북이 첫 칸에 오면(북+북, 북+장비 등) 결과를 비웁니다.
 * - 중복·적용 대상 아님·발동형/총개수 상한을 검사하고, 통과하면 정확히 1권만 소모하도록 비용을 설정합니다.
 */
public final class AnvilListener implements Listener {
    public record AnvilDecision(ItemStack result, String errorKey, Map<String, String> placeholders, int consumeCount) {
        public boolean isError() {
            return errorKey != null;
        }
    }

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
        if (!(event.getView().getPlayer() instanceof Player player)) {
            return;
        }
        AnvilDecision decision = evaluate(first, second);
        if (decision == null) {
            // 특수 인챈트 북이 아니면 바닐라 모루 동작(일반 인챈트 북 합성·수리 등)을 그대로 둡니다.
            return;
        }
        if (decision.isError()) {
            event.setResult(null);
            try {
                event.getView().setRepairCost(-1);
                event.getView().setRepairItemCountCost(0);
            } catch (RuntimeException ignored) {
                // 비용 표시 초기화 실패는 결과(null) 유지에 영향 없음.
            }
            notifyOnce(player, decision.errorKey(), decision.placeholders());
            return;
        }
        event.setResult(decision.result());
        try {
            event.getView().setRepairCost(0);
            // onTake: repairItemCountCost만큼 두 번째 칸에서 차감(수량이 그 이하면 칸을 비움) → 정확히 1권 소모.
            event.getView().setRepairItemCountCost(Math.max(1, decision.consumeCount()));
        } catch (RuntimeException ignored) {
            // 비용 표시 초기화는 실패해도 결과 아이템은 유지합니다.
        }
        notifyOnce(player, "enchant-anvil-applied", decision.placeholders());
    }

    /**
     * 모루 합성 판정(순수 로직, 자동 검증용).
     * 반환 null = 특수 인챈트 북 관련 없음(바닐라 처리). result가 있으면 성공, errorKey가 있으면 차단.
     */
    public AnvilDecision evaluate(ItemStack first, ItemStack second) {
        if (first == null || second == null) {
            return null;
        }
        SpecialEnchant enchant = books.parseBook(second);
        if (enchant == null) {
            return null;
        }
        if (books.parseBook(first) != null) {
            // 특수 인챈트 북은 오른쪽(재료) 칸에만 — 북+북 합성이나 북을 대상으로 한 바닐라 합성을 차단합니다.
            return new AnvilDecision(null, "enchant-anvil-book-input", Map.of(), 0);
        }
        Map<String, String> ph = Map.of("enchant", enchant.displayName(), "slots", enchant.slots());
        EnumSet<SpecialEnchant> existing = books.enchantsOn(first);

        String errorKey = null;
        if (!enchant.matches(first)) { // 0.11.0: 파쇄는 진천(ego_id=jincheon)에만 추가 허용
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
            return new AnvilDecision(null, errorKey, ph, 0);
        }
        ItemStack result = books.withEnchant(first, enchant);
        return new AnvilDecision(result, null, ph, 1);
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
