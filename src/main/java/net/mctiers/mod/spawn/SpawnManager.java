package net.mctiers.mod.spawn;

import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;

public final class SpawnManager {
    private static BlockPos spawnPos = new BlockPos(0, 100, 0);
    private static final int SPAWN_RADIUS = 24;
    public static final boolean PROTECT_SPAWN = true;

    private SpawnManager() {}

    public static BlockPos getSpawnPos() {
        return spawnPos;
    }

    public static void setSpawnPos(BlockPos pos) {
        spawnPos = pos.toImmutable();
    }

    public static boolean isInSpawn(ServerPlayerEntity player) {
        if (!PROTECT_SPAWN) return false;
        return player.getBlockPos().isWithinDistance(spawnPos, SPAWN_RADIUS);
    }

    public static void teleportToSpawn(ServerPlayerEntity player) {
        if (player == null || player.isDisconnected()) return;
        ServerWorld world = player.getServerWorld();
        if (world == null) return;
        player.setHealth(player.getMaxHealth());
        player.getHungerManager().setFoodLevel(20);
        player.clearStatusEffects();
        player.teleport(world, spawnPos.getX() + 0.5, spawnPos.getY() + 0.1, spawnPos.getZ() + 0.5, java.util.Set.of(), 0f, 0f, false);
    }
}
