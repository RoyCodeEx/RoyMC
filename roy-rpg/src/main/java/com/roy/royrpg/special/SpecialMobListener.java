package com.roy.royrpg.special;

import com.roy.roycore.RoyCorePlugin;
import com.roy.royrpg.RoyRPGPlugin;
import com.roy.royrpg.enchants.SpecialEnchant;
import com.roy.royrpg.job.JobService;
import com.roy.royrpg.protection.ProtectionGuard;
import com.roy.royrpg.util.Msg;
import com.roy.royrpg.wave.WaveItemFactory;
import com.roy.royrpg.weapon.WeaponCategory;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

/**
 * 0.7.0 정예 몬스터 리스너.
 *
 * <ul>
 *   <li><b>B안 야생 스폰</b>: Frontier 월드에서 {@code CreatureSpawnEvent}(NATURAL 등 {@code special.wild-spawn-reasons}) 적대 몹을
 *       {@code special.wild-spawn-chance}(4%) 확률로 ELITE 승격. 반경 {@code special.wild-cap-radius}(64) 안에 정예가
 *       {@code special.wild-cap-count}(2)마리 이상이면 스킵. 관리자 토글 {@code special.wild-enabled} OFF면 동작하지 않습니다.</li>
 *   <li>역할·속성 피해 효과(SNIPER 화살 1.25x · CHARGER 넉백 · ARMORED 20% 감소/파쇄 카운터 · 원소 근접 효과),
 *       체력 임계 1회 효과(BOMBER 25% · SUMMONER 50%), 처치 보상(출석 코인 +1~2 · 일일 캡 6 · 보너스 드롭), 현상수배 정리.</li>
 *   <li>Homestead · Haven · 분리 월드에서는 어떤 이벤트도 몹을 바꾸지 않습니다(100% 바닐라).</li>
 * </ul>
 */
public final class SpecialMobListener implements Listener {
    private final RoyRPGPlugin plugin;
    private final SpecialMobFactory factory;

    public SpecialMobListener(RoyRPGPlugin plugin, SpecialMobFactory factory) {
        this.plugin = plugin;
        this.factory = factory;
    }

    // ------------------------------------------------------------------
    // B안: Frontier 야생 자연 스폰 승격
    // ------------------------------------------------------------------

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onCreatureSpawn(CreatureSpawnEvent event) {
        var cfg = plugin.rpgConfig();
        if (!cfg.specialEnabled() || !cfg.specialWildEnabled()) {
            return;
        }
        LivingEntity entity = event.getEntity();
        if (!(entity instanceof Monster)) {
            return;
        }
        RoyCorePlugin core = RoyCorePlugin.instanceOrNull();
        if (core == null || !core.isFrontierWorld(entity.getWorld())) {
            return; // Frontier가 아닌 월드(Homestead·Haven·분리 월드)는 100% 바닐라 그대로
        }
        if (!isWildSpawnReason(event.getSpawnReason())) {
            return;
        }
        if (SpecialMobFactory.isSpecial(entity) || SpecialMobFactory.isSummoned(entity)) {
            return;
        }
        Location loc = entity.getLocation();
        if (ProtectionGuard.isProtected(plugin, loc)) {
            return; // 보호 구역(마을 반경 등)에서는 승격하지 않음
        }
        // 부하 방지 상한: 반경 64m 안에 이미 정예가 2마리 이상이면 스킵
        if (countNearbySpecials(entity) >= cfg.specialWildCapCount()) {
            return;
        }
        double chance = cfg.specialWildSpawnChance();
        if (chance <= 0.0 || ThreadLocalRandom.current().nextDouble() >= chance) {
            return;
        }
        SpecialRole role = rollRole(entity);
        SpecialElement element = SpecialElement.random(ThreadLocalRandom.current());
        factory.promote(entity, SpecialTier.ELITE, role, element, null);
    }

