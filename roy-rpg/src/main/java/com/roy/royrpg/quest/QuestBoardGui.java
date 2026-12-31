package com.roy.royrpg.quest;

import com.roy.roycore.RoyCorePlugin;
import com.roy.roycore.town.TownBoardInteractEvent;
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

/**
 * 0.5.0 마을 게시판(등록된 독서대) GUI — 27칸.
 *
 * <p>RoyCore가 <b>등록된 마을 게시판 독서대</b>를 우클릭했을 때만 발행하는
 * {@link TownBoardInteractEvent}를 받아 열립니다. 일반 독서대는 열리지 않습니다.
 * GUI에서 달성된 퀘스트를 클릭하면 {@link QuestService#claim(Player, int)}로 출석 코인을 받습니다.</p>
 */
public final class QuestBoardGui implements Listener {
    public static final int SIZE = 27;
    public static final int SLOT_QUEST_1 = 10;
    public static final int SLOT_QUEST_2 = 12;
    public static final int SLOT_INFO = 14;
    public static final int SLOT_NOTICE = 16;
    /** 0.12.1: 무료 리롤 버튼 (하단 왼쪽, 닫기 22 바로 옆) · 0.14.2 하루 기본 2회. */
    public static final int SLOT_REROLL = 20;
    public static final int SLOT_CLOSE = 22;

    private static final Material FILLER = Material.GRAY_STAINED_GLASS_PANE;
    private static final String TITLE = "<dark_aqua><bold>📜 마을 게시판</bold></dark_aqua> <gray>· 오늘의 퀘스트</gray>";

    /** 마을 게시판 GUI 홀더. {@code fromBoard}는 등록된 독서대에서 열렸는지 나타냅니다. */
    public static final class BoardHolder implements InventoryHolder {
        private final boolean fromBoard;
        private Inventory inventory;

        public BoardHolder(boolean fromBoard) {
            this.fromBoard = fromBoard;
        }

