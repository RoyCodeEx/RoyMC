package com.roy.roymob.gui;

import com.roy.roymob.RoyMobPlugin;
import com.roy.roymob.boss.BossManager;
import com.roy.roymob.boss.BossType;
import com.roy.roymob.config.MobConfig;
import com.roy.roymob.util.Msg;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

/**
 * /roymob gui — OP용 보스 테스트 GUI (0.3.0: 36칸).
 * [10..13] 일반 보스 4종 즉시 소환 (ignis · gigantos · ragnar · nivea) · [15] 활성 보스 일괄 제거 ·
 * [19..22] 진(眞) 보스 4종 즉시 소환 (0.3.0) · [31] 닫기.
 */
public final class BossTestGui implements Listener {
    public static final int SIZE = 36;
    public static final int SLOT_INFO = 4;
    public static final int[] SLOT_BOSSES = {10, 11, 12, 13};
    /** 0.3.0: 진(眞) 보스 4종 즉시 소환 슬롯 (ignis · gigantos · ragnar · nivea). */
    public static final int[] SLOT_TRUE_BOSSES = {19, 20, 21, 22};
    public static final int SLOT_CLEAR = 15;
    public static final int SLOT_CLOSE = 31;

    public static final class Holder implements InventoryHolder {
        private Inventory inventory;

