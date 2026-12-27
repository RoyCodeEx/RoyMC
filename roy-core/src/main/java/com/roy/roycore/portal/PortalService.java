package com.roy.roycore.portal;

import com.roy.roycore.RoyCorePlugin;
import com.roy.roycore.database.DatabaseManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;

/**
 * Core portal service: destination / town-spot / return-region persistence, the 1-time
 * return scroll channeling flow, /portal back, combat blocking, return-region walk-in
 * teleport + particles, and the scheduled tick for {@link TownPortalService}.
 *
 * <p>The 1.0.0 block-placing portal mechanic (CRYING_OBSIDIAN block + break-to-drop) was
 * removed in 1.1.0. Only the SQLite return-point tables are shared with the old flow.</p>
 */
public final class PortalService {
    private static final int MAX_CHANNEL_TICKS = 20 * 60; // 안전장치: 최대 60초

    /** Inclusive block cuboid for the fixed lobby return portal region. */
    public record ReturnRegion(String worldName, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        public boolean contains(int x, int y, int z) {
            return x >= minX && x <= maxX && y >= minY && y <= maxY && z >= minZ && z <= maxZ;
        }

        public long volume() {
            return (long) (maxX - minX + 1) * (maxY - minY + 1) * (maxZ - minZ + 1);
        }

        public double centerX() {
            return (minX + maxX + 1) / 2.0D;
        }

        public double centerY() {
            return (minY + maxY + 1) / 2.0D;
        }

        public double centerZ() {
            return (minZ + maxZ + 1) / 2.0D;
        }
    }

    /** One saved corner (block coordinates) of the return region. */
    public record Corner(String worldName, int x, int y, int z) {
    }

    private final RoyCorePlugin plugin;
    private final DatabaseManager database;
    private final PortalItemFactory itemFactory;
    private final TownPortalService townPortalService;
    private final CombatTracker combatTracker = new CombatTracker();

    private final Map<UUID, ChannelSession> channels = new ConcurrentHashMap<>();
    private final Map<UUID, Map<String, ReturnPoint>> returnCache = new ConcurrentHashMap<>();
    private final Map<UUID, String> lastOriginCache = new ConcurrentHashMap<>();
    private final Map<UUID, Long> regionCooldown = new ConcurrentHashMap<>();

    private volatile Location destination;
    private volatile Location townSpot;
    private volatile Corner returnCorner1;
    private volatile Corner returnCorner2;
    private volatile ReturnRegion returnRegion;

    /** 1.4.1: 귀환 주문서 채널링 시간(초). 소수 허용 — 기본 1.5초 = 30틱. */
    private double channelSeconds = 1.5D;
    private double moveTolerance = 0.25D;
    private boolean scrollConsumeOnUse = true;

    private boolean returnRegionEnabled = true;
    private long regionEntryCooldownMillis = 3_000L;
    private int regionParticleIntervalTicks = 10;
    private int regionParticleCount = 4;
    private double regionParticleProximity = 32.0D;
    private List<Particle> regionParticleTypes = List.of(Particle.PORTAL, Particle.END_ROD);

    private BukkitTask mainTask;
    private long animationStep;

    public PortalService(RoyCorePlugin plugin, DatabaseManager database, PortalItemFactory itemFactory) {
        this.plugin = plugin;
        this.database = database;
        this.itemFactory = itemFactory;
        this.townPortalService = new TownPortalService(plugin, this, itemFactory);
    }

    /** Channeling session (return scroll). */
    private static final class ChannelSession {
        private final UUID playerId;
        private final Location startLocation;
        private final Location target;
        private final long startMillis;
        private final long channelMillis;

        private ChannelSession(UUID playerId, Location startLocation, Location target, long startMillis, long channelMillis) {
            this.playerId = playerId;
            this.startLocation = startLocation;
            this.target = target;
            this.startMillis = startMillis;
            this.channelMillis = channelMillis;
        }
    }

    // ------------------------------------------------------------------
    // Lifecycle
    // ------------------------------------------------------------------

