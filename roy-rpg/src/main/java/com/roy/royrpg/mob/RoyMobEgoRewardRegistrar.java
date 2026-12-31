package com.roy.royrpg.mob;

import com.roy.roymob.api.EgoRewardApi;
import com.roy.royrpg.RoyRPGPlugin;
import com.roy.royrpg.ego.EgoRewardApiImpl;
import org.bukkit.Bukkit;
import org.bukkit.plugin.ServicePriority;

/**
 * 0.14.4: RoyMob 0.3.0 이 진(眞) 보스 확정 보상(0강 에고 무기) · 일반 보스 각성석을 만들 수 있도록
 * {@link EgoRewardApi} 구현을 Bukkit ServicesManager 에 등록합니다.
 *
 * <p>{@code EgoRewardApi} 는 RoyMob jar 에 있으므로 이 클래스는 RoyMob 이 설치된 경우에만
 * {@link RoyMobHook#registerEgoRewardService(RoyRPGPlugin)} 를 통해 로드됩니다.</p>
 */
final class RoyMobEgoRewardRegistrar {
    private RoyMobEgoRewardRegistrar() {
    }

    static boolean register(RoyRPGPlugin plugin) {
        if (plugin == null) {
            return false;
        }
        try {
            EgoRewardApi existing = Bukkit.getServicesManager().load(EgoRewardApi.class);
            if (existing != null) {
                return true;
            }
            Bukkit.getServicesManager().register(EgoRewardApi.class, new EgoRewardApiImpl(plugin), plugin,
                    ServicePriority.Normal);
            return true;
        } catch (RuntimeException | LinkageError ex) {
            plugin.getLogger().warning("RoyMob EgoRewardApi 서비스 등록 실패 — " + ex);
            return false;
        }
    }
}
