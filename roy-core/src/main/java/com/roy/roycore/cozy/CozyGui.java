package com.roy.roycore.cozy;

import com.roy.roycore.RoyCorePlugin;
import com.roy.roycore.util.ItemUtil;
import com.roy.roycore.util.Text;
import com.roy.roycore.zone.Zone;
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
 * RoyCore 1.8.0 — 아늑함(Cozy) 27칸 GUI ({@code /roycore cozy}).
 *
 * <pre>
 *  [ ][ ][ ][ ][정보][ ][ ][ ][ ]
 *  [ ][ ][앵커][ ][재측정][ ][닫기][ ][ ]
 *  [ ][ ][ ][ ][보너스 4종: 공격·방어·기동·경험치][ ][ ]
 * </pre>
 *
 * <ul>
 *   <li>정보(4): 현재 집 등급/점수/범주별 내역/지붕·채광 체크 상태/앵커/마지막 측정/활성 보너스.</li>
 *   <li>앵커(11): 「현재 침대 앵커 등록」 — 미등록·변경 모두 가능.</li>
 *   <li>재측정(13): 수동 스캔(60초 쿨다운 표시).</li>
 *   <li>외출 보너스 20~23: 현재 활성 보너스·남은 시간·오늘 남은 횟수 X/2 표시.</li>
 * </ul>
 */
public final class CozyGui implements Listener {
    public static final int SIZE = 27;
    public static final int SLOT_INFO = 4;
    public static final int SLOT_ANCHOR = 11;
    public static final int SLOT_RESCAN = 13;
    public static final int SLOT_CLOSE = 15;
    public static final int SLOT_BOON_ATTACK = 20;
    public static final int SLOT_BOON_DEFENSE = 21;
    public static final int SLOT_BOON_MOBILITY = 22;
    public static final int SLOT_BOON_XP = 23;

    public static final String TITLE = "<gradient:#7f5af0:#2cb67d><bold>🏡 아늑함</bold></gradient>";

    private final RoyCorePlugin plugin;
    private final CozyService service;

    public CozyGui(RoyCorePlugin plugin, CozyService service) {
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

    // ------------------------------------------------------------------
    // 열기 · 구성
    // ------------------------------------------------------------------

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
        Zone zone = player == null ? null : service.findCozyZone(player);
        CozyStatus st = zone == null ? null : service.statusOf(zone);
        inv.setItem(SLOT_INFO, infoIcon(st));
        inv.setItem(SLOT_ANCHOR, anchorIcon(st));
        inv.setItem(SLOT_RESCAN, rescanIcon(zone, st));
        inv.setItem(SLOT_CLOSE, icon(Material.BARRIER, "<yellow>닫기</yellow>", List.of(), false));
        inv.setItem(SLOT_BOON_ATTACK, boonIcon(CozyBoon.ATTACK, st));
        inv.setItem(SLOT_BOON_DEFENSE, boonIcon(CozyBoon.DEFENSE, st));
        inv.setItem(SLOT_BOON_MOBILITY, boonIcon(CozyBoon.MOBILITY, st));
        inv.setItem(SLOT_BOON_XP, boonIcon(CozyBoon.XP, st));
        return inv;
    }

    private static ItemStack icon(Material material, String name, List<String> lore, boolean glow) {
        return ItemUtil.create(material, 1, name, lore, glow, -1, false, Map.of());
    }

