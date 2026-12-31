package com.roy.roymob.visual;

import com.roy.roymob.RoyMobPlugin;
import com.roy.roymob.boss.BossKeys;
import com.roy.roymob.boss.BossManager;
import com.roy.roymob.boss.BossType;
import com.roy.roymob.config.MobConfig;
import com.roy.roymob.item.MobItemFactory;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.ScoreboardManager;
import org.bukkit.scoreboard.Team;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * RoyMob 0.2.0~0.2.1 — 보스 4종 외형(장비 + 상시 오라 파티클) + 0.2.1 보스 위치 표시(발광 윤곽선 · 붉은 빛기둥) 서비스.
 *
 * <ul>
 *   <li><b>장비</b>({@code visual.equipment.enabled}): 스폰 시 전용 왕관/투구 · 염색 가죽 갑옷 · 전용 무기 자동 장착.
 *       장비 슬롯 드랍 확률은 모두 {@code 0.0f} (사망해도 절대 드랍되지 않음 · {@code BossListener}가 드랍 목록에서 한 번 더 제거).</li>
 *   <li><b>기간토스 투구</b>: {@code IRON_GOLEM} 렌더러에는 머리 슬롯/갑옷 레이어가 없어,
 *       {@code ItemDisplay} 1개를 소환해 보스 머리 꼭대기(스케일 2.6 반영 바운딩박스)로 매 틱 따라다니게 합니다.
 *       보스 사망·제거·서버 종료 시 100% 제거합니다(누수 0).</li>
 *   <li><b>상시 오라</b>({@code visual.aura.enabled}, {@code interval-ticks} 기본 10 = 0.5초):
 *       ignis 불꽃+용암+연기 · gigantos 흙/금빛 DUST+BLOCK 먼지 링 · ragnar ELECTRIC_SPARK+청백 DUST · nivea SNOWFLAKE+END_ROD.</li>
 *   <li><b>0.2.1 위치 표시 — 발광 윤곽선</b>({@code visual.highlight.glowing} · {@code color} 기본 RED):
 *       메인 스코어보드의 전용 팀({@code roymob_boss_<색>} · 예: {@code roymob_boss_red})에 보스 엔티티 UUID 를 등록하고
 *       {@code setGlowing(true)} 로 색 발광 윤곽선을 표시합니다. 보스 사망·제거·일괄 정리·서버 종료 시 팀 엔트리를 100% 제거합니다.</li>
 *   <li><b>0.2.1 위치 표시 — 붉은 수직 빛기둥</b>({@code visual.highlight.pillar-enabled} · {@code interval-ticks} 기본 20 = 1초):
 *       보스 발밑에서 위로 2~10블록까지 {@code DUST}(rgb 255,45,45) 수직 빔을 주기적으로 띄웁니다(순수 파티클 — 블록 변경·화재 없음).</li>
 * </ul>
 */
public final class BossVisualService {
    /** 0.2.1: 발광 윤곽선 전용 팀 이름 접두사(팀 이름 최대 16자 — 색 코드와 합쳐 16자 이하). */
    public static final String HIGHLIGHT_TEAM_PREFIX = "roymob_boss_";
    /** 0.2.1: 붉은 빛기둥 DUST 색 rgb(255, 45, 45). */
    public static final int HIGHLIGHT_PILLAR_RGB = 0xFF2D2D;
    public static final Color HIGHLIGHT_PILLAR_COLOR = Color.fromRGB(HIGHLIGHT_PILLAR_RGB);
    /** 0.3.0: 진(眞) 보스 빛기둥 DUST 색 rgb(155, 48, 255) = 0x9B30FF (보라색). */
    public static final int TRUE_BOSS_PILLAR_RGB = 0x9B30FF;
    public static final Color TRUE_BOSS_PILLAR_COLOR = Color.fromRGB(TRUE_BOSS_PILLAR_RGB);
    /** 0.2.1: 빛기둥 시작 높이(발밑 + 2블록). */
    public static final double HIGHLIGHT_PILLAR_START_Y = 2.0;
    /** 0.2.1: 빛기둥 끝 높이(발밑 + 10블록). */
    public static final double HIGHLIGHT_PILLAR_END_Y = 10.0;
    /** 0.2.1: 빛기둥 파티클 간격(블록). */
    public static final double HIGHLIGHT_PILLAR_STEP = 0.5;
    /** 0.2.1: 빛기둥 DUST 크기. */
    public static final float HIGHLIGHT_PILLAR_DUST_SIZE = 1.6f;

