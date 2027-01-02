package com.roy.roycore.fish;

import java.util.UUID;

/** 어종별 서버 최고 기록 1건 (roycore_fish_server_records). */
public record ServerFishRecord(
        FishSpecies species,
        double bestCm,
        UUID holderUuid,
        String holderName,
        long achievedAt
) {
}
