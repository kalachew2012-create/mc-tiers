package net.mctiers.mod.data;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import net.mctiers.mod.model.GameMode;
import net.mctiers.mod.model.TierRank;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

public final class LeaderboardStore {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path STORE_PATH = FabricLoader.getInstance().getConfigDir().resolve("mctiers").resolve("leaderboard.json");
    private static final Map<String, PlayerRecord> RECORDS = new LinkedHashMap<>();

    public static class PlayerRecord {
        public String name;
        public Map<String, String> tiers = new HashMap<>();
        public int totalPoints;

        public PlayerRecord(String name) {
            this.name = name;
        }

        public void recompute() {
            int sum = 0;
            for (String code : tiers.values()) {
                for (TierRank r : TierRank.values()) {
                    if (r.code().equals(code)) {
                        sum += r.points();
                        break;
                    }
                }
            }
            this.totalPoints = sum;
        }
    }

    private LeaderboardStore() {}

    public static synchronized void load() {
        try {
            Path parent = STORE_PATH.getParent();
            if (parent != null) Files.createDirectories(parent);
            if (!Files.exists(STORE_PATH)) return;
            Type type = new TypeToken<Map<String, PlayerRecord>>() {}.getType();
            Map<String, PlayerRecord> loaded = GSON.fromJson(Files.readString(STORE_PATH), type);
            if (loaded != null) {
                RECORDS.clear();
                RECORDS.putAll(loaded);
            }
        } catch (IOException ignored) {}
    }

    public static synchronized void save() {
        try {
            Path parent = STORE_PATH.getParent();
            if (parent != null) Files.createDirectories(parent);
            Files.writeString(STORE_PATH, GSON.toJson(RECORDS));
        } catch (IOException ignored) {}
    }

    public static synchronized PlayerRecord recordTier(String playerName, GameMode mode, TierRank rank) {
        PlayerRecord rec = RECORDS.computeIfAbsent(playerName, PlayerRecord::new);
        rec.tiers.put(mode.id(), rank.code());
        rec.recompute();
        save();
        return rec;
    }

    public static TierRank getTier(String playerName, GameMode mode) {
        PlayerRecord rec = RECORDS.get(playerName);
        if (rec == null) return null;
        String code = rec.tiers.get(mode.id());
        if (code == null) return null;
        for (TierRank r : TierRank.values()) {
            if (r.code().equalsIgnoreCase(code)) return r;
        }
        return null;
    }

    public static synchronized TierRank getBestTier(String playerName) {
        PlayerRecord rec = RECORDS.get(playerName);
        if (rec == null || rec.tiers.isEmpty()) return null;
        TierRank best = null;
        for (String code : rec.tiers.values()) {
            for (TierRank r : TierRank.values()) {
                if (r.code().equalsIgnoreCase(code)) {
                    if (best == null || r.ordinal() < best.ordinal()) {
                        best = r;
                    }
                    break;
                }
            }
        }
        return best;
    }

    public static synchronized List<PlayerRecord> topPlayers(int limit) {
        List<PlayerRecord> list = new ArrayList<>(RECORDS.values());
        list.sort(Comparator.comparingInt((PlayerRecord r) -> r.totalPoints).reversed());
        return list.size() > limit ? list.subList(0, limit) : list;
    }
}
