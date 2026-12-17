package dev.machineawareness.ai;

import dev.machineawareness.core.Swarm;
import dev.machineawareness.core.SwarmManager;
import dev.machineawareness.world.Standable;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;

import java.util.EnumSet;

/**
 * Исполнитель приказа роя. Сам мех ничего не решает: куда идти, определяет координатор
 * ({@link SwarmManager}), а здесь только движение к своему месту в строю.
 *
 * <p>Приоритет 8 выше блуждания Warium (12), но ниже его AvoidEntityGoal от тяжёлых
 * корпусов (3-5) и ниже {@link HideFromApexGoal}.
 */
public final class PatrolGoal extends Goal {
    private static final int RUN_LIMIT = 400;

    private final Mob mob;
    private Swarm swarm;
    private BlockPos dest;
    private int seenVersion = -1;
    private int runTicks;
    private int nextCheck;
    private boolean investigating;
    private boolean endedByNavigation;

    public PatrolGoal(Mob mob) {
        this.mob = mob;
        this.setFlags(EnumSet.of(Flag.MOVE));
    }

    @Override
    public boolean canUse() {
        if (!(mob.level() instanceof ServerLevel level)) return false;
        if (mob.tickCount < nextCheck) return false;
        nextCheck = mob.tickCount + 10 + mob.getRandom().nextInt(10);

        if (mob.getTarget() != null || mob.isPassenger() || !mob.onGround() || !mob.isAlive()) return false;
        Swarm s = SwarmManager.get(level).swarmOf(mob);
        if (s == null || !s.hasDest) return false;

        BlockPos slot = slot(level, s);
        if (slot.distToCenterSqr(mob.getX(), mob.getY(), mob.getZ()) <= 16.0D) return false;

        this.swarm = s;
        this.dest = slot;
        this.seenVersion = s.destVersion;
        this.investigating = s.state == Swarm.State.INVESTIGATE;
        return true;
    }

    @Override
    public void start() {
        runTicks = 0;
        endedByNavigation = false;
        double speed = investigating ? 1.0D : 0.72D;
        mob.getNavigation().moveTo(dest.getX() + 0.5D, dest.getY(), dest.getZ() + 0.5D, speed);
    }

    @Override
    public boolean canContinueToUse() {
        if (mob.getTarget() != null || !mob.isAlive()) return false;
        if (swarm == null || !swarm.hasDest || swarm.destVersion != seenVersion) return false;
        if (mob.getNavigation().isDone()) {
            endedByNavigation = true;
            return false;
        }
        return runTicks++ < RUN_LIMIT;
    }

    @Override
    public void stop() {
        mob.getNavigation().stop();
        // Лидер остановился далеко от точки без причины (цель, смена приказа, лимит времени): значит, дороги нет.
        if (endedByNavigation && swarm != null && dest != null && mob.getUUID().equals(swarm.leader)
            && dest.distToCenterSqr(mob.getX(), mob.getY(), mob.getZ()) > 64.0D
            && mob.level() instanceof ServerLevel level) {
            swarm.reportStuck(level.getGameTime());
        }
        swarm = null;
        dest = null;
    }

    /** Место этого меха в строю вокруг точки назначения роя. */
    private BlockPos slot(ServerLevel level, Swarm s) {
        BlockPos base = BlockPos.containing(s.destX, s.destY, s.destZ);
        double[] offset = s.slotOffset(mob.getUUID());
        if (offset[0] == 0.0D && offset[1] == 0.0D) return base;
        BlockPos found = Standable.find(level, (int) Math.floor(s.destX + offset[0]), base.getY(), (int) Math.floor(s.destZ + offset[1]));
        return found != null ? found : base;
    }
}
