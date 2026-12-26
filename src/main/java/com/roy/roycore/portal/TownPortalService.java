package com.roy.roycore.portal;

import com.roy.roycore.RoyCorePlugin;
import com.roy.roycore.util.Text;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

/**
 * Diablo-style bidirectional town portals.
 *
 * <p>Each player can keep ONE active pair (field end at their location, town end on an
 * auto-assigned circular slot around the town spot). Both ends are purely visual (Display
 * entities + Interaction hitbox + particles) - no world blocks are placed or broken.
 * ANY player can walk into (~trigger-radius) or right-click either end to travel to the
 * paired end. Pairs expire after {@code portal.town-portal.duration-seconds} (default 180s).</p>
 */
public final class TownPortalService {
    /** Immutable snapshot of the portal visual settings read from config.yml. */
    public record VisualSettings(
            boolean enabled,
            Material blockMaterial,
            Material itemMaterial,
            float blockScaleWidth,
            float blockScaleHeight,
            float blockScaleDepth,
            float blockHeightOffset,
            float itemScale,
            float itemHeightOffset,
            float textHeightOffset,
            float interactionWidth,
            float interactionHeight
    ) {
    }

    /** One active town portal pair. */
    public static final class Pair {
        private final String id;
        private final UUID ownerId;
        private final String ownerName;
        private final Location fieldAnchor;
        private final Location townAnchor;
        private final int slotIndex;
        private final long createdAt;
        private final long expiresAt;
        private boolean fieldArmedForOwner;
        private TownPortalVisual fieldVisual;
        private TownPortalVisual townVisual;

        private Pair(String id, UUID ownerId, String ownerName, Location fieldAnchor, Location townAnchor,
                     int slotIndex, long createdAt, long expiresAt, boolean fieldArmedForOwner) {
            this.id = id;
            this.ownerId = ownerId;
            this.ownerName = ownerName;
            this.fieldAnchor = fieldAnchor;
            this.townAnchor = townAnchor;
            this.slotIndex = slotIndex;
            this.createdAt = createdAt;
            this.expiresAt = expiresAt;
            this.fieldArmedForOwner = fieldArmedForOwner;
        }

        public String id() {
            return id;
        }

        public UUID ownerId() {
            return ownerId;
        }

        public String ownerName() {
            return ownerName;
        }

        public Location fieldAnchor() {
            return fieldAnchor.clone();
        }

        public Location townAnchor() {
            return townAnchor.clone();
        }

        public int slotIndex() {
            return slotIndex;
        }

        public long createdAt() {
            return createdAt;
        }

        public long expiresAt() {
            return expiresAt;
        }

        public long remainingMillis() {
            return Math.max(0L, expiresAt - System.currentTimeMillis());
        }
    }

    private final RoyCorePlugin plugin;
    private final PortalService portalService;
    private final PortalItemFactory itemFactory;

    private final Map<UUID, Pair> byOwner = new LinkedHashMap<>();
    private final Map<String, Pair> byId = new LinkedHashMap<>();
    private final Map<Integer, String> slotToPair = new HashMap<>();
    private final Map<UUID, Long> reentryUntil = new ConcurrentHashMap<>();
    private final Map<UUID, Long> noticeThrottle = new ConcurrentHashMap<>();
    /** Active plugin chunk tickets per chunk key ("world:cx:cz") so both portal ends stay loaded. */
    private final Map<String, Integer> chunkTickets = new HashMap<>();

    // settings
    private long durationMillis = 180_000L;
    private long reentryMillis = 2_000L;
    private double triggerRadius = 1.0D;
    private double innerRingRadius = 3.5D;
    private int innerSlots = 8;
    private double outerRingRadius = 6.0D;
    private int outerSlots = 12;
    private String labelFormat = "<gradient:#a855f7:#7f5af0><bold>{owner}의 포탈</bold></gradient>";
    private String labelTimerFormat = "<gray>남은 시간 <yellow>{time}</yellow></gray>";
    private boolean showTimer = true;

    private VisualSettings visualSettings = new VisualSettings(
            true, Material.END_PORTAL, Material.ENDER_EYE,
            1.0F, 1.8F, 0.35F, 1.0F,
            0.32F, 2.15F, 2.75F,
            1.4F, 2.2F
    );
    private boolean particlesEnabled = true;
    private int particleIntervalTicks = 4;
    private double particleRadius = 0.9D;
    private double particleHeight = 2.0D;
    private int particleCount = 4;
    private List<Particle> particleTypes = List.of(Particle.PORTAL, Particle.END_ROD);

