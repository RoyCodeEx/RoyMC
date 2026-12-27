package com.roy.royrpg.quest;

import com.roy.roycore.RoyCorePlugin;
import com.roy.royrpg.RoyRPGPlugin;
import com.roy.royrpg.db.RoyRpgDatabase;
import com.roy.royrpg.protection.WorldGuard;
import com.roy.royrpg.util.Msg;
import com.roy.royrpg.wave.WaveItemFactory;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.UUID;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;

/**
 * 0.5.0 개인 일일 퀘스트 서비스.
 *
 * <ul>
 *   <li>하루 2개: 슬롯 1 = 사냥(HUNT) 고정, 슬롯 2 = 채집(MINING/LUMBER/FISHING) 또는 농사(FARMING) 중 1개 랜덤.</li>
 *   <li>날짜 경계는 <b>05:00 KST</b> — {@code (KST 현재 시각 - 5시간)}의 날짜가 {@code quest_day}입니다.
 *       서버가 5시에 꺼져 있어도 <b>경계가 지난 첫 접근 때 생성·저장</b>하므로 누락이 없습니다.</li>
 *   <li>결정적 시드({@code Objects.hash(uuid, questDay)})로 생성해 같은 날 재접속해도 같은 2개가 유지됩니다.</li>
 *   <li>전날 미완료 퀘스트는 유지하지 않고 무조건 새 2개로 재생성됩니다(행은 날짜별로 남음).</li>
 *   <li>목표 달성 시 <b>자동 지급하지 않음</b> — "완료 가능" 상태 + 액션바/효과음 알림만 보내고,
 *       등록된 마을 게시판 독서대에서 클릭해 {@link #claim(Player, int)}로 출석 코인을 받습니다.</li>
 *   <li>진행도는 인메모리 캐시 + dirty 플래그로 모았다가 완료·수령·퇴장·주기 flush 때 DB에 씁니다.</li>
 * </ul>
 */
public final class QuestService {
    public static final ZoneId KST = ZoneId.of("Asia/Seoul");
    public static final int SLOT_HUNT = 1;
    public static final int SLOT_RANDOM = 2;
    public static final String COIN_SOURCE = "royrpg:quest";

    /** 보상 수령 결과. */
    public enum ClaimResult {
        CLAIMED,
        ALREADY_CLAIMED,
        NOT_COMPLETE,
        NOT_FOUND,
        DISABLED,
        ERROR
    }

    private static final class PlayerState {
        final String questDay;
        final Map<Integer, DailyQuest> quests = new HashMap<>();
        boolean dirty;

        PlayerState(String questDay) {
            this.questDay = questDay;
        }
    }

    private final RoyRPGPlugin plugin;
    private final Map<UUID, PlayerState> cache = new HashMap<>();

    public QuestService(RoyRPGPlugin plugin) {
        this.plugin = plugin;
    }

    // ------------------------------------------------------------------
    // 05:00 KST 날짜 경계
    // ------------------------------------------------------------------

    /** (KST 시각 - resetHour시간)의 날짜 키(YYYY-MM-DD). */
    public static String questDayKey(long epochMillis, int resetHour) {
        return Instant.ofEpochMilli(epochMillis).atZone(KST).minusHours(resetHour).toLocalDate().toString();
    }

    /** 05:00 KST 경계 기준 날짜 키. */
    public static String questDayKey(long epochMillis) {
        return questDayKey(epochMillis, 5);
    }

    /** 현재 시각 기준 오늘의 퀘스트 날짜 키(설정된 reset-hour, 기본 5시). */
    public String currentQuestDay() {
        return questDayKey(System.currentTimeMillis(), plugin.rpgConfig().questResetHour());
    }

    // ------------------------------------------------------------------
    // Load / generate / save
    // ------------------------------------------------------------------

