package com.roy.roymob.api;

import org.bukkit.inventory.ItemStack;

/**
 * RoyMob 0.3.0 — 진(眞) 보스 확정 보상(0강 에고 무기) · 일반 보스 각성석 확률 드랍을 만들기 위한 RoyRPG 연동 창구.
 *
 * <p>RoyRPG(0.14.4+)가 이 인터페이스를 구현해 Bukkit {@code ServicesManager} 에 등록합니다.
 * RoyMob 은 {@code Bukkit.getServicesManager().load(EgoRewardApi.class)} 로 조회하며,
 * 미등록(RoyRPG 미설치·구버전)이면 {@code null} 로 두고 전용 재료만 지급하는 안전 폴백으로 동작합니다.
 * (RoyMob 은 RoyRPG 클래스를 직접 참조하지 않습니다 — 이 인터페이스는 RoyMob 자신의 jar 에 있습니다.)</p>
 */
public interface EgoRewardApi {
    /**
     * 해당 에고 무기의 {@code enhancementLevel} 강화 단계 아이템 1자루(미귀속 · owner_uuid 없음)를 만듭니다.
     * 알 수 없는 egoId 이거나 생성할 수 없으면 null.
     */
    ItemStack createEgoWeapon(String egoId, int enhancementLevel);

    /** 에고 각성석 {@code amount}개(1~64) 아이템. 만들 수 없으면 null. */
    ItemStack createAwakeningStone(int amount);

    /** 에고 무기 표시 이름(색 제거 · 예: {@code [에고] 적염도}). 1강 이상이면 {@code +N} 접미사가 붙습니다. */
    String egoWeaponPlainName(String egoId, int enhancementLevel);

    /** 각성석 표시 이름(색 제거). */
    String awakeningStonePlainName();

    /**
     * 0.15.0(RoyRPG) 전설 방어구 완제품 1부위를 만듭니다 — 진(眞) 보스 확률 드랍용.
     *
     * @param bossId        보스 ID(ignis · gigantos · ragnar · nivea) — 그 보스 테마의 세트
     *                      (ignis→flame 염화의 갑옷 · gigantos→earth 거신의 갑옷 · ragnar→storm 뇌신의 갑옷 · nivea→frost 설원의 갑옷)
     * @param slotOrRandom  helmet | chestplate | leggings | boots 또는 "random"(4부위 균등 랜덤)
     * @return 전설 방어구 1부위, 알 수 없는 bossId/slot · 생성 불가 시 null
     */
    ItemStack createLegendaryArmor(String bossId, String slotOrRandom);

    /** 전설 방어구 표시 이름(색 제거 · 예: {@code 염화의 투구}). 전설 방어구가 아니면 null. */
    String legendaryArmorPlainName(ItemStack item);
}
