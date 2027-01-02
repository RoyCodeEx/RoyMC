package com.roy.roycore.grave;

import com.roy.roycore.RoyCorePlugin;
import com.roy.roycore.util.Text;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

/**
 * 1.8.2 출석 상점 「묘비 귀환 주문서」 — 우클릭 → 내 묘비 목록 GUI(TELEPORT 모드) → 항목 클릭 → 이동.
 * 이동에 성공했을 때만 주문서 1장을 차감합니다(묘비 0·전투 중·월드 미로드·착지 실패·손에 없음 → 미차감).
 */
public final class GraveReturnScroll implements Listener {
    public static final String ACTION = "grave_return_scroll";
    public static final String PDC_KEY = "grave_return_scroll";

    private final RoyCorePlugin plugin;
    private final GraveService service;
    private final NamespacedKey key;
    private final Set<UUID> pendingTeleport = ConcurrentHashMap.newKeySet();
    private final Map<UUID, Long> teleportCooldown = new HashMap<>();

    public GraveReturnScroll(RoyCorePlugin plugin, GraveService service) {
        this.plugin = plugin;
        this.service = service;
        this.key = new NamespacedKey(plugin, PDC_KEY);
    }

    public NamespacedKey key() {
        return key;
    }

    public boolean isScroll(ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) {
            return false;
        }
        ItemMeta meta = item.getItemMeta();
        return meta != null && meta.getPersistentDataContainer().has(key, PersistentDataType.STRING);
    }

    /** 상점 상품과 같은 표시명·로어를 아이템 자체에 박아 둡니다(인벤에서도 구분). 스택 가능. */
    public ItemStack createOne() {
        ItemStack item = new ItemStack(Material.RECOVERY_COMPASS);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            String name = plugin.configManager().getString("messages.grave-scroll-name",
                    "<gradient:#64748b:#22d3ee><bold>묘비 귀환 주문서</bold></gradient>");
            List<String> lore = new ArrayList<>();
            lore.add(plugin.configManager().getString("messages.grave-scroll-lore-1",
                    "<gray>우클릭하면 내 묘비 목록을 엽니다.</gray>"));
            lore.add(plugin.configManager().getString("messages.grave-scroll-lore-2",
                    "<gray>묘비를 골라 이동에 성공했을 때만 1장이 소모됩니다.</gray>"));
            lore.add(plugin.configManager().getString("messages.grave-scroll-lore-3",
                    "<dark_gray>묘비가 없거나 이동에 실패하면 소모되지 않습니다.</dark_gray>"));
            meta.displayName(Text.parse(name));
            List<Component> lines = new ArrayList<>();
            for (String line : lore) {
                lines.add(Text.parse(line));
            }
            meta.lore(lines);
            meta.setEnchantmentGlintOverride(Boolean.TRUE);
            meta.getPersistentDataContainer().set(key, PersistentDataType.STRING, "1");
            item.setItemMeta(meta);
        }
        return item;
    }

    public List<ItemStack> createStacks(int amount) {
        int total = Math.max(1, amount);
        int max = Math.max(1, Material.RECOVERY_COMPASS.getMaxStackSize());
        List<ItemStack> stacks = new ArrayList<>();
        while (total > 0) {
            int n = Math.min(max, total);
            ItemStack one = createOne();
            one.setAmount(n);
            stacks.add(one);
            total -= n;
        }
        return stacks;
    }

    public boolean isPendingTeleport(UUID playerId) {
        return playerId != null && pendingTeleport.contains(playerId);
    }

    // ------------------------------------------------------------------
    // 우클릭 → 목록 GUI
    // ------------------------------------------------------------------

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = false)
    public void onInteract(PlayerInteractEvent event) {
        if (!service.isEnabled() || !service.cfg().returnScrollEnabled()) {
            return;
        }
        EquipmentSlot slot = event.getHand();
        if (slot != EquipmentSlot.HAND && slot != EquipmentSlot.OFF_HAND) {
            return;
        }
        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        ItemStack held = event.getItem();
        if (!isScroll(held)) {
            return;
        }
        event.setCancelled(true);
        event.setUseInteractedBlock(Event.Result.DENY);
        event.setUseItemInHand(Event.Result.DENY);
        Player player = event.getPlayer();
        service.gui().open(player, GraveListGui.Mode.TELEPORT);
    }

    // ------------------------------------------------------------------
    // 이동 시도 (GUI 항목 클릭)
    // ------------------------------------------------------------------

    public boolean tryTeleport(Player player, long graveId) {
        if (player == null) {
            return false;
        }
        UUID uuid = player.getUniqueId();
        if (!service.cfg().returnScrollEnabled()) {
            plugin.configManager().send(player, "grave-disabled", Map.of());
            return false;
        }
        if (!pendingTeleport.add(uuid)) {
            plugin.configManager().send(player, "grave-return-busy", Map.of());
            return false;
        }
        long now = System.currentTimeMillis();
        Long until = teleportCooldown.get(uuid);
        if (until != null && until > now) {
            pendingTeleport.remove(uuid);
            plugin.configManager().send(player, "grave-return-cooldown", Map.of(
                    "seconds", String.valueOf((until - now + 999) / 1000)));
            return false;
        }
        try {
            // 2. 손 슬롯 재확인
            if (!isScroll(player.getInventory().getItemInMainHand())) {
                plugin.configManager().send(player, "grave-scroll-not-held", Map.of());
                return false;
            }
            // 3. 묘비 재확인
            GraveRecord grave = service.openMeta(graveId);
            if (grave == null || !grave.ownerUuid().equals(uuid)) {
                plugin.configManager().send(player, "grave-claim-none", Map.of());
                service.gui().open(player, GraveListGui.Mode.TELEPORT);
                return false;
            }
            // 4. 이동 허용
            if (service.cfg().returnScrollCombatBlock()) {
                long combat = plugin.getPortalService().combatTracker().remainingSeconds(uuid);
                if (combat > 0) {
                    plugin.configManager().send(player, "grave-return-combat", Map.of("seconds", String.valueOf(combat)));
                    return false;
                }
            }
            if (service.isTeleportBlocked(uuid)) {
                plugin.configManager().send(player, "grave-return-blocked", Map.of());
                return false;
            }
            World world = Bukkit.getWorld(grave.world());
            if (world == null) {
                plugin.configManager().send(player, "grave-return-world-missing", Map.of());
                return false;
            }
            int cx = grave.chunkX();
            int cz = grave.chunkZ();
            if (world.isChunkLoaded(cx, cz)) {
                landAndTeleport(player, graveId, world);
            } else {
                CompletableFuture<?> future = world.getChunkAtAsync(cx, cz);
                if (future == null) {
                    plugin.configManager().send(player, "grave-return-fail", Map.of());
                    return false;
                }
                future.whenComplete((chunk, error) -> {
                    if (error != null) {
                        pendingTeleport.remove(uuid);
                        plugin.configManager().send(player, "grave-return-fail", Map.of());
                        return;
                    }
                    Runnable task = () -> {
                        try {
                            if (player.isOnline()) {
                                landAndTeleport(player, graveId, world);
                            } else {
                                pendingTeleport.remove(uuid);
                            }
                        } catch (RuntimeException ex) {
                            pendingTeleport.remove(uuid);
                        }
                    };
                    if (Bukkit.isPrimaryThread()) {
                        task.run();
                    } else {
                        Bukkit.getScheduler().runTask(plugin, task);
                    }
                });
            }
            return true;
        } catch (RuntimeException ex) {
            pendingTeleport.remove(uuid);
            plugin.getLogger().warning("[Grave] 주문서 이동 처리 오류: " + ex);
            plugin.configManager().send(player, "grave-return-fail", Map.of());
            return false;
        }
    }

    private void landAndTeleport(Player player, long graveId, World world) {
        UUID uuid = player.getUniqueId();
        GraveRecord grave = service.openMeta(graveId);
        if (grave == null || !grave.ownerUuid().equals(uuid)) {
            pendingTeleport.remove(uuid);
            plugin.configManager().send(player, "grave-claim-none", Map.of());
            return;
        }
        Location landing = service.finder().findLanding(world, grave.x(), grave.y(), grave.z(),
                service.cfg().fallbackLandingRadius(), service.cfg().maxLandingRadius());
        if (landing == null) {
            pendingTeleport.remove(uuid);
            plugin.configManager().send(player, "grave-return-fail", Map.of());
            return;
        }
        landing.setYaw(player.getLocation().getYaw());
        landing.setPitch(player.getLocation().getPitch());
        CompletableFuture<Boolean> tp;
        try {
            tp = player.teleportAsync(landing);
        } catch (RuntimeException ex) {
            tp = null;
        }
        if (tp == null) {
            pendingTeleport.remove(uuid);
            plugin.configManager().send(player, "grave-return-fail", Map.of());
            return;
        }
        tp.whenComplete((success, error) -> {
            Runnable done = () -> {
                try {
                    if (error != null || !Boolean.TRUE.equals(success)) {
                        plugin.configManager().send(player, "grave-return-fail", Map.of());
                        return;
                    }
                    // 성공 시점의 주 손 슬롯 재확인 후 1장 차감
                    ItemStack held = player.getInventory().getItemInMainHand();
                    if (!isScroll(held)) {
                        plugin.configManager().send(player, "grave-scroll-not-held", Map.of());
                        return;
                    }
                    int amount = held.getAmount();
                    if (amount <= 1) {
                        player.getInventory().setItemInMainHand(null);
                    } else {
                        held.setAmount(amount - 1);
                        player.getInventory().setItemInMainHand(held);
                    }
                    player.updateInventory();
                    player.closeInventory();
                    teleportCooldown.put(uuid, System.currentTimeMillis() + service.cfg().returnScrollCooldownMs());
                    plugin.configManager().send(player, "grave-return-success", Map.of(
                            "world", grave.world(), "x", String.valueOf(grave.x()),
                            "y", String.valueOf(grave.y()), "z", String.valueOf(grave.z())));
                    player.playSound(player.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 0.8F, 1.2F);
                    service.tracker().trackQuietly(uuid, graveId);
                } catch (RuntimeException ex) {
                    plugin.getLogger().warning("[Grave] 주문서 이동 후처리 오류: " + ex);
                } finally {
                    pendingTeleport.remove(uuid);
                }
            };
            if (Bukkit.isPrimaryThread()) {
                done.run();
            } else {
                Bukkit.getScheduler().runTask(plugin, done);
            }
        });
    }

    /** 테스트·정리용 — 대기 상태 초기화. */
    public void clearRuntime(UUID playerId) {
        pendingTeleport.remove(playerId);
        teleportCooldown.remove(playerId);
    }

    public void clearAll() {
        pendingTeleport.clear();
        teleportCooldown.clear();
    }

    public boolean matchesAction(String action) {
        return action != null && action.trim().toLowerCase(Locale.ROOT).equals(ACTION);
    }
}
