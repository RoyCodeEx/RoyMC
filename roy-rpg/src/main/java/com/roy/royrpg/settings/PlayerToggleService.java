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
 * 0.7.0: 스킬 모드(F 체인) 마지막 저장값 skill_mode(기본 0=OFF) 추가 —
 *        최초 접속은 OFF이고, 이후에는 접속 때마다 마지막 저장값을 따릅니다.
 * 기본값은(스킬 모드를 제외하면) 모두 ON이고, {@code royrpg_player_settings} 테이블에 플레이어별로 저장합니다.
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
                           boolean sbQuests, boolean sbParty, boolean skillMode) {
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
                case JOB -> new Toggles(sidebar, xpBar, value, sbSkill, sbCoins, sbQuests, sbParty, skillMode);
                case SKILL -> new Toggles(sidebar, xpBar, sbJob, value, sbCoins, sbQuests, sbParty, skillMode);
                case COINS -> new Toggles(sidebar, xpBar, sbJob, sbSkill, value, sbQuests, sbParty, skillMode);
                case QUESTS -> new Toggles(sidebar, xpBar, sbJob, sbSkill, sbCoins, value, sbParty, skillMode);
                case PARTY -> new Toggles(sidebar, xpBar, sbJob, sbSkill, sbCoins, sbQuests, value, skillMode);
            };
        }

        Toggles withSkillMode(boolean value) {
            return new Toggles(sidebar, xpBar, sbJob, sbSkill, sbCoins, sbQuests, sbParty, value);
        }

        boolean anySbItem() {
            return sbJob || sbSkill || sbCoins || sbQuests || sbParty;
        }
    }

    private final RoyRPGPlugin plugin;
    private final Map<UUID, Toggles> cache = new HashMap<>();

    public PlayerToggleService(RoyRPGPlugin plugin) {
        this.plugin = plugin;
    }

    /** DB 행이 없는 신규 플레이어의 기본값 — 사이드바 항목은 모두 ON, 스킬 모드는 config 기본값(0.7.0 기본 OFF). */
    private Toggles defaultToggles() {
        return new Toggles(true, true, true, true, true, true, true, plugin.rpgConfig().fChainDefaultEnabled());
    }

    private Toggles current(UUID playerId) {
        Toggles toggles = cache.get(playerId);
        return toggles != null ? toggles : defaultToggles();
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
        cache.put(playerId, row == null ? defaultToggles() : new Toggles(
                row.sidebar(), row.xpBar(), row.sbJob(), row.sbSkill(), row.sbCoins(), row.sbQuests(), row.sbParty(),
                row.skillMode()));
    }

    public void unload(UUID playerId) {
        cache.remove(playerId);
    }

    public boolean sidebarEnabled(UUID playerId) {
        return current(playerId).sidebar();
    }

    public boolean xpBarEnabled(UUID playerId) {
        return current(playerId).xpBar();
    }

    /** 0.5.1: 사이드바 항목 하나(보조직업·스킬 모드·출석 코인·일일 퀘스트)의 표시 여부. */
    public boolean sidebarItemEnabled(UUID playerId, SidebarItem item) {
        if (item == null) {
            return false;
        }
        return current(playerId).sb(item);
    }

    /** 0.5.1: 사이드바에 표시할 항목이 하나라도 켜져 있는지. */
    public boolean anySidebarItemEnabled(UUID playerId) {
        return current(playerId).anySbItem();
    }

    /** 0.7.0: 저장된 스킬 모드(F 체인) 마지막 값. 최초 접속(DB 행 없음)은 config 기본값(OFF). */
    public boolean skillModeEnabled(UUID playerId) {
        return current(playerId).skillMode();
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

    /** 0.7.0: 스킬 모드 저장 토글. 반환값은 바뀐 뒤의 상태(ON=true). */
    public boolean toggleSkillMode(Player player) {
        if (player == null) {
            return false;
        }
        boolean next = !skillModeEnabled(player.getUniqueId());
        setSkillMode(player.getUniqueId(), next);
        return next;
    }

    public void setSidebar(UUID playerId, boolean enabled) {
        Toggles current = current(playerId);
        cache.put(playerId, new Toggles(enabled, current.xpBar(), current.sbJob(), current.sbSkill(),
                current.sbCoins(), current.sbQuests(), current.sbParty(), current.skillMode()));
        persist(playerId);
    }

    public void setXpBar(UUID playerId, boolean enabled) {
        Toggles current = current(playerId);
        cache.put(playerId, new Toggles(current.sidebar(), enabled, current.sbJob(), current.sbSkill(),
                current.sbCoins(), current.sbQuests(), current.sbParty(), current.skillMode()));
        persist(playerId);
    }

    /** 0.5.1: 사이드바 항목 하나의 표시 여부를 저장합니다. */
    public void setSidebarItem(UUID playerId, SidebarItem item, boolean enabled) {
        if (playerId == null || item == null) {
            return;
        }
        Toggles current = current(playerId);
        cache.put(playerId, current.withSb(item, enabled));
        persist(playerId);
    }

    /** 0.7.0: 스킬 모드(F 체인) 마지막 값을 저장합니다. 다음 접속·재시작 뒤에도 이 값을 따릅니다. */
    public void setSkillMode(UUID playerId, boolean enabled) {
        if (playerId == null) {
            return;
        }
        cache.put(playerId, current(playerId).withSkillMode(enabled));
        persist(playerId);
    }

    private void persist(UUID playerId) {
        Toggles current = current(playerId);
        plugin.database().saveSettings(playerId, current.sidebar(), current.xpBar(),
                current.sbJob(), current.sbSkill(), current.sbCoins(), current.sbQuests(), current.sbParty(),
                current.skillMode());
    }
}
