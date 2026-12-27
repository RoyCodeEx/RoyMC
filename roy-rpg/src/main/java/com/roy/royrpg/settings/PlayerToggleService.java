package com.roy.royrpg.settings;

import com.roy.royrpg.RoyRPGPlugin;
import com.roy.royrpg.db.RoyRpgDatabase;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.bukkit.entity.Player;

/**
 * 0.4.0 개인별 ON/OFF 토글 저장소 — 사이드바·XP 보스바.
 * 0.5.1: 사이드바 표시 항목 4개(보조직업·스킬 모드·출석 코인·일일 퀘스트)를
 * 항목별로 골라 끄고 켤 수 있습니다(기본 모두 ON).
 * 0.6.0: 사이드바 파티원 줄 토글 PARTY(sb_party, 기본 ON) 추가.
 * 기본값은 모두 ON이고, {@code royrpg_player_settings} 테이블에 플레이어별로 저장합니다.
 * ({@code /roy} → 내 설정 GUI에서 딸깍 전환)
 */
public final class PlayerToggleService {
    /** 0.5.1/0.6.0: 사이드바에 표시할 수 있는 항목 5개. */
    public enum SidebarItem {
        JOB("sb_job", "보조직업"),
        SKILL("sb_skill", "스킬 모드"),
        COINS("sb_coins", "출석 코인"),
        QUESTS("sb_quests", "일일 퀘스트"),
        PARTY("sb_party", "파티원");

        private final String column;
        private final String displayName;

        SidebarItem(String column, String displayName) {
            this.column = column;
            this.displayName = displayName;
        }

        /** DB 컬럼 이름. */
        public String column() {
            return column;
        }

        /** 한글 표시 이름. */
        public String displayName() {
            return displayName;
        }
    }

    private record Toggles(boolean sidebar, boolean xpBar, boolean sbJob, boolean sbSkill, boolean sbCoins,
                           boolean sbQuests, boolean sbParty) {
        boolean sb(SidebarItem item) {
            return switch (item) {
                case JOB -> sbJob;
                case SKILL -> sbSkill;
                case COINS -> sbCoins;
                case QUESTS -> sbQuests;
                case PARTY -> sbParty;
            };
        }

        Toggles withSb(SidebarItem item, boolean value) {
            return switch (item) {
                case JOB -> new Toggles(sidebar, xpBar, value, sbSkill, sbCoins, sbQuests, sbParty);
                case SKILL -> new Toggles(sidebar, xpBar, sbJob, value, sbCoins, sbQuests, sbParty);
                case COINS -> new Toggles(sidebar, xpBar, sbJob, sbSkill, value, sbQuests, sbParty);
                case QUESTS -> new Toggles(sidebar, xpBar, sbJob, sbSkill, sbCoins, value, sbParty);
                case PARTY -> new Toggles(sidebar, xpBar, sbJob, sbSkill, sbCoins, sbQuests, value);
            };
        }

        boolean anySbItem() {
            return sbJob || sbSkill || sbCoins || sbQuests || sbParty;
        }
    }

    private static final Toggles DEFAULT = new Toggles(true, true, true, true, true, true, true);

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
        cache.put(playerId, row == null ? DEFAULT : new Toggles(
                row.sidebar(), row.xpBar(), row.sbJob(), row.sbSkill(), row.sbCoins(), row.sbQuests(), row.sbParty()));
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

    /** 0.5.1: 사이드바 항목 하나(보조직업·스킬 모드·출석 코인·일일 퀘스트)의 표시 여부. */
    public boolean sidebarItemEnabled(UUID playerId, SidebarItem item) {
        if (item == null) {
            return false;
        }
        return cache.getOrDefault(playerId, DEFAULT).sb(item);
    }

    /** 0.5.1: 사이드바에 표시할 항목이 하나라도 켜져 있는지. */
    public boolean anySidebarItemEnabled(UUID playerId) {
        return cache.getOrDefault(playerId, DEFAULT).anySbItem();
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

    /** 0.5.1: 사이드바 항목 하나를 켜고 끕니다. 반환값은 바뀐 뒤의 상태(ON=true). */
    public boolean toggleSidebarItem(Player player, SidebarItem item) {
        if (player == null || item == null) {
            return false;
        }
        boolean next = !sidebarItemEnabled(player.getUniqueId(), item);
        setSidebarItem(player.getUniqueId(), item, next);
        return next;
    }

    public void setSidebar(UUID playerId, boolean enabled) {
        Toggles current = cache.getOrDefault(playerId, DEFAULT);
        cache.put(playerId, new Toggles(enabled, current.xpBar(), current.sbJob(), current.sbSkill(),
                current.sbCoins(), current.sbQuests(), current.sbParty()));
        persist(playerId);
    }

    public void setXpBar(UUID playerId, boolean enabled) {
        Toggles current = cache.getOrDefault(playerId, DEFAULT);
        cache.put(playerId, new Toggles(current.sidebar(), enabled, current.sbJob(), current.sbSkill(),
                current.sbCoins(), current.sbQuests(), current.sbParty()));
        persist(playerId);
    }

    /** 0.5.1: 사이드바 항목 하나의 표시 여부를 저장합니다. */
    public void setSidebarItem(UUID playerId, SidebarItem item, boolean enabled) {
        if (playerId == null || item == null) {
            return;
        }
        Toggles current = cache.getOrDefault(playerId, DEFAULT);
        cache.put(playerId, current.withSb(item, enabled));
        persist(playerId);
    }

    private void persist(UUID playerId) {
        Toggles current = cache.getOrDefault(playerId, DEFAULT);
        plugin.database().saveSettings(playerId, current.sidebar(), current.xpBar(),
                current.sbJob(), current.sbSkill(), current.sbCoins(), current.sbQuests(), current.sbParty());
    }
}
