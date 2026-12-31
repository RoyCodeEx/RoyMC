package com.roy.roymob.command;

import com.roy.roymob.RoyMobPlugin;
import com.roy.roymob.api.ActiveBossInfo;
import com.roy.roymob.boss.BossManager;
import com.roy.roymob.boss.BossType;
import com.roy.roymob.config.MobConfig;
import com.roy.roymob.util.Msg;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.bukkit.Location;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** /roymob <spawn <ignis|gigantos|ragnar|nivea> [배율]|clear|list|gui|info> */
public final class RoyMobCommand implements TabExecutor {
    private final RoyMobPlugin plugin;

    public RoyMobCommand(RoyMobPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (args.length == 0) {
            Msg.send(sender, plugin, "unknown-command", Map.of());
            return true;
        }
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "spawn" -> handleSpawn(sender, args);
            case "clear" -> {
                if (!requireAdmin(sender)) {
                    return true;
                }
                int removed = plugin.bossManager().clearAll();
                Msg.send(sender, plugin, removed > 0 ? "clear-success" : "clear-none",
                        Map.of("count", String.valueOf(removed)));
            }
            case "list" -> handleList(sender);
            case "gui" -> {
                if (!requireAdmin(sender)) {
                    return true;
                }
                if (!(sender instanceof Player player)) {
                    Msg.send(sender, plugin, "player-only", Map.of());
                    return true;
                }
                plugin.bossTestGui().open(player);
            }
            case "info" -> handleInfo(sender);
            default -> Msg.send(sender, plugin, "unknown-command", Map.of());
        }
        return true;
    }

    private boolean requireAdmin(CommandSender sender) {
        if (!sender.hasPermission("roymob.admin")) {
            Msg.send(sender, plugin, "no-permission", Map.of());
            return false;
        }
        return true;
    }

    private void handleSpawn(CommandSender sender, String[] args) {
        if (!requireAdmin(sender)) {
            return;
        }
        if (!(sender instanceof Player player)) {
            Msg.send(sender, plugin, "player-only", Map.of());
            return;
        }
        if (args.length < 2) {
            Msg.send(sender, plugin, "spawn-usage", Map.of());
            return;
        }
        BossType type = BossType.byIdOrNull(args[1]);
        if (type == null) {
            Msg.send(sender, plugin, "spawn-unknown-boss", Map.of());
            return;
        }
        double multiplier = 1.0;
        if (args.length >= 3) {
            try {
                multiplier = Double.parseDouble(args[2]);
            } catch (NumberFormatException ex) {
                Msg.send(sender, plugin, "spawn-usage", Map.of());
                return;
            }
        }
        if (!Double.isFinite(multiplier) || multiplier < 0.1 || multiplier > 50.0) {
            Msg.send(sender, plugin, "spawn-usage", Map.of());
            return;
        }
        // 0.3.0: 선택 3번째 인자 [true|normal] — 기존 2인자 호출(일반 보스) 하위 호환 유지
        String tier = BossManager.TIER_NORMAL;
        if (args.length >= 4) {
            String rawTier = args[3].trim().toLowerCase(Locale.ROOT);
            if ("true".equals(rawTier)) {
                tier = BossManager.TIER_TRUE;
            } else if ("normal".equals(rawTier)) {
                tier = BossManager.TIER_NORMAL;
            } else {
                Msg.send(sender, plugin, "spawn-usage", Map.of());
                return;
            }
        }
        boolean trueBoss = BossManager.TIER_TRUE.equals(tier);
        Location spot = com.roy.roymob.gui.BossTestGui.spawnLocation(player);
        java.util.UUID id = plugin.bossManager().spawnBoss(type, spot, multiplier, BossManager.SOURCE_COMMAND, true, tier);
        if (id == null) {
            Msg.send(sender, plugin, "spawn-failed", Map.of("boss", Msg.plain(plugin.mobConfig().bossName(type, trueBoss), Map.of())));
            return;
        }
        Msg.send(sender, plugin, "spawn-success", Map.of(
                "boss", Msg.plain(plugin.mobConfig().bossName(type, trueBoss), Map.of()),
                "world", spot.getWorld() == null ? "?" : spot.getWorld().getName(),
                "x", String.valueOf(spot.getBlockX()),
                "y", String.valueOf(spot.getBlockY()),
                "z", String.valueOf(spot.getBlockZ()),
                "multiplier", String.valueOf(multiplier)));
    }

    private void handleList(CommandSender sender) {
        List<ActiveBossInfo> list = plugin.bossManager().activeBosses();
        if (list.isEmpty()) {
            Msg.send(sender, plugin, "list-empty", Map.of());
            return;
        }
        Msg.raw(sender, plugin, "list-header", Map.of("count", String.valueOf(list.size())));
        MobConfig cfg = plugin.mobConfig();
        for (ActiveBossInfo info : list) {
            BossType type = BossType.byIdOrNull(info.bossId());
            String tier = plugin.bossManager().tierOf(info.entityId());
            boolean trueBoss = BossManager.TIER_TRUE.equals(tier);
            String bossName = type == null ? info.bossId() : Msg.plain(cfg.bossName(type, trueBoss), Map.of());
            Msg.raw(sender, plugin, "list-entry", Map.of(
                    "boss", bossName,
                    "id", info.bossId(),
                    "world", info.world(),
                    "x", String.valueOf((int) Math.floor(info.x())),
                    "y", String.valueOf((int) Math.floor(info.y())),
                    "z", String.valueOf((int) Math.floor(info.z())),
                    "hp", String.valueOf((int) Math.round(info.health())),
                    "max_hp", String.valueOf((int) Math.round(info.maxHealth())),
                    "phase", Msg.plain(Msg.template(plugin, info.finalPhase() ? "phase-final" : "phase-normal",
                            info.finalPhase() ? "최종 페이즈" : "일반"), Map.of()),
                    "source", info.source()));
        }
    }

    private void handleInfo(CommandSender sender) {
        MobConfig cfg = plugin.mobConfig();
        Msg.raw(sender, plugin, "info-header", Map.of("version", plugin.getPluginMeta().getVersion()));
        StringBuilder bosses = new StringBuilder();
        for (BossType type : BossType.values()) {
            if (!bosses.isEmpty()) {
                bosses.append(", ");
            }
            bosses.append(type.id());
        }
        Map<String, String> ph = new java.util.HashMap<>();
        ph.put("bosses", bosses.toString());
        ph.put("active", String.valueOf(plugin.bossManager().activeCount()));
        ph.put("field", cfg.fieldEnabled() ? "ON" : "OFF");
        ph.put("worlds", String.join(",", cfg.fieldAllowedWorlds()));
        ph.put("forbidden", String.join(",", cfg.fieldForbiddenWorlds()));
        ph.put("interval", String.valueOf(cfg.fieldIntervalSeconds()));
        ph.put("max", String.valueOf(cfg.fieldMaxActive()));
        ph.put("replace", cfg.replaceAwakeningStone() ? "ON" : "OFF");
        ph.put("hp", String.valueOf(cfg.bossBaseMaxHealth()));
        ph.put("atk", String.valueOf(cfg.bossBaseAttackDamage()));
        ph.put("scale", String.valueOf(cfg.bossBaseScale()));
        Msg.raw(sender, plugin, "info-line", ph);
        StringBuilder mats = new StringBuilder();
        for (BossType type : BossType.values()) {
            if (!mats.isEmpty()) {
                mats.append(", ");
            }
            mats.append(plugin.items().materialPlainName(type.id()))
                    .append("(").append(cfg.bossMaterialId(type)).append(")");
        }
        Msg.raw(sender, plugin, "info-materials", Map.of("materials", mats.toString()));
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String alias, @NotNull String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1) {
            String p = args[0].toLowerCase(Locale.ROOT);
            for (String sub : List.of("spawn", "clear", "list", "gui", "info")) {
                if (sub.startsWith(p)) {
                    out.add(sub);
                }
            }
        } else if (args.length == 2 && args[0].equalsIgnoreCase("spawn")) {
            String p = args[1].toLowerCase(Locale.ROOT);
            for (BossType type : BossType.values()) {
                if (type.id().startsWith(p)) {
                    out.add(type.id());
                }
            }
        } else if (args.length == 3 && args[0].equalsIgnoreCase("spawn")) {
            out.add("1.0");
            out.add("1.5");
            out.add("2.0");
        } else if (args.length == 4 && args[0].equalsIgnoreCase("spawn")) {
            String p = args[3].toLowerCase(Locale.ROOT);
            for (String t : List.of("normal", "true")) {
                if (t.startsWith(p)) {
                    out.add(t);
                }
            }
        }
        return out;
    }
}
