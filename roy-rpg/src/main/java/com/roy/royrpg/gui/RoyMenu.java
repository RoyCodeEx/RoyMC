package com.roy.royrpg.gui;

import com.roy.roycore.RoyCorePlugin;
import com.roy.roycore.util.ItemUtil;
import com.roy.royrpg.RoyRPGPlugin;
import com.roy.royrpg.config.RpgConfig;
import com.roy.royrpg.enchants.SpecialEnchant;
import com.roy.royrpg.job.JobService;
import com.roy.royrpg.job.JobType;
import com.roy.royrpg.quest.DailyQuest;
import com.roy.royrpg.quest.QuestBoardGui;
import com.roy.royrpg.quest.QuestService;
import com.roy.royrpg.quest.QuestType;
import com.roy.royrpg.settings.PlayerToggleService.SidebarItem;
import com.roy.royrpg.skill.SkillInputMode;
import com.roy.royrpg.skill.SkillService;
import com.roy.royrpg.util.ConfigFileEditor;
import com.roy.royrpg.util.Msg;
import com.roy.royrpg.weapon.WeaponCategory;
import com.roy.royrpg.weapon.WeaponProficiencyService;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;

/**
 * 0.4.0 통합 GUI 허브 <b>/roy</b> (별칭 /roygui, /roymenu) — 일반 유저 메뉴 + 관리자 전용 메뉴.
 *
 * <pre>
 * MAIN (27칸) : 출석 달력 · 출석 상점 · 내 숙련도/스킬 · 보조직업 선택/전환 · 내 설정 · 일일 퀘스트 · [관리자 메뉴]
 * QUESTS      : 0.5.0 오늘의 일일 퀘스트 2개 진행 현황 (보상 수령은 마을 게시판 독서대에서만)
 * SKILLS      : 무기 4계열 Lv·XP·해금 스킬
 * JOBS        : 5개 직업(벌목꾼·광부·발굴가·낚시꾼·농부) 클릭 즉시 선택/전환
 * SETTINGS    : 스킬 모드 ON/OFF · 사이드바 ON/OFF · XP 보스바 ON/OFF · 사이드바 표시 항목 4개(보조직업·스킬 모드·출석 코인·일일 퀘스트) 개별 ON/OFF
 * ADMIN       : 플레이어 관리 & 초기화 · 특수 인챈트 북 20종 지급 · 핵심 설정 토글 · 플러그인 리로드
 * ADMIN_PLAYERS → ADMIN_PLAYER_ACTION: +1 / +5 / Lv.10(최대) / 초기화 + [전체 초기화] → ADMIN_CONFIRM 2단계
 * ADMIN_BOOKS : 20종 인챈트 북 클릭 즉시 지급
 * ADMIN_TOGGLES: 입력 모드 · Chop Tree · VeinMine · FastLeafDecay · 신속↔2단 점프 배타 · 사이드바 전체
 * </pre>
 */
public final class RoyMenu implements Listener, TabExecutor {
    public enum Screen {
        MAIN, QUESTS, SKILLS, JOBS, SETTINGS, ADMIN, ADMIN_PLAYERS, ADMIN_PLAYER_ACTION,
        ADMIN_WEAPON_INDIVIDUAL, ADMIN_CONFIRM, ADMIN_BOOKS, ADMIN_TOGGLES
    }

    /** GUI 홀더 — 화면 종류와 대상 플레이어를 기억합니다. */
    public static final class MenuHolder implements InventoryHolder {
        private final Screen screen;
        private final UUID target;
        private final String targetName;
        private Inventory inventory;

        public MenuHolder(Screen screen, UUID target, String targetName) {
            this.screen = screen;
            this.target = target;
            this.targetName = targetName;
        }

        public Screen screen() {
            return screen;
        }

        public UUID target() {
            return target;
        }

        public String targetName() {
            return targetName;
        }

        public void setInventory(Inventory inventory) {
            this.inventory = inventory;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    public static final int SIZE = 27;
    // MAIN
    public static final int SLOT_CALENDAR = 10;
    public static final int SLOT_SHOP = 11;
    public static final int SLOT_SKILLS = 12;
    public static final int SLOT_JOBS = 13;
    public static final int SLOT_SETTINGS = 14;
    public static final int SLOT_QUEST = 15;
    public static final int SLOT_PARTY = 16;
    /** 0.8.0: Frontier Wave 상태·보유 뿔피리 안내 (읽기 전용 — 클릭해도 시작하지 않음). */
    public static final int SLOT_WAVE = 17;
    public static final int SLOT_ADMIN = 26;
    public static final int SLOT_BACK = 22;
    // QUESTS (0.5.0 — 진행 현황 보기 전용, 보상 수령은 마을 게시판 독서대에서만)
    public static final int QUESTS_SLOT_1 = 10;
    public static final int QUESTS_SLOT_2 = 12;
    public static final int QUESTS_SLOT_INFO = 14;
    // SKILLS
    public static final int SKILLS_FIRST_SLOT = 10;
    // JOBS
    public static final int JOBS_FIRST_SLOT = 10;
    // SETTINGS
    public static final int SLOT_SETTING_SKILL_MODE = 10;
    public static final int SLOT_SETTING_SIDEBAR = 12;
    public static final int SLOT_SETTING_XP_BAR = 14;
    // 0.5.1: 사이드바 표시 항목 4개 개별 ON/OFF 토글 (2번째 줄, 가운데 22번 뒤로가기 기준 좌우 대칭)
    public static final int SLOT_SETTING_SB_JOB = 19;
    public static final int SLOT_SETTING_SB_SKILL = 20;
    public static final int SLOT_SETTING_SB_COINS = 24;
    public static final int SLOT_SETTING_SB_QUESTS = 25;
    // 0.6.0: 파티원 줄 ON/OFF 토글 — 같은 2번째 줄 21번 슬롯(20 스킬 모드 옆, 22 뒤로가기 앞)
    public static final int SLOT_SETTING_SB_PARTY = 21;
    // ADMIN
    public static final int SLOT_ADMIN_PLAYERS = 10;
    public static final int SLOT_ADMIN_BOOKS = 12;
    public static final int SLOT_ADMIN_TOGGLES = 14;
    public static final int SLOT_ADMIN_RELOAD = 16;
    // ADMIN_PLAYERS: slots 0..17 online players
    public static final int ADMIN_PLAYER_SLOTS = 18;
    // ADMIN_PLAYER_ACTION
    public static final int SLOT_ACTION_TARGET = 4;
    public static final int SLOT_WEAPON_PLUS1 = 9;
    public static final int SLOT_WEAPON_PLUS5 = 10;
    public static final int SLOT_WEAPON_MAX10 = 11;
    public static final int SLOT_WEAPON_RESET = 12;
    public static final int SLOT_JOB_PLUS1 = 14;
    public static final int SLOT_JOB_PLUS5 = 15;
    public static final int SLOT_JOB_MAX10 = 16;
    public static final int SLOT_JOB_RESET = 17;
    public static final int SLOT_ACTION_BACK = 18;
    public static final int SLOT_FULL_RESET = 22;
    // 0.10.2: ADMIN_PLAYER_ACTION → ADMIN_WEAPON_INDIVIDUAL (무기 계열 하나만 골라 레벨 조정)
    public static final int SLOT_WEAPON_INDIVIDUAL = 0;
    public static final int SLOT_SINGLE_SWORD = 10;
    public static final int SLOT_SINGLE_AXE = 12;
    public static final int SLOT_SINGLE_BOW = 14;
    public static final int SLOT_SINGLE_SPEAR = 16;
    // ADMIN_CONFIRM
    public static final int SLOT_CONFIRM_YES = 11;
    public static final int SLOT_CONFIRM_NO = 15;
    // ADMIN_BOOKS: slots 0..(20-1) enchant books
    public static final int BOOKS_SLOTS = 20;
    // ADMIN_TOGGLES
    public static final int SLOT_TOGGLE_INPUT = 10;
    public static final int SLOT_TOGGLE_CHOP = 11;
    public static final int SLOT_TOGGLE_VEIN = 12;
    public static final int SLOT_TOGGLE_LEAF = 13;
    public static final int SLOT_TOGGLE_SPEED_JUMP = 14;
    public static final int SLOT_TOGGLE_SIDEBAR = 15;
    // 0.6.0: Frontier 동적 난이도 ON/OFF (scaling.enabled)
    public static final int SLOT_TOGGLE_SCALING = 16;
    // 0.7.0: 정예 몹 스폰(Frontier) ON/OFF (special.wild-enabled — B안 야생 자연 스폰 정예 승격)
    public static final int SLOT_TOGGLE_SPECIAL = 17;

    private static final Material FILLER = Material.GRAY_STAINED_GLASS_PANE;
    private static final String MSG_NO_PERM = "<red>권한이 없습니다.</red>";

    private final RoyRPGPlugin plugin;

    public RoyMenu(RoyRPGPlugin plugin) {
        this.plugin = plugin;
    }

    // ------------------------------------------------------------------
    // /roy command
    // ------------------------------------------------------------------

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            Msg.send(sender, plugin, "player-only", Map.of());
            return true;
        }
        if (args.length >= 1 && args[0].equalsIgnoreCase("admin")) {
            if (!hasAdmin(player)) {
                Msg.send(player, plugin, "no-permission", Map.of());
                return true;
            }
            openAdmin(player);
            return true;
        }
        openMain(player);
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> result = new ArrayList<>();
        if (args.length == 1) {
            String prefix = args[0].toLowerCase(Locale.ROOT);
            if ("admin".startsWith(prefix) && sender.hasPermission("royrpg.admin")) {
                result.add("admin");
            }
        }
        return result;
    }