    /** NamedTextColor → 짧은 팀 코드(팀 이름 16자 제한: roymob_boss_(12) + 코드 ≤ 4자). */
    private static final Map<String, String> HIGHLIGHT_TEAM_CODES = Map.ofEntries(
            Map.entry("black", "blk"),
            Map.entry("dark_blue", "dbl"),
            Map.entry("dark_green", "dgr"),
            Map.entry("dark_aqua", "daq"),
            Map.entry("dark_red", "dred"),
            Map.entry("dark_purple", "dpur"),
            Map.entry("gold", "gold"),
            Map.entry("gray", "gray"),
            Map.entry("dark_gray", "dgy"),
            Map.entry("blue", "blue"),
            Map.entry("green", "grn"),
            Map.entry("aqua", "aqua"),
            Map.entry("red", "red"),
            Map.entry("light_purple", "lpur"),
            Map.entry("yellow", "yel"),
            Map.entry("white", "wht"));

    /** 활성 보스 1마리분 시각 상태. */
    private static final class VisualState {
        final UUID bossId;
        final BossType type;
        /** 0.3.0: 진(眞) 보스 여부 — DARK_PURPLE 발광 · 보라 빛기둥 · 2배 화려한 오라. */
        final boolean trueBoss;
        final List<UUID> displays = new ArrayList<>();
        /** 0.2.1: 발광 윤곽선을 등록한 팀 이름(적용 안 함이면 null). */
        String glowTeam;
        /** 0.2.1: setGlowing(true) 를 적용했는지. */
        boolean glowingApplied;

        VisualState(UUID bossId, BossType type, boolean trueBoss) {
            this.bossId = bossId;
            this.type = type;
            this.trueBoss = trueBoss;
        }
    }

    private final RoyMobPlugin plugin;
    private final MobConfig config;
    private final MobItemFactory items;
    private final Map<UUID, VisualState> states = new LinkedHashMap<>();
    private final Map<String, Long> auraPulsesByType = new LinkedHashMap<>();
    private final Map<String, Long> auraParticleCallsByType = new LinkedHashMap<>();
    /** 0.3.0: 종류별 누적 파티클 개수(count 합) — 진(眞) 보스 2배 오라 검증용. */
    private final Map<String, Long> auraParticleAmountByType = new LinkedHashMap<>();
    /** 0.3.0: 등급별 오라 파티클 개수 — 키 "<typeId>:normal" / "<typeId>:true". */
    private final Map<String, Long> auraParticleAmountByTier = new LinkedHashMap<>();
    private BukkitTask task;
    private long ticks;
    private long auraPulses;
    private long highlightPillarPulses;
    /** 0.3.0: 진(眞) 보스 보라 빛기둥 펄스 누적 수. */
    private long highlightTruePillarPulses;
    private long highlightPillarParticleCalls;
    private long highlightGlowApplied;

    public BossVisualService(RoyMobPlugin plugin, MobConfig config, MobItemFactory items) {
        this.plugin = plugin;
        this.config = config;
        this.items = items;
        for (BossType type : BossType.values()) {
            auraPulsesByType.put(type.id(), 0L);
            auraParticleCallsByType.put(type.id(), 0L);
            auraParticleAmountByType.put(type.id(), 0L);
            auraParticleAmountByTier.put(type.id() + ":normal", 0L);
            auraParticleAmountByTier.put(type.id() + ":true", 0L);
        }
    }

