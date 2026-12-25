package net.mctiers.mod.model;

public enum GameMode {
    VANILLA("vanilla", "Vanilla", "Ванила", "vanilla_cpvp", "obsidian", 3, 125, 125, 36, "minecraft:obsidian", "minecraft:bedrock", "minecraft:crying_obsidian", true),
    SWORD("sword", "Sword", "Меч", "sword_wtap", "flat", 4, 41, 41, 20, "minecraft:smooth_quartz", "minecraft:polished_deepslate", "minecraft:sea_lantern", false),
    NETHERITE("netherite", "Netherite", "Незерит", "nethpot_aggro", "flat", 3, 45, 45, 20, "minecraft:polished_blackstone", "minecraft:crimson_stem", "minecraft:shroomlight", false),
    DIAPOT("diapot", "Diamond Pot", "Diamond Pot", "diapot_combo", "flat", 3, 45, 45, 20, "minecraft:light_gray_concrete", "minecraft:polished_deepslate", "minecraft:sea_lantern", false),
    UHC("uhc", "UHC", "UHC", "uhc_utility", "smp", 3, 51, 51, 22, "minecraft:grass_block", "minecraft:mossy_stone_bricks", "minecraft:oak_planks", false),
    SMP("smp", "SMP", "SMP", "smp_pots", "smp", 2, 49, 49, 22, "minecraft:grass_block", "minecraft:stone_bricks", "minecraft:cobblestone", false),
    OP("op", "OP", "OP", "op_duel", "flat", 3, 45, 45, 20, "minecraft:quartz_block", "minecraft:obsidian", "minecraft:emerald_block", false),
    MACE("mace", "Mace", "Булава", "windcharge_mace", "tower", 2, 125, 125, 72, "minecraft:polished_tuff", "minecraft:tuff_bricks", "minecraft:copper_bulb", false),
    AXE("axe", "Axe", "Топор", "axe_shield", "flat", 5, 43, 43, 20, "minecraft:polished_andesite", "minecraft:deepslate_bricks", "minecraft:ochre_froglight", false),
    SPEARMACE("spearmace", "Spear Mace", "Spear Mace", "spear_mace_hybrid", "tower", 4, 125, 125, 76, "minecraft:deepslate_tiles", "minecraft:polished_basalt", "minecraft:amber_stained_glass", false);

    private final String id;
    private final String displayName;
    private final String ruName;
    private final String botStyle;
    private final String arenaType;
    private final int rounds;
    private final int width;
    private final int length;
    private final int height;
    private final String floorBlock;
    private final String wallBlock;
    private final String accentBlock;
    private final boolean hasRoof;

    GameMode(String id, String displayName, String ruName, String botStyle,
             String arenaType, int rounds, int width, int length, int height,
             String floorBlock, String wallBlock, String accentBlock, boolean hasRoof) {
        this.id = id;
        this.displayName = displayName;
        this.ruName = ruName;
        this.botStyle = botStyle;
        this.arenaType = arenaType;
        this.rounds = rounds;
        this.width = width;
        this.length = length;
        this.height = height;
        this.floorBlock = floorBlock;
        this.wallBlock = wallBlock;
        this.accentBlock = accentBlock;
        this.hasRoof = hasRoof;
    }

    public String id() { return id; }
    public String displayName() { return displayName; }
    public String ruName() { return ruName; }
    public String botStyle() { return botStyle; }
    public String arenaType() { return arenaType; }
    public int rounds() { return rounds; }
    public int width() { return width; }
    public int length() { return length; }
    public int height() { return height; }
    public String floorBlock() { return floorBlock; }
    public String wallBlock() { return wallBlock; }
    public String accentBlock() { return accentBlock; }
    public boolean hasRoof() { return hasRoof; }

    public static GameMode fromId(String raw) {
        if (raw == null) return SWORD;
        for (GameMode mode : values()) {
            if (mode.id.equalsIgnoreCase(raw) || mode.name().equalsIgnoreCase(raw)) {
                return mode;
            }
        }
        return SWORD;
    }
}
