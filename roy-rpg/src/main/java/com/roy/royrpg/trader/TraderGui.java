package com.roy.royrpg.trader;

import com.roy.roycore.RoyCorePlugin;
import com.roy.roycore.attendance.AttendanceService;
import com.roy.roycore.util.ItemUtil;
import com.roy.royrpg.RoyRPGPlugin;
import com.roy.royrpg.util.Msg;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

/**
 * RoyRPG 0.15.3 — Frontier 유랑 상인 커스텀 상점 GUI (27칸).
 *
 * <pre>
 *  [4] 안내(남은 체류 시간 · 내 출석 코인 잔액)
 *  [10..15] 기본 랜덤 품목 최대 6칸 (기본 5칸)
 *  [16] ★ 희귀 보너스 슬롯 (8% 확률 · 보스 전용 강화재료)
 *  [22] 닫기
 * </pre>
 *
 * <p>품목 목록은 {@link FrontierTraderService.ActiveTrader#offers()} 에 스폰 시 1회 고정된 그대로 표시하며,
 * GUI 를 다시 열어도 절대 다시 뽑지 않습니다. 클릭 구매는
 * {@link FrontierTraderService#purchase(Player, UUID, int)} 로 처리합니다(UUID별 한도 · 코인 차감 · 대기 보관함 폴백).</p>
 */
public final class TraderGui implements Listener {
    public static final int SIZE = 27;
    public static final int SLOT_INFO = 4;
    /** 기본 랜덤 품목 슬롯(최대 6칸 — config slots 기본 5). */
    public static final int[] OFFER_SLOTS = {10, 11, 12, 13, 14, 15};
    /** 기본 랜덤 품목 최대 칸 수. */
    public static final int MAX_COMMON_OFFERS = 6;
    /** 희귀 보너스 슬롯(보스 전용 강화재료). */
    public static final int SLOT_RARE = 16;
    public static final int SLOT_CLOSE = 22;

    public static final String TITLE = "<gradient:#fbbf24:#f59e0b><bold>✦ 유랑 상인</bold></gradient> <gray>· 떠돌이 상점</gray>";
    private static final Material FILLER = Material.GRAY_STAINED_GLASS_PANE;
    private static final String SEPARATOR = "<dark_gray>──────────────</dark_gray>";

    /** 유랑 상인 GUI 홀더 — 스폰 세션 UUID 를 들고 있습니다. */
    public static final class TraderHolder implements InventoryHolder {
        private final UUID sessionId;
        private Inventory inventory;

        public TraderHolder(UUID sessionId) {
            this.sessionId = sessionId;
        }

        public UUID sessionId() {
            return sessionId;
        }

        void setInventory(Inventory inventory) {
            this.inventory = inventory;
        }

        @Override
        public Inventory getInventory() {
            return Objects.requireNonNull(inventory, "inventory");
        }
    }

    private final RoyRPGPlugin plugin;
    private final FrontierTraderService service;

    public TraderGui(RoyRPGPlugin plugin, FrontierTraderService service) {
        this.plugin = plugin;
        this.service = service;
    }

    /** 유랑 상인 GUI 를 엽니다(활성 상인이 없으면 안내 후 종료). */
    public void open(Player player) {
        if (player == null) {
            return;
        }
        FrontierTraderService.ActiveTrader active = service == null ? null : service.activeTrader();
        if (active == null) {
            Msg.send(player, plugin, "trader-gone", Map.of());
            return;
        }
        player.openInventory(createInventory(active, player));
    }

    /** 현재 활성 상인의 고정 품목으로 27칸 GUI 를 만듭니다. */
    public Inventory createInventory(FrontierTraderService.ActiveTrader active, Player viewer) {
        TraderHolder holder = new TraderHolder(active == null ? null : active.sessionId());
        Inventory inventory = Bukkit.createInventory(holder, SIZE, Msg.parse(TITLE, Map.of()));
        holder.setInventory(inventory);
        fillInventory(inventory, active, viewer);
        return inventory;
    }

