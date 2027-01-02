package com.roy.roycore.zone;

import com.roy.roycore.RoyCorePlugin;
import com.roy.roycore.util.ItemUtil;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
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
 * 1.7.0 개인 구역 GUI 모음.
 *
 * <ul>
 *   <li>내 구역 메인: 입구 지정 · 크기 확장 · 멤버·권한 · 방문권 발행 · 방문자 현황/강제 퇴장 · 이전 · 삭제(확인 단계)</li>
 *   <li>구역 만들기: 지정 막대 받기 · 선택 초기화 · 선택한 자리로 생성</li>
 *   <li>OP 관리자 GUI: 기본 크기 · 확장 크기 · 확장 코인 · 최대 크기 · 일일 방문권 한도 · 방문권 유지 시간 · 스폰 보호 반경 · 전체 구역 목록/강제 삭제</li>
 * </ul>
 */
public final class ZoneGui implements Listener {
    public enum View {
        MAIN, CREATE, MEMBERS, MEMBER_EDIT, TICKETS, VISITORS, DELETE_CONFIRM, MOVE_CONFIRM,
        ADMIN, ADMIN_ZONES, ADMIN_DELETE_CONFIRM
    }

    // 내 구역 메인 (45칸)
    public static final int MAIN_SIZE = 45;
    public static final int MAIN_INFO = 4;
    public static final int MAIN_ENTRANCE = 10;
    public static final int MAIN_EXPAND = 12;
    public static final int MAIN_MEMBERS = 14;
    public static final int MAIN_TICKETS = 16;
    // 1.8.0: 명령어로만 있던 기능 버튼 추가 (기존 슬롯 유지 · 빈 슬롯 19/21/23)
    public static final int MAIN_SHOW = 19;
    public static final int MAIN_VISITORS = 20;
    public static final int MAIN_INFO_DETAIL = 21;
    public static final int MAIN_MOVE = 22;
    public static final int MAIN_GUESTBOOK = 23;
    public static final int MAIN_DELETE = 24;
    public static final int MAIN_CLOSE = 44;

    // 구역 만들기 (27칸)
    public static final int CREATE_SIZE = 27;
    public static final int CREATE_INFO = 4;
    public static final int CREATE_WAND = 10;
    public static final int CREATE_CLEAR = 12;
    public static final int CREATE_CONFIRM = 14;
    // 1.8.0: 선택 영역 경계 파티클 미리보기 버튼 (빈 슬롯 16)
    public static final int CREATE_PREVIEW = 16;
    public static final int CREATE_CLOSE = 22;

    // 멤버·권한 (54칸)
    public static final int MEMBERS_SIZE = 54;
    public static final int MEMBERS_INFO = 4;
    public static final int MEMBERS_BACK = 45;
    public static final int MEMBERS_CLOSE = 53;

    // 멤버 권한 상세 (27칸)
    public static final int MEMBER_EDIT_SIZE = 27;
    public static final int MEMBER_EDIT_INFO = 4;
    public static final int MEMBER_EDIT_DOOR = 10;
    public static final int MEMBER_EDIT_CHEST = 12;
    public static final int MEMBER_EDIT_REMOVE = 14;
    public static final int MEMBER_EDIT_BACK = 22;

    // 방문권 발행 (54칸)
    public static final int TICKETS_SIZE = 54;
    public static final int TICKETS_INFO = 4;
    public static final int TICKETS_SELF = 10;
    public static final int TICKETS_BACK = 45;
    public static final int TICKETS_CLOSE = 53;

    // 방문자 현황 (54칸)
    public static final int VISITORS_SIZE = 54;
    public static final int VISITORS_INFO = 4;
    public static final int VISITORS_BACK = 45;
    public static final int VISITORS_CLOSE = 53;

    // 삭제·이전 확인 (27칸)
    public static final int CONFIRM_SIZE = 27;
    public static final int CONFIRM_INFO = 4;
    public static final int CONFIRM_YES = 11;
    public static final int CONFIRM_NO = 15;

    // OP 관리자 (45칸)
    public static final int ADMIN_SIZE = 45;
    public static final int ADMIN_INFO = 4;
    public static final int ADMIN_SETTINGS_START = 10;
    public static final int ADMIN_ZONE_LIST = 20;
    public static final int ADMIN_RESET = 24;
    public static final int ADMIN_CLOSE = 44;

    // OP 전체 구역 목록 (54칸)
    public static final int ADMIN_ZONES_SIZE = 54;
    public static final int ADMIN_ZONES_BACK = 45;
    public static final int ADMIN_ZONES_CLOSE = 53;

    private static final String TITLE_MAIN = "<gradient:#7f5af0:#2cb67d><bold>🏠 내 구역</bold></gradient> <gray>· {owner}</gray>";
    private static final String TITLE_CREATE = "<dark_aqua><bold>🏠 구역 만들기</bold></dark_aqua>";
    private static final String TITLE_MEMBERS = "<dark_aqua><bold>👥 멤버·권한 관리</bold></dark_aqua>";
    private static final String TITLE_MEMBER_EDIT = "<dark_aqua><bold>👥 {player} 권한</bold></dark_aqua>";
    private static final String TITLE_TICKETS = "<dark_aqua><bold>🎫 방문권 발행</bold></dark_aqua>";
    private static final String TITLE_VISITORS = "<dark_aqua><bold>👀 방문자 현황 · 강제 퇴장</bold></dark_aqua>";
    private static final String TITLE_DELETE = "<red><bold>⚠ 구역 삭제 확인</bold></red>";
    private static final String TITLE_MOVE = "<red><bold>⚠ 구역 이전 확인</bold></red>";
    private static final String TITLE_ADMIN = "<gold><bold>🛠 구역 관리자 설정</bold></gold>";
    private static final String TITLE_ADMIN_ZONES = "<gold><bold>🗂 전체 구역 목록</bold></gold>";
    private static final String TITLE_ADMIN_DELETE = "<red><bold>⚠ 강제 삭제 확인</bold></red>";

    private final RoyCorePlugin plugin;
    private final ZoneService service;

    public ZoneGui(RoyCorePlugin plugin, ZoneService service) {
        this.plugin = plugin;
        this.service = service;
    }

    private static final class Holder implements InventoryHolder {
        final View view;
        final int zoneId;
        final UUID targetUuid;
        final Map<Integer, UUID> dynamicSlots = new HashMap<>();
        final Map<Integer, Integer> zoneSlots = new HashMap<>();
        private Inventory inventory;

        Holder(View view, int zoneId, UUID targetUuid) {
            this.view = view;
            this.zoneId = zoneId;
            this.targetUuid = targetUuid;
        }

        void setInventory(Inventory inventory) {
            this.inventory = inventory;
        }

        @Override
        public Inventory getInventory() {
            return Objects.requireNonNull(inventory, "inventory");
        }
    }

    public View viewOf(Inventory top) {
        if (top != null && top.getHolder() instanceof Holder holder) {
            return holder.view;
        }
        return null;
    }