    // ------------------------------------------------------------------
    // open methods
    // ------------------------------------------------------------------

    public void openMain(Player player) {
        open(player, new MenuHolder(Screen.MAIN, null, null));
    }

    public void openSkills(Player player) {
        open(player, new MenuHolder(Screen.SKILLS, null, null));
    }

    /** 0.5.0: /roy → 일일 퀘스트 진행 현황 화면. */
    public void openQuests(Player player) {
        open(player, new MenuHolder(Screen.QUESTS, null, null));
    }

    public void openJobs(Player player) {
        open(player, new MenuHolder(Screen.JOBS, null, null));
    }

    public void openSettings(Player player) {
        open(player, new MenuHolder(Screen.SETTINGS, null, null));
    }

    public void openAdmin(Player player) {
        open(player, new MenuHolder(Screen.ADMIN, null, null));
    }

    public void openAdminPlayers(Player player) {
        open(player, new MenuHolder(Screen.ADMIN_PLAYERS, null, null));
    }

    public void openAdminPlayerAction(Player admin, UUID target, String targetName) {
        open(admin, new MenuHolder(Screen.ADMIN_PLAYER_ACTION, target, targetName));
    }

    /** 0.10.2: 무기 4계열 중 하나만 골라 레벨을 조정하는 화면. */
    public void openAdminWeaponIndividual(Player admin, UUID target, String targetName) {
        open(admin, new MenuHolder(Screen.ADMIN_WEAPON_INDIVIDUAL, target, targetName));
    }

    public void openAdminConfirm(Player admin, UUID target, String targetName) {
        open(admin, new MenuHolder(Screen.ADMIN_CONFIRM, target, targetName));
    }

    public void openAdminBooks(Player admin) {
        open(admin, new MenuHolder(Screen.ADMIN_BOOKS, null, null));
    }

    public void openAdminToggles(Player admin) {
        open(admin, new MenuHolder(Screen.ADMIN_TOGGLES, null, null));
    }

    private void open(Player player, MenuHolder holder) {
        if (player == null) {
            return;
        }
        Inventory inventory = createInventory(player, holder);
        holder.setInventory(inventory);
        player.openInventory(inventory);
    }

    /** 화면별 27칸 인벤토리를 만듭니다(열지 않고 반환 — 자동 검증용으로도 사용). */
    public Inventory createInventory(Player viewer, MenuHolder holder) {
        Inventory inventory = Bukkit.createInventory(holder, SIZE, Msg.parse(titleFor(holder), Map.of(
                "player", holder.targetName() == null ? "?" : holder.targetName())));
        holder.setInventory(inventory);
        fillFiller(inventory);
        switch (holder.screen()) {
            case MAIN -> buildMain(inventory, viewer);
            case QUESTS -> buildQuests(inventory, viewer);
            case SKILLS -> buildSkills(inventory, viewer);
            case JOBS -> buildJobs(inventory, viewer);
            case SETTINGS -> buildSettings(inventory, viewer);
            case ADMIN -> buildAdmin(inventory);
            case ADMIN_PLAYERS -> buildAdminPlayers(inventory);
            case ADMIN_PLAYER_ACTION -> buildAdminPlayerAction(inventory, holder);
            case ADMIN_WEAPON_INDIVIDUAL -> buildAdminWeaponIndividual(inventory, holder);
            case ADMIN_CONFIRM -> buildAdminConfirm(inventory, holder);
            case ADMIN_BOOKS -> buildAdminBooks(inventory);
            case ADMIN_TOGGLES -> buildAdminToggles(inventory);
        }
        return inventory;
    }

    private String titleFor(MenuHolder holder) {
        return switch (holder.screen()) {
            case MAIN -> "<dark_aqua><bold>✦ RoyMC</bold></dark_aqua> <gray>· 통합 메뉴</gray>";
            case QUESTS -> "<dark_aqua><bold>📜 일일 퀘스트</bold></dark_aqua> <gray>· 진행 현황</gray>";
            case SKILLS -> "<dark_aqua><bold>내 숙련도 / 스킬</bold></dark_aqua>";
            case JOBS -> "<dark_aqua><bold>보조직업 선택 / 전환</bold></dark_aqua>";
            case SETTINGS -> "<dark_aqua><bold>내 설정</bold></dark_aqua>";
            case ADMIN -> "<red><bold>관리자 메뉴</bold></red>";
            case ADMIN_PLAYERS -> "<red><bold>플레이어 관리 & 초기화</bold></red>";
            case ADMIN_PLAYER_ACTION -> "<red><bold>플레이어 관리</bold></red> <gray>· {player}</gray>";
            case ADMIN_WEAPON_INDIVIDUAL -> "<red><bold>무기 계열 개별 조정</bold></red> <gray>· {player}</gray>";
            case ADMIN_CONFIRM -> "<dark_red><bold>정말 초기화할까요?</bold></dark_red>";
            case ADMIN_BOOKS -> "<dark_purple><bold>특수 인챈트 북 20종 지급</bold></dark_purple>";
            case ADMIN_TOGGLES -> "<gold><bold>핵심 설정 토글</bold></gold>";
        };
    }

    private void fillFiller(Inventory inventory) {
        ItemStack filler = ItemUtil.create(FILLER, 1, " ", List.of(), false, -1, false, Map.of());
        for (int i = 0; i < SIZE; i++) {
            inventory.setItem(i, filler);
        }
    }

    private static ItemStack icon(Material material, String name, List<String> lore, boolean glow) {
        return ItemUtil.create(material, 1, name, lore, glow, -1, false, Map.of());
    }

    private static ItemStack backButton() {
        return icon(Material.ARROW, "<gray>뒤로</gray>", List.of("<dark_gray>이전 메뉴로 돌아갑니다.</dark_gray>"), false);
    }

    // ------------------------------------------------------------------
    // Screen builders
    // ------------------------------------------------------------------

