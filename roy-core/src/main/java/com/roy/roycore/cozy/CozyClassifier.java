package com.roy.roycore.cozy;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.bukkit.Material;

/**
 * RoyCore 1.8.0 — 아늑함 블록 분류기.
 *
 * <p>한 블록은 <b>조명 &gt; 가구·수납·작업 &gt; 장식·식물</b> 우선순위로 1범주에만 카운트합니다.
 * 같은 계열(예: 16색 양탄자 → 계열 1종)은 블록이 100개 있어도 1종만 인정합니다.
 * 분류 목록과 구조 계열은 {@code config.yml cozy.categories.*}에서 읽으며, 목록 값은
 * <b>Material 이름</b> 또는 <b>계열 키</b>(예: {@code BED}, {@code POTTED}, {@code CARPET}, {@code SIGN})를
 * 모두 지원합니다.</p>
 *
 * <p>계열 정규화(모든 범주 공통): 16색 접두사 제거, {@code WALL_TORCH→TORCH},
 * {@code SOUL_WALL_TORCH→SOUL_TORCH}, {@code CHIPPED/DAMAGED_ANVIL→ANVIL}, {@code POTTED_*→POTTED},
 * {@code *_SIGN / *_HANGING_SIGN→SIGN}, {@code *_LEAVES→LEAVES}, {@code *_WALL_BANNER→BANNER}.</p>
 *
 * <p>구조 다양성 계열은 추가로 나무 수종별 계열(참나무·자작나무·…), 석재 계열(석벽돌·테라코타·구리·…), 형태
 * 접미사(계단·반 블록·울타리 등)를 하나로 묶습니다. 흙·풀·돌·모래·자갈 같은 지형 블록은 목록에 없어 제외됩니다.</p>
 */
public final class CozyClassifier {
    public enum Category {
        LIGHT("조명"),
        FURNITURE("가구·수납·작업"),
        DECORATION("장식·식물"),
        STRUCTURE("구조 다양성");

        private final String label;