    public int zoneIdOf(Inventory top) {
        if (top != null && top.getHolder() instanceof Holder holder) {
            return holder.zoneId;
        }
        return -1;
    }

    private Inventory prepare(Holder holder, int size, String title) {
        Inventory inventory = Bukkit.createInventory(holder, size, com.roy.roycore.util.Text.parse(title));
        holder.setInventory(inventory);
        ItemStack filler = ItemUtil.create(Material.GRAY_STAINED_GLASS_PANE, 1, " ", List.of(), false, -1, false, Map.of());
        for (int i = 0; i < size; i++) {
            inventory.setItem(i, filler);
        }
        return inventory;
    }

    private static ItemStack icon(Material material, String name, List<String> lore, boolean glow) {
        return ItemUtil.create(material, 1, name, lore, glow, -1, false, Map.of());
    }

    // ------------------------------------------------------------------
    // 열기 (진입점)
    // ------------------------------------------------------------------

    /** /roycore zone — 현재 월드에 내 구역이 있으면 메인 GUI, 없으면 구역 만들기 GUI. */
    public void openMain(Player player) {
        if (player == null) {
            return;
        }
        Zone zone = player.getWorld() == null ? null : service.zoneOwnedInWorld(player, player.getWorld());
        if (zone == null) {
            openCreate(player);
            return;
        }
        openZoneMain(player, zone.id());
    }

    public void openCreate(Player player) {
        if (player == null) {
            return;
        }
        Holder holder = new Holder(View.CREATE, 0, null);
        Inventory inv = prepare(holder, CREATE_SIZE, TITLE_CREATE);
        ZoneService.Selection sel = service.selection(player.getUniqueId());
        int base = service.baseSize();
        String worldName = player.getWorld() == null ? "?" : player.getWorld().getName();
        List<String> infoLore = new ArrayList<>();
        infoLore.add("<gray>이 월드: <white>" + worldName + "</white></gray>");
        infoLore.add("<gray>구역 가능 월드: <white>" + String.join(", ", service.allowedWorlds()) + "</white></gray>");
        infoLore.add("<gray>기본 크기: <yellow>" + base + "×" + base + "</yellow> (선택한 2점의 중앙 기준)</gray>");
        infoLore.add("<gray>1) 지정 막대를 받아 <white>좌클릭=1번</white> · <white>우클릭=2번</white> 꼭짓점</gray>");
        infoLore.add("<gray>2) 미리보기 파티클로 영역을 확인하고 <green>구역 생성</green></gray>");
        infoLore.add("<gray>현재 선택: <white>" + selectionText(sel) + "</white></gray>");
        inv.setItem(CREATE_INFO, icon(Material.MAP, "<aqua><bold>📐 구역 만들기 안내</bold></aqua>", infoLore, false));
        inv.setItem(CREATE_WAND, icon(Material.BLAZE_ROD, "<gold><bold>🪄 지정 막대 받기</bold></gold>",
                List.of("<gray>좌클릭: 1번 꼭짓점</gray>", "<gray>우클릭: 2번 꼭짓점</gray>",
                        "<gray>Y는 무시되고 X·Z 사각형 기둥으로 만들어집니다.</gray>",
                        "<yellow>클릭하면 인벤토리로 막대를 드립니다</yellow>"), true));
        inv.setItem(CREATE_CLEAR, icon(Material.LIGHT_GRAY_DYE, "<yellow><bold>선택 초기화</bold></yellow>",
                List.of("<gray>지정한 꼭짓점과 미리보기를 지웁니다.</gray>"), false));
        List<String> createLore = new ArrayList<>();
        if (sel != null && sel.complete()) {
            createLore.add("<gray>선택: <white>" + selectionText(sel) + "</white></gray>");
            createLore.add("<gray>생성 크기: <yellow>" + base + "×" + base + "</yellow></gray>");
            createLore.add("<green>클릭하면 이 자리(2점의 중앙 기준)에 구역을 만듭니다.</green>");
        } else {
            createLore.add("<red>먼저 지정 막대 2점을 지정하세요.</red>");
        }
        inv.setItem(CREATE_CONFIRM, icon(Material.LIME_CONCRETE, "<green><bold>✅ 선택한 자리로 구역 생성</bold></green>",
                createLore, true));
        List<String> previewLore = new ArrayList<>();
        if (sel != null && sel.complete()) {
            previewLore.add("<gray>선택: <white>" + selectionText(sel) + "</white></gray>");
            previewLore.add("<green>클릭하면 인벤토리를 닫고 영역 경계 파티클을 보여줍니다.</green>");
        } else {
            previewLore.add("<red>먼저 지정 막대 2점을 지정하세요.</red>");
        }
        inv.setItem(CREATE_PREVIEW, icon(Material.ENDER_EYE, "<aqua><bold>👁 선택 영역 미리보기</bold></aqua>",
                previewLore, sel != null && sel.complete()));
        inv.setItem(CREATE_CLOSE, icon(Material.ARROW, "<yellow>닫기</yellow>", List.of(), false));
        player.openInventory(inv);
    }

    private static String selectionText(ZoneService.Selection sel) {
        if (sel == null || (!sel.hasPos1 && !sel.hasPos2)) {
            return "없음";
        }
        String p1 = sel.hasPos1 ? "(" + sel.x1 + ", " + sel.z1 + ")" : "미지정";
        String p2 = sel.hasPos2 ? "(" + sel.x2 + ", " + sel.z2 + ")" : "미지정";
        return "1번 " + p1 + " · 2번 " + p2 + (sel.worldName == null ? "" : " · " + sel.worldName);
    }