    // ------------------------------------------------------------------
    // 생명주기
    // ------------------------------------------------------------------

    /** 1틱 주기 태스크 시작 (오라는 interval-ticks 마다, 빛기둥은 highlight.interval-ticks 마다, ItemDisplay 추적은 매 틱). */
    public void start() {
        stop();
        ticks = 0L;
        cleanupStaleHighlightEntries();
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
    }

    /** 태스크만 중지합니다(디스플레이·상태는 그대로 — 재시작 시 이어서 추적). */
    public void stop() {
        if (task != null) {
            task.cancel();
            task = null;
        }
    }

    /** 서버 종료 — 태스크 중지 + 모든 추적 ItemDisplay·발광 팀 엔트리 제거 + 상태 초기화. */
    public void shutdown() {
        stop();
        for (VisualState st : new ArrayList<>(states.values())) {
            clearGlow(st.bossId, st);
            removeDisplays(st);
        }
        states.clear();
        unregisterEmptyHighlightTeams();
    }

    public boolean isRunning() {
        return task != null && !task.isCancelled();
    }

    // ------------------------------------------------------------------
    // 등록 · 해제
    // ------------------------------------------------------------------

    /** 보스 스폰 직후 호출 — 장비 장착(+기간토스 ItemDisplay) 및 상태 등록. */
    public void apply(BossManager.ActiveBoss boss) {
        if (boss == null || boss.entity == null) {
            return;
        }
        UUID id = boss.entityId();
        VisualState st = new VisualState(id, boss.type(), boss.isTrueBoss());
        states.put(id, st);
        // 0.2.1: 발광 윤곽선 — 장비 설정과 무관하게 적용 (visual.highlight.glowing)
        if (config.visualHighlightGlowing()) {
            try {
                applyGlow(boss, st);
            } catch (RuntimeException ex) {
                plugin.getLogger().warning("보스 발광 윤곽선 적용 실패: " + boss.type.id() + " — " + ex.getMessage());
            }
        }
        if (!config.visualEquipmentEnabled()) {
            return;
        }
        try {
            equip(boss, st);
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("보스 외형 장비 적용 실패: " + boss.type.id() + " — " + ex.getMessage());
        }
    }

    /** 보스 제거/사망/무효화 시 호출 — 추적 ItemDisplay·발광 팀 엔트리 100% 제거. */
    public void remove(UUID bossId) {
        if (bossId == null) {
            return;
        }
        VisualState st = states.remove(bossId);
        if (st != null) {
            clearGlow(bossId, st);
            removeDisplays(st);
        }
    }

    // ------------------------------------------------------------------
    // 0.2.1 발광 윤곽선 (Scoreboard Team 색 + setGlowing)
    // ------------------------------------------------------------------

    private static Scoreboard mainScoreboard() {
        try {
            ScoreboardManager manager = Bukkit.getScoreboardManager();
            return manager == null ? null : manager.getMainScoreboard();
        } catch (RuntimeException ex) {
            return null;
        }
    }

    /** 색 이름(예: RED · GOLD)으로 16자 이하의 전용 팀 이름을 만듭니다 — RED → {@code roymob_boss_red}. */
    public static String highlightTeamName(String colorName) {
        String key = colorName == null ? "red" : colorName.trim().toLowerCase(java.util.Locale.ROOT);
        return HIGHLIGHT_TEAM_PREFIX + HIGHLIGHT_TEAM_CODES.getOrDefault(key, "red");
    }

