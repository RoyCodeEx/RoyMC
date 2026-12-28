package com.roy.royrpg.job;

import com.roy.royrpg.RoyRPGPlugin;
import com.roy.royrpg.protection.ProtectionGuard;
import com.roy.royrpg.util.Msg;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Ageable;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

/**
 * 0.4.0 다섯 번째 보조직업 농부(괭이) — Lv.1~10.
 * <ul>
 *   <li>Lv.3 수확량 보너스: 다 자란 작물 수확 시 확률({@code jobs.farmer.drop-bonus-chance: 0.20})로 +1개</li>
 *   <li>Lv.5 자동 다시 심기(드롭 차감 방식): 수확 드롭에서 씨앗 1개만 빼서 같은 자리에 age=0으로 즉시 재파종
 *       (인벤 씨앗 0개여도 작동 · 복사 0건 · 드롭에 씨앗이 없으면 그냥 건너뜀)</li>
 *   <li>Lv.8 3×3 넓은 범위 수확(Shift+괭이 / Shift+괭이 우클릭): 다 자란 작물만 수확(덜 자란 작물 보호), 보호 구역 비활성,
 *       내구도는 {@code jobs.farmer.area-durability-mode} (per_crop 수확 칸수당 1 / per_use 1회당 1),
 *       내구도 1 자동 중단 보호. Lv.5 자동 다시 심기가 해금돼 있으면 3×3 작물에도 동일 적용.</li>
 *   <li>Lv.10 희귀 수확 보너스: 확률({@code rare-chance: 0.03})로 황금 당근/추가 씨앗/코인 캡 연동 보상</li>
 * </ul>
 * 0.9.1: 일일 {@code 농사} 퀘스트는 맨손·다른 도구로 다 자란 작물을 수확해도 집계합니다
 * (보조직업 XP·보너스·재파종·3×3은 기존처럼 괭이 전용). 괭이 <b>우클릭</b> = 1칸 수확,
 * <b>Shift+우클릭</b> = Lv.8 3×3 범위 수확(실수 방지용 분리).
 * XP: 다 자란 작물 수확 시 {@code jobs.xp.crop} (기본 6). 미성숙 작물 0 XP.
 * 플레이어가 완성 상태로 직접 놓은(설치한) 작물은 보상·재파종 대상에서 제외해 복사/설치 악용을 막습니다.
 */
public final class FarmerAbility implements Listener {
    private static final ThreadLocal<Boolean> HARVESTING = ThreadLocal.withInitial(() -> Boolean.FALSE);

    /** 농부가 수확 대상으로 보는 작물(바닐라 작물 + Ageable 열매 작물). */
    private static final EnumSet<Material> CROPS = EnumSet.of(
            Material.WHEAT, Material.BEETROOTS, Material.CARROTS, Material.POTATOES, Material.NETHER_WART,
            Material.COCOA, Material.SWEET_BERRY_BUSH, Material.PITCHER_CROP, Material.TORCHFLOWER_CROP
    );

    private final RoyRPGPlugin plugin;
    /** 완성 상태로 플레이어가 직접 설치한 작물 위치(설치 악용 방지, 30분 TTL). */
    private final Map<Long, Long> placedMature = new ConcurrentHashMap<>();
    private static final long PLACED_TTL_MILLIS = 30L * 60_000L;

    public FarmerAbility(RoyRPGPlugin plugin) {
        this.plugin = plugin;
    }

    public void stop() {
        placedMature.clear();
    }

    // ------------------------------------------------------------------
    // Pure helpers (문서·자동 검증용)
    // ------------------------------------------------------------------

    /** 다 자란 작물 판정: Ageable 데이터이고 age == maximumAge. */
    public static boolean isMatureCrop(Block block) {
        if (block == null) {
            return false;
        }
        BlockData data = block.getBlockData();
        return data instanceof Ageable ageable && ageable.getAge() >= ageable.getMaximumAge();
    }

    /** 작물 → 다시 심을 씨앗(당근·감자는 본인 1개, 네더 사마귀는 네더 사마귀 1개). 지원하지 않으면 null. */
    public static Material seedFor(Material crop) {
        if (crop == null) {
            return null;
        }
        return switch (crop) {
            case WHEAT -> Material.WHEAT_SEEDS;
            case BEETROOTS -> Material.BEETROOT_SEEDS;
            case CARROTS -> Material.CARROT;
            case POTATOES -> Material.POTATO;
            case NETHER_WART -> Material.NETHER_WART;
            default -> null;
        };
    }

