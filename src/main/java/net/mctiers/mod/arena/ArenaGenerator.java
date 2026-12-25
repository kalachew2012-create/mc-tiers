package net.mctiers.mod.arena;

import net.mctiers.mod.model.GameMode;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ExperienceOrbEntity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.registry.Registries;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;

import java.util.List;

public final class ArenaGenerator {
    public static final int BASE_Y = 120;
    public static final int SLOT_SPACING = 200; // Достаточный шаг для арен 125×125

    private ArenaGenerator() {}

    public static BlockPos generate(ServerWorld world, GameMode mode, int slotIndex) {
        int originX = 400 + (slotIndex * SLOT_SPACING);
        int originZ = 400;
        int halfW = mode.width() / 2;
        int halfL = mode.length() / 2;

        BlockState floor = resolveBlock(mode.floorBlock(), Blocks.SMOOTH_QUARTZ);
        BlockState wall = resolveBlock(mode.wallBlock(), Blocks.POLISHED_DEEPSLATE);
        BlockState accent = resolveBlock(mode.accentBlock(), Blocks.SEA_LANTERN);
        BlockState air = Blocks.AIR.getDefaultState();
        BlockState barrier = Blocks.BARRIER.getDefaultState();

        // Оптимизация: переиспользуем один BlockPos.Mutable и ставим блок только при изменении
        BlockPos.Mutable mut = new BlockPos.Mutable();

        for (int x = -halfW; x <= halfW; x++) {
            for (int z = -halfL; z <= halfL; z++) {
                boolean isEdge = (Math.abs(x) == halfW || Math.abs(z) == halfL);
                mut.set(originX + x, BASE_Y, originZ + z);
                setIfChanged(world, mut, isEdge ? accent : floor);

                for (int y = 1; y <= mode.height(); y++) {
                    mut.set(originX + x, BASE_Y + y, originZ + z);
                    if (isEdge && (y <= 4 || mode.hasRoof())) {
                        setIfChanged(world, mut, wall);
                    } else if (mode.hasRoof() && y == mode.height()) {
                        setIfChanged(world, mut, barrier);
                    } else {
                        setIfChanged(world, mut, air);
                    }
                }
            }
        }

        // Высокие колонны и платформы для больших арен Mace / SpearMace (125×125)
        if ("tower".equals(mode.arenaType())) {
            int offset = Math.max(12, halfW - 14);
            int pillarHeight = Math.min(24, Math.max(14, mode.height() / 3));
            int[][] corners = {{-offset, -offset}, {offset, -offset}, {-offset, offset}, {offset, offset}};
            for (int[] c : corners) {
                for (int y = 1; y <= pillarHeight; y++) {
                    mut.set(originX + c[0], BASE_Y + y, originZ + c[1]);
                    setIfChanged(world, mut, wall);
                }
                mut.set(originX + c[0], BASE_Y + pillarHeight + 1, originZ + c[1]);
                setIfChanged(world, mut, accent);
            }
        }

        // Препятствия и паутина для SMP / UHC
        if ("smp".equals(mode.arenaType())) {
            BlockState web = Blocks.COBWEB.getDefaultState();
            for (int i = -2; i <= 2; i++) {
                mut.set(originX + i, BASE_Y + 1, originZ);
                setIfChanged(world, mut, web);
            }
        }

        BlockPos center = new BlockPos(originX, BASE_Y + 1, originZ);
        clearArenaEntities(world, center, mode);
        return center;
    }

    /**
     * Удаляет ВСЕ выпавшие вещи с земли, сферы опыта, стрелы, жемчуг, заряды ветра, зелья и кристаллы Энда внутри арены.
     */
    public static void clearArenaEntities(ServerWorld world, BlockPos center, GameMode mode) {
        if (world == null || center == null) return;
        int halfW = mode.width() / 2 + 4;
        int halfL = mode.length() / 2 + 4;
        Box box = new Box(
            center.getX() - halfW, BASE_Y - 2, center.getZ() - halfL,
            center.getX() + halfW, BASE_Y + mode.height() + 8, center.getZ() + halfL
        );
        List<Entity> list = world.getOtherEntities(null, box, e ->
            e instanceof ItemEntity
                || e instanceof ExperienceOrbEntity
                || e instanceof ProjectileEntity
                || e instanceof EndCrystalEntity
        );
        for (Entity e : list) {
            e.discard();
        }
    }

    /**
     * Полное восстановление арены и очистка всех выпавших предметов после каждого раунда / битвы.
     */
    public static void resetArena(ServerWorld world, GameMode mode, int slotIndex) {
        if (world == null) return;
        BlockPos center = generate(world, mode, slotIndex);
        clearArenaEntities(world, center, mode);
    }

    private static void setIfChanged(ServerWorld world, BlockPos pos, BlockState state) {
        if (!world.getBlockState(pos).equals(state)) {
            world.setBlockState(pos, state, Block.NOTIFY_LISTENERS);
        }
    }

    private static BlockState resolveBlock(String id, Block fallback) {
        try {
            Block b = Registries.BLOCK.get(Identifier.of(id));
            return b == Blocks.AIR ? fallback.getDefaultState() : b.getDefaultState();
        } catch (Exception ignored) {
            return fallback.getDefaultState();
        }
    }
}
