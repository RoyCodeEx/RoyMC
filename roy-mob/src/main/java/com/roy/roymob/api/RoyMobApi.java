package com.roy.roymob.api;

import java.util.List;
import java.util.UUID;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/**
 * RoyMob 공개 API — Bukkit ServicesManager 로 등록됩니다.
 * RoyRPG 는 {@code Bukkit.getServicesManager().load(RoyMobApi.class)} 로 조회해
 * 무한의 탑 5/10층 보스 소환 · 전용 재료 지급 · 각성석 대체 스위치를 사용합니다.
 * (RoyMob 미설치 시 null → RoyRPG 는 기존 바닐라 보스로 안전 폴백)
 */
public interface RoyMobApi {
    /** RoyMob 플러그인 버전. */
    String version();

    /** 보스 ID 목록 (ignis · gigantos · ragnar · nivea). */
    List<String> bossIds();

    boolean isBossId(String bossId);

    /**
     * 보스를 소환합니다.
     *
     * @param bossId     ignis | gigantos | ragnar | nivea
     * @param location   소환 좌표
     * @param multiplier 동급 기본 스펙에 곱하는 공통 배율 (HP × multiplier · 공격력 × (1 + (multiplier-1)×factor))
     * @param source     출처 태그 (command | field | tower …)
     * @param dropReward 처치 시 전용 재료를 자체 드랍할지 (무한의 탑은 false — RoyRPG가 파티원 개인별 지급)
     * @return 소환된 엔티티 UUID (실패 시 null)
     */
    UUID spawnBoss(String bossId, Location location, double multiplier, String source, boolean dropReward);

    /**
     * 0.3.0: 등급을 지정해 보스를 소환합니다.
     *
     * @param tier {@code "true"} = 진(眞) 보스(HP 1024 · 공격력 24 · 방어 14 · SCALE 3.0 · 패턴 주기 34틱 · 피해 ×1.35 ·
     *             DARK_PURPLE 발광 · 보라 보스바 · 2배 오라 · 확정 에고 무기 보상) · 그 외({@code "normal"}) = 기존 일반 보스.
     * @return 소환된 엔티티 UUID (실패 시 null)
     */
    UUID spawnBoss(String bossId, Location location, double multiplier, String source, boolean dropReward, String tier);

    /** 0.3.0: 보스 표시 이름(색 제거) — {@code trueBoss} 면 진(眞) 보스 이름(예: {@code [진] 염화의 군주 이그니스}). */
    String bossPlainName(String bossId, boolean trueBoss);

    /** 0.3.0: 이 활성 보스의 등급("true"/"normal"), 없으면 null. */
    String bossTier(UUID entityId);

    /** 활성 보스를 엔티티 UUID 로 제거합니다. */
    boolean removeBoss(UUID entityId);

    /** 활성 보스 일괄 제거 — 제거한 수. */
    int clearAll();

    int activeCount();

    List<ActiveBossInfo> activeBosses();

    boolean isBossActive(UUID entityId);

    /** 보스 전용 강화재료 아이템(amount개) 생성. */
    ItemStack createMaterial(String bossId, int amount);

    boolean isMaterial(ItemStack item);

    /** 재료 아이템이면 그 재료의 보스 ID (ignis 등), 아니면 null. */
    String materialBossId(ItemStack item);

    /** 보스의 재료 ID (ember_core 등). */
    String materialIdForBoss(String bossId);

    /** 보스의 전용 재료 표시 이름(색 제거). */
    String materialPlainName(String bossId);

    /** 보스 표시 이름(색 제거). */
    String bossPlainName(String bossId);
    /** 에고 무기 ID 의 전용 강화재료를 주는 보스 ID (flame_sword→ignis · jincheon→gigantos · thunder_axe→ragnar · frost_bow→nivea · god_eater→null). */
    String materialForEgoWeapon(String egoId);

    /** 각성석 대체 스위치 (config replace-awakening-stone). */
    boolean replaceAwakeningStone();

    /** 아이템이 해당 에고 무기의 전용 강화재료인지. */
    boolean isEgoMaterial(ItemStack item, String egoId);

    /** 테스트용: 다음 패턴을 즉시 1회 실행합니다. */
    boolean forcePattern(UUID entityId, int patternIndex);

    /** 테스트용: 최종 페이즈로 즉시 진입시킵니다. */
    boolean forceFinalPhase(UUID entityId);

    /**
     * 0.2.2: 이 플레이어에게 지금 RoyMob 보스바(보스 HP 바)가 표시 중인지 여부.
     * RoyRPG {@code XpBossBarService} 가 보스전 중 상단 경험치 보스바를 숨기고, 보스가 사라지면 다시 보이게 할 때 사용합니다.
     * (RoyMob 미설치 시 호출자 쪽에서 false 로 폴백)
     */
    boolean isBossBarVisibleTo(UUID playerUuid);

    /** 0.2.2: 이 플레이어에게 표시 중인 RoyMob 보스바가 하나라도 있는지. */
    boolean hasActiveBossBarFor(Player player);
}
