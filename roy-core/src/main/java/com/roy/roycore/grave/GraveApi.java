package com.roy.roycore.grave;

import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * 1.8.2 자체 묘비 공개 API — {@code RoyCorePlugin.getGraveApi()}로 노출합니다.
 *
 * <p>RoyRPG(탑 제외·텔레포트 차단 훅)과 RoyVisual 0.2.2(개인 전용 추적 방향 홀로그램)가 사용합니다.
 * RoyVisual이 없어도 RoyCore 단독으로 묘비·actionbar 추적은 정상 동작합니다.</p>
 */
public interface GraveApi {
    /** 묘비 기능이 활성(설정 ON + GravesX 미감지)인지. */
    boolean isEnabled();

    /** 플레이어의 OPEN 묘비 수(전 월드 합). */
    int openCount(UUID ownerId);

    /** GUI/명령으로 추적 중인 묘비(없으면 null). RoyVisual 추적 홀로그램의 대상 조회용. */
    GraveTarget trackingTarget(UUID playerId);

    /** 추적 대상이 바뀌거나 해제(회수·만료·도착·off·월드 변경)될 때 즉시 호출되는 훅. */
    void setTrackingHook(Consumer<UUID> onTrackingChanged);

    /** 추적 홀로그램 사용 여부(graves.tracker.visual-hologram). */
    boolean visualTrackingEnabled();

    /** 묘비 생성 제외 훅(예: RoyRPG 무한의 탑 참가자). key가 같으면 덮어씁니다. */
    void registerExclusion(String key, Predicate<UUID> excluded);

    /** 귀환 주문서 텔레포트 차단 훅(예: RoyRPG 탑 참가자). */
    void registerTeleportBlocker(String key, Predicate<UUID> blocked);
}
