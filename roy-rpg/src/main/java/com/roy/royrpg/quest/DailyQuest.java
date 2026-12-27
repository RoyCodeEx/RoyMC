package com.roy.royrpg.quest;

/**
 * 0.5.0 개인 일일 퀘스트 1개. 하루 2개(슬롯 1 = 사냥 고정, 슬롯 2 = 채집/농사 랜덤)가 생성됩니다.
 */
public final class DailyQuest {
    private final int slot;
    private final QuestType type;
    private final String targetId;
    private final String targetName;
    private final int goal;
    private final int reward;
    private int progress;
    private boolean claimed;
    /** 0.8.0: WAVE_CLEAR 퀘스트용 도전장의 뿔피리를 이미 지급했는지 (DB horn_granted 플래그). */
    private boolean hornGranted;

    public DailyQuest(int slot, QuestType type, String targetId, String targetName,
                      int goal, int reward, int progress, boolean claimed) {
        this(slot, type, targetId, targetName, goal, reward, progress, claimed, false);
    }

    public DailyQuest(int slot, QuestType type, String targetId, String targetName,
                      int goal, int reward, int progress, boolean claimed, boolean hornGranted) {
        this.slot = slot;
        this.type = type;
        this.targetId = targetId;
        this.targetName = targetName;
        this.goal = Math.max(1, goal);
        this.reward = Math.max(1, reward);
        this.progress = Math.max(0, Math.min(this.goal, progress));
        this.claimed = claimed;
        this.hornGranted = hornGranted;
    }

    public int slot() {
        return slot;
    }

    public QuestType type() {
        return type;
    }

    public String targetId() {
        return targetId;
    }

    public String targetName() {
        return targetName;
    }

    public int goal() {
        return goal;
    }

    public int reward() {
        return reward;
    }

    public int progress() {
        return progress;
    }

    void setProgress(int progress) {
        this.progress = Math.max(0, Math.min(goal, progress));
    }

    public boolean claimed() {
        return claimed;
    }

    void setClaimed(boolean claimed) {
        this.claimed = claimed;
    }

    /** 0.8.0: WAVE_CLEAR 퀘스트 뿔피리 지급 플래그. */
    public boolean hornGranted() {
        return hornGranted;
    }

    void setHornGranted(boolean hornGranted) {
        this.hornGranted = hornGranted;
    }

    /** 목표 달성 여부 (보상 수령 가능 상태). */
    public boolean completed() {
        return progress >= goal;
    }

    /** 목표 달성했고 아직 보상을 받지 않은 상태 — "완료 가능 (게시판으로!)". */
    public boolean claimable() {
        return completed() && !claimed;
    }

    /** 상태 문구: 진행 중 / 완료 가능 / 수령 완료. */
    public String statusLabel() {
        if (claimed) {
            return "수령 완료";
        }
        if (completed()) {
            return "완료 가능";
        }
        return "진행 중";
    }
}