    /** 접속 시 호출: 오늘의 퀘스트를 불러오거나(없으면 날짜 시드로 생성해 저장) 캐시에 올립니다. */
    public void load(Player player) {
        if (player == null) {
            return;
        }
        ensure(player);
    }

    /** 퇴장 시 호출: dirty 진행도를 저장하고 캐시에서 내립니다. */
    public void unload(Player player) {
        if (player == null) {
            return;
        }
        flush(player.getUniqueId());
        cache.remove(player.getUniqueId());
    }

    /** 오늘의 퀘스트 2개(슬롯 1, 2 순서). 접근 시 날짜 경계가 지났으면 자동으로 새로 생성합니다. */
    public List<DailyQuest> quests(Player player) {
        if (player == null) {
            return List.of();
        }
        PlayerState state = ensure(player);
        List<DailyQuest> list = new ArrayList<>(2);
        DailyQuest first = state.quests.get(SLOT_HUNT);
        DailyQuest second = state.quests.get(SLOT_RANDOM);
        if (first != null) {
            list.add(first);
        }
        if (second != null) {
            list.add(second);
        }
        return list;
    }

    /** 특정 슬롯의 퀘스트(없으면 null). */
    public DailyQuest quest(Player player, int slot) {
        if (player == null) {
            return null;
        }
        return ensure(player).quests.get(slot);
    }

    /** 오늘의 퀘스트 날짜 키(플레이어 캐시 기준). */
    public String questDayOf(Player player) {
        if (player == null) {
            return null;
        }
        return ensure(player).questDay;
    }

    private PlayerState ensure(Player player) {
        UUID uuid = player.getUniqueId();
        String day = currentQuestDay();
        PlayerState state = cache.get(uuid);
        if (state != null && state.questDay.equals(day)) {
            return state;
        }
        if (state != null) {
            // 날짜 경계가 지났습니다 — 이전 날 dirty 진행도부터 저장하고 새 날로 교체합니다.
            flush(uuid);
        }
        PlayerState fresh = new PlayerState(day);
        List<RoyRpgDatabase.DailyQuestRow> rows = plugin.database().loadDailyQuests(uuid, day);
        for (RoyRpgDatabase.DailyQuestRow row : rows) {
            QuestType type = QuestType.fromId(row.questType());
            if (type == null) {
                continue;
            }
            if (row.slot() != SLOT_HUNT && row.slot() != SLOT_RANDOM) {
                continue;
            }
            fresh.quests.put(row.slot(), new DailyQuest(
                    row.slot(), type, row.targetId(), row.targetName(),
                    row.goal(), row.reward(), row.progress(), row.claimed(), row.hornGranted()));
        }
        // 슬롯 1/2 중 빠진 것이 있으면(첫 접근 · 부분 데이터) 결정적 시드로 생성해 저장합니다.
        // 시드는 슬롯별이 아니라 (uuid, questDay) 하나만 쓰므로 같은 날 재접속해도 같은 2개가 나옵니다.
        if (!fresh.quests.containsKey(SLOT_HUNT) || !fresh.quests.containsKey(SLOT_RANDOM)) {
            int seed = Objects.hash(uuid, day);
            Random rng = new Random(seed);
            // 생성 순서를 고정해야 같은 시드에서 같은 결과가 나옵니다: 슬롯 2 종류 선택 → 슬롯 1 → 슬롯 2
            // 0.8.0: include-wave-quest(기본 true)면 슬롯 2 후보에 WAVE_CLEAR(웨이브 돌파) 포함 (5종 중 1종)
            List<QuestType> slot2Pool = new ArrayList<>(QuestType.SLOT2_POOL);
            if (plugin.rpgConfig().waveQuestEnabled()) {
                slot2Pool.add(QuestType.WAVE_CLEAR);
            }
            QuestType normalSlot2 = slot2Pool.get(rng.nextInt(slot2Pool.size()));
            // 0.7.0: elite-bounty-chance(기본 0.40) 확률로 슬롯 2에 ELITE_HUNT(정예 토벌 · 목표 1 · 보상 5~7코인) 포함
            double eliteRoll = rng.nextDouble();
            boolean elitePick = plugin.rpgConfig().specialEnabled() && plugin.rpgConfig().bountyEnabled()
                    && eliteRoll < plugin.rpgConfig().eliteBountyChance();
            QuestType slot2Type = elitePick ? QuestType.ELITE_HUNT : normalSlot2;
            DailyQuest hunt = roll(rng, SLOT_HUNT, QuestType.HUNT);
            DailyQuest random = roll(rng, SLOT_RANDOM, slot2Type);
            if (!fresh.quests.containsKey(SLOT_HUNT)) {
                fresh.quests.put(SLOT_HUNT, hunt);
                save(uuid, day, hunt);
            }
            if (!fresh.quests.containsKey(SLOT_RANDOM)) {
                fresh.quests.put(SLOT_RANDOM, random);
                save(uuid, day, random);
            }
        }
        cache.put(uuid, fresh);
        // 0.8.0: WAVE_CLEAR 퀘스트가 있으면 도전장의 뿔피리 1개를 자동 지급 (DB horn_granted 플래그로 중복 지급 방지)
        ensureWaveQuestHorn(player, day, fresh);
        return fresh;
    }

