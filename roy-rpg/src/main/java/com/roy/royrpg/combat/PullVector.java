package com.roy.royrpg.combat;

import org.bukkit.Location;
import org.bukkit.util.Vector;

/**
 * 견인 인챈트의 끌어당김 벡터 계산(순수 함수).
 * 플레이어 앞쪽 targetDistance 지점으로 끌어당기며, 대상이 이미 충분히 가까우면(<= targetDistance + guardMargin)
 * null을 돌려 밀어내지 않습니다.
 */
public final class PullVector {
    private PullVector() {
    }

    public static Vector compute(Location attackerLoc, Vector attackerDirection, Location victimLoc,
                                 boolean victimOnGround, double targetDistance, double guardMargin,
                                 double speed, double yLift) {
        if (attackerLoc == null || victimLoc == null || targetDistance <= 0 || speed <= 0) {
            return null;
        }
        Vector horizontal = victimLoc.toVector().subtract(attackerLoc.toVector()).setY(0);
        double dist = horizontal.length();
        if (dist < 0.05 || dist <= targetDistance + Math.max(0.0, guardMargin)) {
            return null;
        }
        Vector toVictim = horizontal.clone().normalize();
        Vector facing = attackerDirection == null ? new Vector(0, 0, 1) : attackerDirection.clone().setY(0);
        if (facing.lengthSquared() < 1E-4) {
            facing = toVictim.clone();
        }
        facing.normalize();
        // 대상이 정면 시야 밖(뒤·옆)이면 대상 방향으로 목표점을 잡습니다.
        if (facing.dot(toVictim) < 0.35) {
            facing = toVictim.clone();
        }
        Vector front = attackerLoc.toVector().add(facing.multiply(targetDistance));
        front.setY(victimLoc.getY());
        Vector move = front.subtract(victimLoc.toVector()).setY(0);
        double moveLen = move.length();
        if (moveLen < 0.05) {
            return null;
        }
        // 먼 대상일수록 조금 더 강하게(최대 speed) 끌어옵니다.
        double power = speed * (0.65 + 0.35 * Math.min(1.0, moveLen / 3.0));
        Vector velocity = move.normalize().multiply(power);
        velocity.setY(victimOnGround ? Math.max(0.05, yLift) : Math.max(0.10, yLift * 0.5));
        return velocity;
    }
}
