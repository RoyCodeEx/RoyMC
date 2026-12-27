package com.roy.royrpg.job;

import com.roy.roycore.RoyCorePlugin;
import com.roy.royrpg.RoyRPGPlugin;
import com.roy.royrpg.db.RoyRpgDatabase;
import com.roy.royrpg.hud.LevelUpEffects;
import com.roy.royrpg.util.Msg;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.entity.Player;

/** 보조직업 4종의 활성/전환, 레벨·XP, 마스터리 이원화, 일일 코인 캡을 관리합니다. */
public final class JobService {
    public static final ZoneId KST = ZoneId.of("Asia/Seoul");

    public static final class JobProgress {
        public int level = 1;
        public int xp = 0;
        public boolean mastered = false;
    }

    public static final class PlayerJobs {
        final EnumMap<JobType, JobProgress> progress = new EnumMap<>(JobType.class);
        JobType activeJob;
        long lastSwitchAt;
        long lastCombatAt;
    }

    private final RoyRPGPlugin plugin;
    private final Map<UUID, PlayerJobs> cache = new HashMap<>();

    public JobService(RoyRPGPlugin plugin) {
        this.plugin = plugin;
    }

    // ------------------------------------------------------------------
    // Load / save
    // ------------------------------------------------------------------

    public void load(Player player) {
        PlayerJobs data = new PlayerJobs();
        for (JobType job : JobType.values()) {
            data.progress.put(job, new JobProgress());
        }
        for (RoyRpgDatabase.JobRow row : plugin.database().loadJobRows(player.getUniqueId())) {
            JobType job = JobType.fromId(row.job());
            if (job == null) {
                continue;
            }
            JobProgress progress = data.progress.get(job);
            progress.level = Math.max(1, Math.min(plugin.rpgConfig().jobMaxLevel(), row.level()));
            progress.xp = Math.max(0, row.xp());
            progress.mastered = row.mastered();
        }
        RoyRpgDatabase.PlayerJobRow activeRow = plugin.database().loadPlayerJob(player.getUniqueId());
        if (activeRow != null) {
            data.activeJob = JobType.fromId(activeRow.activeJob());
            data.lastSwitchAt = activeRow.lastSwitchAt();
        }
        cache.put(player.getUniqueId(), data);
    }

    public void unload(Player player) {
        saveAll(player.getUniqueId());
        cache.remove(player.getUniqueId());
    }

    private void saveAll(UUID playerId) {
        PlayerJobs data = cache.get(playerId);
        if (data == null) {
            return;
        }
        for (Map.Entry<JobType, JobProgress> entry : data.progress.entrySet()) {
            JobProgress progress = entry.getValue();
            plugin.database().saveJob(playerId, entry.getKey().id(), progress.level, progress.xp, progress.mastered);
        }
        plugin.database().savePlayerJob(playerId, data.activeJob == null ? null : data.activeJob.id(), data.lastSwitchAt);
    }

    public void saveAll() {
        for (UUID id : new java.util.ArrayList<>(cache.keySet())) {
            saveAll(id);
        }
    }

    private PlayerJobs data(UUID playerId) {
        return cache.get(playerId);
    }

    public JobProgress progress(UUID playerId, JobType job) {
        PlayerJobs data = data(playerId);
        if (data == null) {
            return new JobProgress();
        }
        return data.progress.get(job);
    }

    public JobType activeJob(UUID playerId) {
        PlayerJobs data = data(playerId);
        return data == null ? null : data.activeJob;
    }

    /** 0.4.0: 이 플레이어의 보조직업 캐시가 메모리에 있는지 (온라인 접속 시 load). */
    public boolean hasData(UUID playerId) {
        return playerId != null && cache.containsKey(playerId);
    }

    public int level(UUID playerId, JobType job) {
        return progress(playerId, job).level;
    }

    public boolean isMastered(UUID playerId, JobType job) {
        return progress(playerId, job).mastered;
    }

    public boolean isActive(UUID playerId, JobType job) {
        return activeJob(playerId) == job;
    }

    /** 생산·범위 액티브: 현재 활성 직업이고 해당 레벨 이상일 때만 적용. */
    public boolean activeAt(Player player, JobType job, int levelRequired) {
        return player != null && isActive(player.getUniqueId(), job) && level(player.getUniqueId(), job) >= levelRequired;
    }

