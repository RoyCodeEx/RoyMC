package com.roy.roycore.shop;

import com.roy.roycore.RoyCorePlugin;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;

/**
 * 1.7.2 출석 상점 오픈 블록 ({@code roycore_shop_block}).
 *
 * <ul>
 *   <li>{@code /roycore shop setblock}: 바라보는 블록(6칸 이내 · <b>블록 종류 제한 없음</b> —
 *       독서대/통/상자/표지판/종/카운터 블록 모두 가능)을 출석 상점 오픈 블록으로 등록합니다.</li>
 *   <li>등록된 블록을 <b>그냥 우클릭</b>(Shift 불필요)하면 바닐라 블록 동작(독서대 책 열기·상자/통 UI·
 *       종 울리기 등)을 취소하고 출석 상점 GUI를 엽니다({@code roycore.attendance.shop} 권한).</li>
 *   <li>{@code /roycore shop removeblock}: 해제 · {@code /roycore shop blockinfo}: 등록 목록/대상 확인.</li>
 *   <li>블록 보호: 등록된 블록은 부술 수 없고(관리자도 removeblock 먼저), 폭발에도 제거되지 않습니다.</li>
 *   <li>좌표는 SQLite에 저장되어 재시작·청크 재로드 후에도 유지됩니다.</li>
 * </ul>
 */
public final class ShopBlockService implements Listener {
    /** /roycore shop setblock|removeblock 이 바라보는 최대 거리(블록). */
    public static final int TARGET_RANGE = 6;

    public enum RegisterResult { SUCCESS, ALREADY, FAILED }

    public enum UnregisterResult { SUCCESS, NOT_REGISTERED, FAILED }

    /** 등록된 출석 상점 블록 1곳. */
    public record ShopBlock(String world, int x, int y, int z, String registeredBy, long registeredAt) {
        public String key() {
            return blockKey(world, x, y, z);
        }

        public String coords() {
            return world + " " + x + ", " + y + ", " + z;
        }
    }

    private final RoyCorePlugin plugin;
    /** 등록된 상점 블록 캐시: world|x|y|z → ShopBlock. */
    private final Map<String, ShopBlock> blocks = new ConcurrentHashMap<>();

    public ShopBlockService(RoyCorePlugin plugin) {
        this.plugin = plugin;
    }

    public static String blockKey(String world, int x, int y, int z) {
        return world + "|" + x + "|" + y + "|" + z;
    }

    // ------------------------------------------------------------------
    // 로드
    // ------------------------------------------------------------------