    private boolean isWildSpawnReason(CreatureSpawnEvent.SpawnReason reason) {
        if (reason == null) {
            return false;
        }
        List<String> configured = plugin.rpgConfig().specialWildSpawnReasons();
        if (configured == null || configured.isEmpty()) {
            return reason == CreatureSpawnEvent.SpawnReason.NATURAL;
        }
        for (String name : configured) {
            if (name != null && name.trim().equalsIgnoreCase(reason.name())) {
                return true;
            }
        }
        return false;
    }

    private int countNearbySpecials(LivingEntity center) {
        double radius = plugin.rpgConfig().specialWildCapRadius();
        int count = 0;
        try {
            for (Entity other : center.getLocation().getNearbyEntities(radius, radius, radius)) {
                if (other.getUniqueId().equals(center.getUniqueId())) {
                    continue;
                }
                if (SpecialMobFactory.isSpecial(other) && !SpecialMobFactory.isSummoned(other)) {
                    count++;
                }
            }
        } catch (RuntimeException ignored) {
            // 조회 실패 시 0으로 간주
        }
        return count;
    }

    /** 원거리 몹이면 SNIPER를 포함한 5종 중, 근접 몹이면 SNIPER를 뺀 4종 중에서 고릅니다. */
    private SpecialRole rollRole(LivingEntity entity) {
        if (SpecialMobFactory.isRangedType(entity.getType())) {
            return SpecialRole.random(ThreadLocalRandom.current());
        }
        SpecialRole[] candidates = {SpecialRole.CHARGER, SpecialRole.BOMBER, SpecialRole.SUMMONER, SpecialRole.ARMORED};
        return candidates[ThreadLocalRandom.current().nextInt(candidates.length)];
    }