    private void applyGlow(BossManager.ActiveBoss boss, VisualState st) {
        Scoreboard board = mainScoreboard();
        if (board == null) {
            return;
        }
        var color = st.trueBoss ? config.trueBossGlowColor() : config.visualHighlightColor();
        String teamName = highlightTeamName(st.trueBoss ? config.trueBossGlowColorName() : config.visualHighlightColorName());
        Team team = board.getTeam(teamName);
        if (team == null) {
            try {
                team = board.registerNewTeam(teamName);
            } catch (IllegalArgumentException already) {
                team = board.getTeam(teamName);
            }
        }
        if (team == null) {
            return;
        }
        if (!team.hasColor() || team.color().value() != color.value()) {
            team.color(color);
        }
        team.addEntry(boss.entityId().toString());
        boss.entity.setGlowing(true);
        st.glowTeam = teamName;
        st.glowingApplied = true;
        highlightGlowApplied++;
    }

    private void clearGlow(UUID bossId, VisualState st) {
        if (st == null) {
            return;
        }
        String teamName = st.glowTeam;
        st.glowTeam = null;
        if (teamName != null && bossId != null) {
            Scoreboard board = mainScoreboard();
            Team team = board == null ? null : board.getTeam(teamName);
            if (team != null) {
                try {
                    team.removeEntry(bossId.toString());
                } catch (RuntimeException ignored) {
                    // 무시
                }
            }
        }
        if (st.glowingApplied) {
            st.glowingApplied = false;
            if (bossId != null) {
                try {
                    Entity e = Bukkit.getEntity(bossId);
                    if (e instanceof LivingEntity le && le.isValid() && !le.isDead()) {
                        le.setGlowing(false);
                    }
                } catch (RuntimeException ignored) {
                    // 무시
                }
            }
        }
    }

    /** 플러그인 기동 시 이전 실행(크래시 포함)에서 남은 발광 팀 엔트리를 정리합니다. */
    private void cleanupStaleHighlightEntries() {
        Scoreboard board = mainScoreboard();
        if (board == null) {
            return;
        }
        for (Team team : new ArrayList<>(board.getTeams())) {
            if (!team.getName().startsWith(HIGHLIGHT_TEAM_PREFIX)) {
                continue;
            }
            for (String entry : new ArrayList<>(team.getEntries())) {
                try {
                    team.removeEntry(entry);
                } catch (RuntimeException ignored) {
                    // 무시
                }
            }
            if (team.getSize() == 0) {
                try {
                    team.unregister();
                } catch (RuntimeException ignored) {
                    // 무시
                }
            }
        }
    }

    /** 종료 시 엔트리가 비어 있는 발광 팀을 해제합니다(빈 팀이 월드 데이터에 남지 않게). */
    private void unregisterEmptyHighlightTeams() {
        Scoreboard board = mainScoreboard();
        if (board == null) {
            return;
        }
        for (Team team : new ArrayList<>(board.getTeams())) {
            if (team.getName().startsWith(HIGHLIGHT_TEAM_PREFIX) && team.getSize() == 0) {
                try {
                    team.unregister();
                } catch (RuntimeException ignored) {
                    // 무시
                }
            }
        }
    }

    private void equip(BossManager.ActiveBoss boss, VisualState st) {
        LivingEntity entity = boss.entity;
        BossType type = boss.type();
        EntityEquipment eq = entity.getEquipment();
        if (eq == null) {
            return;
        }
        // 1) 머리: humanoid(ignis·ragnar·nivea)는 머리 슬롯(CustomHeadLayer), gigantos 는 ItemDisplay
        ItemStack headgear = items.createBossHeadgear(type);
        if (type == BossType.GIGANTOS) {
            spawnHelmDisplay(boss, st, headgear);
        } else {
            equipSlot(eq, EquipmentSlot.HEAD, headgear);
        }
        // 2) 갑옷(가죽 염색 3종): ignis·ragnar·nivea — gigantos(IRON_GOLEM)는 빈 맵
        for (Map.Entry<EquipmentSlot, ItemStack> entry : items.createBossArmor(type).entrySet()) {
            equipSlot(eq, entry.getKey(), entry.getValue());
        }
        // 3) 무기: ignis·ragnar·nivea (gigantos null)
        ItemStack weapon = items.createBossWeapon(type);
        if (weapon != null) {
            equipSlot(eq, EquipmentSlot.HAND, weapon);
        }
    }

