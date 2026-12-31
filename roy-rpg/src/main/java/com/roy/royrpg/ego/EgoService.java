package com.roy.royrpg.ego;

import com.roy.roycore.RoyCorePlugin;
import com.roy.roycore.attendance.AttendanceService;
import com.roy.royrpg.RoyRPGPlugin;
import com.roy.royrpg.api.event.RoyEgoBindEvent;
import com.roy.royrpg.api.event.RoyEgoEnhanceEvent;
import com.roy.royrpg.api.event.RoyEgoEquipDeniedEvent;
import com.roy.royrpg.config.RpgConfig;
import com.roy.royrpg.tower.TowerItemFactory;
import com.roy.royrpg.util.Msg;
import com.roy.royrpg.weapon.WeaponCategory;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.DoubleSupplier;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;

/**
 * 0.10.0 화염 에고 무기 핵심 서비스.
 *
 * <ul>
 *   <li><b>귀속·사용 판정</b>({@link #allowUse}): 미귀속이면 처음 사용/공격/스킬/강화 시도 시
 *       {@code roymc:owner_uuid}를 본인 UUID로 고정하고 {@link RoyEgoBindEvent}를 1회 발행.</li>
 *   <li><b>착용 제한</b>: 검(SWORD) 숙련도 Lv.20 미만이면 차단({@link RoyEgoEquipDeniedEvent} reason LEVEL_LOW),
 *       타인 귀속이면 차단(reason NOT_OWNER). 같은 플레이어·사유에 쿨타임을 걸어 과발행 방지.</li>
 *   <li><b>강화</b>({@link #enhance}): 에고 검 + 각성석 1개 → 성공 확률표 · 공격력 보너스 · 쿨타임 감소.
 *       실패 시 단계 유지. 시도마다 {@link RoyEgoEnhanceEvent} 1회.</li>
 *   <li><b>제작·교환</b>: 재료 5개 → 에고 검 1자루(미귀속) · 파편 5개 → 각성석 1개.</li>
 *   <li><b>사망 미유실</b>: {@code PlayerDeathEvent}(HIGH) 드롭에서 에고 검을 분리해 메모리+DB(royrpg_ego_pending)에
 *       보관 → 리스폰/재접속 시 1개씩 복구. 동일 {@code ego_uid} 중복은 1개만 남기고 제거.</li>
 * </ul>
 */
public final class EgoService {
    public record EnhanceResult(boolean attempted, boolean success, int beforeLevel, int afterLevel,
                                String reason, String egoId, UUID egoUid) {
        public boolean ok() {
            return attempted;
        }
    }

    private final RoyRPGPlugin plugin;
    private final EgoItemFactory items;
    private final Map<UUID, List<ItemStack>> pendingMemory = new LinkedHashMap<>();
    private final Map<String, Long> denyGates = new HashMap<>();
    private volatile java.util.function.Function<String, Player> playerNameLookup = Bukkit::getPlayerExact;
    private BukkitTask dedupeTask;

    public EgoService(RoyRPGPlugin plugin) {
        this.plugin = plugin;
        this.items = new EgoItemFactory(plugin);
    }

    public EgoItemFactory items() {
        return items;
    }

    /** 자동 검증용 플레이어 이름 조회 교체 (기본은 Bukkit.getPlayerExact). */
    public void setPlayerNameLookup(java.util.function.Function<String, Player> lookup) {
        this.playerNameLookup = lookup == null ? Bukkit::getPlayerExact : lookup;
    }

    /** 온라인 플레이어를 이름으로 찾습니다 (자동 검증 하네스의 가짜 플레이어 포함). */
    public Player lookupPlayerByName(String name) {
        if (name == null || name.isBlank()) {
            return null;
        }
        Player found = null;
        try {
            found = playerNameLookup.apply(name);
        } catch (RuntimeException ignored) {
            // 무시
        }
        if (found != null) {
            return found;
        }
        return Bukkit.getPlayerExact(name);
    }

    private RpgConfig cfg() {
        return plugin.rpgConfig();
    }

    // ------------------------------------------------------------------
    // 수명주기
    // ------------------------------------------------------------------

