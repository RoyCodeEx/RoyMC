package com.roy.royrpg;

import com.roy.roycore.RoyCorePlugin;
import com.roy.roycore.attendance.AttendanceShop;
import com.roy.royrpg.cache.PlacedBlockCache;
import com.roy.royrpg.cache.PlacedBlockListener;
import com.roy.royrpg.combat.CombatState;
import com.roy.royrpg.combat.MarkService;
import com.roy.royrpg.combat.ProjectileTagger;
import com.roy.royrpg.combat.RootService;
import com.roy.royrpg.command.JobCommand;
import com.roy.royrpg.command.RoyRpgCommand;
import com.roy.royrpg.config.RpgConfig;
import com.roy.royrpg.db.RoyRpgDatabase;
import com.roy.royrpg.enchants.AlertService;
import com.roy.royrpg.enchants.AnvilListener;
import com.roy.royrpg.enchants.ArmorEnchantListener;
import com.roy.royrpg.enchants.ArmorEnchantTask;
import com.roy.royrpg.enchants.EnchantBookService;
import com.roy.royrpg.enchants.EnchantCombatListener;
import com.roy.royrpg.enchants.SpecialEnchant;
import com.roy.royrpg.job.ExcavatorAbility;
import com.roy.royrpg.job.FisherAbility;
import com.roy.royrpg.job.JobPassiveTask;
import com.roy.royrpg.job.JobService;
import com.roy.royrpg.job.LumberjackAbility;
import com.roy.royrpg.job.MinerAbility;
import com.roy.royrpg.skill.SkillChainService;
import com.roy.royrpg.skill.SkillCooldownService;
import com.roy.royrpg.skill.SkillHudService;
import com.roy.royrpg.skill.SkillInputDispatcher;
import com.roy.royrpg.skill.SkillSelectionService;
import com.roy.royrpg.skill.SkillService;
import com.roy.royrpg.weapon.WeaponProficiencyService;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import org.bukkit.NamespacedKey;
import org.bukkit.command.PluginCommand;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

/**
 * RoyRPG 0.3.0 — 007 MVP 18종(스킬 8 + 인챈트 10) + 2차 인챈트 10종(총 20종) + 008-1 보조직업 4종
 * + F 커맨드 체인 입력(기본)/direct 모드 + 2차 대기 목록 5건(회오리 개선·f_chain 몹 클릭, 연쇄 파괴 토글,
 * 자동 묘목 개선, 빠른 나뭇잎 제거, 확률 발동 피드백).
 */
public final class RoyRPGPlugin extends JavaPlugin {
    /**
     * 0.3.0 config-version 4. 0.2.1(config-version 3)은 config-v0.2.1.bak.yml, 0.2.0(config-version 2)은
     * config-v0.2.0.bak.yml, 0.1.0(config-version 1)은 config-v0.1.0.bak.yml로 자동 백업 후 새 기본값으로 교체합니다.
     */
    public static final int CURRENT_CONFIG_VERSION = 4;

    private static volatile RoyRPGPlugin instance;

    private final Map<String, NamespacedKey> keyCache = new ConcurrentHashMap<>();
    private RpgConfig rpgConfig;
    private RoyRpgDatabase database;
    private PlacedBlockCache placedBlockCache;
    private WeaponProficiencyService weaponProficiency;
    private JobService jobService;
    private CombatState combatState;
    private RootService rootService;
    private MarkService marks;
    private ProjectileTagger projectileTagger;
    private EnchantBookService enchantBooks;
    private SkillCooldownService skillCooldowns;
    private SkillService skills;
    private SkillChainService skillChain;
    private SkillSelectionService skillSelection;
    private SkillHudService skillHud;
    private ArmorEnchantTask armorEnchantTask;
    private ArmorEnchantListener armorEnchantListener;
    private AlertService alertService;
    private com.roy.royrpg.job.LumberjackAbility lumberjackAbility;
    private JobPassiveTask jobPassiveTask;
    private SkillInputDispatcher inputDispatcher;
    private BukkitTask cacheCleanupTask;

    public static RoyRPGPlugin getInstance() {
        RoyRPGPlugin current = instance;
        if (current == null) {
            throw new IllegalStateException("RoyRPGPlugin is not enabled");
        }
        return current;
    }