    private void buildMain(Inventory inventory, Player viewer) {
        inventory.setItem(SLOT_CALENDAR, icon(Material.CLOCK, "<aqua><bold>출석 달력</bold></aqua>",
                List.of("<gray>RoyCore 출석 달력 GUI를 엽니다.</gray>"), true));
        inventory.setItem(SLOT_SHOP, icon(Material.EMERALD, "<green><bold>출석 상점</bold></green>",
                List.of("<gray>출석 코인으로 아이템을 삽니다.</gray>"), true));
        inventory.setItem(SLOT_SKILLS, icon(Material.DIAMOND_SWORD, "<gold><bold>내 숙련도 / 스킬</bold></gold>",
                List.of("<gray>무기 4계열 Lv·XP·해금 스킬을 한눈에 확인합니다.</gray>"), true));
        inventory.setItem(SLOT_JOBS, icon(Material.IRON_PICKAXE, "<yellow><bold>보조직업 선택 / 전환</bold></yellow>",
                List.of("<gray>벌목꾼·광부·발굴가·낚시꾼·농부 중 하나를 고릅니다.</gray>"), true));
        inventory.setItem(SLOT_SETTINGS, icon(Material.COMPARATOR, "<light_purple><bold>내 설정</bold></light_purple>",
                List.of("<gray>스킬 모드 · 사이드바 · XP 보스바 ON/OFF</gray>"), true));
        // 0.5.0: 일일 퀘스트 진행 현황 (보상 수령은 마을 게시판 독서대에서만 가능)
        List<String> questLore = new ArrayList<>();
        List<DailyQuest> quests = viewer == null ? List.of() : plugin.questService().quests(viewer);
        if (quests.isEmpty()) {
            questLore.add("<gray>오늘의 퀘스트를 불러오는 중입니다.</gray>");
        } else {
            for (DailyQuest quest : quests) {
                String status = quest.claimed() ? "<green>✔ 수령 완료</green>"
                        : quest.completed() ? "<yellow>▶ 완료 가능</yellow>"
                        : "<gray>진행 중</gray>";
                questLore.add("<white>" + quest.type().displayName() + "</white> <gray>" + quest.progress() + "/" + quest.goal()
                        + "</gray> " + status);
            }
            questLore.add("<dark_gray>보상 수령은 마을 게시판 독서대에서만 가능합니다.</dark_gray>");
        }
        inventory.setItem(SLOT_QUEST, icon(Material.BOOK, "<gold><bold>📜 일일 퀘스트</bold></gold>", questLore, true));
        // 0.6.0: 🤝 파티 버튼 → PartyMenu (파티 없으면 [파티 만들기], 있으면 파티원 머리·[탈퇴]/[해산])
        List<String> partyLore = new ArrayList<>();
        var party = viewer == null || plugin.partyService() == null ? null : plugin.partyService().partyOf(viewer.getUniqueId());
        if (party == null) {
            partyLore.add("<gray>파티 없음 · 최대 " + plugin.rpgConfig().partyMaxSize() + "명</gray>");
            partyLore.add("<yellow>클릭 → 파티 만들기 / 파티 화면</yellow>");
        } else {
            partyLore.add("<gray>파티원 <white>" + party.size() + "/" + plugin.rpgConfig().partyMaxSize()
                    + "</white> · 리더 <white>" + plugin.partyService().nameOf(party.leader()) + "</white></gray>");
            partyLore.add("<gray>처치 XP 배율 <white>" + com.roy.royrpg.party.PartyService.formatMultiplier(
                    plugin.rpgConfig().partyXpMultiplier(party.size())) + "</white></gray>");
            partyLore.add("<yellow>클릭 → 파티 화면</yellow>");
        }
        inventory.setItem(SLOT_PARTY, icon(Material.PLAYER_HEAD, "<aqua><bold>🤝 파티</bold></aqua>", partyLore, true));
        // 0.8.0: Frontier Wave 상태·보유 뿔피리 안내 (소환/강제 시작 버튼 없음 — 뿔피리 우클릭으로만 발동)
        List<String> waveLore = new ArrayList<>();
        var waveService = plugin.waveService();
        var myWave = waveService == null || viewer == null ? null : waveService.sessionOfPlayer(viewer.getUniqueId());
        if (myWave != null) {
            waveLore.add("<aqua>진행 중</aqua> <gray>웨이브 <white>" + myWave.currentWave() + "/" + myWave.totalWaves()
                    + "</white> · 남은 적 <white>" + myWave.remainingCount() + "</white></gray>");
        } else {
            waveLore.add("<gray>진행 중인 Wave 없음</gray>");
        }
        int hornCount = viewer == null ? 0 : com.roy.royrpg.wave.WaveItemFactory.countHorns(viewer);
        waveLore.add("<gray>보유 도전장의 뿔피리: <white>" + hornCount + "개</white></gray>");
        waveLore.add("<dark_gray>Frontier 보호 구역 밖에서 뿔피리를 우클릭해 시작합니다.</dark_gray>");
        inventory.setItem(SLOT_WAVE, icon(Material.GOAT_HORN, "<gold><bold>🌊 Frontier Wave</bold></gold>", waveLore, true));
        if (hasAdmin(viewer)) {
            inventory.setItem(SLOT_ADMIN, icon(Material.REDSTONE_BLOCK, "<red><bold>관리자 메뉴</bold></red>",
                    List.of("<gray>플레이어 관리 & 초기화 · 특수 인챈트 북 20종</gray>",
                            "<gray>핵심 설정 토글 · 플러그인 리로드</gray>"), true));
        }
    }

    /** 0.5.0: /roy 일일 퀘스트 현황 화면 — 진행 상황만 확인하고, 보상 수령은 여기서 할 수 없습니다. */
    private void buildQuests(Inventory inventory, Player viewer) {
        QuestService quests = plugin.questService();
        DailyQuest first = quests.quest(viewer, QuestService.SLOT_HUNT);
        DailyQuest second = quests.quest(viewer, QuestService.SLOT_RANDOM);
        if (first != null) {
            inventory.setItem(QUESTS_SLOT_1, QuestBoardGui.questIcon(first));
        }
        if (second != null) {
            inventory.setItem(QUESTS_SLOT_2, QuestBoardGui.questIcon(second));
        }
        long balance = core().getBalance(viewer.getUniqueId());
        inventory.setItem(QUESTS_SLOT_INFO, icon(Material.LECTERN, "<yellow><bold>보상 수령 안내</bold></yellow>",
                List.of("<yellow>보상 수령은 마을 게시판(등록된 독서대)에서만 가능합니다.</yellow>",
                        "<gray>게시판 독서대를 우클릭해 완료된 퀘스트를 클릭하세요.</gray>",
                        "<aqua>정예 토벌(미달성)은 여기서 클릭하면 토벌 나침반을 받습니다.</aqua>",
                        "<gray>내 잔액: <gold>" + balance + " 코인</gold></gray>"), false));
        inventory.setItem(SLOT_BACK, backButton());
    }

    private void buildSkills(Inventory inventory, Player viewer) {
        UUID id = viewer.getUniqueId();
        RpgConfig cfg = plugin.rpgConfig();
        int slot = SKILLS_FIRST_SLOT;
        for (WeaponCategory category : WeaponCategory.values()) {
            WeaponProficiencyService.Progress progress = plugin.weaponProficiency().get(id, category);
            int maxLevel = cfg.weaponMaxLevel();
            int need = (int) Math.round(RpgConfig.weaponXpToNext(progress.level()));
            String firstSkill = SkillService.skillDisplayName(SkillService.skillId(category, SkillService.SkillSlot.FIRST));
            String secondSkill = SkillService.skillDisplayName(SkillService.skillId(category, SkillService.SkillSlot.SECOND));
            int u1 = cfg.skillUnlockLevel(1);
            int u2 = cfg.skillUnlockLevel(2);
            List<String> lore = new ArrayList<>();
            lore.add(progress.level() >= maxLevel
                    ? "<gold>Lv." + progress.level() + " (최대)</gold>"
                    : "<white>Lv." + progress.level() + "</white> <gray>· XP " + progress.xp() + " / " + need + "</gray>");
            lore.add((progress.level() >= u1 ? "<green>✔</green> " : "<dark_gray>✖</dark_gray> ")
                    + "<gray>Lv." + u1 + " " + firstSkill + "</gray>");
            lore.add((progress.level() >= u2 ? "<green>✔</green> " : "<dark_gray>✖</dark_gray> ")
                    + "<gray>Lv." + u2 + " " + secondSkill + "</gray>");
            inventory.setItem(slot++, icon(weaponIconMaterial(category),
                    "<aqua><bold>" + category.displayName() + "</bold></aqua>", lore, progress.level() >= u1));
        }
        inventory.setItem(SLOT_BACK, backButton());
    }

    private static Material weaponIconMaterial(WeaponCategory category) {
        return switch (category) {
            case SWORD -> Material.IRON_SWORD;
            case AXE_MACE -> Material.IRON_AXE;
            case BOW_CROSSBOW -> Material.BOW;
            case SPEAR_TRIDENT -> Material.TRIDENT;
        };
    }

    private void buildJobs(Inventory inventory, Player viewer) {
        UUID id = viewer.getUniqueId();
        JobService jobs = plugin.jobService();
        JobType active = jobs.activeJob(id);
        int slot = JOBS_FIRST_SLOT;
        for (JobType job : JobType.values()) {
            JobService.JobProgress progress = jobs.progress(id, job);
            boolean isActive = active == job;
            int need = plugin.rpgConfig().jobXpToNext(progress.level);
            List<String> lore = new ArrayList<>();
            lore.add(isActive ? "<green><bold>● 현재 활성 직업</bold></green>" : "<gray>클릭 → 선택/전환</gray>");
            lore.add(progress.mastered
                    ? "<gold>Lv." + progress.level + " ★ 마스터</gold>"
                    : "<white>Lv." + progress.level + "</white> <gray>· XP " + progress.xp + " / " + need + "</gray>");
            for (int lv : new int[]{3, 5, 8, 10}) {
                String unlock = JobService.unlockDescription(job, lv);
                if (!unlock.isEmpty()) {
                    lore.add("<dark_gray>Lv." + lv + "</dark_gray> <gray>" + unlock + "</gray>");
                }
            }
            inventory.setItem(slot++, icon(job.icon(),
                    (isActive ? "<green><bold>" : "<yellow><bold>") + job.displayName() + " (" + job.toolName() + ")"
                            + (isActive ? "</bold></green>" : "</bold></yellow>"),
                    lore, isActive));
        }
        inventory.setItem(SLOT_BACK, backButton());
    }