        public boolean fromBoard() {
            return fromBoard;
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
    private final QuestService questService;

    public QuestBoardGui(RoyRPGPlugin plugin, QuestService questService) {
        this.plugin = plugin;
        this.questService = questService;
    }

    // ------------------------------------------------------------------
    // Open / build
    // ------------------------------------------------------------------

    /** 등록된 마을 게시판 독서대에서만 호출됩니다. */
    public void open(Player player) {
        open(player, true);
    }

    public void open(Player player, boolean fromBoard) {
        if (player == null) {
            return;
        }
        Inventory inventory = createInventory(player, fromBoard);
        player.openInventory(inventory);
    }

    /** 27칸 GUI를 만들어 돌려줍니다(열지 않음 — 자동 검증용). */
    public Inventory createInventory(Player player, boolean fromBoard) {
        BoardHolder holder = new BoardHolder(fromBoard);
        Inventory inventory = Bukkit.createInventory(holder, SIZE, Msg.parse(TITLE, Map.of()));
        holder.setInventory(inventory);
        ItemStack filler = ItemUtil.create(FILLER, 1, " ", List.of(), false, -1, false, Map.of());
        for (int i = 0; i < SIZE; i++) {
            inventory.setItem(i, filler);
        }
        List<DailyQuest> quests = questService.quests(player);
        DailyQuest first = findSlot(quests, QuestService.SLOT_HUNT);
        DailyQuest second = findSlot(quests, QuestService.SLOT_RANDOM);
        if (first != null) {
            inventory.setItem(SLOT_QUEST_1, questIcon(first));
        }
        if (second != null) {
            inventory.setItem(SLOT_QUEST_2, questIcon(second));
        }
        long balance = RoyCorePlugin.instanceOrNull() == null ? 0L : RoyCorePlugin.getInstance().getBalance(player.getUniqueId());
        inventory.setItem(SLOT_INFO, ItemUtil.create(Material.GOLD_NUGGET, 1, "<gold><bold>오늘의 보상</bold></gold>",
                List.of("<gray>완료한 퀘스트를 여기서 클릭해 보상을 받으세요.</gray>",
                        "<gray>보상: <gold>출석 코인</gold> (퀘스트마다 다름)</gray>",
                        "<gray>내 잔액: <gold>" + balance + " 코인</gold></gray>"),
                true, -1, false, Map.of()));
        inventory.setItem(SLOT_NOTICE, ItemUtil.create(Material.BOOK, 1, "<aqua>일일 퀘스트 안내</aqua>",
                List.of("<gray>매일 <white>05:00 KST</white>에 새 퀘스트 2개가 생성됩니다.</gray>",
                        "<gray>· 슬롯 1: 사냥 고정 (Frontier 전용)</gray>",
                        "<gray>· 슬롯 2: 채집(광석·벌목·낚시) · 농사 · 정예 토벌 랜덤</gray>",
                        "<gray>· 슬롯 2는 하루 <white>" + questService.rerollLimit() + "회</white> 무료 리롤할 수 있습니다 (하단 🔄 버튼).</gray>",
                        "<dark_gray>사냥·채집은 Frontier 월드에서만, 농사는 분리 월드 제외 전 월드에서 인정됩니다.</dark_gray>",
                        "<dark_gray>정예 토벌은 클릭해 토벌 나침반을 받아 진행합니다.</dark_gray>"),
                false, -1, false, Map.of()));
        // 0.12.1: 하단 리롤 버튼 — 남은 횟수/잠금 사유를 표시합니다.
        inventory.setItem(SLOT_REROLL, rerollIcon(player, second));
        inventory.setItem(SLOT_CLOSE, ItemUtil.create(Material.BARRIER, 1, "<gray>닫기</gray>",
                List.of("<dark_gray>게시판을 닫습니다.</dark_gray>"), false, -1, false, Map.of()));
        return inventory;
    }

    /**
     * 0.12.1: 리롤 버튼 아이콘 — 사용 가능하면 초록색 염료(🔄 오늘의 미션 리롤 (남은/한도 · 예: 2/2 → 1/2 → 0/2)),
     * 사용 완료 · 완료 가능 · 수령 완료 · 기능 꺼짐이면 회색 염료로 잠금 안내를 표시합니다.
     * 0.14.2: 남은 횟수·한도는 config quests.daily.reroll-limit(기본 2)을 그대로 따라 동적으로 표시합니다.
     */
    private ItemStack rerollIcon(Player player, DailyQuest second) {
        int limit = questService.rerollLimit();
        int used = questService.rerollUsedCount(player);
        boolean unlimited = questService.rerollUnlimited(player);
        int remaining = unlimited ? limit : Math.max(0, limit - used);
        String count = unlimited ? "OP 무제한" : remaining + "/" + limit;
        List<String> lore = new ArrayList<>();
        if (!questService.rerollEnabled()) {
            lore.add("<gray>지금은 일일 미션 리롤 기능이 꺼져 있습니다.</gray>");
            return lockedRerollIcon(count, lore);
        }
        if (second != null && second.claimed()) {
            lore.add("<gray>이미 보상을 받은 미션은 리롤할 수 없습니다.</gray>");
            return lockedRerollIcon(count, lore);
        }
        if (second != null && second.completed()) {
            lore.add("<yellow>완료할 수 있는 미션은 리롤할 수 없습니다.</yellow> <gray>보상을 먼저 받아 주세요.</gray>");
            return lockedRerollIcon(count, lore);
        }
        if (!unlimited && used >= limit) {
            lore.add("<gray>오늘 리롤 횟수(" + limit + "회)를 모두 사용했습니다.</gray>");
            lore.add("<dark_gray>다음 리롤은 매일 05:00 KST에 다시 채워집니다.</dark_gray>");
            return lockedRerollIcon(count, lore);
        }
        lore.add("<gray>오늘의 슬롯 2 랜덤 미션을 <white>다른 종류</white>로 무료 변경합니다.</gray>");
        lore.add("<gray>· 오늘 남은 리롤: <white>" + remaining + "/" + limit + "</white></gray>");
        lore.add("<gray>· 현재 미션: <white>" + (second == null ? "없음" : second.type().displayName()) + "</white></gray>");
        lore.add("<gray>· 새 미션은 진행도 0부터 다시 시작합니다.</gray>");
        if (second != null && second.type() == QuestType.WAVE_CLEAR) {
            lore.add("<dark_gray>이미 받은 도전장의 뿔피리는 회수하지 않습니다.</dark_gray>");
        } else {
            lore.add("<dark_gray>웨이브 돌파가 나오면 도전장의 뿔피리를 1개 지급합니다.</dark_gray>");
        }
        if (unlimited) {
            lore.add("<dark_gray>OP: 오늘 사용 " + used + "회 · 횟수 제한 없음</dark_gray>");
        }
        lore.add("<green>▶ 클릭해서 리롤하기</green>");
        return ItemUtil.create(Material.LIME_DYE, 1,
                "<green><bold>🔄 오늘의 미션 리롤</bold></green> <white>(" + count + ")</white>",
                lore, true, -1, false, Map.of());
    }

    private static ItemStack lockedRerollIcon(String count, List<String> lore) {
        return ItemUtil.create(Material.GRAY_DYE, 1,
                "<gray><bold>🔄 오늘의 미션 리롤</bold></gray> <dark_gray>(" + count + ")</dark_gray>",
                lore, false, -1, false, Map.of());
    }

    private static DailyQuest findSlot(List<DailyQuest> quests, int slot) {
        for (DailyQuest quest : quests) {
            if (quest.slot() == slot) {
                return quest;
            }
        }
        return null;
    }

    /** 퀘스트 1개의 아이콘 — 게시판 GUI와 /roy 일일 퀘스트 화면에서 함께 사용합니다. */
    public static ItemStack questIcon(DailyQuest quest) {
        if (quest == null) {
            return ItemUtil.create(Material.PAPER, 1, "<gray>퀘스트 없음</gray>", List.of(), false, -1, false, Map.of());
        }
        List<String> lore = new ArrayList<>();
        lore.add("<gray>" + quest.targetName() + " <white>" + quest.progress() + "</white><gray>/"
                + quest.goal() + " " + unit(quest.type()) + "</gray>");
        if (quest.type().frontierOnly()) {
            lore.add("<dark_gray>인정 월드: Frontier</dark_gray>");
        } else {
            lore.add("<dark_gray>인정 월드: 분리 월드 제외 전 월드</dark_gray>");
        }
        lore.add("<gold>보상: " + quest.reward() + " 코인</gold>");
        if (quest.claimed()) {
            lore.add("<green>✔ 보상을 받은 퀘스트입니다.</green>");
        } else if (quest.completed()) {
            lore.add("<yellow>▶ 클릭해서 보상 " + quest.reward() + " 코인을 받으세요!</yellow>");
        } else if (quest.type() == QuestType.ELITE_HUNT) {
            lore.add("<aqua>▶ 클릭 → 토벌 나침반 받기 (Frontier)</aqua>");
        } else if (quest.type() == QuestType.WAVE_CLEAR) {
            lore.add("<aqua>▶ Frontier 보호 구역 밖에서 도전장의 뿔피리를 우클릭해 Wave를 클리어하세요.</aqua>");
        } else {
            lore.add("<gray>목표 달성 시 마을 게시판(독서대)에서 보상을 받으세요.</gray>");
        }
        String color = quest.claimed() ? "<gray>" : quest.completed() ? "<gold><bold>" : "<aqua><bold>";
        String close = quest.claimed() ? "</gray>" : quest.completed() ? "</bold></gold>" : "</bold></aqua>";
        String statusColor = quest.claimed() ? "<green>" : quest.completed() ? "<yellow>" : "<gray>";
        String name = color + quest.type().displayName() + close + " " + statusColor + "[" + quest.statusLabel() + "]" + "</" + tag(statusColor) + ">";
        return ItemUtil.create(quest.type().icon(), 1, name, lore, quest.claimable(), -1, false, Map.of());
    }

    private static String tag(String miniTag) {
        return miniTag.replace("<", "").replace(">", "");
    }

    public static String unit(QuestType type) {
        return switch (type) {
            case HUNT -> "마리 처치";
            case MINING -> "개 채굴";
            case LUMBER -> "개 벌목";
            case FISHING -> "마리 낚기";
            case FARMING -> "개 수확";
            case ELITE_HUNT -> "마리 토벌";
            case WAVE_CLEAR -> "회 돌파";
        };
    }

    // ------------------------------------------------------------------
    // Events
    // ------------------------------------------------------------------

    /** 등록된 마을 게시판 독서대 우클릭(RoyCore TownBoardInteractEvent) → 일일 퀘스트 GUI 열기. */
    @EventHandler(priority = EventPriority.NORMAL)
    public void onTownBoardInteract(TownBoardInteractEvent event) {
        if (event.isCancelled() || event.getPlayer() == null) {
            return;
        }
        open(event.getPlayer(), true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInventoryClick(InventoryClickEvent event) {
        Inventory top = event.getView().getTopInventory();
        if (!(top.getHolder() instanceof BoardHolder holder)) {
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
        if (event.getView().getTopInventory().getHolder() instanceof BoardHolder) {
            event.setCancelled(true);
        }
    }

    /** 슬롯 클릭 처리 — 반환값은 무언가 동작했는지 여부. (자동 검증에서 직접 호출) */
    public boolean handleClick(Player player, BoardHolder holder, int slot) {
        if (player == null || holder == null) {
            return false;
        }
        if (slot == SLOT_CLOSE) {
            player.closeInventory();
            return true;
        }
        if (slot == SLOT_REROLL) {
            // 0.12.1: 무료 리롤(0.14.2 하루 기본 2회) — 성공하면 새 미션·남은 횟수를 보여 주기 위해 게시판을 다시 그립니다.
            QuestService.RerollResult result = questService.reroll(player);
            if (result == QuestService.RerollResult.REROLLED) {
                open(player, holder.fromBoard());
            }
            return true;
        }
        if (slot == SLOT_QUEST_1 || slot == SLOT_QUEST_2) {
            if (!holder.fromBoard()) {
                // 마을 게시판(등록된 독서대) 밖에서 만든 화면에서는 수령 불가.
                Msg.send(player, plugin, "quest-claim-at-board", Map.of());
                return true;
            }
            int questSlot = slot == SLOT_QUEST_1 ? QuestService.SLOT_HUNT : QuestService.SLOT_RANDOM;
            DailyQuest quest = questService.quest(player, questSlot);
            if (quest != null && quest.type() == QuestType.ELITE_HUNT && !quest.claimed() && !quest.completed()) {
                // 0.7.0: 미달성 정예 토벌 클릭 → 보상 수령이 아니라 현상수배(토벌 나침반) 시작
                if (plugin.bountyService() != null) {
                    plugin.bountyService().requestBounty(player, quest);
                }
                return true;
            }
            QuestService.ClaimResult result = questService.claim(player, questSlot);
            if (result == QuestService.ClaimResult.CLAIMED) {
                // 보상 수령 후 잔액 표시 갱신을 위해 다시 그립니다.
                open(player, true);
            }
            return true;
        }
        return false;
    }
}