    public TownPortalService(RoyCorePlugin plugin, PortalService portalService, PortalItemFactory itemFactory) {
        this.plugin = plugin;
        this.portalService = portalService;
        this.itemFactory = itemFactory;
    }

    // ------------------------------------------------------------------
    // Settings / lifecycle
    // ------------------------------------------------------------------

    public void readSettings() {
        var cfg = plugin.configManager();
        durationMillis = Math.max(5, cfg.getInt("portal.town-portal.duration-seconds", 180)) * 1000L;
        reentryMillis = Math.max(0, cfg.getInt("portal.town-portal.reentry-cooldown-seconds", 2)) * 1000L;
        triggerRadius = Math.max(0.4D, Math.min(4.0D, cfg.getDouble("portal.town-portal.trigger-radius", 1.0D)));
        innerRingRadius = Math.max(1.5D, Math.min(32.0D, cfg.getDouble("portal.town-portal.slots.inner-ring-radius", 3.5D)));
        innerSlots = Math.max(1, Math.min(32, cfg.getInt("portal.town-portal.slots.inner-slots", 8)));
        outerRingRadius = Math.max(innerRingRadius + 1.0D, Math.min(48.0D, cfg.getDouble("portal.town-portal.slots.outer-ring-radius", 6.0D)));
        outerSlots = Math.max(1, Math.min(48, cfg.getInt("portal.town-portal.slots.outer-slots", 12)));
        labelFormat = cfg.getString("portal.town-portal.label", labelFormat);
        labelTimerFormat = cfg.getString("portal.town-portal.label-timer", labelTimerFormat);
        showTimer = cfg.getBoolean("portal.town-portal.show-timer", true);

        Material blockMat = cfg.getMaterial("portal.visuals.block-material", Material.END_PORTAL);
        if (!blockMat.isBlock() || blockMat.isAir()) {
            plugin.getLogger().warning("portal.visuals.block-material이 블록이 아니어서 END_PORTAL로 대체합니다: " + blockMat);
            blockMat = Material.END_PORTAL;
        }
        Material itemMat = cfg.getMaterial("portal.visuals.item-material", Material.ENDER_EYE);
        if (!itemMat.isItem() || itemMat.isAir()) {
            plugin.getLogger().warning("portal.visuals.item-material이 아이템이 아니어서 ENDER_EYE로 대체합니다: " + itemMat);
            itemMat = Material.ENDER_EYE;
        }
        visualSettings = new VisualSettings(
                cfg.getBoolean("portal.visuals.enabled", true),
                blockMat,
                itemMat,
                clamp((float) cfg.getDouble("portal.visuals.block-scale-width", 1.0D), 0.05F, 4.0F),
                clamp((float) cfg.getDouble("portal.visuals.block-scale-height", 1.8D), 0.05F, 6.0F),
                clamp((float) cfg.getDouble("portal.visuals.block-scale-depth", 0.35D), 0.02F, 4.0F),
                clamp((float) cfg.getDouble("portal.visuals.block-height-offset", 1.0D), -2.0F, 5.0F),
                clamp((float) cfg.getDouble("portal.visuals.item-scale", 0.32D), 0.05F, 4.0F),
                clamp((float) cfg.getDouble("portal.visuals.item-height-offset", 2.15D), -2.0F, 6.0F),
                clamp((float) cfg.getDouble("portal.visuals.text-height-offset", 2.75D), -2.0F, 8.0F),
                clamp((float) cfg.getDouble("portal.visuals.interaction-width", 1.4D), 0.2F, 6.0F),
                clamp((float) cfg.getDouble("portal.visuals.interaction-height", 2.2D), 0.2F, 6.0F)
        );

        particlesEnabled = cfg.getBoolean("portal.visuals.particles.enabled", true);
        particleIntervalTicks = Math.max(2, Math.min(100, cfg.getInt("portal.visuals.particles.interval-ticks", 4)));
        particleRadius = Math.max(0.1D, Math.min(6.0D, cfg.getDouble("portal.visuals.particles.radius", 0.9D)));
        particleHeight = Math.max(0.2D, Math.min(8.0D, cfg.getDouble("portal.visuals.particles.height", 2.0D)));
        particleCount = Math.max(1, Math.min(30, cfg.getInt("portal.visuals.particles.count", 4)));
        List<Particle> parsed = new ArrayList<>();
        for (String name : cfg.getStringList("portal.visuals.particles.types")) {
            try {
                parsed.add(Particle.valueOf(name.trim().toUpperCase(Locale.ROOT)));
            } catch (IllegalArgumentException ex) {
                plugin.getLogger().warning("알 수 없는 파티클 이름을 건너뜁니다: " + name);
            }
        }
        if (parsed.isEmpty()) {
            parsed = List.of(Particle.PORTAL, Particle.END_ROD);
        }
        particleTypes = List.copyOf(parsed);
    }