    /**
     * 0.8.0: 오늘의 슬롯 2 퀘스트가 WAVE_CLEAR이고 아직 뿔피리를 안 줬으면
     * 1회만 지급합니다. 인벤토리가 가득 차면 발밑에 떨어뜨립니다.
     */
    private void ensureWaveQuestHorn(Player player, String day, PlayerState state) {
        DailyQuest quest = state.quests.get(SLOT_RANDOM);
        if (quest == null || quest.type() != QuestType.WAVE_CLEAR || quest.hornGranted()) {
            return;
        }
        UUID uuid = player.getUniqueId();
        // DB에서 0 → 1 조건부 갱신이 성공한 때만 지급합니다 (중복 지급 방지)
        if (!plugin.database().markDailyQuestHornGranted(uuid, day, SLOT_RANDOM)) {
            quest.setHornGranted(true);
            return;
        }
        try {
            int dropped = WaveItemFactory.give(plugin, player, 1);
            quest.setHornGranted(true);
            Msg.send(player, plugin, "wave-quest-horn-granted", Map.of());
            if (dropped > 0) {
                Msg.send(player, plugin, "wave-horn-full-drop", Map.of());
            }
        } catch (RuntimeException ex) {
            // 지급 실패 시 플래그를 되돌려 다음 접근에 다시 시도합니다.
            quest.setHornGranted(false);
            plugin.database().unmarkDailyQuestHornGranted(uuid, day, SLOT_RANDOM);
            plugin.getLogger().log(java.util.logging.Level.WARNING, "웨이브 퀘스트용 뿔피리 지급 실패: " + uuid, ex);
        }
    }

    private DailyQuest roll(Random rng, int slot, QuestType type) {
        String key = type.configKey();
        int minGoal = Math.max(1, plugin.rpgConfig().questInt(key, "min-goal", 10));
        int maxGoal = Math.max(minGoal, plugin.rpgConfig().questInt(key, "max-goal", minGoal));
        int minReward = Math.max(1, plugin.rpgConfig().questInt(key, "min-reward", 3));
        int maxReward = Math.max(minReward, plugin.rpgConfig().questInt(key, "max-reward", minReward));
        int goal = minGoal + (maxGoal > minGoal ? rng.nextInt(maxGoal - minGoal + 1) : 0);
        int reward = minReward + (maxReward > minReward ? rng.nextInt(maxReward - minReward + 1) : 0);
        String targetName = plugin.rpgConfig().questString(key, "target-name", type.defaultTargetName());
        return new DailyQuest(slot, type, type.targetId(), targetName, goal, reward, 0, false, false);
    }

