package com.roy.royrpg.command;

import com.roy.royrpg.RoyRPGPlugin;
import com.roy.royrpg.enchants.SpecialEnchant;
import com.roy.royrpg.job.JobService;
import com.roy.royrpg.job.JobType;
import com.roy.royrpg.skill.SkillInputMode;
import com.roy.royrpg.skill.SkillSelectionService;
import com.roy.royrpg.util.Msg;
import com.roy.royrpg.weapon.WeaponCategory;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** /royrpg <status|toggle|skill|swap|info|reload|givebook|xp|setlevel> */
public final class RoyRpgCommand implements TabExecutor {
    private final RoyRPGPlugin plugin;

    public RoyRpgCommand(RoyRPGPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (args.length == 0) {
            if (sender instanceof Player player) {
                sendStatus(player);
            } else {
                Msg.send(sender, plugin, "unknown-command", Map.of());
            }
            return true;
        }
        switch (args[0].toLowerCase(java.util.Locale.ROOT)) {
            case "status" -> {
                if (sender instanceof Player player) {
                    sendStatus(player);
                } else {
                    Msg.send(sender, plugin, "player-only", Map.of());
                }
            }
            case "skill" -> {
                if (args.length >= 2 && args[1].equalsIgnoreCase("swap")) {
                    handleSwap(sender);
                } else if (sender instanceof Player player) {
                    sendStatus(player);
                } else {
                    Msg.send(sender, plugin, "player-only", Map.of());
                }
            }
            case "swap" -> handleSwap(sender);
            case "toggle" -> handleToggle(sender);
            case "info" -> sendInfo(sender);
            case "reload" -> {
                if (!requireAdmin(sender)) {
                    return true;
                }
                plugin.reloadRpg();
                Msg.send(sender, plugin, "reload-success", Map.of());
            }
            case "givebook" -> {
                if (!requireAdmin(sender)) {
                    return true;
                }
                handleGiveBook(sender, args);
            }
            case "xp" -> {
                if (!requireAdmin(sender)) {
                    return true;
                }
                handleXp(sender, args);
            }
            case "setlevel" -> {
                if (!requireAdmin(sender)) {
                    return true;
                }
                handleSetLevel(sender, args);
            }
            default -> Msg.send(sender, plugin, "unknown-command", Map.of());
        }
        return true;
    }

