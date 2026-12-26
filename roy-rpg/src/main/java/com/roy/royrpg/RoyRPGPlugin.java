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
import com.roy.royrpg.enchants.AnvilListener;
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
import com.roy.royrpg.skill.SkillCooldownService;
import com.roy.royrpg.skill.SkillInputDispatcher;
import com.roy.royrpg.skill.SkillService;
import com.roy.royrpg.weapon.WeaponProficiencyService;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import org.bukkit.NamespacedKey;
import org.bukkit.command.PluginCommand;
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

/** RoyRPG 0.1.0 — 007 MVP 18종(스킬 8 + 인챈트 10) + 008-1 보조직업 4종. */
public final class RoyRPGPlugin extends JavaPlugin {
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
    private ArmorEnchantTask armorEnchantTask;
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
        armorEnchantTask = new ArmorEnchantTask(this);
        jobPassiveTask = new JobPassiveTask(this);
        inputDispatcher = new SkillInputDispatcher(this);

        getServer().getPluginManager().registerEvents(new PlacedBlockListener(this), this);
        getServer().getPluginManager().registerEvents(rootService, this);
        getServer().getPluginManager().registerEvents(inputDispatcher, this);
        getServer().getPluginManager().registerEvents(new EnchantCombatListener(this), this);
        getServer().getPluginManager().registerEvents(new AnvilListener(this), this);
        getServer().getPluginManager().registerEvents(new LumberjackAbility(this), this);
        getServer().getPluginManager().registerEvents(new MinerAbility(this), this);
        getServer().getPluginManager().registerEvents(new ExcavatorAbility(this), this);
        getServer().getPluginManager().registerEvents(new FisherAbility(this), this);
        getServer().getPluginManager().registerEvents(new ConnectionListener(), this);

        registerCommand("royrpg", new RoyRpgCommand(this));
        registerCommand("job", new JobCommand(this));

        skillCooldowns.start();
        marks.start();
        armorEnchantTask.start();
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

        getLogger().info("RoyRPG 활성화 완료 — 007 MVP(스킬 8·인챈트 10) + 008-1 보조직업 4종, "
                + "DB=" + (RoyCorePlugin.getInstance().getDatabaseManager().isUsingMemoryFallback() ? "메모리 임시 모드" : "royrpg_ 테이블 준비됨"));
    }

    @Override
    public void onDisable() {
        try {
            if (skillCooldowns != null) {
                skillCooldowns.stop();
            }
            if (marks != null) {
                marks.clearAll();
            }
            if (armorEnchantTask != null) {
                armorEnchantTask.stop();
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
            ItemStack book = enchantBooks.createBook(enchant, amount);
            return core.getAttendanceService().grantItemSafely(player, book, "shop:" + item.id());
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

    /** Reloads config.yml (services read config values dynamically). */
    public void reloadRpg() {
        reloadConfig();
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
            inputDispatcher.clearPlayer(id);
            armorEnchantTask.cleanup(player);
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

    public RoyCorePlugin core() {
        return RoyCorePlugin.getInstance();
    }

    /** Convenience for PDC writes that need a typed container. */
    public static void setString(ItemMeta meta, NamespacedKey key, String value) {
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        pdc.set(key, PersistentDataType.STRING, value);
    }
}
