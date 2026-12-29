package com.roy.royrpg.ego;

import com.roy.royrpg.RoyRPGPlugin;
import com.roy.royrpg.config.RpgConfig;
import com.roy.royrpg.db.RoyRpgDatabase;
import com.roy.royrpg.util.Msg;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;

/**
 * 0.10.0 Haven 고정 무적 대장장이 NPC + 별도 강화 모루 (외부 플러그인 Citizens 미사용).
 * 0.10.2: NPC 우클릭 500ms 재오픈 디바운스 + [NPC-DEBUG] 1줄 진단 로그.
 *
 * <ul>
 *   <li><b>대장장이 NPC</b>: {@code /royrpg ego setnpc} — OP가 서 있는 위치에 등록·소환(무적·무음·AI OFF·중력 OFF).
 *       우클릭 시 제작(재료 5개 → 에고 검) · 파편 교환(파편 5개 → 각성석 1개) GUI를 엽니다.
 *       {@code /royrpg ego removenpc}로 제거. 좌표는 {@code royrpg_ego_objects} 테이블에 저장됩니다.</li>
 *   <li><b>강화 모루</b>: {@code /royrpg ego setanvil} — OP가 바라보는 모루(ANVIL/CHIPPED_ANVIL/DAMAGED_ANVIL) 블록 등록.
 *       우클릭 시 바닐라 모루 대신 에고 강화 전용 GUI를 엽니다. {@code /royrpg ego removeanvil}로 해제.</li>
 * </ul>
 */
public final class EgoNpcService implements Listener {
    public static final String ID_NPC = "npc";
    public static final String ID_ANVIL = "anvil";

    /** 0.10.2: 같은 플레이어가 500ms 안에 다시 우클릭(또는 호버 이벤트)해도 GUI는 한 번만 엽니다. */
    public static final long REOPEN_DEBOUNCE_MS = 500L;

    /** 0.10.3: Shift 없이 우클릭했을 때 보여 주는 액션바 힌트의 플레이어별 쿨다운(1.5초). */
    public static final long SNEAK_HINT_COOLDOWN_MS = 1500L;

    /** 0.10.2: 마지막 오픈 시각이 이보다 오래된 항목은 다음 호출 때 정리합니다. */
    private static final long LAST_OPEN_RETENTION_MS = 10_000L;

    private final RoyRPGPlugin plugin;
    private final EgoService ego;
    private final EgoNpcGui npcGui;
    private final EgoAnvilGui anvilGui;

    private boolean npcSet;
    private String npcWorld;
    private double npcX;
    private double npcY;
    private double npcZ;
    private float npcYaw;
    private UUID npcEntityUuid;

    private boolean anvilSet;
    private String anvilWorld;
    private int anvilX;
    private int anvilY;
    private int anvilZ;

    private BukkitTask ensureTask;
    /** 0.10.2: 플레이어별 마지막 GUI 오픈 시각(ms) — 500ms 디바운스용 인메모리 맵. */
    private final Map<UUID, Long> lastOpenMs = new ConcurrentHashMap<>();
    /** 0.10.3: 플레이어별 마지막 'Shift + 우클릭' 힌트 시각(ms) — 힌트 도배 방지 쿨다운. */
    private final Map<UUID, Long> lastHintMs = new ConcurrentHashMap<>();

    public EgoNpcService(RoyRPGPlugin plugin, EgoService ego, EgoNpcGui npcGui, EgoAnvilGui anvilGui) {
        this.plugin = plugin;
        this.ego = ego;
        this.npcGui = npcGui;
        this.anvilGui = anvilGui;
    }

    private RpgConfig cfg() {
        return plugin.rpgConfig();
    }

    /** 0.10.3: config.yml {@code ego.npc.require-sneak} (기본 true — 키가 없어도 true로 동작). */
    public boolean requireSneak() {
        return cfg().egoNpcRequireSneak();
    }

    // ------------------------------------------------------------------
    // 로드 · 주기 점검
    // ------------------------------------------------------------------

    public void load() {
        RoyRpgDatabase.EgoObjectRow npcRow = plugin.database().loadEgoObject(ID_NPC);
        if (npcRow != null) {
            npcSet = true;
            npcWorld = npcRow.world();
            npcX = npcRow.x();
            npcY = npcRow.y();
            npcZ = npcRow.z();
            npcYaw = npcRow.yaw();
        }
        RoyRpgDatabase.EgoObjectRow anvilRow = plugin.database().loadEgoObject(ID_ANVIL);
        if (anvilRow != null) {
            anvilSet = true;
            anvilWorld = anvilRow.world();
            anvilX = (int) Math.floor(anvilRow.x());
            anvilY = (int) Math.floor(anvilRow.y());
            anvilZ = (int) Math.floor(anvilRow.z());
        }
    }

