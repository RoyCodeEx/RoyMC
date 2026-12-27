package com.roy.royrpg.quest;

import java.util.List;
import java.util.Locale;
import org.bukkit.Material;

/**
 * 0.5.0 일일 퀘스트 종류.
 *
 * <ul>
 *   <li>슬롯 1(고정): {@link #HUNT} 사냥 — Frontier 월드에서만 집계</li>
 *   <li>슬롯 2(랜덤): {@link #MINING} · {@link #LUMBER} · {@link #FISHING} · {@link #FARMING} 중 1개</li>
 * </ul>
 *
 * <p>사냥·광석·벌목·낚시는 <b>Frontier 월드에서만</b> 인정되고, 농사는 <b>분리 월드(worlds.disabled)를 제외한
 * 모든 허용 월드</b>에서 인정됩니다.</p>
 *
 * <p>0.7.0: {@link #ELITE_HUNT} 정예 토벌 — 슬롯 2 랜덤 풀에 {@code quests.daily.elite-bounty-chance}(기본 40%) 확률로 포함.
 * 목표 1마리(정예), 보상 5~7코인. Frontier에서 나침반과 함께 현상수배로 진행합니다.</p>
 *
 * <p>0.8.0: {@link #WAVE_CLEAR} 웨이브 돌파 — {@code quests.daily.include-wave-quest}(기본 true)면 슬롯 2 랜덤 후보에 포함.
 * 생성 시 해당 플레이어에게 도전장의 뿔피리 1개를 자동 지급(DB horn_granted 플래그로 중복 지급 방지),
 * Frontier Wave를 클리어하면 진행도 +1. 목표 1 · 보상 5~7코인.</p>
 */
public enum QuestType {
    HUNT("HUNT", "사냥", "적대 몬스터", "hostile_mobs", Material.IRON_SWORD, true),
    MINING("MINING", "채집 · 광석", "광석", "ore", Material.IRON_PICKAXE, true),
    LUMBER("LUMBER", "채집 · 벌목", "원목", "log", Material.IRON_AXE, true),
    FISHING("FISHING", "채집 · 낚시", "물고기", "fish", Material.FISHING_ROD, true),
    FARMING("FARMING", "농사", "다 자란 작물", "crop", Material.WHEAT, false),
    ELITE_HUNT("ELITE_HUNT", "정예 토벌", "정예 몬스터", "elite", Material.COMPASS, true),
    WAVE_CLEAR("WAVE_CLEAR", "웨이브 돌파", "Frontier 웨이브", "wave", Material.GOAT_HORN, true);

    /** 슬롯 2에서 랜덤으로 뽑히는 기본 후보 (채집 3종 + 농사). WAVE_CLEAR는 설정으로 추가됩니다. */
    public static final List<QuestType> SLOT2_POOL = List.of(MINING, LUMBER, FISHING, FARMING);

    private final String id;
    private final String displayName;
    private final String defaultTargetName;
    private final String targetId;
    private final Material icon;
    private final boolean frontierOnly;

    QuestType(String id, String displayName, String defaultTargetName, String targetId,
              Material icon, boolean frontierOnly) {
        this.id = id;
        this.displayName = displayName;
        this.defaultTargetName = defaultTargetName;
        this.targetId = targetId;
        this.icon = icon;
        this.frontierOnly = frontierOnly;
    }

    public String id() {
        return id;
    }

    public String displayName() {
        return displayName;
    }

    public String defaultTargetName() {
        return defaultTargetName;
    }

    public String targetId() {
        return targetId;
    }

    public Material icon() {
        return icon;
    }

    /** true면 Frontier 월드에서만 집계됩니다(HUNT · MINING · LUMBER · FISHING · ELITE_HUNT · WAVE_CLEAR). */
    public boolean frontierOnly() {
        return frontierOnly;
    }

    /** config 키(소문자 id). */
    public String configKey() {
        return id.toLowerCase(Locale.ROOT);
    }

    public static QuestType fromId(String raw) {
        if (raw == null) {
            return null;
        }
        String upper = raw.trim().toUpperCase(Locale.ROOT);
        for (QuestType type : values()) {
            if (type.id.equals(upper)) {
                return type;
            }
        }
        return null;
    }
}
