package com.roy.royrpg.party;

import com.roy.roycore.util.ItemUtil;
import com.roy.royrpg.RoyRPGPlugin;
import com.roy.royrpg.util.Msg;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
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
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;

/**
 * 0.6.0 {@code /roy → 🤝 파티} 27칸 GUI.
 *
 * <ul>
 *   <li>파티가 없을 때: 가운데 13번 슬롯 <b>[🤝 파티 만들기]</b> + 파티 안내(4번).</li>
 *   <li>파티가 있을 때: 10~13번 슬롯 파티원 머리(리더 👑 표시) + <b>[탈퇴]</b>(19) ·
 *       리더면 <b>[해산]</b>(25) · <b>[뒤로]</b>(22 → /roy 메인).</li>
 * </ul>
 */
public final class PartyMenu implements Listener {
    public static final int SIZE = 27;
    public static final int SLOT_INFO = 4;
    public static final int SLOT_CREATE = 13;
    public static final int SLOT_MEMBER_FIRST = 10;
    public static final int MEMBER_SLOTS = 4;
    public static final int SLOT_LEAVE = 19;
    public static final int SLOT_BACK = 22;
    public static final int SLOT_DISBAND = 25;

    private static final Material FILLER = Material.GRAY_STAINED_GLASS_PANE;
    private static final String TITLE = "<dark_aqua><bold>🤝 파티</bold></dark_aqua>";

    /** 파티 GUI 홀더. */
    public static final class PartyHolder implements InventoryHolder {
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

    public PartyMenu(RoyRPGPlugin plugin) {
        this.plugin = plugin;
    }

    // ------------------------------------------------------------------
    // Open / build
    // ------------------------------------------------------------------

    public void open(Player player) {
        if (player == null) {
            return;
        }
        Inventory inventory = createInventory(player);
        player.openInventory(inventory);
    }

    /** 27칸 GUI를 만들어 돌려줍니다(열지 않음 — 자동 검증용). */
    public Inventory createInventory(Player player) {
        PartyHolder holder = new PartyHolder();
        Inventory inventory = Bukkit.createInventory(holder, SIZE, Msg.parse(TITLE, Map.of()));
        holder.setInventory(inventory);
        ItemStack filler = ItemUtil.create(FILLER, 1, " ", List.of(), false, -1, false, Map.of());
        for (int i = 0; i < SIZE; i++) {
            inventory.setItem(i, filler);
        }
        PartyService parties = plugin.partyService();
        PartyService.Party party = player == null ? null : parties.partyOf(player.getUniqueId());
        int max = plugin.rpgConfig().partyMaxSize();
        if (player == null || party == null) {
            inventory.setItem(SLOT_INFO, icon(Material.BOOK, "<aqua><bold>파티 안내</bold></aqua>",
                    List.of("<gray>파티를 만들고 최대 " + max + "명까지 함께 플레이합니다.</gray>",
                            "<gray>· <white>/party invite [플레이어]</white> 초대 (60초)</gray>",
                            "<gray>· <white>/party accept</white> / <white>/party deny</white></gray>",
                            "<gray>· <white>/party chat &lt;메시지&gt;</white> 파티 채팅</gray>",
                            "<dark_gray>같은 파티원 피해 없음 · 처치 XP·사냥 퀘스트 공유</dark_gray>"), false));
            inventory.setItem(SLOT_CREATE, icon(Material.EMERALD_BLOCK, "<green><bold>🤝 파티 만들기</bold></green>",
                    List.of("<gray>클릭하면 1인 파티를 만듭니다.</gray>",
                            "<gray>최대 " + max + "명 · 반경 "
                                    + Math.round(plugin.rpgConfig().partyShareRadius()) + "블록 공유</gray>",
                            "<yellow>클릭 → 파티 생성</yellow>"), true));
            inventory.setItem(SLOT_BACK, backButton());
            return inventory;
        }

        int count = party.size();
        String leaderName = parties.nameOf(party.leader());
        inventory.setItem(SLOT_INFO, icon(Material.BOOK, "<gold><bold>🤝 파티 정보</bold></gold>",
                List.of("<gray>인원 <white>" + count + "/" + max + "</white> · 리더 <white>" + leaderName + "</white></gray>",
                        "<gray>처치 XP 배율 <white>" + PartyService.formatMultiplier(plugin.rpgConfig().partyXpMultiplier(count))
                                + "</white> · 공유 반경 <white>" + Math.round(plugin.rpgConfig().partyShareRadius()) + "블록</white></gray>",
                        "<gray>· <white>/party invite [플레이어]</white> 초대</gray>",
                        "<dark_gray>초대는 " + Math.max(1L, plugin.rpgConfig().partyInviteExpireMillis() / 1000L) + "초 안에 수락해야 합니다.</dark_gray>"), true));

        List<PartyService.PartyMate> mates = parties.memberViews(player);
        for (int i = 0; i < Math.min(mates.size(), MEMBER_SLOTS); i++) {
            PartyService.PartyMate mate = mates.get(i);
            List<String> lore = new ArrayList<>();
            lore.add(mate.leader() ? "<gold>👑 파티 리더</gold>" : "<gray>파티원</gray>");
            lore.add(mate.online() ? "<green>● 온라인</green>" : "<dark_gray>○ 오프라인</dark_gray>");
            if (mate.online() && mate.player().getWorld() != null) {
                lore.add("<gray>월드: <white>" + mate.player().getWorld().getName() + "</white></gray>");
            }
            if (mate.uuid().equals(player.getUniqueId())) {
                lore.add("<dark_gray>(나)</dark_gray>");
            }
            String nameLine = mate.leader()
                    ? "<gold><bold>👑 " + mate.name() + "</bold></gold> <gray>(리더)</gray>"
                    : "<white><bold>" + mate.name() + "</bold></white>";
            inventory.setItem(SLOT_MEMBER_FIRST + i, playerHead(mate.player(), nameLine, lore, mate.leader()));
        }

        boolean isLeader = party.isLeader(player.getUniqueId());
        inventory.setItem(SLOT_LEAVE, icon(Material.IRON_DOOR, "<red><bold>[탈퇴]</bold></red>",
                List.of("<gray>파티에서 나갑니다.</gray>",
                        isLeader && count > 1 ? "<gray>리더가 나가면 다음 파티원이 새 리더가 됩니다.</gray>"
                                : "<gray>혼자면 파티가 해산됩니다.</gray>"), false));
        if (isLeader) {
            inventory.setItem(SLOT_DISBAND, icon(Material.TNT, "<dark_red><bold>[해산]</bold></dark_red>",
                    List.of("<gray>파티를 해산합니다.</gray>", "<dark_gray>리더 전용 · 모든 파티원에게 알립니다.</dark_gray>"), false));
        } else {
            inventory.setItem(SLOT_DISBAND, icon(Material.BARRIER, "<gray><bold>[해산] 리더 전용</bold></gray>",
                    List.of("<dark_gray>파티 해산은 리더만 할 수 있습니다.</dark_gray>"), false));
        }
        inventory.setItem(SLOT_BACK, backButton());
        return inventory;
    }

