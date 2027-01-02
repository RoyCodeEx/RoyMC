package com.roy.roycore.grave;

import com.roy.roycore.RoyCorePlugin;
import com.roy.roycore.util.Text;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * 1.8.2 묘비 표시 홀로그램 — 무덤 1기 = 엔티티 3개(본체 BlockDisplay 또는 XP 전용 ItemDisplay + TextDisplay 3줄 + Interaction).
 *
 * <p>실블록을 세우지 않고, {@code setPersistent(false)}라 고스트·중복이 남지 않습니다.
 * 모든 파트에 PDC {@code roycore:grave_display}(id) · {@code roycore:grave_part}(body|text|hitbox)를 붙여
 * 청크 로드/정리 시 안전하게 식별합니다.</p>
 */
public final class GraveHologram {
    public static final String PART_BODY = "body";
    public static final String PART_TEXT = "text";
    public static final String PART_HITBOX = "hitbox";

    private final RoyCorePlugin plugin;
    private final GraveConfig cfg;
    private final NamespacedKey keyId;
    private final NamespacedKey keyPart;
    /** 로드된 묘비 id → 표시 엔티티 UUID 목록. 청크 언로드·회수·만료 때 즉시 제거용. */
    private final Map<Long, List<UUID>> displayIndex = new HashMap<>();

    public GraveHologram(RoyCorePlugin plugin, GraveConfig cfg) {
        this.plugin = plugin;
        this.cfg = cfg;
        this.keyId = new NamespacedKey(plugin, "grave_display");
        this.keyPart = new NamespacedKey(plugin, "grave_part");
    }

    public NamespacedKey keyId() {
        return keyId;
    }

    public NamespacedKey keyPart() {
        return keyPart;
    }

    // ------------------------------------------------------------------
    // 텍스트
    // ------------------------------------------------------------------

    public Component text(GraveRecord grave, long now) {
        Map<String, String> ph = new HashMap<>();
        ph.put("owner", grave.ownerName());
        ph.put("world", grave.world());
        ph.put("x", String.valueOf(grave.x()));
        ph.put("y", String.valueOf(grave.y()));
        ph.put("z", String.valueOf(grave.z()));
        ph.put("stacks", String.valueOf(grave.itemCount()));
        ph.put("xp", String.valueOf(grave.xp()));
        ph.put("remaining", GraveConfig.formatRemaining(grave.remainingMillis(now)));
        ph.put("id", String.valueOf(grave.id()));
        List<String> lines = cfg.textLines();
        List<Component> out = new ArrayList<>();
        for (int i = 0; i < lines.size(); i++) {
            String raw = lines.get(i);
            if (i == lines.size() - 1 && grave.xpOnly()) {
                raw = cfg.xpOnlyThirdLine();
            }
            boolean protect = i == 0 && now < grave.createdAt() + cfg.ownerOnlyHours() * 3_600_000L;
            if (protect) {
                raw = raw + cfg.protectedSuffix();
            }
            out.add(Text.parse(raw, ph));
        }
        Component result = Component.empty();
        for (int i = 0; i < out.size(); i++) {
            if (i > 0) {
                result = result.append(Component.newline());
            }
            result = result.append(out.get(i));
        }
        return result;
    }

    // ------------------------------------------------------------------
    // 소환 · 제거
    // ------------------------------------------------------------------

    public boolean isEnabled() {
        return cfg.hologramEnabled();
    }

