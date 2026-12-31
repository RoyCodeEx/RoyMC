package com.roy.roymob.util;

import com.roy.roymob.RoyMobPlugin;
import java.util.Map;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.command.CommandSender;

/** RoyMob 메시지 유틸 — MiniMessage 파싱 + {키} 치환 + config messages.* 조회. */
public final class Msg {
    private static final MiniMessage MM = MiniMessage.miniMessage();
    private static final PlainTextComponentSerializer PLAIN = PlainTextComponentSerializer.plainText();

    private Msg() {
    }

    public static Component parse(String template, Map<String, String> placeholders) {
        String text = template == null ? "" : template;
        if (placeholders != null) {
            for (Map.Entry<String, String> e : placeholders.entrySet()) {
                if (e.getKey() != null && e.getValue() != null) {
                    text = text.replace("{" + e.getKey() + "}", e.getValue());
                }
            }
        }
        return MM.deserialize(text);
    }

    public static String plain(Component component) {
        return component == null ? "" : PLAIN.serialize(component);
    }

    public static String plain(String template, Map<String, String> placeholders) {
        return plain(parse(template, placeholders));
    }

    public static String template(RoyMobPlugin plugin, String key, String fallback) {
        String raw = plugin.getConfig().getString("messages." + key, null);
        return raw == null ? fallback : raw;
    }

    /** config {@code messages.<key>} 를 prefix 와 함께 보냅니다. */
    public static void send(CommandSender target, RoyMobPlugin plugin, String key, Map<String, String> placeholders) {
        if (target == null) {
            return;
        }
        String tpl = template(plugin, key, key);
        String prefix = plugin.getConfig().getString("messages.prefix", "");
        target.sendMessage(parse(prefix + tpl, placeholders));
    }

    /** prefix 없이 원문 템플릿을 보냅니다. */
    public static void raw(CommandSender target, RoyMobPlugin plugin, String key, Map<String, String> placeholders) {
        if (target == null) {
            return;
        }
        target.sendMessage(parse(template(plugin, key, key), placeholders));
    }
}
