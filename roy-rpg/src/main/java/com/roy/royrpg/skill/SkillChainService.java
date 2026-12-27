package com.roy.royrpg.skill;

import com.roy.royrpg.RoyRPGPlugin;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.entity.Player;

/**
 * 0.2.1 F 커맨드 체인 상태 저장소 (플레이어별).
 *
 * <ul>
 *   <li><b>스킬 모드 ON/OFF</b> — 기본값은 config {@code skills.f-chain.default-enabled}(기본 true).
 *       {@code Shift+F} 두 번({@code toggle-double-tap-ms} 이내) 또는 {@code /royrpg toggle}로 전환합니다.</li>
 *   <li><b>스킬 입력 대기(armed)</b> — 스킬 모드 ON에서 {@code F} 한 번을 누르면 {@code window-ms}(기본 2000ms) 동안 대기.
 *       대기 중 {@code F} → 1번 스킬, 좌클릭 → 2번 스킬, 우클릭 → 3번 예약 슬롯. 시간이 지나면 조용히 해제됩니다.</li>
 * </ul>
 */
public final class SkillChainService {
    private static final class State {
        /** null이면 config 기본값(default-enabled)을 따릅니다. */
        Boolean enabled;
        long armedUntilMillis;
        long lastShiftTapMillis;
    }

    private final RoyRPGPlugin plugin;
    private final Map<UUID, State> states = new ConcurrentHashMap<>();

    public SkillChainService(RoyRPGPlugin plugin) {
        this.plugin = plugin;
    }

    private State state(UUID playerId) {
        return states.computeIfAbsent(playerId, key -> new State());
    }

    public boolean isEnabled(Player player) {
        return player != null && isEnabled(player.getUniqueId());
    }

    public boolean isEnabled(UUID playerId) {
        State state = state(playerId);
        return state.enabled != null ? state.enabled : plugin.rpgConfig().fChainDefaultEnabled();
    }

    /** 스킬 모드를 명시적으로 켜거나 끕니다. 대기 상태는 초기화됩니다. */
    public boolean setEnabled(Player player, boolean enabled) {
        if (player == null) {
            return false;
        }
        State state = state(player.getUniqueId());
        state.enabled = enabled;
        state.armedUntilMillis = 0L;
        return enabled;
    }

    /** 스킬 모드 ON ↔ OFF. 반환값은 바뀐 뒤의 상태(enabled). */
    public boolean toggle(Player player) {
        return setEnabled(player, !isEnabled(player));
    }

    public boolean isArmed(Player player, long nowMillis) {
        return player != null && isArmed(player.getUniqueId(), nowMillis);
    }

    /** 지정 시각 기준 대기 중인지. 대기 시간이 지났으면 조용히 해제하고 false. */
    public boolean isArmed(UUID playerId, long nowMillis) {
        State state = states.get(playerId);
        if (state == null || state.armedUntilMillis <= 0L) {
            return false;
        }
        if (nowMillis >= state.armedUntilMillis) {
            state.armedUntilMillis = 0L;
            return false;
        }
        return true;
    }

    /** 대기 종료까지 남은 밀리초(대기 중이 아니면 0). */
    public long armedRemainingMillis(Player player, long nowMillis) {
        if (player == null) {
            return 0L;
        }
        State state = states.get(player.getUniqueId());
        if (state == null || state.armedUntilMillis <= 0L) {
            return 0L;
        }
        return Math.max(0L, state.armedUntilMillis - nowMillis);
    }

    /** 스킬 입력 대기 시작 (window-ms 동안). */
    public void arm(Player player, long nowMillis) {
        if (player == null) {
            return;
        }
        State state = state(player.getUniqueId());
        state.armedUntilMillis = nowMillis + plugin.rpgConfig().fChainWindowMillis();
    }

    public void disarm(Player player) {
        if (player == null) {
            return;
        }
        State state = states.get(player.getUniqueId());
        if (state != null) {
            state.armedUntilMillis = 0L;
        }
    }

    /**
     * Shift+F 탭을 기록합니다.
     *
     * @return 직전 탭과 {@code toggle-double-tap-ms} 이내의 두 번째 탭이면 true (더블탭 성립, 기록 초기화)
     */
    public boolean registerShiftFTap(Player player, long nowMillis) {
        if (player == null) {
            return false;
        }
        State state = state(player.getUniqueId());
        long window = plugin.rpgConfig().fChainToggleDoubleTapMillis();
        long elapsed = nowMillis - state.lastShiftTapMillis;
        if (state.lastShiftTapMillis > 0L && elapsed >= 0L && elapsed <= window) {
            state.lastShiftTapMillis = 0L;
            return true;
        }
        state.lastShiftTapMillis = nowMillis;
        return false;
    }

    public void clearPlayer(UUID playerId) {
        states.remove(playerId);
    }

    public void clearAll() {
        states.clear();
    }
}
