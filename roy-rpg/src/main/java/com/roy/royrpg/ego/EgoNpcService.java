package com.roy.royrpg.ego;

import com.roy.royrpg.RoyRPGPlugin;
import com.roy.royrpg.config.RpgConfig;
import com.roy.royrpg.db.RoyRpgDatabase;
import com.roy.royrpg.util.Msg;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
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
 * 0.10.0 → 0.12.2 Haven 대장장이 NPC + 강화 모루 + 대장장이 블록 (외부 플러그인 Citizens 미사용).
 *
 * <ul>
 *   <li><b>대장장이 NPC</b>: {@code /royrpg ego setnpc} — OP가 서 있는 위치에 등록·소환(무적·무음·AI OFF·중력 OFF).
 *       <b>0.12.2: 호버·우클릭해도 창을 열지 않고 예쁘게 서 있기만 합니다.</b>
 *       이름은 {@code /royrpg ego setnpcname <이름>} (MiniMessage/색상 코드 · 공백 포함 · DB 영구 저장).</li>
 *   <li><b>대장장이 블록</b>: {@code /royrpg ego setblock} — OP가 바라보는 블록(6칸 이내 · <b>종류 제한 없음</b>)을 등록.
 *       등록된 블록을 <b>그냥 우클릭(Shift 불필요)</b>하면 바닐라 블록 동작을 취소하고 대장장이 GUI를 엽니다.
 *       {@code /royrpg ego removeblock} · {@code /royrpg ego blockinfo}. 좌표는 {@code royrpg_ego_objects(id='block')}.</li>
 *   <li><b>강화 모루</b>: {@code /royrpg ego setanvil} — OP가 바라보는 모루(ANVIL/CHIPPED_ANVIL/DAMAGED_ANVIL) 블록 등록.
 *       우클릭 시 바닐라 모루 대신 에고 강화 전용 GUI를 엽니다. {@code /royrpg ego removeanvil}로 해제.</li>
 * </ul>
 */
public final class EgoNpcService implements Listener {
    public static final String ID_NPC = "npc";
    public static final String ID_ANVIL = "anvil";
    /** 0.12.2: 대장장이 블록(아무 블록 우클릭으로 대장장이 창 열기) 좌표 행 ID. */
    public static final String ID_BLOCK = "block";
    /** 0.12.2: 대장장이 NPC 이름 커스텀 저장 키 (royrpg_ego_settings). */
    public static final String SETTING_NPC_NAME = "npc_name";

    /** 0.10.2: 같은 플레이어가 500ms 안에 다시 우클릭해도 처리(로그)는 한 번만 합니다. */
    public static final long REOPEN_DEBOUNCE_MS = 500L;

    /** 0.10.2: 마지막 기록이 이보다 오래된 항목은 다음 호출 때 정리합니다. */
    private static final long LAST_OPEN_RETENTION_MS = 10_000L;

    /** setblock 등록 가능 거리(블록 거리). */
    public static final int SETBLOCK_RANGE = 6;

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
    /** 0.12.2: 커스텀 NPC 이름 원문(MiniMessage 또는 & 색상 코드). null이면 config 기본 이름. */
    private String npcNameRaw;

    private boolean anvilSet;
    private String anvilWorld;
    private int anvilX;
    private int anvilY;
    private int anvilZ;

    /** 0.12.2: 대장장이 블록 (아무 블록). */
    private boolean blockSet;
    private String blockWorld;
    private int blockX;
    private int blockY;
    private int blockZ;

    private BukkitTask ensureTask;
    /** 플레이어별 마지막 진단 로그 시각(ms) — 500ms 디바운스용 인메모리 맵. */
    private final Map<UUID, Long> lastOpenMs = new java.util.concurrent.ConcurrentHashMap<>();

    public EgoNpcService(RoyRPGPlugin plugin, EgoService ego, EgoNpcGui npcGui, EgoAnvilGui anvilGui) {
        this.plugin = plugin;
        this.ego = ego;
        this.npcGui = npcGui;
        this.anvilGui = anvilGui;
    }

    private RpgConfig cfg() {
        return plugin.rpgConfig();
    }

    /** 0.10.3 호환 getter — 0.12.2부터 NPC 클릭 오픈이 없어 더는 쓰지 않습니다. */
    public boolean requireSneak() {
        return false;
    }

    // ------------------------------------------------------------------
    // 로드 · 주기 점검
    // ------------------------------------------------------------------

