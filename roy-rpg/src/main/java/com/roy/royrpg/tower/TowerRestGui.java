package com.roy.royrpg.tower;

import com.roy.roycore.util.ItemUtil;
import com.roy.royrpg.RoyRPGPlugin;
import com.roy.royrpg.util.Msg;
import java.util.ArrayList;
import java.util.List;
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
 * 0.9.0 무한의 탑 <b>쉼터(4·9·14…층) 독서대 GUI</b> (27칸).
 *
 * <ul>
 *   <li>[▶ 다음 층 출발] — 다음 층(5층 보스 등)으로 이동</li>
 *   <li>[부활: 닉네임] — 부활 티켓 1장을 소모해 사망한 파티원 1명을 부활시킴 (RoyTowerReviveEvent 1회)</li>
 *   <li>[🚪 탑 나가기] — 이번 도전을 끝내고 로비로 귀환 (LEAVE)</li>
 * </ul>
 */
public final class TowerRestGui implements Listener {
    public static final int SIZE = 27;
    public static final int SLOT_INFO = 4;
    public static final int SLOT_NEXT = 11;
    public static final int SLOT_REVIVE_FIRST = 13;
    public static final int SLOT_REVIVE_LAST = 15;
    public static final int SLOT_LEAVE = 16;
    public static final int SLOT_CLOSE = 22;

    private static final Material FILLER = Material.GRAY_STAINED_GLASS_PANE;
    private static final String TITLE = "<gold><bold>🏕 무한의 탑 · 모닥불 쉼터</bold></gold> <gray>· {floor}층</gray>";

    /** 쉼터 GUI 홀더. */
    public static final class RestHolder implements InventoryHolder {
        private final TowerService.TowerSession session;
        private Inventory inventory;

        public RestHolder(TowerService.TowerSession session) {
            this.session = session;
        }

