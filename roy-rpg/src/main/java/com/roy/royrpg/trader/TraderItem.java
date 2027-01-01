package com.roy.royrpg.trader;

import com.roy.roycore.RoyCorePlugin;
import com.roy.roycore.portal.PortalItemFactory;
import com.roy.roycore.util.ItemUtil;
import com.roy.royrpg.RoyRPGPlugin;
import com.roy.royrpg.ego.EgoItemFactory;
import com.roy.royrpg.ego.EgoService;
import com.roy.royrpg.mob.RoyMobHook;
import com.roy.royrpg.tower.TowerItemFactory;
import com.roy.royrpg.util.Msg;
import com.roy.royrpg.wave.WaveItemFactory;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

/**
 * RoyRPG 0.15.3 — Frontier 유랑 상인이 파는 품목 10종 + 희귀 보스 전용 재료 1종의 아이템 생성/이름 도우미.
 *
 * <p>모든 품목은 기존 RoyCore·RoyRPG·RoyMob 팩토리를 그대로 재사용합니다(중복 구현 없음):</p>
 * <ul>
 *   <li>{@code scroll} — 마을 귀환 주문서 ×1 · RoyCore {@link PortalItemFactory#createScrolls(int)}</li>
 *   <li>{@code golden_apple} — 황금 사과 ×5 (바닐라)</li>
 *   <li>{@code tower_ticket} — 무한의 탑 입장권 ×1 · {@link TowerItemFactory#createTicketStacks(int)}</li>
 *   <li>{@code tower_revive_ticket} — 무한의 탑 부활 티켓 ×1 · {@link TowerItemFactory#createReviveStacks(int)}</li>
 *   <li>{@code wave_horn} — 도전장의 뿔피리 ×1 · {@link WaveItemFactory#createStacks(int)}</li>
 *   <li>{@code exp_bottle} — 경험의 병 ×16 (바닐라)</li>
 *   <li>{@code phantom_membrane} — 팬텀 막 ×4 (바닐라)</li>
 *   <li>{@code ancient_debris} — 고대 잔해 ×1 (바닐라)</li>
 *   <li>{@code ego_fragment} — 에고 파편 ×1 · {@link EgoItemFactory#createItemStacks(String, int)}</li>
 *   <li>{@code ego_awakening_stone} — 각성석 ×1 · {@link EgoItemFactory#createItemStacks(String, int)}</li>
 *   <li>{@code boss_material} — 염화의 핵 · 거신의 심장 · 뇌신의 정수 · 빙결의 결정 중 1종
 *       · {@link RoyMobHook#createMaterial(String, int)} (RoyMob 미설치·비활성 시 null → 조용히 스킵)</li>
 * </ul>
 *
 * <p><b>에고 무기 선택 교환권({@code select_ticket})은 판매 품목에 절대 포함하지 않습니다.</b>
 * (탑 10층 최초 클리어 · 진(眞) 보스 전유물 보존)</p>
 */
public final class TraderItem {
    public static final String KEY_SCROLL = "scroll";
    public static final String KEY_GOLDEN_APPLE = "golden_apple";
    public static final String KEY_TOWER_TICKET = "tower_ticket";
    public static final String KEY_TOWER_REVIVE_TICKET = "tower_revive_ticket";
    public static final String KEY_WAVE_HORN = "wave_horn";
    public static final String KEY_EXP_BOTTLE = "exp_bottle";
    public static final String KEY_PHANTOM_MEMBRANE = "phantom_membrane";
    public static final String KEY_ANCIENT_DEBRIS = "ancient_debris";
    public static final String KEY_EGO_FRAGMENT = "ego_fragment";
    public static final String KEY_EGO_AWAKENING_STONE = "ego_awakening_stone";
    /** 희귀 보너스 슬롯 전용 종류 키 (config 품목 목록에는 두지 않음). */
    public static final String KEY_BOSS_MATERIAL = "boss_material";

    /** 일반 판매 품목 키 10종(기본 순서). */
    public static final List<String> NORMAL_KEYS = List.of(
            KEY_SCROLL, KEY_GOLDEN_APPLE, KEY_TOWER_TICKET, KEY_TOWER_REVIVE_TICKET, KEY_WAVE_HORN,
            KEY_EXP_BOTTLE, KEY_PHANTOM_MEMBRANE, KEY_ANCIENT_DEBRIS, KEY_EGO_FRAGMENT, KEY_EGO_AWAKENING_STONE);

    /** 아이콘 표시 이름 — 품목별 기본 MiniMessage 이름. */
    private static final Map<String, String> DISPLAY_NAMES = buildDisplayNames();
    /** 메시지용 평문 이름. */
    private static final Map<String, String> PLAIN_NAMES = buildPlainNames();
    /** 바닐라 아이템 — 아이콘에 한글이름을 입히기 위한 재질 매핑(지급은 이름 없는 순정 아이템). */
    private static final Map<String, Material> VANILLA_MATERIALS = Map.of(
            KEY_GOLDEN_APPLE, Material.GOLDEN_APPLE,
            KEY_EXP_BOTTLE, Material.EXPERIENCE_BOTTLE,
            KEY_PHANTOM_MEMBRANE, Material.PHANTOM_MEMBRANE,
            KEY_ANCIENT_DEBRIS, Material.ANCIENT_DEBRIS);

