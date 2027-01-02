package com.roy.roycore.fish;

import java.util.UUID;

/** 플레이어·어종별 낚시 최고 기록 1건 (roycore_fish_records). */
public record FishRecord(
        UUID playerUuid,
        String playerName,
        FishSpecies species,
        double bestCm,
        long bestAt,
        int catchCount
) {
}
