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

    /** 1.7.0: 구역 지정 막대 표식 (roycore:zone_wand). */
    public NamespacedKey zoneWand() {
        return get("zone_wand");
    }

    /** 1.7.0: 구역 방문권 표식 (roycore:zone_ticket = "1"). */
    public NamespacedKey zoneTicket() {
        return get("zone_ticket");
    }

    /** 1.7.0: 방문권이 가리키는 구역 id (roycore:zone_ticket_zone). */
    public NamespacedKey zoneTicketZone() {
        return get("zone_ticket_zone");
    }

    /** 1.7.0: 방문권 발급자(구역 주인) UUID (roycore:zone_ticket_issuer). */
    public NamespacedKey zoneTicketIssuer() {
        return get("zone_ticket_issuer");
    }

    /** 1.7.0: 방문권 고유 id — DB 1회용 기록과 대조 (roycore:zone_ticket_uid). */
    public NamespacedKey zoneTicketUid() {
        return get("zone_ticket_uid");
    }

    /** 1.8.1: 낚은 물고기 길이(cm, DOUBLE) — roycore:fish_length_cm. */
    public NamespacedKey fishLengthCm() {
        return get("fish_length_cm");
    }

    /** 1.8.1: 낚은 물고기 어종 id(COD/SALMON/TROPICAL_FISH/PUFFERFISH) — roycore:fish_species. */
    public NamespacedKey fishSpecies() {
        return get("fish_species");
    }

    /** 1.8.1: 낚은 사람 UUID 문자열 — roycore:fish_catcher. */
    public NamespacedKey fishCatcher() {
        return get("fish_catcher");
    }
}
