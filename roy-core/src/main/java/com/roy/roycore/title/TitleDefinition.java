package com.roy.roycore.title;

import org.bukkit.Material;

/**
 * RoyCore 1.8.1 — 업적 칭호 정의 1종 (config.yml {@code titles.definitions.<id>}).
 *
 * @param id               칭호 id (newcomer, homeowner …)
 * @param display          표시 이름(MiniMessage, 예: {@code 🌱 새싹 모험가})
 * @param condition        해금 조건 설명(미해금 GUI 로어)
 * @param icon             해금 시 GUI 아이콘 재질
 * @param defaultUnlocked  최초 접속 시 기본 지급 여부(newcomer)
 */
public record TitleDefinition(
        String id,
        String display,
        String condition,
        Material icon,
        boolean defaultUnlocked
) {
}
