package com.roy.roymob;

import com.roy.roymob.api.RoyMobApi;
import com.roy.roymob.boss.BossListener;
import com.roy.roymob.boss.BossManager;
import com.roy.roymob.boss.BossType;
import com.roy.roymob.command.RoyMobCommand;
import com.roy.roymob.config.MobConfig;
import com.roy.roymob.field.FieldBossService;
import com.roy.roymob.gui.BossTestGui;
import com.roy.roymob.item.MobItemFactory;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * RoyMob 0.1.0 — 4번째 모듈: 필드 보스 4종 + 전용 강화재료 4종 + RoyRPG 무한의 탑 5/10층 연동.
 * RoyCore · RoyRPG · RoyVisual 은 약한 의존(softdepend) — 없어도 단독 동작합니다.
 */
public final class RoyMobPlugin extends JavaPlugin {
    private static RoyMobPlugin instance;

    private MobConfig mobConfig;
    private MobItemFactory items;
    private BossManager bossManager;
    private FieldBossService fieldBossService;
    private BossTestGui bossTestGui;
    private RoyMobApi api;

    public static RoyMobPlugin instanceOrNull() {
        return instance;
    }

    public MobConfig mobConfig() {
        return mobConfig;
    }

    public MobItemFactory items() {
        return items;
    }

    public BossManager bossManager() {
        return bossManager;
    }

    public FieldBossService fieldBossService() {
        return fieldBossService;
    }

    public BossTestGui bossTestGui() {
        return bossTestGui;
    }

    public RoyMobApi api() {
        return api;
    }

    @Override
    public void onEnable() {
        instance = this;
        saveDefaultConfig();
        mobConfig = new MobConfig(this);
        items = new MobItemFactory(this, mobConfig);
        bossManager = new BossManager(this, mobConfig, items);
        fieldBossService = new FieldBossService(this, mobConfig, bossManager);
        bossTestGui = new BossTestGui(this);
        api = new RoyMobApiImpl(this);

        getServer().getServicesManager().register(RoyMobApi.class, api, this, ServicePriority.Normal);
        getServer().getPluginManager().registerEvents(new BossListener(this), this);
        getServer().getPluginManager().registerEvents(bossTestGui, this);

        PluginCommand command = getCommand("roymob");
        if (command != null) {
            RoyMobCommand executor = new RoyMobCommand(this);
            command.setExecutor(executor);
            command.setTabCompleter(executor);
        } else {
            getLogger().warning("plugin.yml에 명령어 'roymob'이 등록되어 있지 않습니다.");
        }

        bossManager.start();
        fieldBossService.start();

        getLogger().info("RoyMob 활성화 완료 — " + getPluginMeta().getVersion()
                + " (보스 4종: " + BossType.IGNIS.id() + "·" + BossType.GIGANTOS.id() + "·"
                + BossType.RAGNAR.id() + "·" + BossType.NIVEA.id()
                + " · 동급 기본 스펙 HP " + mobConfig.bossBaseMaxHealth() + " / 공격력 " + mobConfig.bossBaseAttackDamage()
                + " / 스케일 " + mobConfig.bossBaseScale()
                + " · 패턴 3종 + 최종 페이즈 HP≤" + Math.round(mobConfig.finalPhaseHpRatio() * 100) + "%"
                + " · 지형 영구 파괴/변경/화재 OFF"
                + " · 필드 스폰 " + (mobConfig.fieldEnabled() ? "ON" : "OFF")
                + " [" + String.join(",", mobConfig.fieldAllowedWorlds()) + " / 금지 " + String.join(",", mobConfig.fieldForbiddenWorlds())
                + " · " + mobConfig.fieldIntervalSeconds() + "초 · 상한 " + mobConfig.fieldMaxActive() + "]"
                + " · 각성석 대체 " + (mobConfig.replaceAwakeningStone() ? "ON" : "OFF")
                + " · RoyRPG 연동=" + (Bukkit.getPluginManager().isPluginEnabled("RoyRPG") ? "ON" : "OFF")
                + " · RoyCore=" + (Bukkit.getPluginManager().isPluginEnabled("RoyCore") ? "ON" : "OFF") + ")");
    }

    @Override
    public void onDisable() {
        try {
            if (fieldBossService != null) {
                fieldBossService.stop();
            }
            if (bossManager != null) {
                bossManager.shutdown();
            }
            getServer().getServicesManager().unregisterAll(this);
        } finally {
            instance = null;
        }
    }
}