    public void openZoneMain(Player player, int zoneId) {
        Zone zone = service.zoneById(zoneId);
        if (player == null || zone == null) {
            return;
        }
        if (!zone.isOwner(player.getUniqueId())) {
            service.sendResult(player, ZoneService.Result.of(ZoneService.Code.NOT_OWNER));
            return;
        }
        Holder holder = new Holder(View.MAIN, zoneId, null);
        Inventory inv = prepare(holder, MAIN_SIZE, TITLE_MAIN.replace("{owner}", zone.ownerName()));
        Map<String, String> ph = service.infoPlaceholders(zone);
        long now = System.currentTimeMillis();
        int activeVisits = 0;
        for (Long expires : service.visitsOf(zoneId).values()) {
            if (expires != null && expires > now) {
                activeVisits++;
            }
        }
        inv.setItem(MAIN_INFO, icon(Material.GRASS_BLOCK, "<green><bold>🏠 " + zone.ownerName() + "님의 구역</bold></green>",
                List.of(
                        "<gray>월드: <white>" + zone.world() + "</white></gray>",
                        "<gray>영역: <white>X " + zone.minX() + "~" + zone.maxX() + " · Z " + zone.minZ() + "~" + zone.maxZ() + "</white></gray>",
                        "<gray>크기: <yellow>" + zone.sizeText() + "</yellow> (최대 " + ph.get("maxSize") + "×" + ph.get("maxSize") + ")</gray>",
                        "<gray>Y 좌표: <white>무제한 (하늘~땅)</white></gray>",
                        "<gray>입구: <white>" + ph.get("entrance") + "</white></gray>",
                        "<gray>멤버: <white>" + ph.get("members") + "명</white> · 활성 방문: <white>" + activeVisits + "명</white></gray>"),
                true));
        inv.setItem(MAIN_ENTRANCE, icon(Material.ENDER_EYE, "<aqua><bold>📍 입구 지정</bold></aqua>",
                List.of("<gray>지금 서 있는 위치를 입구로 지정합니다.</gray>",
                        "<gray>구역 밖 + 다른 구역 밖 + 안전지대에서만 가능합니다.</gray>",
                        "<yellow>클릭하여 현재 위치를 입구로 저장</yellow>"), true));
        int max = service.maxSize();
        int nextSize = Math.min(max, zone.unlockedSize() + service.expandStep());
        int cost = service.expandCost();
        long balance = plugin.getAttendanceService() == null ? 0L : plugin.getAttendanceService().getBalance(player.getUniqueId());
        List<String> expandLore = new ArrayList<>();
        if (zone.unlockedSize() >= max) {
            expandLore.add("<red>이미 최대 크기(" + max + "×" + max + ")입니다.</red>");
        } else {
            expandLore.add("<gray>현재: <white>" + zone.sizeText() + "</white> → 다음: <yellow>" + nextSize + "×" + nextSize + "</yellow> (+" + service.expandStep() + ")</gray>");
            expandLore.add("<gray>비용: <gold>" + cost + " 코인</gold> · 내 잔액: <gold>" + balance + " 코인</gold></gray>");
            expandLore.add("<gray>4면이 바깥으로 넓어지며, 다른 구역·스폰·WorldGuard와 겹치면 차단됩니다.</gray>");
            if (service.isZoneAdmin(player)) {
                expandLore.add("<gold>OP 테스트: 무료 (코인 차감 없음)</gold>");
            }
            expandLore.add("<yellow>클릭하여 확장</yellow>");
        }
        inv.setItem(MAIN_EXPAND, icon(Material.EMERALD, "<green><bold>📏 크기 확장</bold></green>", expandLore, true));
        inv.setItem(MAIN_MEMBERS, icon(Material.PLAYER_HEAD, "<aqua><bold>👥 멤버·권한</bold></aqua>",
                List.of("<gray>온라인 플레이어를 멤버로 추가하고</gray>",
                        "<white>문 열기</white> / <white>상자 열기</white> 권한을 각각 켜고 끕니다.</gray>",
                        "<yellow>클릭하여 열기</yellow>"), false));
        int issued = service.ticketIssuedToday(player.getUniqueId(), now);
        int limit = service.ticketDailyLimit();
        inv.setItem(MAIN_TICKETS, icon(Material.NAME_TAG, "<gold><bold>🎫 방문권 발행</bold></gold>",
                List.of("<gray>오늘 발행: <yellow>" + issued + "/" + limit + "장</yellow> (남은 " + Math.max(0, limit - issued) + "장)</gray>",
                        "<gray>1회용 · 사용 시 <yellow>" + service.ticketDurationMinutes() + "분</yellow> 동안</gray>",
                        "<gray><white>입장 + 문 열기</white>만 허용 (상자·설비·건축 불가)</gray>",
                        "<yellow>클릭하여 발행</yellow>"), true));
        inv.setItem(MAIN_SHOW, icon(Material.BEACON, "<aqua><bold>🧭 구역 경계 보기</bold></aqua>",
                List.of("<gray>현재 구역의 4면 경계를 파티클로 잠깐 보여줍니다.</gray>",
                        "<gray>X " + zone.minX() + "~" + zone.maxX() + " · Z " + zone.minZ() + "~" + zone.maxZ() + "</gray>",
                        "<yellow>클릭하면 인벤토리를 닫고 경계를 표시합니다</yellow>"), false));
        inv.setItem(MAIN_VISITORS, icon(Material.SPYGLASS, "<aqua><bold>👀 방문자 현황 · 강제 퇴장</bold></aqua>",
                List.of("<gray>지금 구역 안에 있거나 방문권을 가진 플레이어를 보고</gray>",
                        "<gray>클릭으로 구역 밖(입구)으로 내보냅니다.</gray>",
                        "<yellow>클릭하여 열기</yellow>"), false));
        inv.setItem(MAIN_INFO_DETAIL, icon(Material.WRITABLE_BOOK, "<yellow><bold>📋 구역 상세 정보</bold></yellow>",
                List.of("<gray>현재 구역의 상세 수치를 채팅으로 출력합니다.</gray>",
                        "<gray>월드 · 영역 X/Z · 크기 · 입구 · 멤버 수 · 최대 크기</gray>",
                        "<yellow>클릭하여 상세 보기</yellow>"), false));
        inv.setItem(MAIN_MOVE, icon(Material.COMPASS, "<yellow><bold>📦 구역 이전</bold></yellow>",
                List.of("<gray>지정 막대 2점으로 새 자리를 고른 뒤 클릭합니다.</gray>",
                        "<gray>확장한 크기(<yellow>" + zone.sizeText() + "</yellow>)를 유지합니다.</gray>",
                        "<gray>현재 선택: <white>" + selectionText(service.selection(player.getUniqueId())) + "</white></gray>",
                        "<yellow>클릭하여 확인 화면으로</yellow>"), false));
        inv.setItem(MAIN_GUESTBOOK, icon(Material.BOOK, "<green><bold>📖 방명록 보기</bold></green>",
                List.of("<gray>이 구역의 최근 방명록 10건을 채팅으로 보여줍니다.</gray>",
                        "<gray>방문객은 구역 안에서 <white>/roycore zone sign <메시지></white> 로 남길 수 있습니다.</gray>",
                        "<yellow>클릭하여 방명록 보기</yellow>"), false));
        inv.setItem(MAIN_DELETE, icon(Material.BARRIER, "<red><bold>🗑 구역 삭제</bold></red>",
                List.of("<gray>확인 단계를 거쳐 구역을 삭제합니다.</gray>",
                        "<gray>멤버·방문권·방문 기록도 함께 삭제됩니다.</gray>",
                        "<dark_gray>설치한 블록은 그대로 남습니다.</dark_gray>",
                        "<red>클릭하여 확인 화면으로</red>"), false));
        inv.setItem(MAIN_CLOSE, icon(Material.ARROW, "<yellow>닫기</yellow>", List.of(), false));
        player.openInventory(inv);
    }

