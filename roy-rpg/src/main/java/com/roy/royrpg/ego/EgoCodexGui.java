package com.roy.royrpg.ego;

import com.roy.roycore.util.ItemUtil;
import com.roy.royrpg.RoyRPGPlugin;
import com.roy.royrpg.config.RpgConfig;
import com.roy.royrpg.util.Msg;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

/**
 * 0.13.0 에고 무기 도감 GUI (/royrpg ego codex · 대장장이 GUI의 📖 도감 버튼).
 *
 * <ul>
 *   <li><b>도감 본화면</b>(27칸): config에서 활성화된 에고 무기를 {@link EgoWeapon#values()} 순서로 자동 순회해
 *       {@code item_model(tier0)} 아이콘으로 표시합니다. 로어에 착용 조건(Lv)·사거리·기본/5강 공격력·공속·
 *       패시브·좌클릭/우클릭 스킬명과 설명·쿨타임·각성 효과를 정리합니다.</li>
 *   <li><b>외형 미리보기</b>(27칸): 무기 아이콘을 클릭하면 t0(0~2강) · t1(3~4강) · t2(5강) 3단계 외형을
 *       각각의 {@code item_model}로 보여 줍니다. [◀ 도감으로 돌아가기] 버튼 포함.</li>
 * </ul>
 *
 * <p>표시 수치는 모두 config({@code ego.weapons.<id>.*})에서 읽으므로 밸런스 수치를 바꾸면 도감도 따라갑니다.</p>
 */
public final class EgoCodexGui implements Listener {
    public static final int SIZE = 27;
    public static final int SLOT_INFO = 4;
    /** 도감 본화면 무기 슬롯 (활성 무기를 EgoWeapon.values() 순서로 최대 5개). */
    public static final int[] SLOT_WEAPONS = {11, 12, 13, 14, 15};
    public static final int SLOT_CLOSE = 22;
    /** 외형 미리보기 3단계 슬롯 — index 0 = t0(0~2강) · 1 = t1(3~4강) · 2 = t2(5강). */
    public static final int[] SLOT_TIERS = {11, 13, 15};
    public static final int SLOT_PREVIEW_BACK = 18;
    public static final int SLOT_PREVIEW_CLOSE = 22;

    private static final Material FILLER = Material.GRAY_STAINED_GLASS_PANE;
    private static final String SEPARATOR = "<dark_gray>──────────────</dark_gray>";
    public static final String TITLE_PLAIN = "📖 에고 무기 도감";
    private static final String TITLE = "<gradient:#f59e0b:#f97316><bold>📖 에고 무기 도감</bold></gradient> <gray>· 등록 무기 {count}종</gray>";
    private static final String PREVIEW_TITLE = "<gradient:#f59e0b:#f97316><bold>📖 외형 미리보기</bold></gradient> <gray>· {item}</gray>";

    /** 도감 본화면 홀더. */
    public static final class CodexHolder implements InventoryHolder {
        private Inventory inventory;

        void setInventory(Inventory inventory) {
            this.inventory = inventory;
        }

        @Override
        public Inventory getInventory() {
            return Objects.requireNonNull(inventory, "inventory");
        }
    }

    /** 외형 미리보기 홀더 (무기 ID 보관). */
    public static final class PreviewHolder implements InventoryHolder {
        private final String egoId;
        private Inventory inventory;

        public PreviewHolder(String egoId) {
            this.egoId = egoId;
        }

        public String egoId() {
            return egoId;
        }

        void setInventory(Inventory inventory) {
            this.inventory = inventory;
        }

        @Override
        public Inventory getInventory() {
            return Objects.requireNonNull(inventory, "inventory");
        }
    }

    private final RoyRPGPlugin plugin;
    private final EgoService ego;

    public EgoCodexGui(RoyRPGPlugin plugin, EgoService ego) {
        this.plugin = plugin;
        this.ego = ego;
    }

