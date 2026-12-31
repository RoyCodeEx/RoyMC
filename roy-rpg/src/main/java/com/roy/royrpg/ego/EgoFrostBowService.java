package com.roy.royrpg.ego;

import com.roy.royrpg.RoyRPGPlugin;
import com.roy.royrpg.skill.SkillEffects;
import com.roy.royrpg.util.Msg;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.event.block.Action;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;

/**
 * 0.11.0 → 0.12.2 빙월궁({@code frost_bow}) — <b>화살 불필요 자체 무한</b> + 얼음 화살 착탄 효과.
 *
 * <p><b>0.12.2 화살 0개 버그 수정</b> — 기존에는 우클릭 {@link PlayerInteractEvent} 때 임시 화살을 넣었지만,
 * 바닐라 클라이언트는 우클릭 <b>순간</b> 자기 인벤토리(화살 0개)로 {@code BowItem.use → Player.getProjectile}를
 * 먼저 판정해 시위 당김 상태로 들어가지 못했습니다(서버가 뒤늦게 {@code startUsingItem}을 켜도 클라이언트의
 * using-item 상태는 서버 메타데이터로 시작되지 않음 — Paper 26.3 서버 바이트코드 확인).</p>
 *
 * <p>그래서 <b>빙월궁을 주손에 들고 있는 동안</b> PDC 태그가 붙은 임시 화살 1개
 * ({@code roymc:ego_temp_arrow = 플레이어 UUID})를 <b>미리 유지</b>합니다:</p>
 * <ul>
 *   <li>주손 전환({@link PlayerItemHeldEvent}) · 손 바꾸기({@link PlayerSwapHandItemsEvent}) · 접속 · 인벤토리 닫기
 *       · 우클릭 · 발사({@link EntityShootBowEvent}) 다음 틱 · 10틱 주기 스윕에서 {@link #maintainFor(Player)}</li>
 *   <li>빙월궁을 들고 있고 실제 화살이 0개면 임시 화살 1개 유지 → 클라이언트가 정상적으로 시위를 당기고 발사</li>
 *   <li>발사로 바닐라가 1개 소모하면 다음 틱에 즉시 새 임시 화살 1개 보충</li>
 *   <li>실제 화살이 생기거나 · 빙월궁을 놓거나 · 사망/종료/크리에이티브/기능 비활성이면 즉시 전부 회수</li>
 *   <li>임시 화살은 드롭·줍기·인벤토리 이동·호퍼 이동이 차단되어 누수 0건</li>
 * </ul>
 *
 * <p>발사된 얼음 화살(일반 우클릭 · 얼음 장판)은 PDC {@code roymc:ego_frost_arrow} /
 * {@code roymc:ego_frost_field_arrow}로 표식되며, 착탄 시 둔화 + 서리 파티클을 냅니다.
 * (0.12.2: 좌클릭 {@code 얼음 연발}은 화살 엔티티 없이 레이캐스트 + 파티클 광선으로만 피해 —
 * {@code EgoSkillService#frostBurstRay})</p>
 */
public final class EgoFrostBowService implements Listener {
    /** 임시 화살 PDC 키 (EgoItemFactory 상수 별칭). */
    private static final org.bukkit.NamespacedKey PDC_TEMP_ARROW = EgoItemFactory.PDC_EGO_TEMP_ARROW;
    private static final org.bukkit.NamespacedKey PDC_FROST_ARROW = EgoItemFactory.PDC_EGO_FROST_ARROW;
    private static final org.bukkit.NamespacedKey PDC_FROST_FIELD_ARROW = EgoItemFactory.PDC_EGO_FROST_FIELD_ARROW;

    private final RoyRPGPlugin plugin;
    private final EgoService ego;
    private final EgoSkillService skills;
    /** 임시 화살을 유지하기 시작한 시각(ms) — 진단·안전 정리용. */
    private final Map<UUID, Long> pendingSince = new ConcurrentHashMap<>();
    private final AtomicLong injectedTotal = new AtomicLong();
    private final AtomicLong removedTotal = new AtomicLong();
    private final AtomicLong shotTotal = new AtomicLong();
    private BukkitTask sweepTask;

