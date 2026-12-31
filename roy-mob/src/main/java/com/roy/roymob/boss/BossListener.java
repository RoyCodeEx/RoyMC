package com.roy.roymob.boss;

import com.roy.roymob.RoyMobPlugin;
import com.roy.roymob.item.MobItemFactory;
import org.bukkit.entity.Entity;
import org.bukkit.entity.FallingBlock;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.EntityBlockFormEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityTargetLivingEntityEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.persistence.PersistentDataType;

/**
 * RoyMob 보스 공통 리스너 — 환경 피해 면역(용암·불·낙하 등) · 처치 처리 · 임시 낙하 암석의
 * 블록 설치 취소(지형 변경 금지) · 얼음 창 투사체 적중.
 */
public final class BossListener implements Listener {
    private final RoyMobPlugin plugin;

    public BossListener(RoyMobPlugin plugin) {
        this.plugin = plugin;
    }

    /** 0.2.1: 보스 표식 판정 — EntityDeathEvent 시점(사망 직후)에도 PDC 만으로 판정해야 하므로 isValid() 는 보지 않습니다. */
    public static boolean isBoss(Entity entity) {
        if (entity == null) {
            return false;
        }
        try {
            return entity.getPersistentDataContainer().has(BossKeys.PDC_BOSS, PersistentDataType.STRING);
        } catch (RuntimeException ex) {
            return false;
        }
    }

    public static String bossId(Entity entity) {
        if (entity == null) {
            return null;
        }
        try {
            return entity.getPersistentDataContainer().get(BossKeys.PDC_BOSS, PersistentDataType.STRING);
        } catch (RuntimeException ex) {
            return null;
        }
    }