    private ItemStack infoIcon(CozyStatus st) {
        if (st == null) {
            return icon(Material.RED_BED, "<yellow><bold>🏡 아늑함</bold></yellow>",
                    List.of("<gray>코지 월드(기본 Homestead)에 본인 개인 구역이 없습니다.</gray>",
                            "<gray>먼저 <white>/roycore zone</white>으로 구역을 만드세요.</gray>"), false);
        }
        long now = System.currentTimeMillis();
        CozyDetail d = st.detail == null ? CozyDetail.EMPTY : st.detail;
        String tierName = service.tierText(st.tier);
        List<String> lore = new ArrayList<>();
        lore.add("<gray>점수: <white>" + st.score + "</white>/100</gray>");
        if (st.tier < CozyService.TIER_MAX) {
            int next = st.tier + 1;
            int need = Math.max(0, service.tierMinScore(next) - st.score);
            lore.add("<gray>다음 등급(" + service.tierText(next) + ")까지 <yellow>" + need + "점</yellow></gray>");
        } else {
            lore.add("<gold>최고 등급 달성!</gold>");
        }
        lore.add("");
        lore.add(st.hasRoof
                ? "<green>✔ 지붕·채광 충족</green> <gray>(덮개 " + Math.round(d.coverage() * 100.0) + "% · 블록광 " + d.anchorLight() + ")</gray>"
                : "<red>✘ 지붕·채광 미달 — Lv.0 고정</red> <gray>(덮개 " + Math.round(d.coverage() * 100.0) + "% · 블록광 " + d.anchorLight() + ")</gray>");
        lore.add("<gray>· 조명: <white>" + d.lightKinds() + "</white>/" + service.maxKinds(CozyClassifier.Category.LIGHT)
                + "종 · +<yellow>" + d.lightPoints() + "</yellow>점</gray>");
        lore.add("<gray>· 가구·수납·작업: <white>" + d.furnitureKinds() + "</white>/" + service.maxKinds(CozyClassifier.Category.FURNITURE)
                + "종 · +<yellow>" + d.furniturePoints() + "</yellow>점</gray>");
        lore.add("<gray>· 장식·식물: <white>" + d.decorationKinds() + "</white>/" + service.maxKinds(CozyClassifier.Category.DECORATION)
                + "종 · +<yellow>" + d.decorationPoints() + "</yellow>점</gray>");
        lore.add("<gray>· 구조 다양성: <white>" + d.structureKinds() + "</white>/" + service.maxKinds(CozyClassifier.Category.STRUCTURE)
                + "종 · +<yellow>" + d.structurePoints() + "</yellow>점</gray>");
        lore.add("");
        lore.add(st.hasAnchor()
                ? "<gray>침대 앵커: <white>" + st.anchorX + ", " + st.anchorY + ", " + st.anchorZ + "</white></gray>"
                : "<red>침대 앵커 미등록</red> <gray>— 아래 「현재 침대 앵커 등록」</gray>");
        if (st.lastScanAt > 0L) {
            lore.add("<gray>마지막 측정: <white>" + agoText(now - st.lastScanAt) + " 전</white>"
                    + (d.partial() ? " <yellow>(일부 청크 미확인)</yellow>" : "") + "</gray>");
        } else {
            lore.add("<gray>마지막 측정: <white>없음</white></gray>");
        }
        CozyBoon active = service.activeBoonOf(st);
        if (active != null) {
            lore.add("<aqua>외출 보너스: " + active.displayName() + " · 남은 시간 "
                    + CozyService.formatDuration(st.boonRemainingMillis(now)) + "</aqua>");
        } else {
            lore.add("<gray>외출 보너스: <white>없음</white></gray>");
        }
        return icon(Material.RED_BED, "<gradient:#7f5af0:#2cb67d><bold>🏡 " + tierName + "</bold></gradient>", lore, false);
    }

    private ItemStack anchorIcon(CozyStatus st) {
        List<String> lore = new ArrayList<>();
        lore.add("<gray>본인 구역 침대 위에 서 있거나</gray>");
        lore.add("<gray>침대를 바라본 채 클릭하세요.</gray>");
        if (st != null && st.hasAnchor()) {
            lore.add("<gray>현재 앵커: <white>" + st.anchorX + ", " + st.anchorY + ", " + st.anchorZ + "</white></gray>");
            lore.add("<yellow>클릭: 현재 침대 앵커로 변경</yellow>");
        } else {
            lore.add("<gray>현재 앵커: <red>미등록</red></gray>");
            lore.add("<green>클릭: 현재 침대 앵커 등록</green>");
        }
        return icon(Material.RED_BED, "<aqua><bold>🛏 현재 침대 앵커 등록</bold></aqua>", lore, false);
    }

