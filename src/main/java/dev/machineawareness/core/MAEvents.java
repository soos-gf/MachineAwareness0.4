package dev.machineawareness.core;

import dev.machineawareness.MachineAwareness;
import dev.machineawareness.ai.HideFromApexGoal;
import dev.machineawareness.ai.PatrolGoal;
import dev.machineawareness.config.MAConfig;
import dev.machineawareness.sense.LightSensor;
import dev.machineawareness.world.GroundZeroCompat;
import dev.machineawareness.world.TripodTracker;
import dev.machineawareness.world.WorldChecks;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Подключение мехов к системе: цели при входе в мир, тик роёв и сенсоров, очистка кэшей. */
@Mod.EventBusSubscriber(modid = MachineAwareness.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class MAEvents {
    private MAEvents() {
    }

    @SubscribeEvent
    public static void onEntityJoin(EntityJoinLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        Entity entity = event.getEntity();
        TripodTracker.onJoin(level, entity);

        if (!(entity instanceof Mob mob)) return;
        if (!WorldChecks.isGroundZero(level)) return;

        // Цели не сохраняются вместе с сущностью, поэтому они добавляются при каждом входе в мир.
        // Прежняя версия хранила флаг "цель уже добавлена" в NBT, и после перезагрузки чанка патруль пропадал.
        if (MAConfig.APEX_AVOIDANCE_ENABLED.get() && WorldChecks.isApexAvoider(mob)
            && !hasGoal(mob, HideFromApexGoal.class)) {
            mob.goalSelector.addGoal(2, new HideFromApexGoal(mob));
        }
        if (MAConfig.PATROLS_ENABLED.get() && WorldChecks.isPatrolCandidate(mob)
            && !hasGoal(mob, PatrolGoal.class)) {
            mob.goalSelector.addGoal(8, new PatrolGoal(mob));
            SwarmManager.get(level).enqueue(mob);
        }
    }

    @SubscribeEvent
    public static void onEntityLeave(EntityLeaveLevelEvent event) {
        if (event.getLevel() instanceof ServerLevel level) {
            TripodTracker.onLeave(level, event.getEntity());
        }
    }

    @SubscribeEvent
    public static void onLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (!(event.level instanceof ServerLevel level)) return;
        if (!WorldChecks.isGroundZero(level)) return;
        LightSensor.tick(level);
        SwarmManager.get(level).tick(level);
    }

    @SubscribeEvent
    public static void onLevelUnload(LevelEvent.Unload event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        SwarmManager.forget(level.dimension());
        WorldChecks.forget(level.dimension());
        GroundZeroCompat.forget(level.dimension());
        TripodTracker.forget(level.dimension());
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        // В одиночной игре сервер пересоздаётся внутри одной JVM, статические кэши надо сбросить.
        SwarmManager.forgetAll();
        WorldChecks.forgetAll();
        GroundZeroCompat.forgetAll();
        TripodTracker.forgetAll();
    }

    private static boolean hasGoal(Mob mob, Class<? extends Goal> type) {
        return mob.goalSelector.getAvailableGoals().stream().anyMatch(w -> type.isInstance(w.getGoal()));
    }
}
