package com.roy.royrpg.party;

import com.roy.royrpg.RoyRPGPlugin;
import com.roy.royrpg.util.Msg;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * 0.6.0 {@code /party} (별칭 {@code /p}) — 파티 명령어.
 *
 * <pre>
 *   /party create            파티 생성
 *   /party invite &lt;플레이어&gt;  초대 (60초 만료)
 *   /party accept | deny     초대 수락 / 거절
 *   /party leave             탈퇴 (리더는 다음 멤버에게 위임, 혼자면 해산)
 *   /party kick &lt;플레이어&gt;    추방 (리더만)
 *   /party disband           해산 (리더만)
 *   /party info              파티 정보
 *   /party chat &lt;메시지&gt;     파티 채팅
 * </pre>
 */
public final class PartyCommand implements TabExecutor {
    private static final String[] SUBCOMMANDS = {"create", "invite", "accept", "deny", "leave", "kick", "disband", "info", "chat"};

    private final RoyRPGPlugin plugin;

    public PartyCommand(RoyRPGPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label,
                             @NotNull String[] args) {
        if (!(sender instanceof Player player)) {
            Msg.send(sender, plugin, "player-only", Map.of());
            return true;
        }
        if (args.length == 0) {
            Msg.send(player, plugin, "party-usage", Map.of());
            return true;
        }
        PartyService parties = plugin.partyService();
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "create" -> parties.create(player);
            case "invite" -> {
                if (args.length < 2) {
                    Msg.send(player, plugin, "party-usage", Map.of());
                    return true;
                }
                Player target = Bukkit.getPlayerExact(args[1]);
                if (target == null) {
                    Msg.send(player, plugin, "party-target-not-found", Map.of("player", args[1]));
                    return true;
                }
                parties.invite(player, target);
            }
            case "accept" -> parties.accept(player);
            case "deny" -> parties.deny(player);
            case "leave" -> parties.leave(player);
            case "kick" -> {
                if (args.length < 2) {
                    Msg.send(player, plugin, "party-usage", Map.of());
                    return true;
                }
                parties.kick(player, args[1]);
            }
            case "disband" -> parties.disband(player);
            case "info" -> parties.sendInfo(player);
            case "chat" -> {
                if (args.length < 2) {
                    Msg.send(player, plugin, "party-usage", Map.of());
                    return true;
                }
                parties.chat(player, String.join(" ", java.util.Arrays.copyOfRange(args, 1, args.length)));
            }
            default -> Msg.send(player, plugin, "party-usage", Map.of());
        }
        return true;
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command,
                                                @NotNull String alias, @NotNull String[] args) {
        List<String> result = new ArrayList<>();
        if (args.length == 1) {
            String prefix = args[0].toLowerCase(Locale.ROOT);
            for (String sub : SUBCOMMANDS) {
                if (sub.startsWith(prefix)) {
                    result.add(sub);
                }
            }
            return result;
        }
        if (args.length == 2 && sender instanceof Player player) {
            String prefix = args[1].toLowerCase(Locale.ROOT);
            String sub = args[0].toLowerCase(Locale.ROOT);
            if (sub.equals("invite")) {
                String self = player.getName();
                for (Player online : Bukkit.getOnlinePlayers()) {
                    if (online.getName().equals(self)) {
                        continue;
                    }
                    if (online.getName().toLowerCase(Locale.ROOT).startsWith(prefix)) {
                        result.add(online.getName());
                    }
                }
            } else if (sub.equals("kick")) {
                for (PartyService.PartyMate mate : plugin.partyService().otherMembers(player)) {
                    if (mate.name() != null && mate.name().toLowerCase(Locale.ROOT).startsWith(prefix)) {
                        result.add(mate.name());
                    }
                }
            }
        }
        return result;
    }
}