    /** 0.2.0: /royrpg swap, /royrpg skill swap — 손에 든 무기의 현재 스킬 슬롯 1↔2 전환. */
    private void handleSwap(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            Msg.send(sender, plugin, "player-only", Map.of());
            return;
        }
        SkillSelectionService.SwitchResult result = plugin.skillSelection().toggle(player);
        if (result == SkillSelectionService.SwitchResult.NO_WEAPON) {
            Msg.actionBar(player, plugin, "skill-no-weapon", Map.of());
        }
    }

    /** 0.2.1: /royrpg toggle — F 커맨드 체인 스킬 모드 ON/OFF. */
    private void handleToggle(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            Msg.send(sender, plugin, "player-only", Map.of());
            return;
        }
        if (plugin.rpgConfig().skillInputMode() != SkillInputMode.F_CHAIN) {
            Msg.send(player, plugin, "skill-chain-direct-mode", Map.of());
            return;
        }
        boolean on = plugin.skillChain().toggle(player);
        Msg.send(player, plugin, on ? "skill-chain-on" : "skill-chain-off", Map.of());
        if (plugin.rpgConfig().skillHudActionbarEnabled()) {
            plugin.skillHud().refreshNow(player);
        }
    }

    private boolean requireAdmin(CommandSender sender) {
        if (!sender.hasPermission("royrpg.admin")) {
            Msg.send(sender, plugin, "no-permission", Map.of());
            return false;
        }
        return true;
    }

    private void sendStatus(Player player) {
        StringBuilder sb = new StringBuilder("<gradient:#7f5af0:#2cb67d><bold>RoyRPG 상태</bold></gradient> <gray>— " + player.getName() + "</gray>");
        sb.append("<newline><white>무기 숙련도</white>");
        for (WeaponCategory category : WeaponCategory.values()) {
            var progress = plugin.weaponProficiency().get(player.getUniqueId(), category);
            int need = (int) Math.round(com.roy.royrpg.config.RpgConfig.weaponXpToNext(progress.level()));
            sb.append("<newline>  <yellow>").append(category.displayName()).append("</yellow> <white>Lv.").append(progress.level()).append("</white>")
                    .append(progress.level() >= plugin.rpgConfig().weaponMaxLevel()
                            ? " <gold>[최대]</gold>"
                            : " <gray>(" + progress.xp() + " / " + need + ")</gray>")
                    .append(" <dark_gray>·</dark_gray> <gray>스킬 해금 Lv.")
                    .append(plugin.rpgConfig().skillUnlockLevel(1)).append(" / Lv.")
                    .append(plugin.rpgConfig().skillUnlockLevel(2)).append("</gray>");
        }
        JobService jobs = plugin.jobService();
        JobType active = jobs.activeJob(player.getUniqueId());
        sb.append("<newline><white>보조직업</white> ");
        if (active == null) {
            sb.append("<gray>미선택</gray> <yellow>/job choose <직업></yellow>");
        } else {
            sb.append("<aqua>").append(active.displayName()).append("</aqua>");
        }
        sb.append("<newline>");
        for (JobType job : JobType.values()) {
            JobService.JobProgress progress = jobs.progress(player.getUniqueId(), job);
            sb.append("<gray>").append(job.displayName()).append(" <white>Lv.").append(progress.level).append("</white>")
                    .append(progress.mastered ? " <gold>★</gold>" : "").append("</gray>  ");
        }
        sb.append("<newline><dark_gray>장착 특수 인챈트: ")
                .append(describeEnchants(player.getInventory().getItemInMainHand()))
                .append("</dark_gray>");
        sb.append("<newline><gray>입력 모드: <white>").append(plugin.rpgConfig().skillInputMode().id()).append("</white>");
        if (plugin.rpgConfig().skillInputMode() == SkillInputMode.F_CHAIN) {
            sb.append(" · 스킬 모드 ").append(plugin.skillChain().isEnabled(player) ? "<green>ON</green>" : "<red>OFF</red>");
        }
        sb.append("</gray>");
        Msg.sendRaw(player, plugin, sb.toString(), Map.of());
    }

    private String describeEnchants(ItemStack item) {
        var set = plugin.enchantBooks().enchantsOn(item);
        if (set.isEmpty()) {
            return "없음";
        }
        StringBuilder sb = new StringBuilder();
        for (SpecialEnchant enchant : set) {
            if (!sb.isEmpty()) {
                sb.append(", ");
            }
            sb.append(enchant.displayName());
        }
        return sb.toString();
    }

    private void sendInfo(CommandSender sender) {
        int tables = 4;
        Msg.sendRaw(sender, plugin,
                plugin.getConfig().getString("messages.info-header", "<gradient:#7f5af0:#2cb67d><bold>RoyRPG</bold></gradient> <gray>v{version}</gray>")
                        .replace("{version}", plugin.getPluginMeta().getVersion())
                        + "<newline><gray>0.3.0: 2차 인챈트 10종(빙결·검기 증폭·파쇄·화염폭·급소·2단 점프·착지 충격파·보호막·허기 절약·경보) — PvE 전용 기본, 신속↔2단 점프/착지 배타(allow-speed-with-double-jump)</gray>"
                        + "<newline><gray>0.3.0 대기 5건: 회오리 피해·넉백 1.3(1틱 지연) + f_chain 몹 좌클릭 2번 스킬 / 연쇄 파괴 토글 / 자동 묘목 개선 / 빠른 나뭇잎 제거 / 확률 발동 피드백</gray>"
                        + "<newline><gray>스킬 8종 · 무기 인챈트 11종 · 방어구 인챈트 9종(총 20종) · 보조직업 4종(Lv.1~10) · ENCHANTED_BOOK 특수 북</gray>"
                        + "<newline><gray>10초 되돌리기(undo): 미구현(확정 제외) · 자동 제련/자석/추가 직업: 미구현</gray>"
                        + "<newline><gray>SQLite 테이블: royrpg_weapon_proficiency, royrpg_jobs, royrpg_player_job, royrpg_daily_coins (" + tables + "개)</gray>"
                        + "<newline><gray>placed-block-cache: TTL 인메모리 청크 캐시 · 추적 중인 청크 " + plugin.placedBlockCache().chunkCount() + "개</gray>",
                Map.of());
    }

    private void handleGiveBook(CommandSender sender, String[] args) {
        if (args.length < 3) {
            Msg.sendRaw(sender, plugin, "<yellow>/royrpg givebook <플레이어> <인챈트> [수량]</yellow>", Map.of());
            return;
        }
        Player target = Bukkit.getPlayerExact(args[1]);
        if (target == null) {
            Msg.sendRaw(sender, plugin, "<red>플레이어를 찾을 수 없습니다: " + args[1] + "</red>", Map.of());
            return;
        }
        SpecialEnchant enchant = SpecialEnchant.fromId(args[2]);
        if (enchant == null) {
            for (SpecialEnchant candidate : SpecialEnchant.values()) {
                if (candidate.displayName().equals(args[2])) {
                    enchant = candidate;
                    break;
                }
            }
        }
        if (enchant == null) {
            Msg.sendRaw(sender, plugin, "<red>알 수 없는 인챈트입니다. 가능: "
                    + String.join(", ", java.util.Arrays.stream(SpecialEnchant.values()).map(SpecialEnchant::id).toList()) + "</red>", Map.of());
            return;
        }
        int amount = 1;
        if (args.length >= 4) {
            try {
                amount = Math.max(1, Math.min(64, Integer.parseInt(args[3])));
            } catch (NumberFormatException ignored) {
                amount = 1;
            }
        }
        final SpecialEnchant chosen = enchant;
        // 0.2.0: ENCHANTED_BOOK은 최대 스택 1 → 수량만큼 단품 목록으로 지급합니다.
        List<ItemStack> books = plugin.enchantBooks().createBooks(chosen, amount);
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            boolean given = plugin.core().getAttendanceService().grantItemsSafely(target, books, "royrpg:givebook");
            if (given) {
                Msg.send(sender, plugin, "enchant-book-given", Map.of("player", target.getName(), "enchant", chosen.displayName()));
                Msg.send(target, plugin, "enchant-book-received", Map.of("enchant", chosen.displayName()));
            } else {
                sender.sendMessage("아이템 지급에 실패했습니다.");
            }
        });
    }

    private void handleXp(CommandSender sender, String[] args) {
        // /royrpg xp <player> <weapon|job> <key> <amount>
        if (args.length < 5) {
            Msg.sendRaw(sender, plugin, "<yellow>/royrpg xp <플레이어> <weapon|job> <계열|직업> <수치></yellow>", Map.of());
            return;
        }
        Player target = Bukkit.getPlayerExact(args[1]);
        if (target == null) {
            Msg.sendRaw(sender, plugin, "<red>플레이어를 찾을 수 없습니다: " + args[1] + "</red>", Map.of());
            return;
        }
        int amount;
        try {
            amount = Integer.parseInt(args[4]);
        } catch (NumberFormatException ex) {
            Msg.sendRaw(sender, plugin, "<red>수치는 정수로 입력하세요.</red>", Map.of());
            return;
        }
        if (args[2].equalsIgnoreCase("weapon")) {
            WeaponCategory category = WeaponCategory.fromId(args[3]);
            if (category == null) {
                Msg.sendRaw(sender, plugin, "<red>알 수 없는 무기 계열입니다.</red>", Map.of());
                return;
            }
            plugin.weaponProficiency().addXp(target, category, amount);
            Msg.sendRaw(sender, plugin, "<green>" + target.getName() + "의 " + category.displayName() + " 숙련도 XP +" + amount + "</green>", Map.of());
        } else if (args[2].equalsIgnoreCase("job")) {
            JobType job = JobType.fromId(args[3]);
            if (job == null) {
                Msg.sendRaw(sender, plugin, "<red>알 수 없는 직업입니다.</red>", Map.of());
                return;
            }
            plugin.jobService().adminAddXp(target, job, amount);
            Msg.sendRaw(sender, plugin, "<green>" + target.getName() + "의 " + job.displayName() + " XP +" + amount + "</green>", Map.of());
        } else {
            Msg.sendRaw(sender, plugin, "<yellow>/royrpg xp <플레이어> <weapon|job> <계열|직업> <수치></yellow>", Map.of());
        }
    }

    private void handleSetLevel(CommandSender sender, String[] args) {
        // /royrpg setlevel <player> <weapon|job> <key> <level>
        if (args.length < 5) {
            Msg.sendRaw(sender, plugin, "<yellow>/royrpg setlevel <플레이어> <weapon|job> <계열|직업> <레벨></yellow>", Map.of());
            return;
        }
        Player target = Bukkit.getPlayerExact(args[1]);
        if (target == null) {
            Msg.sendRaw(sender, plugin, "<red>플레이어를 찾을 수 없습니다: " + args[1] + "</red>", Map.of());
            return;
        }
        int level;
        try {
            level = Integer.parseInt(args[4]);
        } catch (NumberFormatException ex) {
            Msg.sendRaw(sender, plugin, "<red>레벨은 정수로 입력하세요.</red>", Map.of());
            return;
        }
        if (args[2].equalsIgnoreCase("weapon")) {
            WeaponCategory category = WeaponCategory.fromId(args[3]);
            if (category == null) {
                Msg.sendRaw(sender, plugin, "<red>알 수 없는 무기 계열입니다.</red>", Map.of());
                return;
            }
            plugin.weaponProficiency().setLevel(target.getUniqueId(), category, level);
            Msg.sendRaw(sender, plugin, "<green>" + target.getName() + "의 " + category.displayName() + " 숙련도 Lv." + level + "</green>", Map.of());
        } else if (args[2].equalsIgnoreCase("job")) {
            JobType job = JobType.fromId(args[3]);
            if (job == null) {
                Msg.sendRaw(sender, plugin, "<red>알 수 없는 직업입니다.</red>", Map.of());
                return;
            }
            plugin.jobService().adminSetLevel(target, job, level);
            Msg.sendRaw(sender, plugin, "<green>" + target.getName() + "의 " + job.displayName() + " Lv." + level + "</green>", Map.of());
        } else {
            Msg.sendRaw(sender, plugin, "<yellow>/royrpg setlevel <플레이어> <weapon|job> <계열|직업> <레벨></yellow>", Map.of());
        }
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String alias, @NotNull String[] args) {
        List<String> result = new ArrayList<>();
        if (args.length == 1) {
            for (String opt : new String[]{"status", "toggle", "skill", "swap", "info", "reload", "givebook", "xp", "setlevel"}) {
                if (opt.startsWith(args[0].toLowerCase(java.util.Locale.ROOT))) {
                    result.add(opt);
                }
            }
            return result;
        }
        if (args[0].equalsIgnoreCase("skill") && args.length == 2) {
            if ("swap".startsWith(args[1].toLowerCase(java.util.Locale.ROOT))) {
                result.add("swap");
            }
            return result;
        }
        if (args[0].equalsIgnoreCase("givebook")) {
            if (args.length == 2) {
                return matchingPlayers(args[1]);
            }
            if (args.length == 3) {
                for (SpecialEnchant enchant : SpecialEnchant.values()) {
                    if (enchant.id().startsWith(args[2].toLowerCase(java.util.Locale.ROOT))) {
                        result.add(enchant.id());
                    }
                }
                return result;
            }
            if (args.length == 4) {
                result.add("1");
                result.add("4");
                result.add("8");
                return result;
            }
        }
        if (args[0].equalsIgnoreCase("xp") || args[0].equalsIgnoreCase("setlevel")) {
            if (args.length == 2) {
                return matchingPlayers(args[1]);
            }
            if (args.length == 3) {
                for (String opt : new String[]{"weapon", "job"}) {
                    if (opt.startsWith(args[2].toLowerCase(java.util.Locale.ROOT))) {
                        result.add(opt);
                    }
                }
                return result;
            }
            if (args.length == 4) {
                if (args[2].equalsIgnoreCase("weapon")) {
                    for (WeaponCategory category : WeaponCategory.values()) {
                        if (category.id().startsWith(args[3].toLowerCase(java.util.Locale.ROOT))) {
                            result.add(category.id());
                        }
                    }
                } else {
                    for (JobType job : JobType.values()) {
                        if (job.id().startsWith(args[3].toLowerCase(java.util.Locale.ROOT))) {
                            result.add(job.id());
                        }
                    }
                }
                return result;
            }
            if (args.length == 5 && args[0].equalsIgnoreCase("setlevel")) {
                result.add("5");
                result.add("10");
                result.add("12");
                return result;
            }
            if (args.length == 5) {
                result.add("100");
                result.add("500");
                return result;
            }
        }
        return result;
    }

    private List<String> matchingPlayers(String prefix) {
        List<String> result = new ArrayList<>();
        String lower = prefix.toLowerCase(java.util.Locale.ROOT);
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.getName().toLowerCase(java.util.Locale.ROOT).startsWith(lower)) {
                result.add(player.getName());
            }
        }
        return result;
    }
}
