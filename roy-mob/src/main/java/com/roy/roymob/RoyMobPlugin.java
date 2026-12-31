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
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * RoyMob 0.2.1 — 4번째 모듈: 필드 보스 4종 + 전용 강화재료 4종 + RoyRPG 무한의 탑 5/10층 연동.
 * 0.2.0: 보스 4종 외형 1단계(전용 왕관/투구 · 염색 가죽 갑옷 · 전용 무기 자동 장착 · 드랍 확률 0.0f)
 * + 상시 오라 파티클(config {@code visual.*}, {@code config-version 2}).
 * 0.2.1: 보스 위치 가시성 강화 — 빨간 발광 윤곽선({@code visual.highlight.glowing} · Team 색)
 * + 붉은 수직 빛기둥 파티클({@code visual.highlight.pillar-enabled} · {@code interval-ticks})
 * + 플레이어별 보스바 거리 표시({@code visual.bossbar.show-distance}) · {@code config-version 3}.
 * 0.2.2: 보스 리쉬({@code boss.leash.*} — 48블록 이탈/15초 비전투 시 초당 5% 서서히 체력 회복 · 안내 1회 + 액션바 · 탑 보스 제외)
 * + 처치 보상 안내/방식({@code drop.mode} · PDC 기반 보상 복원 — 재시작·리로드 후에도 유실 0) · {@code config-version 4}.
 * 0.3.0: 진(眞) 보스 — HP 1024 · 공격력 24 · 방어 14 · SCALE 3.0 · 패턴 주기 34틱 · 피해 ×1.35 · DARK_PURPLE 발광(roymob_boss_dpur)
 * · 보라 보스바(PURPLE) · 보라 빛기둥(0x9B30FF) · 2배 오라(DRAGON_BREATH + WITCH) · 확정 0강 에고 무기 드랍(PDC roymc:mob_tier 복원)
 * · 필드 15% 승격 + 서버 전체 경고 · 일반 보스 25% 각성석 확률 드랍 · {@code config-version 5}.
 * RoyCore · RoyRPG · RoyVisual 은 약한 의존(softdepend) — 없어도 단독 동작합니다.
 */
public final class RoyMobPlugin extends JavaPlugin {
    /** 현재 기본 config.yml 의 config-version (0.3.1 = 6). */
    public static final int CURRENT_CONFIG_VERSION = 6;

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
        migrateConfigIfNeeded();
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

        bossManager.start(); // 내부에서 BossVisualService(외형·오라) 태스크도 시작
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
                + " · 외형 장비=" + (mobConfig.visualEquipmentEnabled() ? "ON" : "OFF")
                + " / 오라=" + (mobConfig.visualAuraEnabled() ? "ON(" + mobConfig.visualAuraIntervalTicks() + "t)" : "OFF")
                + " / 발광=" + (mobConfig.visualHighlightGlowing() ? "ON(" + mobConfig.visualHighlightColorName() + ")" : "OFF")
                + " / 빛기둥=" + (mobConfig.visualHighlightPillarEnabled() ? "ON(" + mobConfig.visualHighlightIntervalTicks() + "t)" : "OFF")
                + " / 거리표시=" + (mobConfig.bossbarShowDistance() ? "ON" : "OFF")
                + " / 리쉬=" + (mobConfig.bossLeashEnabled() ? "ON(" + mobConfig.bossLeashMaxDistance() + "m/"
                        + mobConfig.bossLeashOutOfCombatSeconds() + "s/" + mobConfig.bossLeashHealPercentPerSecond() + "%s)" : "OFF")
                + " / 보상=" + mobConfig.dropMode()
                + " · 진(眞)보스=HP" + mobConfig.trueBossMaxHealth() + "/ATK" + mobConfig.trueBossAttackDamage()
                + "/ARMOR" + mobConfig.trueBossArmor() + "/SCALE" + mobConfig.trueBossScale()
                + "/패턴" + mobConfig.trueBossPatternIntervalTicks() + "t×" + mobConfig.trueBossPatternDamageMultiplier()
                + "/발광" + mobConfig.trueBossGlowColorName() + "/필드" + Math.round(mobConfig.fieldTrueBossChance() * 100) + "%"
                + "/일반각성석" + Math.round(mobConfig.normalBossAwakeningStoneChance() * 100) + "%"
                + " · config-version=" + getConfig().getInt("config-version", 1)
                + " · RoyRPG 연동=" + (Bukkit.getPluginManager().isPluginEnabled("RoyRPG") ? "ON" : "OFF")
                + " · RoyCore=" + (Bukkit.getPluginManager().isPluginEnabled("RoyCore") ? "ON" : "OFF") + ")");
    }

    /**
     * 구버전(config-version 1 = 0.1.0 · 2 = 0.2.0 · 3 = 0.2.1 · 4 = 0.2.2 · 5 = 0.3.0) config.yml 을 백업하고
     * 0.3.1 기본 config 로 교체합니다(0.3.1 새 메시지 true-boss-armor-received/pending/ground · DB 없음 · PDC 데이터 유지).
     * 0.1.0 → {@code config-v0.1.0.bak.yml}, 0.2.0 → {@code config-v0.2.0.bak.yml}, 0.2.1 → {@code config-v0.2.1.bak.yml},
     * 0.2.2 → {@code config-v0.2.2.bak.yml}, 0.3.0 → {@code config-v0.3.0.bak.yml}.
     */
    private void migrateConfigIfNeeded() {
        File file = new File(getDataFolder(), "config.yml");
        if (!file.isFile()) {
            return;
        }
        YamlConfiguration existing = YamlConfiguration.loadConfiguration(file);
        int version = existing.getInt("config-version", 1);
        if (version >= CURRENT_CONFIG_VERSION) {
            return;
        }
        String backupName = version <= 1 ? "config-v0.1.0.bak.yml"
                : version == 2 ? "config-v0.2.0.bak.yml"
                : version == 3 ? "config-v0.2.1.bak.yml"
                : version == 4 ? "config-v0.2.2.bak.yml"
                : version == 5 ? "config-v0.3.0.bak.yml"
                : "config-v" + version + ".bak.yml";
        File backup = new File(getDataFolder(), backupName);
        try {
            Files.copy(file.toPath(), backup.toPath(), StandardCopyOption.REPLACE_EXISTING);
            saveResource("config.yml", true);
            getLogger().info("구버전(config-version=" + version + ") config.yml을 " + backup.getName()
                    + "(으)로 백업하고 RoyMob " + getPluginMeta().getVersion() + " 기본 config.yml을 새로 만들었습니다. "
                    + "이전에 직접 바꾼 설정이 있다면 백업 파일에서 옮겨 주세요.");
        } catch (IOException | RuntimeException ex) {
            getLogger().log(Level.WARNING, "구버전 config.yml 백업/교체에 실패했습니다. 기존 설정 파일을 그대로 사용합니다.", ex);
        }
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
