package com.roy.roycore.command;

import com.roy.roycore.RoyCorePlugin;
import com.roy.roycore.attendance.AttendanceRecord;
import com.roy.roycore.attendance.AttendanceService;
import com.roy.roycore.attendance.CalendarSnapshot;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

/** /attendance [calendar|status|shop|withdraw <amount>|claim|give <player> <amount>] */
public final class AttendanceCommand implements TabExecutor {
    private final RoyCorePlugin plugin;

    public AttendanceCommand(RoyCorePlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            // 1.2.0: 기본 실행은 출석 달력 GUI 오픈 (기존 연속/누적 정보는 /attendance status)
            handleCalendar(sender);
            return true;
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "calendar" -> handleCalendar(sender);
            case "status", "info" -> handleStatus(sender);
            case "shop" -> handleShop(sender);
            case "withdraw" -> handleWithdraw(sender, args);
            case "claim" -> handleClaim(sender);
            case "give" -> handleGive(sender, args);
            default -> plugin.configManager().send(sender, "attendance-command-usage", Map.of());
        }
        return true;
    }

    private void handleCalendar(CommandSender sender) {
        Player player = requirePlayer(sender);
        if (player == null) {
            return;
        }
        if (!player.hasPermission("roycore.attendance.use")) {
            plugin.configManager().send(player, "no-permission", Map.of());
            return;
        }
        plugin.getAttendanceCalendar().open(player);
    }

    private void handleStatus(CommandSender sender) {
        Player player = requirePlayer(sender);
        if (player == null) {
            return;
        }
        if (!player.hasPermission("roycore.attendance.use")) {
            plugin.configManager().send(player, "no-permission", Map.of());
            return;
        }
        AttendanceRecord record = plugin.getAttendanceService().getRecord(player.getUniqueId());
        CalendarSnapshot snapshot = plugin.getAttendanceService().getCalendar(player);
        Map<String, String> placeholders = new LinkedHashMap<>();
        placeholders.put("cycle", String.valueOf(snapshot.cycleNumber()));
        placeholders.put("day", String.valueOf(snapshot.dayNum()));
        placeholders.put("streak", String.valueOf(record.streak()));
        placeholders.put("best", String.valueOf(record.bestStreak()));
        placeholders.put("total", String.valueOf(record.totalDays()));
        placeholders.put("balance", String.valueOf(record.balance()));
        placeholders.put("todayClaimed", snapshot.todayClaimed() ? "수령 완료" : "미수령");
        plugin.configManager().send(player, "attendance-info", placeholders);
    }

    private Player requirePlayer(CommandSender sender) {
        if (sender instanceof Player player) {
            return player;
        }
        plugin.configManager().send(sender, "no-player", Map.of());
        return null;
    }

    private void handleShop(CommandSender sender) {
        Player player = requirePlayer(sender);
        if (player == null) {
            return;
        }
        if (!player.hasPermission("roycore.attendance.shop")) {
            plugin.configManager().send(player, "no-permission", Map.of());
            return;
        }
        plugin.getAttendanceShop().open(player);
    }

    private void handleWithdraw(CommandSender sender, String[] args) {
        Player player = requirePlayer(sender);
        if (player == null) {
            return;
        }
        if (!player.hasPermission("roycore.attendance.use")) {
            plugin.configManager().send(player, "no-permission", Map.of());
            return;
        }
        int max = plugin.configManager().getInt("attendance.withdraw.max-per-command", 576);
        int amount;
        try {
            amount = args.length >= 2 ? Integer.parseInt(args[1]) : -1;
        } catch (NumberFormatException ex) {
            amount = -1;
        }
        AttendanceService.WithdrawResult result = plugin.getAttendanceService().withdrawCoins(player, amount);
        switch (result) {
            case SUCCESS -> {
                plugin.configManager().send(player, "attendance-withdraw-success", Map.of("amount", String.valueOf(amount)));
                if (plugin.getAttendanceService().getPendingCount(player.getUniqueId()) > 0) {
                    plugin.configManager().send(player, "attendance-withdraw-queued", Map.of());
                }
            }
            case INVALID_AMOUNT -> plugin.configManager().send(player, "attendance-withdraw-invalid", Map.of("max", String.valueOf(max)));
            case INSUFFICIENT -> plugin.configManager().send(player, "attendance-withdraw-insufficient", Map.of(
                    "balance", String.valueOf(plugin.getAttendanceService().getBalance(player.getUniqueId()))
            ));
            case ERROR -> plugin.configManager().send(player, "attendance-error", Map.of());
        }
    }

    private void handleClaim(CommandSender sender) {
        Player player = requirePlayer(sender);
        if (player == null) {
            return;
        }
        if (!player.hasPermission("roycore.attendance.use")) {
            plugin.configManager().send(player, "no-permission", Map.of());
            return;
        }
        int claimed = plugin.getAttendanceService().claimPendingRewards(player);
        if (claimed > 0) {
            plugin.configManager().send(player, "attendance-pending-claimed", Map.of("count", String.valueOf(claimed)));
        } else {
            plugin.configManager().send(player, "attendance-pending-none", Map.of());
        }
    }

    private void handleGive(CommandSender sender, String[] args) {
        if (!sender.hasPermission("roycore.attendance.admin")) {
            plugin.configManager().send(sender, "no-permission", Map.of());
            return;
        }
        if (args.length < 3) {
            plugin.configManager().send(sender, "attendance-give-usage", Map.of());
            return;
        }
        Player target = Bukkit.getPlayerExact(args[1]);
        if (target == null) {
            plugin.configManager().send(sender, "player-not-found", Map.of("player", args[1]));
            return;
        }
        long amount;
        try {
            amount = Long.parseLong(args[2]);
        } catch (NumberFormatException ex) {
            amount = -1L;
        }
        if (amount < 1L || amount > 1_000_000L) {
            plugin.configManager().send(sender, "attendance-withdraw-invalid", Map.of("max", "1000000"));
            return;
        }
        boolean added = plugin.getAttendanceService().addCoins(
                target.getUniqueId(),
                target.getName(),
                amount,
                "command-give"
        );
        if (!added) {
            plugin.configManager().send(sender, "attendance-error", Map.of());
            return;
        }
        plugin.configManager().send(sender, "attendance-give-success", Map.of(
                "player", target.getName(),
                "amount", String.valueOf(amount)
        ));
        if (!(sender instanceof Player player && player.getUniqueId().equals(target.getUniqueId()))) {
            plugin.configManager().send(target, "attendance-give-received", Map.of("amount", String.valueOf(amount)));
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            List<String> options = new ArrayList<>(List.of("calendar", "status", "shop", "withdraw", "claim"));
            if (sender.hasPermission("roycore.attendance.admin")) {
                options.add("give");
            }
            return RoyCoreCommand.filter(options, args[0]);
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("give") && sender.hasPermission("roycore.attendance.admin")) {
            List<String> names = new ArrayList<>();
            for (Player player : Bukkit.getOnlinePlayers()) {
                names.add(player.getName());
            }
            return RoyCoreCommand.filter(names, args[1]);
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("withdraw")) {
            return RoyCoreCommand.filter(List.of("1", "10", "50", "100"), args[1]);
        }
        if (args.length == 3 && args[0].equalsIgnoreCase("give") && sender.hasPermission("roycore.attendance.admin")) {
            return RoyCoreCommand.filter(List.of("10", "50", "100"), args[2]);
        }
        return List.of();
    }
}
