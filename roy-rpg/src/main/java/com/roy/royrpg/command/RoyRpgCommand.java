package com.roy.royrpg.command;

import com.roy.roycore.RoyCorePlugin;
import com.roy.royrpg.RoyRPGPlugin;
import com.roy.royrpg.config.RpgConfig;
import com.roy.royrpg.ego.EgoItemFactory;
import com.roy.royrpg.ego.EgoNpcService;
import com.roy.royrpg.ego.EgoService;
import com.roy.royrpg.ego.EgoWeapon;
import com.roy.royrpg.enchants.SpecialEnchant;
import com.roy.royrpg.job.JobService;
import com.roy.royrpg.job.JobType;
import com.roy.royrpg.skill.SkillInputMode;
import com.roy.royrpg.skill.SkillSelectionService;
import com.roy.royrpg.tower.TowerItemFactory;
import com.roy.royrpg.tower.TowerRoomBuilder;
import com.roy.royrpg.tower.TowerService;
import com.roy.royrpg.trader.FrontierTraderService;
import com.roy.royrpg.trader.TraderItem;
import com.roy.royrpg.trader.TraderOffer;
import com.roy.royrpg.util.Msg;
import com.roy.royrpg.wave.WaveItemFactory;
import com.roy.royrpg.wave.WaveService;
import com.roy.royrpg.weapon.WeaponCategory;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** /royrpg <status|toggle|skill|swap|info|reload|givebook|xp|setlevel|reset|wave|tower> */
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
            case "reset" -> {
                if (!requireAdmin(sender)) {
                    return true;
                }
                handleReset(sender, args);
            }
            case "quest" -> handleQuest(sender, args);
            case "wave" -> {
                if (!requireAdmin(sender)) {
                    return true;
                }
                handleWave(sender, args);
            }
            case "tower" -> {
                if (!requireAdmin(sender)) {
                    return true;
                }
                handleTower(sender, args);
            }
            case "ego" -> {
                // 0.13.0: /royrpg ego codex — 일반 플레이어도 여는 에고 무기 도감
                if (args.length >= 2 && (args[1].equalsIgnoreCase("codex") || args[1].equals("도감"))) {
                    if (!(sender instanceof Player player)) {
                        Msg.send(sender, plugin, "player-only", Map.of());
                        return true;
                    }
                    if (plugin.egoCodexGui() != null) {
                        plugin.egoCodexGui().open(player);
                    }
                    return true;
                }
                // 0.14.0: /royrpg ego claim — RoyCore 대기 보관함(인벤 초과 보상) 수령 (일반 플레이어)
                if (args.length >= 2 && (args[1].equalsIgnoreCase("claim") || args[1].equals("수령"))) {
                    if (!(sender instanceof Player player)) {
                        Msg.send(sender, plugin, "player-only", Map.of());
                        return true;
                    }
                    handleEgoClaim(player);
                    return true;
                }
                if (!requireAdmin(sender)) {
                    return true;
                }
                handleEgo(sender, args);
            }
            // 0.15.0: /royrpg armor — 🛡️ 전설 방어구 공방 GUI (일반 플레이어)
            case "armor", "방어구" -> {
                if (!(sender instanceof Player player)) {
                    Msg.send(sender, plugin, "player-only", Map.of());
                    return true;
                }
                if (plugin.legendaryArmorGui() != null) {
                    plugin.legendaryArmorGui().open(player);
                }
            }
            // 0.15.3: /royrpg trader <spawn [--force]|despawn|info> — 관리자(OP) 전용 유랑 상인 제어
            case "trader", "상인" -> {
                if (!requireAdmin(sender)) {
                    return true;
                }
                handleTrader(sender, args);
            }
            // 0.13.0: /royrpg test — OP 전용 원클릭 테스트 패널
            case "test" -> handleTest(sender);
            default -> Msg.send(sender, plugin, "unknown-command", Map.of());
        }
        return true;
    }

    /** 0.14.0: /royrpg ego claim — 대기 보관함(roycore_pending_rewards)의 보상을 인벤토리로 수령. */
    private void handleEgoClaim(Player player) {
        RoyCorePlugin core = RoyCorePlugin.instanceOrNull();
        if (core == null || core.getAttendanceService() == null) {
            Msg.send(player, plugin, "ego-claim-unavailable", Map.of());
            return;
        }
        int claimed;
        try {
            claimed = core.getAttendanceService().claimPendingRewards(player);
        } catch (RuntimeException ex) {
            claimed = 0;
        }
        Msg.send(player, plugin, claimed > 0 ? "ego-claim-result" : "ego-claim-none",
                Map.of("count", String.valueOf(claimed)));
    }

    /**
     * 0.15.3: /royrpg trader <spawn [--force]|despawn|info> — 관리자(royrpg.admin) 전용 유랑 상인 제어.
     *
     * <ul>
     *   <li>{@code spawn} — Frontier 월드에서만 현재 위치 근처 안전 평지에 소환. 이미 떠 있으면 안내.</li>
     *   <li>{@code spawn --force} — 월드 무관 현재 위치 근처 강제 소환(OP 테스트 · 떠 있던 상인은 교체).</li>
     *   <li>{@code despawn} — 소환된 유랑 상인을 정리(퇴장 방송은 exit-broadcast 설정을 따름).</li>
     *   <li>{@code info} — 현재 상인 좌표·남은 시간·판매 품목 목록.</li>
     * </ul>
     */
    private void handleTrader(CommandSender sender, String[] args) {
        String usage = plugin.getConfig().getString("messages.trader-usage",
                "<yellow>/royrpg trader <spawn [--force]|despawn|info></yellow>");
        FrontierTraderService trader = plugin.frontierTraderService();
        if (trader == null) {
            Msg.send(sender, plugin, "trader-unavailable", Map.of());
            return;
        }
        String sub = args.length >= 2 ? args[1].toLowerCase(java.util.Locale.ROOT) : "";
        switch (sub) {
            case "spawn", "소환" -> {
                if (!(sender instanceof Player player)) {
                    Msg.send(sender, plugin, "player-only", Map.of());
                    return;
                }
                boolean force = args.length >= 3 && ("--force".equalsIgnoreCase(args[2])
                        || "force".equalsIgnoreCase(args[2]) || "-f".equalsIgnoreCase(args[2]));
                FrontierTraderService.SpawnResult result = trader.manualSpawn(player, force);
                switch (result.status()) {
                    case OK -> {
                        Location loc = result.location();
                        Msg.send(sender, plugin, "trader-spawned", Map.of(
                                "world", worldName(loc),
                                "x", blockCoord(loc, 'x'),
                                "y", blockCoord(loc, 'y'),
                                "z", blockCoord(loc, 'z'),
                                "time", FrontierTraderService.formatDuration(trader.remainingSeconds())));
                    }
                    case NOT_FRONTIER -> Msg.send(sender, plugin, "trader-frontier-only", Map.of());
                    case ALREADY_ACTIVE -> {
                        Location loc = trader.activeTrader() == null ? null : trader.activeTrader().location();
                        Msg.send(sender, plugin, "trader-already-active", Map.of(
                                "world", worldName(loc),
                                "x", blockCoord(loc, 'x'),
                                "y", blockCoord(loc, 'y'),
                                "z", blockCoord(loc, 'z')));
                    }
                    case NO_LOCATION -> Msg.send(sender, plugin, "trader-no-location", Map.of());
                    default -> Msg.send(sender, plugin, "trader-spawn-failed", Map.of());
                }
            }
            case "despawn", "제거" -> {
                boolean removed = trader.despawn(true);
                Msg.send(sender, plugin, removed ? "trader-despawned" : "trader-none", Map.of());
            }
            case "info", "정보" -> {
                FrontierTraderService.ActiveTrader active = trader.activeTrader();
                if (active == null) {
                    Msg.send(sender, plugin, "trader-none", Map.of());
                    return;
                }
                Location loc = active.location();
                int remaining = active.remainingSeconds(System.currentTimeMillis());
                StringBuilder sb = new StringBuilder("<gradient:#fbbf24:#f59e0b><bold>✦ 유랑 상인 정보</bold></gradient>");
                sb.append("<newline><gray>상태: <white>활성</white> · 월드 <white>").append(worldName(loc))
                        .append("</white> · 좌표 <white>").append(blockCoord(loc, 'x')).append(", ")
                        .append(blockCoord(loc, 'y')).append(", ").append(blockCoord(loc, 'z')).append("</white></gray>");
                sb.append("<newline><gray>남은 체류 시간: <white>").append(FrontierTraderService.formatDuration(remaining))
                        .append("</white> <dark_gray>(시드 ").append(active.seed()).append(")</dark_gray></gray>");
                sb.append("<newline><gray>판매 품목 <white>").append(active.offers().size()).append("종</white>:</gray>");
                for (TraderOffer offer : active.offers()) {
                    sb.append("<newline>  ").append(offer.rare() ? "<gradient:#c084fc:#f472b6>★ </gradient>" : "<gray>· </gray>")
                            .append("<white>").append(TraderItem.plainName(plugin, offer)).append(" ×")
                            .append(offer.amount()).append("</white> <gold>").append(offer.price())
                            .append("코인</gold> <dark_gray>(1인당 ").append(offer.limit()).append("개)</dark_gray>");
                }
                Msg.sendRaw(sender, plugin, sb.toString(), Map.of());
            }
            default -> Msg.sendRaw(sender, plugin, usage, Map.of());
        }
    }

    private static String worldName(Location loc) {
        return loc == null || loc.getWorld() == null ? "?" : loc.getWorld().getName();
    }

    private static String blockCoord(Location loc, char axis) {
        if (loc == null) {
            return "?";
        }
        return switch (axis) {
            case 'x' -> String.valueOf(loc.getBlockX());
            case 'y' -> String.valueOf(loc.getBlockY());
            case 'z' -> String.valueOf(loc.getBlockZ());
            default -> "?";
        };
    }

    /** 0.13.0: /royrpg test — OP 또는 royrpg.admin 만 열 수 있는 원클릭 테스트 패널. */
    private void handleTest(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            Msg.send(sender, plugin, "player-only", Map.of());
            return;
        }
        if (!player.isOp() && !player.hasPermission("royrpg.admin")) {
            Msg.send(player, plugin, "no-permission", Map.of());
            return;
        }
        if (plugin.egoTestPanelGui() == null) {
            Msg.send(player, plugin, "unknown-command", Map.of());
            return;
        }
        plugin.egoTestPanelGui().open(player);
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

    /**
     * 0.12.1: /royrpg quest reroll — 플레이어 본인이 오늘의 슬롯 2 랜덤 미션을 무료 리롤합니다 (0.14.2부터 하루 기본 2회).
     * (마을 게시판 GUI의 🔄 버튼과 같은 QuestService.reroll(Player)을 호출합니다.)
     */
    private void handleQuest(CommandSender sender, String[] args) {
        String sub = args.length >= 2 ? args[1].toLowerCase(java.util.Locale.ROOT) : "";
        if (sub.equals("reroll") || sub.equals("리롤")) {
            if (!(sender instanceof Player player)) {
                Msg.send(sender, plugin, "player-only", Map.of());
                return;
            }
            plugin.questService().reroll(player);
            return;
        }
        Msg.send(sender, plugin, "quest-reroll-usage", Map.of());
    }

    private void sendInfo(CommandSender sender) {
        int tables = 20;
        Msg.sendRaw(sender, plugin,
                plugin.getConfig().getString("messages.info-header", "<gradient:#7f5af0:#2cb67d><bold>RoyRPG</bold></gradient> <gray>v{version}</gray>")
                        .replace("{version}", plugin.getPluginMeta().getVersion())
                        + "<newline><gray>0.14.2: 일일 퀘스트 리롤 횟수 1회 → 2회(quests.daily.reroll-limit 기본 2 · 0~10) · 게시판 🔄 버튼 (남은/한도) 동적 표시 2/2 → 1/2 → 0/2 · quest-reroll-success/used 메시지에 남은 횟수·한도 반영 · config-version 21</gray>"
                        + "<newline><gray>0.14.1: 에고 무기 강화 재료 역할 분리 — 1~3강 각성석 전용 · 4~5강 해당 무기의 보스 전용 재료 전용(적염도→염화의 핵 · 진천→거신의 심장 · 천뢰부→뇌신의 정수 · 빙월궁→빙결의 결정 · RoyMob 설치 시) · 갓이터·RoyMob 미설치 시 각성석 안전 폴백 · ego.enhance.material-mode(tier-split 기본/legacy) · 강화 모루 필요 재료·보유 수량·도감 4~5강 재료 표시 · config-version 20</gray>"
                        + "<newline><gray>0.14.0: RoyMob 연동(softdepend) — 무한의 탑 5층 단위 보스 4종 랜덤(이그니스·기간토스·라그나르·니베아 · 동급 스펙 × 층수 공통 배율 · 지형 파괴/화재 OFF) · 클리어 시 파티원 개인별 각성석+전용 강화재료 · 10층 최초 1회 '에고 무기 선택 교환권'(우클릭 선택 GUI → 1자루 교환 · DB royrpg_tower_milestones) · /royrpg ego claim · OP 테스트 패널 슬롯 36 교환권 지급 · 슬롯 44 👹 보스 테스트 서브페이지 · 강화 모루 전용 재료 대체(replace-awakening-stone)</gray>"
                        + "<newline><gray>0.13.0: 에고 무기 도감(/royrpg ego codex · 대장장이 GUI 📖 도감 버튼 49 · t0/t1/t2 외형 미리보기) · OP 전용 원클릭 테스트 패널(/royrpg test — 에고 5종 0강/5강 지급 · 쿨타임 초기화 · 각성석/재료 10개 · 탑 입장권 5장 · 낮밤/맑음비 · 구역 경계) · 기동 로그 버전 동적 출력</gray>"
                        + "<newline><gray>0.12.2: 빙월궁 화살 0개 버그 수정(주손 보유 중 임시 화살 사전 유지) · 얼음 연발 레이캐스트+파티클 3연발(화살 엔티티 0) · Shift+좌클릭 표기 · 얼음 장판 파티클 강화 · 진천 스킬명/사운드 교체 · 에고 5종 밸런스(진천 공속 0.88·강화 +26 · 천뢰부 +4.0·강화 +20 · 갓이터 +10%·사거리 +2.0) · 대장장이 제작 칸 item_model · NPC 상호작용 OFF + setnpcname · 아무 블록 우클릭 setblock/removeblock/blockinfo · config-version 17</gray>"
                        + "<newline><gray>0.12.1: 일일 퀘스트 날짜 시드 SHA-256 수정(연속 날짜 상관 버그) · 슬롯 2 하루 1회 무료 리롤(🔄 게시판 버튼 · /royrpg quest reroll · 이전과 다른 종류 보장 · DB royrpg_daily_quest_meta)</gray>"
                        + "<newline><gray>0.12.0: 에고 무기 5종 — 갓이터(god_eater · 검 · 사거리 +3.0 · 평타 나약함+둔화/나약함 대상 +15% · 좌클릭 부식의 참격(전방 5칸 부채꼴+시듬)/우클릭 포식(피해 15% 누적 → 최대 20HP 회복 후 초기화) · 대장장이 GUI 54칸(5종 제작·OP 테스트) · /royrpg ego give god_eater|godeater|갓이터)</gray>"
                        + "<newline><gray>0.11.0: 에고 무기 4종 — 적염도(화염) · 천뢰부(thunder_axe · 도끼 · 체인 라이트닝/낙뢰 강타) · 빙월궁(frost_bow · 화살 불필요 자체 무한 · 얼음 연발/얼음 장판) · 진천(jincheon · 보조손 봉인/느린 공속/방어 일부 무시/휩쓸기/파쇄 전용) · 강화 모루 제목 '🔨 강화 모루 · 에고 무기 강화' · 대장장이 GUI 54칸(4종 제작·OP 테스트)</gray>"
                        + "<newline><gray>0.10.3: 에고 검 이름 [에고] 적염도 + lore 첫 줄 '등급: 에고' · NPC Shift+우클릭 조건(ego.npc.require-sneak 기본 true)</gray>"
                        + "<newline><gray>0.10.0: 화염 에고 무기 v1.0 — [에고] 적염도(flame_sword · 검 숙련도 Lv.20 · 일반 공격 화염 · 사거리 +2.0블록) · F 체인 좌=화염의 길 / 우=화염 휠윈드(Shift 취소) · 강화 0→5강(90/75/55/35/20% · 누적 +16 · 쿨감 -25%) · 재료·파편·각성석 3종 · 귀속(owner_uuid) · 사망 미유실(GravesX 호환) · Haven 대장장이 NPC + 강화 모루 · 탑 5층 보스 파편 / 10층 재료+각성석 / 20층 에고 검 · 커스텀 이벤트 4종(RoyEgo{Bind,Enhance,Skill,EquipDenied}Event)</gray>"
                        + "<newline><gray>0.9.2: 무한의 탑 사망 리스폰 복귀 — WIPE로 끝난 참가자가 [리스폰] 시 로비로 확실히 복귀(사망 화면 대기 추적 · 탑 방 내부 복귀 좌표 폴백)</gray>"
                        + "<newline><gray>0.9.1: 농사 퀘스트·우클릭 수확 — 맨손·아무 도구로 다 자란 작물 수확 시 일일 '농사' 퀘스트 집계(보조직업 XP·보너스는 괭이 전용 유지) · 괭이 우클릭 1칸 수확 · 괭이 Shift+우클릭 3×3 범위 수확(Lv.8)</gray>"
                        + "<newline><gray>0.9.0: 무한의 탑 — 5층 1세트 반복(1·2 NORMAL · 3 MID_BOSS · 4 REST 모닥불 쉼터 · 5 BOSS) · 테마 4종 로테이션 · 로비 탑 독서대 GUI(솔로/파티·1층/체크포인트) · 일일 2회 · 입장권 1장(파티 전원 각 1장) · 부활 티켓 쉼터 부활 · 출석 코인(일일 캡 15)·무기 XP 25~40(탑 XP 예외) · 보스 부활 티켓 25% · 최초 돌파 보너스 → 커스텀 이벤트 4종(com.roy.royrpg.api.event.RoyTower{Start,Floor,Revive,End}Event)</gray>"
                        + "<newline><gray>0.8.0: Frontier Wave — 도전장의 뿔피리(상점 50코인 · 정예 20%·보스 100% 드롭 · 웨이브 퀘스트 1개) · 5웨이브 · 동시 생존 24마리 상한 · 마지막 웨이브 BOSS · 보상 출석 코인(일일 캡 10)·무기 XP 보너스 → 커스텀 이벤트 4종(com.roy.royrpg.api.event)</gray>"
                        + "<newline><gray>0.7.1: 무기 숙련도 XP 월드 제한(weapon.frontier-only-xp: true 기본 — Frontier에서만 무기 XP, Homestead·Haven·분리 월드는 0)</gray>"
                        + "<newline><gray>0.7.0: 정예 몬스터(ELITE/BOSS · 역할 5종 · 속성 4종 — Frontier 전용) · 야생 자연 스폰 4% 승격(반경 64m 2마리 상한 · 관리자 토글) · 현상수배 ELITE_HUNT + 토벌 나침반(로데스톤 방향 · 액션바 8방위/거리 · 30m 발광 · 재추적 60초)</gray>"
                        + "<newline><gray>0.6.0: 파티(/party · 최대 4명 · 팀킬 방지 · 1타 인정 처치 XP 공유 · 사냥 퀘스트 합산 · 사이드바 파티원 줄) · Frontier 전용 동적 난이도(무기 숙련도 + 장비 점수 · HP 2.5x · ATK 1.8x 상한)</gray>"
                        + "<newline><gray>0.5.0: 일일 퀘스트 2개(사냥 고정 + 채집/농사 랜덤, 05:00 KST) · 마을 게시판 독서대 수동 수령 · 마을 반경 보호 연동 · 분리 월드 기능 비활성</gray>"
                        + "<newline><gray>0.4.0: /roy 통합 GUI 허브 · 우측 3줄 사이드바 · XP 보스바 · 레벨업 타이틀 · 농부(5번째 보조직업)</gray>"
                        + "<newline><gray>관리자: /royrpg reset <플레이어> [weapons|jobs|tower|all|full] · /royrpg quest reroll(플레이어 본인 · 무료 리롤 · 하루 quests.daily.reroll-limit회 기본 2회) · /royrpg wave <give <플레이어> [수량]|start [플레이어]|stop> · /royrpg tower <setroom <theme>|generate [theme|all]|stop|leave|give <ticket|revive> <플레이어> [수량]|status> · /royrpg ego <codex|setnpc|removenpc|setnpcname <이름>|setblock|removeblock|blockinfo|setanvil|removeanvil|give <플레이어> <sword|axe|bow|greatsword|godeater|material|fragment|stone> [수량] [강화단계]|status> · /royrpg test(OP 테스트 패널) · /roy 관리자 메뉴(2단계 초기화)</gray>"
                        + "<newline><gray>스킬 8종 · 에고 스킬 10종(적염도 2 · 천뢰부 2 · 빙월궁 2 · 진천 2 · 갓이터 2) · 무기 인챈트 11종 · 방어구 인챈트 9종(총 20종) · 보조직업 5종(Lv.1~10) · ENCHANTED_BOOK 특수 북</gray>"
                        + "<newline><gray>SQLite 테이블: royrpg_weapon_proficiency, royrpg_jobs, royrpg_player_job, royrpg_daily_coins, royrpg_player_settings, royrpg_daily_quests, royrpg_daily_quest_meta, royrpg_parties, royrpg_party_members, royrpg_bounties, royrpg_special_coins, royrpg_wave_coins, royrpg_tower_daily, royrpg_tower_progress, royrpg_tower_coins, royrpg_tower_first_clear, royrpg_tower_milestones, royrpg_ego_objects, royrpg_ego_pending, royrpg_ego_settings (" + tables + "개)</gray>"
                        + "<newline><gray>placed-block-cache: TTL 인메모리 청크 캐시 · 추적 중인 청크 " + plugin.placedBlockCache().chunkCount() + "개</gray>",
                Map.of());
    }

    /**
     * 0.8.0: /royrpg wave <give <플레이어> [수량]|start [플레이어]|stop> — 관리자 전용.
     */
    private void handleWave(CommandSender sender, String[] args) {
        String usage = plugin.getConfig().getString("messages.wave-usage",
                "<yellow>/royrpg wave <give <플레이어> [수량]|start [플레이어]|stop></yellow>");
        if (args.length < 2) {
            Msg.sendRaw(sender, plugin, usage, Map.of());
            return;
        }
        String sub = args[1].toLowerCase(java.util.Locale.ROOT);
        WaveService waves = plugin.waveService();
        if (waves == null) {
            Msg.send(sender, plugin, "wave-disabled", Map.of());
            return;
        }
        switch (sub) {
            case "give" -> {
                if (args.length < 3) {
                    Msg.sendRaw(sender, plugin, "<yellow>/royrpg wave give <플레이어> [수량]</yellow>", Map.of());
                    return;
                }
                Player target = waves.lookupPlayerByName(args[2]);
                if (target == null) {
                    Msg.sendRaw(sender, plugin, "<red>플레이어를 찾을 수 없습니다: " + args[2] + "</red>", Map.of());
                    return;
                }
                int amount = 1;
                if (args.length >= 4) {
                    try {
                        amount = Math.max(1, Math.min(64, Integer.parseInt(args[3])));
                    } catch (NumberFormatException ex) {
                        Msg.sendRaw(sender, plugin, "<red>수량은 1~64 정수로 입력하세요.</red>", Map.of());
                        return;
                    }
                }
                int dropped = WaveItemFactory.give(plugin, target, amount);
                Msg.send(sender, plugin, "wave-horn-given", Map.of(
                        "player", target.getName() == null ? args[2] : target.getName(),
                        "amount", String.valueOf(amount)));
                Msg.send(target, plugin, "wave-horn-received", Map.of("amount", String.valueOf(amount)));
                if (dropped > 0) {
                    Msg.send(target, plugin, "wave-horn-full-drop", Map.of());
                }
            }
            case "start" -> {
                Player target;
                if (args.length >= 3) {
                    target = waves.lookupPlayerByName(args[2]);
                    if (target == null) {
                        Msg.sendRaw(sender, plugin, "<red>플레이어를 찾을 수 없습니다: " + args[2] + "</red>", Map.of());
                        return;
                    }
                } else if (sender instanceof Player player) {
                    target = player;
                } else {
                    Msg.sendRaw(sender, plugin, "<yellow>/royrpg wave start [플레이어]</yellow>", Map.of());
                    return;
                }
                WaveService.StartOutcome outcome = waves.start(target);
                if (outcome != WaveService.StartOutcome.STARTED) {
                    Msg.send(sender, plugin, WaveService.outcomeMessageKey(outcome), Map.of());
                    return;
                }
                WaveService.WaveSession session = waves.sessionOfPlayer(target.getUniqueId());
                boolean senderIsStarter = sender instanceof Player senderPlayer
                        && senderPlayer.getUniqueId().equals(target.getUniqueId());
                if (!senderIsStarter && session != null) {
                    Msg.send(sender, plugin, "wave-started", Map.of(
                            "waves", String.valueOf(session.totalWaves()),
                            "time", String.valueOf(session.timeLimitSeconds()),
                            "participants", String.valueOf(session.participants().size())));
                }
            }
            case "stop" -> {
                int count = waves.stopAll();
                Msg.send(sender, plugin, "wave-stopped", Map.of("count", String.valueOf(count)));
            }
            default -> Msg.sendRaw(sender, plugin, usage, Map.of());
        }
    }

    /**
     * 0.9.0: /royrpg tower <setroom <theme>|generate [theme|all]|stop|leave|give <ticket|revive> <player> [수량]|status> — 관리자 전용.
     */
    private void handleTower(CommandSender sender, String[] args) {
        String usage = plugin.getConfig().getString("messages.tower-usage-admin",
                "<yellow>/royrpg tower <setroom <theme>|generate [theme|all]|stop|leave|give <ticket|revive> <player> [수량]|status></yellow>");
        if (args.length < 2) {
            Msg.sendRaw(sender, plugin, usage, Map.of());
            return;
        }
        TowerService tower = plugin.towerService();
        if (tower == null) {
            Msg.send(sender, plugin, "tower-disabled", Map.of());
            return;
        }
        String sub = args[1].toLowerCase(java.util.Locale.ROOT);
        switch (sub) {
            case "setroom" -> {
                if (args.length < 3) {
                    Msg.send(sender, plugin, "tower-setroom-usage", Map.of());
                    return;
                }
                if (!(sender instanceof Player player)) {
                    Msg.send(sender, plugin, "player-only", Map.of());
                    return;
                }
                String theme = args[2].toLowerCase(java.util.Locale.ROOT);
                if (!TowerRoomBuilder.isValidTheme(theme)) {
                    Msg.send(sender, plugin, "tower-setroom-usage", Map.of());
                    return;
                }
                org.bukkit.World towerWorld = tower.towerWorld();
                if (towerWorld == null || player.getWorld() != towerWorld) {
                    Msg.send(sender, plugin, "tower-setroom-world-only", Map.of(
                            "world", plugin.rpgConfig().towerWorldName(),
                            "current", player.getWorld() == null ? "?" : player.getWorld().getName()));
                    return;
                }
                Location loc = player.getLocation();
                boolean ok = tower.configureRoom(theme, loc);
                if (ok) {
                    Msg.send(sender, plugin, "tower-setroom-success", Map.of(
                            "theme", theme,
                            "world", loc.getWorld().getName(),
                            "x", String.valueOf(loc.getBlockX()),
                            "y", String.valueOf(loc.getBlockY()),
                            "z", String.valueOf(loc.getBlockZ())));
                } else {
                    Msg.send(sender, plugin, "tower-generate-failed", Map.of("theme", theme));
                }
            }
            case "generate" -> {
                if (args.length >= 3 && !args[2].equalsIgnoreCase("all")) {
                    String theme = args[2].toLowerCase(java.util.Locale.ROOT);
                    boolean ok = tower.generateRoom(theme, true);
                    if (ok) {
                        Location origin = tower.roomOrigin(theme);
                        Msg.send(sender, plugin, "tower-generate-success", Map.of(
                                "theme", theme,
                                "world", origin.getWorld().getName(),
                                "x", String.valueOf(origin.getBlockX()),
                                "y", String.valueOf(origin.getBlockY()),
                                "z", String.valueOf(origin.getBlockZ())));
                    } else {
                        Msg.send(sender, plugin, "tower-generate-failed", Map.of("theme", theme));
                    }
                } else {
                    int count = tower.generateAllRooms();
                    Msg.send(sender, plugin, "tower-generate-all-done", Map.of("count", String.valueOf(count)));
                }
            }
            case "stop" -> {
                int count = tower.stopAll();
                Msg.send(sender, plugin, "tower-stopped", Map.of("count", String.valueOf(count)));
            }
            case "leave" -> {
                if (!(sender instanceof Player player)) {
                    Msg.send(sender, plugin, "player-only", Map.of());
                    return;
                }
                tower.leave(player);
            }
            case "give" -> {
                if (args.length < 4) {
                    Msg.send(sender, plugin, "tower-give-usage", Map.of());
                    return;
                }
                String kind = args[2].toLowerCase(java.util.Locale.ROOT);
                boolean ticket;
                if (kind.equals("ticket") || kind.equals("입장권") || kind.equals("tower_ticket")) {
                    ticket = true;
                } else if (kind.equals("revive") || kind.equals("부활") || kind.equals("revive_ticket")
                        || kind.equals("tower_revive_ticket")) {
                    ticket = false;
                } else {
                    Msg.send(sender, plugin, "tower-give-usage", Map.of());
                    return;
                }
                Player target = tower.lookupPlayerByName(args[3]);
                if (target == null) {
                    Msg.send(sender, plugin, "tower-player-not-found", Map.of("player", args[3]));
                    return;
                }
                int amount = 1;
                if (args.length >= 5) {
                    try {
                        amount = Math.max(1, Math.min(64, Integer.parseInt(args[4])));
                    } catch (NumberFormatException ex) {
                        Msg.send(sender, plugin, "tower-give-usage", Map.of());
                        return;
                    }
                }
                TowerItemFactory.give(plugin, target, amount, ticket);
                String itemName = ticket ? "무한의 탑 입장권" : "무한의 탑 부활 티켓";
                String targetName = target.getName() == null ? args[3] : target.getName();
                Msg.send(sender, plugin, "tower-given", Map.of(
                        "player", targetName,
                        "item", itemName,
                        "amount", String.valueOf(amount)));
                Msg.send(target, plugin, "tower-received", Map.of(
                        "item", itemName,
                        "amount", String.valueOf(amount)));
            }
            case "status" -> {
                Msg.send(sender, plugin, "tower-status-header", Map.of());
                TowerService.TowerSession session = tower.activeSession();
                if (session == null) {
                    Msg.send(sender, plugin, "tower-status-idle", Map.of());
                } else {
                    Msg.send(sender, plugin, "tower-status-session", Map.of(
                            "mode", session.modeLabel(),
                            "floor", String.valueOf(session.currentFloor()),
                            "type", session.floorType(),
                            "participants", String.valueOf(session.participantIds().size()),
                            "remaining", String.valueOf(session.remainingCount())));
                }
                for (String theme : TowerRoomBuilder.ALL_THEMES) {
                    Location origin = tower.roomOrigin(theme);
                    String originText = origin == null ? "미설정"
                            : origin.getWorld().getName() + " " + origin.getBlockX() + ", "
                            + origin.getBlockY() + ", " + origin.getBlockZ();
                    Msg.send(sender, plugin, "tower-status-room", Map.of(
                            "theme", theme,
                            "origin", originText,
                            "auto", String.valueOf(plugin.rpgConfig().towerAutoGenerate(theme))));
                }
            }
            default -> Msg.sendRaw(sender, plugin, usage, Map.of());
        }
    }

    /**
     * 0.10.0 → 0.12.2: /royrpg ego <setnpc|removenpc|setnpcname <이름>|setblock|removeblock|blockinfo|
     * setanvil|removeanvil|give <플레이어> <sword|...>|status> — 관리자 전용.
     */
    private void handleEgo(CommandSender sender, String[] args) {
        String usage = plugin.getConfig().getString("messages.ego-usage-admin",
                "<yellow>/royrpg ego <codex|setnpc|removenpc|setnpcname <이름>|setblock|removeblock|blockinfo|setanvil|removeanvil|give <player> <sword|...>|status></yellow>");
        EgoService ego = plugin.egoService();
        EgoNpcService npc = plugin.egoNpcService();
        if (ego == null || npc == null || !plugin.rpgConfig().egoEnabled()) {
            Msg.send(sender, plugin, "ego-disabled", Map.of());
            return;
        }
        if (args.length < 2) {
            Msg.sendRaw(sender, plugin, usage, Map.of());
            return;
        }
        String sub = args[1].toLowerCase(java.util.Locale.ROOT);
        switch (sub) {
            case "setnpc" -> {
                if (!(sender instanceof Player player)) {
                    Msg.send(sender, plugin, "player-only", Map.of());
                    return;
                }
                Location loc = npc.setNpc(player);
                if (loc == null) {
                    Msg.send(sender, plugin, "ego-disabled", Map.of());
                    return;
                }
                Msg.send(sender, plugin, "ego-npc-set", locationPlaceholders(loc));
            }
            case "removenpc" -> {
                boolean had = npc.removeNpc();
                Msg.send(sender, plugin, had ? "ego-npc-removed" : "ego-npc-not-set", Map.of());
            }
            case "setnpcname" -> {
                // 0.12.2: /royrpg ego setnpcname <이름> — MiniMessage/& 색상 · 공백 포함 · DB 영구 저장
                if (args.length < 3) {
                    Msg.send(sender, plugin, "ego-npc-name-usage", Map.of());
                    return;
                }
                String rawName = String.join(" ", java.util.Arrays.copyOfRange(args, 2, args.length)).trim();
                if (rawName.isEmpty()) {
                    Msg.send(sender, plugin, "ego-npc-name-usage", Map.of());
                    return;
                }
                npc.setNpcName(rawName);
                Msg.send(sender, plugin, "ego-npc-name-set", Map.of("name", rawName));
            }
            case "setblock" -> {
                if (!(sender instanceof Player player)) {
                    Msg.send(sender, plugin, "player-only", Map.of());
                    return;
                }
                Location loc = npc.setBlock(player);
                if (loc == null) {
                    Msg.send(sender, plugin, "ego-block-no-target", Map.of());
                    return;
                }
                Map<String, String> ph = new java.util.HashMap<>(locationPlaceholders(loc));
                ph.put("block", loc.getBlock().getType().name());
                Msg.send(sender, plugin, "ego-block-set", ph);
            }
            case "removeblock" -> {
                boolean had = npc.removeBlock();
                Msg.send(sender, plugin, had ? "ego-block-removed" : "ego-block-not-set", Map.of());
            }
            case "blockinfo" -> {
                String[] info = npc.blockInfo();
                if (info == null) {
                    Msg.send(sender, plugin, "ego-block-not-set", Map.of());
                    return;
                }
                Msg.send(sender, plugin, "ego-block-info", Map.of("location", info[0], "block", info[1]));
            }
            case "setanvil" -> {
                if (!(sender instanceof Player player)) {
                    Msg.send(sender, plugin, "player-only", Map.of());
                    return;
                }
                Location loc = npc.setAnvil(player);
                if (loc == null) {
                    Msg.send(sender, plugin, "ego-anvil-not-anvil", Map.of());
                    return;
                }
                Msg.send(sender, plugin, "ego-anvil-set", locationPlaceholders(loc));
            }
            case "removeanvil" -> {
                boolean had = npc.removeAnvil();
                Msg.send(sender, plugin, had ? "ego-anvil-removed" : "ego-anvil-not-set", Map.of());
            }
            case "give" -> handleEgoGive(sender, args, ego);
            case "status" -> sendEgoStatus(sender, ego, npc);
            default -> Msg.sendRaw(sender, plugin, usage, Map.of());
        }
    }

    private static Map<String, String> locationPlaceholders(Location loc) {
        return Map.of(
                "world", loc.getWorld() == null ? "?" : loc.getWorld().getName(),
                "x", String.valueOf(loc.getBlockX()),
                "y", String.valueOf(loc.getBlockY()),
                "z", String.valueOf(loc.getBlockZ()));
    }

    private static String locationText(Location loc) {
        if (loc == null || loc.getWorld() == null) {
            return null;
        }
        return loc.getWorld().getName() + " " + loc.getBlockX() + ", " + loc.getBlockY() + ", " + loc.getBlockZ();
    }

    private void handleEgoGive(CommandSender sender, String[] args, EgoService ego) {
        if (args.length < 4) {
            Msg.send(sender, plugin, "ego-give-usage", Map.of());
            return;
        }
        Player target = ego.lookupPlayerByName(args[2]);
        if (target == null) {
            Msg.send(sender, plugin, "ego-player-not-found", Map.of("player", args[2]));
            return;
        }
        int amount = 1;
        if (args.length >= 5) {
            try {
                amount = Math.max(1, Math.min(64, Integer.parseInt(args[4])));
            } catch (NumberFormatException ex) {
                Msg.send(sender, plugin, "ego-give-usage", Map.of());
                return;
            }
        }
        int levelArg = 0;
        if (args.length >= 6) {
            try {
                levelArg = Integer.parseInt(args[5]);
            } catch (NumberFormatException ex) {
                Msg.send(sender, plugin, "ego-give-usage", Map.of());
                return;
            }
        }
        String kind = args[3].toLowerCase(java.util.Locale.ROOT);
        String display;
        java.util.List<ItemStack> stacks = new ArrayList<>();
        String weaponEgoId = EgoWeapon.resolveAlias(kind);
        if (weaponEgoId != null) {
            int max = plugin.rpgConfig().egoMaxLevel(weaponEgoId);
            int level = Math.max(0, Math.min(max, levelArg));
            for (int i = 0; i < amount; i++) {
                stacks.add(ego.items().createWeapon(weaponEgoId, level, ""));
            }
            display = ego.items().swordPlainName(weaponEgoId) + (level > 0 ? " +" + level : "");
            ego.giveToPlayer(target, stacks);
            String targetName0 = target.getName() == null ? args[2] : target.getName();
            Msg.send(sender, plugin, "ego-given", Map.of(
                    "player", targetName0, "item", display, "amount", String.valueOf(amount)));
            Msg.send(target, plugin, "ego-received", Map.of("item", display, "amount", String.valueOf(amount)));
            return;
        }
        switch (kind) {
            case "material", "재료", "ego_material" -> {
                stacks.addAll(ego.items().createItemStacks(EgoItemFactory.ITEM_MATERIAL, amount));
                display = ego.items().itemPlainName(EgoItemFactory.ITEM_MATERIAL);
            }
            case "fragment", "파편", "ego_fragment" -> {
                stacks.addAll(ego.items().createItemStacks(EgoItemFactory.ITEM_FRAGMENT, amount));
                display = ego.items().itemPlainName(EgoItemFactory.ITEM_FRAGMENT);
            }
            case "stone", "각성석", "ego_awakening_stone", "awakening_stone" -> {
                stacks.addAll(ego.items().createItemStacks(EgoItemFactory.ITEM_STONE, amount));
                display = ego.items().itemPlainName(EgoItemFactory.ITEM_STONE);
            }
            case "ticket", "select_ticket", "교환권", "선택교환권" -> {
                // 0.14.0: 에고 무기 선택 교환권
                stacks.addAll(ego.items().createSelectTicketStacks(amount));
                display = ego.items().itemPlainName(EgoItemFactory.ITEM_SELECT_TICKET);
            }
            default -> {
                Msg.send(sender, plugin, "ego-give-usage", Map.of());
                return;
            }
        }
        ego.giveToPlayer(target, stacks);
        String targetName = target.getName() == null ? args[2] : target.getName();
        Msg.send(sender, plugin, "ego-given", Map.of(
                "player", targetName, "item", display, "amount", String.valueOf(amount)));
        Msg.send(target, plugin, "ego-received", Map.of("item", display, "amount", String.valueOf(amount)));
    }

    private void sendEgoStatus(CommandSender sender, EgoService ego, EgoNpcService npc) {
        RpgConfig cfg = plugin.rpgConfig();
        Msg.send(sender, plugin, "ego-status-header", Map.of());
        for (EgoWeapon def : EgoWeapon.values()) {
            String egoId = def.id();
            Msg.send(sender, plugin, "ego-status-config", Map.of(
                    "item", ego.items().swordPlainName(egoId),
                    "category", def.categoryLabel(),
                    "enabled", cfg.egoWeaponEnabled(egoId) ? "ON" : "OFF",
                    "level", String.valueOf(cfg.egoRequiredLevel(egoId)),
                    "max", String.valueOf(cfg.egoMaxLevel(egoId)),
                    "reach", EgoItemFactory.trimNumber(cfg.egoReachBonus(egoId))));
        }
        String npcText = locationText(npc.npcLocation());
        if (npcText == null) {
            npcText = Msg.plain(Msg.raw(plugin, "ego-status-not-set", Map.of()));
        }
        Msg.send(sender, plugin, "ego-status-npc", Map.of("npc", npcText));
        Msg.send(sender, plugin, "ego-status-npc-name", Map.of(
                "name", Msg.plain(EgoNpcService.parseNpcName(npc.npcNameRaw()))));
        String anvilText = locationText(npc.anvilLocation());
        if (anvilText == null) {
            anvilText = Msg.plain(Msg.raw(plugin, "ego-status-not-set", Map.of()));
        }
        Msg.send(sender, plugin, "ego-status-anvil", Map.of("anvil", anvilText));
        String[] blockInfo = npc.blockInfo();
        String blockText = blockInfo == null
                ? Msg.plain(Msg.raw(plugin, "ego-status-not-set", Map.of()))
                : blockInfo[0] + " · " + blockInfo[1];
        Msg.send(sender, plugin, "ego-status-block", Map.of("block", blockText));
        Msg.send(sender, plugin, "ego-status-held", Map.of(
                "count", String.valueOf(ego.countOnlineHeldSwords()),
                "pending", String.valueOf(ego.pendingMemorySize())));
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

    /**
     * 0.4.0: /royrpg reset &lt;플레이어&gt; [weapons|jobs|all|full] — 관리자 플레이어 초기화.
     * full = RoyCore.resetAll(출석·코인) + RoyRPG.resetAll(무기·보조직업·쿨타임) 원샷 리셋. (인벤토리 유지)
     */
    private void handleReset(CommandSender sender, String[] args) {
        if (args.length < 2) {
            Msg.send(sender, plugin, "reset-usage", Map.of());
            return;
        }
        UUID targetId = resolveTargetUuid(args[1]);
        if (targetId == null) {
            Msg.sendRaw(sender, plugin, "<red>플레이어를 찾을 수 없습니다: " + args[1] + "</red>", Map.of());
            return;
        }
        String targetName = displayName(args[1]);
        String mode = args.length >= 3 ? args[2].toLowerCase(java.util.Locale.ROOT) : "all";
        switch (mode) {
            case "weapons", "weapon", "무기" -> plugin.weaponProficiency().resetWeapons(targetId);
            case "jobs", "job", "직업" -> plugin.jobService().resetJobs(targetId);
            case "tower", "탑", "무한의탑" -> {
                if (plugin.towerService() != null) {
                    plugin.towerService().resetPlayer(targetId);
                }
                Msg.send(sender, plugin, "tower-reset-done", Map.of("player", targetName));
                return;
            }
            case "all", "전체" -> plugin.resetAll(targetId);
            case "full", "전체초기화", "풀" -> {
                RoyCorePlugin core = RoyCorePlugin.instanceOrNull();
                boolean coreOk = core == null || core.getAttendanceService() == null
                        || core.getAttendanceService().resetAll(targetId);
                plugin.resetAll(targetId);
                Msg.send(sender, plugin, coreOk ? "reset-success-full" : "reset-failed",
                        Map.of("player", targetName, "type", mode));
                notifyResetTarget(targetId);
                return;
            }
            default -> {
                Msg.send(sender, plugin, "reset-usage", Map.of());
                return;
            }
        }
        Msg.send(sender, plugin, "reset-success", Map.of("player", targetName, "type", mode));
        notifyResetTarget(targetId);
    }

    private void notifyResetTarget(UUID targetId) {
        Player target = Bukkit.getPlayer(targetId);
        if (target != null) {
            Msg.sendRaw(target, plugin,
                    "<yellow>관리자에 의해 캐릭터가 초기화되었습니다.</yellow> <gray>(인벤토리 아이템은 유지)</gray>", Map.of());
            plugin.skillHud().refreshNow(target);
            plugin.sidebarHud().refreshNow(target);
        }
    }

    private static UUID resolveTargetUuid(String name) {
        Player online = Bukkit.getPlayerExact(name);
        if (online != null) {
            return online.getUniqueId();
        }
        OfflinePlayer cached = Bukkit.getOfflinePlayerIfCached(name);
        if (cached != null) {
            return cached.getUniqueId();
        }
        // 0.9.0: 오프라인 캐시에 없는 플레이어도 UUID 문자열로 지정할 수 있습니다. (예: /royrpg reset <uuid> tower)
        if (name != null && name.length() == 36) {
            try {
                return UUID.fromString(name);
            } catch (IllegalArgumentException ignored) {
                return null;
            }
        }
        return null;
    }

    private static String displayName(String name) {
        Player online = Bukkit.getPlayerExact(name);
        if (online != null) {
            return online.getName();
        }
        OfflinePlayer cached = Bukkit.getOfflinePlayerIfCached(name);
        return cached != null && cached.getName() != null ? cached.getName() : name;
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
            for (String opt : new String[]{"status", "toggle", "skill", "swap", "info", "reload", "givebook", "xp", "setlevel", "reset", "quest", "wave", "tower", "ego", "armor", "trader", "test"}) {
                if (opt.startsWith(args[0].toLowerCase(java.util.Locale.ROOT))) {
                    result.add(opt);
                }
            }
            return result;
        }
        if (args[0].equalsIgnoreCase("quest")) {
            // 0.12.1: /royrpg quest reroll
            if (args.length == 2 && "reroll".startsWith(args[1].toLowerCase(java.util.Locale.ROOT))) {
                result.add("reroll");
            }
            return result;
        }
        if (args[0].equalsIgnoreCase("reset")) {
            if (args.length == 2) {
                return matchingPlayers(args[1]);
            }
            if (args.length == 3) {
                for (String opt : new String[]{"weapons", "jobs", "tower", "all", "full"}) {
                    if (opt.startsWith(args[2].toLowerCase(java.util.Locale.ROOT))) {
                        result.add(opt);
                    }
                }
            }
            return result;
        }
        if (args[0].equalsIgnoreCase("trader") || args[0].equals("상인")) {
            if (args.length == 2) {
                for (String opt : new String[]{"spawn", "despawn", "info"}) {
                    if (opt.startsWith(args[1].toLowerCase(java.util.Locale.ROOT))) {
                        result.add(opt);
                    }
                }
            } else if (args.length == 3 && (args[1].equalsIgnoreCase("spawn") || args[1].equals("소환"))) {
                if ("--force".startsWith(args[2].toLowerCase(java.util.Locale.ROOT))) {
                    result.add("--force");
                }
            }
            return result;
        }
        if (args[0].equalsIgnoreCase("wave")) {
            if (args.length == 2) {
                for (String opt : new String[]{"give", "start", "stop"}) {
                    if (opt.startsWith(args[1].toLowerCase(java.util.Locale.ROOT))) {
                        result.add(opt);
                    }
                }
            } else if (args.length == 3 && (args[1].equalsIgnoreCase("give") || args[1].equalsIgnoreCase("start"))) {
                return matchingPlayers(args[2]);
            } else if (args.length == 4 && args[1].equalsIgnoreCase("give")) {
                result.add("1");
                result.add("5");
                result.add("10");
            }
            return result;
        }
        if (args[0].equalsIgnoreCase("tower")) {
            if (args.length == 2) {
                for (String opt : new String[]{"setroom", "generate", "stop", "leave", "give", "status"}) {
                    if (opt.startsWith(args[1].toLowerCase(java.util.Locale.ROOT))) {
                        result.add(opt);
                    }
                }
            } else if (args.length == 3 && (args[1].equalsIgnoreCase("setroom") || args[1].equalsIgnoreCase("generate"))) {
                for (String opt : new String[]{"stone", "nether", "ice", "end", "rest", "all"}) {
                    if (opt.startsWith(args[2].toLowerCase(java.util.Locale.ROOT))) {
                        result.add(opt);
                    }
                }
            } else if (args.length == 3 && args[1].equalsIgnoreCase("give")) {
                for (String opt : new String[]{"ticket", "revive"}) {
                    if (opt.startsWith(args[2].toLowerCase(java.util.Locale.ROOT))) {
                        result.add(opt);
                    }
                }
            } else if (args.length == 4 && args[1].equalsIgnoreCase("give")) {
                return matchingPlayers(args[3]);
            } else if (args.length == 5 && args[1].equalsIgnoreCase("give")) {
                result.add("1");
                result.add("5");
                result.add("10");
            }
            return result;
        }
        if (args[0].equalsIgnoreCase("ego")) {
            if (args.length == 2) {
                for (String opt : new String[]{"codex", "claim", "setnpc", "removenpc", "setnpcname", "setblock", "removeblock", "blockinfo",
                        "setanvil", "removeanvil", "give", "status"}) {
                    if (opt.startsWith(args[1].toLowerCase(java.util.Locale.ROOT))) {
                        result.add(opt);
                    }
                }
            } else if (args.length == 3 && args[1].equalsIgnoreCase("give")) {
                return matchingPlayers(args[2]);
            } else if (args.length == 4 && args[1].equalsIgnoreCase("give")) {
                for (String opt : new String[]{"sword", "axe", "bow", "greatsword", "godeater",
                        "thunder_axe", "frost_bow", "jincheon", "god_eater",
                        "material", "fragment", "stone", "ticket"}) {
                    if (opt.startsWith(args[3].toLowerCase(java.util.Locale.ROOT))) {
                        result.add(opt);
                    }
                }
            } else if (args.length == 5 && args[1].equalsIgnoreCase("give")) {
                result.add("1");
                result.add("5");
                result.add("10");
            } else if (args.length == 6 && args[1].equalsIgnoreCase("give")) {
                String weaponId = EgoWeapon.resolveAlias(args[3]);
                if (weaponId != null) {
                    for (int lv = 0; lv <= plugin.rpgConfig().egoMaxLevel(weaponId); lv++) {
                        result.add(String.valueOf(lv));
                    }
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