    public void start() {
        readSettings();
        loadDestination();
        loadTownSpot();
        loadReturnRegion();
        cleanupOrphanDisplays();
        townPortalService.readSettings();
        cancelMainTask();
        mainTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 2L, 2L);
    }

    /** Reload settings from config.yml and refresh cached destination / region / visuals. */
    public void reloadSettings() {
        cancelAllChannels("reload");
        townPortalService.reloadSettings();
        readSettings();
        loadDestination();
        loadTownSpot();
        loadReturnRegion();
        cleanupOrphanDisplays();
    }

    private void readSettings() {
        var cfg = plugin.configManager();
        channelSeconds = Math.max(0.0D, Math.min(60.0D, cfg.getDouble("portal.channel-seconds", 1.5D)));
        moveTolerance = Math.max(0.05D, cfg.getDouble("portal.channel-move-tolerance", 0.25D));
        scrollConsumeOnUse = itemFactory.scrollConsumeOnUse();
        combatTracker.setCooldownSeconds(cfg.getInt("portal.combat-cooldown-seconds", 10));

        returnRegionEnabled = cfg.getBoolean("portal.return-region.enabled", true);
        regionEntryCooldownMillis = Math.max(0, cfg.getInt("portal.return-region.entry-cooldown-seconds", 3)) * 1000L;
        regionParticleIntervalTicks = Math.max(2, Math.min(200, cfg.getInt("portal.return-region.particle-interval-ticks", 10)));
        regionParticleCount = Math.max(1, Math.min(50, cfg.getInt("portal.return-region.particle-count", 4)));
        regionParticleProximity = Math.max(4.0D, cfg.getDouble("portal.return-region.particle-proximity-radius", 32.0D));
        List<Particle> parsed = new ArrayList<>();
        for (String name : cfg.getStringList("portal.return-region.particle-types")) {
            try {
                parsed.add(Particle.valueOf(name.trim().toUpperCase(Locale.ROOT)));
            } catch (IllegalArgumentException ex) {
                plugin.getLogger().warning("알 수 없는 복귀 영역 파티클 이름을 건너뜁니다: " + name);
            }
        }
        if (parsed.isEmpty()) {
            parsed = List.of(Particle.PORTAL, Particle.END_ROD);
        }
        regionParticleTypes = List.copyOf(parsed);
    }

    /** 1.4.1: 설정된 귀환 주문서 채널링 시간(밀리초). 기본 1500ms = 1.5초 = 30틱. */
    public long channelMillis() {
        return Math.round(channelSeconds * 1000.0D);
    }

    /** 1.4.1: 설정된 귀환 주문서 채널링 시간(초). */
    public double channelSeconds() {
        return channelSeconds;
    }

    public void shutdown() {
        cancelMainTask();
        channels.clear();
        townPortalService.shutdown();
        cleanupOrphanDisplays();
        combatTracker.clearAll();
        returnCache.clear();
        lastOriginCache.clear();
        regionCooldown.clear();
    }

    private void cancelMainTask() {
        if (mainTask != null) {
            mainTask.cancel();
            mainTask = null;
        }
    }

    // ------------------------------------------------------------------
    // Queries / public API used by commands, listeners and sibling plugins
    // ------------------------------------------------------------------

    public CombatTracker combatTracker() {
        return combatTracker;
    }

    public TownPortalService getTownPortalService() {
        return townPortalService;
    }

    public Location getDestination() {
        Location current = destination;
        return current == null ? null : current.clone();
    }

    public boolean setDestination(Location location) {
        if (location == null || location.getWorld() == null) {
            return false;
        }
        Location cloned = location.clone();
        long now = System.currentTimeMillis();
        try {
            database.execute(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT OR REPLACE INTO roycore_portal_destination (id, world, x, y, z, yaw, pitch, updated_at) VALUES (1, ?, ?, ?, ?, ?, ?, ?)"
                )) {
                    ps.setString(1, cloned.getWorld().getName());
                    ps.setDouble(2, cloned.getX());
                    ps.setDouble(3, cloned.getY());
                    ps.setDouble(4, cloned.getZ());
                    ps.setFloat(5, cloned.getYaw());
                    ps.setFloat(6, cloned.getPitch());
                    ps.setLong(7, now);
                    ps.executeUpdate();
                }
            });
            destination = cloned;
            return true;
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.SEVERE, "포탈 목적지 저장 실패", ex);
            return false;
        }
    }

    public Location getTownSpot() {
        Location current = townSpot;
        return current == null ? null : current.clone();
    }

    public boolean setTownSpot(Location location) {
        if (location == null || location.getWorld() == null) {
            return false;
        }
        Location cloned = location.clone();
        long now = System.currentTimeMillis();
        try {
            database.execute(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT OR REPLACE INTO roycore_portal_town_spot (id, world, x, y, z, yaw, pitch, updated_at) VALUES (1, ?, ?, ?, ?, ?, ?, ?)"
                )) {
                    ps.setString(1, cloned.getWorld().getName());
                    ps.setDouble(2, cloned.getX());
                    ps.setDouble(3, cloned.getY());
                    ps.setDouble(4, cloned.getZ());
                    ps.setFloat(5, cloned.getYaw());
                    ps.setFloat(6, cloned.getPitch());
                    ps.setLong(7, now);
                    ps.executeUpdate();
                }
            });
            townSpot = cloned;
            return true;
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.SEVERE, "마을 포탈 중심 저장 실패", ex);
            return false;
        }
    }

    public Corner returnCorner(int corner) {
        return corner == 2 ? returnCorner2 : returnCorner1;
    }

    public ReturnRegion getReturnRegion() {
        return returnRegion;
    }

    public boolean setReturnCorner(int corner, String worldName, int x, int y, int z) {
        if (corner != 1 && corner != 2) {
            return false;
        }
        Corner value = new Corner(worldName, x, y, z);
        long now = System.currentTimeMillis();
        try {
            database.execute(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT OR REPLACE INTO roycore_portal_return_region (corner, world, x, y, z, updated_at) VALUES (?, ?, ?, ?, ?, ?)"
                )) {
                    ps.setInt(1, corner);
                    ps.setString(2, worldName);
                    ps.setInt(3, x);
                    ps.setInt(4, y);
                    ps.setInt(5, z);
                    ps.setLong(6, now);
                    ps.executeUpdate();
                }
            });
            if (corner == 1) {
                returnCorner1 = value;
            } else {
                returnCorner2 = value;
            }
            rebuildRegion();
            return true;
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.SEVERE, "복귀 영역 모서리 " + corner + " 저장 실패", ex);
            return false;
        }
    }

    public boolean clearReturnCorner(int corner) {
        if (corner != 1 && corner != 2) {
            return false;
        }
        try {
            database.execute(conn -> {
                try (PreparedStatement ps = conn.prepareStatement("DELETE FROM roycore_portal_return_region WHERE corner = ?")) {
                    ps.setInt(1, corner);
                    ps.executeUpdate();
                }
            });
            if (corner == 1) {
                returnCorner1 = null;
            } else {
                returnCorner2 = null;
            }
            rebuildRegion();
            return true;
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.SEVERE, "복귀 영역 모서리 " + corner + " 삭제 실패", ex);
            return false;
        }
    }

    /** Deletes both corners. Returns true when there was something to delete. */
    public boolean clearReturnRegion() {
        boolean had = returnCorner1 != null || returnCorner2 != null;
        try {
            database.execute(conn -> {
                try (PreparedStatement ps = conn.prepareStatement("DELETE FROM roycore_portal_return_region")) {
                    ps.executeUpdate();
                }
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.SEVERE, "복귀 영역 삭제 실패", ex);
            return false;
        }
        returnCorner1 = null;
        returnCorner2 = null;
        returnRegion = null;
        return had;
    }

    private void rebuildRegion() {
        Corner a = returnCorner1;
        Corner b = returnCorner2;
        if (a == null || b == null || !a.worldName().equals(b.worldName())) {
            returnRegion = null;
            return;
        }
        returnRegion = new ReturnRegion(
                a.worldName(),
                Math.min(a.x(), b.x()), Math.min(a.y(), b.y()), Math.min(a.z(), b.z()),
                Math.max(a.x(), b.x()), Math.max(a.y(), b.y()), Math.max(a.z(), b.z())
        );
    }

    // ------------------------------------------------------------------
    // Return scroll channeling
    // ------------------------------------------------------------------

    public void startScrollChannel(Player player) {
        if (player == null) {
            return;
        }
        if (!player.hasPermission("roycore.portal.use")) {
            plugin.configManager().send(player, "no-permission", Map.of());
            return;
        }
        if (channels.containsKey(player.getUniqueId())) {
            return;
        }
        long combatRemaining = combatTracker.remainingSeconds(player.getUniqueId());
        if (combatRemaining > 0) {
            plugin.configManager().send(player, "portal-combat-blocked", Map.of("seconds", String.valueOf(combatRemaining)));
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 1.0F, 0.8F);
            return;
        }
        Location dest = getDestination();
        if (dest == null || dest.getWorld() == null) {
            plugin.configManager().send(player, "portal-no-destination", Map.of());
            return;
        }
        long channelMillis = channelMillis();
        ChannelSession session = new ChannelSession(
                player.getUniqueId(),
                player.getLocation().clone(),
                dest.clone(),
                System.currentTimeMillis(),
                channelMillis
        );
        if (channelMillis <= 0L) {
            completeScroll(player, session);
            return;
        }
        channels.put(player.getUniqueId(), session);
        plugin.configManager().send(player, "portal-channel-start", Map.of("seconds", formatSeconds(channelMillis)));
        player.sendActionBar(plugin.configManager().rawMsg(
                "portal-channel-progress",
                Map.of("seconds", formatSeconds(channelMillis))
        ));
        player.playSound(player.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1.0F, 1.2F);
    }

    public void cancelChannel(Player player, String reason) {
        if (player == null) {
            return;
        }
        ChannelSession removed = channels.remove(player.getUniqueId());
        if (removed == null) {
            return;
        }
        if (player.isOnline()) {
            String key = switch (reason) {
                case "move" -> "portal-channel-move";
                case "damage" -> "portal-channel-damage";
                case "item" -> "portal-channel-item";
                case "reload" -> "portal-channel-reload";
                default -> "portal-channel-move";
            };
            plugin.configManager().send(player, key, Map.of());
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 1.0F, 0.8F);
        }
    }

    private void cancelAllChannels(String reason) {
        for (ChannelSession session : List.copyOf(channels.values())) {
            Player player = Bukkit.getPlayer(session.playerId);
            if (player != null) {
                cancelChannel(player, reason);
            } else {
                channels.remove(session.playerId);
            }
        }
    }

    private void tickChannels() {
        if (channels.isEmpty()) {
            return;
        }
        long now = System.currentTimeMillis();
        for (ChannelSession session : List.copyOf(channels.values())) {
            Player player = Bukkit.getPlayer(session.playerId);
            if (player == null || !player.isOnline() || player.isDead()) {
                channels.remove(session.playerId);
                continue;
            }
            Location start = session.startLocation;
            if (player.getWorld() != start.getWorld()
                    || player.getLocation().distanceSquared(start) > moveTolerance * moveTolerance) {
                cancelChannel(player, "move");
                continue;
            }
            ItemStack hand = player.getInventory().getItemInMainHand();
            if (!itemFactory.isScroll(hand)) {
                cancelChannel(player, "item");
                continue;
            }
            long remaining = session.startMillis + session.channelMillis - now;
            if (remaining <= 0L) {
                channels.remove(session.playerId);
                completeScroll(player, session);
                continue;
            }
            player.sendActionBar(plugin.configManager().rawMsg(
                    "portal-channel-progress",
                    Map.of("seconds", formatSeconds(remaining))
            ));
        }
    }

    private void completeScroll(Player player, ChannelSession session) {
        Location target = session.target.clone();
        if (target.getWorld() == null) {
            plugin.configManager().send(player, "portal-teleport-failed", Map.of());
            return;
        }
        Location origin = session.startLocation.clone();

        // Multiverse-Inventories 같은 월드별 인벤토리 플러그인은 teleport(월드 이동) 시점의
        // 인벤토리를 저장하고 로비 인벤토리로 바꿔 버립니다. 그래서 반드시 텔레포트 전에
        // 주문서 1장을 손에서 차감하고, 텔레포트가 실패하면 차감 전 스택을 그대로 되돌립니다.
        ItemStack consumedSnapshot = null;
        if (scrollConsumeOnUse && player.getGameMode() != GameMode.CREATIVE) {
            consumedSnapshot = consumeScrollInHand(player);
        }

        player.setFallDistance(0.0F);
        if (!player.teleport(target, PlayerTeleportEvent.TeleportCause.PLUGIN)) {
            if (consumedSnapshot != null) {
                restoreScrollInHand(player, consumedSnapshot);
            }
            plugin.configManager().send(player, "portal-teleport-failed", Map.of());
            return;
        }
        // 도착 성공 후 출발 위치를 월드별로 저장합니다. (복귀 영역 · /portal back 용)
        saveReturnPoint(player.getUniqueId(), origin);
        saveLastOrigin(player.getUniqueId(), origin.getWorld().getName());
        spawnTeleportBurst(player.getLocation());
        player.playSound(player.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 1.0F, 1.15F);
        plugin.configManager().send(player, "portal-teleported", Map.of());
    }

    /**
     * 주 손의 귀환 주문서를 1장 차감하고, 차감 전 원래 스택의 복사본을 돌려줍니다.
     * 주문서가 아니면 null. 텔레포트 실패 시 되돌리기(rollback)용 스냅샷입니다.
     */
    private ItemStack consumeScrollInHand(Player player) {
        ItemStack hand = player.getInventory().getItemInMainHand();
        if (!itemFactory.isScroll(hand)) {
            return null;
        }
        ItemStack snapshot = hand.clone();
        int next = hand.getAmount() - 1;
        if (next <= 0) {
            player.getInventory().setItemInMainHand(new ItemStack(Material.AIR));
        } else {
            ItemStack copy = hand.clone();
            copy.setAmount(next);
            player.getInventory().setItemInMainHand(copy);
        }
        return snapshot;
    }

    private void restoreScrollInHand(Player player, ItemStack snapshot) {
        if (snapshot == null) {
            return;
        }
        player.getInventory().setItemInMainHand(snapshot.clone());
    }

    // ------------------------------------------------------------------
    // /portal back
    // ------------------------------------------------------------------

    public void teleportBack(Player player) {
        if (player == null) {
            return;
        }
        if (!player.hasPermission("roycore.portal.use")) {
            plugin.configManager().send(player, "no-permission", Map.of());
            return;
        }
        // 1.4.0: 본 월드 3개(Haven·Homestead·Frontier) 안에서는 일반 유저의 명령어 이동을 막습니다.
        //        분리 월드(Arcade·Atelier 등)에서만 허용, 관리자는 portal.command-return-admin-bypass로 통과.
        //        (귀환 주문서·마을 포탈 아이템은 이 제한과 무관하게 본 월드에서도 정상 동작합니다.)
        if (plugin.isCommandReturnBlocked(player)) {
            plugin.configManager().send(player, "command-return-blocked", Map.of());
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 1.0F, 0.8F);
            return;
        }
        long combatRemaining = combatTracker.remainingSeconds(player.getUniqueId());
        if (combatRemaining > 0) {
            plugin.configManager().send(player, "portal-combat-blocked", Map.of("seconds", String.valueOf(combatRemaining)));
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 1.0F, 0.8F);
            return;
        }
        ReturnPoint returnPoint = getLastOriginLocation(player.getUniqueId());
        Location target = returnPoint == null ? null : returnPoint.toLocation();
        if (target == null) {
            plugin.configManager().send(player, "portal-no-return", Map.of());
            return;
        }
        player.setFallDistance(0.0F);
        if (!player.teleport(target, PlayerTeleportEvent.TeleportCause.PLUGIN)) {
            plugin.configManager().send(player, "portal-teleport-failed", Map.of());
            return;
        }
        spawnTeleportBurst(player.getLocation());
        player.playSound(player.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 1.0F, 1.15F);
        plugin.configManager().send(player, "portal-back-teleported", Map.of("world", target.getWorld().getName()));
    }

    // ------------------------------------------------------------------
    // Return region (PlayerMoveEvent, block coordinate change only)
    // ------------------------------------------------------------------

    public void handleMove(Player player, Location from, Location to) {
        if (player == null || from == null || to == null) {
            return;
        }
        if (from.getWorld() == to.getWorld()
                && from.getBlockX() == to.getBlockX()
                && from.getBlockY() == to.getBlockY()
                && from.getBlockZ() == to.getBlockZ()) {
            return;
        }
        if (!returnRegionEnabled) {
            return;
        }
        ReturnRegion region = returnRegion;
        if (region == null) {
            return;
        }
        World world = to.getWorld();
        if (world == null || !region.worldName().equals(world.getName())) {
            return;
        }
        if (!region.contains(to.getBlockX(), to.getBlockY(), to.getBlockZ())) {
            return;
        }
        long now = System.currentTimeMillis();
        Long until = regionCooldown.get(player.getUniqueId());
        if (until != null && now < until) {
            return;
        }
        if (!player.hasPermission("roycore.portal.use")) {
            return;
        }
        regionCooldown.put(player.getUniqueId(), now + regionEntryCooldownMillis);
        long combatRemaining = combatTracker.remainingSeconds(player.getUniqueId());
        if (combatRemaining > 0) {
            plugin.configManager().send(player, "portal-combat-blocked", Map.of("seconds", String.valueOf(combatRemaining)));
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 1.0F, 0.8F);
            return;
        }
        ReturnPoint returnPoint = getLastOriginLocation(player.getUniqueId());
        Location target = returnPoint == null ? null : returnPoint.toLocation();
        if (target == null) {
            plugin.configManager().send(player, "return-region-no-origin", Map.of());
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 1.0F, 0.8F);
            return;
        }
        player.setFallDistance(0.0F);
        if (!player.teleport(target, PlayerTeleportEvent.TeleportCause.PLUGIN)) {
            plugin.configManager().send(player, "return-region-failed", Map.of());
            return;
        }
        spawnTeleportBurst(player.getLocation());
        player.playSound(player.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 1.0F, 1.15F);
        plugin.configManager().send(player, "return-region-teleported", Map.of("world", target.getWorld().getName()));
    }

    private void tickRegionParticles(long step) {
        ReturnRegion region = returnRegion;
        if (!returnRegionEnabled || region == null) {
            return;
        }
        int intervalSteps = Math.max(1, regionParticleIntervalTicks / 2);
        if (step % intervalSteps != 0L) {
            return;
        }
        World world = Bukkit.getWorld(region.worldName());
        if (world == null || world.getPlayers().isEmpty()) {
            return;
        }
        double cx = region.centerX();
        double cy = region.centerY();
        double cz = region.centerZ();
        boolean nearby = false;
        for (Player player : world.getPlayers()) {
            Location loc = player.getLocation();
            double dx = loc.getX() - cx;
            double dy = loc.getY() - cy;
            double dz = loc.getZ() - cz;
            if (dx * dx + dy * dy + dz * dz <= regionParticleProximity * regionParticleProximity) {
                nearby = true;
                break;
            }
        }
        if (!nearby) {
            return;
        }
        ThreadLocalRandom random = ThreadLocalRandom.current();
        for (int i = 0; i < regionParticleCount; i++) {
            int x = random.nextInt(region.minX(), region.maxX() + 1);
            int y = random.nextInt(region.minY(), region.maxY() + 1);
            int z = random.nextInt(region.minZ(), region.maxZ() + 1);
            if (!world.isChunkLoaded(x >> 4, z >> 4)) {
                continue;
            }
            Particle particle = regionParticleTypes.get(random.nextInt(regionParticleTypes.size()));
            world.spawnParticle(particle, x + 0.5D, y + 0.2D + random.nextDouble() * 1.6D, z + 0.5D,
                    1, 0.15D, 0.2D, 0.15D, 0.0D);
        }
    }

    // ------------------------------------------------------------------
    // Tick
    // ------------------------------------------------------------------

    private void tick() {
        animationStep++;
        tickChannels();
        townPortalService.tick(animationStep);
        tickRegionParticles(animationStep);
    }

    private static String formatSeconds(long millis) {
        return String.format(Locale.ROOT, "%.1f", Math.max(0L, millis) / 1000.0D);
    }

    // ------------------------------------------------------------------
    // Combat / session hooks
    // ------------------------------------------------------------------

    public void onPlayerDamaged(Player victim) {
        if (victim == null) {
            return;
        }
        combatTracker.mark(victim.getUniqueId());
        if (channels.containsKey(victim.getUniqueId())) {
            cancelChannel(victim, "damage");
        }
    }

    public void onPlayerDamagedBy(Player attacker) {
        if (attacker != null) {
            combatTracker.mark(attacker.getUniqueId());
        }
    }

    public void onPlayerQuit(Player player) {
        if (player == null) {
            return;
        }
        UUID id = player.getUniqueId();
        channels.remove(id);
        combatTracker.clear(id);
        returnCache.remove(id);
        lastOriginCache.remove(id);
        regionCooldown.remove(id);
        townPortalService.onPlayerQuit(player);
    }

    public void onPlayerDeath(Player player) {
        if (player == null) {
            return;
        }
        channels.remove(player.getUniqueId());
        combatTracker.clear(player.getUniqueId());
    }

    public void spawnTeleportBurst(Location location) {
        World world = location == null ? null : location.getWorld();
        if (world == null) {
            return;
        }
        Location center = location.clone().add(0.0D, 1.0D, 0.0D);
        world.spawnParticle(Particle.PORTAL, center, 45, 0.5D, 0.8D, 0.5D, 0.05D);
        world.spawnParticle(Particle.END_ROD, center, 12, 0.4D, 0.6D, 0.4D, 0.02D);
    }

    // ------------------------------------------------------------------
    // Persistence: destination / town spot / return region / returns
    // ------------------------------------------------------------------

    private void loadDestination() {
        try {
            Location loaded = database.query(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT world, x, y, z, yaw, pitch FROM roycore_portal_destination WHERE id = 1"
                ); ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        return null;
                    }
                    World world = Bukkit.getWorld(rs.getString("world"));
                    if (world == null) {
                        plugin.getLogger().warning("포탈 목적지 월드를 찾을 수 없습니다: " + rs.getString("world"));
                        return null;
                    }
                    return new Location(
                            world,
                            rs.getDouble("x"),
                            rs.getDouble("y"),
                            rs.getDouble("z"),
                            rs.getFloat("yaw"),
                            rs.getFloat("pitch")
                    );
                }
            });
            destination = loaded;
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.SEVERE, "포탈 목적지 불러오기 실패", ex);
            destination = null;
        }
    }

    private void loadTownSpot() {
        try {
            Location loaded = database.query(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT world, x, y, z, yaw, pitch FROM roycore_portal_town_spot WHERE id = 1"
                ); ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        return null;
                    }
                    World world = Bukkit.getWorld(rs.getString("world"));
                    if (world == null) {
                        plugin.getLogger().warning("마을 포탈 중심 월드를 찾을 수 없습니다: " + rs.getString("world"));
                        return null;
                    }
                    return new Location(
                            world,
                            rs.getDouble("x"),
                            rs.getDouble("y"),
                            rs.getDouble("z"),
                            rs.getFloat("yaw"),
                            rs.getFloat("pitch")
                    );
                }
            });
            townSpot = loaded;
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.SEVERE, "마을 포탈 중심 불러오기 실패", ex);
            townSpot = null;
        }
    }

    private void loadReturnRegion() {
        Corner c1 = null;
        Corner c2 = null;
        try {
            List<Object[]> rows = database.query(conn -> {
                List<Object[]> list = new ArrayList<>();
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT corner, world, x, y, z FROM roycore_portal_return_region"
                ); ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        list.add(new Object[]{
                                rs.getInt("corner"),
                                rs.getString("world"),
                                rs.getInt("x"),
                                rs.getInt("y"),
                                rs.getInt("z")
                        });
                    }
                }
                return list;
            });
            for (Object[] row : rows) {
                int corner = (Integer) row[0];
                Corner value = new Corner((String) row[1], (Integer) row[2], (Integer) row[3], (Integer) row[4]);
                if (corner == 1) {
                    c1 = value;
                } else if (corner == 2) {
                    c2 = value;
                }
            }
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.SEVERE, "복귀 영역 불러오기 실패", ex);
        }
        returnCorner1 = c1;
        returnCorner2 = c2;
        rebuildRegion();
    }

    private void saveReturnPoint(UUID playerId, Location location) {
        ReturnPoint point = ReturnPoint.fromLocation(location);
        returnCache.computeIfAbsent(playerId, key -> new ConcurrentHashMap<>()).put(point.worldName(), point);
        long now = System.currentTimeMillis();
        try {
            database.execute(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT OR REPLACE INTO roycore_portal_returns (player_uuid, world, x, y, z, yaw, pitch, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?)"
                )) {
                    ps.setString(1, playerId.toString());
                    ps.setString(2, point.worldName());
                    ps.setDouble(3, point.x());
                    ps.setDouble(4, point.y());
                    ps.setDouble(5, point.z());
                    ps.setFloat(6, point.yaw());
                    ps.setFloat(7, point.pitch());
                    ps.setLong(8, now);
                    ps.executeUpdate();
                }
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.SEVERE, "복귀 좌표 저장 실패", ex);
        }
    }

    private void saveLastOrigin(UUID playerId, String worldName) {
        lastOriginCache.put(playerId, worldName);
        long now = System.currentTimeMillis();
        try {
            database.execute(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT OR REPLACE INTO roycore_portal_last_origin (player_uuid, world, updated_at) VALUES (?, ?, ?)"
                )) {
                    ps.setString(1, playerId.toString());
                    ps.setString(2, worldName);
                    ps.setLong(3, now);
                    ps.executeUpdate();
                }
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.SEVERE, "마지막 출발 월드 저장 실패", ex);
        }
    }

    private ReturnPoint getLastOriginLocation(UUID playerId) {
        String worldName = lastOriginCache.get(playerId);
        if (worldName == null) {
            try {
                worldName = database.query(conn -> {
                    try (PreparedStatement ps = conn.prepareStatement(
                            "SELECT world FROM roycore_portal_last_origin WHERE player_uuid = ?"
                    )) {
                        ps.setString(1, playerId.toString());
                        try (ResultSet rs = ps.executeQuery()) {
                            return rs.next() ? rs.getString("world") : null;
                        }
                    }
                });
            } catch (SQLException ex) {
                plugin.getLogger().log(Level.SEVERE, "마지막 출발 월드 조회 실패", ex);
                return null;
            }
            if (worldName == null) {
                return null;
            }
            lastOriginCache.put(playerId, worldName);
        }
        return getReturnPoint(playerId, worldName);
    }

    private ReturnPoint getReturnPoint(UUID playerId, String worldName) {
        Map<String, ReturnPoint> cachedWorlds = returnCache.get(playerId);
        if (cachedWorlds != null) {
            ReturnPoint cached = cachedWorlds.get(worldName);
            if (cached != null) {
                return cached;
            }
        }
        try {
            ReturnPoint loaded = database.query(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT x, y, z, yaw, pitch FROM roycore_portal_returns WHERE player_uuid = ? AND world = ?"
                )) {
                    ps.setString(1, playerId.toString());
                    ps.setString(2, worldName);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) {
                            return null;
                        }
                        return new ReturnPoint(
                                worldName,
                                rs.getDouble("x"),
                                rs.getDouble("y"),
                                rs.getDouble("z"),
                                rs.getFloat("yaw"),
                                rs.getFloat("pitch")
                        );
                    }
                }
            });
            if (loaded != null) {
                returnCache.computeIfAbsent(playerId, key -> new ConcurrentHashMap<>()).put(worldName, loaded);
            }
            return loaded;
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.SEVERE, "복귀 좌표 조회 실패", ex);
            return null;
        }
    }

    // ------------------------------------------------------------------
    // Orphan entity cleanup
    // ------------------------------------------------------------------

    /** Removes every temporary portal entity (Display / Interaction) in loaded chunks carrying our PDC tag. */
    public void cleanupOrphanDisplays() {
        for (World world : Bukkit.getWorlds()) {
            for (Chunk chunk : world.getLoadedChunks()) {
                for (Entity entity : chunk.getEntities()) {
                    if (entity.getPersistentDataContainer().has(plugin.getKeys().portalDisplay(), PersistentDataType.STRING)) {
                        try {
                            entity.remove();
                        } catch (RuntimeException ignored) {
                            // 이미 제거된 엔티티
                        }
                    }
                }
            }
        }
    }

    public void handleChunkLoad(Chunk chunk) {
        if (chunk == null) {
            return;
        }
        // 청크가 다시 로드될 때 PDC 태그가 붙은 고아 포탈 엔티티를 정리하고,
        // 살아 있는 마을 포탈이 이 청크에 있으면 연출을 다시 생성합니다.
        // (연출 생성 직후 뒤늦게 도착한 ChunkLoadEvent가 방금 만든 연출을 지우지 않도록
        //  추적 중인 엔티티는 TownPortalService가 걸러냅니다)
        townPortalService.handleChunkLoad(chunk);
    }

    public void handleChunkUnload(Chunk chunk) {
        townPortalService.handleChunkUnload(chunk);
    }
}