    public void start() {
        // 기동 시 월드/청크가 준비된 뒤 NPC를 확인하고, 이후 5초마다 사라졌으면 다시 세웁니다.
        Bukkit.getScheduler().runTaskLater(plugin, this::ensureNpc, 20L);
        ensureTask = Bukkit.getScheduler().runTaskTimer(plugin, this::ensureNpc, 100L, 100L);
    }

    public void stop() {
        if (ensureTask != null) {
            ensureTask.cancel();
            ensureTask = null;
        }
    }

    // ------------------------------------------------------------------
    // 좌표 조회
    // ------------------------------------------------------------------

    public boolean hasNpc() {
        return npcSet;
    }

    public boolean hasAnvil() {
        return anvilSet;
    }

    public Location npcLocation() {
        if (!npcSet || npcWorld == null) {
            return null;
        }
        World world = Bukkit.getWorld(npcWorld);
        return world == null ? null : new Location(world, npcX, npcY, npcZ, npcYaw, 0f);
    }

    public Location anvilLocation() {
        if (!anvilSet || anvilWorld == null) {
            return null;
        }
        World world = Bukkit.getWorld(anvilWorld);
        return world == null ? null : new Location(world, anvilX, anvilY, anvilZ);
    }

    public UUID npcEntityUuid() {
        return npcEntityUuid;
    }

    // ------------------------------------------------------------------
    // 대장장이 NPC
    // ------------------------------------------------------------------

    public boolean isEgoNpc(Entity entity) {
        if (entity == null) {
            return false;
        }
        try {
            return entity.getPersistentDataContainer().has(EgoItemFactory.PDC_EGO_NPC, PersistentDataType.STRING);
        } catch (RuntimeException ex) {
            return false;
        }
    }

    /** 등록된 위치에 NPC를 보장합니다 (없으면 소환, 있으면 UUID 기억). */
    public void ensureNpc() {
        if (!cfg().egoEnabled() || !cfg().egoNpcEnabled() || !npcSet) {
            return;
        }
        Location loc = npcLocation();
        if (loc == null || loc.getWorld() == null) {
            return;
        }
        World world = loc.getWorld();
        if (!world.isChunkLoaded(loc.getBlockX() >> 4, loc.getBlockZ() >> 4)) {
            return; // 청크가 로드되면 엔티티도 함께 복원됩니다
        }
        for (Entity nearby : world.getNearbyEntities(loc, 3.0, 4.0, 3.0)) {
            if (isEgoNpc(nearby)) {
                npcEntityUuid = nearby.getUniqueId();
                return;
            }
        }
        spawnNpc(loc);
    }