    /** 장비 슬롯 장착 + 드랍 확률 0.0f (죽어도 절대 드랍 없음). */
    private static void equipSlot(EntityEquipment eq, EquipmentSlot slot, ItemStack item) {
        if (item == null) {
            return;
        }
        eq.setItem(slot, item);
        eq.setDropChance(slot, 0.0f);
    }

    /** 기간토스 투구 — 머리 위를 따라다니는 ItemDisplay 1개(추적 목록에 등록). */
    private void spawnHelmDisplay(BossManager.ActiveBoss boss, VisualState st, ItemStack helm) {
        LivingEntity entity = boss.entity;
        World world = entity.getWorld();
        Location at = helmDisplayLocation(entity);
        float scale = (float) config.gigantosHelmDisplayScale();
        String bossId = boss.type.id();
        try {
            ItemDisplay display = world.spawn(at, ItemDisplay.class, d -> {
                d.setPersistent(false); // 서버 재시작·청크 언로드 시 유령으로 남지 않음 (보스와 생명주기 공유)
                d.setItemStack(helm);
                d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
                d.setBillboard(Display.Billboard.FIXED);
                d.setTransformation(new Transformation(
                        new Vector3f(0f, 0f, 0f), new Quaternionf(),
                        new Vector3f(scale, scale, scale), new Quaternionf()));
                d.setTeleportDuration(1);
                d.setShadowRadius(0f);
                d.setShadowStrength(0f);
                d.getPersistentDataContainer().set(BossKeys.PDC_MOB_EQUIP_DISPLAY, PersistentDataType.STRING, bossId);
            });
            if (display != null) {
                st.displays.add(display.getUniqueId());
            }
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("기간토스 투구 ItemDisplay 소환 실패: " + ex.getMessage());
        }
    }

    /**
     * 기간토스 투구 ItemDisplay 위치 — 보스 바운딩박스(스케일 2.6 반영)의 머리 꼭대기 기준.
     * display 중심 y = maxY - vertical-offset + scale/2 (스프라이트 높이 1블록×scale 의 절반).
     */
    Location helmDisplayLocation(LivingEntity boss) {
        BoundingBox box = boss.getBoundingBox();
        double cx = (box.getMinX() + box.getMaxX()) / 2.0;
        double cz = (box.getMinZ() + box.getMaxZ()) / 2.0;
        double scale = config.gigantosHelmDisplayScale();
        double vertical = config.gigantosHelmVerticalOffset();
        double forward = config.gigantosHelmForwardOffset();
        Location base = boss.getLocation();
        double y = box.getMaxY() - vertical + (scale * 0.5);
        double dx = 0.0;
        double dz = 0.0;
        if (forward != 0.0) {
            var dir = base.getDirection();
            dir.setY(0.0);
            if (dir.lengthSquared() > 1.0e-6) {
                dir.normalize().multiply(forward);
                dx = dir.getX();
                dz = dir.getZ();
            }
        }
        return new Location(boss.getWorld(), cx + dx, y, cz + dz, base.getYaw(), 0f);
    }

    private void removeDisplays(VisualState st) {
        for (UUID id : new ArrayList<>(st.displays)) {
            Entity e = Bukkit.getEntity(id);
            if (e != null && e.isValid()) {
                try {
                    e.remove();
                } catch (RuntimeException ignored) {
                    // 무시
                }
            }
        }
        st.displays.clear();
    }

    // ------------------------------------------------------------------
    // 틱 — ItemDisplay 추적 · 오라 펄스
    // ------------------------------------------------------------------

