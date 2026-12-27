package com.roy.royrpg.tower;

import com.roy.roycore.tower.TowerBoardInteractEvent;
import com.roy.roycore.util.ItemUtil;
import com.roy.royrpg.RoyRPGPlugin;
import com.roy.royrpg.party.PartyService;
import com.roy.royrpg.util.Msg;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

/**
 * 0.9.0 로비 「무한의 탑」 독서대 GUI (27칸).
 *
 * <p>RoyCore 1.5.0이 <b>등록된 탑 게시판 독서대</b>({@code /roycore tower register})를 우클릭했을 때만 발행하는
 * {@link TowerBoardInteractEvent}를 받아 열립니다. 일반 독서대·마을 게시판에서는 열리지 않습니다.</p>
 *
 * <ul>
 *   <li>내 최고 층수 · 오늘 남은 도전 횟수 · 솔로 체크포인트 표시</li>
 *   <li>솔로: [1층부터] / [체크포인트 N층부터]</li>
 *   <li>파티: [파티 입장 · 체크포인트(가장 낮은 체크포인트 기준)] / [파티 입장 · 1층부터]
 *       — 파티원별 입장 가능 여부(오프라인·입장권 없음·도전 횟수 소진)를 미리 보여 주고, 막히면 닉네임+사유 메시지로 차단합니다.
 *       오프라인 파티원이 있어도 파티는 강제 해제하지 않으며 파티 입장만 막힙니다(솔로 입장 가능).</li>
 * </ul>
 */
public final class TowerBoardGui implements Listener {
    public static final int SIZE = 27;
    public static final int SLOT_INFO = 4;
    public static final int SLOT_SOLO_FLOOR1 = 10;
    public static final int SLOT_SOLO_CHECKPOINT = 12;
    public static final int SLOT_PARTY_CHECKPOINT = 14;
    public static final int SLOT_PARTY_FLOOR1 = 16;
    public static final int SLOT_CLOSE = 22;

    private static final Material FILLER = Material.GRAY_STAINED_GLASS_PANE;
    private static final String TITLE = "<dark_purple><bold>🏰 무한의 탑</bold></dark_purple> <gray>· 도전</gray>";

    /** 탑 입장 GUI 홀더. */
    public static final class BoardHolder implements InventoryHolder {
        private Inventory inventory;

        void setInventory(Inventory inventory) {
            this.inventory = inventory;
        }

        @Override
        public Inventory getInventory() {
            return Objects.requireNonNull(inventory, "inventory");
        }
    }

    private final RoyRPGPlugin plugin;
    private final TowerService towerService;

    public TowerBoardGui(RoyRPGPlugin plugin, TowerService towerService) {
        this.plugin = plugin;
        this.towerService = towerService;
    }

    // ------------------------------------------------------------------
    // Open / build
    // ------------------------------------------------------------------

    /** 등록된 탑 게시판 독서대에서만 호출됩니다. */
    public void open(Player player) {
        if (player == null) {
            return;
        }
        player.openInventory(createInventory(player));
    }

