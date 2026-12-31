package com.roy.roycore.util;

import java.util.Map;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;

/** MiniMessage parsing helper with simple {key} placeholder substitution. */
public final class Text {
    private static final MiniMessage MINI_MESSAGE = MiniMessage.miniMessage();

    private Text() {
    }

    public static Component parse(String raw) {
        return parse(raw, Map.of());
    }

    public static Component parse(String raw, Map<String, String> placeholders) {
        String input = raw == null ? "" : raw;
        for (Map.Entry<String, String> entry : placeholders.entrySet()) {
            String value = entry.getValue() == null ? "" : entry.getValue();
            input = input.replace("{" + entry.getKey() + "}", value);
        }
        try {
            return MINI_MESSAGE.deserialize(input);
        } catch (RuntimeException ex) {
            // 잘못된 MiniMessage 태그가 있어도 채팅/명령이 죽지 않도록 일반 텍스트로 대체합니다.
            return Component.text(input);
        }
    }

    public static String plain(Component component) {
        return component == null ? "" : PlainTextComponentSerializer.plainText().serialize(component);
    }

    /**
     * 사용자가 입력한 글(방명록 등)을 메시지 자리표시자에 끼워 넣을 때
     * MiniMessage 태그로 해석되지 않도록 이스케이프합니다.
     */
    public static String escapeTags(String input) {
        return input == null ? "" : MINI_MESSAGE.escapeTags(input);
    }
}
