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
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * RoyMob 0.2.0 — 보스 4종 외형(장비 + 상시 오라 파티클) 서비스.
 *
 * <ul>
 *   <li><b>장비</b>({@code visual.equipment.enabled}): 스폰 시 전용 왕관/투구 · 염색 가죽 갑옷 · 전용 무기 자동 장착.
 *       장비 슬롯 드랍 확률은 모두 {@code 0.0f} (사망해도 절대 드랍되지 않음 · {@code BossListener}가 드랍 목록에서 한 번 더 제거).</li>
 *   <li><b>기간토스 투구</b>: {@code IRON_GOLEM} 렌더러에는 머리 슬롯/갑옷 레이어가 없어,
 *       {@code ItemDisplay} 1개를 소환해 보스 머리 꼭대기(스케일 2.6 반영 바운딩박스)로 매 틱 따라다니게 합니다.
 *       보스 사망·제거·서버 종료 시 100% 제거합니다(누수 0).</li>
 *   <li><b>상시 오라</b>({@code visual.aura.enabled}, {@code interval-ticks} 기본 10 = 0.5초):
 *       ignis 불꽃+용암+연기 · gigantos 흙/금빛 DUST+BLOCK 먼지 링 · ragnar ELECTRIC_SPARK+청백 DUST · nivea SNOWFLAKE+END_ROD.</li>
 * </ul>
 */
public final class BossVisualService {
    /** 활성 보스 1마리분 시각 상태. */
    private static final class VisualState {
        final UUID bossId;
        final BossType type;
        final List<UUID> displays = new ArrayList<>();

        VisualState(UUID bossId, BossType type) {
            this.bossId = bossId;
            this.type = type;
        }
    }

    private final RoyMobPlugin plugin;
    private final MobConfig config;
    private final MobItemFactory items;
    private final Map<UUID, VisualState> states = new LinkedHashMap<>();
    private final Map<String, Long> auraPulsesByType = new LinkedHashMap<>();
    private final Map<String, Long> auraParticleCallsByType = new LinkedHashMap<>();
    private BukkitTask task;
    private long ticks;
    private long auraPulses;

    public BossVisualService(RoyMobPlugin plugin, MobConfig config, MobItemFactory items) {
        this.plugin = plugin;
        this.config = config;
        this.items = items;
        for (BossType type : BossType.values()) {
            auraPulsesByType.put(type.id(), 0L);
            auraParticleCallsByType.put(type.id(), 0L);
        }
    }

    // ------------------------------------------------------------------
    // 생명주기
    // ------------------------------------------------------------------

    /** 1틱 주기 태스크 시작 (오라는 interval-ticks 마다, ItemDisplay 추적은 매 틱). */
    public void start() {
        stop();
        ticks = 0L;
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
    }

    /** 태스크만 중지합니다(디스플레이·상태는 그대로 — 재시작 시 이어서 추적). */
    public void stop() {
        if (task != null) {
            task.cancel();
            task = null;
        }
    }

    /** 서버 종료 — 태스크 중지 + 모든 추적 ItemDisplay 제거 + 상태 초기화. */
    public void shutdown() {
        stop();
        for (VisualState st : new ArrayList<>(states.values())) {
            removeDisplays(st);
        }
        states.clear();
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
        VisualState st = new VisualState(id, boss.type());
        states.put(id, st);
        if (!config.visualEquipmentEnabled()) {
            return;
        }
        try {
            equip(boss, st);
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("보스 외형 장비 적용 실패: " + boss.type.id() + " — " + ex.getMessage());
        }
    }

    /** 보스 제거/사망/무효화 시 호출 — 추적 ItemDisplay 100% 제거. */
    public void remove(UUID bossId) {
        if (bossId == null) {
            return;
        }
        VisualState st = states.remove(bossId);
        if (st != null) {
            removeDisplays(st);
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
                    emitAura(st.type, living);
                } catch (RuntimeException ignored) {
                    // 무시
                }
            }
        }
    }

    /** 보스 1마리 오라 1펄스 — 종류별 파티클(전부 순수 파티클, 블록 변경·화재 없음). */
    private void emitAura(BossType type, LivingEntity boss) {
        Location loc = boss.getLocation();
        World world = loc.getWorld();
        if (world == null) {
            return;
        }
        double r = Math.max(0.8, Math.min(6.0, boss.getWidth() * 0.55)); // 발밑 링 반경 (스케일 반영)
        double h = Math.max(1.0, boss.getHeight());                       // 키 (스케일 반영)
        int calls = 0;
        switch (type) {
            case IGNIS -> {
                world.spawnParticle(Particle.FLAME, loc.clone().add(0, 0.3, 0), 10,
                        r * 0.7, 0.25, r * 0.7, 0.02);
                world.spawnParticle(Particle.LAVA, loc.clone().add(0, h * 0.35, 0), 3,
                        r * 0.5, h * 0.25, r * 0.5, 0.0);
                world.spawnParticle(Particle.LARGE_SMOKE, loc.clone().add(0, h * 0.55, 0), 5,
                        r * 0.6, h * 0.2, r * 0.6, 0.01);
                calls = 3;
            }
            case GIGANTOS -> {
                world.spawnParticle(Particle.DUST, loc.clone().add(0, 0.2, 0), 14,
                        r * 0.8, 0.15, r * 0.8, 0.0, new Particle.DustOptions(Color.fromRGB(0xD6B25E), 1.5f));
                world.spawnParticle(Particle.DUST, loc.clone().add(0, 0.15, 0), 10,
                        r * 0.9, 0.1, r * 0.9, 0.0, new Particle.DustOptions(Color.fromRGB(0x8B6B3B), 2.0f));
                world.spawnParticle(Particle.BLOCK, loc.clone().add(0, 0.2, 0), 8,
                        r * 0.7, 0.2, r * 0.7, 0.0, Material.COARSE_DIRT.createBlockData());
                calls = 3;
            }
            case RAGNAR -> {
                world.spawnParticle(Particle.ELECTRIC_SPARK, loc.clone().add(0, h * 0.4, 0), 10,
                        r * 0.7, h * 0.3, r * 0.7, 0.05);
                world.spawnParticle(Particle.DUST, loc.clone().add(0, h * 0.45, 0), 10,
                        r * 0.6, h * 0.3, r * 0.6, 0.0, new Particle.DustOptions(Color.fromRGB(0x7CE8FF), 1.2f));
                calls = 2;
            }
            case NIVEA -> {
                world.spawnParticle(Particle.SNOWFLAKE, loc.clone().add(0, h * 0.35, 0), 12,
                        r * 0.7, h * 0.3, r * 0.7, 0.02);
                world.spawnParticle(Particle.END_ROD, loc.clone().add(0, h * 0.4, 0), 3,
                        r * 0.5, h * 0.25, r * 0.5, 0.0);
                calls = 2;
            }
        }
        auraPulses++;
        auraPulsesByType.merge(type.id(), 1L, Long::sum);
        auraParticleCallsByType.merge(type.id(), (long) calls, Long::sum);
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
}