        void setInventory(Inventory inventory) {
            this.inventory = inventory;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    private final RoyMobPlugin plugin;

    public BossTestGui(RoyMobPlugin plugin) {
        this.plugin = plugin;
    }

    public void open(Player player) {
        if (player == null) {
            return;
        }
        player.openInventory(createInventory(player));
    }

    public Inventory createInventory(Player player) {
        Holder holder = new Holder();
        Inventory inventory = Bukkit.createInventory(holder, SIZE, Msg.parse(
                Msg.template(plugin, "gui-title", "<gradient:#ef4444:#f59e0b><bold>👹 RoyMob 보스 테스트</bold></gradient>"),
                Map.of()));
        holder.setInventory(inventory);
        fill(player, inventory);
        return inventory;
    }

    public void fill(Player player, Inventory inventory) {
        if (inventory == null) {
            return;
        }
        ItemStack filler = filler();
        for (int i = 0; i < SIZE; i++) {
            inventory.setItem(i, filler);
        }
        MobConfig cfg = plugin.mobConfig();
        inventory.setItem(SLOT_INFO, item(Material.REDSTONE_TORCH,
                Msg.template(plugin, "gui-info-name", "<gradient:#ef4444:#f59e0b><bold>👹 RoyMob 보스 테스트</bold></gradient>"),
                List.of("<gray>버튼 한 번으로 보스 4종을 즉시 소환해 패턴·보스바·최종 페이즈를 시험합니다.</gray>",
                        "<gray>보스 4종은 동급 기본 스펙 · 지형 파괴/화재 OFF.</gray>",
                        "<gray>기본 HP <white>" + cfg.bossBaseMaxHealth() + "</white> · 공격력 <white>" + cfg.bossBaseAttackDamage()
                                + "</white> · 스케일 <white>" + cfg.bossBaseScale() + "</white></gray>",
                        "<gray>진(眞) 보스: HP <white>" + cfg.trueBossMaxHealth() + "</white> · 공격력 <white>" + cfg.trueBossAttackDamage()
                                + "</white> · 방어 <white>" + cfg.trueBossArmor() + "</white> · 스케일 <white>" + cfg.trueBossScale() + "</white></gray>",
                        "<gray>활성 보스: <white>" + plugin.bossManager().activeCount() + "마리</white></gray>",
                        "<dark_gray>OP 또는 roymob.admin 권한 전용</dark_gray>")));
        BossType[] types = BossType.values();
        for (int i = 0; i < SLOT_BOSSES.length && i < types.length; i++) {
            BossType type = types[i];
            ItemStack icon = plugin.items().createMaterial(type.id(), 1);
            if (icon == null) {
                icon = item(cfg.materialMaterial(cfg.bossMaterialId(type)),
                        cfg.materialName(cfg.bossMaterialId(type)), List.of());
            } else {
                icon = icon.clone();
            }
            ItemMeta meta = icon.getItemMeta();
            if (meta != null) {
                List<String> lore = new ArrayList<>();
                lore.add("<gray>" + Msg.plain(cfg.bossName(type), Map.of()) + "</gray>");
                lore.add("<gray>엔티티: <white>" + cfg.bossEntity(type).name() + "</white> · 보스바 <white>"
                        + cfg.bossBarColor(type).name() + "</white></gray>");
                lore.add("<gray>전용 재료: <white>" + plugin.items().materialPlainName(type.id()) + "</white></gray>");
                lore.add("<dark_gray>──────────────</dark_gray>");
                lore.add(Msg.template(plugin, "gui-spawn-hint", "<yellow>▶ 클릭: 즉시 소환</yellow>"));
                meta.displayName(Msg.parse(cfg.bossName(type), Map.of()));
                List<net.kyori.adventure.text.Component> loreComponents = new ArrayList<>();
                for (String line : lore) {
                    loreComponents.add(Msg.parse(line, Map.of()));
                }
                meta.lore(loreComponents);
                icon.setItemMeta(meta);
            }
            inventory.setItem(SLOT_BOSSES[i], icon);
        }
        // 0.3.0: 진(眞) 보스 4종 즉시 소환 버튼 — 같은 재료 아이콘에 진(眞) 이름·보라 안내
        for (int i = 0; i < SLOT_TRUE_BOSSES.length && i < types.length; i++) {
            BossType type = types[i];
            ItemStack icon = plugin.items().createMaterial(type.id(), 1);
            if (icon == null) {
                icon = item(cfg.materialMaterial(cfg.bossMaterialId(type)),
                        cfg.bossName(type, true), List.of());
            } else {
                icon = icon.clone();
            }
            ItemMeta meta = icon.getItemMeta();
            if (meta != null) {
                List<String> lore = new ArrayList<>();
                lore.add("<dark_purple>💜 진(眞) 보스 — 일반 보스보다 훨씬 강력합니다.</dark_purple>");
                lore.add("<gray>HP <white>" + cfg.trueBossMaxHealth() + "</white> · 공격력 <white>" + cfg.trueBossAttackDamage()
                        + "</white> · 방어 <white>" + cfg.trueBossArmor() + "</white> · 스케일 <white>" + cfg.trueBossScale() + "</white></gray>");
                lore.add("<gray>패턴 주기 <white>" + cfg.trueBossPatternIntervalTicks() + "틱</white> · 피해 <white>×" + cfg.trueBossPatternDamageMultiplier() + "</white> · 보라 보스바/발광/빛기둥 · 2배 오라</gray>");
                lore.add("<gray>확정 드랍: <white>" + plugin.items().materialPlainName(type.id()) + "</white> + <light_purple>" + egoWeaponLabel(type) + "</light_purple> (0강 에고 무기)</gray>");
                lore.add("<dark_gray>──────────────</dark_gray>");
                lore.add(Msg.template(plugin, "gui-true-spawn-hint", "<light_purple>▶ 클릭: 진(眞) 보스 즉시 소환</light_purple>"));
                meta.displayName(Msg.parse(cfg.bossName(type, true), Map.of()));
                List<net.kyori.adventure.text.Component> loreComponents = new ArrayList<>();
                for (String line : lore) {
                    loreComponents.add(Msg.parse(line, Map.of()));
                }
                meta.lore(loreComponents);
                icon.setItemMeta(meta);
            }
            inventory.setItem(SLOT_TRUE_BOSSES[i], icon);
        }
        inventory.setItem(SLOT_CLEAR, item(Material.BARRIER,
                Msg.template(plugin, "gui-clear-name", "<red><bold>🗑 활성 보스 일괄 제거</bold></red>"),
                List.of("<gray>현재 활성 보스 <white>" + plugin.bossManager().activeCount() + "마리</white>를 모두 제거합니다.</gray>",
                        Msg.template(plugin, "gui-clear-hint", "<yellow>▶ 클릭: 활성 보스 전부 제거</yellow>"))));
        inventory.setItem(SLOT_CLOSE, item(Material.BARRIER,
                Msg.template(plugin, "gui-close-name", "<gray>닫기</gray>"), List.of("<dark_gray>창을 닫습니다.</dark_gray>")));
    }

    private static ItemStack filler() {
        return item(Material.GRAY_STAINED_GLASS_PANE, " ", List.of());
    }

    private static ItemStack item(Material material, String name, List<String> lore) {
        ItemStack stack = new ItemStack(material, 1);
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            meta.displayName(Msg.parse(name, Map.of()));
            List<net.kyori.adventure.text.Component> loreComponents = new ArrayList<>();
            for (String line : lore) {
                loreComponents.add(Msg.parse(line, Map.of()));
            }
            meta.lore(loreComponents);
            stack.setItemMeta(meta);
        }
        return stack;
    }

