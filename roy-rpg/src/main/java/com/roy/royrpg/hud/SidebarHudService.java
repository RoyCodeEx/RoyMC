package com.roy.royrpg.hud;

import com.roy.roycore.RoyCorePlugin;
import com.roy.royrpg.RoyRPGPlugin;
import com.roy.royrpg.job.JobType;
import com.roy.royrpg.quest.DailyQuest;
import com.roy.royrpg.quest.QuestType;
import com.roy.royrpg.settings.PlayerToggleService.SidebarItem;
import com.roy.royrpg.skill.SkillInputMode;
import com.roy.royrpg.util.Msg;
import io.papermc.paper.scoreboard.numbers.NumberFormat;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Score;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.ScoreboardManager;

/**
 * 0.4.0 우측 3줄 미니 사이드바 Scoreboard (A안).
 * <pre>
 *   ✦ RoyMC
 *   보조직업: 광부 Lv.4
 *   스킬 모드: ON
 *   출석 코인: 45
 * </pre>
 * 기본 ON({@code sidebar.enabled: true}) · 개인별 ON/OFF 토글({@link com.roy.royrpg.settings.PlayerToggleService})
 * · {@code sidebar.refresh-ticks}(기본 20틱)마다 갱신 · 퇴장/종료 시 정리.
 */
public final class SidebarHudService {
    public static final String OBJECTIVE_NAME = "royrpg_sidebar";

    private final RoyRPGPlugin plugin;
    private final Map<UUID, Scoreboard> boards = new HashMap<>();
    private final Set<UUID> shown = new HashSet<>();
    private BukkitTask task;

    public SidebarHudService(RoyRPGPlugin plugin) {
        this.plugin = plugin;
    }

    public void start() {
        restartTask();
    }

