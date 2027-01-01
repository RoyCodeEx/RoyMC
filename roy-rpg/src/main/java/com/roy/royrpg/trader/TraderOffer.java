package com.roy.royrpg.trader;

/**
 * RoyRPG 0.15.3 — Frontier 유랑 상인 판매 품목 1종(불변).
 *
 * <p>상인이 스폰될 때 <b>시드 1회</b>로 만들어지며, 이후 GUI 를 다시 열어도 이 목록을 그대로 씁니다
 * (재접속·멀티계정으로 품목이 리셋되지 않음).</p>
 *
 * <ul>
 *   <li>{@code id} — 품목 고유 키(구매 한도 추적용 · 일반 품목은 config 키 그대로, 희귀 재료는 {@code boss_material:<보스ID>}).</li>
 *   <li>{@code itemId} — 지급 팩토리 종류({@link TraderItem} 키). 희귀 보너스 슬롯은 항상 {@code boss_material}.</li>
 *   <li>{@code bossId} — 희귀 보너스 슬롯(RoyMob 전용 재료)일 때만 보스 ID, 아니면 null.</li>
 *   <li>{@code rare} — 희귀 보너스 슬롯(★) 여부.</li>
 * </ul>
 */
public record TraderOffer(String id, String itemId, String bossId, long price, int limit, int amount, boolean rare) {

    public TraderOffer {
        if (id == null || id.isBlank()) {
            id = "unknown";
        }
        if (itemId == null || itemId.isBlank()) {
            itemId = "unknown";
        }
        if (price < 0L) {
            price = 0L;
        }
        if (limit < 1) {
            limit = 1;
        }
        if (amount < 1) {
            amount = 1;
        }
    }

    /** 일반 판매 품목(config {@code frontier-trader.items.<id>}). */
    public static TraderOffer normal(String itemId, long price, int limit, int amount) {
        return new TraderOffer(itemId, itemId, null, price, limit, amount, false);
    }

    /** 희귀 보너스 슬롯 — RoyMob 보스 전용 강화재료 1종. */
    public static TraderOffer bossMaterial(String bossId, long price, int limit, int amount) {
        String safeBoss = bossId == null ? "" : bossId.trim().toLowerCase(java.util.Locale.ROOT);
        return new TraderOffer(TraderItem.KEY_BOSS_MATERIAL + ":" + safeBoss, TraderItem.KEY_BOSS_MATERIAL,
                safeBoss, price, limit, amount, true);
    }
}