    private void save(UUID uuid, String day, DailyQuest quest) {
        plugin.database().saveDailyQuest(uuid, day, new RoyRpgDatabase.DailyQuestRow(
                quest.slot(), quest.type().id(), quest.targetId(), quest.targetName(),
                quest.goal(), quest.progress(), quest.reward(), quest.claimed(), quest.hornGranted()));
    }

    /** 짧은 주기(30초) 또는 퇴장 시 호출: dirty 진행도를 DB에 씁니다. */
    public void flush(UUID uuid) {
        if (uuid == null) {
            return;
        }
        PlayerState state = cache.get(uuid);
        if (state == null || !state.dirty) {
            return;
        }
        for (DailyQuest quest : state.quests.values()) {
            plugin.database().updateDailyQuestProgress(uuid, state.questDay, quest.slot(), quest.progress());
        }
        state.dirty = false;
    }

    public void flushAll() {
        for (UUID uuid : new ArrayList<>(cache.keySet())) {
            flush(uuid);
        }
    }

    /** 관리자 초기화(/royrpg reset full 등): 퀘스트 기록을 지우고 캐시를 비워 즉시 새 2개를 재생성하게 합니다. */
    public void resetPlayer(UUID playerId) {
        if (playerId == null) {
            return;
        }
        cache.remove(playerId);
        plugin.database().deleteDailyQuests(playerId);
        plugin.database().deleteWaveCoins(playerId);
    }

    // ------------------------------------------------------------------
    // 진행 집계 훅
    // ------------------------------------------------------------------

    /** 사냥 퀘스트: Frontier 월드에서 적대 몹 처치 시 호출. */
    public void onHuntKill(Player killer, LivingEntity entity) {
        if (killer == null || entity == null) {
            return;
        }
        if (!canCountInWorld(killer, QuestType.HUNT)) {
            return;
        }
        if (!(entity instanceof Enemy)) {
            return;
        }
        if (!huntMobs().contains(entity.getType())) {
            return;
        }
        DailyQuest quest = activeQuest(killer, SLOT_HUNT);
        if (quest != null && quest.type() == QuestType.HUNT) {
            advance(killer, quest, 1);
        }
    }

    /**
     * 0.7.0 정예 토벌(ELITE_HUNT): Frontier 월드에서 정예(ELITE) 처치 시 호출.
     * 현상수배 전용 소환 정예(PDC roymc:bounty_owner)와 야생 자연 스폰 정예(ELITE) 둘 다 +1로 집계합니다.
     * 파티 공유는 PartyService.handleMobKill이 share-hunt-quest 설정에 따라 파티원에게 이 메서드를 호출합니다.
     */
    public void onEliteKill(Player player, LivingEntity entity) {
        if (player == null || entity == null) {
            return;
        }
        if (!canCountInWorld(player, QuestType.ELITE_HUNT)) {
            return;
        }
        if (com.roy.royrpg.special.SpecialMobFactory.tierOf(entity)
                != com.roy.royrpg.special.SpecialTier.ELITE) {
            return;
        }
        DailyQuest quest = activeQuest(player, SLOT_RANDOM);
        if (quest != null && quest.type() == QuestType.ELITE_HUNT) {
            advance(player, quest, 1, false);
        }
    }

    /** 광석 채집(MINING): Frontier 월드 · 자연 광석(설치 블록 제외)만. 호출부에서 placed 여부를 거른 뒤 호출. */
    public void onMining(Player player, Block block) {
        if (player == null || block == null) {
            return;
        }
        if (!canCountInWorld(player, QuestType.MINING)) {
            return;
        }
        if (!mineOres().contains(block.getType())) {
            return;
        }
        DailyQuest quest = activeQuest(player, SLOT_RANDOM);
        if (quest != null && quest.type() == QuestType.MINING) {
            advance(player, quest, 1);
        }
    }

