package com.roy.roycore.fish;

import com.roy.roycore.RoyCorePlugin;
import com.roy.roycore.util.ItemUtil;
import com.roy.roycore.util.Text;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

/**
 * RoyCore 1.8.1 — 낚시 도감 27칸 GUI ({@code /roycore fish}).
 *
 * <pre>
 *  [ ][ ][ ][ ][ ][ ][ ][ ][ ]
 *  [ ][대구][연어][열대어][복어][ ][ ][도움말][ ]
 *  [ ][ ][ ][ ][닫기][ ][ ][ ][ ]
 * </pre>
 *
 * <p>어종 4종(10~13번)마다 <b>내 최고 기록 / 서버 최고 기록 / 총 낚은 마릿수</b>를 한눈에 보여 주고,
 * 16번은 낚시 도움말(명령어·등급 기준·깜짝 낚임), 22번은 닫기 버튼입니다.</p>
 */
public final class FishGui implements Listener {
    public static final int SIZE = 27;
    public static final int SLOT_SPECIES_START = 10;
    public static final int SLOT_HELP = 16;
    public static final int SLOT_CLOSE = 22;
    public static final String TITLE = "<gradient:#7f5af0:#2cb67d><bold>🎣 낚시 도감</bold></gradient>";

    private final RoyCorePlugin plugin;
    private final FishService service;

    public FishGui(RoyCorePlugin plugin, FishService service) {
        this.plugin = plugin;
        this.service = service;
    }

    private static final class Holder implements InventoryHolder {
        Inventory inventory;

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    public void open(Player player) {
        if (player == null) {
            return;
        }
        player.openInventory(build(player));
    }

    /** 자동 검증에서도 바로 쓸 수 있게 인벤토리만 만들어 돌려줍니다. */
    public Inventory build(Player player) {
        Holder holder = new Holder();
        Inventory inv = Bukkit.createInventory(holder, SIZE, Text.parse(TITLE));
        holder.inventory = inv;
        ItemStack filler = ItemUtil.create(Material.GRAY_STAINED_GLASS_PANE, 1, " ", List.of(), false, -1, false, Map.of());
        for (int i = 0; i < SIZE; i++) {
            inv.setItem(i, filler);
        }
        FishSpecies[] species = FishSpecies.values();
        for (int i = 0; i < species.length && SLOT_SPECIES_START + i < SLOT_HELP; i++) {
            inv.setItem(SLOT_SPECIES_START + i, speciesIcon(player, species[i]));
        }
        inv.setItem(SLOT_HELP, helpIcon());
        inv.setItem(SLOT_CLOSE, ItemUtil.create(Material.BARRIER, 1, "<yellow>닫기</yellow>", List.of(), false, -1, false, Map.of()));
        return inv;
    }

    private ItemStack speciesIcon(Player player, FishSpecies species) {
        FishRecord mine = player == null ? null : service.personalRecord(player.getUniqueId(), species);
        ServerFishRecord server = service.serverRecord(species);
        List<String> lore = new ArrayList<>();
        if (mine == null) {
            lore.add("<gray>내 최고 기록: <dark_gray>아직 없음</dark_gray></gray>");
        } else {
            FishRarity rarity = service.rarityOf(species, mine.bestCm());
            lore.add("<gray>내 최고 기록: <white>" + FishService.formatCm(mine.bestCm()) + " cm</white> ("
                    + service.rarityTag(rarity) + ")</gray>");
        }
        if (server == null) {
            lore.add("<gray>서버 최고 기록: <dark_gray>아직 없음</dark_gray></gray>");
        } else {
            FishRarity rarity = service.rarityOf(species, server.bestCm());
            lore.add("<gray>서버 최고 기록: <gold>" + FishService.formatCm(server.bestCm()) + " cm</gold> <dark_gray>· "
                    + server.holderName() + "</dark_gray> (" + service.rarityTag(rarity) + ")");
        }
        lore.add("<gray>총 낚은 마릿수: <yellow>" + (mine == null ? 0 : mine.catchCount()) + "마리</yellow></gray>");
        lore.add("");
        lore.add("<dark_gray>길이 범위: " + FishService.formatCm(service.minCm(species)) + " ~ "
                + FishService.formatCm(service.maxCm(species)) + " cm</dark_gray>");
        lore.add("<dark_gray>대어 " + Math.round(service.bigPercentile() * 100.0) + "% ↑ · 전설어 "
                + Math.round(service.legendaryPercentile() * 100.0) + "% ↑</dark_gray>");
        return ItemUtil.create(species.material(), 1,
                "<aqua><bold>" + species.displayName() + "</bold></aqua>", lore,
                mine != null && service.rarityOf(species, mine.bestCm()).isBig(), -1, false, Map.of());
    }

