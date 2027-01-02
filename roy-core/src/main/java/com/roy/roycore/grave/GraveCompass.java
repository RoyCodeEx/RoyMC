package com.roy.roycore.grave;

import com.roy.roycore.RoyCorePlugin;
import com.roy.roycore.util.Text;
import java.util.Map;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.CompassMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

/**
 * 1.8.2 (옵션) 부활 시 임시 묘비 나침반 — 기본 OFF({@code graves.compass.on-respawn: false}).
 * 켜면 부활 때 최신 OPEN 묘비를 가리키는 COMPASS 1개를 PDC {@code roycore:grave_compass}와 함께 지급하고
 * 회수·만료 시 인벤토리에서 태그가 붙은 나침반만 정리합니다. 기본 UX는 actionbar 추적이 담당합니다.
 */
public final class GraveCompass {
    private final RoyCorePlugin plugin;
    private final GraveConfig cfg;
    private final NamespacedKey key;

    public GraveCompass(RoyCorePlugin plugin, GraveConfig cfg) {
        this.plugin = plugin;
        this.cfg = cfg;
        this.key = new NamespacedKey(plugin, "grave_compass");
    }

    public boolean isCompass(ItemStack item) {
        if (item == null || item.getType() != Material.COMPASS || !item.hasItemMeta()) {
            return false;
        }
        ItemMeta meta = item.getItemMeta();
        return meta != null && meta.getPersistentDataContainer().has(key, PersistentDataType.STRING);
    }

    public ItemStack create(GraveRecord grave) {
        ItemStack item = new ItemStack(Material.COMPASS);
        ItemMeta meta = item.getItemMeta();
        if (meta instanceof CompassMeta compass) {
            Location loc = new Location(null, grave.x(), grave.y(), grave.z());
            try {
                compass.setLodestone(new Location(org.bukkit.Bukkit.getWorld(grave.world()), grave.x(), grave.y(), grave.z()));
                compass.setLodestoneTracked(false);
            } catch (RuntimeException ignored) {
                // 월드가 없으면 lodestone 없이도 지급
            }
            meta = compass;
        }
        if (meta != null) {
            meta.displayName(Text.parse("<aqua><bold>✝ 묘비 나침반</bold></aqua>"));
            meta.lore(java.util.List.of(
                    Text.parse("<gray>가장 최근 묘비를 가리킵니다.</gray>"),
                    Text.parse("<gray>" + grave.locationText() + "</gray>")));
            meta.getPersistentDataContainer().set(key, PersistentDataType.STRING, String.valueOf(grave.id()));
            item.setItemMeta(meta);
        }
        return item;
    }

    /** 추적 중인 묘비가 없을 때 인벤토리(41칸)에서 묘비 나침반만 제거. 제거 수 반환. */
    public int removeFrom(Player player) {
        if (player == null) {
            return 0;
        }
        int removed = 0;
        for (int i = 0; i < player.getInventory().getSize(); i++) {
            ItemStack item = player.getInventory().getItem(i);
            if (isCompass(item)) {
                player.getInventory().setItem(i, null);
                removed++;
            }
        }
        return removed;
    }

    /** 부활 시 호출. 설정이 꺼져 있으면 아무것도 하지 않습니다. */
    public void onRespawn(Player player, GraveRecord latestOpen) {
        if (player == null || !cfg.compassOnRespawn()) {
            return;
        }
        removeFrom(player);
        if (latestOpen == null) {
            return;
        }
        if (!cfg.compassGiveIfInventoryFull() && player.getInventory().firstEmpty() < 0) {
            plugin.configManager().send(player, "grave-compass-inventory-full", Map.of());
            return;
        }
        player.getInventory().addItem(create(latestOpen));
        plugin.configManager().send(player, "grave-compass-given", Map.of());
    }
}
