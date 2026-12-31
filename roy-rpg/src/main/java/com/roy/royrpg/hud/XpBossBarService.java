package com.roy.royrpg.hud;

import com.roy.royrpg.RoyRPGPlugin;
import com.roy.royrpg.job.JobType;
import com.roy.royrpg.mob.RoyMobHook;
import com.roy.royrpg.util.Msg;
import com.roy.royrpg.weapon.WeaponCategory;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

/**
 * 0.4.0 XP 획득 상단 보스바 — 플레이어별 BossBar 1개를 재사용해
 * {@code ⛏ 광부 Lv.4 · 62% (+12 XP)} / {@code ⚔ 검 Lv.5 · 34% (+15 XP)} 를 표시하고
 * {@code xp-bossbar.duration-ticks}(기본 60틱 = 3초) 뒤 자동으로 숨깁니다. 액션바 스킬 HUD와 충돌 0.
 */
public final class XpBossBarService {
    private final RoyRPGPlugin plugin;
    private final Map<UUID, BossBar> bars = new HashMap<>();
    private final Map<UUID, Player> viewers = new HashMap<>();
    private final Map<UUID, Long> generation = new HashMap<>();
    private final Map<UUID, String> lastText = new HashMap<>();
    private final Set<UUID> visible = new HashSet<>();
    /** 0.14.3: RoyMob 보스바가 표시 중이어서 경험치 보스바를 숨긴 플레이어. */
    private final Set<UUID> bossSuppressed = new HashSet<>();
    /** 0.14.3: 숨김 중 쌓인 마지막 경험치 문구·진행률 (보스바가 사라지면 자동 복구). */
    private final Map<UUID, String> pendingText = new HashMap<>();
    private final Map<UUID, Double> pendingRatio = new HashMap<>();
    private final Map<UUID, Double> lastRatio = new HashMap<>();
    private BukkitTask bossSuppressionTask;

    public XpBossBarService(RoyRPGPlugin plugin) {
        this.plugin = plugin;
    }

