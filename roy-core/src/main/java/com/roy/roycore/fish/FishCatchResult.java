package com.roy.roycore.fish;

/**
 * 이번 낚시 한 번의 기록 결과.
 *
 * @param species              어종
 * @param cm                   이번에 낚은 길이(cm, 0.1 단위 반올림)
 * @param rarity               등급(일반/대어/전설어)
 * @param newPersonalBest      이번이 해당 어종 개인 최고 기록인지
 * @param previousBestCm       이전 개인 최고 기록(없으면 -1)
 * @param catchCount           이번을 포함한 해당 어종 누적 마릿수
 * @param newServerRecord      어종별 서버 최고 기록을 경신했는지
 * @param firstServerRecord    경신이면서 서버 최초(1호) 기록인지
 * @param previousServerBestCm 이전 서버 최고 기록(없으면 -1)
 * @param previousServerHolder 이전 서버 기록 보유자 이름(없으면 null)
 */
public record FishCatchResult(
        FishSpecies species,
        double cm,
        FishRarity rarity,
        boolean newPersonalBest,
        double previousBestCm,
        int catchCount,
        boolean newServerRecord,
        boolean firstServerRecord,
        double previousServerBestCm,
        String previousServerHolder
) {
}