    /** 묘비 1기 표시를 소환합니다(이미 있으면 먼저 제거). 청크가 로드돼 있어야 합니다. */
    public void spawn(GraveRecord grave) {
        if (!cfg.hologramEnabled()) {
            return;
        }
        World world = Bukkit.getWorld(grave.world());
        if (world == null) {
            return;
        }
        if (!world.isChunkLoaded(grave.chunkX(), grave.chunkZ())) {
            return;
        }
        removeId(grave);
        long now = System.currentTimeMillis();
        Component textComponent = text(grave, now);
        double cx = grave.x() + 0.5;
        double cz = grave.z() + 0.5;
        List<UUID> uuids = new ArrayList<>();
        try {
            if (grave.xpOnly()) {
                Location loc = new Location(world, cx, grave.y() + 0.2, cz);
                ItemDisplay body = world.spawn(loc, ItemDisplay.class, e -> {
                    e.setItemStack(new ItemStack(cfg.xpOnlyItem()));
                    e.setBillboard(Display.Billboard.CENTER);
                    e.setTransformation(new Transformation(new Vector3f(0F, 0F, 0F), new Quaternionf(),
                            new Vector3f(0.7F, 0.7F, 0.7F), new Quaternionf()));
                    tag(e, grave.id(), PART_BODY);
                });
                uuids.add(body.getUniqueId());
            } else {
                Location loc = new Location(world, cx, grave.y(), cz);
                BlockDisplay body = world.spawn(loc, BlockDisplay.class, e -> {
                    e.setBlock(cfg.headstoneMaterial().createBlockData());
                    e.setBillboard(Display.Billboard.FIXED);
                    e.setTransformation(new Transformation(new Vector3f(0F, 0F, 0F), new Quaternionf(),
                            new Vector3f(0.5F, 0.8F, 0.35F), new Quaternionf()));
                    tag(e, grave.id(), PART_BODY);
                });
                uuids.add(body.getUniqueId());
            }
            Location textLoc = new Location(world, cx, grave.y() + 1.25, cz);
            TextDisplay td = world.spawn(textLoc, TextDisplay.class, e -> {
                e.text(textComponent);
                e.setBillboard(Display.Billboard.CENTER);
                e.setShadowed(true);
                e.setSeeThrough(false);
                e.setDefaultBackground(false);
                e.setBackgroundColor(Color.fromARGB(0x80, 0x00, 0x00, 0x00));
                e.setViewRange(cfg.viewRange());
                tag(e, grave.id(), PART_TEXT);
            });
            uuids.add(td.getUniqueId());
            Location hitLoc = new Location(world, cx, grave.y() + 0.75, cz);
            Interaction hit = world.spawn(hitLoc, Interaction.class, e -> {
                e.setInteractionWidth(0.9F);
                e.setInteractionHeight(1.4F);
                e.setResponsive(true);
                tag(e, grave.id(), PART_HITBOX);
            });
            uuids.add(hit.getUniqueId());
            displayIndex.put(grave.id(), uuids);
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("[Grave] 묘비 표시 소환 실패 id=" + grave.id() + ": " + ex);
        }
    }

    private void tag(Entity entity, long id, String part) {
        entity.setGravity(false);
        entity.setInvulnerable(true);
        entity.setSilent(true);
        entity.setPersistent(false);
        entity.getPersistentDataContainer().set(keyId, PersistentDataType.STRING, String.valueOf(id));
        entity.getPersistentDataContainer().set(keyPart, PersistentDataType.STRING, part);
    }

    /** 추적 중인 표시 엔티티 + 반경 2블록의 같은 id 표시 엔티티(고아 포함)를 모두 제거합니다. */
    public void removeId(GraveRecord grave) {
        List<UUID> tracked = displayIndex.remove(grave.id());
        if (tracked != null) {
            for (UUID uuid : tracked) {
                Entity e = Bukkit.getEntity(uuid);
                if (e != null && e.isValid()) {
                    e.remove();
                }
            }
        }
        World world = Bukkit.getWorld(grave.world());
        if (world == null || !world.isChunkLoaded(grave.chunkX(), grave.chunkZ())) {
            return;
        }
        Location center = new Location(world, grave.x() + 0.5, grave.y() + 0.75, grave.z() + 0.5);
        for (Entity e : world.getNearbyEntities(center, 2.0, 2.5, 2.0)) {
            if (isGraveDisplay(e) && String.valueOf(grave.id()).equals(displayIdOf(e))) {
                e.remove();
            }
        }
    }

    /** 청크 언로드 시: 인덱스에서 제거 + 남아 있는 표시 엔티티 정리. */
    public void removeForChunk(World world, int chunkX, int chunkZ, List<GraveRecord> graves) {
        for (GraveRecord grave : graves) {
            List<UUID> tracked = displayIndex.remove(grave.id());
            if (tracked != null) {
                for (UUID uuid : tracked) {
                    Entity e = Bukkit.getEntity(uuid);
                    if (e != null && e.isValid()) {
                        e.remove();
                    }
                }
            }
        }
    }