    private void spawnNpc(Location loc) {
        EntityType type;
        try {
            type = EntityType.valueOf(cfg().egoNpcType() == null ? "VILLAGER"
                    : cfg().egoNpcType().trim().toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            type = EntityType.VILLAGER;
        }
        if (!type.isAlive() || !type.isSpawnable()) {
            type = EntityType.VILLAGER;
        }
        Entity spawned = loc.getWorld().spawnEntity(loc, type);
        if (!(spawned instanceof LivingEntity living)) {
            spawned.remove();
            plugin.getLogger().warning("대장장이 NPC 타입이 LivingEntity가 아니어서 소환을 취소했습니다: " + type);
            return;
        }
        try {
            living.setInvulnerable(true);
            living.setSilent(true);
            living.setPersistent(true);
            living.setGravity(false);
            living.setCollidable(false);
            living.customName(Msg.parse(cfg().egoNpcName(), Map.of()));
            living.setCustomNameVisible(true);
            if (living instanceof Mob mob) {
                mob.setAI(false);
                mob.setAware(false);
                mob.setRemoveWhenFarAway(false);
            }
            if (living instanceof Villager villager) {
                try {
                    villager.setVillagerType(Villager.Type.PLAINS);
                    villager.setProfession(Villager.Profession.TOOLSMITH);
                } catch (RuntimeException ignored) {
                    // 직업/타입 지정 실패는 NPC 동작에 영향 없음
                }
            }
            living.getPersistentDataContainer().set(EgoItemFactory.PDC_EGO_NPC, PersistentDataType.STRING, "npc");
            living.setRotation(loc.getYaw(), loc.getPitch());
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("대장장이 NPC 설정 중 오류: " + ex.getMessage());
        }
        npcEntityUuid = spawned.getUniqueId();
        plugin.getLogger().info("대장장이 NPC를 소환했습니다: " + loc.getWorld().getName() + " "
                + loc.getBlockX() + ", " + loc.getBlockY() + ", " + loc.getBlockZ());
    }

    private void removeNpcEntity() {
        if (npcEntityUuid != null) {
            Entity entity = Bukkit.getEntity(npcEntityUuid);
            if (entity != null && isEgoNpc(entity)) {
                entity.remove();
            }
            npcEntityUuid = null;
        }
        Location loc = npcLocation();
        if (loc != null && loc.getWorld() != null) {
            World world = loc.getWorld();
            if (world.isChunkLoaded(loc.getBlockX() >> 4, loc.getBlockZ() >> 4)) {
                for (Entity nearby : world.getNearbyEntities(loc, 4.0, 5.0, 4.0)) {
                    if (isEgoNpc(nearby)) {
                        nearby.remove();
                    }
                }
            }
        }
        // 다른 위치에 남은 태그 NPC가 있으면 전 월드에서 정리
        for (World world : Bukkit.getWorlds()) {
            for (Entity entity : world.getEntities()) {
                if (isEgoNpc(entity)) {
                    entity.remove();
                }
            }
        }
    }

    /** OP가 서 있는 위치에 대장장이 NPC를 등록·소환합니다. */
    public Location setNpc(Player op) {
        Location loc = op.getLocation().clone();
        World world = loc.getWorld();
        if (world == null) {
            return null;
        }
        removeNpcEntity();
        npcSet = true;
        npcWorld = world.getName();
        npcX = loc.getX();
        npcY = loc.getY();
        npcZ = loc.getZ();
        npcYaw = loc.getYaw();
        plugin.database().saveEgoObject(ID_NPC, npcWorld, npcX, npcY, npcZ, npcYaw);
        Location pending = npcLocation();
        if (pending != null && pending.getWorld() != null
                && pending.getWorld().isChunkLoaded(pending.getBlockX() >> 4, pending.getBlockZ() >> 4)) {
            spawnNpc(pending);
        }
        return loc;
    }

    public boolean removeNpc() {
        boolean had = npcSet;
        removeNpcEntity();
        npcSet = false;
        npcWorld = null;
        plugin.database().deleteEgoObject(ID_NPC);
        return had;
    }

    // ------------------------------------------------------------------
    // 강화 모루
    // ------------------------------------------------------------------

    public boolean isEgoAnvil(Block block) {
        if (block == null || !anvilSet || anvilWorld == null) {
            return false;
        }
        World world = block.getWorld();
        return world != null && anvilWorld.equals(world.getName())
                && block.getX() == anvilX && block.getY() == anvilY && block.getZ() == anvilZ;
    }

    /** 모루 블록 좌표를 강화 모루로 등록합니다 (ANVIL/CHIPPED_ANVIL/DAMAGED_ANVIL만 허용). */
    public boolean registerAnvil(Location blockLocation) {
        if (blockLocation == null || blockLocation.getWorld() == null) {
            return false;
        }
        World world = blockLocation.getWorld();
        if (!world.isChunkLoaded(blockLocation.getBlockX() >> 4, blockLocation.getBlockZ() >> 4)) {
            return false;
        }
        Block block = blockLocation.getBlock();
        Material type = block.getType();
        if (type != Material.ANVIL && type != Material.CHIPPED_ANVIL && type != Material.DAMAGED_ANVIL
                && !Tag.ANVIL.isTagged(type)) {
            return false;
        }
        anvilSet = true;
        anvilWorld = world.getName();
        anvilX = block.getX();
        anvilY = block.getY();
        anvilZ = block.getZ();
        plugin.database().saveEgoObject(ID_ANVIL, anvilWorld, anvilX, anvilY, anvilZ, 0f);
        return true;
    }

    /** OP가 바라보는 모루 블록을 강화 모루로 등록합니다. */
    public Location setAnvil(Player op) {
        if (op == null) {
            return null;
        }
        Block target = op.getTargetBlockExact(6);
        if (target == null || !registerAnvil(target.getLocation())) {
            return null;
        }
        return target.getLocation();
    }

    public boolean removeAnvil() {
        boolean had = anvilSet;
        anvilSet = false;
        anvilWorld = null;
        plugin.database().deleteEgoObject(ID_ANVIL);
        return had;
    }

    // ------------------------------------------------------------------
    // 리스너 — NPC 우클릭 · 모루 우클릭
    // ------------------------------------------------------------------

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onInteractEntity(PlayerInteractEntityEvent event) {
        Entity entity = event.getRightClicked();
        if (entity == null || !isEgoNpc(entity)) {
            return;
        }
        event.setCancelled(true);
        Player player = event.getPlayer();
        if (player == null) {
            return;
        }
        // 0.10.2: 오프핸드 우클릭은 무시(로그 skipped=offhand).
        if (event.getHand() != EquipmentSlot.HAND) {
            debugNpcInteract(event, player, entity, "offhand");
            return;
        }
        // 0.10.3: require-sneak=true면 Shift(웅크리기) 없이는 열지 않습니다. (호버 오픈 방지)
        if (requireSneak() && !player.isSneaking()) {
            debugNpcInteract(event, player, entity, "no_sneak");
            sendSneakHint(player);
            return;
        }
        // 0.10.2: 500ms 재오픈 디바운스 — 커서만 대거나 연속 우클릭할 때 GUI가 여러 번 열리지 않게 합니다.
        long now = System.currentTimeMillis();
        pruneLastOpen(now);
        Long last = lastOpenMs.get(player.getUniqueId());
        if (last != null && now - last < REOPEN_DEBOUNCE_MS) {
            debugNpcInteract(event, player, entity, "cooldown");
            return;
        }
        lastOpenMs.put(player.getUniqueId(), now);
        debugNpcInteract(event, player, entity, "ok");
        npcGui.open(player);
    }

    /** 0.10.3: 'Shift + 우클릭으로 열기' 액션바 힌트 — 플레이어별 1.5초 쿨다운으로 도배를 막습니다. */
    private void sendSneakHint(Player player) {
        long now = System.currentTimeMillis();
        pruneLastOpen(now);
        UUID id = player.getUniqueId();
        Long last = lastHintMs.get(id);
        if (last != null && now - last < SNEAK_HINT_COOLDOWN_MS) {
            return;
        }
        lastHintMs.put(id, now);
        String template = cfg().getString("messages.ego-npc-sneak-hint",
                "<yellow>Shift + 우클릭</yellow> <gray>으로 대장장이를 엽니다</gray>");
        try {
            Component hint = Msg.parse(template, Map.of());
            player.sendActionBar(hint);
        } catch (RuntimeException ignored) {
            // 액션바 전송 실패는 상호작용을 막지 않음
        }
    }

    /** 0.10.2: 호버 오픈 제보 진단용 1줄 콘솔 로그. config {@code debug.npc-interact-log}로 끌 수 있습니다(기본 ON). */
    private void debugNpcInteract(PlayerInteractEntityEvent event, Player player, Entity entity, String skipped) {
        if (!cfg().getBoolean("debug.npc-interact-log", true)) {
            return;
        }
        Location loc = entity.getLocation();
        ItemStack mainHand = player.getInventory() == null ? null : player.getInventory().getItemInMainHand();
        Material held = mainHand == null ? Material.AIR : mainHand.getType();
        plugin.getLogger().info(String.format(java.util.Locale.ROOT,
                "[NPC-DEBUG] ego event=%s player=%s hand=%s sneak=%s held=%s entity=%s loc=%.2f,%.2f,%.2f skipped=%s",
                event.getClass().getSimpleName(), player.getName(), event.getHand(), player.isSneaking(), held,
                entity.getUniqueId(), loc.getX(), loc.getY(), loc.getZ(), skipped));
    }

    /** 오래된 디바운스·힌트 기록을 정리합니다 (연결 종료를 놓친 플레이어의 메모리 누수 방지). */
    private void pruneLastOpen(long now) {
        if (!lastOpenMs.isEmpty()) {
            lastOpenMs.entrySet().removeIf(entry -> now - entry.getValue() >= LAST_OPEN_RETENTION_MS);
        }
        if (!lastHintMs.isEmpty()) {
            lastHintMs.entrySet().removeIf(entry -> now - entry.getValue() >= LAST_OPEN_RETENTION_MS);
        }
    }

    /** 0.10.2: 연결 종료 시 디바운스 기록 정리. */
    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        if (event.getPlayer() != null) {
            lastOpenMs.remove(event.getPlayer().getUniqueId());
            lastHintMs.remove(event.getPlayer().getUniqueId());
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onNpcDamage(EntityDamageEvent event) {
        if (isEgoNpc(event.getEntity())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onAnvilInteract(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        Block block = event.getClickedBlock();
        if (block == null || !isEgoAnvil(block)) {
            return;
        }
        if (!cfg().egoAnvilEnabled()) {
            return;
        }
        // 바닐라 모루 GUI를 막고 에고 강화 전용 GUI를 엽니다.
        event.setCancelled(true);
        if (event.getHand() != null && event.getHand() != EquipmentSlot.HAND) {
            return;
        }
        Player player = event.getPlayer();
        if (player == null) {
            return;
        }
        anvilGui.open(player);
    }
}
