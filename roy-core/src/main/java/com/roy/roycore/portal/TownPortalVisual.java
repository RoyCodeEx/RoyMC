package com.roy.roycore.portal;

import com.roy.roycore.RoyCorePlugin;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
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
 * Visuals for ONE end of a temporary town portal: BlockDisplay + ItemDisplay + TextDisplay
 * + an invisible Interaction hitbox (so right-click works on display entities).
 *
 * <p>Every entity carries {@code roycore:portal_display = <pairId>} and
 * {@code roycore:portal_end = field|town} so orphan cleanup is guaranteed. All entities are
 * non-persistent (never written to chunk data).</p>
 */
public final class TownPortalVisual {
    private final RoyCorePlugin plugin;
    private final String pairId;
    private final String end;

    private UUID blockDisplayId;
    private UUID itemDisplayId;
    private UUID textDisplayId;
    private UUID interactionId;

    private BlockDisplay blockDisplayRef;
    private ItemDisplay itemDisplayRef;
    private TextDisplay textDisplayRef;
    private Interaction interactionRef;

    private TownPortalVisual(RoyCorePlugin plugin, String pairId, String end) {
        this.plugin = plugin;
        this.pairId = pairId;
        this.end = end;
    }

    public static TownPortalVisual spawn(
            RoyCorePlugin plugin,
            String pairId,
            String end,
            Location anchor,
            TownPortalService.VisualSettings settings,
            Component initialLabel
    ) {
        if (anchor == null || anchor.getWorld() == null) {
            return null;
        }
        World world = anchor.getWorld();
        if (!world.isChunkLoaded(anchor.getBlockX() >> 4, anchor.getBlockZ() >> 4)) {
            return null;
        }
        TownPortalVisual visual = new TownPortalVisual(plugin, pairId, end);
        try {
            // 1) Invisible clickable hitbox (right-click either end)
            Location interactionLocation = anchor.clone().add(0.0D, settings.interactionHeight() / 2.0D, 0.0D);
            Interaction interaction = world.spawn(interactionLocation, Interaction.class, entity -> {
                entity.setInteractionWidth(settings.interactionWidth());
                entity.setInteractionHeight(settings.interactionHeight());
                entity.setResponsive(true);
                entity.setPersistent(false);
                entity.setInvulnerable(true);
                entity.setSilent(true);
                tag(plugin, entity, pairId, end);
            });
            if (interaction != null) {
                visual.interactionRef = interaction;
                visual.interactionId = interaction.getUniqueId();
            }

            if (settings.enabled()) {
                // 2) BlockDisplay: rectangular END_PORTAL slab
                Location blockLocation = anchor.clone().add(0.0D, settings.blockHeightOffset(), 0.0D);
                BlockDisplay blockDisplay = world.spawn(blockLocation, BlockDisplay.class, entity -> {
                    entity.setBlock(settings.blockMaterial().createBlockData());
                    entity.setTransformation(new Transformation(
                            new Vector3f(0.0F, 0.0F, 0.0F),
                            new Quaternionf(),
                            new Vector3f(settings.blockScaleWidth(), settings.blockScaleHeight(), settings.blockScaleDepth()),
                            new Quaternionf()
                    ));
                    entity.setPersistent(false);
                    entity.setGravity(false);
                    entity.setInvulnerable(true);
                    entity.setSilent(true);
                    tag(plugin, entity, pairId, end);
                });
                if (blockDisplay != null) {
                    visual.blockDisplayRef = blockDisplay;
                    visual.blockDisplayId = blockDisplay.getUniqueId();
                }

                // 3) ItemDisplay: floating ender eye above the slab
                Location itemLocation = anchor.clone().add(0.0D, settings.itemHeightOffset(), 0.0D);
                ItemStack icon = new ItemStack(settings.itemMaterial());
                ItemDisplay itemDisplay = world.spawn(itemLocation, ItemDisplay.class, entity -> {
                    entity.setItemStack(icon);
                    entity.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
                    entity.setTransformation(new Transformation(
                            new Vector3f(0.0F, 0.0F, 0.0F),
                            new Quaternionf(),
                            new Vector3f(settings.itemScale(), settings.itemScale(), settings.itemScale()),
                            new Quaternionf()
                    ));
                    entity.setPersistent(false);
                    entity.setGravity(false);
                    entity.setInvulnerable(true);
                    entity.setSilent(true);
                    tag(plugin, entity, pairId, end);
                });
                if (itemDisplay != null) {
                    visual.itemDisplayRef = itemDisplay;
                    visual.itemDisplayId = itemDisplay.getUniqueId();
                }

                // 4) TextDisplay: "{owner}의 포탈" + timer
                Location textLocation = anchor.clone().add(0.0D, settings.textHeightOffset(), 0.0D);
                TextDisplay textDisplay = world.spawn(textLocation, TextDisplay.class, entity -> {
                    entity.setBillboard(Display.Billboard.CENTER);
                    entity.setAlignment(TextDisplay.TextAlignment.CENTER);
                    entity.setLineWidth(200);
                    entity.setShadowed(true);
                    entity.setSeeThrough(false);
                    entity.setDefaultBackground(false);
                    entity.setBackgroundColor(Color.fromARGB(0x55000000));
                    entity.text(initialLabel == null ? Component.empty() : initialLabel);
                    entity.setPersistent(false);
                    entity.setGravity(false);
                    entity.setInvulnerable(true);
                    entity.setSilent(true);
                    tag(plugin, entity, pairId, end);
                });
                if (textDisplay != null) {
                    visual.textDisplayRef = textDisplay;
                    visual.textDisplayId = textDisplay.getUniqueId();
                }
            }
            return visual;
        } catch (RuntimeException ex) {
            visual.remove();
            plugin.getLogger().warning("마을 포탈 디스플레이 생성 실패 (" + pairId + "/" + end + "): " + ex.getMessage());
            return null;
        }
    }