    public VisualSettings visualSettings() {
        return visualSettings;
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }

    public void reloadSettings() {
        closeAll("reload");
        readSettings();
    }

    public void shutdown() {
        closeAll("shutdown");
        reentryUntil.clear();
        noticeThrottle.clear();
        chunkTickets.clear();
    }

    // ------------------------------------------------------------------
    // Queries
    // ------------------------------------------------------------------

    public int activeCount() {
        return byId.size();
    }

    public Collection<Pair> activePairs() {
        return new ArrayList<>(byId.values());
    }

    public boolean hasActivePair(UUID ownerId) {
        return ownerId != null && byOwner.containsKey(ownerId);
    }

    public void onPlayerQuit(Player player) {
        if (player == null) {
            return;
        }
        reentryUntil.remove(player.getUniqueId());
        noticeThrottle.remove(player.getUniqueId());
    }

    // ------------------------------------------------------------------
    // Open / close
    // ------------------------------------------------------------------

    /** Opens (or replaces) the player's town portal pair. Sends all feedback messages. */
    public boolean open(Player player) {
        if (player == null) {
            return false;
        }
        var cfg = plugin.configManager();
        if (!player.hasPermission("roycore.portal.use")) {
            cfg.send(player, "no-permission", Map.of());
            return false;
        }
        long combatRemaining = portalService.combatTracker().remainingSeconds(player.getUniqueId());
        if (combatRemaining > 0) {
            cfg.send(player, "portal-combat-blocked", Map.of("seconds", String.valueOf(combatRemaining)));
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 1.0F, 0.8F);
            return false;
        }
        Location center = portalService.getTownSpot();
        if (center == null) {
            center = portalService.getDestination();
        }
        if (center == null || center.getWorld() == null) {
            cfg.send(player, "townportal-no-center", Map.of());
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 1.0F, 0.8F);
            return false;
        }
        Location fieldAnchor = findFieldAnchor(player);
        if (fieldAnchor == null) {
            cfg.send(player, "townportal-open-failed", Map.of());
            return false;
        }

        Pair previous = byOwner.get(player.getUniqueId());
        String previousId = previous == null ? null : previous.id();
        int totalSlots = innerSlots + outerSlots;
        int chosenSlot = -1;
        Location chosenTownAnchor = null;
        boolean sawSafeButClose = false;
        for (int i = 0; i < totalSlots; i++) {
            String occupant = slotToPair.get(i);
            if (occupant != null && !occupant.equals(previousId)) {
                continue;
            }
            Location candidate = i < innerSlots
                    ? resolveAnchor(center, innerRingRadius, i, innerSlots)
                    : resolveAnchor(center, outerRingRadius, i - innerSlots, outerSlots);
            if (candidate == null) {
                continue;
            }
            if (sameWorldTooClose(fieldAnchor, candidate)) {
                sawSafeButClose = true;
                continue;
            }
            chosenSlot = i;
            chosenTownAnchor = candidate;
            break;
        }
        if (chosenTownAnchor == null) {
            cfg.send(player, sawSafeButClose ? "townportal-too-close" : "townportal-no-slots", Map.of());
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 1.0F, 0.8F);
            return false;
        }

        if (previous != null) {
            closePair(previous, "replaced");
        }

        // 포탈이 유지되는 동안 양쪽 끝 청크를 로드 상태로 유지해 연출이 사라지지 않게 합니다.
        acquireChunkTicket(fieldAnchor);
        acquireChunkTicket(chosenTownAnchor);
        // 마을 끝 청크를 미리 로드해 두어야 Display 엔티티가 바로 보입니다.
        chosenTownAnchor.getChunk();

        long now = System.currentTimeMillis();
        String id = UUID.randomUUID().toString();
        boolean fieldArmed = !isInTrigger(player.getLocation(), fieldAnchor);
        Pair pair = new Pair(id, player.getUniqueId(), player.getName(), fieldAnchor, chosenTownAnchor,
                chosenSlot, now, now + durationMillis, fieldArmed);
        byId.put(id, pair);
        byOwner.put(player.getUniqueId(), pair);
        slotToPair.put(chosenSlot, id);
        ensureVisuals(pair);

        if (itemFactory.townPortalConsumeOnUse() && player.getGameMode() != GameMode.CREATIVE) {
            consumeTownPortalInHand(player);
        }

        cfg.send(player, "townportal-opened", Map.of(
                "duration", String.valueOf(durationMillis / 1000L),
                "x", String.valueOf(chosenTownAnchor.getBlockX()),
                "y", String.valueOf(chosenTownAnchor.getBlockY()),
                "z", String.valueOf(chosenTownAnchor.getBlockZ())
        ));
        player.playSound(player.getLocation(), Sound.BLOCK_END_PORTAL_SPAWN, 0.8F, 1.2F);
        return true;
    }

    private void consumeTownPortalInHand(Player player) {
        ItemStack hand = player.getInventory().getItemInMainHand();
        if (!itemFactory.isTownPortal(hand)) {
            return;
        }
        int next = hand.getAmount() - 1;
        if (next <= 0) {
            player.getInventory().setItemInMainHand(new ItemStack(Material.AIR));
        } else {
            ItemStack copy = hand.clone();
            copy.setAmount(next);
            player.getInventory().setItemInMainHand(copy);
        }
    }

    public void closePair(Pair pair, String reason) {
        if (pair == null) {
            return;
        }
        if (byId.remove(pair.id()) == null) {
            return;
        }
        if (byOwner.get(pair.ownerId()) == pair) {
            byOwner.remove(pair.ownerId());
        }
        slotToPair.remove(pair.slotIndex(), pair.id());
        removeVisual(pair.fieldVisual);
        pair.fieldVisual = null;
        removeVisual(pair.townVisual);
        pair.townVisual = null;
        releaseChunkTicket(pair.fieldAnchor());
        releaseChunkTicket(pair.townAnchor());

        if ("expired".equals(reason) || "replaced".equals(reason)) {
            Player owner = Bukkit.getPlayer(pair.ownerId());
            if (owner != null && owner.isOnline()) {
                if ("expired".equals(reason)) {
                    plugin.configManager().send(owner, "townportal-expired", Map.of("owner", pair.ownerName()));
                    owner.playSound(owner.getLocation(), Sound.BLOCK_PORTAL_TRAVEL, 0.5F, 1.4F);
                } else {
                    plugin.configManager().send(owner, "townportal-replaced", Map.of());
                }
            }
        }
    }

    public int closeAll(String reason) {
        int count = 0;
        for (Pair pair : List.copyOf(byId.values())) {
            closePair(pair, reason);
            count++;
        }
        return count;
    }

    private void removeVisual(TownPortalVisual visual) {
        if (visual != null) {
            visual.remove();
        }
    }

    private void acquireChunkTicket(Location anchor) {
        if (anchor == null || anchor.getWorld() == null) {
            return;
        }
        World world = anchor.getWorld();
        int cx = anchor.getBlockX() >> 4;
        int cz = anchor.getBlockZ() >> 4;
        String key = world.getName() + ":" + cx + ":" + cz;
        int count = chunkTickets.getOrDefault(key, 0);
        if (count == 0) {
            world.addPluginChunkTicket(cx, cz, plugin);
        }
        chunkTickets.put(key, count + 1);
    }

    private void releaseChunkTicket(Location anchor) {
        if (anchor == null || anchor.getWorld() == null) {
            return;
        }
        World world = anchor.getWorld();
        int cx = anchor.getBlockX() >> 4;
        int cz = anchor.getBlockZ() >> 4;
        String key = world.getName() + ":" + cx + ":" + cz;
        Integer count = chunkTickets.get(key);
        if (count == null) {
            return;
        }
        if (count <= 1) {
            chunkTickets.remove(key);
            world.removePluginChunkTicket(cx, cz, plugin);
        } else {
            chunkTickets.put(key, count - 1);
        }
    }

    // ------------------------------------------------------------------
    // Trigger / click / teleport
    // ------------------------------------------------------------------

    /** Right-click on a portal display/interaction entity. Returns true when handled. */
    public boolean handleClick(Player player, Entity entity) {
        if (player == null || entity == null) {
            return false;
        }
        String pairId = entity.getPersistentDataContainer().get(plugin.getKeys().portalDisplay(), PersistentDataType.STRING);
        if (pairId == null) {
            return false;
        }
        Pair pair = byId.get(pairId);
        if (pair == null) {
            return false;
        }
        String end = entity.getPersistentDataContainer().get(plugin.getKeys().portalEnd(), PersistentDataType.STRING);
        boolean fromField;
        if ("field".equals(end)) {
            fromField = true;
        } else if ("town".equals(end)) {
            fromField = false;
        } else {
            fromField = sameBlockColumn(entity.getLocation(), pair.fieldAnchor());
        }
        usePortal(player, pair, fromField, true);
        return true;
    }

    private void checkWalkInTriggers(long now) {
        if (byId.isEmpty()) {
            return;
        }
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (!player.hasPermission("roycore.portal.use")) {
                continue;
            }
            Long until = reentryUntil.get(player.getUniqueId());
            if (until != null && now < until) {
                continue;
            }
            Location loc = player.getLocation();
            for (Pair pair : List.copyOf(byId.values())) {
                boolean atField = isInTrigger(loc, pair.fieldAnchor());
                boolean atTown = !atField && isInTrigger(loc, pair.townAnchor());
                if (!atField && !atTown) {
                    // 주인이 현장 포탈 밖으로 나오면 그때부터 현장 끝이 무장됩니다.
                    if (!pair.fieldArmedForOwner && player.getUniqueId().equals(pair.ownerId())) {
                        pair.fieldArmedForOwner = true;
                    }
                    continue;
                }
                if (atField && player.getUniqueId().equals(pair.ownerId()) && !pair.fieldArmedForOwner) {
                    continue;
                }
                usePortal(player, pair, atField, false);
                break;
            }
        }
    }

    private boolean usePortal(Player player, Pair pair, boolean fromFieldEnd, boolean clicked) {
        long now = System.currentTimeMillis();
        Long until = reentryUntil.get(player.getUniqueId());
        if (until != null && now < until) {
            if (clicked) {
                long seconds = Math.max(1L, (until - now + 999L) / 1000L);
                plugin.configManager().send(player, "townportal-reentry", Map.of("seconds", String.valueOf(seconds)));
            }
            return false;
        }
        long combatRemaining = portalService.combatTracker().remainingSeconds(player.getUniqueId());
        if (combatRemaining > 0) {
            if (clicked || throttleAllows(player.getUniqueId(), 2500L)) {
                plugin.configManager().send(player, "portal-combat-blocked", Map.of("seconds", String.valueOf(combatRemaining)));
                player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 1.0F, 0.8F);
            }
            return false;
        }
        Location targetAnchor = fromFieldEnd ? pair.townAnchor() : pair.fieldAnchor();
        Location arrival = findArrival(targetAnchor, player.getLocation().getYaw(), player.getLocation().getPitch());
        if (arrival == null || arrival.getWorld() == null) {
            plugin.configManager().send(player, "portal-teleport-failed", Map.of());
            return false;
        }
        player.setFallDistance(0.0F);
        if (!player.teleport(arrival, PlayerTeleportEvent.TeleportCause.PLUGIN)) {
            plugin.configManager().send(player, "portal-teleport-failed", Map.of());
            return false;
        }
        reentryUntil.put(player.getUniqueId(), now + reentryMillis);
        portalService.spawnTeleportBurst(player.getLocation());
        player.playSound(player.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 1.0F, 1.15F);
        if (fromFieldEnd) {
            plugin.configManager().send(player, "townportal-teleported-town", Map.of("owner", pair.ownerName()));
        } else {
            plugin.configManager().send(player, "townportal-teleported-field", Map.of("owner", pair.ownerName()));
        }
        return true;
    }

    /** Throttled limit notice (pickup). */
    public void notifyLimit(Player player) {
        if (player == null) {
            return;
        }
        if (!throttleAllows(player.getUniqueId(), 2500L)) {
            return;
        }
        player.sendActionBar(plugin.configManager().rawMsg("townportal-limit", Map.of()));
        player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.8F, 0.8F);
    }

    private boolean throttleAllows(UUID playerId, long windowMillis) {
        long now = System.currentTimeMillis();
        Long until = noticeThrottle.get(playerId);
        if (until != null && now < until) {
            return false;
        }
        noticeThrottle.put(playerId, now + windowMillis);
        return true;
    }

    // ------------------------------------------------------------------
    // Tick (called from PortalService every 2 ticks)
    // ------------------------------------------------------------------

    public void tick(long step) {
        long now = System.currentTimeMillis();
        for (Pair pair : List.copyOf(byId.values())) {
            if (now >= pair.expiresAt()) {
                closePair(pair, "expired");
            }
        }
        if (byId.isEmpty()) {
            return;
        }
        boolean updateLabel = (step % 10L) == 0L; // 2틱 * 10 = 1초
        for (Pair pair : List.copyOf(byId.values())) {
            long remaining = Math.max(0L, pair.expiresAt() - now);
            Component label = updateLabel ? buildLabel(pair, remaining) : null;
            if (pair.fieldVisual != null) {
                pair.fieldVisual.tick(step, label);
            }
            if (pair.townVisual != null) {
                pair.townVisual.tick(step, label);
            }
        }
        if (particlesEnabled && step % Math.max(1, particleIntervalTicks / 2) == 0L) {
            spawnParticles(step);
        }
        checkWalkInTriggers(now);
    }

    private Component buildLabel(Pair pair, long remainingMillis) {
        Map<String, String> placeholders = Map.of(
                "owner", pair.ownerName(),
                "time", formatTime(remainingMillis)
        );
        Component name = Text.parse(labelFormat, placeholders);
        if (!showTimer) {
            return name;
        }
        return name.append(Component.newline()).append(Text.parse(labelTimerFormat, placeholders));
    }

    private static String formatTime(long millis) {
        long totalSeconds = Math.max(0L, millis / 1000L);
        return String.format(Locale.ROOT, "%d:%02d", totalSeconds / 60L, totalSeconds % 60L);
    }

    private void spawnParticles(long step) {
        for (Pair pair : byId.values()) {
            spawnEndParticles(pair.fieldAnchor(), step);
            spawnEndParticles(pair.townAnchor(), step);
        }
    }

    private void spawnEndParticles(Location anchor, long step) {
        if (anchor == null || anchor.getWorld() == null) {
            return;
        }
        World world = anchor.getWorld();
        int chunkX = anchor.getBlockX() >> 4;
        int chunkZ = anchor.getBlockZ() >> 4;
        if (!world.isChunkLoaded(chunkX, chunkZ) || world.getPlayersSeeingChunk(chunkX, chunkZ).isEmpty()) {
            return;
        }
        for (int i = 0; i < particleCount; i++) {
            double progress = ((step * 0.07D) + (i / (double) particleCount)) % 1.0D;
            double angle = (step * 0.22D) + (i * (Math.PI * 2.0D / particleCount));
            double radius = particleRadius * (0.55D + 0.45D * Math.sin(Math.PI * progress));
            double x = anchor.getX() + Math.cos(angle) * radius;
            double y = anchor.getY() + 0.15D + particleHeight * progress;
            double z = anchor.getZ() + Math.sin(angle) * radius;
            Particle particle = particleTypes.get((int) ((step + i) % particleTypes.size()));
            double speed = particle == Particle.PORTAL ? 0.02D : 0.0D;
            world.spawnParticle(particle, new Location(world, x, y, z), 1, 0.0D, 0.0D, 0.0D, speed);
        }
    }

    // ------------------------------------------------------------------
    // Chunk lifecycle
    // ------------------------------------------------------------------

    public void handleChunkLoad(Chunk chunk) {
        if (chunk == null) {
            return;
        }
        // 1) 현재 활성 포탈 연출이 소유한 엔티티 ID (이 청크에 방금 새로 만든 연출도 포함)
        java.util.Set<UUID> tracked = new java.util.HashSet<>();
        for (Pair pair : byId.values()) {
            if (pair.fieldVisual != null) {
                tracked.addAll(pair.fieldVisual.entityIds());
            }
            if (pair.townVisual != null) {
                tracked.addAll(pair.townVisual.entityIds());
            }
        }
        // 2) 이 청크의 PDC 태그 엔티티 중 추적되지 않는 '고아'만 제거합니다.
        //    (ChunkLoadEvent가 연출 생성 뒤에 늦게 도착해도 방금 만든 연출을 지우지 않음)
        for (Entity entity : chunk.getEntities()) {
            if (entity.getPersistentDataContainer().has(plugin.getKeys().portalDisplay(), PersistentDataType.STRING)
                    && !tracked.contains(entity.getUniqueId())) {
                try {
                    entity.remove();
                } catch (RuntimeException ignored) {
                    // 이미 제거된 엔티티
                }
            }
        }
        // 3) 이 청크에 끝이 있는 활성 포탈은 연출이 없거나 사라졌으면 다시 생성합니다.
        for (Pair pair : List.copyOf(byId.values())) {
            if (isAnchorInChunk(pair.fieldAnchor(), chunk)) {
                if (pair.fieldVisual == null || !pair.fieldVisual.isAlive()) {
                    if (pair.fieldVisual != null) {
                        pair.fieldVisual.remove();
                    }
                    pair.fieldVisual = spawnVisual(pair, "field", pair.fieldAnchor());
                }
            }
            if (isAnchorInChunk(pair.townAnchor(), chunk)) {
                if (pair.townVisual == null || !pair.townVisual.isAlive()) {
                    if (pair.townVisual != null) {
                        pair.townVisual.remove();
                    }
                    pair.townVisual = spawnVisual(pair, "town", pair.townAnchor());
                }
            }
        }
    }

    public void handleChunkUnload(Chunk chunk) {
        if (chunk == null) {
            return;
        }
        // Paper 26.3에서는 ChunkUnloadEvent 시점에 chunk.getEntities()가 비어 있을 수 있어
        // 추적 중인 Display 엔티티 참조로 직접 제거합니다.
        for (Pair pair : List.copyOf(byId.values())) {
            if (pair.fieldVisual != null && isAnchorInChunk(pair.fieldAnchor(), chunk)) {
                pair.fieldVisual.remove();
                pair.fieldVisual = null;
            }
            if (pair.townVisual != null && isAnchorInChunk(pair.townAnchor(), chunk)) {
                pair.townVisual.remove();
                pair.townVisual = null;
            }
        }
    }

    private static boolean isAnchorInChunk(Location anchor, Chunk chunk) {
        return anchor != null
                && anchor.getWorld() == chunk.getWorld()
                && (anchor.getBlockX() >> 4) == chunk.getX()
                && (anchor.getBlockZ() >> 4) == chunk.getZ();
    }

    // ------------------------------------------------------------------
    // Visuals
    // ------------------------------------------------------------------

    private void ensureVisuals(Pair pair) {
        if (pair.fieldVisual == null) {
            pair.fieldVisual = spawnVisual(pair, "field", pair.fieldAnchor());
        }
        if (pair.townVisual == null) {
            pair.townVisual = spawnVisual(pair, "town", pair.townAnchor());
        }
    }

    private TownPortalVisual spawnVisual(Pair pair, String end, Location anchor) {
        if (anchor == null || anchor.getWorld() == null) {
            return null;
        }
        World world = anchor.getWorld();
        if (!world.isChunkLoaded(anchor.getBlockX() >> 4, anchor.getBlockZ() >> 4)) {
            return null;
        }
        long remaining = Math.max(0L, pair.expiresAt() - System.currentTimeMillis());
        return TownPortalVisual.spawn(plugin, pair.id(), end, anchor, visualSettings, buildLabel(pair, remaining));
    }

    // ------------------------------------------------------------------
    // Anchor / slot / arrival geometry
    // ------------------------------------------------------------------

    private Location findFieldAnchor(Player player) {
        Location loc = player.getLocation();
        World world = loc.getWorld();
        if (world == null) {
            return null;
        }
        int baseY = loc.getBlockY();
        double yaw = Math.toRadians(loc.getYaw());
        double dirX = -Math.sin(yaw);
        double dirZ = Math.cos(yaw);
        // 앞 1칸 → 내 칸 → 뒤 1칸 순서로 안전한 공기 자리를 찾습니다. (블록은 절대 건드리지 않음)
        int[][] steps = {{1}, {0}, {-1}};
        Location fallback = null;
        for (int[] step : steps) {
            int bx = (int) Math.floor(loc.getX() + dirX * step[0]);
            int bz = (int) Math.floor(loc.getZ() + dirZ * step[0]);
            Block feet = world.getBlockAt(bx, baseY, bz);
            Block head = world.getBlockAt(bx, baseY + 1, bz);
            Block below = world.getBlockAt(bx, baseY - 1, bz);
            if (!isPassable(feet) || !isPassable(head)) {
                continue;
            }
            if (step[0] != 0 && !isStandable(below)) {
                continue;
            }
            Location candidate = new Location(world, bx + 0.5D, baseY, bz + 0.5D);
            if (fallback == null) {
                fallback = candidate;
            }
            double dx = candidate.getX() - loc.getX();
            double dz = candidate.getZ() - loc.getZ();
            double minDist = triggerRadius + 0.2D;
            if (dx * dx + dz * dz >= minDist * minDist) {
                return candidate;
            }
        }
        if (fallback != null) {
            return fallback;
        }
        return new Location(world, loc.getBlockX() + 0.5D, loc.getY(), loc.getBlockZ() + 0.5D);
    }

    /** Finds a safe standing spot on a circular slot around the town center, or null. */
    private Location resolveAnchor(Location center, double radius, int index, int count) {
        World world = center.getWorld();
        if (world == null) {
            return null;
        }
        double angle = (Math.PI * 2.0D * index) / Math.max(1, count);
        int bx = (int) Math.floor(center.getX() + Math.cos(angle) * radius);
        int bz = (int) Math.floor(center.getZ() + Math.sin(angle) * radius);
        int baseY = center.getBlockY();
        int maxDelta = 4;
        int minDelta = 10;
        for (int delta = 0; delta <= Math.max(maxDelta, minDelta); delta++) {
            if (delta <= maxDelta) {
                Location up = standingSpot(world, bx, baseY + delta, bz);
                if (up != null) {
                    return up;
                }
            }
            if (delta > 0 && delta <= minDelta) {
                Location down = standingSpot(world, bx, baseY - delta, bz);
                if (down != null) {
                    return down;
                }
            }
        }
        // 지면이 없어도(공중 마을 등) 중심 높이의 공기 칸이면 사용
        for (int delta = 0; delta <= maxDelta; delta++) {
            for (int sign : new int[]{0, 1, -1}) {
                int y = baseY + delta * sign;
                if (!inHeight(world, y)) {
                    continue;
                }
                if (isPassable(world.getBlockAt(bx, y, bz)) && isPassable(world.getBlockAt(bx, y + 1, bz))) {
                    return new Location(world, bx + 0.5D, y, bz + 0.5D);
                }
            }
        }
        return null;
    }

    private Location standingSpot(World world, int bx, int by, int bz) {
        if (!inHeight(world, by) || !inHeight(world, by + 1)) {
            return null;
        }
        Block feet = world.getBlockAt(bx, by, bz);
        Block head = world.getBlockAt(bx, by + 1, bz);
        Block below = world.getBlockAt(bx, by - 1, bz);
        if (isPassable(feet) && isPassable(head) && isStandable(below)) {
            return new Location(world, bx + 0.5D, by, bz + 0.5D);
        }
        return null;
    }

    /** Finds a standing spot ~2 blocks beside the anchor (outside trigger radius) for arrivals. */
    private Location findArrival(Location anchor, float yaw, float pitch) {
        if (anchor == null || anchor.getWorld() == null) {
            return null;
        }
        World world = anchor.getWorld();
        double offset = Math.max(triggerRadius + 0.6D, 1.6D);
        double diagonal = 0.7071D;
        double[][] dirs = {
                {1, 0}, {-1, 0}, {0, 1}, {0, -1},
                {diagonal, diagonal}, {-diagonal, diagonal}, {diagonal, -diagonal}, {-diagonal, -diagonal}
        };
        int baseY = anchor.getBlockY();
        for (double[] dir : dirs) {
            int bx = (int) Math.floor(anchor.getX() + dir[0] * offset);
            int bz = (int) Math.floor(anchor.getZ() + dir[1] * offset);
            double cx = bx + 0.5D;
            double cz = bz + 0.5D;
            double dx = cx - anchor.getX();
            double dz = cz - anchor.getZ();
            if (dx * dx + dz * dz <= triggerRadius * triggerRadius) {
                continue;
            }
            for (int delta = 0; delta <= 3; delta++) {
                Location up = standingSpot(world, bx, baseY + delta, bz);
                if (up != null) {
                    return new Location(world, up.getX(), up.getY(), up.getZ(), yaw, pitch);
                }
                if (delta > 0) {
                    Location down = standingSpot(world, bx, baseY - delta, bz);
                    if (down != null) {
                        return new Location(world, down.getX(), down.getY(), down.getZ(), yaw, pitch);
                    }
                }
            }
        }
        return new Location(world, anchor.getX(), anchor.getY(), anchor.getZ(), yaw, pitch);
    }

    private boolean isInTrigger(Location loc, Location anchor) {
        if (loc == null || anchor == null || loc.getWorld() != anchor.getWorld()) {
            return false;
        }
        double dx = loc.getX() - anchor.getX();
        double dz = loc.getZ() - anchor.getZ();
        double dy = loc.getY() - anchor.getY();
        return dx * dx + dz * dz < triggerRadius * triggerRadius && dy >= -1.0D && dy <= 2.0D;
    }

    private static boolean sameWorldTooClose(Location a, Location b) {
        if (a == null || b == null || a.getWorld() != b.getWorld()) {
            return false;
        }
        return a.distanceSquared(b) < 4.0D;
    }

    private static boolean sameBlockColumn(Location entityLoc, Location anchor) {
        if (entityLoc == null || anchor == null || entityLoc.getWorld() != anchor.getWorld()) {
            return false;
        }
        return Math.abs(entityLoc.getX() - anchor.getX()) < 1.5D && Math.abs(entityLoc.getZ() - anchor.getZ()) < 1.5D;
    }

    private static boolean inHeight(World world, int y) {
        return y > world.getMinHeight() && y < world.getMaxHeight() - 1;
    }

    private static boolean isPassable(Block block) {
        Material type = block.getType();
        if (type == Material.LAVA || type == Material.WATER || type == Material.FIRE || type == Material.SOUL_FIRE) {
            return false;
        }
        return block.isPassable();
    }

    private static boolean isStandable(Block block) {
        Material type = block.getType();
        if (type.isAir() || !type.isSolid()) {
            return false;
        }
        return type != Material.MAGMA_BLOCK && type != Material.CACTUS
                && type != Material.CAMPFIRE && type != Material.SOUL_CAMPFIRE
                && type != Material.POWDER_SNOW;
    }
}