    private void buildSettings(Inventory inventory, Player viewer) {
        UUID id = viewer.getUniqueId();
        boolean fChain = plugin.rpgConfig().skillInputMode() == SkillInputMode.F_CHAIN;
        boolean skillModeOn = fChain && plugin.skillChain().isEnabled(id);
        String skillModeLabel = fChain ? (skillModeOn ? "ON" : "OFF") : "DIRECT 모드";
        inventory.setItem(SLOT_SETTING_SKILL_MODE, icon(skillModeOn ? Material.LIME_DYE : Material.GRAY_DYE,
                "<aqua><bold>스킬 모드: " + skillModeLabel + "</bold></aqua>",
                List.of("<gray>클릭 → ON/OFF 전환 (F 커맨드 체인)</gray>",
                        fChain ? "<dark_gray>Shift+F 2번 또는 /royrpg toggle 과 같습니다.</dark_gray>"
                                : "<dark_gray>현재 skills.input-mode=direct 라서 직접 입력 모드입니다.</dark_gray>"),
                skillModeOn));
        boolean sidebarOn = plugin.toggles().sidebarEnabled(id);
        inventory.setItem(SLOT_SETTING_SIDEBAR, icon(sidebarOn ? Material.LIME_DYE : Material.GRAY_DYE,
                "<yellow><bold>사이드바: " + (sidebarOn ? "ON" : "OFF") + "</bold></yellow>",
                List.of("<gray>우측 미니 사이드바 전체 표시</gray>", "<gray>클릭 → 개인 ON/OFF 전환</gray>",
                        "<dark_gray>아래 4개 항목은 각각 따로 켜고 끌 수 있습니다.</dark_gray>"), sidebarOn));
        boolean xpBarOn = plugin.toggles().xpBarEnabled(id);
        inventory.setItem(SLOT_SETTING_XP_BAR, icon(xpBarOn ? Material.LIME_DYE : Material.GRAY_DYE,
                "<gold><bold>XP 보스바: " + (xpBarOn ? "ON" : "OFF") + "</bold></gold>",
                List.of("<gray>XP 획득 시 상단 보스바 3초 표시</gray>", "<gray>클릭 → 개인 ON/OFF 전환</gray>"), xpBarOn));
        // 0.5.1: 사이드바 표시 항목 4개 개별 ON/OFF 토글 — 클릭 즉시 DB 저장 + 사이드바 즉시 갱신
        sidebarItemToggle(inventory, SLOT_SETTING_SB_JOB, id, SidebarItem.JOB, "<yellow>");
        sidebarItemToggle(inventory, SLOT_SETTING_SB_SKILL, id, SidebarItem.SKILL, "<aqua>");
        sidebarItemToggle(inventory, SLOT_SETTING_SB_COINS, id, SidebarItem.COINS, "<gold>");
        sidebarItemToggle(inventory, SLOT_SETTING_SB_QUESTS, id, SidebarItem.QUESTS, "<green>");
        // 0.6.0: 파티원 줄 ON/OFF — 21번 슬롯
        sidebarItemToggle(inventory, SLOT_SETTING_SB_PARTY, id, SidebarItem.PARTY, "<aqua>");
        inventory.setItem(SLOT_BACK, backButton());
    }

    /** 0.5.1: 내 설정 화면의 사이드바 항목 토글 아이콘 하나를 그립니다. */
    private void sidebarItemToggle(Inventory inventory, int slot, UUID id, SidebarItem item, String color) {
        boolean on = plugin.toggles().sidebarItemEnabled(id, item);
        inventory.setItem(slot, icon(on ? Material.LIME_DYE : Material.GRAY_DYE,
                color + "<bold>사이드바 · " + item.displayName() + ": " + (on ? "ON" : "OFF") + "</bold>" + color.replace("<", "</"),
                List.of("<gray>사이드바에 '" + item.displayName() + "' 표시</gray>",
                        "<gray>클릭 → 개별 ON/OFF 전환 (즉시 저장)</gray>"), on));
    }

    private void buildAdmin(Inventory inventory) {
        inventory.setItem(SLOT_ADMIN_PLAYERS, icon(Material.PLAYER_HEAD, "<red><bold>플레이어 관리 & 초기화</bold></red>",
                List.of("<gray>접속 중인 플레이어의 레벨 조정 · 전체 초기화</gray>"), true));
        inventory.setItem(SLOT_ADMIN_BOOKS, icon(Material.ENCHANTED_BOOK, "<light_purple><bold>특수 인챈트 북 20종 지급</bold></light_purple>",
                List.of("<gray>20종 아이콘 목록 → 클릭 시 즉시 1권 지급</gray>"), true));
        inventory.setItem(SLOT_ADMIN_TOGGLES, icon(Material.LEVER, "<gold><bold>핵심 설정 토글</bold></gold>",
                List.of("<gray>입력 모드 · Chop Tree · VeinMine · FastLeafDecay</gray>",
                        "<gray>신속↔2단 점프 배타 · 사이드바 전체 ON/OFF</gray>",
                        "<dark_gray>클릭 즉시 config.yml 저장 + 리로드</dark_gray>"), true));
        inventory.setItem(SLOT_ADMIN_RELOAD, icon(Material.BEACON, "<green><bold>플러그인 리로드</bold></green>",
                List.of("<gray>RoyCore + RoyRPG 설정을 즉시 다시 불러옵니다.</gray>"), true));
        inventory.setItem(SLOT_BACK, backButton());
    }

    private void buildAdminPlayers(Inventory inventory) {
        List<Player> online = onlinePlayersSorted();
        for (int i = 0; i < Math.min(online.size(), ADMIN_PLAYER_SLOTS); i++) {
            Player target = online.get(i);
            inventory.setItem(i, playerHead(target, "<white><bold>" + target.getName() + "</bold></white>",
                    List.of("<gray>클릭 → 레벨/초기화 관리</gray>"), false));
        }
        inventory.setItem(SLOT_BACK, backButton());
    }

    private void buildAdminPlayerAction(Inventory inventory, MenuHolder holder) {
        UUID targetId = holder.target();
        Player target = targetId == null ? null : Bukkit.getPlayer(targetId);
        boolean loaded = targetId != null && plugin.jobService().hasData(targetId);
        String name = holder.targetName() == null ? "?" : holder.targetName();
        List<String> headLore = new ArrayList<>();
        if (targetId != null) {
            WeaponProficiencyService wp = plugin.weaponProficiency();
            int wLevel = Math.min(wp.level(targetId, WeaponCategory.SWORD), wp.level(targetId, WeaponCategory.AXE_MACE));
            headLore.add("<gray>무기 숙련도(최저 계열) <white>Lv." + wp.level(targetId, WeaponCategory.SWORD) + "</white> / "
                    + "<white>Lv." + wp.level(targetId, WeaponCategory.AXE_MACE) + "</white> / "
                    + "<white>Lv." + wp.level(targetId, WeaponCategory.BOW_CROSSBOW) + "</white> / "
                    + "<white>Lv." + wp.level(targetId, WeaponCategory.SPEAR_TRIDENT) + "</white></gray>");
            var active = plugin.jobService().activeJob(targetId);
            headLore.add("<gray>보조직업: <white>" + (active == null ? "없음" : active.displayName()) + "</white></gray>");
            headLore.add("<gray>출석 코인: <gold>" + plugin.core().getBalance(targetId) + "</gold></gray>");
            headLore.add("<dark_gray>" + (target != null || loaded ? "온라인" : "오프라인(명령어 초기화만 가능)") + "</dark_gray>");
        }
        ItemStack head = target != null
                ? playerHead(target, "<white><bold>" + name + "</bold></white>", headLore, false)
                : icon(Material.PLAYER_HEAD, "<white><bold>" + name + "</bold></white>", headLore, false);
        inventory.setItem(SLOT_ACTION_TARGET, head);

        // 0.10.2: 무기 계열 개별 조정 화면으로 가는 버튼 (기존 4계열 일괄 기능은 그대로 유지)
        inventory.setItem(SLOT_WEAPON_INDIVIDUAL, icon(Material.GOLDEN_SWORD, "<aqua><bold>무기 계열 개별 조정</bold></aqua>",
                List.of("<gray>검 / 도끼·철퇴 / 활·석궁 / 창·삼지창 중</gray>",
                        "<gray>한 계열만 골라 레벨을 올립니다.</gray>",
                        "<yellow>클릭 → 계열별 +1 / Shift +5 / 우클릭 최대</yellow>"), true));

        inventory.setItem(SLOT_WEAPON_PLUS1, icon(Material.EXPERIENCE_BOTTLE, "<aqua><bold>무기 4계열 +1</bold></aqua>",
                List.of("<gray>모든 무기 숙련도 레벨 +1</gray>"), false));
        inventory.setItem(SLOT_WEAPON_PLUS5, icon(Material.EXPERIENCE_BOTTLE, "<aqua><bold>무기 4계열 +5</bold></aqua>",
                List.of("<gray>모든 무기 숙련도 레벨 +5</gray>"), false));
        inventory.setItem(SLOT_WEAPON_MAX10, icon(Material.NETHER_STAR, "<gold><bold>무기 4계열 Lv.10(최대)</bold></gold>",
                List.of("<gray>모든 무기 숙련도를 Lv.10으로 설정</gray>"), true));
        inventory.setItem(SLOT_WEAPON_RESET, icon(Material.BARRIER, "<red><bold>무기 숙련도 초기화</bold></red>",
                List.of("<gray>무기 4계열 Lv.1 · XP 0</gray>"), false));
        inventory.setItem(SLOT_JOB_PLUS1, icon(Material.EXPERIENCE_BOTTLE, "<yellow><bold>보조직업 전체 +1</bold></yellow>",
                List.of("<gray>5개 직업 레벨 +1</gray>"), false));
        inventory.setItem(SLOT_JOB_PLUS5, icon(Material.EXPERIENCE_BOTTLE, "<yellow><bold>보조직업 전체 +5</bold></yellow>",
                List.of("<gray>5개 직업 레벨 +5</gray>"), false));
        inventory.setItem(SLOT_JOB_MAX10, icon(Material.NETHER_STAR, "<gold><bold>보조직업 전체 Lv.10(최대)</bold></gold>",
                List.of("<gray>5개 직업을 Lv.10(마스터)으로 설정</gray>"), true));
        inventory.setItem(SLOT_JOB_RESET, icon(Material.BARRIER, "<red><bold>보조직업 초기화</bold></red>",
                List.of("<gray>직업 Lv.1 · XP 0 · 활성 직업 없음 · 일일 코인 캡 초기화</gray>"), false));

        inventory.setItem(SLOT_ACTION_BACK, backButton());
        inventory.setItem(SLOT_FULL_RESET, icon(Material.RED_CONCRETE, "<dark_red><bold>전체 초기화 (코인·출석·레벨)</bold></dark_red>",
                List.of("<red>처음 접속한 캐릭터 상태로 되돌립니다.</red>",
                        "<gray>코인 잔액 · 출석 달력/연속/누적 · 무기 숙련도 · 보조직업/활성 직업/쿨타임</gray>",
                        "<yellow>인벤토리 아이템은 절대 삭제하지 않습니다.</yellow>",
                        "<dark_gray>클릭 → 2단계 확인 화면</dark_gray>"), true));
    }

