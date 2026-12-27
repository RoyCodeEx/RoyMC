package com.roy.royrpg.skill;

import com.roy.royrpg.skill.SkillService.SkillSlot;

/**
 * 0.2.1 F 커맨드 체인 입력 슬롯.
 *
 * <p>{@code F} 한 번(대기) → {@code F}(FIRST) / 좌클릭(SECOND) / 우클릭(THIRD).
 * THIRD(우클릭)는 예약 슬롯으로, 현재는 스킬이 없어 "3번 스킬 슬롯이 비어 있습니다." 안내만 냅니다.
 * 향후 세 번째 스킬이 추가되면 이 enum의 {@link #skillSlot()} 연결과
 * {@link SkillService#tryCastSlot(org.bukkit.entity.Player, ChainSlot)}만 확장하면 됩니다.</p>
 */
public enum ChainSlot {
    /** F — 1번 스킬 */
    FIRST("F", 0, SkillSlot.FIRST),
    /** 좌클릭 — 2번 스킬 */
    SECOND("좌클릭", 1, SkillSlot.SECOND),
    /** 우클릭 — 3번 스킬 예약 슬롯 (아직 비어 있음) */
    THIRD("우클릭", 2, null);

    private final String inputLabel;
    private final int index;
    private final SkillSlot skillSlot;

    ChainSlot(String inputLabel, int index, SkillSlot skillSlot) {
        this.inputLabel = inputLabel;
        this.index = index;
        this.skillSlot = skillSlot;
    }

    public String inputLabel() {
        return inputLabel;
    }

    public int index() {
        return index;
    }

    /** 이 체인 슬롯에 연결된 스킬 슬롯. 아직 스킬이 없는 예약 슬롯이면 null. */
    public SkillSlot skillSlot() {
        return skillSlot;
    }

    /** 이 체인 슬롯에 발동할 스킬이 있는지. */
    public boolean hasSkill() {
        return skillSlot != null;
    }
}