    public static RoyRPGPlugin instanceOrNull() {
        return instance;
    }

    @Override
    public void onEnable() {
        instance = this;
        migrateConfigIfNeeded();
        saveDefaultConfig();
        rpgConfig = new RpgConfig(this);

        if (RoyCorePlugin.instanceOrNull() == null) {
            getLogger().severe("RoyCore가 활성화되어 있지 않아 RoyRPG를 비활성화합니다. (plugin.yml depend: [RoyCore])");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        database = new RoyRpgDatabase(this);
        try {
            database.initializeSchema();
        } catch (SQLException ex) {
            getLogger().log(Level.SEVERE, "royrpg_ 테이블 초기화 실패. RoyRPG를 비활성화합니다.", ex);
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        placedBlockCache = new PlacedBlockCache(this);
        weaponProficiency = new WeaponProficiencyService(this);
        jobService = new JobService(this);
        combatState = new CombatState();
        rootService = new RootService(this);
        marks = new MarkService(this);
        projectileTagger = new ProjectileTagger(this);
        enchantBooks = new EnchantBookService(this);
        skillCooldowns = new SkillCooldownService(this);
        skills = new SkillService(this);
        skillChain = new SkillChainService(this);
        skillSelection = new SkillSelectionService(this);
        skillHud = new SkillHudService(this);
        armorEnchantTask = new ArmorEnchantTask(this);
        armorEnchantListener = new ArmorEnchantListener(this);
        alertService = new AlertService(this);
        lumberjackAbility = new com.roy.royrpg.job.LumberjackAbility(this);
        jobPassiveTask = new JobPassiveTask(this);
        inputDispatcher = new SkillInputDispatcher(this);

        getServer().getPluginManager().registerEvents(new PlacedBlockListener(this), this);
        getServer().getPluginManager().registerEvents(rootService, this);
        getServer().getPluginManager().registerEvents(inputDispatcher, this);
        getServer().getPluginManager().registerEvents(new EnchantCombatListener(this), this);
        getServer().getPluginManager().registerEvents(new AnvilListener(this), this);
        getServer().getPluginManager().registerEvents(armorEnchantListener, this);
        getServer().getPluginManager().registerEvents(alertService, this);
        getServer().getPluginManager().registerEvents(lumberjackAbility, this);
        getServer().getPluginManager().registerEvents(new MinerAbility(this), this);
        getServer().getPluginManager().registerEvents(new ExcavatorAbility(this), this);
        getServer().getPluginManager().registerEvents(new FisherAbility(this), this);
        getServer().getPluginManager().registerEvents(new ConnectionListener(), this);

        registerCommand("royrpg", new RoyRpgCommand(this));
        registerCommand("job", new JobCommand(this));

        skillHud.start();
        marks.start();
        armorEnchantTask.start();
        alertService.start();
        jobPassiveTask.start();
        long cleanupTicks = Math.max(200L, rpgConfig.placedCacheCleanupMillis() / 50L);
        cacheCleanupTask = getServer().getScheduler().runTaskTimer(this, () -> placedBlockCache.cleanup(),
                cleanupTicks, cleanupTicks);

        registerShopIntegration();
        // 무기 숙련도 SQLite 쓰기는 30초마다 묶어서 저장합니다(타격마다 쓰지 않음).
        getServer().getScheduler().runTaskTimer(this, () -> weaponProficiency.flushAll(), 600L, 600L);

        for (Player player : getServer().getOnlinePlayers()) {
            weaponProficiency.load(player);
            jobService.load(player);
        }

        getLogger().info("RoyRPG 활성화 완료 — 0.3.0 (스킬 8·인챈트 20종[1차 10 + 2차 10]·보조직업 4종, 입력="
                + rpgConfig.skillInputMode().id() + ", 견인 target-distance=" + rpgConfig.pullTargetDistance()
                + ", 2차 allow-speed-with-double-jump=" + rpgConfig.allowSpeedWithDoubleJump() + ")"
                + ", config-version=" + getConfig().getInt("config-version", 0)
                + ", DB=" + (RoyCorePlugin.getInstance().getDatabaseManager().isUsingMemoryFallback() ? "메모리 임시 모드" : "royrpg_ 테이블 준비됨"));
    }

    @Override
    public void onDisable() {
        try {
            if (skillCooldowns != null) {
                skillCooldowns.stop();
            }
            if (skillHud != null) {
                skillHud.stop();
            }
            if (skillChain != null) {
                skillChain.clearAll();
            }
            if (marks != null) {
                marks.clearAll();
            }
            if (armorEnchantTask != null) {
                armorEnchantTask.stop();
            }
            if (armorEnchantListener != null) {
                armorEnchantListener.clearAll();
            }
            if (alertService != null) {
                alertService.stop();
            }
            if (lumberjackAbility != null) {
                lumberjackAbility.stop();
            }
            if (jobPassiveTask != null) {
                jobPassiveTask.stop();
            }
            if (cacheCleanupTask != null) {
                cacheCleanupTask.cancel();
                cacheCleanupTask = null;
            }
            if (rootService != null) {
                rootService.releaseAll();
            }
            if (jobService != null) {
                jobService.saveAll();
            }
            if (weaponProficiency != null) {
                weaponProficiency.flushAll();
            }
            if (placedBlockCache != null) {
                placedBlockCache.clear();
            }
            if (enchantBooks != null) {
                AttendanceShop shop = RoyCorePlugin.instanceOrNull() == null ? null
                        : RoyCorePlugin.instanceOrNull().getAttendanceShop();
                if (shop != null) {
                    shop.registerHandler("royrpg:skill_book", null);
                    shop.registerGuard("royrpg:skill_book", null);
                }
            }
        } finally {
            instance = null;
        }
    }

    private void registerCommand(String name, org.bukkit.command.TabExecutor executor) {
        PluginCommand command = getCommand(name);
        if (command == null) {
            getLogger().warning("plugin.yml에 명령어 '" + name + "'이 등록되어 있지 않습니다.");
            return;
        }
        command.setExecutor(executor);
        command.setTabCompleter(executor);
    }

    private void registerShopIntegration() {
        RoyCorePlugin core = RoyCorePlugin.getInstance();
        AttendanceShop shop = core.getAttendanceShop();
        if (shop == null) {
            return;
        }
        shop.registerHandler("royrpg:skill_book", (player, item) -> {
            SpecialEnchant enchant = pickShopEnchant();
            if (enchant == null) {
                return false;
            }
            int amount = Math.max(1, item.rewardAmount());
            // 0.2.0: ENCHANTED_BOOK은 최대 스택 1 → 수량만큼 단품 목록으로 지급합니다.
            List<ItemStack> books = enchantBooks.createBooks(enchant, amount);
            return core.getAttendanceService().grantItemsSafely(player, books, "shop:" + item.id());
        });
        shop.registerGuard("royrpg:skill_book", (player, item) -> true);
    }

    private SpecialEnchant pickShopEnchant() {
        String configured = getConfig().getString("skill-book-shop.enchant", "random");
        if (configured != null && !configured.equalsIgnoreCase("random")) {
            SpecialEnchant fixed = SpecialEnchant.fromId(configured);
            if (fixed != null) {
                return fixed;
            }
        }
        List<SpecialEnchant> pool = new ArrayList<>();
        for (String name : getConfig().getStringList("skill-book-shop.pool")) {
            SpecialEnchant enchant = SpecialEnchant.fromId(name);
            if (enchant != null) {
                pool.add(enchant);
            }
        }
        if (pool.isEmpty()) {
            for (SpecialEnchant enchant : SpecialEnchant.values()) {
                pool.add(enchant);
            }
        }
        return pool.get((int) (Math.random() * pool.size()));
    }

    /** Reloads config.yml (services read config values dynamically) and restarts the timer-based tasks. */
    public void reloadRpg() {
        reloadConfig();
        if (skillHud != null) {
            skillHud.restartTask();
        }
        // 0.3.0: 주기 태스크 간격 설정(보호막 task-interval-ticks, 경보 poll-ticks)을 다시 읽습니다.
        if (armorEnchantTask != null) {
            armorEnchantTask.start();
        }
        if (alertService != null) {
            alertService.start();
        }
    }

    /**
     * 0.2.1 이하 구버전 config.yml을 백업하고 0.3.0 기본 config로 교체합니다.
     * (0.1.0 → config-v0.1.0.bak.yml, 0.2.0 → config-v0.2.0.bak.yml, 0.2.1 → config-v0.2.1.bak.yml)
     * (새 키 enchants.<2차 인챈트>.*, allow-speed-with-double-jump, 회오리 damage-ratio/knockback,
     *  jobs.*.chop-tree/vein-mine/auto-sapling/fast-leaf-decay/feedback 적용)
     * DB 데이터는 건드리지 않습니다.
     */
    private void migrateConfigIfNeeded() {
        File file = new File(getDataFolder(), "config.yml");
        if (!file.isFile()) {
            return;
        }
        YamlConfiguration existing = YamlConfiguration.loadConfiguration(file);
        int version = existing.getInt("config-version", 1);
        if (version >= CURRENT_CONFIG_VERSION) {
            return;
        }
        String backupName = version <= 1 ? "config-v0.1.0.bak.yml"
                : version == 2 ? "config-v0.2.0.bak.yml"
                : version == 3 ? "config-v0.2.1.bak.yml"
                : "config-v" + version + ".bak.yml";
        File backup = new File(getDataFolder(), backupName);
        try {
            Files.copy(file.toPath(), backup.toPath(), StandardCopyOption.REPLACE_EXISTING);
            saveResource("config.yml", true);
            getLogger().info("구버전(config-version=" + version + ") config.yml을 " + backup.getName()
                    + "(으)로 백업하고 RoyRPG 0.3.0 기본 config.yml을 새로 만들었습니다. "
                    + "이전에 직접 바꾼 설정이 있다면 백업 파일에서 옮겨 주세요. (DB 데이터는 그대로 유지됩니다)");
        } catch (RuntimeException | IOException ex) {
            getLogger().log(Level.WARNING, "구버전 config.yml 백업/교체에 실패했습니다. 기존 설정 파일을 그대로 사용합니다.", ex);
        }
    }

    private final class ConnectionListener implements Listener {
        @EventHandler
        public void onJoin(PlayerJoinEvent event) {
            Player player = event.getPlayer();
            weaponProficiency.load(player);
            jobService.load(player);
        }

        @EventHandler
        public void onQuit(PlayerQuitEvent event) {
            Player player = event.getPlayer();
            UUID id = player.getUniqueId();
            jobService.unload(player);
            weaponProficiency.unload(player);
            combatState.clearPlayer(id);
            skillCooldowns.clearPlayer(id);
            skillChain.clearPlayer(id);
            inputDispatcher.clearPlayer(id);
            skillSelection.clearPlayer(id);
            skillHud.clearPlayer(id);
            armorEnchantTask.cleanup(player);
            armorEnchantListener.clearPlayer(id);
            alertService.clearPlayer(id);
            marks.clear(id);
            rootService.release(player);
        }
    }

    public NamespacedKey key(String name) {
        return keyCache.computeIfAbsent(name, n -> new NamespacedKey(this, n));
    }

    // --- service accessors ---
    public RpgConfig rpgConfig() {
        return rpgConfig;
    }

    public RoyRpgDatabase database() {
        return database;
    }

    public PlacedBlockCache placedBlockCache() {
        return placedBlockCache;
    }

    public WeaponProficiencyService weaponProficiency() {
        return weaponProficiency;
    }

    public JobService jobService() {
        return jobService;
    }

    public CombatState combatState() {
        return combatState;
    }

    public RootService rootService() {
        return rootService;
    }

    public MarkService marks() {
        return marks;
    }

    public ProjectileTagger projectileTagger() {
        return projectileTagger;
    }

    public EnchantBookService enchantBooks() {
        return enchantBooks;
    }

    public SkillCooldownService skillCooldowns() {
        return skillCooldowns;
    }

    public SkillService skills() {
        return skills;
    }

    /** 0.2.1 F 커맨드 체인 상태 서비스. */
    public SkillChainService skillChain() {
        return skillChain;
    }

    public SkillSelectionService skillSelection() {
        return skillSelection;
    }

    public SkillHudService skillHud() {
        return skillHud;
    }

    /** 0.3.0 경보(투구) 서비스. */
    public AlertService alertService() {
        return alertService;
    }

    public RoyCorePlugin core() {
        return RoyCorePlugin.getInstance();
    }

    /** Convenience for PDC writes that need a typed container. */
    public static void setString(ItemMeta meta, NamespacedKey key, String value) {
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        pdc.set(key, PersistentDataType.STRING, value);
    }
}