    /** 0.10.2: 무기 4계열 중 하나만 골라 레벨을 조정하는 화면(좌클릭 +1 · Shift +5 · 우클릭 최대). */
    private void buildAdminWeaponIndividual(Inventory inventory, MenuHolder holder) {
        UUID targetId = holder.target();
        String name = holder.targetName() == null ? "?" : holder.targetName();
        WeaponProficiencyService wp = plugin.weaponProficiency();
        int maxLevel = plugin.rpgConfig().weaponMaxLevel();
        List<String> headLore = new ArrayList<>();
        if (targetId != null) {
            headLore.add("<gray>현재: 검 <white>Lv." + wp.level(targetId, WeaponCategory.SWORD) + "</white> / 도끼·철퇴 <white>Lv."
                    + wp.level(targetId, WeaponCategory.AXE_MACE) + "</white> / 활·석궁 <white>Lv."
                    + wp.level(targetId, WeaponCategory.BOW_CROSSBOW) + "</white> / 창·삼지창 <white>Lv."
                    + wp.level(targetId, WeaponCategory.SPEAR_TRIDENT) + "</white></gray>");
            headLore.add("<dark_gray>계열 하나만 바뀌고 나머지는 그대로입니다.</dark_gray>");
        }
        Player target = targetId == null ? null : Bukkit.getPlayer(targetId);
        ItemStack head = target != null
                ? playerHead(target, "<white><bold>" + name + "</bold></white>", headLore, false)
                : icon(Material.PLAYER_HEAD, "<white><bold>" + name + "</bold></white>", headLore, false);
        inventory.setItem(SLOT_ACTION_TARGET, head);
        inventory.setItem(SLOT_SINGLE_SWORD, singleWeaponIcon(wp, targetId, WeaponCategory.SWORD, maxLevel));
        inventory.setItem(SLOT_SINGLE_AXE, singleWeaponIcon(wp, targetId, WeaponCategory.AXE_MACE, maxLevel));
        inventory.setItem(SLOT_SINGLE_BOW, singleWeaponIcon(wp, targetId, WeaponCategory.BOW_CROSSBOW, maxLevel));
        inventory.setItem(SLOT_SINGLE_SPEAR, singleWeaponIcon(wp, targetId, WeaponCategory.SPEAR_TRIDENT, maxLevel));
        inventory.setItem(SLOT_ACTION_BACK, backButton());
    }

    private ItemStack singleWeaponIcon(WeaponProficiencyService wp, UUID targetId, WeaponCategory category, int maxLevel) {
        int level = targetId == null ? 1 : wp.level(targetId, category);
        List<String> lore = new ArrayList<>();
        lore.add("<white>현재 레벨: Lv." + level + " / Lv." + maxLevel + "</white>");
        lore.add("<yellow>좌클릭</yellow> <gray>: +1 레벨</gray>");
        lore.add("<yellow>Shift+클릭</yellow> <gray>: +5 레벨</gray>");
        lore.add("<yellow>우클릭</yellow> <gray>: Lv." + maxLevel + "(최대)으로 설정</gray>");
        lore.add("<dark_gray>이 계열만 바뀌고 나머지 3계열은 그대로입니다.</dark_gray>");
        return icon(weaponIconMaterial(category), "<aqua><bold>" + category.displayName() + "</bold></aqua>", lore,
                level >= maxLevel);
    }

    private static WeaponCategory weaponCategoryAtSlot(int slot) {
        return switch (slot) {
            case SLOT_SINGLE_SWORD -> WeaponCategory.SWORD;
            case SLOT_SINGLE_AXE -> WeaponCategory.AXE_MACE;
            case SLOT_SINGLE_BOW -> WeaponCategory.BOW_CROSSBOW;
            case SLOT_SINGLE_SPEAR -> WeaponCategory.SPEAR_TRIDENT;
            default -> null;
        };
    }

    private void buildAdminConfirm(Inventory inventory, MenuHolder holder) {
        String name = holder.targetName() == null ? "?" : holder.targetName();
        inventory.setItem(SLOT_CONFIRM_YES, icon(Material.LIME_CONCRETE, "<green><bold>[확인]</bold></green>",
                List.of("<gray>" + name + "의 코인·출석·레벨을 처음 상태로 되돌립니다.</gray>",
                        "<yellow>인벤토리 아이템은 유지됩니다.</yellow>"), true));
        inventory.setItem(SLOT_CONFIRM_NO, icon(Material.RED_CONCRETE, "<red><bold>[취소]</bold></red>",
                List.of("<gray>돌아갑니다. 아무것도 바뀌지 않습니다.</gray>"), false));
    }

    private void buildAdminBooks(Inventory inventory) {
        SpecialEnchant[] values = SpecialEnchant.values();
        for (int i = 0; i < Math.min(values.length, BOOKS_SLOTS); i++) {
            SpecialEnchant enchant = values[i];
            List<String> lore = new ArrayList<>();
            lore.add("<gray>" + enchant.description() + "</gray>");
            lore.add("<dark_gray>적용 대상: " + enchant.slots() + (enchant.isTrigger() ? " · 발동형" : "") + "</dark_gray>");
            lore.add("<yellow>클릭 → 즉시 1권 지급</yellow>");
            inventory.setItem(i, icon(Material.ENCHANTED_BOOK,
                    "<gradient:#2cb67d:#7f5af0><bold>" + enchant.displayName() + "</bold></gradient> <dark_gray>(" + enchant.id() + ")</dark_gray>",
                    lore, true));
        }
        inventory.setItem(SLOT_BACK, backButton());
    }

