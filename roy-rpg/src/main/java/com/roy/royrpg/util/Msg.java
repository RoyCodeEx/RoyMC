package com.roy.royrpg.util;

import com.roy.royrpg.RoyRPGPlugin;
import java.util.Map;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;

/** MiniMessage helper: reads messages from config.yml with {placeholder} substitution. */
public final class Msg {
    private static final MiniMessage MM = MiniMessage.miniMessage();
    private static final PlainTextComponentSerializer PLAIN = PlainTextComponentSerializer.plainText();

    private Msg() {
    }

    public static Component parse(String raw, Map<String, String> placeholders) {
        String input = raw == null ? "" : raw;
        if (placeholders != null) {
            for (Map.Entry<String, String> entry : placeholders.entrySet()) {
                String value = entry.getValue() == null ? "" : entry.getValue();
                input = input.replace("{" + entry.getKey() + "}", value);
            }
        }
        try {
            return MM.deserialize(input);
        } catch (RuntimeException ex) {
            return Component.text(input);
        }
    }

    /** 색상 코드 없는 일반 텍스트 (메시지 안에 다른 메시지를 끼워 넣을 때 사용). */
    public static String plain(Component component) {
        return component == null ? "" : PLAIN.serialize(component);
    }

    public static Component prefix(RoyRPGPlugin plugin) {
        return parse(plugin.getConfig().getString("messages.prefix",
                "<gradient:#7f5af0:#2cb67d><bold>RoyRPG</bold></gradient> <dark_gray>»</dark_gray> "), Map.of());
    }

    /** config {@code messages.<key>} 원문 템플릿 문자열 (없으면 fallback). */
    public static String template(RoyRPGPlugin plugin, String key, String fallback) {
        String raw = plugin.getConfig().getString("messages." + key, null);
        return raw == null ? fallback : raw;
    }

    public static Component raw(RoyRPGPlugin plugin, String key, Map<String, String> placeholders) {
        String template = plugin.getConfig().getString("messages." + key,
                "<red>[누락된 메시지: " + key + "]</red>");
        return parse(template, placeholders);
    }

    public static void send(org.bukkit.command.CommandSender sender, RoyRPGPlugin plugin, String key, Map<String, String> placeholders) {
        if (sender == null) {
            return;
        }
        sender.sendMessage(prefix(plugin).append(Component.space()).append(raw(plugin, key, placeholders)));
    }

    public static void sendRaw(org.bukkit.command.CommandSender sender, RoyRPGPlugin plugin, String template, Map<String, String> placeholders) {
        if (sender == null) {
            return;
        }
        sender.sendMessage(prefix(plugin).append(Component.space()).append(parse(template, placeholders)));
    }

    public static void actionBar(org.bukkit.entity.Player player, RoyRPGPlugin plugin, String key, Map<String, String> placeholders) {
        if (player == null || !player.isOnline()) {
            return;
        }
        player.sendActionBar(raw(plugin, key, placeholders));
        // 0.2.0: 스킬 HUD가 곧바로 덮어쓰지 않도록 잠시 보류시킵니다.
        if (plugin != null && plugin.skillHud() != null) {
            plugin.skillHud().hold(player);
        }
    }

    public static void actionBarRaw(org.bukkit.entity.Player player, String template, Map<String, String> placeholders) {
        if (player == null || !player.isOnline()) {
            return;
        }
        player.sendActionBar(parse(template, placeholders));
        RoyRPGPlugin plugin = RoyRPGPlugin.instanceOrNull();
        if (plugin != null && plugin.skillHud() != null) {
            plugin.skillHud().hold(player);
        }
    }
}
