package com.roy.roycore.util;

import com.roy.roycore.RoyCorePlugin;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.NamespacedKey;
import org.bukkit.plugin.Plugin;

/**
 * Shared NamespacedKey helper. RoyRPG / RoyVisual can reuse core keys or create
 * additional keys through {@link #get(String)} so the namespace stays consistent.
 */
public final class RoyCoreKeys {
    private final RoyCorePlugin plugin;
    private final Map<String, NamespacedKey> cache = new ConcurrentHashMap<>();

    public RoyCoreKeys(RoyCorePlugin plugin) {
        this.plugin = plugin;
    }

    /** Returns a cached roycore-namespaced key. */
    public NamespacedKey get(String key) {
        return cache.computeIfAbsent(key, name -> new NamespacedKey(plugin, name));
    }

    /** Helper for sibling plugins to create keys under their own namespace. */
    public static NamespacedKey of(Plugin owner, String key) {
        return new NamespacedKey(owner, key);
    }

    /** Legacy 1.0.0 key name, kept for API compatibility (no longer used by the block portal). */
    public NamespacedKey portalItem() {
        return get("portal_item");
    }

    /** PDC tag carried by every temporary town-portal entity (pair id). */
    public NamespacedKey portalDisplay() {
        return get("portal_display");
    }

    /** Legacy 1.0.0 key name, kept for API compatibility. */
    public NamespacedKey portalId() {
        return get("portal_id");
    }

    /** PDC tag for the 1-time return scroll item (귀환 주문서). */
    public NamespacedKey portalScroll() {
        return get("portal_scroll");
    }

    /** PDC tag for the reusable personal town portal item (마을 포탈). */
    public NamespacedKey townPortal() {
        return get("town_portal");
    }

    /** PDC tag on town-portal entities telling which end they belong to ("field" / "town"). */
    public NamespacedKey portalEnd() {
        return get("portal_end");
    }

    public NamespacedKey attendanceCoin() {
        return get("attendance_coin");
    }

    public NamespacedKey attendanceCoinValue() {
        return get("attendance_coin_value");
    }

    /** 1.5.1: 고정 출석 상점 NPC 표식 (roycore:shop_npc). */
    public NamespacedKey shopNpc() {
        return get("shop_npc");
    }

    /** 1.6.0: 개인 금고 TextDisplay 표식 (roycore:vault_display · 값 = 대상 블록 좌표/재질 문자열). */
    public NamespacedKey vaultDisplay() {
        return get("vault_display");
    }
}
