package dev.machineawareness.ai;

import dev.machineawareness.config.MAConfig;
import dev.machineawareness.world.Standable;
import dev.machineawareness.world.TripodTracker;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;

/**
 * Мех прячется от трипода: ищет рядом точку, которую трипод не простреливает (за зданием),
 * либо уходит из зоны обстрела. Трипод при этом не меняется.
 *
 * <p>Приоритет 2: выше патруля и AvoidEntityGoal Warium, потому что луч убивает мгновенно.
 * Мех, которого луч выбрал целью (HeatRay.chosen), паникует: уходит дальше и быстрее.
 */
public final class HideFromApexGoal extends Goal {
    private static final int CANDIDATES = 14;
    private static final int PATH_TRIES = 3;
    private static final int RUN_LIMIT = 200;

    private final Mob mob;
    private BlockPos destination;
    private boolean doomed;
    private int nextCheck;
    private int runTicks;

    public HideFromApexGoal(Mob mob) {
        this.mob = mob;
        this.setFlags(EnumSet.of(Flag.MOVE));
    }

    @Override
    public boolean canUse() {
        if (!(mob.level() instanceof ServerLevel level)) return false;
        if (mob.tickCount < nextCheck) return false;
        nextCheck = mob.tickCount + 10 + mob.getRandom().nextInt(5);
        if (!MAConfig.APEX_AVOIDANCE_ENABLED.get() || !mob.isAlive() || mob.isPassenger()) return false;

        TripodTracker.Threat threat = TripodTracker.threatFor(level, mob);
        if (threat == null) return false;

        this.doomed = threat.doomed();
        this.destination = findRefuge(level, threat);
        return destination != null;
    }

    @Override
    public void start() {
        runTicks = 0;
        double speed = doomed ? 1.3D : 1.15D;
        mob.setTarget(null);
        mob.getNavigation().moveTo(destination.getX() + 0.5D, destination.getY(), destination.getZ() + 0.5D, speed);
    }

    @Override
    public boolean canContinueToUse() {
        return mob.isAlive() && !mob.getNavigation().isDone() && runTicks++ < RUN_LIMIT;
    }

    @Override
    public void stop() {
        mob.getNavigation().stop();
        destination = null;
    }

    private BlockPos findRefuge(ServerLevel level, TripodTracker.Threat threat) {
        Vec3 hull = threat.hull();
        double danger = MAConfig.APEX_DANGER_RADIUS.get();
        int radius = MAConfig.APEX_HIDE_SEARCH_RADIUS.get();
        // Обречённый уходит дальше: у него есть лишь секунды.
        if (doomed) radius = Math.min(64, radius * 2);
        RandomSource random = mob.getRandom();
        BlockPos origin = mob.blockPosition();

        record Candidate(BlockPos pos, double score) {
        }
        List<Candidate> list = new ArrayList<>();
        for (int i = 0; i < CANDIDATES; i++) {
            int x = origin.getX() + random.nextInt(radius * 2 + 1) - radius;
            int z = origin.getZ() + random.nextInt(radius * 2 + 1) - radius;
            BlockPos p = Standable.find(level, x, origin.getY(), z);
            if (p == null) continue;

            Vec3 eye = new Vec3(p.getX() + 0.5D, p.getY() + mob.getEyeHeight(), p.getZ() + 0.5D);
            boolean covered = !TripodTracker.hasLineOfFire(level, threat.tripod(), hull, eye);
            double dx = hull.x - eye.x;
            double dz = hull.z - eye.z;
            double distance = Math.sqrt(dx * dx + dz * dz);
            boolean outOfRange = distance >= danger + 10.0D;
            if (!covered && !outOfRange) continue;

            double travel = origin.distSqr(p);
            double score = doomed
                ? (outOfRange ? 800.0D : 0.0D) + (covered ? 300.0D : 0.0D) + distance
                : (covered ? 500.0D : 0.0D) + (outOfRange ? 300.0D : 0.0D) - travel * 0.05D;
            list.add(new Candidate(p, score));
        }
        list.sort(Comparator.comparingDouble(Candidate::score).reversed());

        PathNavigation nav = mob.getNavigation();
        for (int i = 0; i < Math.min(PATH_TRIES, list.size()); i++) {
            Path path = nav.createPath(list.get(i).pos(), 0);
            if (path != null && path.canReach()) return list.get(i).pos();
        }

        // Укрытия не нашли: просто прочь от трипода.
        if (mob instanceof PathfinderMob pathfinder) {
            Vec3 away = DefaultRandomPos.getPosAway(pathfinder, radius, 7, hull);
            if (away != null) return BlockPos.containing(away);
        }
        return null;
    }
}