    /** 스케줄러 1틱. 활성 시각 상태가 없으면 즉시 반환합니다. */
    public void tick() {
        if (states.isEmpty()) {
            return;
        }
        ticks++;
        boolean auraOn = config.visualAuraEnabled();
        long interval = Math.max(1L, config.visualAuraIntervalTicks());
        boolean auraPulse = auraOn && (ticks % interval == 0L);
        // 0.2.1: 붉은 수직 빛기둥 — visual.highlight.interval-ticks 마다 1펄스
        boolean pillarOn = config.visualHighlightPillarEnabled();
        long pillarInterval = Math.max(1L, config.visualHighlightIntervalTicks());
        boolean pillarPulse = pillarOn && (ticks % pillarInterval == 0L);
        for (VisualState st : new ArrayList<>(states.values())) {
            Entity boss = Bukkit.getEntity(st.bossId);
            if (boss == null || !boss.isValid() || boss.isDead() || !(boss instanceof LivingEntity living)) {
                remove(st.bossId);
                continue;
            }
            // 추적 ItemDisplay(기간토스 투구)를 머리 위로 따라가게
            if (!st.displays.isEmpty()) {
                Location target = helmDisplayLocation(living);
                for (UUID did : new ArrayList<>(st.displays)) {
                    Entity d = Bukkit.getEntity(did);
                    if (d == null || !d.isValid()) {
                        st.displays.remove(did);
                        continue;
                    }
                    try {
                        d.teleport(target);
                    } catch (RuntimeException ignored) {
                        // 무시
                    }
                }
            }
            if (auraPulse) {
                try {
                    emitAura(st.type, living, st.trueBoss);
                } catch (RuntimeException ignored) {
                    // 무시
                }
            }
            if (pillarPulse) {
                try {
                    emitHighlightPillar(living, st.trueBoss);
                } catch (RuntimeException ignored) {
                    // 무시
                }
            }
        }
    }

    /**
     * 0.2.1: 보스 1마리 붉은 수직 빛기둥 1펄스 — 발밑 +2블록부터 +10블록까지 0.5블록 간격으로
     * {@code DUST}(rgb 255,45,45 · size 1.6)를 띄워 야외에서도 보스 위치를 한눈에 찾게 합니다.
     * 순수 파티클만 사용(블록 변경·화재 없음).
     */
    private void emitHighlightPillar(LivingEntity boss, boolean trueBoss) {
        Location loc = boss.getLocation();
        World world = loc.getWorld();
        if (world == null) {
            return;
        }
        Color color = trueBoss ? Color.fromRGB(config.trueBossPillarRgb()) : HIGHLIGHT_PILLAR_COLOR;
        Particle.DustOptions dust = new Particle.DustOptions(color, HIGHLIGHT_PILLAR_DUST_SIZE);
        double baseX = loc.getX();
        double baseY = loc.getY();
        double baseZ = loc.getZ();
        for (double dy = HIGHLIGHT_PILLAR_START_Y; dy <= HIGHLIGHT_PILLAR_END_Y + 1.0e-6; dy += HIGHLIGHT_PILLAR_STEP) {
            world.spawnParticle(Particle.DUST, baseX, baseY + dy, baseZ, 2, 0.05, 0.05, 0.05, 0.0, dust);
            highlightPillarParticleCalls++;
        }
        highlightPillarPulses++;
        if (trueBoss) {
            highlightTruePillarPulses++;
        }
    }