    /** 회수·만료 후 텍스트/표시를 제거하고 인덱스에서 뺍니다. */
    public void removeQuietly(GraveRecord grave) {
        try {
            removeId(grave);
        } catch (RuntimeException ignored) {
            displayIndex.remove(grave.id());
        }
    }

    /** 60초 주기 — 로드된 묘비의 TextDisplay만 갱신합니다. */
    public int refreshAll(List<GraveRecord> openGraves) {
        if (!cfg.hologramEnabled()) {
            return 0;
        }
        int refreshed = 0;
        long now = System.currentTimeMillis();
        for (GraveRecord grave : openGraves) {
            List<UUID> uuids = displayIndex.get(grave.id());
            if (uuids == null || uuids.isEmpty()) {
                continue;
            }
            Component textComponent = text(grave, now);
            for (UUID uuid : uuids) {
                Entity e = Bukkit.getEntity(uuid);
                if (e instanceof TextDisplay td && td.isValid()) {
                    td.text(textComponent);
                    refreshed++;
                }
            }
        }
        return refreshed;
    }

    public boolean isTracked(long graveId) {
        return displayIndex.containsKey(graveId);
    }

    public int trackedCount() {
        return displayIndex.size();
    }

    /** 서버 종료 시 모든 표시 엔티티 제거(비영구 엔티티지만 즉시 정리). */
    public void removeAll() {
        for (List<UUID> uuids : displayIndex.values()) {
            for (UUID uuid : uuids) {
                Entity e = Bukkit.getEntity(uuid);
                if (e != null && e.isValid()) {
                    e.remove();
                }
            }
        }
        displayIndex.clear();
        for (World world : Bukkit.getWorlds()) {
            for (Entity e : world.getEntities()) {
                if (isGraveDisplay(e)) {
                    e.remove();
                }
            }
        }
    }

    /**
     * 관리자 scan: 로드된 월드에서 PDC 태그가 붙은 고아(id가 OPEN이 아니거나 DB에 없음)·중복 표시를 정리합니다.
     * 반환값은 제거한 엔티티 수.
     */
    public int cleanupOrphans(Set<Long> openIds) {
        int removed = 0;
        for (World world : Bukkit.getWorlds()) {
            Set<String> seen = new HashSet<>();
            for (Entity e : new ArrayList<>(world.getEntities())) {
                if (!isGraveDisplay(e)) {
                    continue;
                }
                String id = displayIdOf(e);
                String part = e.getPersistentDataContainer().get(keyPart, PersistentDataType.STRING);
                boolean open = false;
                try {
                    open = id != null && openIds.contains(Long.parseLong(id));
                } catch (NumberFormatException ignored) {
                    open = false;
                }
                String key = id + ":" + part;
                if (!open || !seen.add(key)) {
                    e.remove();
                    removed++;
                }
            }
        }
        // 인덱스도 정합 상태로 재구성
        displayIndex.entrySet().removeIf(entry -> !openIds.contains(entry.getKey()));
        return removed;
    }

    public boolean isGraveDisplay(Entity e) {
        return e != null && e.getPersistentDataContainer().has(keyId, PersistentDataType.STRING);
    }

    public String displayIdOf(Entity e) {
        return e == null ? null : e.getPersistentDataContainer().get(keyId, PersistentDataType.STRING);
    }

    public String displayPartOf(Entity e) {
        return e == null ? null : e.getPersistentDataContainer().get(keyPart, PersistentDataType.STRING);
    }

    /** 표시 엔티티 UUID 목록(테스트·검증용 스냅샷). */
    public List<UUID> entitiesOf(long graveId) {
        List<UUID> list = displayIndex.get(graveId);
        return list == null ? List.of() : List.copyOf(list);
    }

    public void putIndexForTest(long graveId, List<UUID> uuids) {
        displayIndex.put(graveId, uuids);
    }
}