    public void start() {
        long interval = cfg().egoDedupeIntervalTicks();
        dedupeTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (Player player : Bukkit.getOnlinePlayers()) {
                if (player != null && player.isOnline()) {
                    dedupeInventory(player);
                }
            }
        }, interval, interval);
    }

    public void stop() {
        if (dedupeTask != null) {
            dedupeTask.cancel();
            dedupeTask = null;
        }
    }

    /** 서버 종료: 예약 작업 정리(사망 보관분은 DB·메모리에 남아 다음 접속 시 복구됩니다). */
    public void shutdown() {
        stop();
    }

    public void onJoin(Player player) {
        if (player == null) {
            return;
        }
        dedupeInventory(player);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (player.isOnline()) {
                restorePending(player);
            }
        }, 1L);
    }

    public void onQuit(Player player) {
        if (player == null) {
            return;
        }
        UUID id = player.getUniqueId();
        denyGates.keySet().removeIf(key -> key.startsWith(id + ":"));
    }

    // ------------------------------------------------------------------
    // 사용 판정 · 귀속 · 차단
    // ------------------------------------------------------------------

    public boolean isHoldingEgoSword(Player player) {
        if (player == null || player.getInventory() == null) {
            return false;
        }
        return items.isEgoSword(player.getInventory().getItemInMainHand());
    }

    /** 미귀속 검의 ego_uid를 확보합니다(없으면 새로 기록). */
    private UUID ensureEgoUid(ItemStack sword) {
        UUID uid = items.egoUuid(sword);
        if (uid != null) {
            return uid;
        }
        uid = UUID.randomUUID();
        if (sword != null && sword.getItemMeta() != null) {
            var meta = sword.getItemMeta();
            meta.getPersistentDataContainer().set(EgoItemFactory.PDC_EGO_UID,
                    org.bukkit.persistence.PersistentDataType.STRING, uid.toString());
            sword.setItemMeta(meta);
        }
        return uid;
    }

    /**
     * 에고 무기 사용 가능 여부 판정 (공격 · 스킬 · 강화 공통).
     * 미귀속이면 이 플레이어에게 귀속(1회)한 뒤 숙련도 Lv.20 조건을 검사합니다.
     *
     * @return true면 사용 허용, false면 차단(안내 메시지 + RoyEgoEquipDeniedEvent 발행 완료)
     */
    public boolean allowUse(Player player, ItemStack sword) {
        if (player == null || !items.isEgoSword(sword)) {
            return true;
        }
        String egoId = items.egoId(sword);
        if (egoId == null) {
            return true;
        }
        // 0.10.3: 기존 검(구버전 포함)도 사용 시점에 내구도 무한·피해 0·단계별 glint 보정
        items.ensureSwordState(sword);
        if (!cfg().egoWeaponEnabled(egoId)) {
            return true; // 기능 비활성 시 평범한 바닐라 검처럼 통과
        }
        UUID owner = items.ownerUuid(sword);
        if (owner != null && !owner.equals(player.getUniqueId())) {
            deny(player, egoId, RoyEgoEquipDeniedEvent.REASON_NOT_OWNER, items.ownerUuidRaw(sword));
            return false;
        }
        if (owner == null) {
            bind(player, sword, egoId);
        }
        int required = cfg().egoRequiredLevel(egoId);
        // 0.11.0: 무기별 숙련도 계열 — 검(적염도·진천) / 도끼·철퇴(천뢰부) / 활·석궁(빙월궁)
        WeaponCategory category = EgoWeapon.byId(egoId).category();
        int current = plugin.weaponProficiency().level(player.getUniqueId(), category);
        // 0.10.2: OP(player.isOp)는 숙련도 레벨 미달(LEVEL_LOW)을 통과합니다.
        // 타인 귀속(NOT_OWNER) 규칙과 일반 유저의 Lv.20 제한은 그대로 유지합니다.
        if (!player.isOp() && current < required) {
            deny(player, egoId, RoyEgoEquipDeniedEvent.REASON_LEVEL_LOW, "");
            return false;
        }
        return true;
    }

    /** 미귀속 검을 플레이어에게 귀속하고 RoyEgoBindEvent를 1회 발행합니다. */
    public UUID bind(Player player, ItemStack sword, String egoId) {
        UUID uid = ensureEgoUid(sword);
        int level = items.level(sword);
        items.bindOwner(sword, player.getUniqueId());
        if (player.getInventory() != null && player.getInventory().getItemInMainHand() == sword) {
            // 실서버 인벤토리 반영 보강 (같은 참조로 이미 갱신되지만 확실히 다시 씁니다)
            player.getInventory().setItemInMainHand(sword);
        }
        String display = items.swordDisplayName(egoId, level);
        Msg.send(player, plugin, "ego-bound", Map.of(
                "item", display,
                "player", player.getName() == null ? "?" : player.getName()));
        try {
            Bukkit.getPluginManager().callEvent(new RoyEgoBindEvent(player, egoId, uid, level));
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("RoyEgoBindEvent 처리 중 오류: " + ex.getMessage());
        }
        playBindEffect(player, egoId);
        return uid;
    }

    private void playBindEffect(Player player) {
        playBindEffect(player, RpgConfig.EGO_FLAME_SWORD);
    }

    /** 0.12.0: 무기별 귀속 연출 (화염/번개/냉기/강철/어둠). */
    private void playBindEffect(Player player, String egoId) {
        try {
            Location at = player.getLocation().add(0, 1.0, 0);
            if (at.getWorld() != null) {
                switch (EgoWeapon.byId(egoId).auraStyle()) {
                    case "dark" -> {
                        at.getWorld().spawnParticle(Particle.SMOKE, at, 18, 0.4, 0.5, 0.4, 0.02);
                        at.getWorld().spawnParticle(Particle.SCULK_SOUL, at, 10, 0.3, 0.4, 0.3, 0.02);
                        at.getWorld().spawnParticle(Particle.WITCH, at, 8, 0.3, 0.4, 0.3, 0.0);
                        at.getWorld().playSound(at, Sound.ENTITY_WITHER_HURT, 0.6f, 1.25f);
                    }
                    case "thunder" -> {
                        at.getWorld().spawnParticle(Particle.ELECTRIC_SPARK, at, 18, 0.4, 0.5, 0.4, 0.06);
                        at.getWorld().spawnParticle(Particle.END_ROD, at, 6, 0.3, 0.4, 0.3, 0.02);
                        at.getWorld().playSound(at, Sound.ENTITY_LIGHTNING_BOLT_IMPACT, 0.5f, 1.4f);
                    }
                    case "frost" -> {
                        at.getWorld().spawnParticle(Particle.SNOWFLAKE, at, 18, 0.4, 0.5, 0.4, 0.04);
                        at.getWorld().spawnParticle(Particle.WHITE_ASH, at, 8, 0.3, 0.4, 0.3, 0.02);
                        at.getWorld().playSound(at, Sound.BLOCK_POWDER_SNOW_PLACE, 0.9f, 1.2f);
                    }
                    case "steel" -> {
                        at.getWorld().spawnParticle(Particle.DUST, at, 18, 0.4, 0.5, 0.4, 0.0,
                                new Particle.DustOptions(Color.fromRGB(212, 175, 55), 1.0f));
                        at.getWorld().spawnParticle(Particle.CRIT, at, 10, 0.3, 0.4, 0.3, 0.1);
                        at.getWorld().playSound(at, Sound.ENTITY_IRON_GOLEM_HURT, 0.6f, 0.6f);
                        at.getWorld().playSound(at, Sound.ENTITY_PLAYER_ATTACK_STRONG, 0.8f, 0.75f);
                    }
                    default -> {
                        at.getWorld().spawnParticle(Particle.FLAME, at, 18, 0.4, 0.5, 0.4, 0.02);
                        at.getWorld().spawnParticle(Particle.SOUL_FIRE_FLAME, at, 8, 0.3, 0.4, 0.3, 0.01);
                        at.getWorld().playSound(at, Sound.ITEM_FIRECHARGE_USE, 0.8f, 1.2f);
                    }
                }
            }
        } catch (RuntimeException ignored) {
            // 파티클 실패는 기능에 영향 없음
        }
    }

    /** 차단 안내 + RoyEgoEquipDeniedEvent (쿨타임으로 과발행 방지). */
    private void deny(Player player, String egoId, String reason, String ownerRaw) {
        String gateKey = player.getUniqueId() + ":" + reason;
        long now = System.currentTimeMillis();
        Long last = denyGates.get(gateKey);
        long cooldown = cfg().egoDeniedCooldownMillis();
        if (last != null && now - last < cooldown) {
            return;
        }
        denyGates.put(gateKey, now);
        EgoWeapon def = EgoWeapon.byId(egoId);
        int required = cfg().egoRequiredLevel(egoId);
        int current = plugin.weaponProficiency().level(player.getUniqueId(), def.category());
        String display = items.swordPlainName(egoId);
        if (RoyEgoEquipDeniedEvent.REASON_NOT_OWNER.equals(reason)) {
            Msg.actionBar(player, plugin, "ego-denied-not-owner", Map.of(
                    "owner", EgoItemFactory.ownerDisplayName(ownerRaw),
                    "item", display));
        } else {
            Msg.actionBar(player, plugin, "ego-denied-level-low", Map.of(
                    "item", display,
                    "category", def.categoryLabel(),
                    "required", String.valueOf(required),
                    "current", String.valueOf(current)));
        }
        try {
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.7f, 0.7f);
        } catch (RuntimeException ignored) {
            // 무시
        }
        try {
            Bukkit.getPluginManager().callEvent(new RoyEgoEquipDeniedEvent(player, egoId, reason));
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("RoyEgoEquipDeniedEvent 처리 중 오류: " + ex.getMessage());
        }
    }

    // ------------------------------------------------------------------
    // 강화
    // ------------------------------------------------------------------

    /**
     * 0.14.1: 현재 단계에서 다음 강화에 필요한 재료(각성석 또는 해당 무기의 보스 전용 재료).
     * 1~3강 목표는 각성석 전용 · 4~5강 목표는 boss-material-id 가 있는 무기는 보스 전용 재료(RoyMob 설치 시) ·
     * RoyMob 미설치 또는 boss-material-id 빈 무기(갓이터)는 각성석으로 안전 폴백.
     */
    public EgoEnhanceRequirement.Requirement enhanceRequirement(String egoId, int currentLevel) {
        return EgoEnhanceRequirement.resolve(cfg(), items, egoId, currentLevel);
    }

    /**
     * 0.14.1: 플레이어가 보유한 해당 강화 재료 수량 (인벤토리 + 강화 모루 재료 칸).
     * 재료 칸 스택과 인벤토리에 같은 객체가 있는 경우는 한 번만 셉니다.
     */
    public int countEnhanceMaterial(Player player, EgoEnhanceRequirement.Requirement req, String egoId, ItemStack slotStack) {
        if (req == null) {
            return 0;
        }
        int total = 0;
        if (player != null && player.getInventory() != null) {
            int size = player.getInventory().getSize();
            for (int i = 0; i < size; i++) {
                ItemStack stack = player.getInventory().getItem(i);
                if (stack == null || stack == slotStack) {
                    continue;
                }
                if (req.matches(items, stack, egoId)) {
                    total += stack.getAmount();
                }
            }
        }
        if (slotStack != null && req.matches(items, slotStack, egoId)) {
            total += slotStack.getAmount();
        }
        return total;
    }

    /** 강화 시도 (성공 확률은 ThreadLocalRandom). */
    public EnhanceResult enhance(Player player, ItemStack sword, ItemStack stone) {
        return enhance(player, sword, stone, () -> ThreadLocalRandom.current().nextDouble());
    }

    /**
     * 강화 시도 코어 (자동 검증용 roll 주입 가능 · roll ∈ [0,1) · roll < chance면 성공).
     * 성공/실패 모두 각성석 {@code stone-cost}개를 소모하며, 실패 시 단계는 그대로입니다.
     * 성공·실패 시도마다 {@link RoyEgoEnhanceEvent}를 정확히 1회 발행합니다.
     */
    public EnhanceResult enhance(Player player, ItemStack sword, ItemStack stone, DoubleSupplier rng) {
        if (player == null || sword == null || !items.isEgoSword(sword)) {
            Msg.send(player, plugin, "ego-enhance-need-sword", Map.of());
            return new EnhanceResult(false, false, 0, 0, "NOT_EGO", null, null);
        }
        String egoId = items.egoId(sword);
        if (egoId == null || !cfg().egoWeaponEnabled(egoId)) {
            Msg.send(player, plugin, "ego-disabled", Map.of());
            return new EnhanceResult(false, false, 0, 0, "DISABLED", egoId, null);
        }
        // 0.10.3: 강화 시도 시점에도 기존 검의 내구도 무한·피해 0·단계별 glint 보정
        items.ensureSwordState(sword);
        // 귀속·소유자 판정 (미귀속이면 이 플레이어에게 귀속)
        UUID owner = items.ownerUuid(sword);
        if (owner != null && !owner.equals(player.getUniqueId())) {
            deny(player, egoId, RoyEgoEquipDeniedEvent.REASON_NOT_OWNER, items.ownerUuidRaw(sword));
            return new EnhanceResult(false, false, items.level(sword), items.level(sword), "NOT_OWNER",
                    egoId, items.egoUuid(sword));
        }
        if (owner == null) {
            bind(player, sword, egoId);
        }
        UUID egoUid = items.egoUuid(sword);
        int before = items.level(sword);
        int max = cfg().egoMaxLevel(egoId);
        String display = items.swordDisplayName(egoId, before);
        if (before >= max) {
            Msg.send(player, plugin, "ego-enhance-max", Map.of("item", display, "max", String.valueOf(max)));
            return new EnhanceResult(false, false, before, before, "MAX_LEVEL", egoId, egoUid);
        }
        // 0.14.1: 역할 분리 — 1~3강은 각성석 전용 · 4~5강은 해당 무기의 보스 전용 재료 전용(RoyMob 설치 + boss-material-id 존재 시).
        //   RoyMob 미설치 또는 boss-material-id 빈 무기(갓이터)는 각성석으로 안전 폴백.
        //   material-mode: legacy 이면 0.14.0 이전 방식(각성석 + replace-awakening-stone=true 시 전용 재료 허용).
        EgoEnhanceRequirement.Requirement requirement = enhanceRequirement(egoId, before);
        boolean hasMaterial = stone != null && requirement.cost() > 0
                && requirement.matches(items, stone, egoId)
                && stone.getAmount() >= requirement.cost();
        if (!hasMaterial) {
            int have = countEnhanceMaterial(player, requirement, egoId, stone);
            Msg.send(player, plugin, "ego-enhance-need-material", Map.of(
                    "material", requirement.plainName(),
                    "cost", String.valueOf(requirement.cost()),
                    "have", String.valueOf(have)));
            return new EnhanceResult(false, false, before, before, "NO_STONE", egoId, egoUid);
        }
        // 강화 재료 소모 (시도 시점 · 필요한 재료만 · 실패해도 1회분 소모)
        int consumeCost = requirement.cost();
        if (stone.getAmount() <= consumeCost) {
            stone.setAmount(0);
        } else {
            stone.setAmount(stone.getAmount() - consumeCost);
        }
        double chance = cfg().egoEnhanceChance(egoId, before);
        double roll = rng == null ? ThreadLocalRandom.current().nextDouble() : rng.getAsDouble();
        boolean success = roll < chance;
        int after = before;
        if (success) {
            after = before + 1;
            items.setLevel(sword, after);
        }
        String afterDisplay = items.swordDisplayName(egoId, after);
        if (success) {
            Msg.send(player, plugin, "ego-enhance-success", Map.of(
                    "item", afterDisplay,
                    "before", String.valueOf(before),
                    "after", String.valueOf(after)));
            playEnhanceSuccessEffect(player, after);
        } else {
            Msg.send(player, plugin, "ego-enhance-fail", Map.of(
                    "item", display,
                    "before", String.valueOf(before),
                    "material", requirement.plainName(),
                    "cost", String.valueOf(consumeCost)));
            playEnhanceFailEffect(player);
        }
        try {
            Bukkit.getPluginManager().callEvent(new RoyEgoEnhanceEvent(player, egoId, egoUid, before, after, success));
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("RoyEgoEnhanceEvent 처리 중 오류: " + ex.getMessage());
        }
        return new EnhanceResult(true, success, before, after, null, egoId, egoUid);
    }

    private void playEnhanceSuccessEffect(Player player, int afterLevel) {
        try {
            Location at = player.getLocation().add(0, 1.0, 0);
            player.playSound(player.getLocation(), Sound.BLOCK_ANVIL_USE, 1.0f, 1.25f);
            player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.5f);
            if (at.getWorld() != null) {
                int count = 16 + afterLevel * 6;
                at.getWorld().spawnParticle(Particle.FLAME, at, count, 0.4, 0.5, 0.4, 0.04);
                at.getWorld().spawnParticle(Particle.SOUL_FIRE_FLAME, at, 10, 0.3, 0.4, 0.3, 0.02);
                at.getWorld().spawnParticle(Particle.TOTEM_OF_UNDYING, at, 8, 0.3, 0.4, 0.3, 0.05);
                at.getWorld().spawnParticle(Particle.DUST, at, 20, 0.5, 0.5, 0.5, 0.0,
                        new Particle.DustOptions(Color.fromRGB(255, 140, 40), 1.2f));
            }
        } catch (RuntimeException ignored) {
            // 무시
        }
    }

    private void playEnhanceFailEffect(Player player) {
        try {
            Location at = player.getLocation().add(0, 1.0, 0);
            player.playSound(player.getLocation(), Sound.BLOCK_ANVIL_LAND, 1.0f, 0.8f);
            player.playSound(player.getLocation(), Sound.BLOCK_FIRE_EXTINGUISH, 0.9f, 1.0f);
            if (at.getWorld() != null) {
                at.getWorld().spawnParticle(Particle.SMOKE, at, 14, 0.35, 0.4, 0.35, 0.03);
                at.getWorld().spawnParticle(Particle.LARGE_SMOKE, at, 4, 0.25, 0.3, 0.25, 0.01);
            }
        } catch (RuntimeException ignored) {
            // 무시
        }
    }

    // ------------------------------------------------------------------
    // 제작 · 교환 (대장장이 NPC GUI)
    // ------------------------------------------------------------------

    /** 재료 5개 → 화염 에고 검 1자루 (미귀속) — 0.10.x 호환 진입점. */
    public boolean craftSword(Player player) {
        return craftWeapon(player, RpgConfig.EGO_FLAME_SWORD);
    }

    /** 0.11.0: 재료 5개 → 지정 에고 무기 1자루 (미귀속, 4종 공용). */
    public boolean craftWeapon(Player player, String egoId) {
        if (player == null) {
            return false;
        }
        EgoWeapon def = EgoWeapon.byId(egoId);
        String id = def.id();
        if (!cfg().egoWeaponEnabled(id)) {
            Msg.send(player, plugin, "ego-disabled", Map.of());
            return false;
        }
        RpgConfig c = cfg();
        int cost = c.egoSwordMaterialCost();
        int have = items.countItem(player, EgoItemFactory.ITEM_MATERIAL);
        if (have < cost) {
            Msg.send(player, plugin, "ego-craft-insufficient", Map.of(
                    "cost", String.valueOf(cost), "have", String.valueOf(have)));
            playDenySound(player);
            return false;
        }
        if (!items.consumeItem(player, EgoItemFactory.ITEM_MATERIAL, cost)) {
            Msg.send(player, plugin, "ego-craft-insufficient", Map.of(
                    "cost", String.valueOf(cost), "have", String.valueOf(have)));
            return false;
        }
        ItemStack weapon = items.createWeapon(id, 0, "");
        giveToPlayer(player, List.of(weapon));
        Msg.send(player, plugin, "ego-craft-success", Map.of(
                "item", items.swordDisplayName(id, 0), "cost", String.valueOf(cost)));
        try {
            player.playSound(player.getLocation(), Sound.BLOCK_ANVIL_USE, 1.0f, 1.2f);
            switch (def.auraStyle()) {
                case "dark" -> player.playSound(player.getLocation(), Sound.ENTITY_WITHER_HURT, 0.65f, 1.3f);
                case "thunder" -> player.playSound(player.getLocation(), Sound.ENTITY_LIGHTNING_BOLT_IMPACT, 0.6f, 1.3f);
                case "frost" -> player.playSound(player.getLocation(), Sound.BLOCK_POWDER_SNOW_PLACE, 0.9f, 1.2f);
                case "steel" -> player.playSound(player.getLocation(), Sound.ENTITY_IRON_GOLEM_HURT, 0.7f, 0.55f);
                default -> player.playSound(player.getLocation(), Sound.ITEM_FIRECHARGE_USE, 0.8f, 1.1f);
            }
        } catch (RuntimeException ignored) {
            // 무시
        }
        return true;
    }

    /** 파편 5개 → 각성석 1개. */
    public boolean exchangeStone(Player player) {
        if (player == null) {
            return false;
        }
        int cost = cfg().egoStoneFragmentCost();
        int have = items.countItem(player, EgoItemFactory.ITEM_FRAGMENT);
        if (have < cost) {
            Msg.send(player, plugin, "ego-exchange-insufficient", Map.of(
                    "cost", String.valueOf(cost), "have", String.valueOf(have)));
            playDenySound(player);
            return false;
        }
        if (!items.consumeItem(player, EgoItemFactory.ITEM_FRAGMENT, cost)) {
            Msg.send(player, plugin, "ego-exchange-insufficient", Map.of(
                    "cost", String.valueOf(cost), "have", String.valueOf(have)));
            return false;
        }
        giveToPlayer(player, List.of(items.createItem(EgoItemFactory.ITEM_STONE, 1)));
        Msg.send(player, plugin, "ego-exchange-success", Map.of("cost", String.valueOf(cost)));
        try {
            player.playSound(player.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1.0f, 1.2f);
            player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.6f, 1.6f);
        } catch (RuntimeException ignored) {
            // 무시
        }
        return true;
    }

    private void playDenySound(Player player) {
        try {
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.7f, 0.7f);
        } catch (RuntimeException ignored) {
            // 무시
        }
    }

    // ------------------------------------------------------------------
    // 대장장이 NPC — 무한의 탑 입장권 구매 · OP 무료 테스트 (0.10.1)
    // ------------------------------------------------------------------

    /**
     * 대장장이 NPC가 파는 무한의 탑 입장권 가격.
     * RoyCore 출석 상점의 {@code attendance.shop.items.tower_ticket.cost}를 그대로 따라갑니다 (기본 30코인).
     */
    public long towerTicketCost() {
        RoyCorePlugin core = RoyCorePlugin.instanceOrNull();
        if (core != null && core.getConfigManager() != null) {
            return Math.max(0L, core.getConfigManager().getLong("attendance.shop.items.tower_ticket.cost", 30L));
        }
        return 30L;
    }

    /** 출석 코인 잔액 (대장장이 NPC 입장권 안내용). RoyCore가 없으면 0. */
    public long attendanceBalance(Player player) {
        RoyCorePlugin core = RoyCorePlugin.instanceOrNull();
        if (player == null || core == null || core.getAttendanceService() == null) {
            return 0L;
        }
        return core.getAttendanceService().getBalance(player.getUniqueId());
    }

    /**
     * 대장장이 NPC에서 무한의 탑 입장권 1장을 구매합니다.
     *
     * <ul>
     *   <li>일반 유저: 출석 코인({@link #towerTicketCost()})을 먼저 차감하고 지급합니다.
     *       지급에 실패하면 차감한 코인을 환불합니다. (RoyCore 출석 상점과 같은 순서·같은 대기 보관함 사용)</li>
     *   <li>OP(player.isOp): 테스트 편의를 위해 코인 차감 없이 무료로 지급합니다.</li>
     * </ul>
     */
    public boolean buyTowerTicket(Player player) {
        if (player == null) {
            return false;
        }
        RoyCorePlugin core = RoyCorePlugin.instanceOrNull();
        AttendanceService attendance = core == null ? null : core.getAttendanceService();
        if (attendance == null) {
            Msg.send(player, plugin, "ego-ticket-unavailable", Map.of());
            playDenySound(player);
            return false;
        }
        boolean opFree = player.isOp();
        long cost = towerTicketCost();
        if (!opFree) {
            long balance = attendance.getBalance(player.getUniqueId());
            if (balance < cost) {
                Msg.send(player, plugin, "ego-ticket-insufficient", Map.of(
                        "cost", String.valueOf(cost), "balance", String.valueOf(balance)));
                playDenySound(player);
                return false;
            }
            if (!attendance.trySpendCoins(player.getUniqueId(), cost)) {
                long updated = attendance.getBalance(player.getUniqueId());
                Msg.send(player, plugin, "ego-ticket-insufficient", Map.of(
                        "cost", String.valueOf(cost), "balance", String.valueOf(updated)));
                playDenySound(player);
                return false;
            }
        }
        boolean delivered;
        try {
            // 인벤토리가 가득 차면 RoyCore 대기 보관함으로 보관되므로 실패하지 않습니다.
            delivered = attendance.grantItemsSafely(player, TowerItemFactory.createTicketStacks(1), "ego-npc:tower_ticket");
        } catch (RuntimeException ex) {
            plugin.getLogger().log(Level.WARNING, "대장장이 NPC 입장권 지급 중 오류", ex);
            delivered = false;
        }
        if (!delivered) {
            // OP 무료 구매는 차감한 코인이 없으므로 환불하지 않습니다.
            if (!opFree && cost > 0L) {
                attendance.addCoins(player.getUniqueId(), player.getName(), cost, "ego-npc-refund");
            }
            Msg.send(player, plugin, opFree ? "ego-ticket-failed-op" : "ego-ticket-failed", Map.of());
            playDenySound(player);
            return false;
        }
        String itemName = Msg.plain(Msg.parse(TowerItemFactory.TICKET_NAME, Map.of()));
        Msg.send(player, plugin, opFree ? "ego-ticket-bought-op" : "ego-ticket-bought", Map.of(
                "item", itemName, "cost", String.valueOf(cost)));
        try {
            player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1.0f, 1.2f);
        } catch (RuntimeException ignored) {
            // 무시
        }
        return true;
    }

    /**
     * OP 전용 테스트 무료 지급 — 코인·재료 차감 없이 에고 아이템/에고 검을 지급합니다.
     * GUI에서만 호출하지만, 서버단에서 한 번 더 {@code player.isOp()}를 검증합니다.
     */
    public boolean grantOpTestItem(Player player, String itemType, boolean sword, int amount) {
        return grantOpTestItem(player, itemType, sword ? RpgConfig.EGO_FLAME_SWORD : null, sword, amount);
    }

    /** 0.11.0: OP 전용 테스트 무료 지급 — 에고 무기는 무기 ID, 에고 아이템은 itemType으로 지정합니다. */
    public boolean grantOpTestItem(Player player, String itemType, String egoId, boolean sword, int amount) {
        return grantOpTestItem(player, itemType, egoId, sword, amount, 0);
    }

    /**
     * 0.13.0: OP 전용 테스트 무료 지급 (강화 단계 지정) — OP 테스트 패널의 5강 지급이 이 경로를 그대로 재사용합니다.
     *
     * @param level 에고 무기 강화 단계 (0 ~ egoMaxLevel, 범위 밖은 자동 보정) — 검 지급일 때만 사용
     */
    public boolean grantOpTestItem(Player player, String itemType, String egoId, boolean sword, int amount, int level) {
        if (player == null) {
            return false;
        }
        if (!player.isOp()) {
            Msg.send(player, plugin, "ego-op-only", Map.of());
            playDenySound(player);
            return false;
        }
        int safeAmount = Math.max(1, Math.min(64, amount));
        List<ItemStack> stacks;
        String display;
        String unit;
        if (sword) {
            safeAmount = 1;
            String id = EgoWeapon.byId(egoId).id();
            int max = cfg().egoMaxLevel(id);
            int safeLevel = Math.max(0, Math.min(max, level));
            stacks = List.of(items.createWeapon(id, safeLevel, ""));
            display = items.swordPlainName(id) + (safeLevel > 0 ? " +" + safeLevel : "");
            unit = "자루";
        } else {
            stacks = items.createItemStacks(itemType, safeAmount);
            display = items.itemPlainName(itemType);
            unit = "개";
        }
        giveToPlayer(player, stacks);
        Msg.send(player, plugin, "ego-op-given", Map.of(
                "item", display, "amount", String.valueOf(safeAmount), "unit", unit));
        try {
            player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1.0f, 1.2f);
        } catch (RuntimeException ignored) {
            // 무시
        }
        return true;
    }

    /** 아이템 지급 — 인벤토리 우선, 남으면 발밑에 드롭. */
    public void giveToPlayer(Player player, List<ItemStack> stacks) {
        if (player == null || stacks == null || stacks.isEmpty()) {
            return;
        }
        Inventory inv = player.getInventory();
        List<ItemStack> list = new ArrayList<>();
        for (ItemStack stack : stacks) {
            if (stack != null && !stack.getType().isAir() && stack.getAmount() > 0) {
                list.add(stack);
            }
        }
        if (list.isEmpty()) {
            return;
        }
        Map<Integer, ItemStack> leftover = inv.addItem(list.toArray(new ItemStack[0]));
        if (leftover != null && !leftover.isEmpty() && player.getWorld() != null) {
            for (ItemStack rest : leftover.values()) {
                player.getWorld().dropItemNaturally(player.getLocation(), rest);
            }
        }
    }

    // ------------------------------------------------------------------
    // 사망 미유실 (GravesX 호환 — HIGH에서 드롭 목록에서 먼저 분리)
    // ------------------------------------------------------------------

    /**
     * PlayerDeathEvent(HIGH)에서 호출. 드롭 목록에서 에고 검을 꺼내 보관합니다.
     * GravesX 등 MONITOR 단계 무덤 플러그인보다 먼저 실행되므로 무덤에 넣지 않습니다.
     *
     * @return 보관한 에고 검 개수
     */
    public int handleDeath(Player player, List<ItemStack> drops) {
        if (player == null || drops == null || drops.isEmpty()) {
            return 0;
        }
        List<ItemStack> removed = new ArrayList<>();
        try {
            Iterator<ItemStack> it = drops.iterator();
            while (it.hasNext()) {
                ItemStack stack = it.next();
                if (stack != null && items.isEgoSword(stack)) {
                    removed.add(stack.clone());
                    it.remove();
                }
            }
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("사망 드롭에서 에고 무기 분리 중 오류: " + ex.getMessage());
            return 0;
        }
        if (removed.isEmpty()) {
            return 0;
        }
        storePending(player.getUniqueId(), removed);
        return removed.size();
    }

    private void storePending(UUID playerId, List<ItemStack> swords) {
        List<ItemStack> existing = pendingMemory.computeIfAbsent(playerId, id -> new ArrayList<>());
        existing.addAll(swords);
        persistPending(playerId, existing);
    }

    private void persistPending(UUID playerId, List<ItemStack> swords) {
        try {
            byte[] data = ItemStack.serializeItemsAsBytes(swords.toArray(new ItemStack[0]));
            plugin.database().saveEgoPending(playerId, data);
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("에고 무기 사망 보관 직렬화 실패: " + ex.getMessage());
        }
    }

    /** 보관된 에고 검을 인벤토리로 복구합니다 (리스폰 다음 틱 / 재접속 폴백). */
    public int restorePending(Player player) {
        if (player == null) {
            return 0;
        }
        UUID id = player.getUniqueId();
        List<ItemStack> pending = new ArrayList<>();
        List<ItemStack> inMemory = pendingMemory.remove(id);
        if (inMemory != null) {
            pending.addAll(inMemory);
        }
        if (pending.isEmpty()) {
            byte[] data = plugin.database().loadEgoPending(id);
            if (data != null && data.length > 0) {
                try {
                    ItemStack[] decoded = ItemStack.deserializeItemsFromBytes(data);
                    if (decoded != null) {
                        for (ItemStack stack : decoded) {
                            if (stack != null && items.isEgoSword(stack)) {
                                pending.add(stack);
                            }
                        }
                    }
                } catch (RuntimeException ex) {
                    plugin.getLogger().warning("에고 무기 사망 보관 역직렬화 실패: " + ex.getMessage());
                }
            }
        }
        plugin.database().deleteEgoPending(id);
        if (pending.isEmpty()) {
            return 0;
        }
        // 동일 ego_uid 중복 방지: 1개만 복구
        Map<String, ItemStack> unique = new LinkedHashMap<>();
        for (ItemStack sword : pending) {
            String uid = items.egoUidRaw(sword);
            if (uid == null || uid.isBlank()) {
                uid = "no-uid:" + unique.size();
            }
            unique.putIfAbsent(uid, sword);
        }
        List<ItemStack> toGive = new ArrayList<>(unique.values());
        giveToPlayer(player, toGive);
        int removed = dedupeInventory(player);
        Msg.send(player, plugin, "ego-restored", Map.of("count", String.valueOf(toGive.size())));
        if (removed > 0) {
            plugin.getLogger().warning("리스폰 복구 후 중복 ego_uid " + removed + "개를 제거했습니다: " + player.getName());
        }
        return toGive.size();
    }

    // ------------------------------------------------------------------
    // ego_uid 중복 제거 (복사 방지)
    // ------------------------------------------------------------------

    /**
     * 인벤토리(보관 36 + 핫바 + 갑옷 + 보조손)에서 동일 ego_uid 에고 검이 2개 이상이면
     * 첫 번째 1개만 남기고 나머지를 제거합니다. 제거한 개수를 돌려줍니다.
     */
    public int dedupeInventory(Player player) {
        if (player == null || player.getInventory() == null) {
            return 0;
        }
        Inventory inv = player.getInventory();
        Map<String, Integer> seen = new HashMap<>();
        int removed = 0;
        int size = inv.getSize();
        for (int slot = 0; slot < size; slot++) {
            ItemStack stack = inv.getItem(slot);
            if (stack == null || !items.isEgoSword(stack)) {
                continue;
            }
            String uid = items.egoUidRaw(stack);
            if (uid == null || uid.isBlank()) {
                continue;
            }
            if (seen.containsKey(uid)) {
                inv.setItem(slot, null);
                removed++;
                plugin.getLogger().warning("중복 ego_uid 에고 검 제거: " + player.getName()
                        + " 슬롯 " + slot + " (uid=" + uid + ", 최초 슬롯 " + seen.get(uid) + ")");
            } else {
                seen.put(uid, slot);
            }
        }
        return removed;
    }

    /** 테스트·상태 표시용: 메모리에 보관 중인 사망 대기 플레이어 수. */
    public int pendingMemorySize() {
        return pendingMemory.size();
    }

    /** 온라인 플레이어가 보유한 에고 검 개수 (상태 표시용). */
    public int countOnlineHeldSwords() {
        int count = 0;
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player == null || player.getInventory() == null) {
                continue;
            }
            for (int slot = 0; slot < player.getInventory().getSize(); slot++) {
                ItemStack stack = player.getInventory().getItem(slot);
                if (stack != null && items.isEgoSword(stack)) {
                    count++;
                }
            }
        }
        return count;
    }
}