    /** DB에서 등록된 출석 상점 블록 목록을 읽어 캐시에 올립니다. */
    public void load() {
        blocks.clear();
        try {
            plugin.getDatabaseManager().query(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT world, x, y, z, registered_by, registered_at FROM roycore_shop_block");
                     ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        ShopBlock sb = new ShopBlock(
                                rs.getString("world"),
                                rs.getInt("x"),
                                rs.getInt("y"),
                                rs.getInt("z"),
                                rs.getString("registered_by"),
                                rs.getLong("registered_at"));
                        blocks.put(sb.key(), sb);
                    }
                }
                return null;
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "출석 상점 블록(roycore_shop_block) 목록 불러오기 실패", ex);
        }
    }

    // ------------------------------------------------------------------
    // 조회
    // ------------------------------------------------------------------

    public boolean isShopBlock(Block block) {
        if (block == null) {
            return false;
        }
        World world = block.getWorld();
        return world != null && blocks.containsKey(blockKey(world.getName(), block.getX(), block.getY(), block.getZ()));
    }

    public ShopBlock shopBlockAt(Block block) {
        if (block == null || block.getWorld() == null) {
            return null;
        }
        return blocks.get(blockKey(block.getWorld().getName(), block.getX(), block.getY(), block.getZ()));
    }

    public Collection<ShopBlock> blocks() {
        return List.copyOf(blocks.values());
    }

    public int count() {
        return blocks.size();
    }

    // ------------------------------------------------------------------
    // 등록 · 해제
    // ------------------------------------------------------------------

    /** OP가 바라보는 블록을 출석 상점 오픈 블록으로 등록합니다 (블록 종류 제한 없음 · 공기 제외). */
    public RegisterResult register(Block block, String registeredBy) {
        if (block == null || block.getWorld() == null) {
            return RegisterResult.FAILED;
        }
        World world = block.getWorld();
        if (!world.isChunkLoaded(block.getX() >> 4, block.getZ() >> 4)) {
            return RegisterResult.FAILED;
        }
        Material type = block.getType();
        if (type.isAir()) {
            return RegisterResult.FAILED;
        }
        String key = blockKey(world.getName(), block.getX(), block.getY(), block.getZ());
        if (blocks.containsKey(key)) {
            return RegisterResult.ALREADY;
        }
        String by = registeredBy == null || registeredBy.isBlank() ? "admin" : registeredBy;
        long now = System.currentTimeMillis();
        ShopBlock sb = new ShopBlock(world.getName(), block.getX(), block.getY(), block.getZ(), by, now);
        try {
            plugin.getDatabaseManager().execute(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO roycore_shop_block(world, x, y, z, registered_by, registered_at) VALUES(?, ?, ?, ?, ?, ?)")) {
                    ps.setString(1, sb.world());
                    ps.setInt(2, sb.x());
                    ps.setInt(3, sb.y());
                    ps.setInt(4, sb.z());
                    ps.setString(5, sb.registeredBy());
                    ps.setLong(6, sb.registeredAt());
                    ps.executeUpdate();
                }
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "출석 상점 블록 등록 저장 실패: " + sb.coords(), ex);
            return RegisterResult.FAILED;
        }
        blocks.put(key, sb);
        return RegisterResult.SUCCESS;
    }

    /** 등록된 출석 상점 블록을 해제합니다. */
    public UnregisterResult unregister(Block block) {
        ShopBlock sb = shopBlockAt(block);
        if (sb == null) {
            return UnregisterResult.NOT_REGISTERED;
        }
        try {
            plugin.getDatabaseManager().execute(conn -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "DELETE FROM roycore_shop_block WHERE world = ? AND x = ? AND y = ? AND z = ?")) {
                    ps.setString(1, sb.world());
                    ps.setInt(2, sb.x());
                    ps.setInt(3, sb.y());
                    ps.setInt(4, sb.z());
                    ps.executeUpdate();
                }
            });
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.WARNING, "출석 상점 블록 등록 해제 저장 실패: " + sb.coords(), ex);
            return UnregisterResult.FAILED;
        }
        blocks.remove(sb.key());
        return UnregisterResult.SUCCESS;
    }

    // ------------------------------------------------------------------
    // 이벤트 — 그냥 우클릭(Shift 불필요) 시 바닐라 동작 취소 + 상점 GUI · 블록 보호
    // ------------------------------------------------------------------

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onPlayerInteract(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        Block block = event.getClickedBlock();
        if (block == null || !isShopBlock(block)) {
            return;
        }
        // 등록된 상점 블록이면 다른 플러그인 보호(구역 등)가 취소했든 아니든 항상 취소하고
        // 바닐라 블록 UI/동작(독서대·상자·통·표지판·종·블록 설치 등)을 막습니다.
        event.setCancelled(true);
        if (event.getHand() != null && event.getHand() != EquipmentSlot.HAND) {
            return; // 주손만 처리 (오프핸드 이벤트는 취소만)
        }
        Player player = event.getPlayer();
        if (player == null) {
            return;
        }
        if (!player.hasPermission("roycore.attendance.shop")) {
            plugin.configManager().send(player, "no-permission", Map.of());
            return;
        }
        plugin.getAttendanceShop().open(player);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        if (!isShopBlock(event.getBlock())) {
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
            plugin.configManager().send(player, "shop-block-protected", placeholders);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent event) {
        event.blockList().removeIf(this::isShopBlock);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        event.blockList().removeIf(this::isShopBlock);
    }
}
