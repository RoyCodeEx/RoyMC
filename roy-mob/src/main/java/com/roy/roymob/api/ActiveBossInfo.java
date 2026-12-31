package com.roy.roymob.api;

import java.util.UUID;

/** 활성 보스 1마리 정보 (RoyRPG · 명령어 · 테스트 조회용). */
public record ActiveBossInfo(String bossId, UUID entityId, String world, double x, double y, double z,
                             double health, double maxHealth, boolean finalPhase, String source,
                             double multiplier) {
}