    /** 27칸 GUI를 만들어 돌려줍니다(열지 않음 — 자동 검증용). */
    public Inventory createInventory(Player player) {
        BoardHolder holder = new BoardHolder();
        Inventory inventory = Bukkit.createInventory(holder, SIZE, Msg.parse(TITLE, Map.of()));
        holder.setInventory(inventory);
        ItemStack filler = ItemUtil.create(FILLER, 1, " ", List.of(), false, -1, false, Map.of());
        for (int i = 0; i < SIZE; i++) {
            inventory.setItem(i, filler);
        }
        if (player == null) {
            return inventory;
        }
        UUID id = player.getUniqueId();
        int best = towerService.bestFloor(id);
        int used = towerService.dailyUsed(id);
        int max = plugin.rpgConfig().towerDailyEntries();
        int remaining = Math.max(0, max - used);
        int soloCp = towerService.soloCheckpoint(id);
        boolean busy = towerService.activeSessionCount() >= plugin.rpgConfig().towerMaxParties();

        List<String> infoLore = new ArrayList<>();
        infoLore.add("<gray>내 최고 층수: <gold>" + best + "층</gold></gray>");
        infoLore.add("<gray>오늘 도전: <yellow>" + used + "/" + max + "회 사용</yellow> · 남은 <yellow>" + remaining + "회</yellow></gray>");
        infoLore.add("<gray>솔로 체크포인트: <yellow>" + (soloCp > 0 ? soloCp + "층 쉼터" : "없음") + "</yellow></gray>");
        infoLore.add("<gray>현재 탑: " + (busy ? "<red>다른 팀이 도전 중</red>" : "<green>입장 가능</green>") + "</gray>");
        infoLore.add("<dark_gray>5층 1세트 반복 — 3층 중간보스 · 4층 쉼터(체크포인트) · 5층 보스</dark_gray>");
        infoLore.add("<dark_gray>입장권 1장 소모 · 파티는 파티원 전원 각 1장 + 도전 횟수 각 1회</dark_gray>");
        inventory.setItem(SLOT_INFO, ItemUtil.create(Material.NETHER_STAR, 1, "<gold><bold>🏰 무한의 탑</bold></gold>",
                infoLore, true, -1, false, Map.of()));

        inventory.setItem(SLOT_SOLO_FLOOR1, ItemUtil.create(Material.IRON_SWORD, 1,
                "<aqua><bold>[솔로 입장 · 1층부터]</bold></aqua>",
                List.of("<gray>혼자 1층부터 도전합니다.</gray>",
                        "<gray>무한의 탑 입장권 1장 · 오늘 도전 1회 차감</gray>",
                        remaining > 0 ? "<yellow>▶ 클릭해서 입장</yellow>" : "<red>오늘 도전 횟수를 모두 사용했습니다.</red>"),
                true, -1, false, Map.of()));

        if (soloCp > 0) {
            inventory.setItem(SLOT_SOLO_CHECKPOINT, ItemUtil.create(Material.ENDER_PEARL, 1,
                    "<gold><bold>[솔로 입장 · " + soloCp + "층부터]</bold></gold>",
                    List.of("<gray>저장된 체크포인트 쉼터(" + soloCp + "층)부터 도전합니다.</gray>",
                            "<gray>무한의 탑 입장권 1장 · 오늘 도전 1회 차감</gray>",
                            "<yellow>▶ 클릭해서 입장</yellow>"),
                    true, -1, false, Map.of()));
        } else {
            inventory.setItem(SLOT_SOLO_CHECKPOINT, ItemUtil.create(Material.BARRIER, 1,
                    "<gray>[솔로 · 체크포인트 없음]</gray>",
                    List.of("<gray>4층 쉼터에 도착하면 체크포인트가 자동 저장됩니다.</gray>"),
                    false, -1, false, Map.of()));
        }

        PartyService.Party party = plugin.partyService() == null ? null
                : plugin.partyService().partyOf(id);
        if (party != null && party.size() >= 2) {
            List<UUID> members = plugin.partyService().orderedMembers(party);
            int partyFloor = towerService.partyStartFloor(party.partyId(), members);
            List<TowerService.Blocker> blockers = towerService.checkEntry(player, true);
            Map<UUID, List<String>> reasons = new LinkedHashMap<>();
            List<String> offlineNames = new ArrayList<>();
            for (TowerService.Blocker blocker : blockers) {
                String reason = Msg.plain(Msg.parse(
                        plugin.getConfig().getString("messages." + blocker.reasonKey(), blocker.reasonKey()),
                        blocker.placeholders()));
                reasons.computeIfAbsent(blocker.playerId(), k -> new ArrayList<>()).add(reason);
                if (blocker.offline()) {
                    offlineNames.add(blocker.playerName());
                }
            }
            List<String> partyLore = new ArrayList<>();
            partyLore.add("<gray>파티원 <white>" + members.size() + "명</white> 전원이 함께 입장합니다.</gray>");
            partyLore.add("<gray>시작 층: <yellow>" + partyFloor + "층</yellow> <dark_gray>(가장 낮은 체크포인트 기준)</dark_gray></gray>");
            for (UUID memberId : members) {
                String name = plugin.partyService().nameOf(memberId);
                List<String> why = reasons.get(memberId);
                if (why == null || why.isEmpty()) {
                    partyLore.add("<green>✔ " + name + "</green> <gray>입장 가능</gray>");
                } else {
                    partyLore.add("<red>✘ " + name + "</red> <white>" + String.join(", ", why) + "</white>");
                }
            }
            if (!offlineNames.isEmpty()) {
                partyLore.add("<yellow>오프라인 파티원: " + String.join(", ", offlineNames) + "</yellow>");
                partyLore.add("<dark_gray>파티는 유지됩니다. 파티 입장만 막히며 [솔로 입장]은 가능합니다.</dark_gray>");
            }
            partyLore.add("<yellow>▶ 클릭해서 파티 입장</yellow>");
            inventory.setItem(SLOT_PARTY_CHECKPOINT, ItemUtil.create(Material.DIAMOND_SWORD, 1,
                    "<green><bold>[파티 입장 · 체크포인트 " + partyFloor + "층]</bold></green>", partyLore,
                    true, -1, false, Map.of()));
            inventory.setItem(SLOT_PARTY_FLOOR1, ItemUtil.create(Material.GOLDEN_SWORD, 1,
                    "<green><bold>[파티 입장 · 1층부터]</bold></green>",
                    List.of("<gray>파티원 " + members.size() + "명 전원이 1층부터 도전합니다.</gray>",
                            "<gray>파티원 전원 각 입장권 1장 · 도전 1회 차감</gray>",
                            "<yellow>▶ 클릭해서 파티 입장</yellow>"),
                    true, -1, false, Map.of()));
        } else {
            inventory.setItem(SLOT_PARTY_CHECKPOINT, ItemUtil.create(Material.GRAY_DYE, 1,
                    "<gray>[파티 없음]</gray>",
                    List.of("<gray>/party 로 파티를 만든 뒤 파티 입장을 할 수 있습니다.</gray>"),
                    false, -1, false, Map.of()));
            inventory.setItem(SLOT_PARTY_FLOOR1, ItemUtil.create(Material.GRAY_DYE, 1,
                    "<gray>[파티 없음]</gray>",
                    List.of("<gray>파티원 2명 이상일 때 파티 입장이 됩니다.</gray>"),
                    false, -1, false, Map.of()));
        }

        inventory.setItem(SLOT_CLOSE, ItemUtil.create(Material.BARRIER, 1, "<gray>닫기</gray>",
                List.of("<dark_gray>탑 게시판을 닫습니다.</dark_gray>"), false, -1, false, Map.of()));
        return inventory;
    }