    private TraderItem() {
    }

    private static Map<String, String> buildDisplayNames() {
        Map<String, String> m = new LinkedHashMap<>();
        m.put(KEY_SCROLL, "<aqua><bold>마을 귀환 주문서</bold></aqua>");
        m.put(KEY_GOLDEN_APPLE, "<gold><bold>황금 사과</bold></gold>");
        m.put(KEY_TOWER_TICKET, "<gradient:#f59e0b:#ef4444><bold>무한의 탑 입장권</bold></gradient>");
        m.put(KEY_TOWER_REVIVE_TICKET, "<gradient:#22c55e:#a3e635><bold>무한의 탑 부활 티켓</bold></gradient>");
        m.put(KEY_WAVE_HORN, "<gradient:#38bdf8:#818cf8><bold>도전장의 뿔피리</bold></gradient>");
        m.put(KEY_EXP_BOTTLE, "<green><bold>경험의 병</bold></green>");
        m.put(KEY_PHANTOM_MEMBRANE, "<dark_aqua><bold>팬텀 막</bold></dark_aqua>");
        m.put(KEY_ANCIENT_DEBRIS, "<gradient:#a3a3a3:#57534e><bold>고대 잔해</bold></gradient>");
        m.put(KEY_EGO_FRAGMENT, "<light_purple><bold>에고 파편</bold></light_purple>");
        m.put(KEY_EGO_AWAKENING_STONE, "<gradient:#c084fc:#7c3aed><bold>각성석</bold></gradient>");
        m.put(KEY_BOSS_MATERIAL, "<gradient:#c084fc:#f472b6><bold>보스 전용 강화재료</bold></gradient>");
        return Map.copyOf(m);
    }

    private static Map<String, String> buildPlainNames() {
        Map<String, String> m = new LinkedHashMap<>();
        m.put(KEY_SCROLL, "마을 귀환 주문서");
        m.put(KEY_GOLDEN_APPLE, "황금 사과");
        m.put(KEY_TOWER_TICKET, "무한의 탑 입장권");
        m.put(KEY_TOWER_REVIVE_TICKET, "무한의 탑 부활 티켓");
        m.put(KEY_WAVE_HORN, "도전장의 뿔피리");
        m.put(KEY_EXP_BOTTLE, "경험의 병");
        m.put(KEY_PHANTOM_MEMBRANE, "팬텀 막");
        m.put(KEY_ANCIENT_DEBRIS, "고대 잔해");
        m.put(KEY_EGO_FRAGMENT, "에고 파편");
        m.put(KEY_EGO_AWAKENING_STONE, "각성석");
        m.put(KEY_BOSS_MATERIAL, "보스 전용 강화재료");
        return Map.copyOf(m);
    }

    /** 일반 판매 품목 10종 중 하나인지 (희귀 보스 재료·에고 선택 교환권은 false). */
    public static boolean isKnownItem(String itemId) {
        return itemId != null && NORMAL_KEYS.contains(itemId.toLowerCase(Locale.ROOT));
    }

    /** 품목 종류의 기본 표시 이름(MiniMessage). */
    public static String displayName(String itemId) {
        if (itemId == null) {
            return "";
        }
        return DISPLAY_NAMES.getOrDefault(itemId.toLowerCase(Locale.ROOT), "");
    }

    /** 메시지·명령어 정보용 평문 이름. 희귀 보스 재료는 RoyMob 이 있으면 그 재료 이름을 씁니다. */
    public static String plainName(RoyRPGPlugin plugin, TraderOffer offer) {
        if (offer == null) {
            return "";
        }
        if (offer.rare() || KEY_BOSS_MATERIAL.equals(offer.itemId())) {
            String bossId = offer.bossId();
            if (bossId != null && !bossId.isBlank() && RoyMobHook.available()) {
                try {
                    String plain = RoyMobHook.materialPlainName(bossId);
                    if (plain != null && !plain.isBlank()) {
                        return plain;
                    }
                } catch (RuntimeException | LinkageError ignored) {
                    // 아래 기본 이름으로 폴백
                }
            }
            return PLAIN_NAMES.get(KEY_BOSS_MATERIAL);
        }
        return PLAIN_NAMES.getOrDefault(offer.itemId().toLowerCase(Locale.ROOT), offer.itemId());
    }