    private ItemStack helpIcon() {
        List<String> lore = new ArrayList<>();
        lore.add("<gray>대구·연어·열대어·복어를 낚으면 길이(cm)가 기록됩니다.</gray>");
        lore.add("<gray>· 개인 최고 기록·서버 최고 기록 경신 시 방송</gray>");
        lore.add("<gray>· 서버 TOP 5: <white>/roycore fish top [어종]</white></gray>");
        lore.add("<gray>· 깜짝 낚임 확률: <yellow>" + Math.round(service.bonusChance() * 1000.0) / 10.0 + "%</yellow>"
                + (service.bonusOpenWater() ? " <dark_gray>(열린 물 전용)</dark_gray>" : "") + "</gray>");
        lore.add("<gray>· 깜짝 낚임 쿨다운: <white>" + service.bonusCooldownSeconds() + "초</white></gray>");
        lore.add("");
        lore.add("<dark_gray>칭호는 /roycore title 에서 확인하세요.</dark_gray>");
        return ItemUtil.create(Material.FISHING_ROD, 1, "<yellow><bold>낚시 안내</bold></yellow>", lore, false, -1, false, Map.of());
    }

    // ------------------------------------------------------------------
    // 클릭 처리
    // ------------------------------------------------------------------

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInventoryClick(InventoryClickEvent event) {
        Inventory top = event.getView().getTopInventory();
        if (!(top.getHolder() instanceof Holder)) {
            return;
        }
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        handleClick(player, top, event.getRawSlot(), event.getClick());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInventoryDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof Holder) {
            event.setCancelled(true);
        }
    }

    /** 자동 검증에서 직접 호출 가능한 클릭 처리. */
    public boolean handleClick(Player player, Inventory top, int rawSlot, ClickType clickType) {
        if (player == null || top == null || !(top.getHolder() instanceof Holder)) {
            return false;
        }
        if (rawSlot < 0 || rawSlot >= top.getSize()) {
            return false;
        }
        try {
            player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.6F, 1.0F);
        } catch (RuntimeException ignored) {
            // 소리 재생 실패 무시
        }
        if (rawSlot == SLOT_CLOSE) {
            player.closeInventory();
            return true;
        }
        if (rawSlot >= SLOT_SPECIES_START && rawSlot < SLOT_SPECIES_START + FishSpecies.values().length) {
            // 어종 아이콘 클릭 → 해당 어종 TOP 5 를 채팅으로 안내
            FishSpecies species = FishSpecies.values()[rawSlot - SLOT_SPECIES_START];
            announceTop(player, species);
            return true;
        }
        return rawSlot == SLOT_HELP;
    }

    private void announceTop(Player player, FishSpecies species) {
        List<FishService.TopEntry> entries = service.top(species, 5);
        plugin.configManager().send(player, "fish-top-header", Map.of("species", species.displayName()));
        if (entries.isEmpty()) {
            plugin.configManager().send(player, "fish-top-empty", Map.of("species", species.displayName()));
            return;
        }
        for (FishService.TopEntry entry : entries) {
            Map<String, String> ph = new java.util.LinkedHashMap<>();
            ph.put("rank", String.valueOf(entry.rank()));
            ph.put("player", entry.playerName());
            ph.put("cm", FishService.formatCm(entry.bestCm()));
            ph.put("rarity", service.rarityTag(entry.rarity()));
            ph.put("species", species.displayName());
            plugin.configManager().send(player, "fish-top-entry", ph);
        }
    }

    public void closeAll() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.getOpenInventory() != null
                    && player.getOpenInventory().getTopInventory().getHolder() instanceof Holder) {
                player.closeInventory();
            }
        }
    }
}
