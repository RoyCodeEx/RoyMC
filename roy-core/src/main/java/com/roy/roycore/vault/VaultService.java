package com.roy.roycore.vault;

import com.roy.roycore.RoyCorePlugin;
import com.roy.roycore.util.Text;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * 1.6.0 공용 개인 금고 — 등록한 블록을 누가 우클릭하든 <b>본인 전용 54칸 가상 창고</b>가 열립니다.
 *
 * <p>엔더상자 방식: 블록은 "여는 문"일 뿐이고, 보관 내용은 플레이어 UUID별로
 * SQLite {@code roycore_vault_data}에 {@link ItemStack#serializeItemsAsBytes(ItemStack[])} /
 * {@link ItemStack#deserializeItemsFromBytes(byte[])}로 직렬화해 저장합니다.
 * 이 방식은 PDC·인챈트·커스텀 모델·강화 단계를 바이트 그대로 보존합니다.</p>
 *
 * <ul>
 *   <li>등록: {@code /roycore vault register} — OP가 바라보는 블록(6블록 이내)을 등록. 어떤 블록이든 가능.</li>
 *   <li>해제: {@code /roycore vault unregister} — 등록 해제 + 해당 위치의 {@code roycore:vault_display} 제거(보관 데이터는 유지).</li>
 *   <li>우클릭({@code RIGHT_CLICK_BLOCK} · 주손만): 등록된 블록이면 이벤트를 취소하고 본인 전용 54칸 창고를 엽니다.
 *       호버(커서만 올림)로는 {@code PlayerInteractEvent}가 오지 않으므로 오발이 0%입니다.</li>
 *   <li>저장: {@code InventoryCloseEvent}에서 즉시 DB 저장 · {@code onDisable} 시 열려 있는 금고 모두 저장 후 닫기.</li>
 *   <li>보호: {@code BlockBreakEvent} / {@code EntityExplodeEvent} / {@code BlockExplodeEvent}에서 등록 금고 보호.</li>
 *   <li>표시(1.6.0): 금고 블록 위 +1.35 높이에 {@code TextDisplay} 1개(PDC {@code roycore:vault_display} — 값은
 *       {@code world|x|y|z|MATERIAL}).</li>
 *   <li>표시(1.7.1): 금고 블록 <b>중앙</b>에 리소스팩 3D 모델 {@code roymc:personal_vault_01}을 띄우는
 *       {@code ItemDisplay} 1개({@code ItemDisplayTransform.FIXED} · 블록을 1.01배로 덮음 · PDC 값에 {@code |item}
 *       접미사). 금고 1곳당 TextDisplay 1개 + ItemDisplay 1개를 1쌍으로 관리합니다.</li>
 *   <li>정리: 기동 1초 뒤 + 5초마다 로드된 청크 기준으로 두 종류 모두 유령/중복을 정리합니다.
 *       다른 플러그인(GravesX 등)의 Display는 이 PDC 태그가 없으므로 절대 건드리지 않습니다.</li>
 * </ul>
 */
public final class VaultService implements Listener {
    /** 54칸 (더블 상자 크기). */
    public static final int VAULT_SIZE = 54;
    /** /roycore vault register|unregister 가 바라보는 최대 거리(블록). */
    public static final int TARGET_RANGE = 6;
    /** 기동 후 표시 점검 지연(틱) — 1초. */
    public static final long FIRST_CHECK_DELAY_TICKS = 20L;
    /** 주기 표시 점검 간격(틱) — 5초. */
    public static final long DISPLAY_CHECK_PERIOD_TICKS = 100L;
    /** 1.7.1: 개인 금고 3D 모델 item_model 키 (리소스팩 roymc:personal_vault_01). */
    public static final String ITEM_MODEL_KEY = "roymc:personal_vault_01";
    /** 1.7.1: 금고 3D 모델이 블록(1×1×1)을 덮는 최종 배율 — 약 1.01배. */
    public static final float ITEM_VISUAL_SCALE = 1.01F;
    /** 바닐라 block/block 모델 display.fixed.scale = 0.5 — FIXED 변환에서 모델 크기에 곱해집니다. */
    public static final float VANILLA_FIXED_SCALE = 0.5F;
    /** ItemDisplay transformation.scale — 0.5 × 2.02 = 1.01 (블록을 1.01배로 덮는 실제 크기). */
    public static final float ITEM_TRANSFORM_SCALE = ITEM_VISUAL_SCALE / VANILLA_FIXED_SCALE;
    /** PDC 값에서 TextDisplay와 ItemDisplay를 구분하는 접미사 (world|x|y|z|MATERIAL|item). */
    public static final String ITEM_TAG_MARKER = "item";

    public enum RegisterResult { SUCCESS, ALREADY, FAILED }

    public enum UnregisterResult { SUCCESS, NOT_REGISTERED, FAILED }

    /** 1.7.2: /roycore vault move 결과. */
    public enum MoveResult { SUCCESS, SOURCE_NOT_FOUND, DEST_NOT_BLOCK, DEST_NOT_VAULT_MATERIAL, ALREADY_VAULT, SAME_BLOCK, FAILED }

    /** 1.7.2: moveVault 결과 — 이전 금고(from)와 새 금고(to). */
    public record MoveOutcome(MoveResult result, VaultBlock from, VaultBlock to) {
    }

    /** cleardisplays 결과: 유령 제거 · 중복 제거 · 유지 개수. */
    public record ClearResult(int ghost, int duplicate, int kept) {
        public int removed() {
            return ghost + duplicate;
        }
    }

    /** 등록된 개인 금고 블록 1곳. */
    public record VaultBlock(String world, int x, int y, int z, String registeredBy, long registeredAt) {
        public String key() {
            return blockKey(world, x, y, z);
        }

        public String coords() {
            return world + " " + x + ", " + y + ", " + z;
        }
    }

    /** 개인 금고 창고 홀더 — 이 홀더가 붙은 인벤토리만 금고로 취급합니다. */
    public static final class VaultHolder implements InventoryHolder {
        private final UUID playerId;
        private final String playerName;
        private Inventory inventory;

        VaultHolder(UUID playerId, String playerName) {
            this.playerId = playerId;
            this.playerName = playerName;
        }

        public UUID playerId() {
            return playerId;
        }

        public String playerName() {
            return playerName;
        }

        void setInventory(Inventory inventory) {
            this.inventory = inventory;
        }

        @Override
        public Inventory getInventory() {
            return Objects.requireNonNull(inventory, "inventory");
        }
    }

    private final RoyCorePlugin plugin;
    /** 등록 금고 캐시: key(world|x|y|z) → VaultBlock. */
    private final Map<String, VaultBlock> vaults = new ConcurrentHashMap<>();
    /** 현재 열려 있는 금고: 플레이어 UUID → 홀더 (onDisable 강제 저장용). */
    private final Map<UUID, VaultHolder> openVaults = new ConcurrentHashMap<>();
    private BukkitTask displayTask;

    public VaultService(RoyCorePlugin plugin) {
        this.plugin = plugin;
    }

    // ------------------------------------------------------------------
    // 키 · 설정
    // ------------------------------------------------------------------

    public static String blockKey(String world, int x, int y, int z) {
        return world + "|" + x + "|" + y + "|" + z;
    }

    private static String tagValue(VaultBlock vb, String material) {
        return vb.world() + "|" + vb.x() + "|" + vb.y() + "|" + vb.z() + "|" + (material == null ? "" : material);
    }

    /** 1.7.1: ItemDisplay용 PDC 값 — 기존 5조각에 {@code |item} 접미사를 붙입니다. */
    static String itemTagValue(VaultBlock vb, String material) {
        return tagValue(vb, material) + "|" + ITEM_TAG_MARKER;
    }

    /** PDC 원문에서 재질 조각(5번째)을 읽습니다. {@code |item} 접미사가 있어도 재질만 떨어집니다. */
    private static String materialPart(String raw) {
        if (raw == null) {
            return "";
        }
        String[] parts = raw.split("\\|", 6);
        return parts.length >= 5 ? parts[4] : "";
    }

    private double displayHeight() {
        double value = plugin.configManager().getDouble("vault.display.height", 1.35);
        return Double.isFinite(value) && value > 0.0 ? Math.min(4.0, value) : 1.35;
    }

    private Component displayText() {
        String line1 = plugin.configManager().getString("vault.display.line1", "<gold><bold>✦ 개인 금고</bold></gold>");
        String line2 = plugin.configManager().getString("vault.display.line2", "<gray>우클릭 · 54칸 개인 보관함</gray>");
        return Text.parse(line1).append(Component.newline()).append(Text.parse(line2));
    }

    private Component inventoryTitle() {
        String title = plugin.configManager().getString("vault.inventory-title",
                "<dark_gray>✦</dark_gray> <gold><bold>개인 금고</bold></gold> <gray>· 54칸</gray>");
        return Text.parse(title);
    }

    // ------------------------------------------------------------------
    // 로드 · 시작 · 종료
    // ------------------------------------------------------------------

    /** DB에서 등록 금고 목록을 읽어 캐시에 올립니다. */
    public void load() {
        vaults.clear();
        try {
            plugin.getDatabaseManager().query(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT world, x, y, z, registered_by, registered_at FROM roycore_vault_blocks");
                     ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        VaultBlock vb = new VaultBlock(
                                rs.getString("world"),
                                rs.getInt("x"),
                                rs.getInt("y"),
                                rs.getInt("z"),
                                rs.getString("registered_by"),
                                rs.getLong("registered_at"));
                        vaults.put(vb.key(), vb);
                    }
                }
                return null;
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "개인 금고 등록 목록(roycore_vault_blocks) 불러오기 실패", ex);
        }
    }

    public void start() {
        Bukkit.getScheduler().runTaskLater(plugin, this::reconcileSafely, FIRST_CHECK_DELAY_TICKS);
        displayTask = Bukkit.getScheduler().runTaskTimer(plugin, this::reconcileSafely,
                DISPLAY_CHECK_PERIOD_TICKS, DISPLAY_CHECK_PERIOD_TICKS);
    }

    /** 플러그인 비활성화 시: 열려 있는 모든 금고를 저장하고 닫은 뒤 점검 작업을 취소합니다. */
    public void shutdown() {
        if (displayTask != null) {
            displayTask.cancel();
            displayTask = null;
        }
        saveAllAndClose();
    }

    // ------------------------------------------------------------------
    // 조회
    // ------------------------------------------------------------------

    public boolean isVault(Block block) {
        if (block == null) {
            return false;
        }
        World world = block.getWorld();
        return world != null && vaults.containsKey(blockKey(world.getName(), block.getX(), block.getY(), block.getZ()));
    }

    public VaultBlock vaultAt(Block block) {
        if (block == null || block.getWorld() == null) {
            return null;
        }
        return vaults.get(blockKey(block.getWorld().getName(), block.getX(), block.getY(), block.getZ()));
    }

    public Collection<VaultBlock> vaults() {
        return List.copyOf(vaults.values());
    }

    public int count() {
        return vaults.size();
    }

    // ------------------------------------------------------------------
    // 등록 · 해제
    // ------------------------------------------------------------------

    /** OP가 바라보는 블록을 개인 금고로 등록합니다 (어떤 블록이든 허용). */
    public RegisterResult register(Block block, String registeredBy) {
        if (block == null || block.getWorld() == null) {
            return RegisterResult.FAILED;
        }
        World world = block.getWorld();
        if (!world.isChunkLoaded(block.getX() >> 4, block.getZ() >> 4)) {
            return RegisterResult.FAILED;
        }
        String key = blockKey(world.getName(), block.getX(), block.getY(), block.getZ());
        if (vaults.containsKey(key)) {
            return RegisterResult.ALREADY;
        }
        String by = registeredBy == null || registeredBy.isBlank() ? "admin" : registeredBy;
        long now = System.currentTimeMillis();
        VaultBlock vb = new VaultBlock(world.getName(), block.getX(), block.getY(), block.getZ(), by, now);
        try {
            plugin.getDatabaseManager().execute(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO roycore_vault_blocks(world, x, y, z, registered_by, registered_at) VALUES(?, ?, ?, ?, ?, ?)")) {
                    ps.setString(1, vb.world());
                    ps.setInt(2, vb.x());
                    ps.setInt(3, vb.y());
                    ps.setInt(4, vb.z());
                    ps.setString(5, vb.registeredBy());
                    ps.setLong(6, vb.registeredAt());
                    ps.executeUpdate();
                }
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "개인 금고 등록 저장 실패: " + vb.coords(), ex);
            return RegisterResult.FAILED;
        }
        vaults.put(key, vb);
        // 같은 자리에 태그된 표시가 여러 개면 중복을 정리하고, 없으면 1개 소환합니다.
        reconcileVaultDisplays(vb, world);
        return RegisterResult.SUCCESS;
    }

    /** 등록된 개인 금고를 해제하고 해당 위치의 표시 엔티티를 제거합니다(보관 데이터는 유지). */
    public UnregisterResult unregister(Block block) {
        VaultBlock vb = vaultAt(block);
        if (vb == null) {
            return UnregisterResult.NOT_REGISTERED;
        }
        try {
            plugin.getDatabaseManager().execute(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "DELETE FROM roycore_vault_blocks WHERE world = ? AND x = ? AND y = ? AND z = ?")) {
                    ps.setString(1, vb.world());
                    ps.setInt(2, vb.x());
                    ps.setInt(3, vb.y());
                    ps.setInt(4, vb.z());
                    ps.executeUpdate();
                }
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "개인 금고 등록 해제 저장 실패: " + vb.coords(), ex);
            return UnregisterResult.FAILED;
        }
        vaults.remove(vb.key());
        removeDisplaysFor(vb.key());
        return UnregisterResult.SUCCESS;
    }

    /**
     * 1.7.2: 등록된 개인 금고를 새 위치로 이동합니다.
     *
     * <ul>
     *   <li>대상: 바라보는 {@link Material#REINFORCED_DEEPSLATE} 블록(6칸 이내)이면서 아직 금고로 등록되지 않은 곳.</li>
     *   <li>DB는 좌표(roycore_vault_blocks)만 옮기고
     *       플레이어 보관 데이터({@code roycore_vault_data})는 절대 건드리지 않습니다(100% 보존).</li>
     *   <li>기존 위치의 표시(ItemDisplay·TextDisplay)를 제거하고 새 위치에 1개씩 재생성합니다.</li>
     *   <li>기존 블록은 일반 {@code REINFORCED_DEEPSLATE}로 그대로 남습니다.</li>
     * </ul>
     */
    public MoveOutcome moveVault(VaultBlock source, Block destination) {
        if (source == null || !vaults.containsKey(source.key())) {
            return new MoveOutcome(MoveResult.SOURCE_NOT_FOUND, null, null);
        }
        if (destination == null || destination.getWorld() == null) {
            return new MoveOutcome(MoveResult.DEST_NOT_BLOCK, source, null);
        }
        World world = destination.getWorld();
        if (!world.isChunkLoaded(destination.getX() >> 4, destination.getZ() >> 4)) {
            return new MoveOutcome(MoveResult.DEST_NOT_BLOCK, source, null);
        }
        if (destination.getType() != Material.REINFORCED_DEEPSLATE) {
            return new MoveOutcome(MoveResult.DEST_NOT_VAULT_MATERIAL, source, null);
        }
        String destKey = blockKey(world.getName(), destination.getX(), destination.getY(), destination.getZ());
        if (destKey.equals(source.key())) {
            return new MoveOutcome(MoveResult.SAME_BLOCK, source, null);
        }
        if (vaults.containsKey(destKey)) {
            return new MoveOutcome(MoveResult.ALREADY_VAULT, source, null);
        }
        VaultBlock moved = new VaultBlock(world.getName(), destination.getX(), destination.getY(), destination.getZ(),
                source.registeredBy(), source.registeredAt());
        try {
            plugin.getDatabaseManager().transaction(conn -> {
                try (PreparedStatement del = conn.prepareStatement(
                        "DELETE FROM roycore_vault_blocks WHERE world = ? AND x = ? AND y = ? AND z = ?")) {
                    del.setString(1, source.world());
                    del.setInt(2, source.x());
                    del.setInt(3, source.y());
                    del.setInt(4, source.z());
                    del.executeUpdate();
                }
                try (PreparedStatement ins = conn.prepareStatement(
                        "INSERT INTO roycore_vault_blocks(world, x, y, z, registered_by, registered_at) VALUES(?, ?, ?, ?, ?, ?)")) {
                    ins.setString(1, moved.world());
                    ins.setInt(2, moved.x());
                    ins.setInt(3, moved.y());
                    ins.setInt(4, moved.z());
                    ins.setString(5, moved.registeredBy());
                    ins.setLong(6, moved.registeredAt());
                    ins.executeUpdate();
                }
                return null;
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "개인 금고 이동 저장 실패: " + source.coords() + " → " + moved.coords(), ex);
            return new MoveOutcome(MoveResult.FAILED, source, null);
        }
        vaults.remove(source.key());
        vaults.put(moved.key(), moved);
        // 기존 위치의 ItemDisplay·TextDisplay 제거 후 새 위치에 1개씩 재생성 (보관 데이터 roycore_vault_data는 그대로)
        removeDisplaysFor(source.key());
        reconcileVaultDisplays(moved, world);
        return new MoveOutcome(MoveResult.SUCCESS, source, moved);
    }

    // ------------------------------------------------------------------
    // 표시(TextDisplay + ItemDisplay) 관리
    // ------------------------------------------------------------------

    private Location displayLocation(VaultBlock vb, World world) {
        return new Location(world, vb.x() + 0.5, vb.y() + displayHeight(), vb.z() + 0.5);
    }

    /** 1.7.1: ItemDisplay는 금고 블록 중앙에 둡니다 (TextDisplay는 displayHeight 위). */
    private Location itemDisplayLocation(VaultBlock vb, World world) {
        return new Location(world, vb.x() + 0.5, vb.y() + 0.5, vb.z() + 0.5);
    }

    /** 이 엔티티가 RoyCore 개인 금고 표시인지 (roycore:vault_display PDC 태그 · TextDisplay/ItemDisplay 모두). 다른 플러그인 Display는 false. */
    public boolean isVaultDisplay(Entity entity) {
        if (!(entity instanceof TextDisplay) && !(entity instanceof ItemDisplay)) {
            return false;
        }
        try {
            return entity.getPersistentDataContainer().has(plugin.getKeys().vaultDisplay(), PersistentDataType.STRING);
        } catch (RuntimeException ex) {
            return false;
        }
    }

    /** 표시 PDC 값에서 대상 블록 key(world|x|y|z)를 읽습니다. 우리 태그가 아니면 null. */
    private String displayTargetKey(Entity entity) {
        if (!isVaultDisplay(entity)) {
            return null;
        }
        String raw = entity.getPersistentDataContainer().get(plugin.getKeys().vaultDisplay(), PersistentDataType.STRING);
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String[] parts = raw.split("\\|", 6);
        if (parts.length < 4) {
            return null;
        }
        try {
            int x = Integer.parseInt(parts[1]);
            int y = Integer.parseInt(parts[2]);
            int z = Integer.parseInt(parts[3]);
            return blockKey(parts[0], x, y, z);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private String displayMaterial(Entity entity) {
        return materialPart(entity.getPersistentDataContainer().get(plugin.getKeys().vaultDisplay(), PersistentDataType.STRING));
    }

    /** 해당 월드의 roycore:vault_display PDC 태그가 붙은 금고 표시(TextDisplay + ItemDisplay) 목록. */
    private List<Entity> taggedDisplays(World world) {
        List<Entity> list = new ArrayList<>();
        for (TextDisplay td : world.getEntitiesByClass(TextDisplay.class)) {
            if (isVaultDisplay(td)) {
                list.add(td);
            }
        }
        for (ItemDisplay id : world.getEntitiesByClass(ItemDisplay.class)) {
            if (isVaultDisplay(id)) {
                list.add(id);
            }
        }
        return list;
    }

    /** 표시가 가리키는 자리의 블록이 아직 표시에 기록된 재질과 같은지. (깨졌으면 false) */
    private boolean blockMatchesDisplay(Entity entity, VaultBlock vb) {
        World world = Bukkit.getWorld(vb.world());
        if (world == null || !world.isChunkLoaded(vb.x() >> 4, vb.z() >> 4)) {
            return true; // 청크가 내려가 있으면 판단 보류(유지)
        }
        Material actual = world.getBlockAt(vb.x(), vb.y(), vb.z()).getType();
        if (actual.isAir()) {
            return false;
        }
        String recorded = displayMaterial(entity);
        return recorded == null || recorded.isBlank() || recorded.equals(actual.name());
    }

    /** 금고 1곳 위(displayHeight)에 TextDisplay 1개(이름표)를 소환합니다. */
    public TextDisplay spawnDisplay(VaultBlock vb, World world) {
        Material material = world.getBlockAt(vb.x(), vb.y(), vb.z()).getType();
        Location loc = displayLocation(vb, world);
        return world.spawn(loc, TextDisplay.class, td -> {
            td.text(displayText());
            td.setBillboard(Display.Billboard.CENTER);
            td.setShadowed(true);
            td.setSeeThrough(false);
            td.setDefaultBackground(false);
            td.setBackgroundColor(Color.fromARGB(0x80, 0x00, 0x00, 0x00));
            td.setPersistent(true);
            td.getPersistentDataContainer().set(plugin.getKeys().vaultDisplay(), PersistentDataType.STRING,
                    tagValue(vb, material.name()));
        });
    }

    /**
     * 1.7.1: 금고 블록 중앙에 리소스팩 3D 모델({@code roymc:personal_vault_01}) ItemDisplay 1개를 소환합니다.
     *
     * <p>모델은 바닐라 {@code block/block}을 상속해 {@code display.fixed.scale = 0.5}를 갖기 때문에
     * 엔티티 변환 스케일은 {@link #ITEM_TRANSFORM_SCALE}(= 1.01 / 0.5 = 2.02)로 두어야
     * 실제 화면 크기가 블록의 {@link #ITEM_VISUAL_SCALE}(1.01배)가 됩니다.
     * 회전 0 · 이동 0 · 블록 중앙 정위치라 1×1 정육면체가 금고 블록을 빈틈없이 덮습니다.</p>
     */
    public ItemDisplay spawnItemDisplay(VaultBlock vb, World world) {
        Material material = world.getBlockAt(vb.x(), vb.y(), vb.z()).getType();
        Location center = itemDisplayLocation(vb, world);
        ItemStack model = new ItemStack(Material.REINFORCED_DEEPSLATE);
        model.editMeta(meta -> {
            NamespacedKey key = NamespacedKey.fromString(ITEM_MODEL_KEY);
            if (key != null) {
                meta.setItemModel(key);
            }
        });
        return world.spawn(center, ItemDisplay.class, id -> {
            id.setItemStack(model);
            id.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
            id.setTransformation(new Transformation(
                    new Vector3f(0.0F, 0.0F, 0.0F),
                    new Quaternionf(),
                    new Vector3f(ITEM_TRANSFORM_SCALE, ITEM_TRANSFORM_SCALE, ITEM_TRANSFORM_SCALE),
                    new Quaternionf()));
            id.setPersistent(true);
            id.setGravity(false);
            id.setInvulnerable(true);
            id.setSilent(true);
            id.getPersistentDataContainer().set(plugin.getKeys().vaultDisplay(), PersistentDataType.STRING,
                    itemTagValue(vb, material.name()));
        });
    }

    private void removeDisplaysFor(String key) {
        for (World world : Bukkit.getWorlds()) {
            for (Entity display : taggedDisplays(world)) {
                try {
                    if (key.equals(displayTargetKey(display))) {
                        display.remove();
                    }
                } catch (RuntimeException ignored) {
                    // 이미 제거된 엔티티
                }
            }
        }
    }

    /** 금고 1곳의 표시 상태를 맞춥니다: TextDisplay·ItemDisplay 각각 0개 → 1개 생성, 2개 이상 → 1개만 유지. 블록이 깨졌으면 표시만 정리. */
    private void reconcileVaultDisplays(VaultBlock vb, World world) {
        if (!world.isChunkLoaded(vb.x() >> 4, vb.z() >> 4)) {
            return;
        }
        Material actual = world.getBlockAt(vb.x(), vb.y(), vb.z()).getType();
        if (actual.isAir()) {
            // 블록이 사라진 자리 — 표시만 유령으로 제거(등록 행은 관리자가 unregister로 정리)
            for (Entity display : taggedDisplays(world)) {
                try {
                    if (vb.key().equals(displayTargetKey(display))) {
                        display.remove();
                    }
                } catch (RuntimeException ignored) {
                    // 이미 제거됨
                }
            }
            return;
        }
        reconcileType(vb, world, actual, TextDisplay.class, false);
        reconcileType(vb, world, actual, ItemDisplay.class, true);
    }

    /** 한 종류(TextDisplay 또는 ItemDisplay)의 표시를 정합 상태(1개 유지 · 재질 변경은 유령 제거)로 맞춥니다. */
    private <T extends Entity> void reconcileType(VaultBlock vb, World world, Material actual, Class<T> type, boolean item) {
        List<T> found = new ArrayList<>();
        for (T display : world.getEntitiesByClass(type)) {
            if (vb.key().equals(displayTargetKey(display))) {
                found.add(display);
            }
        }
        // 재질이 바뀐 표시는 유령으로 보고 제거
        found.removeIf(display -> {
            String recorded = displayMaterial(display);
            if (!recorded.isBlank() && !recorded.equals(actual.name())) {
                display.remove();
                return true;
            }
            return false;
        });
        if (found.isEmpty()) {
            if (item) {
                spawnItemDisplay(vb, world);
            } else {
                spawnDisplay(vb, world);
            }
            return;
        }
        for (int i = 1; i < found.size(); i++) {
            found.get(i).remove();
        }
    }

    /** 기동 직후 · 주기 점검: 로드된 청크 기준으로 모든 금고 표시를 정합 상태로 맞춥니다. */
    public void reconcileSafely() {
        try {
            reconcile();
        } catch (RuntimeException ex) {
            plugin.getLogger().log(Level.WARNING, "개인 금고 표시 주기 점검 중 오류", ex);
        }
    }

    /** 주기 점검 본체 (테스트에서 직접 호출 가능). */
    public void reconcile() {
        Set<String> registered = new HashSet<>(vaults.keySet());
        for (World world : Bukkit.getWorlds()) {
            for (Entity display : taggedDisplays(world)) {
                try {
                    String key = displayTargetKey(display);
                    if (key == null) {
                        continue; // 다른 플러그인/일반 TextDisplay·ItemDisplay는 절대 건드리지 않음
                    }
                    if (!registered.contains(key)) {
                        display.remove(); // 등록 목록에 없는 좌표의 유령 표시
                    }
                } catch (RuntimeException ignored) {
                    // 엔티티가 이미 제거됨
                }
            }
        }
        for (VaultBlock vb : vaults.values()) {
            World world = Bukkit.getWorld(vb.world());
            if (world == null) {
                continue;
            }
            try {
                reconcileVaultDisplays(vb, world);
            } catch (RuntimeException ex) {
                plugin.getLogger().log(Level.WARNING, "개인 금고 표시 점검 오류: " + vb.coords(), ex);
            }
        }
    }

    /**
     * 전 월드(로드된 청크)의 {@code roycore:vault_display} 표시(TextDisplay·ItemDisplay)를 검사해
     * ① DB에 등록되지 않았거나 ② 블록이 깨진 자리의 유령 표시 ③ 같은 자리·같은 종류의 중복 표시를 제거합니다.
     * 이 PDC 태그가 없는 Display(GravesX 흉내 등)는 건드리지 않습니다.
     */
    public ClearResult clearDisplays() {
        int ghost = 0;
        int duplicate = 0;
        int kept = 0;
        Set<String> seenText = new HashSet<>();
        Set<String> seenItem = new HashSet<>();
        for (World world : Bukkit.getWorlds()) {
            for (Entity display : taggedDisplays(world)) {
                try {
                    String key = displayTargetKey(display);
                    if (key == null) {
                        continue;
                    }
                    VaultBlock vb = vaults.get(key);
                    if (vb == null || !world.getName().equals(vb.world()) || !blockMatchesDisplay(display, vb)) {
                        display.remove();
                        ghost++;
                        continue;
                    }
                    Set<String> seen = display instanceof ItemDisplay ? seenItem : seenText;
                    if (!seen.add(key)) {
                        display.remove();
                        duplicate++;
                        continue;
                    }
                    kept++;
                } catch (RuntimeException ignored) {
                    // 이미 제거됨
                }
            }
        }
        return new ClearResult(ghost, duplicate, kept);
    }

    // ------------------------------------------------------------------
    // 창고 열기 · 저장
    // ------------------------------------------------------------------

    /** 금고 창고를 엽니다 (이미 열려 있으면 그대로 둡니다). 테스트에서 직접 호출 가능. */
    public Inventory openVault(Player player, Block block) {
        if (player == null || block == null || !isVault(block)) {
            return null;
        }
        UUID playerId = player.getUniqueId();
        VaultHolder existing = openVaults.get(playerId);
        if (existing != null && existing.inventory != null) {
            return existing.inventory;
        }
        VaultHolder holder = new VaultHolder(playerId, player.getName());
        Inventory inventory = Bukkit.createInventory(holder, VAULT_SIZE, inventoryTitle());
        holder.setInventory(inventory);
        ItemStack[] contents = loadContents(playerId);
        for (int slot = 0; slot < VAULT_SIZE && slot < contents.length; slot++) {
            if (contents[slot] != null) {
                inventory.setItem(slot, contents[slot]);
            }
        }
        openVaults.put(playerId, holder);
        player.openInventory(inventory);
        return inventory;
    }

    /** DB에서 플레이어의 54칸 보관함을 읽어 복원합니다. 없거나 실패하면 빈 54칸. */
    public ItemStack[] loadContents(UUID playerId) {
        ItemStack[] result = new ItemStack[VAULT_SIZE];
        if (playerId == null) {
            return result;
        }
        try {
            byte[] blob = plugin.getDatabaseManager().query(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT contents_blob FROM roycore_vault_data WHERE player_uuid = ?")) {
                    ps.setString(1, playerId.toString());
                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) {
                            return rs.getBytes("contents_blob");
                        }
                    }
                }
                return null;
            });
            if (blob == null || blob.length == 0) {
                return result;
            }
            ItemStack[] decoded = ItemStack.deserializeItemsFromBytes(blob);
            if (decoded != null) {
                for (int i = 0; i < VAULT_SIZE && i < decoded.length; i++) {
                    result[i] = decoded[i];
                }
            }
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.SEVERE, "개인 금고 불러오기 실패: " + playerId, ex);
        } catch (RuntimeException ex) {
            plugin.getLogger().log(Level.SEVERE, "개인 금고 데이터 손상 — 빈 창고로 엽니다: " + playerId, ex);
        }
        return result;
    }

    /** 54칸 내용을 직렬화해 DB에 저장합니다 (즉시 저장 · 예외는 로그). */
    public boolean saveContents(UUID playerId, ItemStack[] contents) {
        if (playerId == null || contents == null) {
            return false;
        }
        ItemStack[] normalized = new ItemStack[VAULT_SIZE];
        for (int i = 0; i < VAULT_SIZE && i < contents.length; i++) {
            ItemStack stack = contents[i];
            normalized[i] = (stack == null || stack.getType().isAir()) ? null : stack;
        }
        try {
            byte[] blob = ItemStack.serializeItemsAsBytes(normalized);
            long now = System.currentTimeMillis();
            plugin.getDatabaseManager().execute(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO roycore_vault_data(player_uuid, contents_blob, updated_at) VALUES(?, ?, ?) "
                                + "ON CONFLICT(player_uuid) DO UPDATE SET contents_blob = excluded.contents_blob, "
                                + "updated_at = excluded.updated_at")) {
                    ps.setString(1, playerId.toString());
                    ps.setBytes(2, blob);
                    ps.setLong(3, now);
                    ps.executeUpdate();
                }
            });
            return true;
        } catch (SQLException | RuntimeException ex) {
            plugin.getLogger().log(Level.SEVERE, "개인 금고 저장 실패: " + playerId, ex);
            return false;
        }
    }

    private void saveFromInventory(UUID playerId, Inventory inventory) {
        if (playerId == null || inventory == null) {
            return;
        }
        ItemStack[] raw = inventory.getContents();
        ItemStack[] normalized = new ItemStack[VAULT_SIZE];
        for (int i = 0; i < VAULT_SIZE && i < raw.length; i++) {
            normalized[i] = raw[i] == null ? null : raw[i].clone();
        }
        saveContents(playerId, normalized);
    }

    /** 열려 있는 모든 금고를 저장하고 닫습니다 (onDisable). */
    public void saveAllAndClose() {
        List<VaultHolder> holders = new ArrayList<>(openVaults.values());
        openVaults.clear();
        for (VaultHolder holder : holders) {
            try {
                if (holder.inventory != null) {
                    saveFromInventory(holder.playerId(), holder.inventory);
                }
                Player online = Bukkit.getPlayer(holder.playerId());
                if (online != null && online.isOnline()) {
                    online.closeInventory();
                }
            } catch (RuntimeException ex) {
                plugin.getLogger().log(Level.WARNING, "개인 금고 종료 저장 중 오류: " + holder.playerId(), ex);
            }
        }
    }

    public boolean isOpen(UUID playerId) {
        return playerId != null && openVaults.containsKey(playerId);
    }

    // ------------------------------------------------------------------
    // 이벤트 — 우클릭 열기 · 닫기 저장 · 블록 보호
    // ------------------------------------------------------------------

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onPlayerInteract(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        Block block = event.getClickedBlock();
        if (block == null || !isVault(block)) {
            return;
        }
        // 등록된 금고면 다른 플러그인(보호 구역 등)이 취소했든 아니든 항상 취소하고 본인 전용 창고를 엽니다.
        event.setCancelled(true);
        if (event.getHand() != null && event.getHand() != EquipmentSlot.HAND) {
            return; // 주손만 처리 (오프핸드 이벤트는 취소만)
        }
        Player player = event.getPlayer();
        if (player == null) {
            return;
        }
        openVault(player, block);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onInventoryClose(InventoryCloseEvent event) {
        Inventory top = event.getInventory();
        if (!(top.getHolder() instanceof VaultHolder holder)) {
            return;
        }
        openVaults.remove(holder.playerId(), holder);
        saveFromInventory(holder.playerId(), top);
    }

    /** 창고가 열린 채 종료(킥 등)해도 다음 틱에 열린 기록이 남지 않도록 정리합니다. */
    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        if (event.getPlayer() != null) {
            openVaults.remove(event.getPlayer().getUniqueId());
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        if (!isVault(event.getBlock())) {
            return;
        }
        event.setCancelled(true);
        Player player = event.getPlayer();
        if (player != null) {
            Map<String, String> placeholders = new HashMap<>();
            placeholders.put("world", event.getBlock().getWorld().getName());
            placeholders.put("x", String.valueOf(event.getBlock().getX()));
            placeholders.put("y", String.valueOf(event.getBlock().getY()));
            placeholders.put("z", String.valueOf(event.getBlock().getZ()));
            plugin.configManager().send(player, "vault-block-protected", placeholders);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent event) {
        event.blockList().removeIf(this::isVault);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        event.blockList().removeIf(this::isVault);
    }
}