    /** 보스 1마리 오라 1펄스 — 종류별 파티클(전부 순수 파티클, 블록 변경·화재 없음).
     * 0.3.0: 진(眞) 보스는 기존 속성 파티클을 2배(count ×2)로 뿌리고 DRAGON_BREATH + WITCH 를 더합니다. */
    private void emitAura(BossType type, LivingEntity boss, boolean trueBoss) {
        Location loc = boss.getLocation();
        World world = loc.getWorld();
        if (world == null) {
            return;
        }
        double r = Math.max(0.8, Math.min(6.0, boss.getWidth() * 0.55)); // 발밑 링 반경 (스케일 반영)
        double h = Math.max(1.0, boss.getHeight());                       // 키 (스케일 반영)
        int mul = trueBoss ? 2 : 1;
        int calls = 0;
        int amount = 0;
        switch (type) {
            case IGNIS -> {
                world.spawnParticle(Particle.FLAME, loc.clone().add(0, 0.3, 0), 10 * mul,
                        r * 0.7, 0.25, r * 0.7, 0.02);
                world.spawnParticle(Particle.LAVA, loc.clone().add(0, h * 0.35, 0), 3 * mul,
                        r * 0.5, h * 0.25, r * 0.5, 0.0);
                world.spawnParticle(Particle.LARGE_SMOKE, loc.clone().add(0, h * 0.55, 0), 5 * mul,
                        r * 0.6, h * 0.2, r * 0.6, 0.01);
                calls = 3;
                amount = 18 * mul;
            }
            case GIGANTOS -> {
                world.spawnParticle(Particle.DUST, loc.clone().add(0, 0.2, 0), 14 * mul,
                        r * 0.8, 0.15, r * 0.8, 0.0, new Particle.DustOptions(Color.fromRGB(0xD6B25E), 1.5f));
                world.spawnParticle(Particle.DUST, loc.clone().add(0, 0.15, 0), 10 * mul,
                        r * 0.9, 0.1, r * 0.9, 0.0, new Particle.DustOptions(Color.fromRGB(0x8B6B3B), 2.0f));
                world.spawnParticle(Particle.BLOCK, loc.clone().add(0, 0.2, 0), 8 * mul,
                        r * 0.7, 0.2, r * 0.7, 0.0, Material.COARSE_DIRT.createBlockData());
                calls = 3;
                amount = 32 * mul;
            }
            case RAGNAR -> {
                world.spawnParticle(Particle.ELECTRIC_SPARK, loc.clone().add(0, h * 0.4, 0), 10 * mul,
                        r * 0.7, h * 0.3, r * 0.7, 0.05);
                world.spawnParticle(Particle.DUST, loc.clone().add(0, h * 0.45, 0), 10 * mul,
                        r * 0.6, h * 0.3, r * 0.6, 0.0, new Particle.DustOptions(Color.fromRGB(0x7CE8FF), 1.2f));
                calls = 2;
                amount = 20 * mul;
            }
            case NIVEA -> {
                world.spawnParticle(Particle.SNOWFLAKE, loc.clone().add(0, h * 0.35, 0), 12 * mul,
                        r * 0.7, h * 0.3, r * 0.7, 0.02);
                world.spawnParticle(Particle.END_ROD, loc.clone().add(0, h * 0.4, 0), 3 * mul,
                        r * 0.5, h * 0.25, r * 0.5, 0.0);
                calls = 2;
                amount = 15 * mul;
            }
        }
        if (trueBoss) {
            // 0.3.0: 진(眞) 보스 전역 2종 추가 — 보라 드래곤 브레스(Float 데이터 필수) + 마녀 파티클
            try {
                world.spawnParticle(Particle.DRAGON_BREATH, loc.clone().add(0, h * 0.45, 0), 12,
                        r * 0.7, h * 0.35, r * 0.7, 0.03, 1.0f);
            } catch (RuntimeException ignored) {
                // 파티클 데이터 미지원 환경 — 무시하고 나머지 오라만
            }
            try {
                world.spawnParticle(Particle.WITCH, loc.clone().add(0, h * 0.5, 0), 10,
                        r * 0.75, h * 0.3, r * 0.75, 0.02);
            } catch (RuntimeException ignored) {
                // 무시
            }
            calls += 2;
            amount += 22;
        }
        auraPulses++;
        auraPulsesByType.merge(type.id(), 1L, Long::sum);
        auraParticleCallsByType.merge(type.id(), (long) calls, Long::sum);
        auraParticleAmountByType.merge(type.id(), (long) amount, Long::sum);
        auraParticleAmountByTier.merge(type.id() + (trueBoss ? ":true" : ":normal"), (long) amount, Long::sum);
    }

    // ------------------------------------------------------------------
    // 진단·테스트용 조회
    // ------------------------------------------------------------------