    private void buildAdminToggles(Inventory inventory) {
        boolean fChain = plugin.rpgConfig().skillInputMode() == SkillInputMode.F_CHAIN;
        inventory.setItem(SLOT_TOGGLE_INPUT, icon(fChain ? Material.REDSTONE_TORCH : Material.LEVER,
                "<aqua><bold>입력 모드: " + (fChain ? "f_chain" : "direct") + "</bold></aqua>",
                List.of("<gray>클릭 → " + (fChain ? "direct" : "f_chain") + "로 전환</gray>"), fChain));
        boolean chop = plugin.getConfig().getBoolean("jobs.lumberjack.chop-tree.enabled", true);
        inventory.setItem(SLOT_TOGGLE_CHOP, icon(Material.IRON_AXE,
                "<yellow><bold>Chop Tree: " + onOff(chop) + "</bold></yellow>",
                List.of("<gray>jobs.lumberjack.chop-tree.enabled</gray>"), chop));
        boolean vein = plugin.getConfig().getBoolean("jobs.miner.vein-mine.enabled", true);
        inventory.setItem(SLOT_TOGGLE_VEIN, icon(Material.IRON_PICKAXE,
                "<yellow><bold>VeinMine: " + onOff(vein) + "</bold></yellow>",
                List.of("<gray>jobs.miner.vein-mine.enabled</gray>"), vein));
        boolean leaf = plugin.getConfig().getBoolean("jobs.lumberjack.fast-leaf-decay.enabled", true);
        inventory.setItem(SLOT_TOGGLE_LEAF, icon(Material.OAK_LEAVES,
                "<yellow><bold>FastLeafDecay: " + onOff(leaf) + "</bold></yellow>",
                List.of("<gray>jobs.lumberjack.fast-leaf-decay.enabled</gray>"), leaf));
        boolean allowBoth = plugin.getConfig().getBoolean("enchants.allow-speed-with-double-jump", false);
        inventory.setItem(SLOT_TOGGLE_SPEED_JUMP, icon(Material.IRON_BOOTS,
                "<light_purple><bold>신속 ↔ 2단 점프 배타: " + (allowBoth ? "OFF(함께 부착 가능)" : "ON(함께 부착 불가)") + "</bold></light_purple>",
                List.of("<gray>enchants.allow-speed-with-double-jump = " + allowBoth + "</gray>",
                        "<gray>클릭 → " + (allowBoth ? "배타 ON" : "배타 OFF") + "로 전환</gray>"), !allowBoth));
        boolean sidebar = plugin.rpgConfig().sidebarEnabled();
        inventory.setItem(SLOT_TOGGLE_SIDEBAR, icon(Material.ITEM_FRAME,
                "<gold><bold>사이드바 전체: " + onOff(sidebar) + "</bold></gold>",
                List.of("<gray>sidebar.enabled (모든 플레이어 공통)</gray>"), sidebar));
        // 0.6.0: 동적 난이도(Frontier) ON/OFF — scaling.enabled
        boolean scaling = plugin.rpgConfig().scalingEnabled();
        inventory.setItem(SLOT_TOGGLE_SCALING, icon(Material.ZOMBIE_HEAD,
                "<red><bold>동적 난이도(Frontier): " + onOff(scaling) + "</bold></red>",
                List.of("<gray>scaling.enabled (Frontier 월드 전용)</gray>",
                        "<gray>Homestead·Haven·분리 월드는 100% 바닐라 유지</gray>",
                        "<dark_gray>무기 숙련도 + 장비 점수로 몹 HP/공격력 스케일링</dark_gray>"), scaling));
        // 0.7.0: 정예 몹 스폰(Frontier) ON/OFF — special.wild-enabled (B안 자연 스폰 4% 승격)
        boolean specialWild = plugin.getConfig().getBoolean("special.wild-enabled", true);
        inventory.setItem(SLOT_TOGGLE_SPECIAL, icon(Material.SKELETON_SKULL,
                "<green><bold>정예 몹 스폰(Frontier): " + onOff(specialWild) + "</bold></green>",
                List.of("<gray>special.wild-enabled (Frontier 월드 전용)</gray>",
                        "<gray>자연 스폰 몹 4% 확률로 [정예] 승격 · 반경 64m 2마리 상한</gray>",
                        "<dark_gray>Homestead·Haven·분리 월드는 100% 바닐라 유지</dark_gray>"), specialWild));
        inventory.setItem(SLOT_BACK, backButton());
    }

    private static String onOff(boolean value) {
        return value ? "ON" : "OFF";
    }

    private ItemStack playerHead(Player player, String name, List<String> lore, boolean glow) {
        ItemStack head = icon(Material.PLAYER_HEAD, name, lore, glow);
        ItemMeta meta = head.getItemMeta();
        if (meta instanceof SkullMeta skull) {
            try {
                skull.setOwningPlayer(player);
                head.setItemMeta(skull);
            } catch (RuntimeException ignored) {
                // 테스트 프록시 등 실제 CraftPlayer가 아니면 기본 머리로 둡니다.
            }
        }
        return head;
    }

    // ------------------------------------------------------------------
    // Click handling
    // ------------------------------------------------------------------

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInventoryClick(InventoryClickEvent event) {
        Inventory top = event.getView().getTopInventory();
        if (!(top.getHolder() instanceof MenuHolder holder)) {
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
        handleClick(player, holder, rawSlot, event.getClick());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInventoryDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof MenuHolder) {
            event.setCancelled(true);
        }
    }

    /** 슬롯 클릭 처리 — 반환값은 무언가 동작했는지 여부. (자동 검증에서 직접 호출) */
    public boolean handleClick(Player player, MenuHolder holder, int slot) {
        return handleClick(player, holder, slot, ClickType.LEFT);
    }

    /** 0.10.2: 클릭 종류(좌클릭·Shift·우클릭)까지 받는 클릭 처리. */
    public boolean handleClick(Player player, MenuHolder holder, int slot, ClickType clickType) {
        if (player == null || holder == null || slot < 0 || slot >= SIZE) {
            return false;
        }
        switch (holder.screen()) {
            case MAIN -> {
                return handleMainClick(player, slot);
            }
            case QUESTS -> {
                return handleQuestsClick(player, slot);
            }
            case SKILLS -> {
                if (slot == SLOT_BACK) {
                    openMain(player);
                    return true;
                }
            }
            case JOBS -> {
                return handleJobsClick(player, slot);
            }
            case SETTINGS -> {
                return handleSettingsClick(player, slot);
            }
            case ADMIN -> {
                return handleAdminClick(player, slot);
            }
            case ADMIN_PLAYERS -> {
                return handleAdminPlayersClick(player, slot);
            }
            case ADMIN_PLAYER_ACTION -> {
                return handleAdminPlayerActionClick(player, holder, slot);
            }
            case ADMIN_WEAPON_INDIVIDUAL -> {
                return handleAdminWeaponIndividualClick(player, holder, slot, clickType);
            }
            case ADMIN_CONFIRM -> {
                return handleAdminConfirmClick(player, holder, slot);
            }
            case ADMIN_BOOKS -> {
                return handleAdminBooksClick(player, slot);
            }
            case ADMIN_TOGGLES -> {
                return handleAdminTogglesClick(player, slot);
            }
            default -> {
                return false;
            }
        }
        return false;
    }

    private boolean handleMainClick(Player player, int slot) {
        if (slot == SLOT_CALENDAR) {
            // 0.5.1: 달력 하단 "← 돌아가기" 클릭 시 /roy 메인으로 복귀
            core().openCalendar(player, () -> openMain(player));
            return true;
        }
        if (slot == SLOT_SHOP) {
            // 0.5.1: 상점 하단 "← 돌아가기" 클릭 시 /roy 메인으로 복귀
            core().openShop(player, () -> openMain(player));
            return true;
        }
        if (slot == SLOT_SKILLS) {
            openSkills(player);
            return true;
        }
        if (slot == SLOT_JOBS) {
            openJobs(player);
            return true;
        }
        if (slot == SLOT_SETTINGS) {
            openSettings(player);
            return true;
        }
        if (slot == SLOT_QUEST) {
            openQuests(player);
            return true;
        }
        if (slot == SLOT_PARTY) {
            plugin.partyMenu().open(player);
            return true;
        }
        if (slot == SLOT_ADMIN) {
            if (!hasAdmin(player)) {
                Msg.send(player, plugin, "no-permission", Map.of());
                return true;
            }
            openAdmin(player);
            return true;
        }
        return false;
    }

    /** 0.5.0: /roy 일일 퀘스트 화면 클릭 — 보상 수령은 절대 하지 않고 독서대 안내만 보냅니다. */
    private boolean handleQuestsClick(Player player, int slot) {
        if (slot == SLOT_BACK) {
            openMain(player);
            return true;
        }
        if (slot == QUESTS_SLOT_1 || slot == QUESTS_SLOT_2) {
            int questSlot = slot == QUESTS_SLOT_1 ? QuestService.SLOT_HUNT : QuestService.SLOT_RANDOM;
            DailyQuest quest = plugin.questService().quest(player, questSlot);
            if (quest == null) {
                return true;
            }
            if (quest.claimed()) {
                Msg.send(player, plugin, "quest-already-claimed", Map.of());
            } else if (quest.completed()) {
                // 완료 상태여도 /roy에서는 수령 불가 — 반드시 등록된 마을 게시판 독서대에서만 수령합니다.
                Msg.send(player, plugin, "quest-claim-at-board", Map.of());
            } else if (quest.type() == QuestType.ELITE_HUNT) {
                // 0.7.0: 미달성 정예 토벌 클릭 → Frontier에서 현상수배 소환 + 🧭 토벌 나침반 지급
                if (plugin.bountyService() != null) {
                    plugin.bountyService().requestBounty(player, quest);
                }
            } else {
                Msg.send(player, plugin, "quest-not-complete", Map.of(
                        "progress", String.valueOf(quest.progress()),
                        "goal", String.valueOf(quest.goal())));
            }
            return true;
        }
        return false;
    }

