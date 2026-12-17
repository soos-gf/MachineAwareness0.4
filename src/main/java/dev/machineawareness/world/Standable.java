package dev.machineawareness.world;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

/** Поиск точки, на которой можно стоять, рядом с заданной колонкой (x, z). */
public final class Standable {
    private Standable() {
    }

    /**
     * Ищет сверху вниз от hintY+6 до hintY-10 первую клетку с твёрдым полом и двумя свободными блоками над ним.
     *
     * @return позиция ног или null, если чанк не загружен либо подходящей точки нет
     */
    public static BlockPos find(ServerLevel level, int x, int hintY, int z) {
        if (!level.hasChunkAt(new BlockPos(x, hintY, z))) return null;
        int top = Math.min(level.getMaxBuildHeight() - 3, hintY + 6);
        int bottom = Math.max(level.getMinBuildHeight() + 1, hintY - 10);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int y = top; y >= bottom; y--) {
            p.set(x, y, z);
            if (!passable(level, p)) continue;
            p.set(x, y + 1, z);
            if (!passable(level, p)) continue;
            p.set(x, y - 1, z);
            if (!level.getBlockState(p).isFaceSturdy(level, p, Direction.UP)) continue;
            return new BlockPos(x, y, z);
        }
        return null;
    }

    private static boolean passable(Level level, BlockPos pos) {
        return level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
    }
}