    /**
     * 실제로 지급할 아이템 목록을 만듭니다(인벤토리·대기 보관함으로 그대로 전달).
     * 생성할 수 없으면 빈 목록을 돌려줍니다(호출부에서 코인 미차감 처리).
     */
    public static List<ItemStack> deliveryStacks(RoyRPGPlugin plugin, TraderOffer offer) {
        if (plugin == null || offer == null) {
            return List.of();
        }
        int amount = Math.max(1, offer.amount());
        String itemId = offer.itemId() == null ? "" : offer.itemId().toLowerCase(Locale.ROOT);
        if (KEY_BOSS_MATERIAL.equals(itemId)) {
            String bossId = offer.bossId();
            if (bossId == null || bossId.isBlank() || !RoyMobHook.available()) {
                return List.of();
            }
            ItemStack material = RoyMobHook.createMaterial(bossId, amount);
            return material == null ? List.of() : List.of(material);
        }
        switch (itemId) {
            case KEY_SCROLL -> {
                RoyCorePlugin core = RoyCorePlugin.instanceOrNull();
                PortalItemFactory factory = core == null ? null : core.getPortalItemFactory();
                if (factory == null) {
                    return List.of();
                }
                List<ItemStack> scrolls = factory.createScrolls(amount);
                return scrolls == null ? List.of() : scrolls;
            }
            case KEY_GOLDEN_APPLE -> {
                return vanillaStacks(Material.GOLDEN_APPLE, amount);
            }
            case KEY_TOWER_TICKET -> {
                return TowerItemFactory.createTicketStacks(amount);
            }
            case KEY_TOWER_REVIVE_TICKET -> {
                return TowerItemFactory.createReviveStacks(amount);
            }
            case KEY_WAVE_HORN -> {
                return WaveItemFactory.createStacks(amount);
            }
            case KEY_EXP_BOTTLE -> {
                return vanillaStacks(Material.EXPERIENCE_BOTTLE, amount);
            }
            case KEY_PHANTOM_MEMBRANE -> {
                return vanillaStacks(Material.PHANTOM_MEMBRANE, amount);
            }
            case KEY_ANCIENT_DEBRIS -> {
                return vanillaStacks(Material.ANCIENT_DEBRIS, amount);
            }
            case KEY_EGO_FRAGMENT -> {
                return egoStacks(plugin, EgoItemFactory.ITEM_FRAGMENT, amount);
            }
            case KEY_EGO_AWAKENING_STONE -> {
                return egoStacks(plugin, EgoItemFactory.ITEM_STONE, amount);
            }
            default -> {
                return List.of();
            }
        }
    }

    private static List<ItemStack> vanillaStacks(Material material, int amount) {
        if (material == null || amount <= 0) {
            return List.of();
        }
        ItemStack prototype = new ItemStack(material, 1);
        return ItemUtil.splitStack(prototype, amount, Math.max(1, material.getMaxStackSize()));
    }

    private static List<ItemStack> egoStacks(RoyRPGPlugin plugin, String type, int amount) {
        EgoService ego = plugin.egoService();
        if (ego == null || ego.items() == null) {
            return List.of();
        }
        List<ItemStack> stacks = ego.items().createItemStacks(type, amount);
        return stacks == null ? List.of() : stacks;
    }

    /**
     * GUI 에 표시할 기본 아이콘(수량·이름 포함). 실제 지급 아이템의 복제본을 쓰되,
     * 바닐라 아이템은 한글 표시 이름을 입히고, 수량은 스택 한도를 넘지 않게 보여 줍니다.
     */
    public static ItemStack iconBase(RoyRPGPlugin plugin, TraderOffer offer) {
        List<ItemStack> delivery = deliveryStacks(plugin, offer);
        if (delivery != null && !delivery.isEmpty() && delivery.get(0) != null) {
            ItemStack icon = delivery.get(0).clone();
            int maxStack = Math.max(1, icon.getType().getMaxStackSize());
            icon.setAmount(Math.max(1, Math.min(maxStack, offer.amount())));
            String itemId = offer.itemId() == null ? "" : offer.itemId().toLowerCase(Locale.ROOT);
            if (VANILLA_MATERIALS.containsKey(itemId)) {
                ItemMeta meta = icon.getItemMeta();
                if (meta != null) {
                    Component name = Msg.parse(displayName(itemId), Map.of());
                    meta.displayName(name);
                    icon.setItemMeta(meta);
                }
            }
            return icon;
        }
        // 폴백 아이콘 — 희귀 재료(RoyMob 미설치 등)나 팩토리 미준비 상태에서도 GUI 가 깨지지 않게 합니다.
        String itemId = offer.itemId() == null ? "" : offer.itemId().toLowerCase(Locale.ROOT);
        Material fallbackMaterial = VANILLA_MATERIALS.getOrDefault(itemId,
                KEY_BOSS_MATERIAL.equals(itemId) ? Material.PRISMARINE_CRYSTALS : Material.CHEST);
        String name = displayName(itemId);
        return ItemUtil.create(fallbackMaterial, Math.max(1, Math.min(64, offer.amount())),
                name.isBlank() ? "<white>상품</white>" : name,
                List.of("<red>이 상품은 지금 사용할 수 없습니다.</red>"), false, -1, false, Map.of());
    }
}
