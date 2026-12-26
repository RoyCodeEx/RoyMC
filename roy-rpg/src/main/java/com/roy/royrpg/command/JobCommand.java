package com.roy.royrpg.command;

import com.roy.royrpg.RoyRPGPlugin;
import com.roy.royrpg.job.JobService;
import com.roy.royrpg.job.JobType;
import com.roy.royrpg.util.Msg;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** /job <status|list|switch|choose> [직업] */
public final class JobCommand implements TabExecutor {
    private final RoyRPGPlugin plugin;

    public JobCommand(RoyRPGPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (!(sender instanceof Player player)) {
            Msg.send(sender, plugin, "player-only", Map.of());
            return true;
        }
        if (args.length == 0 || args[0].equalsIgnoreCase("status")) {
            sendStatus(player);
            return true;
        }
        switch (args[0].toLowerCase(java.util.Locale.ROOT)) {
            case "list" -> sendList(player);
            case "switch", "choose", "select" -> {
                if (args.length < 2) {
                    Msg.send(player, plugin, "unknown-job-command", Map.of());
                    return true;
                }
                JobType job = JobType.fromId(args[1]);
                if (job == null) {
                    Msg.send(player, plugin, "job-unknown", Map.of());
                    return true;
                }
                plugin.jobService().chooseOrSwitch(player, job);
            }
            default -> Msg.send(player, plugin, "unknown-job-command", Map.of());
        }
        return true;
    }

    private void sendStatus(Player player) {
        JobService jobs = plugin.jobService();
        JobType active = jobs.activeJob(player.getUniqueId());
        StringBuilder sb = new StringBuilder("<gradient:#7f5af0:#2cb67d><bold>보조직업</bold></gradient> <gray>— " + player.getName() + "</gray>");
        if (active == null) {
            sb.append("<newline>").append("<yellow>활성 직업 없음</yellow> <gray>— /job choose <벌목꾼|광부|발굴가|낚시꾼></gray>");
        } else {
            JobService.JobProgress progress = jobs.progress(player.getUniqueId(), active);
            int need = plugin.rpgConfig().jobXpToNext(progress.level);
            sb.append("<newline><aqua>활성: ").append(active.displayName()).append(" Lv.").append(progress.level).append("</aqua>")
                    .append(progress.mastered ? " <gold>[마스터]</gold>" : " <gray>(" + progress.xp + " / " + need + " XP)</gray>");
        }
        sb.append("<newline>");
        for (JobType job : JobType.values()) {
            JobService.JobProgress progress = jobs.progress(player.getUniqueId(), job);
            sb.append("<gray>").append(job.displayName()).append(" <white>Lv.").append(progress.level).append("</white>")
                    .append(progress.mastered ? " <gold>★</gold>" : "").append("</gray>  ");
        }
        Msg.sendRaw(player, plugin, sb.toString(), Map.of());
    }

    private void sendList(Player player) {
        Msg.sendRaw(player, plugin, "<gradient:#7f5af0:#2cb67d><bold>보조직업 목록</bold></gradient>", Map.of());
        for (JobType job : JobType.values()) {
            int level = plugin.jobService().level(player.getUniqueId(), job);
            boolean mastered = plugin.jobService().isMastered(player.getUniqueId(), job);
            StringBuilder line = new StringBuilder("<yellow>/job choose " + job.id() + "</yellow> <white>" + job.displayName() + "</white> <gray>(" + job.toolName() + ") · Lv." + level + (mastered ? " ★마스터" : "") + "</gray>");
            for (int lv : new int[]{3, 5, 8, 10}) {
                String unlock = JobService.unlockDescription(job, lv);
                if (!unlock.isEmpty()) {
                    line.append("<newline>  <dark_gray>Lv.").append(lv).append("</dark_gray> <gray>").append(unlock).append("</gray>");
                }
            }
            Msg.sendRaw(player, plugin, line.toString(), Map.of());
        }
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String alias, @NotNull String[] args) {
        List<String> result = new ArrayList<>();
        if (args.length == 1) {
            for (String opt : new String[]{"status", "list", "choose", "switch"}) {
                if (opt.startsWith(args[0].toLowerCase(java.util.Locale.ROOT))) {
                    result.add(opt);
                }
            }
        } else if (args.length == 2 && (args[0].equalsIgnoreCase("choose") || args[0].equalsIgnoreCase("switch"))) {
            for (JobType job : JobType.values()) {
                if (job.id().startsWith(args[1].toLowerCase(java.util.Locale.ROOT)) || job.displayName().startsWith(args[1])) {
                    result.add(job.id());
                }
            }
        }
        return result;
    }
}