    /** 벌목(LUMBER): Frontier 월드 · 자연 원목(설치 블록 제외)만. 호출부에서 placed 여부를 거른 뒤 호출. */
    public void onLumber(Player player, Block block) {
        if (player == null || block == null) {
            return;
        }
        if (!canCountInWorld(player, QuestType.LUMBER)) {
            return;
        }
        DailyQuest quest = activeQuest(player, SLOT_RANDOM);
        if (quest != null && quest.type() == QuestType.LUMBER) {
            advance(player, quest, 1);
        }
    }

    /** 낚시(FISHING): Frontier 월드에서 물고기를 낚았을 때(CAUGHT_FISH) 호출. */
    public void onFishing(Player player) {
        if (player == null) {
            return;
        }
        if (!canCountInWorld(player, QuestType.FISHING)) {
            return;
        }
        DailyQuest quest = activeQuest(player, SLOT_RANDOM);
        if (quest != null && quest.type() == QuestType.FISHING) {
            advance(player, quest, 1);
        }
    }

    /** 농사(FARMING): 분리 월드 제외 전 허용 월드 · 다 자란 작물(설치 악용 제외)만. 호출부에서 검증 후 호출. */
    public void onFarming(Player player, Block block) {
        if (player == null || block == null) {
            return;
        }
        if (!canCountInWorld(player, QuestType.FARMING)) {
            return;
        }
        DailyQuest quest = activeQuest(player, SLOT_RANDOM);
        if (quest != null && quest.type() == QuestType.FARMING) {
            advance(player, quest, 1);
        }
    }

    /**
     * 0.8.0 웨이브 돌파(WAVE_CLEAR): Frontier Wave를 클리어하면 호출.
     * 슬롯 2 진행 중인 WAVE_CLEAR 퀘스트가 있으면 진행도 +1 (목표 1이면 즉시 완료 가능 상태 — 보상은 게시판에서 수령).
     */
    public void onWaveCleared(Player player, int clearedWaves) {
        if (player == null || clearedWaves <= 0) {
            return;
        }
        if (!canCountInWorld(player, QuestType.WAVE_CLEAR)) {
            return;
        }
        DailyQuest quest = activeQuest(player, SLOT_RANDOM);
        if (quest != null && quest.type() == QuestType.WAVE_CLEAR) {
            advance(player, quest, 1, false);
        }
    }

    /** 이 월드·퀘스트 종류의 집계가 허용되는지 (분리 월드 차단 + 퀘스트별 월드 정책). */
    public boolean canCountInWorld(Player player, QuestType type) {
        if (player == null || type == null || !plugin.rpgConfig().questsEnabled()) {
            return false;
        }
        if (type == QuestType.WAVE_CLEAR && !plugin.rpgConfig().waveEnabled()) {
            return false;
        }
        RoyCorePlugin core = RoyCorePlugin.instanceOrNull();
        if (core == null) {
            return false;
        }
        if (WorldGuard.isDisabled(plugin, player)) {
            return false;
        }
        if (type.frontierOnly()) {
            return core.isFrontierWorld(player.getWorld());
        }
        // FARMING: 분리 월드가 아니면 어디서나 인정 (Homestead · Frontier · 그 외 허용 월드)
        return !core.isDisabledWorld(player.getWorld());
    }

    private DailyQuest activeQuest(Player player, int slot) {
        PlayerState state = ensure(player);
        DailyQuest quest = state.quests.get(slot);
        if (quest == null || quest.claimed() || quest.completed()) {
            return null;
        }
        return quest;
    }

