package com.roy.roymob.item;

import com.roy.roymob.RoyMobPlugin;
import com.roy.roymob.boss.BossType;
import com.roy.roymob.config.MobConfig;
import com.roy.roymob.util.Msg;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

/**
 * RoyMob 전용 강화재료 4종 아이템 팩토리.
 *
 * <ul>
 *   <li>염화의 핵 {@code ember_core} (ignis · 적염도)</li>
 *   <li>거신의 심장 {@code colossus_heart} (gigantos · 진천)</li>
 *   <li>뇌신의 정수 {@code storm_essence} (ragnar · 천뢰부)</li>
 *   <li>빙결의 결정 {@code frost_crystal} (nivea · 빙월궁)</li>
 * </ul>
 *
 * <p>PDC {@code roymc:mob_material} = 재료 ID · {@code item_model} = {@code roymc:<model>} (리소스팩 v2.3.0).</p>
 */
public final class MobItemFactory {
    public static final String NS = "roymc";
    public static final NamespacedKey PDC_MOB_MATERIAL = new NamespacedKey(NS, "mob_material");

    private final RoyMobPlugin plugin;
    private final MobConfig config;

    public MobItemFactory(RoyMobPlugin plugin, MobConfig config) {
        this.plugin = plugin;
        this.config = config;
    }

    /** 보스 ID로 그 보스의 전용 강화재료 {@code amount}개(1~64)를 만듭니다. 알 수 없는 보스면 null. */
    public ItemStack createMaterial(String bossId, int amount) {
        BossType type = BossType.byIdOrNull(bossId);
        if (type == null) {
            return null;
        }
        String materialId = config.bossMaterialId(type);
        Material material = config.materialMaterial(materialId);
        String name = config.materialName(materialId);
        String bossPlain = Msg.plain(config.bossName(type), Map.of());
        List<String> lore = List.of(
                "<gray>보스 <white>" + bossPlain + "</white> 처치 시 얻는 전용 강화 재료입니다.</gray>",
                "<gray>무한의 탑 5층 단위 보스 보상으로도 1개씩 얻습니다.</gray>",
                "<dark_gray>PDC 서명이 붙은 RoyMob 전용 재료 (roymc:mob_material)</dark_gray>");
        int safeAmount = Math.max(1, Math.min(64, amount));
        // RoyCore ItemUtil 에 의존하지 않고 순수 Bukkit/Adventure API 로 생성 (RoyCore 미설치 단독 기동 지원).
        ItemStack item = new ItemStack(material, safeAmount);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(Msg.parse(name, Map.of())
                    .decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE));
            List<Component> loreComponents = new ArrayList<>();
            for (String line : lore) {
                loreComponents.add(Msg.parse(line, Map.of())
                        .decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE));
            }
            meta.lore(loreComponents);
            try {
                meta.setEnchantmentGlintOverride(true);
            } catch (RuntimeException ignored) {
                // 구버전 호환 무시
            }
            meta.getPersistentDataContainer().set(PDC_MOB_MATERIAL, PersistentDataType.STRING, materialId);
            String model = config.materialModel(materialId);
            if (model != null && !model.isBlank()) {
                NamespacedKey key = NamespacedKey.fromString(model.trim());
                if (key != null) {
                    meta.setItemModel(key);
                }
            }
            item.setItemMeta(meta);
        }
        return item;
    }

    public boolean isMaterial(ItemStack item) {
        return materialId(item) != null;
    }

    /** 아이템의 재료 ID (ember_core 등), 아니면 null. */
    public String materialId(ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) {
            return null;
        }
        try {
            ItemMeta meta = item.getItemMeta();
            if (meta == null) {
                return null;
            }
            String id = meta.getPersistentDataContainer().get(PDC_MOB_MATERIAL, PersistentDataType.STRING);
            return id == null || id.isBlank() ? null : id.trim().toLowerCase(java.util.Locale.ROOT);
        } catch (RuntimeException ex) {
            return null;
        }
    }

    /** 아이템의 재료 → 보스 ID (ignis 등), 아니면 null. */
    public String materialBossId(ItemStack item) {
        String materialId = materialId(item);
        if (materialId == null) {
            return null;
        }
        BossType type = config.bossOfMaterialId(materialId);
        return type == null ? null : type.id();
    }

    public String materialIdForBoss(String bossId) {
        BossType type = BossType.byIdOrNull(bossId);
        return type == null ? null : config.bossMaterialId(type);
    }

    public String materialPlainName(String bossId) {
        BossType type = BossType.byIdOrNull(bossId);
        if (type == null) {
            return "";
        }
        String materialId = config.bossMaterialId(type);
        return Msg.plain(config.materialName(materialId), Map.of());
    }

    public RoyMobPlugin plugin() {
        return plugin;
    }
}