    /** 편의 패시브: Lv.10 마스터 후 영구 유지, 그 전에는 활성 직업이고 레벨 이상일 때만. */
    public boolean passiveUnlocked(Player player, JobType job, int levelRequired) {
        if (player == null) {
            return false;
        }
        JobProgress progress = progress(player.getUniqueId(), job);
        if (progress.mastered) {
            return true;
        }
        return isActive(player.getUniqueId(), job) && progress.level >= levelRequired;
    }

    // ------------------------------------------------------------------
    // XP
    // ------------------------------------------------------------------

    public void addXp(Player player, JobType job, int amount) {
        if (player == null || job == null || amount <= 0) {
            return;
        }
        // 0.5.0: 분리 월드(Arcade·Atelier 등 worlds.disabled)에서는 보조직업 XP를 주지 않습니다.
        if (com.roy.royrpg.protection.WorldGuard.isDisabled(plugin, player)) {
            return;
        }
        PlayerJobs data = data(player.getUniqueId());
        if (data == null || data.activeJob != job) {
            return;
        }
        JobProgress progress = data.progress.get(job);
        if (progress.mastered) {
            return;
        }
        progress.xp += amount;
        boolean leveled = false;
        boolean masteredNow = false;
        int maxLevel = plugin.rpgConfig().jobMaxLevel();
        while (!progress.mastered) {
            int need = plugin.rpgConfig().jobXpToNext(progress.level);
            if (need <= 0) {
                progress.level = maxLevel;
                progress.mastered = true;
                progress.xp = 0;
                masteredNow = true;
                break;
            }
            if (progress.xp < need) {
                break;
            }
            progress.xp -= need;
            progress.level++;
            leveled = true;
            if (progress.level >= maxLevel) {
                progress.level = maxLevel;
                progress.mastered = true;
                progress.xp = 0;
                masteredNow = true;
                break;
            }
        }
        plugin.database().saveJob(player.getUniqueId(), job.id(), progress.level, progress.xp, progress.mastered);
        if (masteredNow) {
            Msg.send(player, plugin, "job-mastered", Map.of("job", job.displayName()));
            LevelUpEffects.jobLevelUp(plugin, player, job.displayName(), progress.level, "", true);
        } else if (leveled) {
            String unlock = unlockDescription(job, progress.level);
            Msg.send(player, plugin, "job-level-up", Map.of(
                    "job", job.displayName(),
                    "level", String.valueOf(progress.level),
                    "unlock", unlock));
            LevelUpEffects.jobLevelUp(plugin, player, job.displayName(), progress.level, unlock, false);
        }
        // 0.4.0: XP 획득 보스바 (⛏ 광부 Lv.4 · 62% (+12 XP)) — duration-ticks 뒤 자동 숨김
        if (plugin.xpBossBar() != null) {
            int need = plugin.rpgConfig().jobXpToNext(progress.level);
            double ratio = progress.mastered || need <= 0 ? 1.0 : Math.min(1.0, progress.xp / (double) need);
            plugin.xpBossBar().showJobXp(player, job, progress.level, ratio, amount);
        }
    }

    public static String unlockDescription(JobType job, int level) {
        return switch (job) {
            case LUMBERJACK -> switch (level) {
                case 3 -> "원목 드롭 소폭 보너스";
                case 5 -> "Chop Tree 해금 (Shift+도끼)";
                case 8 -> "자동 묘목 심기 (편의 패시브)";
                case 10 -> "2×2 거대 나무 확장 + 사과·막대기 보너스";
                default -> "";
            };
            case MINER -> switch (level) {
                case 3 -> "석탄·구리·철 채굴 속도↑ + 추가 XP";
                case 5 -> "광맥 연쇄 채굴 해금 (Shift+곡괭이)";
                case 8 -> "행운 시너지 (추가 드롭 1개 캡)";
                case 10 -> "탐지 펄스 (편의 패시브, Shift+우클릭)";
                default -> "";
            };
            case EXCAVATOR -> switch (level) {
                case 3 -> "흙·모래·자갈 채굴 속도↑";
                case 5 -> "보물 발굴";
                case 8 -> "3×3 범위 파기 해금 (Shift+삽)";
                case 10 -> "희귀 고고학·장식 테이블";
                default -> "";
            };
            case FISHER -> switch (level) {
                case 3 -> "입질 단축 (편의 패시브)";
                case 5 -> "이중 입질";
                case 8 -> "보물 확률↑";
                case 10 -> "희귀 어획";
                default -> "";
            };
            case FARMER -> switch (level) {
                case 3 -> "수확량 보너스 (다 자란 작물 +1 확률)";
                case 5 -> "자동 다시 심기 (수확 시 씨앗 1개로 즉시 재파종)";
                case 8 -> "3×3 넓은 범위 수확 (Shift+괭이)";
                case 10 -> "희귀 수확 보너스";
                default -> "";
            };
        };
    }