    private boolean handleJobsClick(Player player, int slot) {
        if (slot == SLOT_BACK) {
            openMain(player);
            return true;
        }
        int index = slot - JOBS_FIRST_SLOT;
        JobType[] values = JobType.values();
        if (index >= 0 && index < values.length) {
            JobType job = values[index];
            plugin.jobService().chooseOrSwitch(player, job);
            plugin.sidebarHud().refreshNow(player);
            openJobs(player);
            return true;
        }
        return false;
    }

    private boolean handleSettingsClick(Player player, int slot) {
        if (slot == SLOT_BACK) {
            openMain(player);
            return true;
        }
        if (slot == SLOT_SETTING_SKILL_MODE) {
            if (plugin.rpgConfig().skillInputMode() != SkillInputMode.F_CHAIN) {
                Msg.send(player, plugin, "skill-chain-direct-mode", Map.of());
                return true;
            }
            boolean on = plugin.skillChain().toggle(player);
            Msg.send(player, plugin, on ? "skill-chain-on" : "skill-chain-off", Map.of());
            if (plugin.rpgConfig().skillHudActionbarEnabled()) {
                plugin.skillHud().refreshNow(player);
            }
            plugin.sidebarHud().refreshNow(player);
            openSettings(player);
            return true;
        }
        if (slot == SLOT_SETTING_SIDEBAR) {
            boolean on = plugin.toggles().toggleSidebar(player);
            plugin.sidebarHud().refreshNow(player);
            Msg.sendRaw(player, plugin, on
                    ? "<green>사이드바를 켰습니다.</green>"
                    : "<gray>사이드바를 껐습니다.</gray>", Map.of());
            openSettings(player);
            return true;
        }
        if (slot == SLOT_SETTING_XP_BAR) {
            boolean on = plugin.toggles().toggleXpBar(player);
            if (!on) {
                plugin.xpBossBar().hide(player);
            }
            Msg.sendRaw(player, plugin, on
                    ? "<green>XP 보스바를 켰습니다.</green>"
                    : "<gray>XP 보스바를 껐습니다.</gray>", Map.of());
            openSettings(player);
            return true;
        }
        // 0.5.1: 사이드바 표시 항목 4개 개별 ON/OFF — 클릭 즉시 DB 저장 + 사이드바 즉시 갱신
        SidebarItem sidebarItem = switch (slot) {
            case SLOT_SETTING_SB_JOB -> SidebarItem.JOB;
            case SLOT_SETTING_SB_SKILL -> SidebarItem.SKILL;
            case SLOT_SETTING_SB_COINS -> SidebarItem.COINS;
            case SLOT_SETTING_SB_QUESTS -> SidebarItem.QUESTS;
            case SLOT_SETTING_SB_PARTY -> SidebarItem.PARTY;
            default -> null;
        };
        if (sidebarItem != null) {
            boolean on = plugin.toggles().toggleSidebarItem(player, sidebarItem);
            plugin.sidebarHud().refreshNow(player);
            Msg.sendRaw(player, plugin, on
                    ? "<green>사이드바 '" + sidebarItem.displayName() + "' 표시를 켰습니다.</green>"
                    : "<gray>사이드바 '" + sidebarItem.displayName() + "' 표시를 껐습니다.</gray>", Map.of());
            openSettings(player);
            return true;
        }
        return false;
    }

    private boolean handleAdminClick(Player player, int slot) {
        if (!hasAdmin(player)) {
            Msg.send(player, plugin, "no-permission", Map.of());
            return true;
        }
        if (slot == SLOT_BACK) {
            openMain(player);
            return true;
        }
        if (slot == SLOT_ADMIN_PLAYERS) {
            openAdminPlayers(player);
            return true;
        }
        if (slot == SLOT_ADMIN_BOOKS) {
            openAdminBooks(player);
            return true;
        }
        if (slot == SLOT_ADMIN_TOGGLES) {
            openAdminToggles(player);
            return true;
        }
        if (slot == SLOT_ADMIN_RELOAD) {
            reloadPlugins(player);
            return true;
        }
        return false;
    }

    private boolean handleAdminPlayersClick(Player player, int slot) {
        if (!hasAdmin(player)) {
            Msg.send(player, plugin, "no-permission", Map.of());
            return true;
        }
        if (slot == SLOT_BACK) {
            openAdmin(player);
            return true;
        }
        if (slot < ADMIN_PLAYER_SLOTS) {
            List<Player> online = onlinePlayersSorted();
            if (slot < online.size()) {
                Player target = online.get(slot);
                openAdminPlayerAction(player, target.getUniqueId(), target.getName());
                return true;
            }
        }
        return false;
    }

    private boolean handleAdminPlayerActionClick(Player admin, MenuHolder holder, int slot) {
        if (!hasAdmin(admin)) {
            Msg.send(admin, plugin, "no-permission", Map.of());
            return true;
        }
        UUID targetId = holder.target();
        String targetName = holder.targetName() == null ? "?" : holder.targetName();
        if (targetId == null) {
            return false;
        }
        if (slot == SLOT_ACTION_BACK) {
            openAdminPlayers(admin);
            return true;
        }
        if (slot == SLOT_FULL_RESET) {
            openAdminConfirm(admin, targetId, targetName);
            return true;
        }
        if (slot == SLOT_WEAPON_INDIVIDUAL) {
            openAdminWeaponIndividual(admin, targetId, targetName);
            return true;
        }
        Player target = Bukkit.getPlayer(targetId);
        if (slot == SLOT_WEAPON_PLUS1 || slot == SLOT_WEAPON_PLUS5 || slot == SLOT_WEAPON_MAX10 || slot == SLOT_WEAPON_RESET) {
            switch (slot) {
                case SLOT_WEAPON_PLUS1 -> plugin.weaponProficiency().addLevelsToAll(targetId, 1);
                case SLOT_WEAPON_PLUS5 -> plugin.weaponProficiency().addLevelsToAll(targetId, 5);
                case SLOT_WEAPON_MAX10 -> plugin.weaponProficiency().setLevelForAll(targetId,
                        Math.min(10, plugin.rpgConfig().weaponMaxLevel()));
                default -> plugin.weaponProficiency().resetWeapons(targetId);
            }
            refreshTarget(target);
            Msg.sendRaw(admin, plugin, "<green>" + targetName + " 무기 숙련도 설정을 적용했습니다.</green>", Map.of());
            openAdminPlayerAction(admin, targetId, targetName);
            return true;
        }
        if (slot == SLOT_JOB_PLUS1 || slot == SLOT_JOB_PLUS5 || slot == SLOT_JOB_MAX10 || slot == SLOT_JOB_RESET) {
            if (!plugin.jobService().hasData(targetId)) {
                Msg.sendRaw(admin, plugin, "<red>" + targetName + "님은 현재 접속 중이 아닙니다. /royrpg reset " + targetName
                        + " jobs 로 초기화할 수 있습니다.</red>", Map.of());
                return true;
            }
            switch (slot) {
                case SLOT_JOB_PLUS1 -> plugin.jobService().adminAddLevels(targetId, 1);
                case SLOT_JOB_PLUS5 -> plugin.jobService().adminAddLevels(targetId, 5);
                case SLOT_JOB_MAX10 -> plugin.jobService().adminSetAllLevels(targetId, plugin.rpgConfig().jobMaxLevel());
                default -> plugin.jobService().resetJobs(targetId);
            }
            refreshTarget(target);
            Msg.sendRaw(admin, plugin, "<green>" + targetName + " 보조직업 설정을 적용했습니다.</green>", Map.of());
            openAdminPlayerAction(admin, targetId, targetName);
            return true;
        }
        return false;
    }