    public void openMembers(Player player, int zoneId) {
        Zone zone = service.zoneById(zoneId);
        if (player == null || zone == null || !zone.isOwner(player.getUniqueId())) {
            return;
        }
        Holder holder = new Holder(View.MEMBERS, zoneId, null);
        Inventory inv = prepare(holder, MEMBERS_SIZE, TITLE_MEMBERS);
        Map<UUID, ZoneService.Member> memberMap = service.membersOf(zoneId);
        inv.setItem(MEMBERS_INFO, icon(Material.WRITABLE_BOOK, "<aqua><bold>👥 멤버 " + memberMap.size() + "명</bold></aqua>",
                List.of("<gray>멤버 클릭: 문 열기 / 상자 열기 권한 변경</gray>",
                        "<gray>Shift+클릭: 멤버 제거</gray>",
                        "<gray>아래 온라인 플레이어 클릭: 멤버로 추가</gray>"), false));
        int slot = 9;
        for (ZoneService.Member member : memberMap.values()) {
            if (slot > 26) {
                break;
            }
            inv.setItem(slot, icon(Material.PLAYER_HEAD, "<white><bold>" + member.playerName() + "</bold></white>",
                    List.of("<gray>문 열기: " + stateText(member.canOpenDoors()) + "</gray>",
                            "<gray>상자 열기: " + stateText(member.canOpenChests()) + "</gray>",
                            "<yellow>좌클릭: 권한 변경</yellow>",
                            "<red>Shift+좌클릭: 멤버 제거</red>"), member.canOpenDoors() || member.canOpenChests()));
            holder.dynamicSlots.put(slot, member.playerUuid());
            slot++;
        }
        int onlineSlot = 27;
        for (Player online : Bukkit.getOnlinePlayers()) {
            if (onlineSlot > 44) {
                break;
            }
            if (online == null || online.getUniqueId().equals(zone.ownerUuid()) || memberMap.containsKey(online.getUniqueId())) {
                continue;
            }
            inv.setItem(onlineSlot, icon(Material.PLAYER_HEAD, "<green><bold>" + online.getName() + "</bold></green>",
                    List.of("<gray>온라인 플레이어</gray>",
                            "<yellow>클릭하여 멤버로 추가</yellow>",
                            "<dark_gray>추가 후 문 열기 / 상자 열기를 켜세요</dark_gray>"), false));
            holder.dynamicSlots.put(onlineSlot, online.getUniqueId());
            onlineSlot++;
        }
        inv.setItem(MEMBERS_BACK, icon(Material.ARROW, "<yellow>← 내 구역으로</yellow>", List.of(), false));
        inv.setItem(MEMBERS_CLOSE, icon(Material.BARRIER, "<gray>닫기</gray>", List.of(), false));
        player.openInventory(inv);
    }

    private static String stateText(boolean on) {
        return on ? "<green>ON</green>" : "<red>OFF</red>";
    }

    public void openMemberEdit(Player player, int zoneId, UUID memberUuid) {
        Zone zone = service.zoneById(zoneId);
        ZoneService.Member member = service.member(zoneId, memberUuid);
        if (player == null || zone == null || !zone.isOwner(player.getUniqueId()) || member == null) {
            return;
        }
        Holder holder = new Holder(View.MEMBER_EDIT, zoneId, memberUuid);
        Inventory inv = prepare(holder, MEMBER_EDIT_SIZE,
                TITLE_MEMBER_EDIT.replace("{player}", member.playerName()));
        inv.setItem(MEMBER_EDIT_INFO, icon(Material.PLAYER_HEAD, "<white><bold>" + member.playerName() + "</bold></white>",
                List.of("<gray>문 열기: " + stateText(member.canOpenDoors()) + "</gray>",
                        "<gray>상자 열기: " + stateText(member.canOpenChests()) + "</gray>",
                        "<gray>멤버는 구역에 들어올 수 있습니다.</gray>",
                        "<gray>건축·그 외 상호작용은 소유자만 가능합니다.</gray>"), true));
        inv.setItem(MEMBER_EDIT_DOOR, icon(member.canOpenDoors() ? Material.LIME_DYE : Material.GRAY_DYE,
                "<yellow><bold>🚪 문 열기: " + (member.canOpenDoors() ? "ON" : "OFF") + "</bold></yellow>",
                List.of("<gray>일반 문 · 울타리 문" + (service.trapdoorAllowed() ? " · 트랩도어" : "") + "</gray>",
                        "<gray>우클릭으로 여닫는 것만 허용합니다.</gray>",
                        "<yellow>클릭하여 " + (member.canOpenDoors() ? "OFF" : "ON") + "으로 전환</yellow>"),
                member.canOpenDoors()));
        inv.setItem(MEMBER_EDIT_CHEST, icon(member.canOpenChests() ? Material.LIME_DYE : Material.GRAY_DYE,
                "<yellow><bold>🧰 상자 열기: " + (member.canOpenChests() ? "ON" : "OFF") + "</bold></yellow>",
                List.of("<gray>상자 · 통 · 셜커박스 · 화로 · 호퍼 · 양조기 · 작업대 등</gray>",
                        "<gray>보관·설비 블록과 상자 수레만 허용합니다.</gray>",
                        "<yellow>클릭하여 " + (member.canOpenChests() ? "OFF" : "ON") + "으로 전환</yellow>"),
                member.canOpenChests()));
        inv.setItem(MEMBER_EDIT_REMOVE, icon(Material.BARRIER, "<red><bold>🗑 멤버 제거</bold></red>",
                List.of("<gray>클릭하면 " + member.playerName() + "님을 멤버에서 제거합니다.</gray>",
                        "<gray>남아 있는 방문 권한도 함께 회수됩니다.</gray>"), false));
        inv.setItem(MEMBER_EDIT_BACK, icon(Material.ARROW, "<yellow>← 멤버 목록으로</yellow>", List.of(), false));
        player.openInventory(inv);
    }

    public void openTickets(Player player, int zoneId) {
        Zone zone = service.zoneById(zoneId);
        if (player == null || zone == null || !zone.isOwner(player.getUniqueId())) {
            return;
        }
        Holder holder = new Holder(View.TICKETS, zoneId, null);
        Inventory inv = prepare(holder, TICKETS_SIZE, TITLE_TICKETS);
        long now = System.currentTimeMillis();
        int issued = service.ticketIssuedToday(player.getUniqueId(), now);
        int limit = service.ticketDailyLimit();
        inv.setItem(TICKETS_INFO, icon(Material.NAME_TAG, "<gold><bold>🎫 방문권 발행</bold></gold>",
                List.of("<gray>오늘 발행: <yellow>" + issued + "/" + limit + "장</yellow> (남은 " + Math.max(0, limit - issued) + "장)</gray>",
                        "<gray>1회용 · 사용 시 <yellow>" + service.ticketDurationMinutes() + "분</yellow> 동안</gray>",
                        "<gray><white>입장 + 문·울타리 문 열기</white>만 허용</gray>",
                        "<dark_gray>상자·설비·건축·액자 등 나머지는 차단됩니다.</dark_gray>",
                        "<dark_gray>다른 구역에는 사용할 수 없습니다.</dark_gray>",
                        "<dark_gray>일일 한도는 OP GUI(/roycore zone admin)에서 조절합니다.</dark_gray>"), true));
        inv.setItem(TICKETS_SELF, icon(Material.CHEST, "<yellow><bold>내 인벤토리로 받기</bold></yellow>",
                List.of("<gray>방문권 1장을 내 인벤토리에 발행합니다.</gray>",
                        "<gray>직접 친구에게 건네줄 때 사용하세요.</gray>",
                        "<yellow>클릭하여 발행 (오늘 " + issued + "/" + limit + "장)</yellow>"), false));
        int slot = 18;
        for (Player online : Bukkit.getOnlinePlayers()) {
            if (slot > 44) {
                break;
            }
            if (online == null || online.getUniqueId().equals(zone.ownerUuid())) {
                continue;
            }
            inv.setItem(slot, icon(Material.PLAYER_HEAD, "<green><bold>" + online.getName() + "</bold></green>",
                    List.of("<gray>온라인 플레이어</gray>",
                            "<yellow>클릭하여 " + online.getName() + "님에게 바로 발행</yellow>"),
                    false));
            holder.dynamicSlots.put(slot, online.getUniqueId());
            slot++;
        }
        inv.setItem(TICKETS_BACK, icon(Material.ARROW, "<yellow>← 내 구역으로</yellow>", List.of(), false));
        inv.setItem(TICKETS_CLOSE, icon(Material.BARRIER, "<gray>닫기</gray>", List.of(), false));
        player.openInventory(inv);
    }