    private RpgConfig cfg() {
        return plugin.rpgConfig();
    }

    public void open(Player player) {
        if (player == null) {
            return;
        }
        player.openInventory(createMainInventory());
    }

    public void openPreview(Player player, String egoId) {
        if (player == null) {
            return;
        }
        player.openInventory(createPreviewInventory(egoId));
    }

    /** config에서 활성화된 에고 무기를 EgoWeapon.values() 순서로 반환합니다 (도감 자동 순회). */
    public List<EgoWeapon> enabledWeapons() {
        List<EgoWeapon> list = new ArrayList<>();
        for (EgoWeapon def : EgoWeapon.values()) {
            if (cfg().egoWeaponEnabled(def.id())) {
                list.add(def);
            }
        }
        return list;
    }

    /** 슬롯에 해당하는 에고 ID (도감 본화면, 없으면 null). */
    public String weaponIdForSlot(int slot) {
        List<EgoWeapon> weapons = enabledWeapons();
        for (int i = 0; i < SLOT_WEAPONS.length && i < weapons.size(); i++) {
            if (SLOT_WEAPONS[i] == slot) {
                return weapons.get(i).id();
            }
        }
        return null;
    }

    // ------------------------------------------------------------------
    // 본화면
    // ------------------------------------------------------------------

    public Inventory createMainInventory() {
        CodexHolder holder = new CodexHolder();
        List<EgoWeapon> weapons = enabledWeapons();
        Inventory inventory = Bukkit.createInventory(holder, SIZE,
                Msg.parse(TITLE, Map.of("count", String.valueOf(weapons.size()))));
        holder.setInventory(inventory);
        ItemStack filler = ItemUtil.create(FILLER, 1, " ", List.of(), false, -1, false, Map.of());
        for (int i = 0; i < SIZE; i++) {
            inventory.setItem(i, filler);
        }
        inventory.setItem(SLOT_INFO, ItemUtil.create(Material.WRITTEN_BOOK, 1,
                "<gold><bold>📖 에고 무기 도감</bold></gold>",
                List.of("<gray>등록된 에고 무기 <white>" + weapons.size() + "종</white>의 능력치와 스킬을 한눈에 봅니다.</gray>",
                        "<gray>무기를 <yellow>클릭</yellow>하면 <white>t0 / t1 / t2</white> 3단계 외형 미리보기로 이동합니다.</gray>",
                        SEPARATOR,
                        "<dark_gray>수치는 config(ego.weapons.*)에서 실시간으로 읽습니다.</dark_gray>",
                        "<dark_gray>외형은 리소스팩 resourcepack-v2.2.1 적용 시 표시됩니다.</dark_gray>"),
                false, -1, false, Map.of()));
        for (int i = 0; i < SLOT_WEAPONS.length && i < weapons.size(); i++) {
            EgoWeapon def = weapons.get(i);
            String egoId = def.id();
            ItemStack icon = ItemUtil.create(cfg().egoSwordMaterial(egoId), 1,
                    cfg().egoSwordName(egoId),
                    buildCodexLore(egoId), false, -1, false, Map.of());
            applyItemModel(icon, cfg().egoItemModel(egoId, 0));
            inventory.setItem(SLOT_WEAPONS[i], icon);
        }
        inventory.setItem(SLOT_CLOSE, ItemUtil.create(Material.BARRIER, 1, "<gray>닫기</gray>",
                List.of("<dark_gray>에고 무기 도감을 닫습니다.</dark_gray>"), false, -1, false, Map.of()));
        return inventory;
    }

