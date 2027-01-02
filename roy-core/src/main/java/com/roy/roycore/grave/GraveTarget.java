package com.roy.roycore.grave;

/**
 * 1.8.2 추적 시각화(RoyVisual 0.2.2)용 추적 대상 스냅샷.
 * 좌표·월드·라벨·만료 시각만 담으며 개인 정보(아이템 내용)는 노출하지 않습니다.
 */
public record GraveTarget(
        long id,
        String world,
        int x,
        int y,
        int z,
        String ownerName,
        boolean xpOnly,
        int stacks,
        int xp,
        long expiresAt
) {
}
