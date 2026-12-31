package com.roy.royrpg.special;

import com.roy.roycore.RoyCorePlugin;
import com.roy.royrpg.RoyRPGPlugin;
import com.roy.royrpg.util.Msg;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataHolder;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;

/**
 * 0.7.0 정예 몬스터 생성기 (등급 ELITE / BOSS · 역할 5종 · 속성 4종).
 *
 * <ul>
 *   <li><b>{@code RoyCore.isFrontierWorld(world)}일 때만 동작</b>합니다. Homestead · Haven · 분리 월드는 100% 바닐라 그대로입니다.</li>
 *   <li>PDC 태그(네임스페이스 {@code roymc}): {@code special_tier} · {@code special_role} · {@code special_element} ·
 *       {@code bounty_owner}(현상수배 전용 소환 몹) · {@code special_summon}(소환사 미니 몹 — 무한 분열 방지).</li>
 *   <li>등급: ELITE(SCALE 1.15 · HP 1.5x · ATK 1.25x) / BOSS(SCALE 1.40 · HP 3.0x · ATK 1.5x).
 *       기존 {@code MobScalingService} 배율과 합산되되 총 HP 배율은 {@code special.max-total-hp-multiplier}(3.0x) 상한이고,
 *       PDC {@code roymc:special_tier} + {@code roymc:mob_scale} 로 중복 스케일링을 막습니다.</li>
 *   <li>오라 파티클: 주기(기본 20틱) · 반경 32m 내 플레이어가 있을 때만 속성 파티클 2개 — 경량(N95 부하 최소).</li>
 * </ul>
 */
public final class SpecialMobFactory {
    /** 등급 문자열: ELITE / BOSS. */
    public static final NamespacedKey PDC_TIER = new NamespacedKey("roymc", "special_tier");
    /** 역할 문자열: CHARGER / SNIPER / BOMBER / SUMMONER / ARMORED. */
    public static final NamespacedKey PDC_ROLE = new NamespacedKey("roymc", "special_role");
    /** 속성 문자열: FIRE / FROST / POISON / IRON. */
    public static final NamespacedKey PDC_ELEMENT = new NamespacedKey("roymc", "special_element");
    /** 현상수배 전용 소환 몹일 때 소유 플레이어 UUID 문자열. */
    public static final NamespacedKey PDC_BOUNTY_OWNER = new NamespacedKey("roymc", "bounty_owner");
    /** 소환사가 소환한 미니 몹 표식 — 이 태그가 있으면 정예 승격·재소환 대상에서 제외합니다(무한 분열 방지). */
    public static final NamespacedKey PDC_SUMMON = new NamespacedKey("roymc", "special_summon");
    /** 자폭형·소환사의 1회성 효과가 이미 발동했는지 표식. */
    public static final NamespacedKey PDC_ROLE_USED = new NamespacedKey("roymc", "special_role_used");

    /** SNIPER 역할이 어울리는 원거리 몹. */
    public static final List<EntityType> RANGED_TYPES = List.of(
            EntityType.SKELETON, EntityType.STRAY, EntityType.BOGGED,
            EntityType.PILLAGER, EntityType.BLAZE, EntityType.WITCH);
    /** 일반(근접) 정예 후보 몹. */
    public static final List<EntityType> MELEE_TYPES = List.of(
            EntityType.ZOMBIE, EntityType.HUSK, EntityType.DROWNED, EntityType.SPIDER,
            EntityType.CAVE_SPIDER, EntityType.CREEPER, EntityType.ZOMBIFIED_PIGLIN,
            EntityType.VINDICATOR, EntityType.ENDERMAN);