    /** 도감 아이콘 로어 — 착용 조건(Lv)·사거리·기본/5강 공격력·공속·패시브·스킬·쿨타임·각성 효과. */
    public List<String> buildCodexLore(String egoId) {
        RpgConfig c = cfg();
        EgoWeapon def = EgoWeapon.byId(egoId);
        String id = def.id();
        int max = c.egoMaxLevel(id);
        int required = c.egoRequiredLevel(id);
        double reach = c.egoReachBonus(id);
        List<String> lore = new ArrayList<>();

        lore.add("<dark_gray>에고 무기 · " + elementLabel(def) + " · " + def.categoryLabel() + "</dark_gray>");
        lore.add("<gray>착용 조건: <yellow>" + def.categoryLabel() + " 숙련도 Lv." + required + "</yellow> 이상</gray>");
        if (reach > 0.0) {
            lore.add("<gray>사거리: <yellow>+" + trim2(reach) + "블록</yellow></gray>");
        } else if (def.isBow()) {
            lore.add("<gray>사거리: <white>활 기본 사거리</white> <dark_gray>(근접 사거리 보너스 없음)</dark_gray></gray>");
        } else {
            lore.add("<gray>사거리: <white>기본</white></gray>");
        }

        // 공격력 · 공속 (0강 → 최대 강화)
        if (def.isBow()) {
            lore.add("<gray>공격력: <white>활 드로우 비례</white> <dark_gray>(추가 피해 없음)</dark_gray> → <gold>" + max + "강 보너스 +"
                    + c.egoAttackBonusAt(id, max) + "</gold></gray>");
            lore.add("<gray>공속: <white>활 시위 당기기(차지)</white></gray>");
        } else {
            double[] base = attackProfile(id, 0);
            double[] top = attackProfile(id, max);
            lore.add("<gray>공격력: <red>" + trim2(base[0]) + "</red> → <gold>" + max + "강 " + trim2(top[0]) + "</gold>"
                    + " <dark_gray>(강화 누적 +" + c.egoAttackBonusAt(id, max) + ")</dark_gray></gray>");
            lore.add("<gray>공속: <white>" + trim2(base[1]) + "회/초</white></gray>");
        }

        lore.add(SEPARATOR);
        lore.add("<gold>패시브</gold> <gray>" + passiveText(def) + "</gray>");
        lore.add("<gold>[좌클릭] " + ego.items().skillDisplayName(def.skillFirst()) + "</gold> <gray>— "
                + skillText(id, def.skillFirst()) + " · 쿨타임 " + trim2(c.egoSkillCooldownSeconds(id, def.skillFirst())) + "초</gray>");
        String secondKey = def.isBow() ? "Shift+좌클릭" : "우클릭";
        lore.add("<gold>[" + secondKey + "] " + ego.items().skillDisplayName(def.skillSecond()) + "</gold> <gray>— "
                + skillText(id, def.skillSecond()) + " · 쿨타임 " + trim2(c.egoSkillCooldownSeconds(id, def.skillSecond())) + "초</gray>");

        lore.add(SEPARATOR);
        lore.add("<light_purple><bold>각성 효과</bold></light_purple>");
        lore.add("<gray>3강 각성: 외형 1단계(t1) · 반짝임(glint) + 오라 강화</gray>");
        lore.add("<gray>5강 최종 각성: 외형 2단계(t2) · 누적 공격력 <red>+" + c.egoAttackBonusAt(id, max)
                + "</red> · 스킬 쿨타임 <aqua>-" + cooldownReductionPercent(id, max) + "%</aqua></gray>");
        int stoneCost = c.egoEnhanceStoneCost(id);
        if (EgoEnhanceRequirement.isLegacyMode(c)) {
            lore.add("<gold>강화 재료</gold> <gray>각성석 " + stoneCost + "개 (최대 " + max + "강 · 실패 시 단계 유지)</gray>");
            if (com.roy.royrpg.mob.RoyMobHook.replaceAwakeningStone()) {
                lore.add("<dark_gray>전용 강화재료로 대체 가능 (legacy)</dark_gray>");
            }
        } else {
            lore.add("<gold>강화 재료</gold> <gray>1~3강: <white>각성석 " + stoneCost + "개</white></gray>");
            String bossMat = EgoEnhanceRequirement.bossMaterialDisplayName(c, id);
            if (bossMat.isBlank()) {
                lore.add("<gray>4~5강 재료: <white>각성석 " + stoneCost + "개</white> <dark_gray>(전용 보스 없음)</dark_gray></gray>");
            } else if (EgoEnhanceRequirement.bossMaterialActive(c, id)) {
                lore.add("<gray>4~5강 재료: <yellow>" + bossMat + "</yellow> <dark_gray>" + stoneCost + "개 전용</dark_gray></gray>");
            } else {
                lore.add("<gray>4~5강 재료: <yellow>" + bossMat + "</yellow> <dark_gray>(RoyMob 미설치 → 각성석)</dark_gray></gray>");
            }
            lore.add("<dark_gray>강화 모루에서 시도 (최대 " + max + "강 · 실패 시 단계 유지 · 재료는 시도 시 소모)</dark_gray>");
        }
        lore.add("<yellow>▶ 클릭: t0 / t1 / t2 외형 미리보기</yellow>");
        return lore;
    }