    /** 슬롯 클릭 처리 (자동 검증에서 직접 호출 가능). */
    public boolean handleClick(Player player, Inventory inventory, int slot) {
        if (player == null || inventory == null) {
            return false;
        }
        if (!player.isOp() && !player.hasPermission("roymob.admin")) {
            Msg.send(player, plugin, "no-permission", Map.of());
            return false;
        }
        if (slot == SLOT_CLOSE) {
            player.closeInventory();
            return true;
        }
        if (slot == SLOT_CLEAR) {
            int removed = plugin.bossManager().clearAll();
            Msg.send(player, plugin, removed > 0 ? "clear-success" : "clear-none",
                    Map.of("count", String.valueOf(removed)));
            fill(player, inventory);
            return true;
        }
        BossType[] types = BossType.values();
        for (int i = 0; i < SLOT_TRUE_BOSSES.length && i < types.length; i++) {
            if (SLOT_TRUE_BOSSES[i] == slot) {
                BossType type = types[i];
                Location spot = spawnLocation(player);
                java.util.UUID id = plugin.bossManager().spawnBoss(type, spot, 1.0, BossManager.SOURCE_COMMAND, true,
                        BossManager.TIER_TRUE);
                if (id == null) {
                    Msg.send(player, plugin, "spawn-failed", Map.of("boss", Msg.plain(plugin.mobConfig().bossName(type, true), Map.of())));
                    return false;
                }
                Msg.send(player, plugin, "spawn-success", Map.of(
                        "boss", Msg.plain(plugin.mobConfig().bossName(type, true), Map.of()),
                        "world", spot.getWorld() == null ? "?" : spot.getWorld().getName(),
                        "x", String.valueOf(spot.getBlockX()),
                        "y", String.valueOf(spot.getBlockY()),
                        "z", String.valueOf(spot.getBlockZ()),
                        "multiplier", "1.0"));
                fill(player, inventory);
                return true;
            }
        }
        for (int i = 0; i < SLOT_BOSSES.length && i < types.length; i++) {
            if (SLOT_BOSSES[i] == slot) {
                BossType type = types[i];
                Location spot = spawnLocation(player);
                java.util.UUID id = plugin.bossManager().spawnBoss(type, spot, 1.0, BossManager.SOURCE_COMMAND, true);
                if (id == null) {
                    Msg.send(player, plugin, "spawn-failed", Map.of("boss", Msg.plain(plugin.mobConfig().bossName(type), Map.of())));
                    return false;
                }
                Msg.send(player, plugin, "spawn-success", Map.of(
                        "boss", Msg.plain(plugin.mobConfig().bossName(type), Map.of()),
                        "world", spot.getWorld() == null ? "?" : spot.getWorld().getName(),
                        "x", String.valueOf(spot.getBlockX()),
                        "y", String.valueOf(spot.getBlockY()),
                        "z", String.valueOf(spot.getBlockZ()),
                        "multiplier", "1.0"));
                fill(player, inventory);
                return true;
            }
        }
        return false;
    }

    /** 0.3.0: 진(眞) 보스 확정 드랍 에고 무기 이름(안내 문구용). */
    private static String egoWeaponLabel(BossType type) {
        return switch (type) {
            case IGNIS -> "[에고] 적염도";
            case GIGANTOS -> "[에고] 진천";
            case RAGNAR -> "[에고] 천뢰부";
            case NIVEA -> "[에고] 빙월궁";
        };
    }

    /** 플레이어 앞 8블록(바라보는 블록이 있으면 그 위) 소환 좌표. */
    public static Location spawnLocation(Player player) {
        Location base = player.getLocation().clone();
        Block target = null;
        try {
            target = player.getTargetBlockExact(12);
        } catch (RuntimeException ignored) {
            target = null;
        }
        if (target != null) {
            return target.getLocation().add(0, 1, 0);
        }
        Location ahead = base.add(base.getDirection().setY(0).normalize().multiply(8));
        return ahead;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onInventoryClick(InventoryClickEvent event) {
        Inventory top = event.getView().getTopInventory();
        if (!(top.getHolder() instanceof Holder)) {
            return;
        }
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        handleClick(player, top, event.getRawSlot());
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onInventoryDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof Holder) {
            event.setCancelled(true);
        }
    }
}