    public EgoFrostBowService(RoyRPGPlugin plugin, EgoService ego, EgoSkillService skills) {
        this.plugin = plugin;
        this.ego = ego;
        this.skills = skills;
    }

    public void start() {
        stop();
        sweepTask = Bukkit.getScheduler().runTaskTimer(plugin, this::sweepOnline, 10L, 10L);
    }

    public void stop() {
        if (sweepTask != null) {
            sweepTask.cancel();
            sweepTask = null;
        }
    }

    // ------------------------------------------------------------------
    // 진단용 카운터 (누수 0건 검증)
    // ------------------------------------------------------------------

    public long injectedTotal() {
        return injectedTotal.get();
    }

    public long removedTotal() {
        return removedTotal.get();
    }

    public long shotTotal() {
        return shotTotal.get();
    }

    public boolean hasPending(UUID playerId) {
        return playerId != null && pendingSince.containsKey(playerId);
    }

    // ------------------------------------------------------------------
    // 화살 불필요 — 임시 화살 사전 유지
    // ------------------------------------------------------------------

    /** 임시 화살인지 (PDC roymc:ego_temp_arrow). */
    public boolean isTempArrow(ItemStack stack) {
        if (stack == null || stack.getType().isAir() || stack.getType() != Material.ARROW || !stack.hasItemMeta()) {
            return false;
        }
        ItemMeta meta = stack.getItemMeta();
        if (meta == null) {
            return false;
        }
        try {
            return meta.getPersistentDataContainer().has(PDC_TEMP_ARROW, PersistentDataType.STRING);
        } catch (RuntimeException ex) {
            return false;
        }
    }

    private static boolean isArrowMaterial(Material type) {
        return type == Material.ARROW || type == Material.TIPPED_ARROW || type == Material.SPECTRAL_ARROW;
    }

    /** 인벤토리에 실제(플레이어 소유) 화살이 1개 이상 있는지 — 임시 화살은 제외. */
    public boolean hasRealAmmo(Player player) {
        if (player == null || player.getInventory() == null) {
            return false;
        }
        for (ItemStack stack : player.getInventory().getContents()) {
            if (stack == null || stack.getAmount() <= 0 || !isArrowMaterial(stack.getType())) {
                continue;
            }
            if (!isTempArrow(stack)) {
                return true;
            }
        }
        return false;
    }

    /** 인벤토리에 남아 있는 이 플레이어의 임시 화살 개수. */
    public int countTempArrows(Player player) {
        if (player == null || player.getInventory() == null) {
            return 0;
        }
        int count = 0;
        for (ItemStack stack : player.getInventory().getContents()) {
            if (stack != null && isTempArrow(stack)) {
                count += stack.getAmount();
            }
        }
        return count;
    }

    /** 인벤토리의 임시 화살(태그된 화살)을 전부 제거하고 제거 개수를 돌려줍니다. */
    public int removeTempArrows(Player player) {
        if (player == null || player.getInventory() == null) {
            return 0;
        }
        int removed = 0;
        ItemStack[] contents = player.getInventory().getContents();
        for (int slot = 0; slot < contents.length; slot++) {
            ItemStack stack = contents[slot];
            if (stack != null && isTempArrow(stack)) {
                removed += stack.getAmount();
                player.getInventory().setItem(slot, null);
            }
        }
        if (removed > 0) {
            removedTotal.addAndGet(removed);
        }
        pendingSince.remove(player.getUniqueId());
        return removed;
    }