    /**
     * 표시용 공격력/공속 — [0] = 표시 공격력(0강·해당 단계), [1] = 초당 공격 횟수.
     * 바닐라 재료 기본값(네더라이트 검 8 · 도끼 10 · 속도 1.6/1.0) + config 추가 피해 + 강화 누적.
     * 진천은 전용 모디파이어(플레이어 기본 1 + damage-modifier, 4.0 + attack-speed-modifier)를 그대로 씁니다.
     */
    public double[] attackProfile(String egoId, int level) {
        RpgConfig c = cfg();
        EgoWeapon def = EgoWeapon.byId(egoId);
        double baseDamage;
        double speed;
        switch (def) {
            case THUNDER_AXE -> {
                baseDamage = 10.0; // 네더라이트 도끼
                speed = 1.0;
            }
            case JINCHEON -> {
                baseDamage = 1.0 + c.egoWeaponDouble(egoId, "attack.damage-modifier", 11.0);
                speed = 4.0 + c.egoWeaponDouble(egoId, "attack.attack-speed-modifier", -3.12);
            }
            case FROST_BOW -> {
                baseDamage = 0.0;
                speed = 0.0;
            }
            default -> {
                baseDamage = 8.0; // 네더라이트 검 (적염도 · 갓이터)
                speed = 1.6;
            }
        }
        double damage = baseDamage + c.egoAttackBonusDamage(egoId) + c.egoAttackBonusAt(egoId, level);
        return new double[]{damage, speed};
    }

    private int cooldownReductionPercent(String egoId, int level) {
        return (int) Math.round((1.0 - cfg().egoCooldownMultiplier(egoId, level)) * 100.0);
    }

    private static String elementLabel(EgoWeapon def) {
        return switch (def) {
            case FLAME_SWORD -> "화염";
            case THUNDER_AXE -> "번개";
            case FROST_BOW -> "냉기";
            case JINCHEON -> "강철";
            case GOD_EATER -> "어둠";
        };
    }

