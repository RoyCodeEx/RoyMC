package com.roy.royvisual;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.NamespacedKey;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * RoyVisual — 계절 파티클 (1차)
 *
 * 게임 내 주기(기본 14일 = 1계절)로 봄/여름/가을/겨울 분위기 파티클을
 * 플레이어 주변에만 뿌린다. 블록은 바꾸지 않는다.
 * 개인 토글은 플레이어 PDC에 저장한다 (기본 켜기).
 */
public class RoyVisualPlugin extends JavaPlugin {

    private NamespacedKey toggleKey;
    private Season forcedSeason = null;
    // 0.2.2: RoyCore 1.8.2 묘비 추적 — 개인 전용 방향 홀로그램(본인 화면에만 보이는 TextDisplay+ARROW)
    private com.roy.royvisual.track.GraveTrackVisualService graveTrackVisual;

    enum Season {
        SPRING("봄"), SUMMER("여름"), AUTUMN("가을"), WINTER("겨울");
        final String label;
        Season(String label) { this.label = label; }
    }

    @Override
    public void onEnable() {
        saveDefaultConfig();
        toggleKey = new NamespacedKey(this, "season_particles");
        // 1초마다 실행 (메인 스레드 부담 최소화)
        Bukkit.getScheduler().runTaskTimer(this, this::tickParticles, 20L, 20L);
        if (Bukkit.getPluginManager().isPluginEnabled("RoyRPG")) {
            Bukkit.getPluginManager().registerEvents(new com.roy.royvisual.wave.WaveVisualListener(this), this);
            getLogger().info("RoyVisual Wave 연출 활성화");
            Bukkit.getPluginManager().registerEvents(new com.roy.royvisual.tower.TowerVisualListener(this), this);
            getLogger().info("RoyVisual Tower 연출 활성화");
            // 0.2.0 — 에고 스킬·강화 연출. 개인 토글(effectToggle)을 주입해 존중한다.
            Bukkit.getPluginManager().registerEvents(new com.roy.royvisual.ego.EgoVisualListener(this::effectToggle), this);
            getLogger().info("RoyVisual Ego 연출 활성화");
        }
        // 0.2.2 — RoyCore 1.8.2 묘비 추적: 개인 전용 방향 홀로그램 (RoyRPG 없이도 RoyCore만 있으면 동작)
        graveTrackVisual = new com.roy.royvisual.track.GraveTrackVisualService(this);
        Bukkit.getPluginManager().registerEvents(graveTrackVisual, this);
        graveTrackVisual.start();
        getLogger().info("RoyVisual 계절 파티클 활성화");
    }

    @Override
    public void onDisable() {
        if (graveTrackVisual != null) {
            graveTrackVisual.stop();
            graveTrackVisual = null;
        }
    }

    /** 0.2.2: 묘비 추적 홀로그램 서비스(테스트·진단용). */
    public com.roy.royvisual.track.GraveTrackVisualService graveTrackVisual() {
        return graveTrackVisual;
    }

    /** 개인 연출 토글: 0 끄기, 1 켜기, 2 줄이기 */
    public int effectToggle(Player player) {
        return player.getPersistentDataContainer()
                .getOrDefault(toggleKey, PersistentDataType.INTEGER, 1);
    }

    /** 월드 시간 기준 현재 계절. 강제 지정이 있으면 그쪽 우선. */
    Season currentSeason(World world) {
        if (forcedSeason != null) return forcedSeason;
        long daysPerSeason = Math.max(1, getConfig().getLong("season.days-per-season", 14));
        long day = world.getFullTime() / 24000L;
        int index = (int) ((day / daysPerSeason) % 4);
        return Season.values()[index];
    }

    private void tickParticles() {
        List<String> worlds = getConfig().getStringList("season.worlds");
        int perSecond = Math.max(0, getConfig().getInt("particles.per-player-per-second", 6));
        double radius = getConfig().getDouble("particles.radius", 12);
        if (perSecond == 0) return;

        for (Player player : Bukkit.getOnlinePlayers()) {
            World world = player.getWorld();
            if (!worlds.contains(world.getName())) continue;

            int toggle = effectToggle(player);
            if (toggle == 0) continue;
            int count = (toggle == 2) ? Math.max(1, perSecond / 2) : perSecond;

            Location loc = player.getLocation();
            // 실내 판정: 머리 위 최고 블록이 플레이어보다 높으면 실내로 본다
            int highest = world.getHighestBlockYAt(loc);
            if (highest > loc.getBlockY() + 2) continue;

            Season season = currentSeason(world);
            spawnSeasonParticles(player, season, count, radius);
        }
    }