    /**
     * 0.12.2: 빙월궁을 주손에 들고 화살이 없을 때 임시 화살 1개를 인벤토리에 주입합니다.
     *
     * @return 주입한 개수 (0 또는 1)
     */
    public int injectTempArrowIfNeeded(Player player) {
        if (player == null || player.getInventory() == null) {
            return 0;
        }
        if (player.getGameMode() == GameMode.CREATIVE || player.getGameMode() == GameMode.SPECTATOR) {
            return 0; // 크리에이티브는 화살 없이도 바닐라가 당겨집니다
        }
        if (hasRealAmmo(player)) {
            return 0;
        }
        if (countTempArrows(player) > 0) {
            pendingSince.putIfAbsent(player.getUniqueId(), System.currentTimeMillis());
            return 0;
        }
        ItemStack arrow = new ItemStack(Material.ARROW, 1);
        ItemMeta meta = arrow.getItemMeta();
        if (meta != null) {
            meta.getPersistentDataContainer().set(PDC_TEMP_ARROW, PersistentDataType.STRING, player.getUniqueId().toString());
            arrow.setItemMeta(meta);
        }
        Map<Integer, ItemStack> leftover = player.getInventory().addItem(arrow);
        if (leftover != null && !leftover.isEmpty()) {
            // 인벤토리가 완전히 꽉 찬 경우: 남은 임시 화살은 즉시 버립니다(누수 방지)
            leftover.clear();
            Msg.actionBar(player, plugin, "ego-frost-no-space", Map.of());
            return 0;
        }
        pendingSince.put(player.getUniqueId(), System.currentTimeMillis());
        injectedTotal.incrementAndGet();
        return 1;
    }