    public void load() {
        RoyRpgDatabase.EgoObjectRow npcRow = plugin.database().loadEgoObject(ID_NPC);
        npcSet = npcRow != null;
        if (npcRow != null) {
            npcWorld = npcRow.world();
            npcX = npcRow.x();
            npcY = npcRow.y();
            npcZ = npcRow.z();
            npcYaw = npcRow.yaw();
        }
        RoyRpgDatabase.EgoObjectRow anvilRow = plugin.database().loadEgoObject(ID_ANVIL);
        anvilSet = anvilRow != null;
        if (anvilRow != null) {
            anvilWorld = anvilRow.world();
            anvilX = (int) Math.floor(anvilRow.x());
            anvilY = (int) Math.floor(anvilRow.y());
            anvilZ = (int) Math.floor(anvilRow.z());
        }
        RoyRpgDatabase.EgoObjectRow blockRow = plugin.database().loadEgoObject(ID_BLOCK);
        blockSet = blockRow != null;
        if (blockRow != null) {
            blockWorld = blockRow.world();
            blockX = (int) Math.floor(blockRow.x());
            blockY = (int) Math.floor(blockRow.y());
            blockZ = (int) Math.floor(blockRow.z());
        }
        npcNameRaw = plugin.database().loadEgoSetting(SETTING_NPC_NAME);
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

    public boolean hasBlock() {
        return blockSet;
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

    public Location blockLocation() {
        if (!blockSet || blockWorld == null) {
            return null;
        }
        World world = Bukkit.getWorld(blockWorld);
        return world == null ? null : new Location(world, blockX, blockY, blockZ);
    }

    public UUID npcEntityUuid() {
        return npcEntityUuid;
    }

    // ------------------------------------------------------------------
    // 대장장이 NPC 이름 (0.12.2)
    // ------------------------------------------------------------------

    /** 설정된 이름 원문 (DB → 없으면 config {@code ego.npc.name}). */
    public String npcNameRaw() {
        if (npcNameRaw != null && !npcNameRaw.isBlank()) {
            return npcNameRaw;
        }
        return cfg().egoNpcName();
    }

    /** NPC 이름 Component — MiniMessage 문법과 {@code &}/{@code §} 색상 코드를 모두 지원합니다. */
    public static Component parseNpcName(String raw) {
        String text = raw == null ? "" : raw.trim();
        if (text.isEmpty()) {
            return Component.empty();
        }
        // & 색상 코드(예: &6대장장이 · &#FFAA00) 또는 § 코드가 있으면 레거시로 해석
        if (text.indexOf('§') >= 0 || text.matches("(?s).*&[0-9a-fk-orA-FK-OR].*")) {
            String legacy = text.replace('§', '&');
            try {
                return LegacyComponentSerializer.legacyAmpersand().deserialize(legacy);
            } catch (RuntimeException ignored) {
                // 실패하면 그대로 텍스트
            }
        }
        try {
            return Msg.parse(text, Map.of());
        } catch (RuntimeException ex) {
            return Component.text(text);
        }
    }

    /** NPC 이름을 저장하고 살아 있는 NPC에 즉시 반영합니다. */
    public boolean setNpcName(String raw) {
        if (raw == null || raw.isBlank()) {
            return false;
        }
        String trimmed = raw.trim();
        npcNameRaw = trimmed;
        plugin.database().saveEgoSetting(SETTING_NPC_NAME, trimmed);
        applyNameToExistingNpc();
        return true;
    }

    /** 커스텀 이름을 지우고 config 기본 이름으로 되돌립니다. */
    public void resetNpcName() {
        npcNameRaw = null;
        plugin.database().deleteEgoSetting(SETTING_NPC_NAME);
        applyNameToExistingNpc();
    }

    private void applyNameToExistingNpc() {
        Location loc = npcLocation();
        if (loc == null || loc.getWorld() == null || !npcSet) {
            return;
        }
        Entity existing = findNpcEntity(loc);
        if (existing instanceof LivingEntity living) {
            applyNpcName(living);
        }
    }

    private Entity findNpcEntity(Location loc) {
        World world = loc.getWorld();
        if (world == null) {
            return null;
        }
        if (npcEntityUuid != null) {
            Entity byId = Bukkit.getEntity(npcEntityUuid);
            if (byId != null && isEgoNpc(byId)) {
                return byId;
            }
        }
        if (!world.isChunkLoaded(loc.getBlockX() >> 4, loc.getBlockZ() >> 4)) {
            return null;
        }
        for (Entity nearby : world.getNearbyEntities(loc, 3.0, 4.0, 3.0)) {
            if (isEgoNpc(nearby)) {
                npcEntityUuid = nearby.getUniqueId();
                return nearby;
            }
        }
        return null;
    }

    private void applyNpcName(LivingEntity living) {
        try {
            living.customName(parseNpcName(npcNameRaw()));
            living.setCustomNameVisible(true);
        } catch (RuntimeException ignored) {
            // 이름 적용 실패는 NPC 동작에 영향 없음
        }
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

    /** 등록된 위치에 NPC를 보장합니다 (없으면 소환, 있으면 UUID 기억 + 이름 동기화). */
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
                if (nearby instanceof LivingEntity living) {
                    applyNpcName(living);
                }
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
            applyNpcName(living);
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
    // 대장장이 블록 (0.12.2 — 종류 제한 없는 아무 블록 · 등록 블록 그냥 우클릭으로 창 열기)
    // ------------------------------------------------------------------

    public boolean isEgoBlock(Block block) {
        if (block == null || !blockSet || blockWorld == null) {
            return false;
        }
        World world = block.getWorld();
        return world != null && blockWorld.equals(world.getName())
                && block.getX() == blockX && block.getY() == blockY && block.getZ() == blockZ;
    }

    /** OP가 바라보는 블록(6칸 이내 · 종류 제한 없음)을 대장장이 블록으로 등록합니다. */
    public Location setBlock(Player op) {
        if (op == null) {
            return null;
        }
        Block target = op.getTargetBlockExact(SETBLOCK_RANGE);
        if (target == null || target.getType().isAir()) {
            return null;
        }
        Location loc = target.getLocation();
        World world = loc.getWorld();
        if (world == null) {
            return null;
        }
        blockSet = true;
        blockWorld = world.getName();
        blockX = target.getX();
        blockY = target.getY();
        blockZ = target.getZ();
        plugin.database().saveEgoObject(ID_BLOCK, blockWorld, blockX, blockY, blockZ, 0f);
        return loc;
    }

    public boolean removeBlock() {
        boolean had = blockSet;
        blockSet = false;
        blockWorld = null;
        plugin.database().deleteEgoObject(ID_BLOCK);
        return had;
    }

    /** 등록된 블록 정보 (없으면 null). 반환: [위치, 블록 종류]. */
    public String[] blockInfo() {
        Location loc = blockLocation();
        if (loc == null || loc.getWorld() == null) {
            return null;
        }
        Material type = loc.getBlock().getType();
        return new String[]{loc.getWorld().getName() + " " + loc.getBlockX() + ", " + loc.getBlockY() + ", " + loc.getBlockZ(),
                type == null ? "?" : type.name()};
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
    // 리스너 — NPC(장식 전용) · 대장장이 블록 우클릭 · 강화 모루 우클릭
    // ------------------------------------------------------------------

    /**
     * 0.12.2: 대장장이 NPC는 호버·우클릭해도 창을 열지 않고 예쁘게 서 있기만 합니다.
     * (주민 거래 창 등 바닐라 상호작용만 막고, 별도 안내도 보내지 않습니다)
     */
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
        if (event.getHand() == EquipmentSlot.HAND) {
            debugNpcInteract(event, player, entity, "passive");
        }
    }

    /** 0.10.2: 진단용 1줄 콘솔 로그. config {@code debug.npc-interact-log}로 끌 수 있습니다(기본 ON). */
    private void debugNpcInteract(PlayerInteractEntityEvent event, Player player, Entity entity, String skipped) {
        if (!cfg().getBoolean("debug.npc-interact-log", true)) {
            return;
        }
        long now = System.currentTimeMillis();
        lastOpenMs.entrySet().removeIf(entry -> now - entry.getValue() >= LAST_OPEN_RETENTION_MS);
        Long last = lastOpenMs.get(player.getUniqueId());
        if (last != null && now - last < REOPEN_DEBOUNCE_MS) {
            return;
        }
        lastOpenMs.put(player.getUniqueId(), now);
        Location loc = entity.getLocation();
        ItemStack mainHand = player.getInventory() == null ? null : player.getInventory().getItemInMainHand();
        Material held = mainHand == null ? Material.AIR : mainHand.getType();
        plugin.getLogger().info(String.format(java.util.Locale.ROOT,
                "[NPC-DEBUG] ego event=%s player=%s hand=%s sneak=%s held=%s entity=%s loc=%.2f,%.2f,%.2f skipped=%s",
                event.getClass().getSimpleName(), player.getName(), event.getHand(), player.isSneaking(), held,
                entity.getUniqueId(), loc.getX(), loc.getY(), loc.getZ(), skipped));
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        if (event.getPlayer() != null) {
            lastOpenMs.remove(event.getPlayer().getUniqueId());
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onNpcDamage(EntityDamageEvent event) {
        if (isEgoNpc(event.getEntity())) {
            event.setCancelled(true);
        }
    }

    /** 0.12.2: 등록된 대장장이 블록은 그냥 우클릭(Shift 불필요)하면 바닐라 동작을 취소하고 대장장이 창을 엽니다. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onBlockInteract(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        Block block = event.getClickedBlock();
        if (block == null || !isEgoBlock(block) || !cfg().egoBlockEnabled()) {
            return;
        }
        // 블록 자체의 바닐라 동작(상자 열기·독서대·모루·문 등)을 취소하고 대장장이 GUI를 엽니다.
        event.setCancelled(true);
        event.setUseInteractedBlock(org.bukkit.event.Event.Result.DENY);
        event.setUseItemInHand(org.bukkit.event.Event.Result.DENY);
        if (event.getHand() != null && event.getHand() != EquipmentSlot.HAND) {
            return;
        }
        Player player = event.getPlayer();
        if (player == null) {
            return;
        }
        npcGui.open(player);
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
        if (isEgoBlock(block)) {
            return; // 같은 블록이 대장장이 블록으로도 등록되면 블록 우클릭이 우선합니다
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