    private static ItemStack icon(Material material, String name, List<String> lore, boolean glow) {
        return ItemUtil.create(material, 1, name, lore, glow, -1, false, Map.of());
    }

    private static ItemStack backButton() {
        return icon(Material.ARROW, "<gray>뒤로</gray>", List.of("<dark_gray>/roy 메인으로 돌아갑니다.</dark_gray>"), false);
    }

    private ItemStack playerHead(Player owner, String name, List<String> lore, boolean glow) {
        ItemStack head = icon(Material.PLAYER_HEAD, name, lore, glow);
        if (owner == null) {
            return head;
        }
        ItemMeta meta = head.getItemMeta();
        if (meta instanceof SkullMeta skull) {
            try {
                skull.setOwningPlayer(owner);
                head.setItemMeta(skull);
            } catch (RuntimeException ignored) {
                // 테스트 프록시 등 실제 CraftPlayer가 아니면 기본 머리로 둡니다.
            }
        }
        return head;
    }

    // ------------------------------------------------------------------
    // Events
    // ------------------------------------------------------------------

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInventoryClick(InventoryClickEvent event) {
        Inventory top = event.getView().getTopInventory();
        if (!(top.getHolder() instanceof PartyHolder holder)) {
            return;
        }
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        int rawSlot = event.getRawSlot();
        if (rawSlot < 0 || rawSlot >= top.getSize()) {
            return;
        }
        handleClick(player, holder, rawSlot);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInventoryDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof PartyHolder) {
            event.setCancelled(true);
        }
    }

    /** 슬롯 클릭 처리 — 반환값은 무언가 동작했는지 여부. (자동 검증에서 직접 호출) */
    public boolean handleClick(Player player, PartyHolder holder, int slot) {
        if (player == null || holder == null || slot < 0 || slot >= SIZE) {
            return false;
        }
        PartyService parties = plugin.partyService();
        PartyService.Party party = parties.partyOf(player.getUniqueId());
        if (slot == SLOT_BACK) {
            plugin.royMenu().openMain(player);
            return true;
        }
        if (slot == SLOT_CREATE && party == null) {
            parties.create(player);
            open(player);
            return true;
        }
        if (slot == SLOT_LEAVE && party != null) {
            parties.leave(player);
            open(player);
            return true;
        }
        if (slot == SLOT_DISBAND && party != null) {
            parties.disband(player);
            open(player);
            return true;
        }
        return false;
    }
}