    /**
     * 0.12.2 핵심: 플레이어 1명의 임시 화살을 현재 상태에 맞춥니다.
     *
     * <ul>
     *   <li>빙월궁을 주손에 들고 · 실제 화살 0개 → 임시 화살 1개 유지(없으면 주입)</li>
     *   <li>빙월궁이 아니거나 · 실제 화살이 있거나 · 기능 비활성/크리에이티브/사망 → 임시 화살 전부 회수</li>
     * </ul>
     *
     * @return 이번 호출로 주입된 개수 (0 또는 1)
     */
    public int maintainFor(Player player) {
        if (player == null || player.getInventory() == null) {
            return 0;
        }
        if (!player.isOnline() || player.isDead()) {
            removeTempArrows(player);
            return 0;
        }
        String egoId = EgoWeapon.FROST_BOW.id();
        if (!plugin.rpgConfig().egoWeaponEnabled(egoId)
                || !plugin.rpgConfig().egoWeaponBoolean(egoId, "self-infinite-arrows", true)) {
            removeTempArrows(player);
            return 0;
        }
        ItemStack hand = player.getInventory().getItemInMainHand();
        boolean holdingBow = ego.items().isEgoWeapon(hand, egoId);
        if (!holdingBow
                || player.getGameMode() == GameMode.CREATIVE || player.getGameMode() == GameMode.SPECTATOR) {
            removeTempArrows(player);
            return 0;
        }
        if (hasRealAmmo(player)) {
            removeTempArrows(player);
            return 0;
        }
        if (countTempArrows(player) > 0) {
            pendingSince.putIfAbsent(player.getUniqueId(), System.currentTimeMillis());
            return 0;
        }
        return injectTempArrowIfNeeded(player);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getHand() != org.bukkit.inventory.EquipmentSlot.HAND) {
            return;
        }
        Action action = event.getAction();
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        Player player = event.getPlayer();
        if (player == null || player.isDead()) {
            return;
        }
        ItemStack hand = player.getInventory().getItemInMainHand();
        if (!ego.items().isEgoWeapon(hand) || !EgoWeapon.FROST_BOW.id().equals(ego.items().egoId(hand))) {
            return;
        }
        if (action == Action.RIGHT_CLICK_BLOCK && event.getClickedBlock() != null
                && com.roy.royrpg.skill.SkillInputDispatcher.isInteractableBlock(event.getClickedBlock())) {
            return; // 상자·문 등 상호작용 블록은 바닐라에 맡김 (유지 중인 임시 화살도 건드리지 않음)
        }
        // 사전 유지가 아직이었더라도 우클릭 시점에 한 번 더 보장합니다.
        maintainFor(player);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        maintainLater(event.getPlayer());
    }

    /** 0.12.2: 임시 화살이 이미 준비돼 있으므로 슬롯을 바꾼 직후(다음 틱) 보장·회수합니다. */
    @EventHandler
    public void onHeld(PlayerItemHeldEvent event) {
        maintainLater(event.getPlayer());
    }

    @EventHandler
    public void onSwap(PlayerSwapHandItemsEvent event) {
        maintainLater(event.getPlayer());
    }

    private void maintainLater(Player player) {
        if (player == null) {
            return;
        }
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (player.isOnline()) {
                maintainFor(player);
            }
        });
    }

    // ------------------------------------------------------------------
    // 발사 — 얼음 화살 표식 + 투사체 속도 보정 + 임시 화살 보충
    // ------------------------------------------------------------------

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onShootBow(EntityShootBowEvent event) {
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }
        ItemStack bow = event.getBow();
        if (bow == null) {
            bow = player.getInventory().getItemInMainHand();
        }
        if (bow == null || !ego.items().isEgoWeapon(bow, EgoWeapon.FROST_BOW.id())) {
            return;
        }
        if (!(event.getProjectile() instanceof AbstractArrow arrow)) {
            return;
        }
        String egoId = EgoWeapon.FROST_BOW.id();
        if (!plugin.rpgConfig().egoWeaponEnabled(egoId)) {
            return;
        }
        shotTotal.incrementAndGet();
        // 바닐라가 화살 1개(대개 임시 화살)를 소모한 뒤 다음 틱에 상태를 맞춥니다 — 부족하면 새 임시 화살 1개 보충.
        UUID playerId = player.getUniqueId();
        pendingSince.remove(playerId);
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (player.isOnline()) {
                maintainFor(player);
            }
        });
        // 얼음 화살 표식
        try {
            arrow.getPersistentDataContainer().set(PDC_FROST_ARROW, PersistentDataType.STRING, "normal");
            arrow.getPersistentDataContainer().set(EgoItemFactory.PDC_EGO_ID, PersistentDataType.STRING, egoId);
        } catch (RuntimeException ignored) {
            // 무시
        }
        // 투사체 속도 ↑ (당긴 시간에 비례한 바닐라 속도는 그대로 유지하고 배율만 곱함)
        double multiplier = Math.max(0.5, Math.min(3.0,
                plugin.rpgConfig().egoWeaponDouble(egoId, "attack.projectile-speed-multiplier", 1.25)));
        if (multiplier != 1.0) {
            try {
                arrow.setVelocity(arrow.getVelocity().multiply(multiplier));
            } catch (RuntimeException ignored) {
                // 무시
            }
        }
        // 서리 발사 연출
        try {
            Location eye = player.getEyeLocation();
            SkillEffects.safe(player.getWorld(), Particle.SNOWFLAKE, eye, 6, 0.2, 0.2, 0.2, 0.04);
            SkillEffects.safe(player.getWorld(), Particle.WHITE_ASH, eye, 4, 0.15, 0.15, 0.15, 0.01);
            player.getWorld().playSound(player.getLocation(), Sound.BLOCK_POWDER_SNOW_STEP, 0.7f, 1.3f);
        } catch (RuntimeException ignored) {
            // 무시
        }
    }

    // ------------------------------------------------------------------
    // 착탄 — 얼음 화살 둔화 + 서리 파티클 / 장판 화살이면 장판 생성
    // ------------------------------------------------------------------

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = false)
    public void onProjectileHit(ProjectileHitEvent event) {
        if (!(event.getEntity() instanceof AbstractArrow arrow)) {
            return;
        }
        boolean fieldArrow;
        boolean frostArrow;
        try {
            fieldArrow = arrow.getPersistentDataContainer().has(PDC_FROST_FIELD_ARROW, PersistentDataType.STRING);
            frostArrow = arrow.getPersistentDataContainer().has(PDC_FROST_ARROW, PersistentDataType.STRING);
        } catch (RuntimeException ex) {
            return;
        }
        if (!fieldArrow && !frostArrow) {
            return;
        }
        Location impact = impactLocation(event, arrow);
        if (fieldArrow) {
            String egoId = arrow.getPersistentDataContainer().get(EgoItemFactory.PDC_EGO_ID, PersistentDataType.STRING);
            if (egoId == null || egoId.isBlank()) {
                egoId = EgoWeapon.FROST_BOW.id();
            }
            org.bukkit.projectiles.ProjectileSource shooter = arrow.getShooter();
            Player caster = shooter instanceof Player p ? p : null;
            if (caster != null && impact != null && impact.getWorld() != null) {
                skills.startFrostField(caster, egoId, impact);
            }
            try {
                arrow.remove(); // 장판 화살은 착탄 후 제거 (픽업·잔류 없음)
            } catch (RuntimeException ignored) {
                // 무시
            }
            return;
        }
        // 얼음 화살 (일반 우클릭)
        Entity hit = event.getHitEntity();
        if (hit instanceof LivingEntity living && !(living instanceof ArmorStand)) {
            // 0.15.0: 4셋 설원의 갑옷 — 빙월궁 결빙·서리 지속 +50% (쏜 플레이어 기준)
            double mult = 1.0;
            org.bukkit.projectiles.ProjectileSource src = arrow.getShooter();
            if (src instanceof Player shooter) {
                com.roy.royrpg.armor.LegendaryArmorService armorSvc = plugin.legendaryArmorService();
                if (armorSvc != null) {
                    mult = armorSvc.frostDurationMultiplier(shooter);
                }
            }
            applyFrostHit(living, EgoWeapon.FROST_BOW.id(), mult);
        } else if (impact != null && impact.getWorld() != null) {
            SkillEffects.safe(impact.getWorld(), Particle.SNOWFLAKE, impact.clone().add(0, 0.3, 0),
                    10, 0.3, 0.25, 0.3, 0.04);
            SkillEffects.safe(impact.getWorld(), Particle.WHITE_ASH, impact.clone().add(0, 0.3, 0),
                    6, 0.25, 0.2, 0.25, 0.02);
            impact.getWorld().playSound(impact, Sound.BLOCK_POWDER_SNOW_PLACE, 0.8f, 1.3f);
        }
    }

    private static Location impactLocation(ProjectileHitEvent event, AbstractArrow arrow) {
        if (event.getHitEntity() != null) {
            return event.getHitEntity().getLocation().clone();
        }
        if (event.getHitBlock() != null) {
            org.bukkit.block.BlockFace face = event.getHitBlockFace() != null
                    ? event.getHitBlockFace() : org.bukkit.block.BlockFace.UP;
            return event.getHitBlock().getRelative(face).getLocation().add(0.5, 0.5, 0.5);
        }
        return arrow.getLocation().clone();
    }

    /** 얼음 화살 착탄 둔화 + 서리 파티클. (테스트에서 직접 호출 가능 · 배율 1.0 = 기본) */
    public void applyFrostHit(LivingEntity target, String egoId) {
        applyFrostHit(target, egoId, 1.0);
    }

    /**
     * 0.15.0: 얼음 화살 착탄 둔화 + 서리 파티클 — {@code durationMultiplier} 로 둔화 지속시간을 배율 적용합니다
     * (4셋 설원의 갑옷 = 1.5 → 결빙·서리 지속 +50%).
     */
    public void applyFrostHit(LivingEntity target, String egoId, double durationMultiplier) {
        if (target == null || !target.isValid()) {
            return;
        }
        int slowTicks = Math.max(0, plugin.rpgConfig().egoWeaponInt(egoId, "attack.slow-ticks", 40));
        if (durationMultiplier > 0.0 && slowTicks > 0) {
            slowTicks = (int) Math.round(slowTicks * durationMultiplier);
        }
        int slowAmp = Math.max(0, plugin.rpgConfig().egoWeaponInt(egoId, "attack.slow-amplifier", 0));
        if (slowTicks > 0) {
            try {
                target.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, slowTicks, slowAmp, true, true, true));
            } catch (RuntimeException ignored) {
                // 무시
            }
        }
        Location at = target.getLocation().add(0, target.getHeight() * 0.55, 0);
        if (at.getWorld() != null) {
            SkillEffects.safe(at.getWorld(), Particle.SNOWFLAKE, at, 12, 0.3, 0.35, 0.3, 0.03);
            SkillEffects.safe(at.getWorld(), Particle.WHITE_ASH, at, 6, 0.25, 0.3, 0.25, 0.02);
            SkillEffects.dustBurst(at.getWorld(), at, org.bukkit.Color.fromRGB(150, 220, 255), 0.9f, 10, 0.3);
            at.getWorld().playSound(at, Sound.ENTITY_PLAYER_HURT_FREEZE, 0.6f, 1.4f);
        }
    }

    // ------------------------------------------------------------------
    // 누수 방지 — 주기 스윕 · 드롭/이동/줍기 차단 · 사망 · 접속 종료 · 인벤토리 닫기
    // ------------------------------------------------------------------

    /** 온라인 플레이어의 임시 화살 상태를 주기적으로 맞춥니다 (빙월궁 보유 시 유지 · 아니면 회수). */
    public void sweepOnline() {
        try {
            for (Player player : Bukkit.getOnlinePlayers()) {
                sweepPlayer(player);
            }
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("빙월궁 임시 화살 정리 중 오류: " + ex.getMessage());
        }
    }

    /**
     * 플레이어 1명의 임시 화살 안전 정리 — 0.12.2부터는 {@link #maintainFor(Player)}와 같은 규칙
     * (빙월궁을 주손에 들고 실제 화살이 없을 때만 유지, 그 외에는 회수).
     * (10틱 주기 스윕·테스트에서 직접 호출 가능)
     */
    public void sweepPlayer(Player player) {
        maintainFor(player);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDeath(PlayerDeathEvent event) {
        if (event.getPlayer() != null) {
            removeTempArrows(event.getPlayer());
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        if (event.getPlayer() != null) {
            removeTempArrows(event.getPlayer());
            pendingSince.remove(event.getPlayer().getUniqueId());
        }
    }

    @EventHandler
    public void onInventoryClose(InventoryCloseEvent event) {
        if (!(event.getPlayer() instanceof Player player)) {
            return;
        }
        maintainLater(player);
    }

    /** 임시 화살은 버릴 수 없습니다 (드롭 후 타 플레이어 획득·소실 방지). */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        if (isTempArrow(event.getItemDrop().getItemStack())) {
            event.setCancelled(true);
            if (event.getPlayer() != null) {
                maintainLater(event.getPlayer());
            }
        }
    }

    /** 임시 화살은 인벤토리에서 집거나 옮길 수 없습니다 (상자·제작·호퍼 누수 방지). */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onInventoryClick(InventoryClickEvent event) {
        if (isTempArrow(event.getCurrentItem()) || isTempArrow(event.getCursor())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onInventoryDrag(InventoryDragEvent event) {
        if (isTempArrow(event.getOldCursor())) {
            event.setCancelled(true);
            return;
        }
        try {
            for (ItemStack stack : event.getNewItems().values()) {
                if (isTempArrow(stack)) {
                    event.setCancelled(true);
                    return;
                }
            }
        } catch (RuntimeException ignored) {
            // 무시
        }
    }

    /** 호퍼 등 자동 이동으로 임시 화살이 빠져나가지 않게 막습니다. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInventoryMove(InventoryMoveItemEvent event) {
        if (isTempArrow(event.getItem())) {
            event.setCancelled(true);
        }
    }

    /** 땅에 떨어진 임시 화살은 아무도 줍지 못하게 막고 즉시 제거합니다. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent event) {
        if (isTempArrow(event.getItem().getItemStack())) {
            event.setCancelled(true);
            try {
                event.getItem().remove();
            } catch (RuntimeException ignored) {
                // 무시
            }
        }
    }
}