    /**
     * 0.6.0: 파티 채집/농사 퀘스트 진행 공유(party.share-gather-quest: true일 때만 PartyService가 호출).
     * 원본 플레이어의 블록이 이미 검증되었으므로 월드·종류만 맞으면 같은 양(+amount)을 올립니다.
     */
    public void shareGather(Player member, QuestType type, int amount) {
        if (member == null || type == null || amount <= 0) {
            return;
        }
        if (!canCountInWorld(member, type)) {
            return;
        }
        DailyQuest quest = activeQuest(member, SLOT_RANDOM);
        if (quest != null && quest.type() == type) {
            advance(member, quest, amount, false);
        }
    }

    private void advance(Player player, DailyQuest quest, int amount) {
        advance(player, quest, amount, true);
    }

    private void advance(Player player, DailyQuest quest, int amount, boolean share) {
        if (amount <= 0) {
            return;
        }
        PlayerState state = cache.get(player.getUniqueId());
        if (state == null) {
            return;
        }
        int before = quest.progress();
        if (before >= quest.goal()) {
            return;
        }
        quest.setProgress(before + amount);
        state.dirty = true;
        boolean justCompleted = before < quest.goal() && quest.completed();
        if (justCompleted) {
            // 목표 달성 순간: 진행도를 바로 저장(완료 상태 유실 방지) — 보상은 자동 지급하지 않습니다.
            flush(player.getUniqueId());
            notifyCompleted(player);
            // 0.7.0: 정예 토벌 달성 순간 해당 플레이어의 🧭 토벌 나침반 자동 회수 + 잔여 타깃 정리
            if (quest.type() == QuestType.ELITE_HUNT && plugin.bountyService() != null) {
                plugin.bountyService().onEliteHuntCompleted(player);
            }
        }
        // 0.6.0: 채집/농사 진행 공유(party.share-gather-quest: true일 때만, 기본 false).
        if (share && quest.type() != QuestType.HUNT && plugin.partyService() != null) {
            plugin.partyService().shareGatherProgress(player, quest.type(), amount);
        }
    }

