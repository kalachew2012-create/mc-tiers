package net.mctiers.mod.model;

public enum TierRank {
    HT1("HT1", 60, 0xFCD34D),
    LT1("LT1", 45, 0xFBBF24),
    HT2("HT2", 30, 0x7DD3FC),
    LT2("LT2", 20, 0x38BDF8),
    HT3("HT3", 10, 0x6EE7B7),
    LT3("LT3", 6, 0x34D399),
    HT4("HT4", 4, 0xA5B4FC),
    LT4("LT4", 3, 0x818CF8),
    HT5("HT5", 2, 0xCBD5E1),
    LT5("LT5", 1, 0x94A3B8);

    private final String code;
    private final int points;
    private final int colorHex;

    TierRank(String code, int points, int colorHex) {
        this.code = code;
        this.points = points;
        this.colorHex = colorHex;
    }

    public String code() { return code; }
    public int points() { return points; }
    public int colorHex() { return colorHex; }

    public boolean isTesterEligible() {
        return this == LT3 || this == HT3 || this == LT2 || this == HT2 || this == LT1 || this == HT1;
    }

    public boolean isHighTesterEligible() {
        return this == LT1 || this == HT1;
    }

    public static TierRank fromCode(String raw) {
        if (raw == null) return LT3;
        for (TierRank r : values()) {
            if (r.code.equalsIgnoreCase(raw)) return r;
        }
        return LT3;
    }

    public static String getTitle(int totalPoints) {
        if (totalPoints >= 400) return "Combat Grandmaster";
        if (totalPoints >= 250) return "Combat Master";
        if (totalPoints >= 100) return "Combat Ace";
        if (totalPoints >= 50) return "Combat Specialist";
        if (totalPoints >= 20) return "Combat Cadet";
        if (totalPoints >= 10) return "Combat Novice";
        return "Rookie";
    }
}