    /** GUI 내용을 채웁니다(구매 후 갱신에도 사용). */
    public void fillInventory(Inventory inventory, FrontierTraderService.ActiveTrader active, Player viewer) {
        if (inventory == null) {
            return;
        }
        ItemStack filler = ItemUtil.create(FILLER, 1, " ", List.of(), false, -1, false, Map.of());
        for (int i = 0; i < SIZE; i++) {
            inventory.setItem(i, filler);
        }
        if (active == null) {
            return;
        }
        long balance = balanceOf(viewer);
        int remainingSeconds = active.remainingSeconds(System.currentTimeMillis());
        inventory.setItem(SLOT_INFO, ItemUtil.create(Material.EMERALD, 1,
                "<gradient:#fbbf24:#f59e0b><bold>✦ 유랑 상인</bold></gradient> <gray>· 떠돌이 상점</gray>",
                List.of("<gray>이번 상인의 품목은 스폰 시 고정되었습니다.</gray>",
                        "<gray>남은 체류 시간: <white>" + FrontierTraderService.formatDuration(remainingSeconds) + "</white></gray>",
                        "<gray>내 출석 코인 잔액: <gold>" + balance + " 코인</gold></gray>",
                        "<gray>구매 한도는 이번 상인이 떠나면 초기화됩니다.</gray>",
                        "<gray>결제: RoyCore 출석 코인 전용</gray>",
                        SEPARATOR,
                        "<dark_gray>에고 무기 선택 교환권은 판매하지 않습니다.</dark_gray>"),
                false, -1, false, Map.of()));
        List<TraderOffer> offers = active.offers();
        int commonSlot = 0;
        for (int i = 0; i < offers.size(); i++) {
            TraderOffer offer = offers.get(i);
            int slot;
            if (offer.rare()) {
                slot = SLOT_RARE;
            } else {
                if (commonSlot >= OFFER_SLOTS.length) {
                    break;
                }
                slot = OFFER_SLOTS[commonSlot++];
            }
            inventory.setItem(slot, buildOfferIcon(viewer, active, offer));
        }
        inventory.setItem(SLOT_CLOSE, ItemUtil.create(Material.BARRIER, 1, "<gray>닫기</gray>",
                List.of("<dark_gray>상점을 닫습니다.</dark_gray>"), false, -1, false, Map.of()));
    }

    /** 슬롯 번호 → 활성 상인 품목 인덱스(없으면 -1). */
    public static int offerIndexForSlot(FrontierTraderService.ActiveTrader active, int slot) {
        if (active == null) {
            return -1;
        }
        List<TraderOffer> offers = active.offers();
        int common = 0;
        for (int i = 0; i < offers.size(); i++) {
            TraderOffer offer = offers.get(i);
            if (offer.rare()) {
                if (slot == SLOT_RARE) {
                    return i;
                }
            } else {
                if (common < OFFER_SLOTS.length && slot == OFFER_SLOTS[common]) {
                    return i;
                }
                common++;
            }
        }
        return -1;
    }

    private ItemStack buildOfferIcon(Player viewer, FrontierTraderService.ActiveTrader active, TraderOffer offer) {
        ItemStack icon = TraderItem.iconBase(plugin, offer);
        ItemMeta meta = icon.getItemMeta();
        List<Component> lore = new ArrayList<>();
        if (meta != null && meta.lore() != null) {
            lore.addAll(meta.lore());
        }
        lore.add(Msg.parse(SEPARATOR, Map.of()));
        if (offer.rare()) {
            lore.add(Msg.parse("<gradient:#c084fc:#f472b6><bold>★ 희귀 보너스 · 보스 전용 강화재료</bold></gradient>", Map.of()));
        }
        String plainName = TraderItem.plainName(plugin, offer);
        lore.add(Msg.parse("<gold>가격: <white>" + offer.price() + " 코인</white></gold>", Map.of()));
        lore.add(Msg.parse("<gray>수량: <white>" + plainName + " ×" + offer.amount() + "</white></gray>", Map.of()));
        int bought = active.purchased(viewer == null ? null : viewer.getUniqueId(), offer.id());
        int remaining = Math.max(0, offer.limit() - bought);
        lore.add(Msg.parse("<gray>1인당 한도: <white>" + offer.limit() + "개</white> <dark_gray>· 남은 <white>"
                + remaining + "</white>개</dark_gray></gray>", Map.of()));
        if (remaining <= 0) {
            lore.add(Msg.parse("<red>구매 한도에 도달했습니다.</red>", Map.of()));
        } else {
            lore.add(Msg.parse("<yellow>▶ 클릭: 구매</yellow>", Map.of()));
        }
        if (meta != null) {
            meta.lore(lore);
            icon.setItemMeta(meta);
        }
        return icon;
    }