    /** Lv.3 수확량 보너스(+1개)로 떨어뜨릴 대표 수확물. */
    public static Material produceFor(Material crop) {
        if (crop == null) {
            return null;
        }
        return switch (crop) {
            case WHEAT -> Material.WHEAT;
            case BEETROOTS -> Material.BEETROOT;
            case CARROTS -> Material.CARROT;
            case POTATOES -> Material.POTATO;
            case NETHER_WART -> Material.NETHER_WART;
            case PITCHER_CROP -> Material.PITCHER_POD;
            case TORCHFLOWER_CROP -> Material.TORCHFLOWER;
            case COCOA -> Material.COCOA_BEANS;
            case SWEET_BERRY_BUSH -> Material.SWEET_BERRIES;
            default -> null;
        };
    }

    public static boolean isCropMaterial(Material material) {
        return material != null && CROPS.contains(material);
    }

    /** 이번에 수확될 아이템 목록을 계산합니다(플레이어 엔티티 기반, 실패하면 도구만으로 계산). */
    public static List<ItemStack> computeDrops(Block block, ItemStack tool, Player player) {
        Collection<ItemStack> raw;
        try {
            raw = player == null ? block.getDrops(tool) : block.getDrops(tool, player);
        } catch (RuntimeException ex) {
            raw = block.getDrops(tool);
        }
        List<ItemStack> copies = new ArrayList<>();
        if (raw != null) {
            for (ItemStack item : raw) {
                if (item != null && !item.getType().isAir() && item.getAmount() > 0) {
                    copies.add(item.clone());
                }
            }
        }
        return copies;
    }

    /** 바닐라 파괴 없이 드롭 목록을 블록 중앙에 떨어뜨립니다. */
    public static void dropAll(Block block, List<ItemStack> drops) {
        if (block == null || drops == null || drops.isEmpty()) {
            return;
        }
        Location at = block.getLocation().add(0.5, 0.5, 0.5);
        for (ItemStack item : drops) {
            if (item != null && !item.getType().isAir() && item.getAmount() > 0) {
                block.getWorld().dropItemNaturally(at, item);
            }
        }
    }

    /** 같은 자리에 작물을 age=0으로 즉시 다시 심습니다. */
    public static void replant(Block block, Material cropType) {
        if (block == null || cropType == null) {
            return;
        }
        block.setType(cropType, false);
        BlockData data = block.getBlockData();
        if (data instanceof Ageable ageable) {
            ageable.setAge(0);
            block.setBlockData(ageable, false);
        }
    }