    public void openVisitors(Player player, int zoneId) {
        Zone zone = service.zoneById(zoneId);
        if (player == null || zone == null || !zone.isOwner(player.getUniqueId())) {
            return;
        }
        Holder holder = new Holder(View.VISITORS, zoneId, null);
        Inventory inv = prepare(holder, VISITORS_SIZE, TITLE_VISITORS);
        long now = System.currentTimeMillis();
        Map<UUID, ZoneService.Member> memberMap = service.membersOf(zoneId);
        inv.setItem(VISITORS_INFO, icon(Material.SPYGLASS, "<aqua><bold>👀 방문자 현황 · 강제 퇴장</bold></aqua>",
                List.of("<gray>구역 안에 있거나 방문권이 활성화된 온라인 플레이어입니다.</gray>",
                        "<gray>플레이어를 클릭하면 <white>방문 권한 회수 + 구역 밖(입구)으로 이동</white>합니다.</gray>"), false));
        int slot = 9;
        for (Player online : Bukkit.getOnlinePlayers()) {
            if (slot > 44) {
                break;
            }
            if (online == null || online.getUniqueId().equals(zone.ownerUuid())) {
                continue;
            }
            boolean inside = online.getWorld() != null
                    && online.getWorld().getName().equalsIgnoreCase(zone.world())
                    && zone.contains(zone.world(), online.getLocation().getBlockX(), online.getLocation().getBlockZ());
            Long expires = service.visitExpiresAt(zoneId, online.getUniqueId());
            boolean visitActive = expires != null && expires > now;
            ZoneService.Member member = memberMap.get(online.getUniqueId());
            if (!inside && !visitActive) {
                continue;
            }
            List<String> lore = new ArrayList<>();
            lore.add("<gray>위치: " + (inside ? "<red>구역 안</red>" : "<white>구역 밖</white>") + "</gray>");
            if (visitActive) {
                long minutes = Math.max(1, (expires - now + 59_999L) / 60_000L);
                lore.add("<gray>방문권: <yellow>활성 (남은 " + minutes + "분)</yellow></gray>");
            } else {
                lore.add("<gray>방문권: <white>없음</white></gray>");
            }
            if (member != null) {
                lore.add("<gray>멤버: 문 열기 " + stateText(member.canOpenDoors()) + " · 상자 열기 " + stateText(member.canOpenChests()) + "</gray>");
            } else {
                lore.add("<gray>멤버: 아님</gray>");
            }
            lore.add("<red>클릭: 강제 퇴장 (방문 권한 회수 + 구역 밖으로)</red>");
            inv.setItem(slot, icon(Material.PLAYER_HEAD, "<white><bold>" + online.getName() + "</bold></white>", lore, inside));
            holder.dynamicSlots.put(slot, online.getUniqueId());
            slot++;
        }
        if (slot == 9) {
            inv.setItem(13, icon(Material.PAPER, "<gray>방문자가 없습니다.</gray>",
                    List.of("<dark_gray>구역 안에 있거나 방문권이 활성화된 온라인 플레이어가 없습니다.</dark_gray>"), false));
        }
        inv.setItem(VISITORS_BACK, icon(Material.ARROW, "<yellow>← 내 구역으로</yellow>", List.of(), false));
        inv.setItem(VISITORS_CLOSE, icon(Material.BARRIER, "<gray>닫기</gray>", List.of(), false));
        player.openInventory(inv);
    }

    public void openDeleteConfirm(Player player, int zoneId) {
        Zone zone = service.zoneById(zoneId);
        if (player == null || zone == null || !zone.isOwner(player.getUniqueId())) {
            return;
        }
        Holder holder = new Holder(View.DELETE_CONFIRM, zoneId, null);
        Inventory inv = prepare(holder, CONFIRM_SIZE, TITLE_DELETE);
        inv.setItem(CONFIRM_INFO, icon(Material.BARRIER, "<red><bold>정말 구역을 삭제할까요?</bold></red>",
                List.of("<gray>월드: <white>" + zone.world() + "</white> · 크기: <white>" + zone.sizeText() + "</white></gray>",
                        "<gray>영역: X " + zone.minX() + "~" + zone.maxX() + " · Z " + zone.minZ() + "~" + zone.maxZ() + "</gray>",
                        "<red>멤버·방문권·방문 기록이 모두 삭제됩니다.</red>",
                        "<gray>설치한 블록은 그대로 남습니다.</gray>"), false));
        inv.setItem(CONFIRM_YES, icon(Material.RED_CONCRETE, "<red><bold>삭제 확인</bold></red>",
                List.of("<red>클릭하면 즉시 삭제됩니다.</red>"), true));
        inv.setItem(CONFIRM_NO, icon(Material.LIME_CONCRETE, "<green><bold>취소</bold></green>",
                List.of("<gray>삭제하지 않고 내 구역으로 돌아갑니다.</gray>"), false));
        player.openInventory(inv);
    }