    private String passiveText(EgoWeapon def) {
        RpgConfig c = cfg();
        String id = def.id();
        return switch (def) {
            case FLAME_SWORD -> "평타 화염 속성 — 발화 " + trim2(c.egoAttackFireTicks(id) * 0.05) + "초 + 추가 피해 +"
                    + trim2(c.egoAttackBonusDamage(id));
            case THUNDER_AXE -> "평타 감전 — 둔화 " + trim2(c.egoWeaponInt(id, "attack.shock-ticks", 12) * 0.05) + "초 + 추가 피해 +"
                    + trim2(c.egoAttackBonusDamage(id));
            case FROST_BOW -> "화살 불필요(자체 무한) · 투사체 속도 ×" + trim2(c.egoWeaponDouble(id, "attack.projectile-speed-multiplier", 1.25))
                    + " · 착탄 시 둔화 " + trim2(c.egoWeaponInt(id, "attack.slow-ticks", 40) * 0.05) + "초";
            case JINCHEON -> "느린 공속 · 높은 한 방 · 방어 " + trim2(c.egoWeaponDouble(id, "attack.armor-ignore-ratio", 0.30) * 100.0)
                    + "% 무시 · 휩쓸기(반경 " + trim2(c.egoWeaponDouble(id, "attack.sweep-radius", 2.5)) + " · "
                    + trim2(c.egoWeaponDouble(id, "attack.sweep-damage-ratio", 0.35) * 100.0) + "%) · 보조손 봉인";
            case GOD_EATER -> "평타 나약함 + 둔화 " + trim2(c.egoWeaponInt(id, "attack.weakness-ticks", 50) * 0.05)
                    + "초 · 나약함 대상 +" + trim2((Math.max(1.0, c.egoWeaponDouble(id, "attack.weakness-bonus-multiplier", 1.10)) - 1.0) * 100.0)
                    + "% 추가 피해";
        };
    }

    private String skillText(String egoId, String skillKey) {
        RpgConfig c = cfg();
        String key = EgoSkillService.normalizeSkillKey(skillKey);
        return switch (key) {
            case RpgConfig.EGO_SKILL_FLAME_PATH -> "전방 " + trim2(c.egoSkillDouble(egoId, key, "length", 5.0)) + "블록 불길 장판 "
                    + trim2(c.egoSkillDouble(egoId, key, "duration-seconds", 3.0)) + "초 · 틱당 "
                    + trim2(c.egoSkillDouble(egoId, key, "damage-per-tick", 1.5)) + " 피해 · 발화";
            case RpgConfig.EGO_SKILL_FLAME_WHIRLWIND -> "반경 " + trim2(c.egoSkillDouble(egoId, key, "radius", 3.5)) + "블록 "
                    + c.egoSkillInt(egoId, key, "rotations", 3) + "바퀴 휘두르기 "
                    + trim2(c.egoSkillDouble(egoId, key, "duration-seconds", 2.5)) + "초 · 틱당 "
                    + trim2(c.egoSkillDouble(egoId, key, "damage-per-tick", 2.0)) + " 피해 (Shift로 취소)";
            case RpgConfig.EGO_SKILL_CHAIN_LIGHTNING -> "최대 " + c.egoSkillInt(egoId, key, "max-targets", 4) + "명 연쇄 번개 · 피해 "
                    + trim2(c.egoSkillDouble(egoId, key, "damage", 5.0)) + " (연쇄마다 85%) · 짧은 둔화";
            case RpgConfig.EGO_SKILL_THUNDER_STRIKE -> "바라보는 곳(" + trim2(c.egoSkillDouble(egoId, key, "range", 12.0)) + "블록)에 벼락 · 반경 "
                    + trim2(c.egoSkillDouble(egoId, key, "radius", 3.0)) + " · 피해 " + trim2(c.egoSkillDouble(egoId, key, "damage", 8.0)) + " · 둔화";
            case RpgConfig.EGO_SKILL_FROST_BURST -> "조준선 냉기 광선 " + c.egoSkillInt(egoId, key, "shots", 3) + "연발 · 피해 "
                    + trim2(c.egoSkillDouble(egoId, key, "damage", 6.0)) + " × " + c.egoSkillInt(egoId, key, "shots", 3) + " · 둔화";
            case RpgConfig.EGO_SKILL_FROST_FIELD -> "명중 지점에 " + trim2(c.egoSkillDouble(egoId, key, "duration-seconds", 3.5))
                    + "초 서리 장판(반경 " + trim2(c.egoSkillDouble(egoId, key, "radius", 3.0)) + ") · 틱당 "
                    + trim2(c.egoSkillDouble(egoId, key, "damage-per-tick", 1.0)) + " 피해 · 대폭 둔화";
            case RpgConfig.EGO_SKILL_SHOCKWAVE -> "주변 " + trim2(c.egoSkillDouble(egoId, key, "radius", 4.0)) + "블록 적 전체 넉백 + 피해 "
                    + trim2(c.egoSkillDouble(egoId, key, "damage", 6.0)) + " · 방어 무시";
            case RpgConfig.EGO_SKILL_CHEONBUNG -> "주변 " + trim2(c.egoSkillDouble(egoId, key, "radius", 4.5)) + "블록 "
                    + trim2(c.egoSkillDouble(egoId, key, "duration-seconds", 3.0)) + "초 도트 피해(틱당 "
                    + trim2(c.egoSkillDouble(egoId, key, "damage-per-tick", 1.5)) + ") + 중심 끌어당김";
            case RpgConfig.EGO_SKILL_CORROSIVE_SLASH -> "전방 " + trim2(c.egoSkillDouble(egoId, key, "range", 5.0)) + "블록 부채꼴("
                    + trim2(c.egoSkillDouble(egoId, key, "arc-degrees", 100.0)) + "°) · 피해 " + trim2(c.egoSkillDouble(egoId, key, "damage", 4.0))
                    + " · 시듬 " + trim2(c.egoSkillInt(egoId, key, "wither-ticks", 90) * 0.05) + "초";
            case RpgConfig.EGO_SKILL_DEVOUR -> "갓이터로 입힌 피해의 " + trim2(c.egoSkillDouble(egoId, key, "lifesteal-ratio", 0.15) * 100.0)
                    + "% 누적 → 최대 " + trim2(c.egoSkillDouble(egoId, key, "max-stored-heal", 20.0)) + " HP 회복 후 초기화";
            default -> "에고 전용 스킬";
        };
    }