    private static final EquipmentSlot[] ARMOR_SLOTS = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };

    private final RoyRPGPlugin plugin;
    /** 0.14.3: 정예(ELITE) 외형 — 전용 투구(elite_crest) + GOLD 발광 서비스. */
    private final EliteVisualService eliteVisual;
    private final NamespacedKey modScale;
    private final NamespacedKey modHp;
    private final NamespacedKey modAtk;
    private final NamespacedKey modRoleSpeed;
    private final NamespacedKey modRoleKnockback;
    private final NamespacedKey modRoleArmor;
    private final NamespacedKey modElemKbr;
    private final NamespacedKey modElemArmor;
    private final NamespacedKey modMinionScale;
    private final NamespacedKey modMinionHp;

    /** 오라 파티클용 추적 목록 — UUID → 속성. 청크 언로드 시 제거되고 ChunkLoadEvent에서 다시 등록됩니다. */
    private final Map<UUID, SpecialElement> tracked = new ConcurrentHashMap<>();
    /** 오라 판정용 플레이어 공급. 기본은 world.getPlayers(), 자동 검증에서는 가짜 플레이어로 교체합니다. */
    private volatile Function<World, Collection<? extends Player>> playerSource = world -> new ArrayList<>(world.getPlayers());
    private volatile BukkitTask auraTask;

    public SpecialMobFactory(RoyRPGPlugin plugin) {
        this.plugin = plugin;
        this.eliteVisual = new EliteVisualService(plugin);
        this.modScale = plugin.key("special_scale");
        this.modHp = plugin.key("special_hp");
        this.modAtk = plugin.key("special_atk");
        this.modRoleSpeed = plugin.key("special_role_speed");
        this.modRoleKnockback = plugin.key("special_role_knockback");
        this.modRoleArmor = plugin.key("special_role_armor");
        this.modElemKbr = plugin.key("special_elem_kbr");
        this.modElemArmor = plugin.key("special_elem_armor");
        this.modMinionScale = plugin.key("special_minion_scale");
        this.modMinionHp = plugin.key("special_minion_hp");
    }

    /** 0.14.3 정예 외형 서비스. */
    public EliteVisualService eliteVisual() {
        return eliteVisual;
    }

    /** 자동 검증용 플레이어 공급 교체. null이면 기본(world.getPlayers())으로 되돌립니다. */
    public void setPlayerSource(Function<World, Collection<? extends Player>> source) {
        this.playerSource = source == null ? world -> new ArrayList<>(world.getPlayers()) : source;
    }

    // ------------------------------------------------------------------
    // 주기 태스크 (오라 파티클)
    // ------------------------------------------------------------------

    public void start() {
        // 0.14.3: 이전 실행(크래시 포함)에서 남은 정예 발광 팀 엔트리 청소
        try {
            eliteVisual.cleanupStale();
        } catch (RuntimeException ignored) {
            // 무시
        }
        restartTask();
    }

    public void restartTask() {
        if (auraTask != null) {
            auraTask.cancel();
            auraTask = null;
        }
        long interval = plugin.rpgConfig().specialAuraIntervalTicks();
        auraTask = Bukkit.getScheduler().runTaskTimer(plugin, this::auraTick, interval, interval);
    }

    public void stop() {
        if (auraTask != null) {
            auraTask.cancel();
            auraTask = null;
        }
        tracked.clear();
        // 0.14.3: 서버 종료 시 정예 발광 팀 엔트리 100% 제거
        try {
            eliteVisual.cleanupAll();
        } catch (RuntimeException ignored) {
            // 무시
        }
    }

    public boolean isAuraTaskRunning() {
        return auraTask != null && !auraTask.isCancelled();
    }

    /** 모든 추적 중인 정예 몹에 경량 오라 파티클을 시도합니다. */
    public void auraTick() {
        if (tracked.isEmpty()) {
            return;
        }
        for (Map.Entry<UUID, SpecialElement> entry : new ArrayList<>(tracked.entrySet())) {
            Entity entity = Bukkit.getEntity(entry.getKey());
            if (!(entity instanceof LivingEntity living) || !living.isValid() || living.isDead()) {
                tracked.remove(entry.getKey());
                try {
                    eliteVisual.cleanup(entry.getKey());
                } catch (RuntimeException ignored) {
                    // 무시
                }
                continue;
            }
            emitAura(living, entry.getValue());
        }
    }

    /**
     * 속성 오라 파티클 1회 방출 — 같은 월드의 반경 {@code special.aura-near-radius} 안에 플레이어가 있을 때만
     * 적은 수(기본 2개)를 뿌립니다. 방출했으면 true.
     */
    public boolean emitAura(LivingEntity entity, SpecialElement element) {
        if (entity == null || element == null) {
            return false;
        }
        World world = entity.getWorld();
        if (world == null) {
            return false;
        }
        double radius = plugin.rpgConfig().specialAuraNearRadius();
        double radiusSq = radius * radius;
        boolean near = radius <= 0.0;
        if (!near) {
            Collection<? extends Player> candidates;
            try {
                candidates = playerSource.apply(world);
            } catch (RuntimeException ex) {
                candidates = null;
            }
            if (candidates != null) {
                Location loc = entity.getLocation();
                for (Player candidate : candidates) {
                    if (candidate == null || !candidate.isOnline()) {
                        continue;
                    }
                    World pw = candidate.getWorld();
                    if (pw == null || !pw.equals(world)) {
                        continue;
                    }
                    try {
                        if (candidate.getLocation().distanceSquared(loc) <= radiusSq) {
                            near = true;
                            break;
                        }
                    } catch (IllegalArgumentException ignored) {
                        // 다른 월드 등
                    }
                }
            }
        }
        if (!near) {
            return false;
        }
        Location at = entity.getLocation().add(0, Math.max(0.5, entity.getHeight() * 0.8), 0);
        try {
            world.spawnParticle(element.auraParticle(), at, plugin.rpgConfig().specialAuraParticleCount(),
                    0.25, 0.25, 0.25, 0.0);
        } catch (RuntimeException ex) {
            return false;
        }
        return true;
    }

    // ------------------------------------------------------------------
    // 등록 / 조회
    // ------------------------------------------------------------------

    public void register(LivingEntity entity, SpecialElement element) {
        if (entity != null && element != null) {
            tracked.put(entity.getUniqueId(), element);
        }
    }

    /** 청크 로드 시 PDC가 남아 있는 정예 몹을 오라 추적에 다시 올립니다. */
    public void registerIfSpecial(Entity entity) {
        if (entity instanceof LivingEntity living && isSpecial(living)) {
            SpecialElement element = elementOf(living);
            if (element != null) {
                tracked.put(living.getUniqueId(), element);
            }
            // 0.14.3: ELITE 면 청크 재로드 후에도 전용 투구·GOLD 발광을 다시 입힙니다.
            if (tierOf(living) == SpecialTier.ELITE) {
                try {
                    eliteVisual.apply(living);
                } catch (RuntimeException ignored) {
                    // 무시
                }
            }
        }
    }

    public void unregister(Entity entity) {
        if (entity != null) {
            tracked.remove(entity.getUniqueId());
        }
    }

    public boolean isTracked(Entity entity) {
        return entity != null && tracked.containsKey(entity.getUniqueId());
    }

    public int trackedCount() {
        return tracked.size();
    }

    // ------------------------------------------------------------------
    // 생성 / 승격 API
    // ------------------------------------------------------------------

    /** 0.7.0 A안: 현상수배 전용 정예 1마리 소환(Frontier 전용). */
    public LivingEntity spawnElite(Location loc, EntityType type, SpecialRole role, SpecialElement element, UUID bountyOwner) {
        return spawnSpecial(loc, type, SpecialTier.ELITE, role, element, bountyOwner);
    }

    /** 정예 1마리 소환(소유자 없음). */
    public LivingEntity createElite(Location loc, EntityType type, SpecialRole role, SpecialElement element) {
        return spawnElite(loc, type, role, element, null);
    }

    /** 0.7.0 BOSS 공개 API — 4·5단계 웨이브·탑에서 재사용합니다 (SCALE 1.40 · HP 3.0x · ATK 1.5x). */
    public LivingEntity createBoss(Location loc, EntityType type, SpecialRole role, SpecialElement element) {
        return spawnSpecial(loc, type, SpecialTier.BOSS, role, element, null);
    }

    private LivingEntity spawnSpecial(Location loc, EntityType type, SpecialTier tier,
                                      SpecialRole role, SpecialElement element, UUID bountyOwner) {
        if (loc == null || loc.getWorld() == null || type == null || tier == null || role == null || element == null) {
            return null;
        }
        if (!plugin.rpgConfig().specialEnabled()) {
            return null;
        }
        RoyCorePlugin core = RoyCorePlugin.instanceOrNull();
        if (core == null || !core.isFrontierWorld(loc.getWorld())) {
            return null; // Frontier 전용 — 다른 월드는 100% 바닐라 그대로
        }
        Class<? extends Entity> cls = type.getEntityClass();
        if (cls == null || !Monster.class.isAssignableFrom(cls)) {
            return null;
        }
        LivingEntity spawned;
        try {
            spawned = loc.getWorld().spawn(loc, cls.asSubclass(LivingEntity.class),
                    CreatureSpawnEvent.SpawnReason.CUSTOM, false, null);
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("정예 몹 소환 실패: " + type + " @ " + loc + " — " + ex.getMessage());
            return null;
        }
        if (spawned == null) {
            return null;
        }
        LivingEntity promoted = promote(spawned, tier, role, element, bountyOwner);
        if (promoted == null) {
            try {
                spawned.remove();
            } catch (RuntimeException ignored) {
                // 이미 제거됨
            }
            return null;
        }
        return promoted;
    }

    /**
     * 이미 스폰된 적대 {@link Monster}를 특수 몹으로 승격합니다.
     * Frontier 월드가 아니거나, 이미 특수 몹이거나, 소환사 미니 몹이면 null을 돌려줍니다(중복 스케일링 금지).
     */
    public LivingEntity promote(LivingEntity entity, SpecialTier tier, SpecialRole role,
                                SpecialElement element, UUID bountyOwner) {
        if (entity == null || tier == null || role == null || element == null) {
            return null;
        }
        if (!plugin.rpgConfig().specialEnabled()) {
            return null;
        }
        RoyCorePlugin core = RoyCorePlugin.instanceOrNull();
        if (core == null || !core.isFrontierWorld(entity.getWorld())) {
            return null; // 다른 월드(Homestead·Haven·Arcade·Atelier 등)는 100% 바닐라 그대로
        }
        if (!(entity instanceof Monster)) {
            return null;
        }
        if (isSpecial(entity) || isSummoned(entity)) {
            return null; // 중복 스케일링·무한 분열 방지
        }
        // SNIPER는 원거리 몹 전용 — 근접 몹에 지정되면 돌격병으로 대체합니다.
        SpecialRole effectiveRole = role == SpecialRole.SNIPER && !isRangedType(entity.getType())
                ? SpecialRole.CHARGER : role;

        // 1) PDC 태그
        PersistentDataContainer pdc = entity.getPersistentDataContainer();
        pdc.set(PDC_TIER, PersistentDataType.STRING, tier.id());
        pdc.set(PDC_ROLE, PersistentDataType.STRING, effectiveRole.id());
        pdc.set(PDC_ELEMENT, PersistentDataType.STRING, element.id());
        if (bountyOwner != null) {
            pdc.set(PDC_BOUNTY_OWNER, PersistentDataType.STRING, bountyOwner.toString());
        }

        // 2) 등급 배율 (ELITE 1.15 / 1.5x / 1.25x · BOSS 1.40 / 3.0x / 1.5x)
        var cfg = plugin.rpgConfig();
        double scale = cfg.specialTierScale(tier);
        double hpMult = cfg.specialTierHpMultiplier(tier);
        double atkMult = cfg.specialTierAtkMultiplier(tier);
        applyModifier(entity, Attribute.SCALE, modScale, scale - 1.0, AttributeModifier.Operation.ADD_SCALAR);
        applyModifier(entity, Attribute.MAX_HEALTH, modHp, hpMult - 1.0, AttributeModifier.Operation.ADD_SCALAR);
        applyModifier(entity, Attribute.ATTACK_DAMAGE, modAtk, atkMult - 1.0, AttributeModifier.Operation.ADD_SCALAR);
        fillHealth(entity);

        // 3) 역할 속성
        switch (effectiveRole) {
            case CHARGER -> {
                applyModifier(entity, Attribute.MOVEMENT_SPEED, modRoleSpeed,
                        cfg.specialRoleDouble(SpecialRole.CHARGER, "speed-bonus", 0.25),
                        AttributeModifier.Operation.ADD_SCALAR);
                applyModifier(entity, Attribute.ATTACK_KNOCKBACK, modRoleKnockback,
                        cfg.specialRoleDouble(SpecialRole.CHARGER, "attack-knockback", 0.6),
                        AttributeModifier.Operation.ADD_NUMBER);
            }
            case ARMORED -> applyModifier(entity, Attribute.ARMOR, modRoleArmor,
                    cfg.specialRoleDouble(SpecialRole.ARMORED, "armor-bonus", 6.0),
                    AttributeModifier.Operation.ADD_NUMBER);
            default -> {
                // SNIPER·BOMBER·SUMMONER는 별도 속성 없음(리스너에서 처리)
            }
        }

        // 4) 속성(원소) 속성 — IRON은 넉백 저항 0.4 + 방어력 +4
        if (element == SpecialElement.IRON) {
            applyModifier(entity, Attribute.KNOCKBACK_RESISTANCE, modElemKbr,
                    cfg.specialElementDouble(SpecialElement.IRON, "knockback-resistance", 0.4),
                    AttributeModifier.Operation.ADD_NUMBER);
            applyModifier(entity, Attribute.ARMOR, modElemArmor,
                    cfg.specialElementDouble(SpecialElement.IRON, "armor-bonus", 4.0),
                    AttributeModifier.Operation.ADD_NUMBER);
        }

        // 5) 장비 일부(가죽/금/철) + 역할 무기
        applyGear(entity, tier, effectiveRole);
        // 5-b) 0.14.3: 정예(ELITE) 전용 외형 — elite_crest 투구(스탯 변동 0 · 드랍 0%) + GOLD 발광 팀
        if (tier == SpecialTier.ELITE) {
            try {
                eliteVisual.apply(entity);
            } catch (RuntimeException ex) {
                plugin.getLogger().warning("정예 외형 적용 실패: " + entity.getType() + " — " + ex.getMessage());
            }
        }

        // 6) 이름표 "[정예] 화염 돌격병 좀비"
        String label = displayLabel(tier, effectiveRole, element, mobName(entity.getType()));
        try {
            entity.customName(Msg.parse(label, Map.of()));
            entity.setCustomNameVisible(cfg.specialNameVisible());
        } catch (RuntimeException ignored) {
            // 이름표 설정 실패는 무시
        }

        // 7) 기존 동적 난이도(MobScalingService)와 합산 — 총 HP 3.0x 상한은 MobScalingService가 계산합니다.
        //    관리자가 scaling.enabled=false로 끈 상태면 정예도 동적 배율을 받지 않습니다.
        if (cfg.scalingEnabled() && plugin.mobScalingService() != null) {
            plugin.mobScalingService().applyScaling(entity);
        }
        register(entity, element);
        return entity;
    }

    private void fillHealth(LivingEntity entity) {
        AttributeInstance hp = entity.getAttribute(Attribute.MAX_HEALTH);
        if (hp == null) {
            return;
        }
        try {
            entity.setHealth(hp.getValue());
        } catch (RuntimeException ignored) {
            // 최대 체력 설정이 막히는 특수 엔티티는 최대 체력만 올라갑니다.
        }
    }

    private void applyModifier(LivingEntity entity, Attribute attribute, NamespacedKey key,
                               double amount, AttributeModifier.Operation operation) {
        if (Math.abs(amount) < 1e-9) {
            return;
        }
        AttributeInstance instance = entity.getAttribute(attribute);
        if (instance == null) {
            return; // 이 엔티티가 지원하지 않는 속성
        }
        try {
            instance.removeModifier(key);
            instance.addTransientModifier(new AttributeModifier(key, amount, operation));
        } catch (RuntimeException ignored) {
            // 속성 적용 실패는 무시
        }
    }

    // ------------------------------------------------------------------
    // 장비 (가죽/금/철 일부 + 역할 무기)
    // ------------------------------------------------------------------

    private void applyGear(LivingEntity entity, SpecialTier tier, SpecialRole role) {
        EntityEquipment eq;
        try {
            eq = entity.getEquipment();
        } catch (RuntimeException ex) {
            eq = null;
        }
        if (eq == null) {
            return; // 크리퍼·거미 등 장비 슬롯이 없는 몹
        }
        Random rng = new Random(entity.getUniqueId().getMostSignificantBits()
                ^ entity.getUniqueId().getLeastSignificantBits());
        List<EquipmentSlot> slots = new ArrayList<>(List.of(ARMOR_SLOTS));
        Collections.shuffle(slots, rng);
        int pieces = tier == SpecialTier.BOSS ? 3 : 2; // "일부" — 정예 2부위, 보스 3부위
        for (int i = 0; i < Math.min(pieces, slots.size()); i++) {
            EquipmentSlot slot = slots.get(i);
            MaterialChoice pick = pickArmor(slot, tier, role, rng);
            if (pick == null) {
                continue;
            }
            try {
                eq.setItem(slot, new ItemStack(pick.material()));
                eq.setDropChance(slot, 0.0F);
            } catch (RuntimeException ignored) {
                // 장비 부착 불가
            }
        }
        // 역할 무기 — 주손이 비어 있을 때만
        try {
            ItemStack hand = eq.getItemInMainHand();
            boolean empty = hand == null || hand.getType().isAir();
            if (role == SpecialRole.SNIPER) {
                if (empty) {
                    eq.setItemInMainHand(new ItemStack(org.bukkit.Material.BOW), true);
                    eq.setItemInMainHandDropChance(0.0F);
                }
            } else if (empty && role == SpecialRole.CHARGER) {
                eq.setItemInMainHand(new ItemStack(org.bukkit.Material.IRON_SWORD), true);
                eq.setItemInMainHandDropChance(0.0F);
            } else if (empty && role == SpecialRole.ARMORED) {
                eq.setItemInMainHand(new ItemStack(org.bukkit.Material.IRON_AXE), true);
                eq.setItemInMainHandDropChance(0.0F);
            }
        } catch (RuntimeException ignored) {
            // 무기 부착 불가
        }
    }

    private record MaterialChoice(org.bukkit.Material material) {
    }

    private MaterialChoice pickArmor(EquipmentSlot slot, SpecialTier tier, SpecialRole role, Random rng) {
        org.bukkit.Material[] pool = switch (slot) {
            case HEAD -> new org.bukkit.Material[]{
                    org.bukkit.Material.LEATHER_HELMET, org.bukkit.Material.GOLDEN_HELMET, org.bukkit.Material.IRON_HELMET};
            case CHEST -> new org.bukkit.Material[]{
                    org.bukkit.Material.LEATHER_CHESTPLATE, org.bukkit.Material.GOLDEN_CHESTPLATE,
                    org.bukkit.Material.IRON_CHESTPLATE};
            case LEGS -> new org.bukkit.Material[]{
                    org.bukkit.Material.LEATHER_LEGGINGS, org.bukkit.Material.GOLDEN_LEGGINGS,
                    org.bukkit.Material.IRON_LEGGINGS};
            case FEET -> new org.bukkit.Material[]{
                    org.bukkit.Material.LEATHER_BOOTS, org.bukkit.Material.GOLDEN_BOOTS, org.bukkit.Material.IRON_BOOTS};
            default -> new org.bukkit.Material[0];
        };
        if (pool.length == 0) {
            return null;
        }
        if (tier == SpecialTier.BOSS || role == SpecialRole.ARMORED) {
            return new MaterialChoice(pool[2]); // 보스·철갑형은 철 장비
        }
        return new MaterialChoice(pool[rng.nextInt(pool.length)]);
    }

    // ------------------------------------------------------------------
    // 역할 1회성 효과 (BOMBER · SUMMONER) — SpecialMobListener가 체력 임계에서 호출
    // ------------------------------------------------------------------

    /** BOMBER(블록 파괴 없는 폭발) · SUMMONER(미니 몹 2마리) 효과를 1회 발동합니다. 이미 쓴 몹이면 false. */
    public boolean triggerRoleOnce(LivingEntity entity, SpecialRole role) {
        if (entity == null || role == null || !isSpecial(entity)) {
            return false;
        }
        PersistentDataContainer pdc = entity.getPersistentDataContainer();
        if (pdc.has(PDC_ROLE_USED, PersistentDataType.STRING)) {
            return false;
        }
        pdc.set(PDC_ROLE_USED, PersistentDataType.STRING, "1");
        var cfg = plugin.rpgConfig();
        if (role == SpecialRole.BOMBER) {
            Location loc = entity.getLocation();
            World world = loc.getWorld();
            if (world == null) {
                return false;
            }
            try {
                world.spawnParticle(Particle.EXPLOSION, loc.clone().add(0, 0.5, 0), 1, 0.0, 0.0, 0.0, 0.0);
                world.spawnParticle(Particle.FLAME, loc.clone().add(0, 0.6, 0), 12, 0.3, 0.3, 0.3, 0.02);
                world.spawnParticle(Particle.LARGE_SMOKE, loc.clone().add(0, 0.6, 0), 6, 0.25, 0.25, 0.25, 0.01);
                world.playSound(loc, org.bukkit.Sound.ENTITY_GENERIC_EXPLODE, 1.0F, 1.0F);
            } catch (RuntimeException ignored) {
                // 파티클·소리 실패는 무시
            }
            float power = (float) Math.max(0.5, Math.min(6.0,
                    cfg.specialRoleDouble(SpecialRole.BOMBER, "explosion-power", 2.0)));
            // 핵심: setFire=false · breakBlocks=false — 블록을 파괴하지 않는 폭발
            try {
                world.createExplosion(loc, power, false, false, entity);
            } catch (RuntimeException ex) {
                plugin.getLogger().warning("자폭형 폭발 생성 실패: " + ex.getMessage());
                return false;
            }
            return true;
        }
        if (role == SpecialRole.SUMMONER) {
            return summonMinions(entity);
        }
        return false;
    }

    /** 소환사 미니 몹 소환 — 주변 {@code roymc:special_summon} 수가 상한 이상이면 생략합니다. */
    private boolean summonMinions(LivingEntity entity) {
        var cfg = plugin.rpgConfig();
        World world = entity.getWorld();
        if (world == null) {
            return false;
        }
        double radius = Math.max(4.0, cfg.specialRoleDouble(SpecialRole.SUMMONER, "summon-radius", 16.0));
        int maxNearby = Math.max(0, cfg.specialRoleInt(SpecialRole.SUMMONER, "max-nearby-summoned", 6));
        int nearby = 0;
        try {
            for (Entity other : entity.getLocation().getNearbyEntities(radius, radius, radius)) {
                if (!other.getUniqueId().equals(entity.getUniqueId()) && isSummoned(other)) {
                    nearby++;
                }
            }
        } catch (RuntimeException ignored) {
            nearby = 0;
        }
        Location center = entity.getLocation();
        try {
            world.spawnParticle(Particle.PORTAL, center.clone().add(0, 1.0, 0), 24, 0.4, 0.4, 0.4, 0.1);
            world.playSound(center, org.bukkit.Sound.ENTITY_EVOKER_CAST_SPELL, 1.0F, 0.9F);
        } catch (RuntimeException ignored) {
            // 파티클·소리 실패는 무시
        }
        if (nearby >= maxNearby) {
            return false; // 상한 보호 — 무한 분열 방지
        }
        int count = Math.max(1, Math.min(6, cfg.specialRoleInt(SpecialRole.SUMMONER, "summon-count", 2)));
        count = Math.min(count, Math.max(0, maxNearby - nearby));
        EntityType minionType = parseEntityType(
                cfg.specialRoleString(SpecialRole.SUMMONER, "minion-type", "ZOMBIE"), EntityType.ZOMBIE);
        double minionScale = cfg.specialRoleDouble(SpecialRole.SUMMONER, "minion-scale", 0.8);
        double minionHp = cfg.specialRoleDouble(SpecialRole.SUMMONER, "minion-hp-multiplier", 0.5);
        int spawned = 0;
        for (int i = 0; i < count; i++) {
            Class<? extends Entity> cls = minionType.getEntityClass();
            if (cls == null || !Monster.class.isAssignableFrom(cls) || !LivingEntity.class.isAssignableFrom(cls)) {
                break;
            }
            double ox = (i % 2 == 0 ? 1.0 : -1.0) * (0.8 + 0.4 * i);
            double oz = (i % 2 == 0 ? -1.0 : 1.0) * (0.8 + 0.3 * i);
            Location loc = center.clone().add(ox, 0.0, oz);
            try {
                LivingEntity minion = world.spawn(loc, cls.asSubclass(LivingEntity.class),
                        CreatureSpawnEvent.SpawnReason.CUSTOM, false, null);
                if (minion == null) {
                    continue;
                }
                PersistentDataContainer pdc = minion.getPersistentDataContainer();
                pdc.set(PDC_SUMMON, PersistentDataType.STRING, "1");
                applyModifier(minion, Attribute.SCALE, modMinionScale, minionScale - 1.0,
                        AttributeModifier.Operation.ADD_SCALAR);
                applyModifier(minion, Attribute.MAX_HEALTH, modMinionHp, minionHp - 1.0,
                        AttributeModifier.Operation.ADD_SCALAR);
                fillHealth(minion);
                try {
                    minion.customName(Msg.parse("<gray>미니 " + mobName(minionType) + " (소환수)</gray>", Map.of()));
                    minion.setCustomNameVisible(false);
                } catch (RuntimeException ignored) {
                    // 이름표 실패 무시
                }
                spawned++;
            } catch (RuntimeException ignored) {
                // 소환 실패한 개체는 건너뜀
            }
        }
        return spawned > 0;
    }

    private static EntityType parseEntityType(String raw, EntityType fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        try {
            return EntityType.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return fallback;
        }
    }

    // ------------------------------------------------------------------
    // 속성(원소) 효과 — SpecialMobListener가 근접 교전에서 호출
    // ------------------------------------------------------------------

    /** 속성 효과를 대상에게 적용합니다(FIRE 연소 2초 · FROST 둔화 2초 · POISON 독 3초 · IRON 파티클). */
    public void applyElementEffect(LivingEntity target, SpecialElement element) {
        if (target == null || element == null || !target.isValid()) {
            return;
        }
        var cfg = plugin.rpgConfig();
        World world = target.getWorld();
        Location at = target.getLocation().add(0, Math.max(0.5, target.getHeight() * 0.6), 0);
        try {
            switch (element) {
                case FIRE -> {
                    int ticks = Math.max(1, cfg.specialElementInt(SpecialElement.FIRE, "burn-ticks", 40));
                    target.setFireTicks(Math.max(target.getFireTicks(), ticks));
                    if (world != null) {
                        world.spawnParticle(Particle.FLAME, at, 10, 0.3, 0.3, 0.3, 0.02);
                    }
                }
                case FROST -> {
                    int ticks = Math.max(1, cfg.specialElementInt(SpecialElement.FROST, "slow-ticks", 40));
                    int amp = Math.max(0, cfg.specialElementInt(SpecialElement.FROST, "slow-amplifier", 1));
                    target.addPotionEffect(new org.bukkit.potion.PotionEffect(
                            org.bukkit.potion.PotionEffectType.SLOWNESS, ticks, amp));
                    if (world != null) {
                        world.spawnParticle(Particle.SNOWFLAKE, at, 10, 0.3, 0.3, 0.3, 0.01);
                    }
                }
                case POISON -> {
                    int ticks = Math.max(1, cfg.specialElementInt(SpecialElement.POISON, "poison-ticks", 60));
                    int amp = Math.max(0, cfg.specialElementInt(SpecialElement.POISON, "poison-amplifier", 0));
                    target.addPotionEffect(new org.bukkit.potion.PotionEffect(
                            org.bukkit.potion.PotionEffectType.POISON, ticks, amp));
                    if (world != null) {
                        world.spawnParticle(Particle.ITEM_SLIME, at, 8, 0.3, 0.3, 0.3, 0.02);
                        world.spawnParticle(Particle.ENTITY_EFFECT, at, 8, 0.3, 0.3, 0.3, 0.01);
                    }
                }
                case IRON -> {
                    if (world != null) {
                        world.spawnParticle(Particle.CRIT, at, 6, 0.3, 0.3, 0.3, 0.05);
                    }
                }
            }
        } catch (RuntimeException ignored) {
            // 파티클·포션 적용 실패는 무시
        }
    }

    // ------------------------------------------------------------------
    // 보상·이름 도우미
    // ------------------------------------------------------------------

    /** 처치 XP 배율 — ELITE 2.0x / BOSS 3.0x (특수 몹이 아니면 1.0). */
    public double killXpMultiplier(Entity entity) {
        SpecialTier tier = tierOf(entity);
        if (tier == null) {
            return 1.0;
        }
        return plugin.rpgConfig().specialTierXpMultiplier(tier);
    }

    /** 이름표 전체 문구: {@code [정예] 화염 돌격병 좀비}. */
    public String displayLabel(SpecialTier tier, SpecialRole role, SpecialElement element, String mobName) {
        String raw = plugin.rpgConfig().specialNameFormat();
        return raw.replace("{tier}", tier == null ? "" : tier.displayName())
                .replace("{element}", element == null ? "" : element.displayName())
                .replace("{role}", role == null ? "" : role.displayName())
                .replace("{mob}", mobName == null ? "" : mobName)
                .trim().replaceAll("\\s+", " ");
    }

    /** 나침반·알림용 짧은 이름: {@code 화염 좌비} (속성 + 몹 이름). */
    public String shortLabel(Entity entity) {
        if (entity == null) {
            return "정예";
        }
        SpecialElement element = elementOf(entity);
        String mob = mobName(entity.getType());
        return element == null ? mob : element.displayName() + " " + mob;
    }

    /** 몹 한글 이름 — config {@code scaling.mob-names} 우선, 없으면 게임 기본 이름/타입명. */
    public String mobName(EntityType type) {
        if (type == null) {
            return "몬스터";
        }
        String configured = plugin.rpgConfig().scalingMobName(type);
        if (configured != null && !configured.isBlank()) {
            return configured;
        }
        return type.name();
    }

    public static boolean isRangedType(EntityType type) {
        return type != null && RANGED_TYPES.contains(type);
    }

    // ------------------------------------------------------------------
    // PDC 정적 판독
    // ------------------------------------------------------------------

    public static boolean isSpecial(Entity entity) {
        return tierOf(entity) != null;
    }

    public static boolean isSummoned(Entity entity) {
        return hasString(entity, PDC_SUMMON);
    }

    public static SpecialTier tierOf(Entity entity) {
        return readEnum(entity, PDC_TIER, SpecialTier::fromId);
    }

    public static SpecialRole roleOf(Entity entity) {
        return readEnum(entity, PDC_ROLE, SpecialRole::fromId);
    }

    public static SpecialElement elementOf(Entity entity) {
        return readEnum(entity, PDC_ELEMENT, SpecialElement::fromId);
    }

    public static UUID bountyOwnerOf(Entity entity) {
        String raw = readString(entity, PDC_BOUNTY_OWNER);
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return UUID.fromString(raw);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    public static boolean hasRoleUsed(Entity entity) {
        return hasString(entity, PDC_ROLE_USED);
    }

    private static boolean hasString(Entity entity, NamespacedKey key) {
        return readString(entity, key) != null;
    }

    private static String readString(Entity entity, NamespacedKey key) {
        if (!(entity instanceof PersistentDataHolder holder)) {
            return null;
        }
        try {
            return holder.getPersistentDataContainer().get(key, PersistentDataType.STRING);
        } catch (RuntimeException ex) {
            return null;
        }
    }

    private static <T> T readEnum(Entity entity, NamespacedKey key, Function<String, T> parser) {
        String raw = readString(entity, key);
        return raw == null ? null : parser.apply(raw);
    }
}