        Category(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    /** 분류 결과 — 어느 범주에 어떤 계열로 카운트되는지. */
    public record Kind(Category category, String family) {
    }

    /** 16색 접두사(제거 대상). */
    public static final List<String> COLOR_PREFIXES = List.of(
            "LIGHT_GRAY_", "LIGHT_BLUE_", "WHITE_", "ORANGE_", "MAGENTA_", "YELLOW_", "LIME_", "PINK_",
            "GRAY_", "CYAN_", "PURPLE_", "BLUE_", "BROWN_", "GREEN_", "RED_", "BLACK_");

    /** 구조 계열 접두사(색 접두사 + 가공 접두사). 여러 번 적용합니다. */
    private static final List<String> STRUCTURE_PREFIXES = buildStructurePrefixes();

    /** 나무 수종 계열(긴 이름 먼저). */
    private static final List<String> WOOD_SPECIES = List.of(
            "DARK_OAK", "PALE_OAK", "MANGROVE", "SPRUCE", "JUNGLE", "ACACIA", "BIRCH", "CHERRY",
            "BAMBOO", "CRIMSON", "WARPED", "OAK");

    /** 나무 수종 뒤에 붙는 건축 형태. */
    private static final Set<String> WOOD_SHAPES = Set.of(
            "PLANKS", "LOG", "WOOD", "STEM", "HYPHAE", "STAIRS", "SLAB", "FENCE", "FENCE_GATE",
            "DOOR", "TRAPDOOR", "PRESSURE_PLATE", "BUTTON", "MOSAIC");

    /** 구조 계열에서 떼어내는 형태 접미사. */
    private static final List<String> STRUCTURE_SUFFIXES = List.of(
            "_PRESSURE_PLATE", "_FENCE_GATE", "_TRAPDOOR", "_STAIRS", "_FENCE", "_BUTTON",
            "_PLANKS", "_PILLAR", "_MOSAIC", "_SLAB", "_DOOR", "_WALL", "_BLOCK", "_STEM", "_HYPHAE",
            "_WOOD", "_LOG");

    /** 기본 조명 목록 (config cozy.categories.light 없을 때). */
    public static final List<String> DEFAULT_LIGHT = List.of(
            "TORCH", "WALL_TORCH", "SOUL_TORCH", "SOUL_WALL_TORCH", "LANTERN", "SOUL_LANTERN",
            "CAMPFIRE", "SOUL_CAMPFIRE", "CANDLE", "GLOWSTONE", "SEA_LANTERN", "SHROOMLIGHT",
            "REDSTONE_LAMP", "END_ROD", "OCHRE_FROGLIGHT", "VERDANT_FROGLIGHT", "PEARLESCENT_FROGLIGHT",
            "JACK_O_LANTERN");

    /** 기본 가구·수납·작업 목록. */
    public static final List<String> DEFAULT_FURNITURE = List.of(
            "BED", "CHEST", "TRAPPED_CHEST", "BARREL", "CRAFTING_TABLE", "FURNACE", "BLAST_FURNACE",
            "SMOKER", "CAULDRON", "WATER_CAULDRON", "BOOKSHELF", "CHISELED_BOOKSHELF", "LECTERN",
            "ANVIL", "CHIPPED_ANVIL", "DAMAGED_ANVIL", "SMITHING_TABLE", "GRINDSTONE", "STONECUTTER",
            "LOOM", "CARTOGRAPHY_TABLE", "FLETCHING_TABLE", "COMPOSTER", "JUKEBOX", "NOTE_BLOCK",
            "BREWING_STAND", "ENCHANTING_TABLE", "ENDER_CHEST", "RESPAWN_ANCHOR", "LODESTONE", "SHULKER_BOX");

    /** 기본 장식·식물 목록. */
    public static final List<String> DEFAULT_DECORATION = List.of(
            "DANDELION", "POPPY", "BLUE_ORCHID", "ALLIUM", "AZURE_BLUET", "RED_TULIP", "ORANGE_TULIP",
            "WHITE_TULIP", "PINK_TULIP", "OXEYE_DAISY", "CORNFLOWER", "LILY_OF_THE_VALLEY", "SUNFLOWER",
            "LILAC", "ROSE_BUSH", "PEONY", "FLOWER_POT", "POTTED", "CARPET", "BANNER", "GLASS",
            "STAINED_GLASS", "GLASS_PANE", "STAINED_GLASS_PANE", "LADDER", "IRON_CHAIN", "DECORATED_POT",
            "SIGN", "LEAVES");

    /** 기본 구조 다양성 계열(계열 키). 지형 블록(흙·풀·돌·모래·자갈 등)은 없습니다. */
    public static final List<String> DEFAULT_STRUCTURE = List.of(
            "OAK", "SPRUCE", "BIRCH", "JUNGLE", "ACACIA", "DARK_OAK", "MANGROVE", "CHERRY", "PALE_OAK",
            "BAMBOO", "CRIMSON", "WARPED", "STONE_BRICK", "BRICK", "MUD_BRICK", "RESIN_BRICK",
            "NETHER_BRICK", "END_STONE_BRICK", "DEEPSLATE_BRICK", "DEEPSLATE_TILE", "PRISMARINE",
            "PRISMARINE_BRICK", "DARK_PRISMARINE", "SANDSTONE", "QUARTZ", "QUARTZ_BRICK", "PURPUR",
            "BLACKSTONE", "BLACKSTONE_BRICK", "BASALT", "TERRACOTTA", "GLAZED_TERRACOTTA", "CONCRETE",
            "COPPER", "TUFF", "TUFF_BRICK");

    /** 기본 장식 엔티티(내용물·장비가 있을 때만 1종으로 카운트). */
    public static final List<String> DEFAULT_DECORATION_ENTITIES = List.of(
            "ITEM_FRAME", "GLOW_ITEM_FRAME", "ARMOR_STAND");

    private final Set<String> lightFamilies;
    private final Set<String> furnitureFamilies;
    private final Set<String> decorationFamilies;
    private final Set<String> structureSeeds;
    private final Set<String> decorationEntities;

    public CozyClassifier(Collection<String> light, Collection<String> furniture, Collection<String> decoration,
                          Collection<String> structure, Collection<String> decorationEntities) {
        this.lightFamilies = toFamilySet(light == null || light.isEmpty() ? DEFAULT_LIGHT : light);
        this.furnitureFamilies = toFamilySet(furniture == null || furniture.isEmpty() ? DEFAULT_FURNITURE : furniture);
        this.decorationFamilies = toFamilySet(decoration == null || decoration.isEmpty() ? DEFAULT_DECORATION : decoration);
        this.structureSeeds = toKeySet(structure == null || structure.isEmpty() ? DEFAULT_STRUCTURE : structure);
        this.decorationEntities = toKeySet(decorationEntities == null || decorationEntities.isEmpty()
                ? DEFAULT_DECORATION_ENTITIES : decorationEntities);
    }

    public static CozyClassifier defaults() {
        return new CozyClassifier(DEFAULT_LIGHT, DEFAULT_FURNITURE, DEFAULT_DECORATION, DEFAULT_STRUCTURE,
                DEFAULT_DECORATION_ENTITIES);
    }

    private static List<String> buildStructurePrefixes() {
        List<String> list = new ArrayList<>(COLOR_PREFIXES);
        list.addAll(List.of("STRIPPED_", "WAXED_", "OXIDIZED_", "WEATHERED_", "EXPOSED_", "MOSSY_", "CRACKED_",
                "CHISELED_", "POLISHED_", "SMOOTH_", "CUT_", "COBBLED_"));
        return List.copyOf(list);
    }

    /**
     * 목록 항목 → 계열 키 집합. Material 이름은 계열 정규화해서 넣고, Material 이 아닌 값(예: BED, POTTED)은
     * 그대로 계열 키로 인정합니다.
     */
    public static Set<String> toFamilySet(Collection<String> entries) {
        Set<String> set = new LinkedHashSet<>();
        for (String entry : entries) {
            if (entry == null || entry.isBlank()) {
                continue;
            }
            String trimmed = entry.trim();
            Material material = Material.matchMaterial(trimmed);
            if (material != null) {
                set.add(baseFamily(material.name()));
            } else {
                set.add(trimmed.toUpperCase(Locale.ROOT));
            }
        }
        return set;
    }

    private static Set<String> toKeySet(Collection<String> entries) {
        Set<String> set = new LinkedHashSet<>();
        for (String entry : entries) {
            if (entry != null && !entry.isBlank()) {
                set.add(entry.trim().toUpperCase(Locale.ROOT));
            }
        }
        return set;
    }

    /** 색 접두사 1회 제거(나머지가 비지 않을 때만). */
    public static String stripColorPrefix(String name) {
        if (name == null) {
            return "";
        }
        for (String prefix : COLOR_PREFIXES) {
            if (name.startsWith(prefix) && name.length() > prefix.length()) {
                return name.substring(prefix.length());
            }
        }
        return name;
    }

    /** 모든 범주 공통 계열 정규화(16색 접두사 제거 + 특수 규칙). */
    public static String baseFamily(String materialName) {
        if (materialName == null || materialName.isBlank()) {
            return "";
        }
        String name = materialName.trim().toUpperCase(Locale.ROOT);
        if (name.startsWith("POTTED_")) {
            return "POTTED";
        }
        if (name.equals("WALL_TORCH")) {
            return "TORCH";
        }
        if (name.equals("SOUL_WALL_TORCH")) {
            return "SOUL_TORCH";
        }
        if (name.equals("CHIPPED_ANVIL") || name.equals("DAMAGED_ANVIL")) {
            return "ANVIL";
        }
        if (name.endsWith("_SIGN")) { // OAK_SIGN · OAK_WALL_SIGN · OAK_HANGING_SIGN · OAK_WALL_HANGING_SIGN
            return "SIGN";
        }
        if (name.endsWith("_WALL_BANNER")) {
            return "BANNER";
        }
        if (name.endsWith("_LEAVES")) {
            return "LEAVES";
        }
        return stripColorPrefix(name);
    }

    /** 구조 다양성 계열 키(나무 수종·석재 계열·형태 접미사 통합). 구조로 분류되지 않으면 null. */
    public static String structureFamily(String materialName) {
        if (materialName == null || materialName.isBlank()) {
            return null;
        }
        String s = materialName.trim().toUpperCase(Locale.ROOT);
        if (s.startsWith("POTTED_")) {
            return null;
        }
        boolean changed = true;
        while (changed) {
            changed = false;
            for (String prefix : STRUCTURE_PREFIXES) {
                if (s.startsWith(prefix) && s.length() > prefix.length()) {
                    s = s.substring(prefix.length());
                    changed = true;
                    break;
                }
            }
        }
        for (String species : WOOD_SPECIES) {
            if (s.startsWith(species + "_")) {
                String rest = s.substring(species.length() + 1);
                if (WOOD_SHAPES.contains(rest)) {
                    return species;
                }
            }
        }
        boolean stripped = true;
        while (stripped) {
            stripped = false;
            for (String suffix : STRUCTURE_SUFFIXES) {
                if (s.endsWith(suffix) && s.length() > suffix.length()) {
                    s = s.substring(0, s.length() - suffix.length());
                    stripped = true;
                    break;
                }
            }
            if (!stripped) {
                if (s.endsWith("_BRICKS") || s.endsWith("_TILES")) {
                    s = s.substring(0, s.length() - 1); // BRICKS → BRICK, TILES → TILE
                    stripped = true;
                } else if (s.equals("BRICKS") || s.equals("TILES")) {
                    s = s.substring(0, s.length() - 1);
                    stripped = true;
                }
            }
        }
        return s.isEmpty() ? null : s;
    }

    /** 블록 1개의 분류 결과(우선순위: 조명 &gt; 가구·수납·작업 &gt; 장식·식물 &gt; 구조). 없으면 null. */
    public Kind classify(Material material) {
        if (material == null || material.isAir()) {
            return null;
        }
        String name = material.name();
        String base = baseFamily(name);
        if (lightFamilies.contains(base)) {
            return new Kind(Category.LIGHT, base);
        }
        if (furnitureFamilies.contains(base)) {
            return new Kind(Category.FURNITURE, base);
        }
        if (decorationFamilies.contains(base)) {
            return new Kind(Category.DECORATION, base);
        }
        if (material.isSolid()) {
            String family = structureFamily(name);
            if (family != null && structureSeeds.contains(family)) {
                return new Kind(Category.STRUCTURE, family);
            }
        }
        return null;
    }

    public boolean isDecorationEntity(String entityFamily) {
        return entityFamily != null && decorationEntities.contains(entityFamily.toUpperCase(Locale.ROOT));
    }

    public Set<String> decorationEntities() {
        return decorationEntities;
    }

    public Set<String> structureSeeds() {
        return structureSeeds;
    }
}
