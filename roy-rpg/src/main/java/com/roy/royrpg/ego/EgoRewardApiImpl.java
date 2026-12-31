package com.roy.royrpg.ego;

import com.roy.roymob.api.EgoRewardApi;
import com.roy.royrpg.RoyRPGPlugin;
import com.roy.royrpg.armor.ArmorItemFactory;
import com.roy.royrpg.armor.ArmorSlot;
import com.roy.royrpg.armor.LegendaryArmorService;
import com.roy.royrpg.armor.LegendaryArmorSet;
import com.roy.royrpg.util.Msg;
import java.util.Map;
import org.bukkit.inventory.ItemStack;

/**
 * 0.14.4: RoyMob 0.3.0 진(眞) 보스 확정 보상(0강 에고 무기) · 일반 보스 각성석 확률 드랍용 {@link EgoRewardApi} 구현.
 *
 * <p>RoyRPGPlugin 이 RoyMob 설치 시에만 {@code RoyMobHook.registerEgoRewardService} →
 * {@code RoyMobEgoRewardRegistrar} 를 거쳐 ServicesManager 에 등록합니다. (RoyMob 미설치 환경에서는 이 클래스가
 * 로드되지 않아 NoClassDefFoundError 가 없습니다.)</p>
 */
public final class EgoRewardApiImpl implements EgoRewardApi {
    private final RoyRPGPlugin plugin;

    public EgoRewardApiImpl(RoyRPGPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public ItemStack createEgoWeapon(String egoId, int enhancementLevel) {
        try {
            EgoWeapon def = EgoWeapon.byIdOrNull(egoId);
            if (def == null) {
                return null;
            }
            EgoService ego = plugin.egoService();
            if (ego == null) {
                return null;
            }
            int max = plugin.rpgConfig().egoMaxLevel(def.id());
            int level = Math.max(0, Math.min(max, enhancementLevel));
            // 미귀속(owner_uuid 빈 값) · 0강 에고 무기 — 첫 사용 시 귀속됩니다.
            return ego.items().createWeapon(def.id(), level, "");
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("EgoRewardApi.createEgoWeapon 실패: " + egoId + " — " + ex.getMessage());
            return null;
        }
    }

    @Override
    public ItemStack createAwakeningStone(int amount) {
        try {
            EgoService ego = plugin.egoService();
            if (ego == null) {
                return null;
            }
            int safe = Math.max(1, Math.min(64, amount));
            return ego.items().createItem(EgoItemFactory.ITEM_STONE, safe);
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("EgoRewardApi.createAwakeningStone 실패 — " + ex.getMessage());
            return null;
        }
    }

    @Override
    public String egoWeaponPlainName(String egoId, int enhancementLevel) {
        try {
            EgoWeapon def = EgoWeapon.byIdOrNull(egoId);
            EgoService ego = plugin.egoService();
            if (def == null || ego == null) {
                return null;
            }
            String plain = ego.items().swordPlainName(def.id());
            return enhancementLevel > 0 ? plain + " +" + enhancementLevel : plain;
        } catch (RuntimeException ex) {
            return null;
        }
    }

    @Override
    public ItemStack createLegendaryArmor(String bossId, String slotOrRandom) {
        try {
            LegendaryArmorSet set = LegendaryArmorSet.byBossIdOrNull(bossId);
            if (set == null) {
                return null;
            }
            ArmorSlot slot;
            if (slotOrRandom == null || slotOrRandom.isBlank() || "random".equalsIgnoreCase(slotOrRandom.trim())) {
                slot = ArmorSlot.random();
            } else {
                slot = ArmorSlot.resolveAlias(slotOrRandom);
                if (slot == null) {
                    return null;
                }
            }
            LegendaryArmorService armor = plugin.legendaryArmorService();
            if (armor == null) {
                return null;
            }
            return armor.items().create(set, slot);
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("EgoRewardApi.createLegendaryArmor 실패: boss=" + bossId
                    + " slot=" + slotOrRandom + " — " + ex.getMessage());
            return null;
        }
    }

    @Override
    public String legendaryArmorPlainName(ItemStack item) {
        try {
            LegendaryArmorService armor = plugin.legendaryArmorService();
            if (armor == null || item == null) {
                return null;
            }
            LegendaryArmorSet set = armor.items().armorSet(item);
            ArmorSlot slot = armor.items().armorSlot(item);
            if (set == null || slot == null) {
                return null;
            }
            return ArmorItemFactory.piecePlainName(set, slot);
        } catch (RuntimeException ex) {
            return null;
        }
    }

    @Override
    public String awakeningStonePlainName() {
        try {
            EgoService ego = plugin.egoService();
            if (ego == null) {
                return Msg.plain(Msg.parse("각성석", Map.of()));
            }
            return ego.items().itemPlainName(EgoItemFactory.ITEM_STONE);
        } catch (RuntimeException ex) {
            return "각성석";
        }
    }
}