    // ------------------------------------------------------------------
    // Events
    // ------------------------------------------------------------------

    /** 등록된 탑 게시판 독서대 우클릭(RoyCore TowerBoardInteractEvent) → 입장 GUI 열기. */
    @EventHandler(priority = EventPriority.NORMAL)
    public void onTowerBoardInteract(TowerBoardInteractEvent event) {
        if (event.isCancelled() || event.getPlayer() == null) {
            return;
        }
        open(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInventoryClick(InventoryClickEvent event) {
        Inventory top = event.getView().getTopInventory();
        if (!(top.getHolder() instanceof BoardHolder)) {
            return;
        }
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        handleClick(player, event.getRawSlot());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInventoryDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof BoardHolder) {
            event.setCancelled(true);
        }
    }

    /** 슬롯 클릭 처리 — 반환값은 무언가 동작했는지 여부. (자동 검증에서 직접 호출) */
    public boolean handleClick(Player player, int slot) {
        if (player == null) {
            return false;
        }
        switch (slot) {
            case SLOT_SOLO_FLOOR1 -> {
                towerService.start(player, false, false);
                return true;
            }
            case SLOT_SOLO_CHECKPOINT -> {
                towerService.start(player, false, true);
                return true;
            }
            case SLOT_PARTY_CHECKPOINT -> {
                towerService.start(player, true, true);
                return true;
            }
            case SLOT_PARTY_FLOOR1 -> {
                towerService.start(player, true, false);
                return true;
            }
            case SLOT_CLOSE -> {
                player.closeInventory();
                return true;
            }
            default -> {
                return false;
            }
        }
    }

    /** 테스트용: 지정 슬롯의 아이템 종류. */
    public static String slotLabel(int slot) {
        return switch (slot) {
            case SLOT_SOLO_FLOOR1 -> "solo_floor1";
            case SLOT_SOLO_CHECKPOINT -> "solo_checkpoint";
            case SLOT_PARTY_CHECKPOINT -> "party_checkpoint";
            case SLOT_PARTY_FLOOR1 -> "party_floor1";
            case SLOT_CLOSE -> "close";
            default -> "other";
        };
    }

    @SuppressWarnings("unused")
    private static String lower(String raw) {
        return raw == null ? "" : raw.toLowerCase(Locale.ROOT);
    }
}