    // ------------------------------------------------------------------
    // BlockPlaceEvent — 완성 상태로 직접 설치한 작물 기록 (설치 악용 방지)
    // ------------------------------------------------------------------

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        Block block = event.getBlockPlaced();
        if (block == null || !CROPS.contains(block.getType())) {
            return;
        }
        BlockData data = block.getBlockData();
        if (data instanceof Ageable ageable && ageable.getAge() >= ageable.getMaximumAge()) {
            placedMature.put(pack(block), System.currentTimeMillis() + PLACED_TTL_MILLIS);
        }
    }

    private boolean isPlacedMature(Block block) {
        Long expireAt = placedMature.get(pack(block));
        if (expireAt == null) {
            return false;
        }
        if (expireAt <= System.currentTimeMillis()) {
            placedMature.remove(pack(block));
            return false;
        }
        return true;
    }

    private static long pack(Block block) {
        return (((long) block.getX() & 0x3FFFFFFL) << 38)
                ^ (((long) block.getZ() & 0x3FFFFFFL) << 12)
                ^ ((long) block.getY() & 0xFFFL);
    }

    // ------------------------------------------------------------------
    // BlockBreakEvent — 기본 수확
    // ------------------------------------------------------------------

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        Player player = event.getPlayer();
        Block base = event.getBlock();
        Material cropType = base.getType();
        if (!CROPS.contains(cropType)) {
            return;
        }
        if (HARVESTING.get()) {
            return;
        }
        if (!isMatureCrop(base)) {
            // 미성숙 작물: XP 0, 보너스 없음 — 바닐라 그대로 (덜 자란 작물 보호)
            return;
        }
        boolean placedAsMature = isPlacedMature(base);
        placedMature.remove(pack(base));
        boolean reward = !placedAsMature;
        JobService jobs = plugin.jobService();
        ItemStack tool = player.getInventory().getItemInMainHand();
        boolean hoe = tool != null && JobSupport.isHoe(tool.getType());
        if (reward && hoe) {
            jobs.addXp(player, JobType.FARMER, plugin.rpgConfig().jobXp("crop", 6));
        }
        // 0.9.1: 일일 '농사' 퀘스트는 도구 종류와 무관하게(맨손·검·곡괭이 포함) 다 자란 작물 수확 시 집계합니다.
        // 설치 완성 작물(placedMature)은 기존처럼 보상·집계에서 제외합니다.
        if (reward) {
            plugin.questService().onFarming(player, base);
        }
        if (!hoe) {
            // 괭이 외 수확은 여기까지 — 보조직업 XP·보너스·재파종·3×3은 괭이 전용으로 유지합니다.
            return;
        }
        harvestBase(event, player, base, tool, cropType, reward);

        // Lv.8 3×3 넓은 범위 수확 (Shift + 괭이 좌클릭)
        if (player.isSneaking() && jobs.activeAt(player, JobType.FARMER, 8)) {
            areaHarvest(player, base, tool);
        }
    }

    // ------------------------------------------------------------------
    // PlayerInteractEvent — 0.9.1 괭이 우클릭 수확 (1칸) · Shift+우클릭 3×3 (Lv.8)
    // ------------------------------------------------------------------

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onRightClick(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        if (event.getHand() != EquipmentSlot.HAND) {
            return;
        }
        Block base = event.getClickedBlock();
        if (base == null) {
            return;
        }
        Material cropType = base.getType();
        if (!CROPS.contains(cropType)) {
            return;
        }
        if (HARVESTING.get()) {
            return;
        }
        Player player = event.getPlayer();
        ItemStack tool = player.getInventory().getItemInMainHand();
        if (tool == null || !JobSupport.isHoe(tool.getType())) {
            return;
        }
        if (!isMatureCrop(base)) {
            // 미성숙 작물: 바닐라 동작 그대로 통과 (취소하지 않음)
            return;
        }
        if (ProtectionGuard.isProtected(plugin, base)) {
            // 보호 구역은 개입하지 않음 (이벤트를 취소하지 않고 바닐라/보호 플러그인에 맡김)
            return;
        }
        // 다 자란 작물 + 괭이: 경작지 훼손·바닐라 우클릭 수확(달콤한 열매) 중복을 막고 직접 처리합니다.
        event.setCancelled(true);
        event.setUseInteractedBlock(Event.Result.DENY);
        event.setUseItemInHand(Event.Result.DENY);
        if (!JobSupport.canConsume(tool, 1)) {
            // 내구도 1 보호: 더 이상 소모할 수 없으면 단일 우클릭 수확도 중단
            player.playSound(player.getLocation(), Sound.ENTITY_ITEM_BREAK, 0.8f, 1.0f);
            return;
        }
        boolean placedAsMature = isPlacedMature(base);
        placedMature.remove(pack(base));
        boolean reward = !placedAsMature;
        harvestSingle(player, base, tool, cropType, reward);

        // Lv.8 3×3 넓은 범위 수확 (Shift + 괭이 우클릭)
        JobService jobs = plugin.jobService();
        if (player.isSneaking() && jobs.activeAt(player, JobType.FARMER, 8)) {
            areaHarvest(player, base, tool);
        }
    }

    /**
     * 0.9.1 괭이 우클릭 1칸 수확. 블록을 AIR로 만들고 드롭을 직접 계산해 떨어뜨린 뒤
     * (Lv.5 해금 시 드롭에서 씨앗 1개를 빼서 같은 자리에 age=0 재파종) 보너스·내구도 1을 처리합니다.
     * placedMature(설치 완성 작물)는 reward=false로 보상·재파종·XP 없이 바닐라 파괴와 동일하게 드롭만 합니다.
     */
    private void harvestSingle(Player player, Block block, ItemStack tool, Material cropType, boolean reward) {
        JobService jobs = plugin.jobService();
        HARVESTING.set(Boolean.TRUE);
        try {
            List<ItemStack> drops = computeDrops(block, tool, player);
            boolean replant = false;
            if (reward) {
                jobs.addXp(player, JobType.FARMER, plugin.rpgConfig().jobXp("crop", 6));
                plugin.questService().onFarming(player, block);
                if (jobs.activeAt(player, JobType.FARMER, 5)) {
                    Material seed = seedFor(cropType);
                    if (seed != null && JobSupport.takeOneItem(drops, seed)) {
                        replant = true;
                    }
                }
            }
            block.setType(Material.AIR, false);
            dropAll(block, drops);
            if (replant) {
                replant(block, cropType);
            }
        } finally {
            HARVESTING.set(Boolean.FALSE);
        }
        if (reward) {
            grantBonusAndRare(player, block, cropType);
        }
        if (!JobSupport.consumeDurability(player, tool, 1)) {
            player.playSound(player.getLocation(), Sound.ENTITY_ITEM_BREAK, 0.8f, 1.0f);
        }
    }

    private void harvestBase(BlockBreakEvent event, Player player, Block base, ItemStack tool, Material cropType, boolean reward) {
        if (!reward) {
            return;
        }
        JobService jobs = plugin.jobService();
        // Lv.5 자동 다시 심기 (드롭 차감 방식 — 인벤 씨앗 0개여도 작동, 복사 0건)
        if (jobs.activeAt(player, JobType.FARMER, 5)) {
            Material seed = seedFor(cropType);
            if (seed != null) {
                List<ItemStack> drops = computeDrops(base, tool, player);
                if (JobSupport.takeOneItem(drops, seed)) {
                    // 기본 드롭을 막고 남은 것만 직접 드롭 → 뺀 씨앗 1개로 같은 자리에 age=0 재파종
                    event.setDropItems(false);
                    dropAll(base, drops);
                    scheduleBaseReplant(base, cropType);
                }
                // 드롭에 씨앗이 없으면 그냥 재파종을 건너뜀 (바닐라 드롭 유지)
            }
        }
        grantBonusAndRare(player, base, cropType);
    }

    private void scheduleBaseReplant(Block block, Material cropType) {
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (block.getType().isAir() && soilValid(block, cropType)) {
                replant(block, cropType);
            }
        });
    }

    private static boolean soilValid(Block block, Material cropType) {
        Block below = block.getRelative(BlockFace.DOWN);
        if (cropType == Material.NETHER_WART) {
            return below.getType() == Material.SOUL_SAND;
        }
        if (cropType == Material.COCOA) {
            return true; // 코코아는 옆 원목에 붙으므로 별도 토양 판정 생략
        }
        return below.getType() == Material.FARMLAND;
    }

    // ------------------------------------------------------------------
    // Lv.8 3×3 넓은 범위 수확 (내구도 모드: per_crop | per_use)
    // ------------------------------------------------------------------

    private void areaHarvest(Player player, Block base, ItemStack tool) {
        if (ProtectionGuard.isProtected(plugin, base)) {
            Msg.actionBar(player, plugin, "job-chop-protected", Map.of());
            return;
        }
        int radius = Math.max(1, plugin.rpgConfig().jobInt("farmer", "area-radius", 1));
        String mode = plugin.rpgConfig().jobString("farmer", "area-durability-mode", "per_crop");
        boolean perUse = "per_use".equalsIgnoreCase(mode);

        List<Block> targets = new ArrayList<>();
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                if (dx == 0 && dz == 0) {
                    continue;
                }
                Block block = base.getRelative(dx, 0, dz);
                if (!CROPS.contains(block.getType())) {
                    continue;
                }
                if (!isMatureCrop(block)) {
                    continue; // 덜 자란 작물은 절대 보호
                }
                if (ProtectionGuard.isProtected(plugin, block)) {
                    continue;
                }
                if (isPlacedMature(block)) {
                    continue;
                }
                targets.add(block);
            }
        }
        if (targets.isEmpty()) {
            return;
        }
        if (!JobSupport.canConsume(tool, 1)) {
            // 내구도 1 보호: 더 이상 소모할 수 없으면 범위 수확 중단
            player.playSound(player.getLocation(), Sound.ENTITY_ITEM_BREAK, 0.8f, 1.0f);
            return;
        }
        int harvested = 0;
        if (perUse) {
            for (Block block : targets) {
                if (harvestExtra(player, block, tool)) {
                    harvested++;
                }
            }
            if (harvested > 0 && !JobSupport.consumeDurability(player, tool, 1)) {
                player.playSound(player.getLocation(), Sound.ENTITY_ITEM_BREAK, 0.8f, 1.0f);
            }
            return;
        }
        // per_crop: 밑둥 1칸 포함 실제 수확 칸수만큼 1씩 소모 (최대 9칸 → 최대 9)
        if (!JobSupport.consumeDurability(player, tool, 1)) {
            player.playSound(player.getLocation(), Sound.ENTITY_ITEM_BREAK, 0.8f, 1.0f);
            return;
        }
        for (Block block : targets) {
            if (!JobSupport.canConsume(tool, 1)) {
                // 내구도 1 보호로 중단
                break;
            }
            if (harvestExtra(player, block, tool)) {
                harvested++;
            }
            if (!JobSupport.consumeDurability(player, tool, 1)) {
                // 내구도 1 보호로 중단
                player.playSound(player.getLocation(), Sound.ENTITY_ITEM_BREAK, 0.8f, 1.0f);
                break;
            }
        }
    }

    /**
     * 3×3 추가 칸 1칸 수확. 다 자란 작물만 처리하며, Lv.5 자동 다시 심기가 해금돼 있으면
     * 동일하게 드롭에서 씨앗 1개를 빼서 age=0으로 즉시 재파종합니다.
     */
    private boolean harvestExtra(Player player, Block block, ItemStack tool) {
        Material cropType = block.getType();
        if (!CROPS.contains(cropType) || !isMatureCrop(block)) {
            return false;
        }
        JobService jobs = plugin.jobService();
        placedMature.remove(pack(block));
        HARVESTING.set(Boolean.TRUE);
        try {
            jobs.addXp(player, JobType.FARMER, plugin.rpgConfig().jobXp("crop", 6));
            plugin.questService().onFarming(player, block);
            List<ItemStack> drops = computeDrops(block, tool, player);
            boolean replant = false;
            if (jobs.activeAt(player, JobType.FARMER, 5)) {
                Material seed = seedFor(cropType);
                if (seed != null && JobSupport.takeOneItem(drops, seed)) {
                    replant = true;
                }
            }
            block.setType(Material.AIR, false);
            dropAll(block, drops);
            if (replant) {
                replant(block, cropType);
            }
        } finally {
            HARVESTING.set(Boolean.FALSE);
        }
        grantBonusAndRare(player, block, cropType);
        return true;
    }

    // ------------------------------------------------------------------
    // Lv.3 수확량 보너스 + Lv.10 희귀 수확 보너스
    // ------------------------------------------------------------------

    private void grantBonusAndRare(Player player, Block block, Material cropType) {
        JobService jobs = plugin.jobService();
        Location at = block.getLocation().add(0.5, 0.5, 0.5);
        // Lv.3 수확량 보너스 (+1개)
        Material produce = produceFor(cropType);
        if (produce != null && jobs.activeAt(player, JobType.FARMER, 3)
                && Math.random() < plugin.rpgConfig().jobDouble("farmer", "drop-bonus-chance", 0.20)) {
            JobSupport.dropAt(block, new ItemStack(produce));
            JobFeedback.proc(plugin, player, "job-feedback-crop-bonus",
                    Map.of("item", JobFeedback.itemName(produce)), Sound.ENTITY_ITEM_PICKUP, 1.4f, at);
        }
        // Lv.10 희귀 수확 보너스 (황금 당근 / 추가 씨앗 / 코인 캡 연동)
        if (jobs.activeAt(player, JobType.FARMER, 10)
                && Math.random() < plugin.rpgConfig().jobDouble("farmer", "rare-chance", 0.03)) {
            grantRare(player, block, cropType);
        }
    }

    private void grantRare(Player player, Block block, Material cropType) {
        double coinChance = plugin.rpgConfig().jobDouble("farmer", "rare-coin-chance", 0.30);
        if (Math.random() < coinChance) {
            int granted = plugin.jobService().grantJobCoins(player, 1);
            if (granted > 0) {
                Msg.send(player, plugin, "job-rare-found", Map.of("item", "출석 코인 주머니 +1"));
                JobFeedback.proc(plugin, player, "job-rare-found", Map.of("item", "출석 코인 주머니 +1"),
                        Sound.UI_TOAST_CHALLENGE_COMPLETE, 1.2f, block.getLocation().add(0.5, 0.5, 0.5));
                return;
            }
        }
        if (Math.random() < 0.5) {
            JobSupport.dropAt(block, new ItemStack(Material.GOLDEN_CARROT));
            Msg.send(player, plugin, "job-rare-found", Map.of("item", "황금 당근"));
            JobFeedback.proc(plugin, player, "job-rare-found", Map.of("item", "황금 당근"),
                    Sound.UI_TOAST_CHALLENGE_COMPLETE, 1.2f, block.getLocation().add(0.5, 0.5, 0.5));
            return;
        }
        Material seed = seedFor(cropType);
        Material bonusSeed = seed == null ? Material.WHEAT_SEEDS : seed;
        ItemStack bonus = new ItemStack(bonusSeed, 2);
        JobSupport.dropAt(block, bonus);
        String name = JobFeedback.itemName(bonusSeed) + " ×2";
        Msg.send(player, plugin, "job-rare-found", Map.of("item", name));
        JobFeedback.proc(plugin, player, "job-rare-found", Map.of("item", name),
                Sound.UI_TOAST_CHALLENGE_COMPLETE, 1.2f, block.getLocation().add(0.5, 0.5, 0.5));
    }
}