    public void openMoveConfirm(Player player, int zoneId) {
        Zone zone = service.zoneById(zoneId);
        if (player == null || zone == null || !zone.isOwner(player.getUniqueId())) {
            return;
        }
        Holder holder = new Holder(View.MOVE_CONFIRM, zoneId, null);
        Inventory inv = prepare(holder, CONFIRM_SIZE, TITLE_MOVE);
        ZoneService.Selection sel = service.selection(player.getUniqueId());
        List<String> lore = new ArrayList<>();
        lore.add("<gray>현재: <white>" + zone.sizeText() + "</white> · 확장한 크기를 유지합니다.</gray>");
        if (sel != null && sel.complete() && sel.inWorld(zone.world())) {
            int[] b = ZoneService.centeredBounds(sel.x1, sel.x2, sel.z1, sel.z2, zone.unlockedSize());
            lore.add("<gray>새 영역: <yellow>X " + b[0] + "~" + b[2] + " · Z " + b[1] + "~" + b[3] + "</yellow></gray>");
            lore.add("<gray>겹침·스폰·WorldGuard 검증 후 이전합니다.</gray>");
        } else {
            lore.add("<red>새로 지정한 2점 선택이 없습니다.</red>");
            lore.add("<gray>지정 막대로 2점을 먼저 지정하세요.</gray>");
        }
        inv.setItem(CONFIRM_INFO, icon(Material.COMPASS, "<yellow><bold>구역을 선택한 자리로 이전할까요?</bold></yellow>", lore, false));
        inv.setItem(CONFIRM_YES, icon(Material.LIME_CONCRETE, "<green><bold>이전 확인</bold></green>",
                List.of("<green>클릭하면 선택한 자리로 이전합니다.</green>"), true));
        inv.setItem(CONFIRM_NO, icon(Material.RED_CONCRETE, "<red><bold>취소</bold></red>",
                List.of("<gray>이전하지 않고 내 구역으로 돌아갑니다.</gray>"), false));
        player.openInventory(inv);
    }

    public void openAdmin(Player player) {
        if (player == null) {
            return;
        }
        Holder holder = new Holder(View.ADMIN, 0, null);
        Inventory inv = prepare(holder, ADMIN_SIZE, TITLE_ADMIN);
        inv.setItem(ADMIN_INFO, icon(Material.BEDROCK, "<gold><bold>🛠 구역 관리자 설정</bold></gold>",
                List.of("<gray>DB에 저장된 값이 config.yml보다 우선합니다.</gray>",
                        "<gray>좌클릭: <green>+</green> · 우클릭: <red>−</red> · Shift+좌클릭: <green>×10</green></gray>",
                        "<gray>변경 즉시 새 생성·확장·발행에 적용됩니다.</gray>"), false));
        ZoneService.SettingKey[] keys = ZoneService.SettingKey.values();
        for (int i = 0; i < keys.length; i++) {
            ZoneService.SettingKey key = keys[i];
            int value = service.value(key);
            boolean overridden = service.value(key) != clampDefault(key);
            List<String> lore = new ArrayList<>();
            lore.add("<gray>현재 값: <yellow>" + value + key.unit + "</yellow>" + (overridden ? " <gold>(DB 설정)</gold>" : " <dark_gray>(config 기본값)</dark_gray>") + "</gray>");
            lore.add("<gray>config 기본값: <white>" + key.defaultValue + key.unit + "</white> · 범위 " + key.min + "~" + key.max + "</gray>");
            lore.add("<green>좌클릭 +" + key.step + "</green> · <red>우클릭 −" + key.step + "</red> · <green>Shift+좌클릭 +" + (key.step * 10) + "</green>");
            inv.setItem(ADMIN_SETTINGS_START + i, icon(key.icon, "<gold><bold>" + key.label + "</bold></gold>", lore, overridden));
        }
        inv.setItem(ADMIN_ZONE_LIST, icon(Material.BOOK, "<aqua><bold>🗂 전체 구역 목록 / 강제 삭제</bold></aqua>",
                List.of("<gray>모든 플레이어의 구역을 보고 강제로 삭제합니다.</gray>",
                        "<yellow>클릭하여 열기</yellow>"), false));
        inv.setItem(ADMIN_RESET, icon(Material.BARRIER, "<red><bold>설정 초기화</bold></red>",
                List.of("<gray>모든 DB 설정을 지우고 config.yml 기본값으로 되돌립니다.</gray>",
                        "<red>클릭하여 초기화</red>"), false));
        inv.setItem(ADMIN_CLOSE, icon(Material.ARROW, "<yellow>닫기</yellow>", List.of(), false));
        player.openInventory(inv);
    }

    private int clampDefault(ZoneService.SettingKey key) {
        int cfg = plugin.configManager().getInt(key.configPath, key.defaultValue);
        return Math.max(key.min, Math.min(key.max, cfg));
    }

    public void openAdminZones(Player player) {
        if (player == null) {
            return;
        }
        Holder holder = new Holder(View.ADMIN_ZONES, 0, null);
        Inventory inv = prepare(holder, ADMIN_ZONES_SIZE, TITLE_ADMIN_ZONES);
        int slot = 0;
        List<Zone> all = new ArrayList<>(service.allZones());
        all.sort((a, b) -> a.world().equalsIgnoreCase(b.world())
                ? Integer.compare(a.id(), b.id())
                : a.world().compareToIgnoreCase(b.world()));
        for (Zone zone : all) {
            if (slot > 44) {
                break;
            }
            List<String> lore = new ArrayList<>();
            lore.add("<gray>주인: <white>" + zone.ownerName() + "</white> · slot " + zone.slot() + " · id #" + zone.id() + "</gray>");
            lore.add("<gray>영역: X " + zone.minX() + "~" + zone.maxX() + " · Z " + zone.minZ() + "~" + zone.maxZ() + " (" + zone.sizeText() + ")</gray>");
            Zone.Entrance e = zone.entrance();
            lore.add("<gray>입구: " + (e == null ? "미설정" : e.world() + " " + (int) Math.floor(e.x()) + ", " + (int) Math.floor(e.y()) + ", " + (int) Math.floor(e.z())) + "</gray>");
            lore.add("<red>클릭: 강제 삭제 확인</red>");
            inv.setItem(slot, icon(Material.GRASS_BLOCK, "<white><bold>" + zone.ownerName() + " · " + zone.world() + "</bold></white>", lore, false));
            holder.zoneSlots.put(slot, zone.id());
            slot++;
        }
        if (slot == 0) {
            inv.setItem(13, icon(Material.PAPER, "<gray>등록된 구역이 없습니다.</gray>", List.of(), false));
        }
        inv.setItem(ADMIN_ZONES_BACK, icon(Material.ARROW, "<yellow>← 관리자 설정으로</yellow>", List.of(), false));
        inv.setItem(ADMIN_ZONES_CLOSE, icon(Material.BARRIER, "<gray>닫기</gray>", List.of(), false));
        player.openInventory(inv);
    }