    public int visualCount() {
        return states.size();
    }

    /** 살아 있는 추적 ItemDisplay 수(전 보스 합계). */
    public int trackedDisplayCount() {
        int n = 0;
        for (VisualState st : states.values()) {
            for (UUID id : st.displays) {
                Entity e = Bukkit.getEntity(id);
                if (e != null && e.isValid()) {
                    n++;
                }
            }
        }
        return n;
    }

    /** 보스별 추적 ItemDisplay UUID 목록. */
    public List<UUID> trackedDisplays(UUID bossId) {
        VisualState st = states.get(bossId);
        return st == null ? List.of() : List.copyOf(st.displays);
    }

    public long auraPulses() {
        return auraPulses;
    }

    public long auraPulses(BossType type) {
        return auraPulsesByType.getOrDefault(type.id(), 0L);
    }

    public long auraParticleCalls(BossType type) {
        return auraParticleCallsByType.getOrDefault(type.id(), 0L);
    }

    public Map<String, Long> auraPulsesByType() {
        return Collections.unmodifiableMap(auraPulsesByType);
    }

    /** 0.2.1 진단용: 빛기둥 펄스 횟수(보스 1마리당 1펄스 = 1). */
    public long highlightPillarPulses() {
        return highlightPillarPulses;
    }

    /** 0.3.0 진단용: 진(眞) 보스 보라 빛기둥 펄스 횟수. */
    public long highlightTruePillarPulses() {
        return highlightTruePillarPulses;
    }

    /** 0.3.0 진단용: 종류별 누적 오라 파티클 개수(count 합 · 진(眞) 보스는 2배+추가). */
    public long auraParticleAmount(BossType type) {
        return auraParticleAmountByType.getOrDefault(type.id(), 0L);
    }

    /** 0.3.0 진단용: 등급별 누적 오라 파티클 개수(\"<id>:normal\" · \"<id>:true\"). */
    public long auraParticleAmount(BossType type, boolean trueBoss) {
        return auraParticleAmountByTier.getOrDefault(type.id() + (trueBoss ? ":true" : ":normal"), 0L);
    }

    /** 0.3.0 진단용: 이 보스(엔티티 UUID)가 등록된 발광 팀 이름 — 진(眞) 보스는 roymob_boss_dpur. */
    public boolean isTrueBossVisual(UUID bossId) {
        VisualState st = states.get(bossId);
        return st != null && st.trueBoss;
    }

    /** 0.2.1 진단용: 빛기둥 spawnParticle 호출 횟수(1펄스당 17회 — 2..10블록 · 0.5 간격). */
    public long highlightPillarParticleCalls() {
        return highlightPillarParticleCalls;
    }

    /** 0.2.1 진단용: 발광 윤곽선이 적용된 누적 횟수. */
    public long highlightGlowApplied() {
        return highlightGlowApplied;
    }

    /** 0.2.1 진단용: 현재 발광 상태인 활성 보스 수. */
    public int glowingBossCount() {
        int n = 0;
        for (VisualState st : states.values()) {
            if (!st.glowingApplied) {
                continue;
            }
            Entity e = Bukkit.getEntity(st.bossId);
            if (e instanceof LivingEntity le && le.isValid() && le.isGlowing()) {
                n++;
            }
        }
        return n;
    }

    /** 0.2.1 진단용: 이 보스에 발광 윤곽선이 적용되어 있는지. */
    public boolean isGlowing(UUID bossId) {
        VisualState st = states.get(bossId);
        if (st == null || !st.glowingApplied) {
            return false;
        }
        Entity e = Bukkit.getEntity(bossId);
        return e instanceof LivingEntity le && le.isValid() && le.isGlowing();
    }

    /** 0.2.1 진단용: 이 보스가 등록된 발광 팀 이름(없으면 null). */
    public String glowTeamOf(UUID bossId) {
        VisualState st = states.get(bossId);
        return st == null ? null : st.glowTeam;
    }
}