    // ------------------------------------------------------------------
    // 외형 미리보기 (t0 / t1 / t2)
    // ------------------------------------------------------------------

    public Inventory createPreviewInventory(String egoId) {
        EgoWeapon def = EgoWeapon.byId(egoId);
        String id = def.id();
        PreviewHolder holder = new PreviewHolder(id);
        String plainName = ego.items().swordPlainName(id);
        Inventory inventory = Bukkit.createInventory(holder, SIZE,
                Msg.parse(PREVIEW_TITLE, Map.of("item", plainName)));
        holder.setInventory(inventory);
        ItemStack filler = ItemUtil.create(FILLER, 1, " ", List.of(), false, -1, false, Map.of());
        for (int i = 0; i < SIZE; i++) {
            inventory.setItem(i, filler);
        }
        int max = cfg().egoMaxLevel(id);
        String cumulative = "<gray>누적 공격력 <red>+" + cfg().egoAttackBonusAt(id, max) + "</red> · 스킬 쿨타임 <aqua>-"
                + cooldownReductionPercent(id, max) + "%</aqua></gray>";
        String[] tierLabels = {"0 ~ 2강 외형", "3 ~ 4강 외형 · 각성 1단계", max + "강 외형 · 최종 각성"};
        List<List<String>> tierLore = List.of(
                List.of("<gray>적용 강화 단계: <white>0 ~ 2강</white></gray>",
                        "<gray>기본 외형 — 반짝임(glint)·오라 없음</gray>",
                        "<gray>누적 공격력: <red>+" + cfg().egoAttackBonusAt(id, 0) + "</red></gray>",
                        "<dark_gray>item_model: " + cfg().egoItemModel(id, 0) + "</dark_gray>"),
                List.of("<gray>적용 강화 단계: <white>3 ~ 4강</white></gray>",
                        "<gray>3강부터 반짝임(glint)과 오라가 켜집니다.</gray>",
                        "<gray>3강 누적 공격력: <red>+" + cfg().egoAttackBonusAt(id, 3) + "</red> · 쿨타임 <aqua>-"
                                + cooldownReductionPercent(id, 3) + "%</aqua></gray>",
                        "<dark_gray>item_model: " + cfg().egoItemModel(id, 1) + "</dark_gray>"),
                List.of("<gray>적용 강화 단계: <white>" + max + "강</white> · 최종 각성</gray>",
                        cumulative,
                        "<dark_gray>item_model: " + cfg().egoItemModel(id, 2) + "</dark_gray>"));
        for (int tier = 0; tier < 3; tier++) {
            ItemStack icon = ItemUtil.create(cfg().egoSwordMaterial(id), 1,
                    cfg().egoSwordName(id) + " <gray>· " + tierLabels[tier] + "</gray>",
                    tierLore.get(tier), tier >= 1, -1, false, Map.of());
            applyItemModel(icon, cfg().egoItemModel(id, tier));
            inventory.setItem(SLOT_TIERS[tier], icon);
        }
        inventory.setItem(SLOT_PREVIEW_BACK, ItemUtil.create(Material.ARROW, 1, "<yellow>◀ 도감으로 돌아가기</yellow>",
                List.of("<gray>에고 무기 도감 목록으로 돌아갑니다.</gray>"), false, -1, false, Map.of()));
        inventory.setItem(SLOT_PREVIEW_CLOSE, ItemUtil.create(Material.BARRIER, 1, "<gray>닫기</gray>",
                List.of("<dark_gray>외형 미리보기를 닫습니다.</dark_gray>"), false, -1, false, Map.of()));
        return inventory;
    }

