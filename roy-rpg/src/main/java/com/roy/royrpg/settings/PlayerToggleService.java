package com.roy.royrpg.settings;

import com.roy.royrpg.RoyRPGPlugin;
import com.roy.royrpg.db.RoyRpgDatabase;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.bukkit.entity.Player;

/**
 * 0.4.0 개인별 ON/OFF 토글 저장소 — 사이드바·XP 보스바.
 * 기본값은 모두 ON이고, {@code royrpg_player_settings} 테이블에 플레이어별로 저장합니다.
 * ({@code /roy} → 내 설정 GUI에서 딸깍 전환)
 */
public final class PlayerToggleService {
    private record Toggles(boolean sidebar, boolean xpBar) {
    }

    private static final Toggles DEFAULT = new Toggles(true, true);

    private final RoyRPGPlugin plugin;
    private final Map<UUID, Toggles> cache = new HashMap<>();

    public PlayerToggleService(RoyRPGPlugin plugin) {
        this.plugin = plugin;
    }

    public void load(Player player) {
        if (player == null) {
            return;
        }
        load(player.getUniqueId());
    }

    public void load(UUID playerId) {
        if (playerId == null) {
            return;
        }
        RoyRpgDatabase.PlayerSettingsRow row = plugin.database().loadSettings(playerId);
        cache.put(playerId, row == null ? DEFAULT : new Toggles(row.sidebar(), row.xpBar()));
    }

    public void unload(UUID playerId) {
        cache.remove(playerId);
    }

    public boolean sidebarEnabled(UUID playerId) {
        return cache.getOrDefault(playerId, DEFAULT).sidebar();
    }

    public boolean xpBarEnabled(UUID playerId) {
        return cache.getOrDefault(playerId, DEFAULT).xpBar();
    }

    /** 사이드바 개인 토글. 반환값은 바뀐 뒤의 상태(ON=true). */
    public boolean toggleSidebar(Player player) {
        if (player == null) {
            return false;
        }
        boolean next = !sidebarEnabled(player.getUniqueId());
        setSidebar(player.getUniqueId(), next);
        return next;
    }

    /** XP 보스바 개인 토글. 반환값은 바뀐 뒤의 상태(ON=true). */
    public boolean toggleXpBar(Player player) {
        if (player == null) {
            return false;
        }
        boolean next = !xpBarEnabled(player.getUniqueId());
        setXpBar(player.getUniqueId(), next);
        return next;
    }

    public void setSidebar(UUID playerId, boolean enabled) {
        Toggles current = cache.getOrDefault(playerId, DEFAULT);
        cache.put(playerId, new Toggles(enabled, current.xpBar()));
        persist(playerId);
    }

    public void setXpBar(UUID playerId, boolean enabled) {
        Toggles current = cache.getOrDefault(playerId, DEFAULT);
        cache.put(playerId, new Toggles(current.sidebar(), enabled));
        persist(playerId);
    }

    private void persist(UUID playerId) {
        Toggles current = cache.getOrDefault(playerId, DEFAULT);
        plugin.database().saveSettings(playerId, current.sidebar(), current.xpBar());
    }
}
