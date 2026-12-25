package net.mctiers.mod.bot;

import net.mctiers.mod.model.GameMode;
import net.mctiers.mod.model.TierRank;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.util.math.BlockPos;

/**
 * Мост к внешним мод-движкам ботов на Fabric 1.21.11.
 * Выбранный движок по умолчанию: VexBot (Рекомендуемый)
 */
public final class BotBridge {
    public static final String DEFAULT_ENGINE = "vexbot";

    private BotBridge() {}

    public static String activeEngine() {
        FabricLoader loader = FabricLoader.getInstance();
        if (loader.isModLoaded("vexbot")) return "vexbot";
        if (loader.isModLoaded("spartanbot")) return "spartanbot";
        if (loader.isModLoaded("macebot")) return "macebot";
        if (loader.isModLoaded("wraitharmy")) return "wraitharmy";
        if (loader.isModLoaded("carpet")) return "carpet_pvp";
        return DEFAULT_ENGINE;
    }

    public static String spawnBot(MinecraftServer server, String botName, GameMode mode, TierRank targetTier, BlockPos pos) {
        ServerCommandSource src = server.getCommandSource().withSilent();
        String engine = activeEngine();
        String difficulty = mapDifficulty(targetTier);

        String cmd = switch (engine) {
            case "vexbot" -> String.format(
                "vexbot team mctiers spawn %s %d %d %d %s",
                botName, pos.getX(), pos.getY(), pos.getZ(), mode.id()
            );
            case "spartanbot" -> String.format(
                "spartan spawn %s %s %s", botName, difficulty, mode.id()
            );
            case "macebot" -> String.format(
                "macebot spawn %s %s", botName, difficulty
            );
            case "wraitharmy" -> String.format(
                "wraith spawn %s %s %s", botName, difficulty, mode.id()
            );
            default -> String.format(
                "bot spawn %s %s %s", botName, difficulty, mode.id()
            );
        };

        execute(server, src, cmd);

        // Для VexBot автоматически выдаём ресток выбранного набора
        if ("vexbot".equals(engine)) {
            execute(server, src, String.format("vexbot givekitrestock %s %s 1", mode.id(), botName));
            execute(server, src, "vexbot settings crowdnametags on");
        }
        return engine;
    }

    public static void despawnBot(MinecraftServer server, String botName) {
        ServerCommandSource src = server.getCommandSource().withSilent();
        String engine = activeEngine();
        String cmd = switch (engine) {
            case "vexbot" -> "vexbot team mctiers clear";
            default -> "kill " + botName;
        };
        execute(server, src, cmd);
    }

    private static String mapDifficulty(TierRank rank) {
        return switch (rank) {
            case HT1, LT1 -> "perfect";
            case HT2, LT2 -> "hard";
            case HT3, LT3 -> "medium";
            default -> "easy";
        };
    }

    private static void execute(MinecraftServer server, ServerCommandSource src, String command) {
        server.getCommandManager().executeWithPrefix(src, command);
    }
}