    private static void tag(RoyCorePlugin plugin, Entity entity, String pairId, String end) {
        entity.getPersistentDataContainer().set(plugin.getKeys().portalDisplay(), PersistentDataType.STRING, pairId);
        entity.getPersistentDataContainer().set(plugin.getKeys().portalEnd(), PersistentDataType.STRING, end);
    }

    public String pairId() {
        return pairId;
    }

    public String end() {
        return end;
    }

    /** Unique ids of every entity this visual owns (all carry roycore:portal_display + portal_end). */
    public Set<UUID> entityIds() {
        Set<UUID> ids = new HashSet<>();
        if (blockDisplayId != null) {
            ids.add(blockDisplayId);
        }
        if (itemDisplayId != null) {
            ids.add(itemDisplayId);
        }
        if (textDisplayId != null) {
            ids.add(textDisplayId);
        }
        if (interactionId != null) {
            ids.add(interactionId);
        }
        return ids;
    }

    /**
     * True while this visual still exists in the world. The Interaction hitbox is always
     * spawned (even when visuals are disabled), so it is used as the liveness anchor.
     */
    public boolean isAlive() {
        UUID anchorId = interactionId != null ? interactionId
                : (blockDisplayId != null ? blockDisplayId
                : (itemDisplayId != null ? itemDisplayId : textDisplayId));
        if (anchorId == null) {
            return false;
        }
        return Bukkit.getEntity(anchorId) != null;
    }

    /** Rotates the displays and (optionally) refreshes the floating label text. */
    public void tick(long step, Component label) {
        Entity blockEntity = blockDisplayId == null ? null : Bukkit.getEntity(blockDisplayId);
        if (blockEntity instanceof BlockDisplay blockDisplay) {
            blockDisplay.setRotation((step * 2.0F) % 360.0F, 0.0F);
        }
        Entity itemEntity = itemDisplayId == null ? null : Bukkit.getEntity(itemDisplayId);
        if (itemEntity instanceof ItemDisplay itemDisplay) {
            itemDisplay.setRotation((-step * 4.0F) % 360.0F, 0.0F);
        }
        if (label != null) {
            Entity textEntity = textDisplayId == null ? null : Bukkit.getEntity(textDisplayId);
            if (textEntity instanceof TextDisplay textDisplay) {
                textDisplay.text(label);
            } else if (textDisplayRef != null) {
                textDisplayRef.text(label);
            }
        }
    }

    public void remove() {
        removeRef(blockDisplayRef, blockDisplayId);
        blockDisplayRef = null;
        blockDisplayId = null;
        removeRef(itemDisplayRef, itemDisplayId);
        itemDisplayRef = null;
        itemDisplayId = null;
        removeRef(textDisplayRef, textDisplayId);
        textDisplayRef = null;
        textDisplayId = null;
        removeRef(interactionRef, interactionId);
        interactionRef = null;
        interactionId = null;
    }

    private void removeRef(Entity ref, UUID id) {
        // Paper 26.3에서는 Display 엔티티의 isValid()가 false로 보고될 수 있어
        // isValid() 검사 없이 참조/ID로 직접 제거합니다.
        if (ref != null) {
            try {
                ref.remove();
            } catch (RuntimeException ignored) {
                // 이미 제거된 엔티티
            }
            return;
        }
        if (id != null) {
            Entity entity = Bukkit.getEntity(id);
            if (entity != null) {
                try {
                    entity.remove();
                } catch (RuntimeException ignored) {
                    // 이미 제거된 엔티티
                }
            }
        }
    }
}