    private long balanceOf(Player viewer) {
        if (viewer == null) {
            return 0L;
        }
        RoyCorePlugin core = RoyCorePlugin.instanceOrNull();
        AttendanceService attendance = core == null ? null : core.getAttendanceService();
        if (attendance == null) {
            return 0L;
        }
        try {
            return attendance.getBalance(viewer.getUniqueId());
        } catch (RuntimeException ex) {
            return 0L;
        }
    }

    // ------------------------------------------------------------------
    // 이벤트
    // ------------------------------------------------------------------

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onInventoryClick(InventoryClickEvent event) {
        Inventory top = event.getView().getTopInventory();
        if (!(top.getHolder() instanceof TraderHolder)) {
            return;
        }
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        int raw = event.getRawSlot();
        if (raw < 0 || raw >= top.getSize()) {
            return;
        }
        handleClick(player, top, raw);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onInventoryDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof TraderHolder) {
            event.setCancelled(true);
        }
    }

    /** 슬롯 클릭 처리(자동 검증에서 직접 호출 가능). 구매에 성공하면 true. */
    public boolean handleClick(Player player, Inventory inventory, int slot) {
        if (player == null || inventory == null) {
            return false;
        }
        if (!(inventory.getHolder() instanceof TraderHolder holder)) {
            return false;
        }
        if (slot == SLOT_CLOSE) {
            try {
                player.closeInventory();
            } catch (RuntimeException ignored) {
                // 무시
            }
            return true;
        }
        FrontierTraderService.ActiveTrader active = service == null ? null : service.activeTrader();
        if (active == null || holder.sessionId() == null || !holder.sessionId().equals(active.sessionId())) {
            Msg.send(player, plugin, "trader-gone", Map.of());
            return false;
        }
        int index = offerIndexForSlot(active, slot);
        if (index < 0) {
            return false;
        }
        FrontierTraderService.PurchaseOutcome outcome = service.purchase(player, holder.sessionId(), index);
        TraderOffer offer = outcome.offer();
        String itemName = offer == null ? "" : TraderItem.plainName(plugin, offer);
        switch (outcome.result()) {
            case SUCCESS -> {
                Msg.send(player, plugin, "trader-bought", Map.of(
                        "item", itemName,
                        "amount", String.valueOf(offer.amount()),
                        "cost", String.valueOf(offer.price()),
                        "remaining", String.valueOf(outcome.remaining()),
                        "limit", String.valueOf(offer.limit()),
                        "balance", String.valueOf(outcome.balance())));
                playSound(player, Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1.0F, 1.15F);
                if (active == service.activeTrader()) {
                    fillInventory(inventory, active, player);
                }
                return true;
            }
            case LIMIT_REACHED -> {
                Msg.send(player, plugin, "trader-limit-reached", Map.of(
                        "item", itemName, "limit", String.valueOf(offer == null ? 0 : offer.limit())));
                playSound(player, Sound.BLOCK_NOTE_BLOCK_BASS, 0.7F, 0.7F);
            }
            case INSUFFICIENT_COINS -> {
                Msg.send(player, plugin, "trader-insufficient", Map.of(
                        "cost", String.valueOf(offer == null ? 0 : offer.price()),
                        "balance", String.valueOf(outcome.balance())));
                playSound(player, Sound.BLOCK_NOTE_BLOCK_BASS, 0.7F, 0.7F);
            }
            case TRADER_GONE -> Msg.send(player, plugin, "trader-gone", Map.of());
            case INVALID_OFFER, UNAVAILABLE -> Msg.send(player, plugin, "trader-unavailable", Map.of());
            case FAILED -> {
                Msg.send(player, plugin, "trader-buy-failed", Map.of("item", itemName));
                playSound(player, Sound.BLOCK_NOTE_BLOCK_BASS, 0.7F, 0.7F);
            }
        }
        return false;
    }

    private void playSound(Player player, Sound sound, float volume, float pitch) {
        try {
            player.playSound(player.getLocation(), sound, volume, pitch);
        } catch (RuntimeException ignored) {
            // 무시
        }
    }
}