    /** 0.2.1: 플레이어 접속 종료 — 그 플레이어에게 보이던 플레이어별 보스바(거리 표시)를 정리합니다. */
    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        if (event.getPlayer() != null) {
            plugin.bossManager().onPlayerQuit(event.getPlayer());
        }
    }

    /** 보스는 플레이어만 노립니다 — 다른 몹(예: 라그나르(VINDICATOR) → 기간토스(IRON_GOLEM))을 공격 대상으로 삼지 않습니다. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBossTarget(EntityTargetLivingEntityEvent event) {
        if (!isBoss(event.getEntity())) {
            return;
        }
        LivingEntity target = event.getTarget();
        if (target != null && !(target instanceof Player)) {
            event.setCancelled(true);
        }
    }

    /** 다른 몹/보스가 보스를 공격 대상으로 삼지 못하게 합니다. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityTargetBoss(EntityTargetLivingEntityEvent event) {
        LivingEntity target = event.getTarget();
        if (target == null || !isBoss(target)) {
            return;
        }
        if (!(event.getEntity() instanceof Player)) {
            event.setCancelled(true);
        }
    }

    /** 보스끼리/일반 몹 간 피해 금지 — 보스는 플레이어(또는 플레이어의 투사체)에게만 피해를 받고, 플레이어에게만 줍니다. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBossEntityDamage(EntityDamageByEntityEvent event) {
        Entity victim = event.getEntity();
        Entity damager = event.getDamager();
        if (isBoss(victim) && !isPlayerDamageSource(damager)) {
            event.setCancelled(true);
            return;
        }
        if (isBoss(damager) && !(victim instanceof Player)) {
            event.setCancelled(true);
            return;
        }
        // 0.2.2: 전투 틱·마지막 플레이어 공격자 기록 (리쉬 비전투 판정 · killer==null 보상 폴백)
        if (isBoss(victim)) {
            plugin.bossManager().markCombat(victim, playerSource(damager));
        } else if (isBoss(damager) && victim instanceof Player) {
            plugin.bossManager().markCombat(damager, null);
        }
    }

    private static Player playerSource(Entity damager) {
        if (damager instanceof Player player) {
            return player;
        }
        if (damager instanceof Projectile projectile && projectile.getShooter() instanceof Player shooter) {
            return shooter;
        }
        return null;
    }

    private static boolean isPlayerDamageSource(Entity damager) {
        if (damager instanceof Player) {
            return true;
        }
        if (damager instanceof Projectile projectile) {
            return projectile.getShooter() instanceof Player;
        }
        return false;
    }

    /** 보스는 환경 피해(낙하·불·용암·익사·질식·동결 등)에 면역 — 보스전이 지형/환경에 휘둘리지 않게 합니다. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBossEnvironmentDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof LivingEntity living) || !isBoss(living)) {
            return;
        }
        switch (event.getCause()) {
            case FALL, FIRE, FIRE_TICK, LAVA, HOT_FLOOR, DROWNING, SUFFOCATION, FREEZE, CRAMMING,
                 STARVATION, VOID, WORLD_BORDER, POISON, WITHER, MAGIC, CAMPFIRE, MELTING, DRYOUT -> event.setCancelled(true);
            default -> {
                // 플레이어 공격은 그대로 받습니다.
            }
        }
    }

    /** 보스 처치 — 보스바 정리 · 전용 재료 지급(필드/명령 소환 보스) · 알림. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onBossDeath(EntityDeathEvent event) {
        LivingEntity entity = event.getEntity();
        if (!isBoss(entity)) {
            return;
        }
        // 0.2.0: 보스 외형 장비(PDC roymc:mob_equip)는 드랍 확률 0.0f + 이중 방어 —
        // 사망 드랍 목록에 혹시 섞여도 여기서 한 번 더 걷어냅니다(장비 드랍 0 절대 보장).
        try {
            event.getDrops().removeIf(MobItemFactory::isBossEquipment);
        } catch (RuntimeException ignored) {
            // 무시
        }
        plugin.bossManager().handleDeath(entity, entity.getKiller());
    }

    /** 암석 투척 FallingBlock 은 착지해도 블록이 되지 않도록 취소하고 제거합니다(지형 영구 변경 금지). */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onFallingBlockLand(EntityChangeBlockEvent event) {
        if (event.getEntity() instanceof FallingBlock fb && hasKey(fb, BossKeys.PDC_MOB_FALLING)) {
            event.setCancelled(true);
            try {
                fb.remove();
            } catch (RuntimeException ignored) {
                // 무시
            }
            plugin.bossManager().untrackFallingBlock(fb.getUniqueId());
        }
    }

    /** 보스 패턴(빙결 지대 등)이 실수로 눈/얼음 블록을 만들지 않도록 방어선 — 보스 주변의 블록 생성 이벤트를 막습니다. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBossBlockForm(EntityBlockFormEvent event) {
        if (event.getEntity() != null && isBoss(event.getEntity())) {
            event.setCancelled(true);
        }
    }

    /** 얼음 창(Snowball) 적중 — 플레이어에게 피해 + 둔화. */
    @EventHandler(priority = EventPriority.HIGH)
    public void onProjectileHit(ProjectileHitEvent event) {
        Projectile proj = event.getEntity();
        if (proj == null) {
            return;
        }
        String tag = null;
        try {
            tag = proj.getPersistentDataContainer().get(BossKeys.PDC_MOB_PROJECTILE, PersistentDataType.STRING);
        } catch (RuntimeException ignored) {
            // 무시
        }
        if (tag == null) {
            return;
        }
        plugin.bossManager().untrackProjectile(proj.getUniqueId());
        Entity hit = event.getHitEntity();
        if (hit instanceof Player) {
            plugin.bossManager().handleProjectileHit(tag, hit);
        }
        try {
            if (proj.getWorld() != null) {
                proj.getWorld().spawnParticle(org.bukkit.Particle.SNOWFLAKE, proj.getLocation(), 12, 0.2, 0.2, 0.2, 0.03);
            }
        } catch (RuntimeException ignored) {
            // 무시
        }
        try {
            proj.remove();
        } catch (RuntimeException ignored) {
            // 무시
        }
    }

    private static boolean hasKey(Entity entity, org.bukkit.NamespacedKey key) {
        try {
            return entity.getPersistentDataContainer().has(key, PersistentDataType.STRING);
        } catch (RuntimeException ex) {
            return false;
        }
    }
}