        public TowerService.TowerSession session() {
            return session;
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
    private final TowerService towerService;

    public TowerRestGui(RoyRPGPlugin plugin, TowerService towerService) {
        this.plugin = plugin;
        this.towerService = towerService;
    }

    public void open(Player player, TowerService.TowerSession session) {
        if (player == null || session == null) {
            return;
        }
        player.openInventory(createInventory(player, session));
    }

    public List<UUID> deadList(TowerService.TowerSession session) {
        List<UUID> dead = new ArrayList<>();
        if (session == null) {
            return dead;
        }
        for (UUID id : session.participantIds()) {
            if (session.isDead(id)) {
                dead.add(id);
            }
        }
        return dead;
    }

    public Inventory createInventory(Player player, TowerService.TowerSession session) {
        RestHolder holder = new RestHolder(session);
        int floor = session.currentFloor();
        Inventory inventory = Bukkit.createInventory(holder, SIZE,
                Msg.parse(TITLE, Map.of("floor", String.valueOf(floor))));
        holder.setInventory(inventory);
        ItemStack filler = ItemUtil.create(FILLER, 1, " ", List.of(), false, -1, false, Map.of());
        for (int i = 0; i < SIZE; i++) {
            inventory.setItem(i, filler);
        }
        if (player == null || session == null) {
            return inventory;
        }
        int next = floor + 1;
        String nextType = TowerService.floorTypeOf(next);
        List<String> infoLore = new ArrayList<>();
        infoLore.add("<gray>현재 층: <gold>" + floor + "층 쉼터</gold> · 체크포인트 저장됨</gray>");
        infoLore.add("<gray>모드: <white>" + session.modeLabel() + "</white> · 참가자 <white>" + session.participantIds().size() + "명</white></gray>");
        infoLore.add("<gray>남은 입장 티켓: <white>" + TowerItemFactory.countTickets(player) + "장</white></gray>");
        infoLore.add("<gray>보유 부활 티켓: <white>" + TowerItemFactory.countReviveTickets(player) + "장</white></gray>");
        infoLore.add("<dark_gray>모닥불 쉼터에서 체력이 회복되고 체크포인트가 저장되었습니다.</dark_gray>");
        inventory.setItem(SLOT_INFO, ItemUtil.create(Material.CAMPFIRE, 1, "<gold><bold>🏕 모닥불 쉼터</bold></gold>",
                infoLore, true, -1, false, Map.of()));

        inventory.setItem(SLOT_NEXT, ItemUtil.create(Material.LIME_CONCRETE, 1,
                "<green><bold>▶ 다음 층 출발</bold></green>",
                List.of("<gray>다음 층: <yellow>" + next + "층</yellow> <dark_gray>(" + nextType + ")</dark_gray></gray>",
                        "<yellow>▶ 클릭해서 출발</yellow>"),
                true, -1, false, Map.of()));

        List<UUID> dead = deadList(session);
        if (dead.isEmpty()) {
            inventory.setItem(SLOT_REVIVE_FIRST, ItemUtil.create(Material.LIME_STAINED_GLASS_PANE, 1,
                    "<green>쓰러진 파티원 없음</green>",
                    List.of("<gray>모두 생존 중입니다.</gray>"), false, -1, false, Map.of()));
        } else {
            int reviveTickets = TowerItemFactory.countReviveTickets(player);
            int limit = SLOT_REVIVE_LAST - SLOT_REVIVE_FIRST + 1;
            for (int i = 0; i < dead.size() && i < limit; i++) {
                UUID targetId = dead.get(i);
                String name;
                Player target = towerService.lookupPlayer(targetId);
                name = target != null && target.getName() != null ? target.getName()
                        : (plugin.partyService() == null ? targetId.toString().substring(0, 8)
                        : plugin.partyService().nameOf(targetId));
                boolean online = target != null && target.isOnline();
                inventory.setItem(SLOT_REVIVE_FIRST + i, ItemUtil.create(Material.TOTEM_OF_UNDYING, 1,
                        "<yellow><bold>부활: " + name + "</bold></yellow>",
                        List.of("<gray>부활 티켓 1장을 소모해 <white>" + name + "</white> 님을 부활시킵니다.</gray>",
                                "<gray>체력·허기 회복 후 쉼터에서 다시 시작합니다.</gray>",
                                "<gray>내 부활 티켓: <white>" + reviveTickets + "장</white></gray>",
                                !online ? "<red>오프라인 — 부활할 수 없습니다.</red>"
                                        : reviveTickets > 0 ? "<yellow>▶ 클릭해서 부활 (티켓 1장 소모)</yellow>"
                                        : "<red>부활 티켓이 부족합니다. (출석 상점 20코인)</red>"),
                        true, -1, false, Map.of()));
            }
        }

        inventory.setItem(SLOT_LEAVE, ItemUtil.create(Material.RED_CONCRETE, 1,
                "<red><bold>🚪 탑 나가기</bold></red>",
                List.of("<gray>이번 도전을 끝내고 로비로 돌아갑니다.</gray>",
                        "<dark_gray>도달한 최고 층수는 기록됩니다.</dark_gray>"),
                false, -1, false, Map.of()));
        inventory.setItem(SLOT_CLOSE, ItemUtil.create(Material.BARRIER, 1, "<gray>닫기</gray>",
                List.of("<dark_gray>쉼터 독서대를 닫습니다.</dark_gray>"), false, -1, false, Map.of()));
        return inventory;
    }

    // ------------------------------------------------------------------
    // Events
    // ------------------------------------------------------------------

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInventoryClick(InventoryClickEvent event) {
        Inventory top = event.getView().getTopInventory();
        if (!(top.getHolder() instanceof RestHolder holder)) {
            return;
        }
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        handleClick(player, holder.session(), event.getRawSlot());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInventoryDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof RestHolder) {
            event.setCancelled(true);
        }
    }

    /** 슬롯 클릭 처리 — 반환값은 무언가 동작했는지 여부. (자동 검증에서 직접 호출) */
    public boolean handleClick(Player player, TowerService.TowerSession session, int slot) {
        if (player == null || session == null) {
            return false;
        }
        if (slot == SLOT_NEXT) {
            return towerService.nextFloorFromRest(player);
        }
        if (slot >= SLOT_REVIVE_FIRST && slot <= SLOT_REVIVE_LAST) {
            List<UUID> dead = deadList(session);
            int index = slot - SLOT_REVIVE_FIRST;
            if (index >= dead.size()) {
                return false;
            }
            towerService.revive(player, dead.get(index));
            return true;
        }
        if (slot == SLOT_LEAVE) {
            towerService.leave(player);
            return true;
        }
        if (slot == SLOT_CLOSE) {
            player.closeInventory();
            return true;
        }
        return false;
    }
}