    public void openAdminDeleteConfirm(Player player, int zoneId) {
        Zone zone = service.zoneById(zoneId);
        if (player == null || zone == null) {
            return;
        }
        Holder holder = new Holder(View.ADMIN_DELETE_CONFIRM, zoneId, null);
        Inventory inv = prepare(holder, CONFIRM_SIZE, TITLE_ADMIN_DELETE);
        inv.setItem(CONFIRM_INFO, icon(Material.GRASS_BLOCK, "<red><bold>강제 삭제할까요?</bold></red>",
                List.of("<gray>주인: <white>" + zone.ownerName() + "</white> · 월드: <white>" + zone.world() + "</white></gray>",
                        "<gray>영역: X " + zone.minX() + "~" + zone.maxX() + " · Z " + zone.minZ() + "~" + zone.maxZ() + " (" + zone.sizeText() + ")</gray>",
                        "<red>멤버·방문권·방문 기록도 함께 삭제됩니다.</red>"), false));
        inv.setItem(CONFIRM_YES, icon(Material.RED_CONCRETE, "<red><bold>강제 삭제 확인</bold></red>",
                List.of("<red>클릭하면 즉시 삭제됩니다.</red>"), true));
        inv.setItem(CONFIRM_NO, icon(Material.LIME_CONCRETE, "<green><bold>취소</bold></green>", List.of(), false));
        player.openInventory(inv);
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
        if (player == null || top == null || !(top.getHolder() instanceof Holder holder)) {
            return false;
        }
        if (rawSlot < 0 || rawSlot >= top.getSize()) {
            return false;
        }
        ClickType click = clickType == null ? ClickType.LEFT : clickType;
        if (click == ClickType.LEFT || click == ClickType.RIGHT || click == ClickType.SHIFT_LEFT || click == ClickType.SHIFT_RIGHT) {
            try {
                player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.6F, 1.0F);
            } catch (RuntimeException ignored) {
                // 소리 재생 실패 무시
            }
        }
        switch (holder.view) {
            case MAIN -> handleMainClick(player, holder, rawSlot);
            case CREATE -> handleCreateClick(player, holder, rawSlot);
            case MEMBERS -> handleMembersClick(player, holder, rawSlot, click);
            case MEMBER_EDIT -> handleMemberEditClick(player, holder, rawSlot);
            case TICKETS -> handleTicketsClick(player, holder, rawSlot);
            case VISITORS -> handleVisitorsClick(player, holder, rawSlot);
            case DELETE_CONFIRM -> handleDeleteConfirmClick(player, holder, rawSlot);
            case MOVE_CONFIRM -> handleMoveConfirmClick(player, holder, rawSlot);
            case ADMIN -> handleAdminClick(player, holder, rawSlot, click);
            case ADMIN_ZONES -> handleAdminZonesClick(player, holder, rawSlot);
            case ADMIN_DELETE_CONFIRM -> handleAdminDeleteConfirmClick(player, holder, rawSlot);
            default -> {
                return false;
            }
        }
        return true;
    }

    private void handleMainClick(Player player, Holder holder, int slot) {
        Zone zone = service.zoneById(holder.zoneId);
        if (zone == null) {
            closeQuietly(player);
            return;
        }
        switch (slot) {
            case MAIN_ENTRANCE -> {
                service.setEntrance(player);
                openZoneMain(player, zone.id());
            }
            case MAIN_EXPAND -> {
                service.expand(player);
                openZoneMain(player, zone.id());
            }
            case MAIN_MEMBERS -> openMembers(player, zone.id());
            case MAIN_TICKETS -> openTickets(player, zone.id());
            case MAIN_VISITORS -> openVisitors(player, zone.id());
            case MAIN_SHOW -> {
                closeQuietly(player);
                service.showBoundary(player);
            }
            case MAIN_INFO_DETAIL -> {
                plugin.configManager().send(player, "zone-info", service.infoPlaceholders(zone));
                openZoneMain(player, zone.id());
            }
            case MAIN_GUESTBOOK -> {
                showGuestbookInChat(player, zone);
                openZoneMain(player, zone.id());
            }
            case MAIN_MOVE -> openMoveConfirm(player, zone.id());
            case MAIN_DELETE -> openDeleteConfirm(player, zone.id());
            case MAIN_CLOSE -> closeQuietly(player);
            default -> {
            }
        }
    }

    /**
     * 1.8.0: 방명록 버튼 — 구역 주인에게 최근 방명록 10건과 서명 안내를 채팅으로 보여줍니다.
     * ({@code /roycore zone guestbook} 과 같은 내용 + 방문객 서명 안내)
     */
    private void showGuestbookInChat(Player player, Zone zone) {
        ZoneGuestbookService guestbook = plugin.getZoneGuestbook();
        if (guestbook == null) {
            plugin.configManager().send(player, "zone-db-error", Map.of());
            return;
        }
        String owner = zone.ownerName() == null ? player.getName() : zone.ownerName();
        int total = guestbook.countEntries(zone.id());
        if (total == 0) {
            plugin.configManager().send(player, "zone-guestbook-empty", Map.of("owner", owner));
            return;
        }
        int pages = Math.max(1, (total + ZoneGuestbookService.PAGE_SIZE - 1) / ZoneGuestbookService.PAGE_SIZE);
        plugin.configManager().send(player, "zone-guestbook-header", Map.of(
                "owner", owner,
                "total", String.valueOf(total),
                "page", "1",
                "pages", String.valueOf(pages)));
        int index = 0;
        for (ZoneGuestbookService.Entry entry : guestbook.listEntries(zone.id(), ZoneGuestbookService.PAGE_SIZE, 0)) {
            index++;
            plugin.configManager().send(player, "zone-guestbook-entry", Map.of(
                    "index", String.valueOf(index),
                    "writer", entry.writerName() == null ? "?" : entry.writerName(),
                    "date", GUESTBOOK_TIME.format(java.time.Instant.ofEpochMilli(entry.createdAt())),
                    "message", com.roy.roycore.util.Text.escapeTags(entry.message())));
        }
        plugin.configManager().send(player, "zone-guestbook-sign-hint", Map.of());
        if (pages > 1) {
            plugin.configManager().send(player, "zone-guestbook-page-hint", Map.of(
                    "page", "1",
                    "pages", String.valueOf(pages),
                    "next", "2"));
        }
    }

    private static final java.time.format.DateTimeFormatter GUESTBOOK_TIME =
            java.time.format.DateTimeFormatter.ofPattern("MM-dd HH:mm").withZone(java.time.ZoneId.of("Asia/Seoul"));

    private void handleCreateClick(Player player, Holder holder, int slot) {
        switch (slot) {
            case CREATE_WAND -> {
                closeQuietly(player);
                service.giveWand(player);
            }
            case CREATE_CLEAR -> {
                service.clearSelection(player);
                openCreate(player);
            }
            case CREATE_PREVIEW -> {
                closeQuietly(player);
                service.preview(player);
            }
            case CREATE_CONFIRM -> {
                ZoneService.Result result = service.create(player);
                if (result.success()) {
                    closeQuietly(player);
                } else {
                    openCreate(player);
                }
            }
            case CREATE_CLOSE -> closeQuietly(player);
            default -> {
            }
        }
    }

    private void handleMembersClick(Player player, Holder holder, int slot, ClickType click) {
        if (slot == MEMBERS_BACK) {
            openZoneMain(player, holder.zoneId);
            return;
        }
        if (slot == MEMBERS_CLOSE) {
            closeQuietly(player);
            return;
        }
        UUID target = holder.dynamicSlots.get(slot);
        if (target == null) {
            return;
        }
        boolean member = service.member(holder.zoneId, target) != null;
        if (!member) {
            String name = findOnlineName(target);
            ZoneService.Result result = service.addMember(player, holder.zoneId, target, name);
            if (result.success()) {
                openMemberEdit(player, holder.zoneId, target);
            }
            return;
        }
        if (click == ClickType.SHIFT_LEFT || click == ClickType.SHIFT_RIGHT) {
            service.removeMember(player, holder.zoneId, target);
            openMembers(player, holder.zoneId);
        } else {
            openMemberEdit(player, holder.zoneId, target);
        }
    }

    private void handleMemberEditClick(Player player, Holder holder, int slot) {
        UUID target = holder.targetUuid;
        if (target == null) {
            openMembers(player, holder.zoneId);
            return;
        }
        switch (slot) {
            case MEMBER_EDIT_DOOR -> {
                service.toggleMemberDoor(player, holder.zoneId, target);
                openMemberEdit(player, holder.zoneId, target);
            }
            case MEMBER_EDIT_CHEST -> {
                service.toggleMemberChest(player, holder.zoneId, target);
                openMemberEdit(player, holder.zoneId, target);
            }
            case MEMBER_EDIT_REMOVE -> {
                service.removeMember(player, holder.zoneId, target);
                openMembers(player, holder.zoneId);
            }
            case MEMBER_EDIT_BACK -> openMembers(player, holder.zoneId);
            default -> {
            }
        }
    }

    private void handleTicketsClick(Player player, Holder holder, int slot) {
        if (slot == TICKETS_BACK) {
            openZoneMain(player, holder.zoneId);
            return;
        }
        if (slot == TICKETS_CLOSE) {
            closeQuietly(player);
            return;
        }
        Zone zone = service.zoneById(holder.zoneId);
        if (zone == null) {
            return;
        }
        if (slot == TICKETS_SELF) {
            service.issueTicket(player, zone, null);
            openTickets(player, zone.id());
            return;
        }
        UUID targetUuid = holder.dynamicSlots.get(slot);
        if (targetUuid != null) {
            Player target = Bukkit.getPlayer(targetUuid);
            if (target == null) {
                service.sendResult(player, ZoneService.Result.of(ZoneService.Code.PLAYER_NOT_FOUND, Map.of("player", "?")));
                return;
            }
            service.issueTicket(player, zone, target);
            openTickets(player, zone.id());
        }
    }

    private void handleVisitorsClick(Player player, Holder holder, int slot) {
        if (slot == VISITORS_BACK) {
            openZoneMain(player, holder.zoneId);
            return;
        }
        if (slot == VISITORS_CLOSE) {
            closeQuietly(player);
            return;
        }
        UUID targetUuid = holder.dynamicSlots.get(slot);
        Zone zone = service.zoneById(holder.zoneId);
        if (targetUuid == null || zone == null) {
            return;
        }
        Player target = Bukkit.getPlayer(targetUuid);
        if (target != null) {
            service.kickVisitor(player, zone, target);
        } else {
            service.revokeVisit(zone.id(), targetUuid);
            service.sendResult(player, ZoneService.Result.of(ZoneService.Code.PLAYER_NOT_FOUND, Map.of("player", "?")));
        }
        openVisitors(player, zone.id());
    }

    private void handleDeleteConfirmClick(Player player, Holder holder, int slot) {
        if (slot == CONFIRM_YES) {
            ZoneService.Result result = service.deleteOwned(player);
            closeQuietly(player);
            if (!result.success()) {
                openMain(player);
            }
        } else if (slot == CONFIRM_NO) {
            openZoneMain(player, holder.zoneId);
        }
    }

    private void handleMoveConfirmClick(Player player, Holder holder, int slot) {
        if (slot == CONFIRM_YES) {
            ZoneService.Result result = service.move(player);
            if (result.success()) {
                openZoneMain(player, holder.zoneId);
            } else {
                openZoneMain(player, holder.zoneId);
            }
        } else if (slot == CONFIRM_NO) {
            openZoneMain(player, holder.zoneId);
        }
    }

    private void handleAdminClick(Player player, Holder holder, int slot, ClickType click) {
        if (!service.isZoneAdmin(player)) {
            closeQuietly(player);
            return;
        }
        if (slot == ADMIN_CLOSE) {
            closeQuietly(player);
            return;
        }
        if (slot == ADMIN_ZONE_LIST) {
            openAdminZones(player);
            return;
        }
        if (slot == ADMIN_RESET) {
            service.resetSettings();
            plugin.configManager().send(player, "zone-admin-settings-reset", Map.of());
            openAdmin(player);
            return;
        }
        ZoneService.SettingKey[] keys = ZoneService.SettingKey.values();
        int index = slot - ADMIN_SETTINGS_START;
        if (index < 0 || index >= keys.length) {
            return;
        }
        ZoneService.SettingKey key = keys[index];
        int delta;
        if (click == ClickType.RIGHT || click == ClickType.SHIFT_RIGHT) {
            delta = -(click == ClickType.SHIFT_RIGHT ? key.step * 10 : key.step);
        } else {
            delta = click == ClickType.SHIFT_LEFT ? key.step * 10 : key.step;
        }
        int newValue = service.adjustSetting(key, delta);
        Map<String, String> ph = new LinkedHashMap<>();
        ph.put("setting", key.label);
        ph.put("value", newValue + key.unit);
        ph.put("unit", key.unit);
        plugin.configManager().send(player, "zone-admin-setting-changed", ph);
        openAdmin(player);
    }

    private void handleAdminZonesClick(Player player, Holder holder, int slot) {
        if (!service.isZoneAdmin(player)) {
            closeQuietly(player);
            return;
        }
        if (slot == ADMIN_ZONES_BACK) {
            openAdmin(player);
            return;
        }
        if (slot == ADMIN_ZONES_CLOSE) {
            closeQuietly(player);
            return;
        }
        Integer zoneId = holder.zoneSlots.get(slot);
        if (zoneId != null) {
            openAdminDeleteConfirm(player, zoneId);
        }
    }

    private void handleAdminDeleteConfirmClick(Player player, Holder holder, int slot) {
        if (!service.isZoneAdmin(player)) {
            closeQuietly(player);
            return;
        }
        if (slot == CONFIRM_YES) {
            Zone zone = service.zoneById(holder.zoneId);
            if (zone != null && service.deleteZone(zone.id())) {
                Map<String, String> ph = new LinkedHashMap<>();
                ph.put("owner", zone.ownerName());
                ph.put("world", zone.world());
                plugin.configManager().send(player, "zone-admin-force-deleted", ph);
            }
            openAdminZones(player);
        } else if (slot == CONFIRM_NO) {
            openAdminZones(player);
        }
    }

    private String findOnlineName(UUID uuid) {
        Player p = Bukkit.getPlayer(uuid);
        return p == null ? uuid.toString().substring(0, 8) : p.getName();
    }

    private void closeQuietly(Player player) {
        try {
            player.closeInventory();
        } catch (RuntimeException ignored) {
            // 테스트 환경 등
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