    public void restartTask() {
        if (task != null) {
            task.cancel();
            task = null;
        }
        long interval = Math.max(5, plugin.rpgConfig().sidebarRefreshTicks());
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, interval, interval);
    }

    public void stop() {
        if (task != null) {
            task.cancel();
            task = null;
        }
        for (Player player : Bukkit.getOnlinePlayers()) {
            resetToMain(player);
        }
        boards.clear();
        shown.clear();
    }

    /** 전역 사이드바 설정 변경(관리자 토글) 직후 모두 다시 그립니다. */
    public void refreshAll() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            render(player);
        }
    }

    public void tick() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.isOnline()) {
                render(player);
            }
        }
    }

    public void refreshNow(Player player) {
        if (player != null && player.isOnline()) {
            render(player);
        }
    }

    public void clearPlayer(UUID playerId) {
        boards.remove(playerId);
        shown.remove(playerId);
    }

    /** 이 플레이어에게 사이드바를 표시해야 하는지 (전역 설정 + 개인 토글 + 표시 항목 1개 이상 ON). */
    public boolean isEnabledFor(Player player) {
        if (player == null) {
            return false;
        }
        if (!plugin.rpgConfig().sidebarEnabled()) {
            return false;
        }
        if (plugin.toggles() == null) {
            return true;
        }
        UUID id = player.getUniqueId();
        return plugin.toggles().sidebarEnabled(id) && plugin.toggles().anySidebarItemEnabled(id);
    }

    public boolean isShown(UUID playerId) {
        return playerId != null && shown.contains(playerId);
    }

    /** 0.5.1: 퀘스트 종류별 사이드바용 짧은 이름 (바닐라·Bedrock 안전 길이). */
    public static String questShortName(QuestType type) {
        if (type == null) {
            return "퀘스트";
        }
        return switch (type) {
            case HUNT -> "사냥";
            case MINING -> "광석";
            case LUMBER -> "벌목";
            case FISHING -> "낚시";
            case FARMING -> "농사";
            case ELITE_HUNT -> "정예";
            case WAVE_CLEAR -> "웨이브";
        };
    }

    /** 0.5.1: 퀘스트 1개의 사이드바 한 줄 — 진행 중 "사냥 5/12" · 완료 "사냥 완료! 게시판" · 수령 "사냥 수령 완료". */
    public static String questLine(QuestType type, int progress, int goal, boolean completed, boolean claimed) {
        String name = questShortName(type);
        if (claimed) {
            return "<gray>" + name + " 수령 완료</gray>";
        }
        if (completed) {
            return "<green>" + name + " 완료! 게시판</green>";
        }
        return "<aqua>" + name + "</aqua> <white>" + Math.min(progress, goal) + "/" + goal + "</white>";
    }

    /**
     * 테스트·문서용: 사이드바에 표시될 줄의 MiniMessage 원문.
     * 0.5.1: 켜진 항목만 순서대로(보조직업 → 스킬 모드 → 출석 코인 → 일일 퀘스트 2줄). 전부 끄면 빈 목록.
     */
    public List<String> buildLines(Player player) {
        List<String> lines = new ArrayList<>(5);
        if (player == null) {
            return lines;
        }
        UUID id = player.getUniqueId();
        var toggles = plugin.toggles();
        if (toggles != null && !toggles.anySidebarItemEnabled(id)) {
            return lines;
        }
        if (toggles == null || toggles.sidebarItemEnabled(id, SidebarItem.JOB)) {
            JobType active = plugin.jobService().activeJob(id);
            String jobText;
            if (active == null) {
                jobText = plugin.rpgConfig().getString("sidebar.job-none", "없음");
            } else {
                jobText = active.displayName() + " Lv." + plugin.jobService().level(id, active);
            }
            lines.add(plugin.rpgConfig().getString("sidebar.line-1", "보조직업: {job}").replace("{job}", jobText));
        }
        if (toggles == null || toggles.sidebarItemEnabled(id, SidebarItem.SKILL)) {
            String modeText;
            if (plugin.rpgConfig().skillInputMode() == SkillInputMode.F_CHAIN) {
                boolean on = plugin.skillChain().isEnabled(id);
                modeText = on ? plugin.rpgConfig().getString("sidebar.mode-on", "ON")
                        : plugin.rpgConfig().getString("sidebar.mode-off", "OFF");
            } else {
                modeText = plugin.rpgConfig().getString("sidebar.mode-direct", "DIRECT");
            }
            lines.add(plugin.rpgConfig().getString("sidebar.line-2", "스킬 모드: {mode}").replace("{mode}", modeText));
        }
        if (toggles == null || toggles.sidebarItemEnabled(id, SidebarItem.COINS)) {
            RoyCorePlugin core = RoyCorePlugin.instanceOrNull();
            long coins = core == null ? 0L : core.getBalance(id);
            lines.add(plugin.rpgConfig().getString("sidebar.line-3", "출석 코인: {coins}").replace("{coins}", String.valueOf(coins)));
        }
        if ((toggles == null || toggles.sidebarItemEnabled(id, SidebarItem.QUESTS)) && plugin.questService() != null) {
            for (DailyQuest quest : plugin.questService().quests(player)) {
                lines.add(questLine(quest.type(), quest.progress(), quest.goal(), quest.completed(), quest.claimed()));
            }
        }
        // 0.6.0: 파티원 줄 — sb_party ON이고 파티에 소속 중이면 다른 팀원(최대 3명)을 짧은 1줄씩
        if ((toggles == null || toggles.sidebarItemEnabled(id, SidebarItem.PARTY)) && plugin.partyService() != null) {
            lines.addAll(partyLines(player));
        }
        return lines;
    }

    /**
     * 0.6.0: 파티원 줄. 다른 팀원(최대 3명)을 짧게 표시합니다.
     * <ul>
     *   <li>같은 월드: {@code 김민수 ❤18 24m} (체력·거리)</li>
     *   <li>다른 월드: {@code 김민수 다른월드}</li>
     *   <li>오프라인: {@code 김민수 오프라인}</li>
     * </ul>
     * Bedrock 줄 잘림을 감안해 이름은 {@code sidebar.party-name-max-length}(기본 10자)까지만 쓰고
     * 전체 평문 길이를 24자 이하로 맞춥니다.
     */
    public List<String> partyLines(Player viewer) {
        List<String> lines = new ArrayList<>(3);
        if (viewer == null || plugin.partyService() == null) {
            return lines;
        }
        var cfg = plugin.rpgConfig();
        int maxName = cfg.sidebarPartyNameMaxLength();
        for (var mate : plugin.partyService().otherMembers(viewer)) {
            String name = mate.name() == null ? "?" : mate.name();
            if (name.length() > maxName) {
                name = name.substring(0, maxName);
            }
            Player other = mate.player();
            String line;
            if (other == null || !other.isOnline()) {
                line = cfg.sidebarPartyOffline().replace("{name}", name);
            } else if (sameWorld(viewer, other)) {
                int hp = (int) Math.ceil(Math.max(0.0, other.getHealth()));
                int dist = 0;
                try {
                    dist = (int) Math.round(other.getLocation().distance(viewer.getLocation()));
                } catch (RuntimeException ignored) {
                    dist = 0;
                }
                line = cfg.sidebarPartyFormat()
                        .replace("{name}", name)
                        .replace("{hp}", String.valueOf(hp))
                        .replace("{dist}", String.valueOf(dist));
            } else {
                line = cfg.sidebarPartyOtherWorld().replace("{name}", name);
            }
            lines.add(fitLine(line, 24));
        }
        return lines;
    }

    private static boolean sameWorld(Player a, Player b) {
        try {
            return a.getWorld() != null && b.getWorld() != null && a.getWorld().equals(b.getWorld());
        } catch (RuntimeException ex) {
            return false;
        }
    }

    /** 색 태그를 뺀 평문 길이가 max를 넘으면 잘라냅니다(Bedrock/바닐라 사이드바 안전 길이). */
    private static String fitLine(String miniMessage, int max) {
        String flat = net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText()
                .serialize(Msg.parse(miniMessage, Map.of()));
        if (flat.length() <= max) {
            return miniMessage;
        }
        return flat.substring(0, Math.max(1, max - 1)) + "…";
    }

    private void render(Player player) {
        UUID id = player.getUniqueId();
        if (!isEnabledFor(player)) {
            if (shown.remove(id)) {
                resetToMain(player);
            }
            return;
        }
        ScoreboardManager manager = Bukkit.getScoreboardManager();
        if (manager == null) {
            return;
        }
        Scoreboard board = boards.get(id);
        Objective objective = board == null ? null : board.getObjective(OBJECTIVE_NAME);
        if (board == null || objective == null) {
            board = manager.getNewScoreboard();
            objective = board.registerNewObjective(OBJECTIVE_NAME, Criteria.DUMMY,
                    Msg.parse(plugin.rpgConfig().getString("sidebar.title", "✦ RoyMC"), Map.of()));
            objective.setDisplaySlot(DisplaySlot.SIDEBAR);
            boards.put(id, board);
        }
        List<String> lines = buildLines(player);
        if (lines.isEmpty()) {
            if (shown.remove(id)) {
                resetToMain(player);
            }
            return;
        }
        int score = lines.size();
        for (int i = 0; i < lines.size(); i++) {
            Score entry = objective.getScore("roy_line_" + i);
            entry.setScore(score - i);
            entry.customName(Msg.parse(lines.get(i), Map.of()));
            entry.numberFormat(NumberFormat.blank());
        }
        player.setScoreboard(board);
        shown.add(id);
    }

    private void resetToMain(Player player) {
        ScoreboardManager manager = Bukkit.getScoreboardManager();
        if (manager != null && player != null && player.isOnline()) {
            player.setScoreboard(manager.getMainScoreboard());
        }
    }

    /** 관리자 토글용 전체 해제 — 모든 온라인 플레이어의 사이드바를 즉시 내립니다. */
    public void clearAllShown() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (shown.remove(player.getUniqueId())) {
                resetToMain(player);
            }
        }
    }
}