    private ItemStack rescanIcon(Zone zone, CozyStatus st) {
        List<String> lore = new ArrayList<>();
        if (zone == null) {
            lore.add("<gray>본인 구역이 없습니다.</gray>");
        } else if (st == null || !st.hasAnchor()) {
            lore.add("<red>먼저 침대 앵커를 등록하세요.</red>");
        } else if (service.isScanning(zone.id())) {
            lore.add("<yellow>측정 중...</yellow>");
        } else {
            long remaining = service.manualCooldownRemainingMillis(zone.id());
            if (remaining > 0L) {
                long seconds = (remaining + 999L) / 1000L;
                lore.add("<gray>다음 측정까지 <yellow>" + seconds + "초</yellow></gray>");
            } else {
                lore.add("<green>클릭: 지금 점수를 다시 측정합니다.</green>");
            }
            lore.add("<gray>주변 " + (service.scanRadius() * 2 + 1) + "×" + (service.scanYBelow() + service.scanYAbove() + 1)
                    + "×" + (service.scanRadius() * 2 + 1) + " 블록 · 일부 청크는 건너뜁니다.</gray>");
        }
        return icon(Material.SPYGLASS, "<green><bold>🔄 다시 측정</bold></green>", lore, false);
    }

    private ItemStack boonIcon(CozyBoon boon, CozyStatus st) {
        long now = System.currentTimeMillis();
        int minTier = service.minTierFor(boon);
        List<String> lore = new ArrayList<>();
        lore.add("<white>" + service.boonSummary(boon) + "</white>");
        lore.add("<gray>지속 " + Math.max(1, service.durationSecondsFor(st == null ? 0 : st.tier) / 60) + "분"
                + (boon == CozyBoon.XP ? " · <gold>Lv." + minTier + " 전용</gold>" : " · Lv." + minTier + " 이상")
                + "</gray>");
        boolean active = st != null && st.isBoonActive(now) && boon.id().equalsIgnoreCase(st.boonType);
        lore.add("");
        if (st == null) {
            lore.add("<red>본인 구역이 없습니다.</red>");
        } else {
            int used = service.usesToday(st);
            int limit = service.boonDailyUses();
            lore.add("<gray>오늘 남은 횟수: <yellow>" + Math.max(0, limit - used) + "</yellow>/" + limit + "</gray>");
            if (active) {
                lore.add("<green>활성 중 · 남은 시간 " + CozyService.formatDuration(st.boonRemainingMillis(now)) + "</green>");
            } else {
                String reason = service.boonBlockReason(st, boon);
                if (reason == null) {
                    lore.add("<green>클릭: 이 보너스를 선택합니다</green>");
                } else if ("cozy-boon-tier-locked".equals(reason)) {
                    lore.add("<red>Lv." + minTier + " 이상 필요</red>");
                } else if ("cozy-boon-limit".equals(reason)) {
                    lore.add("<red>오늘 횟수 소진</red> <gray>(05:00 KST 초기화)</gray>");
                } else if ("cozy-boon-not-charged".equals(reason)) {
                    lore.add("<yellow>취침으로 충전 필요</yellow> <gray>(Lv." + service.boonMinTier() + "+ 본인 구역 침대)</gray>");
                } else {
                    lore.add("<red>Lv." + service.boonMinTier() + " 이상 필요</red>");
                }
            }
        }
        String name = boon.displayName() + (boon == CozyBoon.XP ? " <gray>(Lv." + minTier + " 전용)</gray>" : "");
        return icon(boon.icon(), name, lore, active);
    }

    private static String agoText(long millis) {
        long seconds = Math.max(0L, millis / 1000L);
        if (seconds < 60L) {
            return seconds + "초";
        }
        long minutes = seconds / 60L;
        if (minutes < 60L) {
            return minutes + "분";
        }
        long hours = minutes / 60L;
        return hours + "시간 " + (minutes % 60L) + "분";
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
        switch (rawSlot) {
            case SLOT_CLOSE -> {
                return true;
            }
            case SLOT_ANCHOR -> {
                service.registerAnchor(player);
                open(player);
                return true;
            }
            case SLOT_RESCAN -> {
                service.manualScan(player);
                open(player);
                return true;
            }
            case SLOT_BOON_ATTACK -> {
                service.activateBoon(player, CozyBoon.ATTACK);
                open(player);
                return true;
            }
            case SLOT_BOON_DEFENSE -> {
                service.activateBoon(player, CozyBoon.DEFENSE);
                open(player);
                return true;
            }
            case SLOT_BOON_MOBILITY -> {
                service.activateBoon(player, CozyBoon.MOBILITY);
                open(player);
                return true;
            }
            case SLOT_BOON_XP -> {
                service.activateBoon(player, CozyBoon.XP);
                open(player);
                return true;
            }
            default -> {
                return false;
            }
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