    /** 0.14.3: RoyMob 보스바 충돌 해소 감시 태스크 시작 (5틱마다 온라인 플레이어 확인). */
    public void start() {
        stopTask();
        bossSuppressionTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tickBossSuppression, 5L, 5L);
    }

    private void stopTask() {
        if (bossSuppressionTask != null) {
            bossSuppressionTask.cancel();
            bossSuppressionTask = null;
        }
    }

    public boolean isBossSuppressionTaskRunning() {
        return bossSuppressionTask != null && !bossSuppressionTask.isCancelled();
    }

    public void stop() {
        stopTask();
        for (Player player : new java.util.ArrayList<>(viewers.values())) {
            hide(player);
        }
        bars.clear();
        viewers.clear();
        generation.clear();
        lastText.clear();
        visible.clear();
        bossSuppressed.clear();
        pendingText.clear();
        pendingRatio.clear();
        lastRatio.clear();
    }

    public void clearPlayer(Player player) {
        if (player == null) {
            return;
        }
        UUID id = player.getUniqueId();
        hide(player);
        bars.remove(id);
        viewers.remove(id);
        generation.remove(id);
        lastText.remove(id);
        visible.remove(id);
        bossSuppressed.remove(id);
        pendingText.remove(id);
        pendingRatio.remove(id);
        lastRatio.remove(id);
    }

    public boolean isVisible(UUID playerId) {
        return playerId != null && visible.contains(playerId);
    }

    /** 0.14.3 진단용: 이 플레이어가 RoyMob 보스바 때문에 경험치 보스바를 숨긴 상태인지. */
    public boolean isBossSuppressed(UUID playerId) {
        return playerId != null && bossSuppressed.contains(playerId);
    }

    /** 0.14.3: 지금 이 플레이어에게 RoyMob 보스바가 보이는지(설정 OFF면 항상 false). */
    public boolean isSuppressedByBoss(Player player) {
        if (player == null || !plugin.rpgConfig().xpBossBarHideDuringBoss()) {
            return false;
        }
        return RoyMobHook.isBossBarVisibleTo(player.getUniqueId());
    }

    private void tickBossSuppression() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            try {
                refreshBossSuppression(player);
            } catch (RuntimeException ignored) {
                // 무시 — 다음 틱에 다시 시도
            }
        }
    }

    /**
     * 0.14.3: 플레이어 1명의 보스바 충돌 상태를 갱신합니다.
     * — RoyMob 보스바가 보이면 상단 경험치 보스바를 숨기고(보던 문구·진행률은 보관),
     * — 보스바가 사라지면(보스 처치/사망 · 64블록 이탈 · 제거) 보관해 둔 경험치 보스바를 자동으로 다시 보여 줍니다.
     * (자동 검증에서는 가짜 플레이어로 직접 호출할 수 있게 public)
     */
    public void refreshBossSuppression(Player player) {
        if (player == null || !player.isOnline()) {
            return;
        }
        UUID id = player.getUniqueId();
        if (!plugin.rpgConfig().xpBossBarHideDuringBoss()) {
            if (bossSuppressed.remove(id)) {
                restoreAfterBoss(player, id);
            }
            return;
        }
        boolean bossVisible = RoyMobHook.isBossBarVisibleTo(id);
        if (bossVisible) {
            if (visible.contains(id)) {
                if (pendingText.get(id) == null) {
                    pendingText.put(id, lastText.get(id));
                }
                if (pendingRatio.get(id) == null) {
                    pendingRatio.put(id, lastRatio.getOrDefault(id, 0.0));
                }
                hide(player);
            }
            bossSuppressed.add(id);
        } else if (bossSuppressed.remove(id)) {
            restoreAfterBoss(player, id);
        }
    }

    private void restoreAfterBoss(Player player, UUID id) {
        String text = pendingText.remove(id);
        Double ratio = pendingRatio.remove(id);
        if (text == null || text.isBlank() || ratio == null) {
            return;
        }
        if (!isEnabled(player) || isSuppressedByWave(player)) {
            return;
        }
        show(player, text, ratio);
    }

    public String lastText(UUID playerId) {
        return playerId == null ? "" : lastText.getOrDefault(playerId, "");
    }

    public boolean isEnabled(Player player) {
        if (player == null) {
            return false;
        }
        if (!plugin.rpgConfig().xpBossBarEnabled()) {
            return false;
        }
        // 0.8.0: Wave 진행 중에는 참가자의 XP 3초 보스바를 억제합니다 (종료 시 자동 복귀).
        if (isSuppressedByWave(player)) {
            return false;
        }
        return plugin.toggles() == null || plugin.toggles().xpBarEnabled(player.getUniqueId());
    }

    /** 0.8.0: 이 플레이어가 진행 중인 Frontier Wave의 참가자면 XP 보스바를 숨깁니다. */
    public boolean isSuppressedByWave(Player player) {
        return player != null && plugin.waveService() != null && plugin.waveService().isParticipant(player.getUniqueId());
    }

    /** 보조직업 XP 획득 표시. ratio = 다음 레벨까지 진행률(0~1). */
    public void showJobXp(Player player, JobType job, int level, double ratio, int xpGain) {
        if (player == null || job == null || !isEnabled(player)) {
            return;
        }
        String text = fill(plugin.rpgConfig().xpBossBarFormat(), Map.of(
                "icon", jobIcon(job),
                "name", job.displayName(),
                "level", String.valueOf(level),
                "percent", String.valueOf(percent(ratio)),
                "xp", String.valueOf(Math.max(1, xpGain))));
        show(player, text, ratio);
    }

    /** 무기 숙련도 XP 획득 표시. */
    public void showWeaponXp(Player player, WeaponCategory category, int level, double ratio, double xpGain) {
        if (player == null || category == null || !isEnabled(player)) {
            return;
        }
        int shownXp = Math.max(1, (int) Math.round(xpGain));
        String text = fill(plugin.rpgConfig().xpBossBarFormat(), Map.of(
                "icon", weaponIcon(category),
                "name", category.displayName(),
                "level", String.valueOf(level),
                "percent", String.valueOf(percent(ratio)),
                "xp", String.valueOf(shownXp)));
        show(player, text, ratio);
    }

    /** 계산된 문구·진행률로 보스바를 표시하고 duration-ticks 뒤 자동 숨김을 예약합니다. */
    public void show(Player player, String rawText, double ratio) {
        if (player == null || !player.isOnline() || rawText == null || rawText.isBlank()) {
            return;
        }
        if (isSuppressedByWave(player)) {
            return; // 0.8.0: Wave 보스바에 양보 — 웨이브 종료 후 자동 복귀
        }
        UUID id = player.getUniqueId();
        lastRatio.put(id, ratio);
        if (isSuppressedByBoss(player)) {
            // 0.14.3: RoyMob 보스바에 양보 — 숨기고 문구·진행률을 보관해 보스바가 사라지면 복구
            bossSuppressed.add(id);
            pendingText.put(id, rawText);
            pendingRatio.put(id, ratio);
            if (visible.contains(id)) {
                hide(player);
            }
            return;
        }
        BossBar bar = bars.get(id);
        if (bar == null) {
            bar = BossBar.bossBar(Component.empty(), 1.0f, plugin.rpgConfig().xpBossBarColor(),
                    plugin.rpgConfig().xpBossBarOverlay());
            bars.put(id, bar);
        } else {
            bar.color(plugin.rpgConfig().xpBossBarColor());
            bar.overlay(plugin.rpgConfig().xpBossBarOverlay());
        }
        bar.name(Msg.parse(rawText, Map.of()));
        bar.progress((float) Math.max(0.0, Math.min(1.0, ratio)));
        viewers.put(id, player);
        player.showBossBar(bar);
        visible.add(id);
        lastText.put(id, rawText);
        long gen = generation.merge(id, 1L, Long::sum);
        long duration = plugin.rpgConfig().xpBossBarDurationTicks();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (generation.getOrDefault(id, -1L) == gen) {
                hideById(id);
            }
        }, Math.max(1L, duration));
    }

    /** 즉시 숨깁니다(토글 OFF 등). */
    public void hide(Player player) {
        if (player == null) {
            return;
        }
        UUID id = player.getUniqueId();
        BossBar bar = bars.get(id);
        if (bar != null && player.isOnline()) {
            player.hideBossBar(bar);
        }
        visible.remove(id);
    }

    private void hideById(UUID id) {
        Player player = viewers.get(id);
        BossBar bar = bars.get(id);
        if (player != null && bar != null && player.isOnline()) {
            player.hideBossBar(bar);
        }
        visible.remove(id);
    }

    private static int percent(double ratio) {
        return (int) Math.round(Math.max(0.0, Math.min(1.0, ratio)) * 100.0);
    }

    private static String fill(String template, Map<String, String> values) {
        String out = template == null ? "" : template;
        for (Map.Entry<String, String> entry : values.entrySet()) {
            out = out.replace("{" + entry.getKey() + "}", entry.getValue() == null ? "" : entry.getValue());
        }
        return out;
    }

    public static String jobIcon(JobType job) {
        return switch (job) {
            case LUMBERJACK -> "🪓";
            case MINER -> "⛏";
            case EXCAVATOR -> "🪨";
            case FISHER -> "🎣";
            case FARMER -> "🌾";
        };
    }

    public static String weaponIcon(WeaponCategory category) {
        return switch (category) {
            case SWORD -> "⚔";
            case AXE_MACE -> "🪓";
            case BOW_CROSSBOW -> "🏹";
            case SPEAR_TRIDENT -> "🔱";
        };
    }

    /** 설정 색 이름(BLUE/PINK/RED/GREEN/YELLOW/PURPLE/WHITE) → adventure BossBar.Color. */
    public static BossBar.Color parseColor(String raw) {
        String key = raw == null ? "BLUE" : raw.trim().toUpperCase(Locale.ROOT);
        return switch (key) {
            case "PINK" -> BossBar.Color.PINK;
            case "RED" -> BossBar.Color.RED;
            case "GREEN" -> BossBar.Color.GREEN;
            case "YELLOW" -> BossBar.Color.YELLOW;
            case "PURPLE" -> BossBar.Color.PURPLE;
            case "WHITE" -> BossBar.Color.WHITE;
            default -> BossBar.Color.BLUE;
        };
    }

    /** 설정 오버레이 이름(SOLID/NOTCHED_6/NOTCHED_10/NOTCHED_12/NOTCHED_20) → adventure BossBar.Overlay. */
    public static BossBar.Overlay parseOverlay(String raw) {
        String key = raw == null ? "SOLID" : raw.trim().toUpperCase(Locale.ROOT);
        return switch (key) {
            case "NOTCHED_6" -> BossBar.Overlay.NOTCHED_6;
            case "NOTCHED_10" -> BossBar.Overlay.NOTCHED_10;
            case "NOTCHED_12" -> BossBar.Overlay.NOTCHED_12;
            case "NOTCHED_20" -> BossBar.Overlay.NOTCHED_20;
            default -> BossBar.Overlay.PROGRESS;
        };
    }
}