    // ------------------------------------------------------------------
    // ARMORED: 받는 피해 20% 감소 (특수 인챈트 '파쇄' 도끼는 무시)
    // ------------------------------------------------------------------

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onArmoredDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof LivingEntity victim)) {
            return;
        }
        if (!SpecialMobFactory.isSpecial(victim) || SpecialMobFactory.roleOf(victim) != SpecialRole.ARMORED) {
            return;
        }
        if (event.getDamage() <= 0.0) {
            return;
        }
        Player attacker = playerAttackerOf(event);
        if (attacker != null && hasShatterAxe(attacker)) {
            return; // 파쇄 카운터: 20% 감소를 무시합니다.
        }
        double reduction = Math.max(0.0, Math.min(0.9,
                plugin.rpgConfig().specialRoleDouble(SpecialRole.ARMORED, "damage-reduction", 0.20)));
        if (reduction > 0.0) {
            event.setDamage(event.getDamage() * (1.0 - reduction));
        }
    }

    private static Player playerAttackerOf(EntityDamageEvent event) {
        if (!(event instanceof EntityDamageByEntityEvent by)) {
            return null;
        }
        Entity damager = by.getDamager();
        if (damager instanceof Player player) {
            return player;
        }
        if (damager instanceof Projectile projectile && projectile.getShooter() instanceof Player shooter) {
            return shooter;
        }
        return null;
    }

    private boolean hasShatterAxe(Player attacker) {
        if (attacker == null || plugin.enchantBooks() == null) {
            return false;
        }
        try {
            ItemStack hand = attacker.getInventory().getItemInMainHand();
            if (hand == null || hand.getType().isAir()) {
                return false;
            }
            // 0.11.0: 파쇄 카운터는 도끼 + 진천(ego_id=jincheon) 전용 (바닐라 검·다른 에고 무기는 제외)
            return (WeaponCategory.isAxe(hand.getType()) || com.roy.royrpg.ego.EgoWeapon.isJincheonItem(hand))
                    && plugin.enchantBooks().hasEnchant(hand, SpecialEnchant.SHATTER);
        } catch (RuntimeException ex) {
            return false;
        }
    }

    // ------------------------------------------------------------------
    // SNIPER 화살 배율 · CHARGER 넉백 · 속성 근접 효과
    // ------------------------------------------------------------------

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEntityDamageByEntity(EntityDamageByEntityEvent event) {
        if (event.getDamage() <= 0.0) {
            return;
        }
        Entity victimEntity = event.getEntity();
        Entity damager = event.getDamager();
        var cfg = plugin.rpgConfig();

        // SNIPER: 원거리 투사체 피해 1.25x
        if (damager instanceof Projectile projectile) {
            if (projectile.getShooter() instanceof LivingEntity shooter
                    && !shooter.getUniqueId().equals(victimEntity.getUniqueId())
                    && SpecialMobFactory.roleOf(shooter) == SpecialRole.SNIPER) {
                double mult = cfg.specialRoleDouble(SpecialRole.SNIPER, "projectile-damage-multiplier", 1.25);
                event.setDamage(event.getDamage() * mult);
            }
            return; // 투사체는 근접 교전 아님
        }

        if (!(damager instanceof LivingEntity attacker) || !(victimEntity instanceof LivingEntity victim)) {
            return;
        }
        if (attacker.getUniqueId().equals(victim.getUniqueId())) {
            return;
        }
        // 공격자가 특수 몹: 속성 효과 + 돌격병 넉백
        if (SpecialMobFactory.isSpecial(attacker)) {
            SpecialElement attackerElement = SpecialMobFactory.elementOf(attacker);
            if (attackerElement != null) {
                factory.applyElementEffect(victim, attackerElement);
            }
            if (SpecialMobFactory.roleOf(attacker) == SpecialRole.CHARGER && victim instanceof Player) {
                double strength = cfg.specialRoleDouble(SpecialRole.CHARGER, "on-hit-knockback", 1.1);
                double dx = victim.getLocation().getX() - attacker.getLocation().getX();
                double dz = victim.getLocation().getZ() - attacker.getLocation().getZ();
                double len = Math.sqrt(dx * dx + dz * dz);
                if (len > 1e-4) {
                    dx /= len;
                    dz /= len;
                } else {
                    dx = 0.0;
                    dz = 1.0;
                }
                try {
                    victim.knockback(strength, dx, dz);
                } catch (RuntimeException ignored) {
                    // 넉백 실패 무시
                }
            }
        }
        // 피격자가 특수 몹: 근접 타격한 공격자에게 속성 효과
        if (SpecialMobFactory.isSpecial(victim)) {
            SpecialElement victimElement = SpecialMobFactory.elementOf(victim);
            if (victimElement != null) {
                factory.applyElementEffect(attacker, victimElement);
            }
        }
    }

    // ------------------------------------------------------------------
    // BOMBER 25% · SUMMONER 50% 체력 임계 1회 발동
    // ------------------------------------------------------------------

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamageMonitor(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof LivingEntity entity)) {
            return;
        }
        if (!SpecialMobFactory.isSpecial(entity)) {
            return;
        }
        SpecialRole role = SpecialMobFactory.roleOf(entity);
        if (role != SpecialRole.BOMBER && role != SpecialRole.SUMMONER) {
            return;
        }
        if (SpecialMobFactory.hasRoleUsed(entity)) {
            return;
        }
        double finalDamage = event.getFinalDamage();
        if (!Double.isFinite(finalDamage) || finalDamage <= 0.0) {
            finalDamage = event.getDamage();
        }
        AttributeInstance maxAttr = entity.getAttribute(Attribute.MAX_HEALTH);
        double max = maxAttr != null ? maxAttr.getValue() : Math.max(entity.getHealth(), 20.0);
        double ratio = role == SpecialRole.BOMBER
                ? plugin.rpgConfig().specialRoleDouble(SpecialRole.BOMBER, "health-threshold", 0.25)
                : plugin.rpgConfig().specialRoleDouble(SpecialRole.SUMMONER, "health-threshold", 0.5);
        double remaining = entity.getHealth() - finalDamage;
        if (remaining <= 0.0) {
            return; // 이 타격으로 사망하면 발동 없음
        }
        if (remaining > max * ratio + 1e-9) {
            return;
        }
        factory.triggerRoleOnce(entity, role);
    }

    // ------------------------------------------------------------------
    // 처치: 보상(출석 코인 +1~2 · 보너스 드롭) + 현상수배 정리
    // ------------------------------------------------------------------

    @EventHandler(priority = EventPriority.MONITOR)
    public void onEntityDeath(EntityDeathEvent event) {
        LivingEntity entity = event.getEntity();
        if (!SpecialMobFactory.isSpecial(entity)) {
            return;
        }
        handleSpecialDeath(entity, entity.getKiller(), event.getDrops());
    }

    /**
     * 특수 몹 사망 처리 본체 — 자동 검증에서 직접 호출할 수 있게 public으로 열어 둡니다.
     *
     * @param drops 보너스 드롭을 추가할 리스트(EntityDeathEvent#getDrops)
     */
    public void handleSpecialDeath(LivingEntity entity, Player killer, List<ItemStack> drops) {
        if (entity == null) {
            return;
        }
        SpecialTier tier = SpecialMobFactory.tierOf(entity);
        if (tier == null) {
            return;
        }
        factory.unregister(entity);
        // 0.14.3: 정예 전용 투구(PDC roymc:elite_equip)는 드랍 확률 0.0f + 이중 방어 —
        // 사망 드랍 목록에 혹시 섞여도 여기서 한 번 더 걷어냅니다(장비 드랍 0 절대 보장).
        if (drops != null) {
            try {
                drops.removeIf(EliteVisualService::isEliteEquipment);
            } catch (RuntimeException ignored) {
                // 무시
            }
        }
        // 0.14.3: 정예 발광 팀 엔트리 100% 제거
        try {
            factory.eliteVisual().cleanup(entity.getUniqueId());
        } catch (RuntimeException ignored) {
            // 무시
        }
        // 0.8.0: 특수 몬스터 드롭 — 도전장의 뿔피리 (ELITE 20% · BOSS 100%, config wave.drops.*)
        rollWaveHornDrop(tier, drops);
        // 0.14.3: 정예 처치 시 마을 귀환 주문서 확률 드랍 (special.elite.return-scroll-chance, 기본 0.15)
        rollEliteReturnScrollDrop(tier, drops);
        if (tier == SpecialTier.ELITE && killer != null && killer.isOnline() && plugin.rpgConfig().specialEnabled()) {
            grantEliteCoins(killer, tier);
            addBonusDrops(drops);
        }
        if (plugin.bountyService() != null) {
            plugin.bountyService().onBountyTargetKilled(entity, killer);
        }
    }

    /** 0.8.0: 정예/보스 처치 시 확률에 따라 도전장의 뿔피리를 드롭 목록에 추가합니다 (wave.enabled일 때만). */
    private void rollWaveHornDrop(SpecialTier tier, List<ItemStack> drops) {
        if (drops == null || tier == null || !plugin.rpgConfig().waveEnabled()) {
            return;
        }
        double chance = tier == SpecialTier.BOSS ? plugin.rpgConfig().waveDropBossHornChance()
                : tier == SpecialTier.ELITE ? plugin.rpgConfig().waveDropEliteHornChance() : 0.0;
        if (chance <= 0.0) {
            return;
        }
        if (chance >= 1.0 || ThreadLocalRandom.current().nextDouble() < chance) {
            drops.addAll(WaveItemFactory.createStacks(1));
        }
    }

    /**
     * 0.14.3: 정예(ELITE) 처치 시 {@code special.elite.return-scroll-chance}(기본 0.15 · 0 이면 비활성) 확률로
     * 마을 귀환 주문서 1장을 드랍 목록에 추가합니다. RoyCore {@link com.roy.roycore.portal.PortalItemFactory#createScrolls(int)} 재사용
     * (RoyCore 는 필수 의존이지만 미설치·미초기화 시 안전하게 드랍을 생략합니다).
     */
    private void rollEliteReturnScrollDrop(SpecialTier tier, List<ItemStack> drops) {
        if (drops == null || tier != SpecialTier.ELITE) {
            return;
        }
        double chance = plugin.rpgConfig().specialEliteReturnScrollChance();
        if (chance <= 0.0) {
            return;
        }
        if (chance < 1.0 && ThreadLocalRandom.current().nextDouble() >= chance) {
            return;
        }
        RoyCorePlugin core = RoyCorePlugin.instanceOrNull();
        if (core == null || core.getPortalItemFactory() == null) {
            return; // RoyCore 미설치/미준비 → 드랍 생략 (안전 폴백)
        }
        try {
            List<ItemStack> scrolls = core.getPortalItemFactory().createScrolls(1);
            if (scrolls != null && !scrolls.isEmpty()) {
                drops.addAll(scrolls);
            }
        } catch (RuntimeException | LinkageError ex) {
            plugin.getLogger().warning("정예 귀환 주문서 드랍 생성 실패: " + ex.getMessage());
        }
    }

    /** 정예 처치 출석 코인 +1~2 — 보조직업 캡과 분리된 special.max-daily-coins(6) 일일 캡. */
    private void grantEliteCoins(Player killer, SpecialTier tier) {
        var cfg = plugin.rpgConfig();
        int cap = cfg.specialMaxDailyCoins();
        if (cap <= 0) {
            return;
        }
        String day = JobService.today();
        UUID id = killer.getUniqueId();
        int used = plugin.database().getSpecialCoins(id, day);
        int remaining = Math.max(0, cap - used);
        int min = cfg.specialTierCoinMin(tier);
        int max = cfg.specialTierCoinMax(tier);
        int roll = min + (max > min ? ThreadLocalRandom.current().nextInt(max - min + 1) : 0);
        int grant = Math.min(roll, remaining);
        if (grant <= 0) {
            Msg.send(killer, plugin, "special-coin-capped", Map.of("cap", String.valueOf(cap)));
            return;
        }
        RoyCorePlugin core = RoyCorePlugin.instanceOrNull();
        if (core == null || core.getAttendanceService() == null) {
            return;
        }
        boolean ok = core.getAttendanceService().addCoins(id, killer.getName(), grant, "royrpg:special");
        if (!ok) {
            return;
        }
        plugin.database().setSpecialCoins(id, day, used + grant);
        Msg.send(killer, plugin, "special-coin-gained", Map.of(
                "coins", String.valueOf(grant),
                "used", String.valueOf(used + grant),
                "cap", String.valueOf(cap)));
    }

    /** 정예 처치 보너스 드롭 — config special.bonus-drops(철/금/인챈트 재료 소량). */
    private void addBonusDrops(List<ItemStack> drops) {
        if (drops == null) {
            return;
        }
        ConfigurationSection section = plugin.getConfig().getConfigurationSection("special.bonus-drops");
        if (section == null) {
            return;
        }
        for (String key : section.getKeys(false)) {
            Material material = Material.matchMaterial(key);
            if (material == null || material.isAir()) {
                continue;
            }
            double chance = plugin.getConfig().getDouble("special.bonus-drops." + key + ".chance", 0.0);
            if (chance <= 0.0) {
                continue;
            }
            if (ThreadLocalRandom.current().nextDouble() >= chance) {
                continue;
            }
            int min = Math.max(1, plugin.getConfig().getInt("special.bonus-drops." + key + ".min", 1));
            int max = Math.max(min, plugin.getConfig().getInt("special.bonus-drops." + key + ".max", min));
            int amount = min + (max > min ? ThreadLocalRandom.current().nextInt(max - min + 1) : 0);
            drops.add(new ItemStack(material, amount));
        }
    }

    // ------------------------------------------------------------------
    // 청크 로드: PDC가 남아 있는 정예 몹을 오라 추적에 다시 등록
    // ------------------------------------------------------------------

    @EventHandler(priority = EventPriority.MONITOR)
    public void onChunkLoad(ChunkLoadEvent event) {
        if (event == null || event.getChunk() == null) {
            return;
        }
        for (Entity entity : event.getChunk().getEntities()) {
            factory.registerIfSpecial(entity);
        }
    }

    /** 테스트·디버그용: 엔티티에 붙은 현상수배 소유자(없으면 null). */
    public static UUID bountyOwner(Entity entity) {
        return SpecialMobFactory.bountyOwnerOf(entity);
    }

    /** 테스트·디버그용: PDC_ROLE_USED 표식 여부. */
    public static boolean roleUsed(LivingEntity entity) {
        return entity != null && entity.getPersistentDataContainer().has(SpecialMobFactory.PDC_ROLE_USED, PersistentDataType.STRING);
    }
}
