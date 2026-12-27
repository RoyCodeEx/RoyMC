package com.roy.royrpg.skill;

import com.roy.royrpg.skill.SkillService.SkillSlot;

/**
 * 0.2.1 F 커맨드 체인 입력 슬롯.
 *
 * <p>0.7.0 매핑 — {@code F} 한 번(대기) → <b>좌클릭 = 1번 스킬(FIRST)</b>, <b>우클릭 = 2번 스킬(SECOND)</b>,
 * <b>F = 보류(THIRD, 미발동)</b>. F→F 스킬은 아직 정하지 않아 대기만 조용히 해제합니다.
 * 향후 F→F 스킬이 정해지면 {@link #THIRD}의 {@link #skillSlot()}을 연결하고
 * {@link SkillService#tryCastSlot(org.bukkit.entity.Player, ChainSlot)}만 확장하면 됩니다.</p>
 */
public enum ChainSlot {
    /** 좌클릭 — 1번 스킬 (0.7.0: 기존 F에서 좌클릭으로 이동) */
    FIRST("좌클릭", 0, SkillSlot.FIRST),
    /** 우클릭 — 2번 스킬 (0.7.0: 기존 좌클릭에서 우클릭으로 이동) */
    SECOND("우클릭", 1, SkillSlot.SECOND),
    /** F — 0.7.0 보류(미발동) 슬롯. 스킬이 정해질 때까지 비워 둡니다. */
    THIRD("F", 2, null);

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