    private void notifyCompleted(Player player) {
        Msg.actionBar(player, plugin, "quest-complete-notify", Map.of());
        player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.9F, 1.2F);
    }

    // ------------------------------------------------------------------
    // 보상 수령 (등록된 마을 게시판 독서대 GUI에서만 호출)
    // ------------------------------------------------------------------

    /**
     * 완료한 퀘스트의 보상을 수령합니다 — RoyCore 출석 코인 지급 + claimed=1 저장.
     * 이미 수령했거나 미완료면 지급하지 않고 해당 결과를 돌려줍니다(중복 수령 절대 차단).
     */
    public ClaimResult claim(Player player, int slot) {
        if (player == null) {
            return ClaimResult.NOT_FOUND;
        }
        if (!plugin.rpgConfig().questsEnabled()) {
            return ClaimResult.DISABLED;
        }
        PlayerState state = ensure(player);
        DailyQuest quest = state.quests.get(slot);
        if (quest == null) {
            return ClaimResult.NOT_FOUND;
        }
        if (quest.claimed()) {
            Msg.send(player, plugin, "quest-already-claimed", Map.of());
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 1.0F, 0.8F);
            return ClaimResult.ALREADY_CLAIMED;
        }
        if (!quest.completed()) {
            Msg.send(player, plugin, "quest-not-complete", Map.of(
                    "progress", String.valueOf(quest.progress()),
                    "goal", String.valueOf(quest.goal())));
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 1.0F, 0.8F);
            return ClaimResult.NOT_COMPLETE;
        }
        RoyCorePlugin core = RoyCorePlugin.instanceOrNull();
        if (core == null || core.getAttendanceService() == null) {
            return ClaimResult.ERROR;
        }
        // DB에서 먼저 claimed=0 → 1 조건부 갱신(원자적 1행 갱신). 실패하면 지급하지 않습니다.
        boolean marked = plugin.database().markDailyQuestClaimed(player.getUniqueId(), state.questDay, slot);
        if (!marked) {
            Msg.send(player, plugin, "quest-already-claimed", Map.of());
            return ClaimResult.ALREADY_CLAIMED;
        }
        quest.setClaimed(true);
        // 완료 시점 이후에 쌓인 다른 슬롯의 dirty 진행도도 함께 저장해 두어야 합니다.
        flush(player.getUniqueId());
        boolean paid = core.getAttendanceService().addCoins(
                player.getUniqueId(), player.getName(), quest.reward(), COIN_SOURCE);
        if (!paid) {
            // 지급 실패 시 DB·메모리 모두 되돌립니다.
            quest.setClaimed(false);
            plugin.database().unmarkDailyQuestClaimed(player.getUniqueId(), state.questDay, slot);
            return ClaimResult.ERROR;
        }
        long balance = core.getBalance(player.getUniqueId());
        Msg.send(player, plugin, "quest-claimed", Map.of(
                "quest", quest.type().displayName(),
                "reward", String.valueOf(quest.reward()),
                "balance", String.valueOf(balance)));
        Msg.actionBar(player, plugin, "quest-claimed-actionbar", Map.of(
                "reward", String.valueOf(quest.reward()),
                "balance", String.valueOf(balance)));
        player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.9F, 1.25F);
        return ClaimResult.CLAIMED;
    }

    // ------------------------------------------------------------------
    // Config target sets
    // ------------------------------------------------------------------

    private EnumSet<Material> mineOres() {
        EnumSet<Material> set = EnumSet.noneOf(Material.class);
        List<String> configured = plugin.rpgConfig().questStringList(QuestType.MINING.configKey(), "materials");
        List<String> names = configured.isEmpty() ? DEFAULT_ORES : configured;
        for (String name : names) {
            Material material = Material.matchMaterial(name.trim());
            if (material != null) {
                set.add(material);
            }
        }
        return set;
    }

    private EnumSet<org.bukkit.entity.EntityType> huntMobs() {
        EnumSet<org.bukkit.entity.EntityType> set = EnumSet.noneOf(org.bukkit.entity.EntityType.class);
        List<String> configured = plugin.rpgConfig().questStringList(QuestType.HUNT.configKey(), "mobs");
        List<String> names = configured.isEmpty() ? DEFAULT_HUNT_MOBS : configured;
        for (String name : names) {
            try {
                set.add(org.bukkit.entity.EntityType.valueOf(name.trim().toUpperCase(java.util.Locale.ROOT)));
            } catch (IllegalArgumentException ignored) {
                // 알 수 없는 몹 이름은 무시합니다.
            }
        }
        return set;
    }

    private static final List<String> DEFAULT_HUNT_MOBS = List.of(
            "ZOMBIE", "SKELETON", "CREEPER", "SPIDER", "HUSK", "STRAY", "DROWNED", "BOGGED", "ZOMBIFIED_PIGLIN", "WITCH");

    private static final List<String> DEFAULT_ORES = List.of(
            "COAL_ORE", "DEEPSLATE_COAL_ORE", "COPPER_ORE", "DEEPSLATE_COPPER_ORE",
            "IRON_ORE", "DEEPSLATE_IRON_ORE", "GOLD_ORE", "DEEPSLATE_GOLD_ORE",
            "REDSTONE_ORE", "DEEPSLATE_REDSTONE_ORE", "LAPIS_ORE", "DEEPSLATE_LAPIS_ORE",
            "DIAMOND_ORE", "DEEPSLATE_DIAMOND_ORE", "EMERALD_ORE", "DEEPSLATE_EMERALD_ORE",
            "NETHER_QUARTZ_ORE", "NETHER_GOLD_ORE", "ANCIENT_DEBRIS");

    /** 테스트/디버그용: 설정된 사냥 대상 몹 집합. */
    public EnumSet<org.bukkit.entity.EntityType> huntTargets() {
        return huntMobs();
    }

    /** 테스트/디버그용: 설정된 광석 집합. */
    public EnumSet<Material> miningTargets() {
        return mineOres();
    }
}
