package com.roy.roycore.title;

import com.roy.roycore.RoyCorePlugin;
import io.papermc.paper.chat.ChatRenderer;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

/**
 * RoyCore 1.8.1 — 칭호 표시 리스너.
 *
 * <ul>
 *   <li>접속({@link #onJoin}) → 기본 칭호·상태 조건 점검 + 탭 리스트 갱신.</li>
 *   <li>채팅({@link #onChat}) → 기존 렌더러(다른 플러그인 포맷 포함)를 그대로 두고
 *       이름 앞에만 {@code [칭호] } 접두사를 깔끔하게 붙입니다. 칭호 미착용 시 무변경.</li>
 * </ul>
 */
public final class TitleListener implements Listener {
    private final RoyCorePlugin plugin;
    private final TitleService service;

    public TitleListener(RoyCorePlugin plugin, TitleService service) {
        this.plugin = plugin;
        this.service = service;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        try {
            service.checkJoin(event.getPlayer());
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("칭호 접속 점검 중 오류: " + ex.getMessage());
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onChat(AsyncChatEvent event) {
        if (!service.enabled()) {
            return;
        }
        Player player = event.getPlayer();
        if (player == null) {
            return;
        }
        Component prefix = service.chatPrefix(player.getUniqueId());
        if (prefix == null) {
            return;
        }
        ChatRenderer previous = event.renderer();
        event.renderer((source, sourceDisplayName, message, viewer) ->
                prefix.append(previous.render(source, sourceDisplayName, message, viewer)));
    }
}