    /** 0.10.2: 무기 계열 개별 조정 클릭 — 좌클릭 +1 · Shift+클릭 +5 · 우클릭 최대 레벨. */
    private boolean handleAdminWeaponIndividualClick(Player admin, MenuHolder holder, int slot, ClickType clickType) {
        if (!hasAdmin(admin)) {
            Msg.send(admin, plugin, "no-permission", Map.of());
            return true;
        }
        UUID targetId = holder.target();
        String targetName = holder.targetName() == null ? "?" : holder.targetName();
        if (targetId == null) {
            return false;
        }
        if (slot == SLOT_ACTION_BACK) {
            openAdminPlayerAction(admin, targetId, targetName);
            return true;
        }
        WeaponCategory category = weaponCategoryAtSlot(slot);
        if (category == null) {
            return false;
        }
        WeaponProficiencyService wp = plugin.weaponProficiency();
        int maxLevel = plugin.rpgConfig().weaponMaxLevel();
        int before = wp.level(targetId, category);
        boolean rightClick = clickType != null && clickType.isRightClick();
        int after;
        if (rightClick) {
            // 우클릭: 해당 계열을 최대 레벨(기본 Lv.20)으로 설정
            wp.setLevel(targetId, category, maxLevel);
            after = wp.level(targetId, category);
        } else {
            int delta = clickType != null && clickType.isShiftClick() ? 5 : 1;
            after = wp.addLevels(targetId, category, delta);
        }
        refreshTarget(Bukkit.getPlayer(targetId));
        Msg.sendRaw(admin, plugin, "<green>" + targetName + " · " + category.displayName() + " 숙련도 <white>Lv." + before
                + "</white> → <white>Lv." + after + "</white></green>", Map.of());
        openAdminWeaponIndividual(admin, targetId, targetName);
        return true;
    }

    private boolean handleAdminConfirmClick(Player admin, MenuHolder holder, int slot) {
        if (!hasAdmin(admin)) {
            Msg.send(admin, plugin, "no-permission", Map.of());
            return true;
        }
        UUID targetId = holder.target();
        String targetName = holder.targetName() == null ? "?" : holder.targetName();
        if (targetId == null) {
            return false;
        }
        if (slot == SLOT_CONFIRM_NO) {
            openAdminPlayerAction(admin, targetId, targetName);
            return true;
        }
        if (slot == SLOT_CONFIRM_YES) {
            // 0.4.0 전체 초기화: RoyCore(출석·코인) + RoyRPG(무기·보조직업·쿨타임) — 인벤토리 아이템은 그대로 둡니다.
            boolean coreOk = core().getAttendanceService().resetAll(targetId);
            plugin.resetAll(targetId);
            Msg.send(admin, plugin, coreOk ? "reset-success-full" : "reset-failed",
                    Map.of("player", targetName, "type", "all"));
            Player target = Bukkit.getPlayer(targetId);
            if (target != null) {
                Msg.sendRaw(target, plugin, "<yellow>관리자에 의해 캐릭터가 초기화되었습니다.</yellow> <gray>(인벤토리 아이템은 유지)</gray>", Map.of());
                refreshTarget(target);
            }
            openAdminPlayerAction(admin, targetId, targetName);
            return true;
        }
        return false;
    }

    private boolean handleAdminBooksClick(Player admin, int slot) {
        if (!hasAdmin(admin)) {
            Msg.send(admin, plugin, "no-permission", Map.of());
            return true;
        }
        if (slot == SLOT_BACK) {
            openAdmin(admin);
            return true;
        }
        SpecialEnchant[] values = SpecialEnchant.values();
        if (slot >= 0 && slot < Math.min(values.length, BOOKS_SLOTS)) {
            SpecialEnchant enchant = values[slot];
            ItemStack book = plugin.enchantBooks().createBook(enchant);
            boolean ok = core().getAttendanceService().grantItemsSafely(admin, List.of(book), "roygui:book");
            if (ok) {
                Msg.send(admin, plugin, "enchant-book-received", Map.of("enchant", enchant.displayName()));
            } else {
                Msg.sendRaw(admin, plugin, "<red>인챈트 북 지급에 실패했습니다.</red>", Map.of());
            }
            return true;
        }
        return false;
    }

    private boolean handleAdminTogglesClick(Player admin, int slot) {
        if (!hasAdmin(admin)) {
            Msg.send(admin, plugin, "no-permission", Map.of());
            return true;
        }
        if (slot == SLOT_BACK) {
            openAdmin(admin);
            return true;
        }
        switch (slot) {
            case SLOT_TOGGLE_INPUT -> {
                boolean fChain = plugin.rpgConfig().skillInputMode() == SkillInputMode.F_CHAIN;
                String next = fChain ? "direct" : "f_chain";
                saveConfigValue("skills.input-mode", next);
                plugin.reloadRpg();
                Msg.sendRaw(admin, plugin, "<green>입력 모드를 <white>" + next + "</white>(으)로 바꿨습니다.</green> <gray>(config.yml 저장)</gray>", Map.of());
            }
            case SLOT_TOGGLE_CHOP -> toggleBoolean(admin, "jobs.lumberjack.chop-tree.enabled", "Chop Tree");
            case SLOT_TOGGLE_VEIN -> toggleBoolean(admin, "jobs.miner.vein-mine.enabled", "VeinMine");
            case SLOT_TOGGLE_LEAF -> toggleBoolean(admin, "jobs.lumberjack.fast-leaf-decay.enabled", "FastLeafDecay");
            case SLOT_TOGGLE_SPEED_JUMP -> toggleBoolean(admin, "enchants.allow-speed-with-double-jump", "신속↔2단 점프 허용(배타 OFF)");
            case SLOT_TOGGLE_SCALING -> toggleBoolean(admin, "scaling.enabled", "동적 난이도(Frontier)");
            case SLOT_TOGGLE_SPECIAL -> toggleBoolean(admin, "special.wild-enabled", "정예 몹 스폰(Frontier)");
            case SLOT_TOGGLE_SIDEBAR -> {
                boolean next = !plugin.rpgConfig().sidebarEnabled();
                saveConfigValue("sidebar.enabled", next);
                plugin.reloadRpg();
                plugin.sidebarHud().refreshAll();
                Msg.sendRaw(admin, plugin, "<green>사이드바 전체를 <white>" + onOff(next) + "</white>(으)로 바꿨습니다.</green> <gray>(config.yml 저장)</gray>", Map.of());
            }
            default -> {
                return false;
            }
        }
        openAdminToggles(admin);
        return true;
    }

    private void toggleBoolean(Player admin, String path, String label) {
        boolean current = plugin.getConfig().getBoolean(path, path.equals("enchants.allow-speed-with-double-jump") ? false : true);
        boolean next = !current;
        saveConfigValue(path, next);
        plugin.reloadRpg();
        Msg.sendRaw(admin, plugin, "<green>" + label + " → <white>" + onOff(next) + "</white></green> <gray>(config.yml 저장)</gray>", Map.of());
    }

    /** config.yml의 해당 키를 주석을 살린 채 한 줄만 바꿉니다. 실패하면 YamlConfiguration으로 저장합니다. */
    public boolean saveConfigValue(String path, Object value) {
        File file = new File(plugin.getDataFolder(), "config.yml");
        boolean saved = ConfigFileEditor.setValue(file, path, value);
        if (!saved) {
            YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
            yaml.set(path, value);
            try {
                yaml.save(file);
                saved = true;
            } catch (IOException ex) {
                plugin.getLogger().log(java.util.logging.Level.WARNING, "config.yml 저장 실패: " + path, ex);
            }
        }
        return saved;
    }

    private void reloadPlugins(Player admin) {
        try {
            core().reloadAll();
            plugin.reloadRpg();
            Msg.sendRaw(admin, plugin, "<green>RoyCore + RoyRPG 설정을 다시 불러왔습니다.</green>", Map.of());
        } catch (RuntimeException ex) {
            plugin.getLogger().log(java.util.logging.Level.SEVERE, "GUI 플러그인 리로드 실패", ex);
            Msg.sendRaw(admin, plugin, "<red>리로드에 실패했습니다. 콘솔 로그를 확인하세요.</red>", Map.of());
        }
        openAdmin(admin);
    }

    private void refreshTarget(Player target) {
        if (target != null && target.isOnline()) {
            plugin.skillHud().refreshNow(target);
            plugin.sidebarHud().refreshNow(target);
        }
    }

    // ------------------------------------------------------------------
    // helpers
    // ------------------------------------------------------------------

    public static boolean hasAdmin(Player player) {
        return player != null && (player.isOp()
                || player.hasPermission("royrpg.admin")
                || player.hasPermission("roycore.admin"));
    }

    private static List<Player> onlinePlayersSorted() {
        List<Player> list = new ArrayList<>(Bukkit.getOnlinePlayers());
        list.sort((a, b) -> a.getName().compareToIgnoreCase(b.getName()));
        return list;
    }

    private static RoyCorePlugin core() {
        return RoyCorePlugin.getInstance();
    }
}