    private static void applyItemModel(ItemStack stack, String modelKey) {
        if (stack == null || modelKey == null || modelKey.isBlank()) {
            return;
        }
        NamespacedKey key = NamespacedKey.fromString(modelKey.trim());
        ItemMeta meta = stack.getItemMeta();
        if (key != null && meta != null) {
            meta.setItemModel(key);
            stack.setItemMeta(meta);
        }
    }

    /** 소수 둘째 자리까지 표시하고 뒤쪽 0은 정리합니다 (10.0 · 1.6 · 0.88). */
    static String trim2(double value) {
        String s = String.format(Locale.ROOT, "%.2f", value);
        while (s.endsWith("0")) {
            s = s.substring(0, s.length() - 1);
        }
        if (s.endsWith(".")) {
            s = s + "0";
        }
        return s;
    }

    // ------------------------------------------------------------------
    // Events
    // ------------------------------------------------------------------

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onInventoryClick(InventoryClickEvent event) {
        Inventory top = event.getView().getTopInventory();
        InventoryHolder holder = top.getHolder();
        if (!(holder instanceof CodexHolder) && !(holder instanceof PreviewHolder)) {
            return;
        }
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        handleClick(player, top, event.getRawSlot());
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onInventoryDrag(InventoryDragEvent event) {
        InventoryHolder holder = event.getView().getTopInventory().getHolder();
        if (holder instanceof CodexHolder || holder instanceof PreviewHolder) {
            event.setCancelled(true);
        }
    }

    /** 슬롯 클릭 처리 (자동 검증에서 직접 호출 가능). */
    public boolean handleClick(Player player, Inventory inventory, int slot) {
        if (player == null || inventory == null) {
            return false;
        }
        InventoryHolder holder = inventory.getHolder();
        if (holder instanceof CodexHolder) {
            if (slot == SLOT_CLOSE) {
                player.closeInventory();
                return true;
            }
            String egoId = weaponIdForSlot(slot);
            if (egoId != null) {
                openPreview(player, egoId);
                return true;
            }
            return false;
        }
        if (holder instanceof PreviewHolder preview) {
            if (slot == SLOT_PREVIEW_CLOSE) {
                player.closeInventory();
                return true;
            }
            if (slot == SLOT_PREVIEW_BACK) {
                open(player);
                return true;
            }
            return false;
        }
        return false;
    }
}