    private void spawnSeasonParticles(Player player, Season season, int count, double radius) {
        World world = player.getWorld();
        Location base = player.getLocation();
        ThreadLocalRandom random = ThreadLocalRandom.current();
        long time = world.getTime(); // 0~24000, 6000=정오, 18000=자정
        boolean night = time > 13000 && time < 23000;

        Particle particle;
        double yOffset;
        switch (season) {
            case SPRING -> {
                if (night) return; // 봄 꽃잎은 낮에만
                particle = Particle.CHERRY_LEAVES;
                yOffset = 4;
            }
            case SUMMER -> {
                if (!night) return; // 여름 반딧불이는 밤에만
                particle = Particle.FIREFLY;
                yOffset = 1;
            }
            case AUTUMN -> {
                particle = Particle.FALLING_SPORE_BLOSSOM;
                yOffset = 4;
            }
            case WINTER -> {
                // 비/눈 날씨와 겹치면 양을 줄인다
                if (world.hasStorm()) count = Math.max(1, count / 2);
                particle = Particle.SNOWFLAKE;
                yOffset = 6;
            }
            default -> {
                return;
            }
        }

        for (int i = 0; i < count; i++) {
            double x = base.getX() + (random.nextDouble() * 2 - 1) * radius;
            double z = base.getZ() + (random.nextDouble() * 2 - 1) * radius;
            double y = base.getY() + yOffset + random.nextDouble() * 2;
            player.spawnParticle(particle, x, y, z, 1, 0.3, 0.1, 0.3, 0.01);
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!command.getName().equalsIgnoreCase("royvisual")) return false;
        if (args.length == 0) {
            sender.sendMessage("사용법: /royvisual season | /royvisual particles <on|low|off>");
            return true;
        }
        switch (args[0].toLowerCase()) {
            case "season" -> {
                if (args.length >= 3 && args[1].equalsIgnoreCase("set")) {
                    if (!sender.hasPermission("royvisual.admin")) {
                        sender.sendMessage("권한이 없습니다.");
                        return true;
                    }
                    String value = args[2].toLowerCase();
                    if (value.equals("auto")) {
                        forcedSeason = null;
                        sender.sendMessage("계절을 자동 주기로 되돌렸습니다.");
                    } else {
                        try {
                            forcedSeason = Season.valueOf(value.toUpperCase());
                            sender.sendMessage("계절을 " + forcedSeason.label + "(으)로 고정했습니다.");
                        } catch (IllegalArgumentException e) {
                            sender.sendMessage("spring/summer/autumn/winter/auto 중 하나를 입력하세요.");
                        }
                    }
                    return true;
                }
                World world = (sender instanceof Player p) ? p.getWorld()
                        : Bukkit.getWorlds().get(0);
                sender.sendMessage("현재 계절: " + currentSeason(world).label
                        + (forcedSeason != null ? " (고정)" : " (자동)"));
                return true;
            }
            case "particles" -> {
                if (!(sender instanceof Player player)) {
                    sender.sendMessage("플레이어만 사용할 수 있습니다.");
                    return true;
                }
                if (args.length < 2) {
                    sender.sendMessage("사용법: /royvisual particles <on|low|off>");
                    return true;
                }
                int value = switch (args[1].toLowerCase()) {
                    case "on" -> 1;
                    case "low" -> 2;
                    case "off" -> 0;
                    default -> -1;
                };
                if (value < 0) {
                    sender.sendMessage("on/low/off 중 하나를 입력하세요.");
                    return true;
                }
                player.getPersistentDataContainer().set(toggleKey, PersistentDataType.INTEGER, value);
                sender.sendMessage("연출/파티클: " + args[1].toLowerCase());
                return true;
            }
            default -> {
                sender.sendMessage("사용법: /royvisual season | /royvisual particles <on|low|off>");
                return true;
            }
        }
    }
}
