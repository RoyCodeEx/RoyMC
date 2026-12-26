package com.roy.royrpg.combat;

import com.roy.royrpg.RoyRPGPlugin;
import com.roy.royrpg.enchants.SpecialEnchant;
import java.util.Collection;
import java.util.EnumSet;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Projectile;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

/**
 * 007 §1-2: launchProjectile은 EntityShootBowEvent를 발생시키지 않으므로
 * 발사 훅 공통 헬퍼로 화살 PDC에 쏜 유형과 인챈트 목록을 기록합니다.
 */
public final class ProjectileTagger {
    public static final String KIND_NORMAL = "NORMAL";
    public static final String KIND_SKILL_BACKSHOT = "SKILL_BACKSHOT";

    private final NamespacedKey kindKey;
    private final NamespacedKey enchantsKey;
    private final NamespacedKey pierceKey;

    public ProjectileTagger(RoyRPGPlugin plugin) {
        this.kindKey = plugin.key("shot_kind");
        this.enchantsKey = plugin.key("shot_enchants");
        this.pierceKey = plugin.key("shot_pierce");
    }

    public void tag(Projectile projectile, String kind, Collection<SpecialEnchant> enchants, boolean pierce) {
        if (projectile == null) {
            return;
        }
        PersistentDataContainer pdc = projectile.getPersistentDataContainer();
        pdc.set(kindKey, PersistentDataType.STRING, kind == null ? KIND_NORMAL : kind);
        StringBuilder csv = new StringBuilder();
        if (enchants != null) {
            for (SpecialEnchant enchant : enchants) {
                if (!csv.isEmpty()) {
                    csv.append(',');
                }
                csv.append(enchant.id());
            }
        }
        pdc.set(enchantsKey, PersistentDataType.STRING, csv.toString());
        if (pierce) {
            pdc.set(pierceKey, PersistentDataType.BYTE, (byte) 1);
        }
    }

    public String kind(Projectile projectile) {
        if (projectile == null) {
            return null;
        }
        return projectile.getPersistentDataContainer().get(kindKey, PersistentDataType.STRING);
    }

    public EnumSet<SpecialEnchant> enchants(Projectile projectile) {
        EnumSet<SpecialEnchant> set = EnumSet.noneOf(SpecialEnchant.class);
        if (projectile == null) {
            return set;
        }
        String csv = projectile.getPersistentDataContainer().get(enchantsKey, PersistentDataType.STRING);
        if (csv == null || csv.isBlank()) {
            return set;
        }
        for (String part : csv.split(",")) {
            SpecialEnchant enchant = SpecialEnchant.fromId(part);
            if (enchant != null) {
                set.add(enchant);
            }
        }
        return set;
    }

    public boolean isPierce(Projectile projectile) {
        if (projectile == null) {
            return false;
        }
        Byte value = projectile.getPersistentDataContainer().get(pierceKey, PersistentDataType.BYTE);
        return value != null && value != 0;
    }
}