    // ------------------------------------------------------------------
    // Active job switching
    // ------------------------------------------------------------------

    public boolean chooseOrSwitch(Player player, JobType job) {
        PlayerJobs data = data(player.getUniqueId());
        if (data == null) {
            return false;
        }
        if (data.activeJob == job) {
            Msg.send(player, plugin, "job-same", Map.of("job", job.displayName()));
            return false;
        }
        if (data.activeJob == null) {
            // 첫 선택은 조건 없이 무료
            data.activeJob = job;
            data.lastSwitchAt = System.currentTimeMillis();
            saveAll(player.getUniqueId());
            Msg.send(player, plugin, "job-selected", Map.of("job", job.displayName()));
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.9f, 1.4f);
            return true;
        }
        long now = System.currentTimeMillis();
        double lockSeconds = plugin.rpgConfig().jobSwitchCombatLockSeconds();
        long sinceCombat = now - data.lastCombatAt;
        if (data.lastCombatAt > 0 && sinceCombat < lockSeconds * 1000.0) {
            long remain = (long) Math.ceil((lockSeconds * 1000.0 - sinceCombat) / 1000.0);
            Msg.send(player, plugin, "job-combat-blocked", Map.of("seconds", String.valueOf(remain)));
            return false;
        }
        double cooldownMinutes = plugin.rpgConfig().jobSwitchCooldownMinutes();
        long cooldownMillis = (long) (cooldownMinutes * 60_000.0);
        long sinceSwitch = now - data.lastSwitchAt;
        if (data.lastSwitchAt > 0 && sinceSwitch < cooldownMillis) {
            long remainSeconds = (long) Math.ceil((cooldownMillis - sinceSwitch) / 1000.0);
            Msg.send(player, plugin, "job-cooldown", Map.of(
                    "minutes", String.valueOf(remainSeconds / 60),
                    "seconds", String.valueOf(remainSeconds % 60)));
            return false;
        }
        data.activeJob = job;
        data.lastSwitchAt = now;
        saveAll(player.getUniqueId());
        Msg.send(player, plugin, "job-switched", Map.of("job", job.displayName(), "minutes", String.valueOf((int) cooldownMinutes)));
        player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.9f, 1.4f);
        return true;
    }

    public void markCombat(Player player) {
        if (player == null) {
            return;
        }
        PlayerJobs data = data(player.getUniqueId());
        if (data != null) {
            data.lastCombatAt = System.currentTimeMillis();
        }
    }

    // ------------------------------------------------------------------
    // Daily coin cap (RoyCore 출석 코인 연동)
    // ------------------------------------------------------------------

    public static String today() {
        return LocalDate.now(KST).toString();
    }

    public int dailyCoinsUsed(UUID playerId) {
        return plugin.database().getDailyCoins(playerId, today());
    }

    public int grantJobCoins(Player player, int requested) {
        if (player == null || requested <= 0) {
            return 0;
        }
        // 0.5.0: 분리 월드에서는 보조직업 코인 보상을 주지 않습니다.
        if (com.roy.royrpg.protection.WorldGuard.isDisabled(plugin, player)) {
            return 0;
        }
        int cap = plugin.rpgConfig().jobDailyCoinCap();
        String day = today();
        int used = plugin.database().getDailyCoins(player.getUniqueId(), day);
        int remaining = Math.max(0, cap - used);
        int grant = Math.min(requested, remaining);
        if (grant <= 0) {
            Msg.actionBar(player, plugin, "job-coin-capped", Map.of("cap", String.valueOf(cap)));
            return 0;
        }
        RoyCorePlugin core = RoyCorePlugin.instanceOrNull();
        if (core == null || core.getAttendanceService() == null) {
            return 0;
        }
        boolean ok = core.getAttendanceService().addCoins(player.getUniqueId(), player.getName(), grant, "royrpg:job");
        if (!ok) {
            return 0;
        }
        plugin.database().setDailyCoins(player.getUniqueId(), day, used + grant);
        Msg.send(player, plugin, "job-coin-gained", Map.of(
                "coins", String.valueOf(grant),
                "used", String.valueOf(used + grant),
                "cap", String.valueOf(cap)));
        return grant;
    }

    // ------------------------------------------------------------------
    // Admin helpers
    // ------------------------------------------------------------------

    public void adminSetLevel(Player target, JobType job, int level) {
        PlayerJobs data = data(target.getUniqueId());
        if (data == null) {
            return;
        }
        JobProgress progress = data.progress.get(job);
        int maxLevel = plugin.rpgConfig().jobMaxLevel();
        progress.level = Math.max(1, Math.min(maxLevel, level));
        progress.xp = 0;
        progress.mastered = progress.level >= maxLevel;
        plugin.database().saveJob(target.getUniqueId(), job.id(), progress.level, progress.xp, progress.mastered);
    }

    public void adminReset(Player target) {
        if (target == null) {
            return;
        }
        resetJobs(target.getUniqueId());
    }

    // ------------------------------------------------------------------
    // 0.4.0 관리자 초기화 / 레벨 조정
    // ------------------------------------------------------------------

    /** 보조직업 전체 초기화: 모든 직업 Lv.1·XP 0·마스터 해제, 활성 직업/전환 쿨타임/전투락/일일 코인 캡 초기화. */
    public void resetJobs(UUID playerId) {
        if (playerId == null) {
            return;
        }
        PlayerJobs data = cache.get(playerId);
        if (data == null) {
            // 온라인 캐시가 없으면 DB 행을 지워 처음 접속한 상태와 같게 합니다.
            plugin.database().deleteJobRows(playerId);
            plugin.database().deletePlayerJob(playerId);
            plugin.database().deleteDailyCoins(playerId);
            return;
        }
        for (JobType job : JobType.values()) {
            JobProgress progress = data.progress.get(job);
            progress.level = 1;
            progress.xp = 0;
            progress.mastered = false;
            plugin.database().saveJob(playerId, job.id(), 1, 0, false);
        }
        data.activeJob = null;
        data.lastSwitchAt = 0;
        data.lastCombatAt = 0;
        saveAll(playerId);
        plugin.database().deleteDailyCoins(playerId);
    }

    /** 보조직업 레벨을 모든 직업에 delta만큼 더합니다 (최대 레벨에서 상한). */
    public void adminAddLevels(UUID playerId, int delta) {
        PlayerJobs data = cache.get(playerId);
        if (data == null) {
            return;
        }
        int maxLevel = plugin.rpgConfig().jobMaxLevel();
        for (JobType job : JobType.values()) {
            JobProgress progress = data.progress.get(job);
            int next = Math.max(1, Math.min(maxLevel, progress.level + delta));
            progress.level = next;
            progress.xp = 0;
            progress.mastered = next >= maxLevel;
            plugin.database().saveJob(playerId, job.id(), progress.level, 0, progress.mastered);
        }
    }

    /** 보조직업 레벨을 모든 직업에 level로 지정합니다 (Lv.10 최대 버튼). */
    public void adminSetAllLevels(UUID playerId, int level) {
        PlayerJobs data = cache.get(playerId);
        if (data == null) {
            return;
        }
        int maxLevel = plugin.rpgConfig().jobMaxLevel();
        int clamped = Math.max(1, Math.min(maxLevel, level));
        for (JobType job : JobType.values()) {
            JobProgress progress = data.progress.get(job);
            progress.level = clamped;
            progress.xp = 0;
            progress.mastered = clamped >= maxLevel;
            plugin.database().saveJob(playerId, job.id(), progress.level, 0, progress.mastered);
        }
    }

    /** 0.4.0 RoyRPG 전체 초기화: 보조직업 + 무기 숙련도 + 스킬 쿨타임/선택/스킬 모드/전투 상태. (인벤토리 유지) */
    public void resetAll(UUID playerId) {
        if (playerId == null) {
            return;
        }
        resetJobs(playerId);
        plugin.weaponProficiency().resetWeapons(playerId);
        if (plugin.skillCooldowns() != null) {
            plugin.skillCooldowns().clearPlayer(playerId);
        }
        if (plugin.skillSelection() != null) {
            plugin.skillSelection().clearPlayer(playerId);
        }
        if (plugin.skillChain() != null) {
            plugin.skillChain().clearPlayer(playerId);
        }
        if (plugin.combatState() != null) {
            plugin.combatState().clearPlayer(playerId);
        }
    }

    public void adminAddXp(Player target, JobType job, int amount) {
        PlayerJobs data = data(target.getUniqueId());
        if (data == null) {
            return;
        }
        JobType previous = data.activeJob;
        data.activeJob = job;
        addXp(target, job, amount);
        data.activeJob = previous;
    }
}
