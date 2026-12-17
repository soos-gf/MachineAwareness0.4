package dev.machineawareness.sense;

import dev.machineawareness.MachineAwareness;
import dev.machineawareness.config.MAConfig;
import dev.machineawareness.core.SignalMap;
import dev.machineawareness.core.SwarmManager;
import dev.machineawareness.world.WorldChecks;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.PlayLevelSoundEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Звуки игрока попадают в общую карту сигналов, а не рассылаются мехам.
 * Раньше каждый звук (каждый шаг) запускал getEntitiesOfClass по кубу до 144 блоков,
 * теперь это одна операция слияния в SignalMap.
 */
@Mod.EventBusSubscriber(modid = MachineAwareness.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class SoundSensor {
    private SoundSensor() {
    }

    @SubscribeEvent
    public static void onSound(PlayLevelSoundEvent event) {
        if (!MAConfig.SOUND_AWARENESS_ENABLED.get()) return;
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        if (!WorldChecks.isGroundZero(level)) return;

        // Шаги мехов идут в категории NEUTRAL и сюда не попадают: рой не пугается сам себя.
        SoundSource category = event.getSource();
        if (category != SoundSource.PLAYERS && category != SoundSource.BLOCKS) return;

        Vec3 position = null;
        if (event instanceof PlayLevelSoundEvent.AtPosition atPosition) {
            position = atPosition.getPosition();
        } else if (event instanceof PlayLevelSoundEvent.AtEntity atEntity) {
            position = atEntity.getEntity().position();
        }
        if (position == null) return;

        float volume = event.getOriginalVolume();
        if (volume < 0.20F) return;

        double base = MAConfig.BASE_SOUND_RANGE.get();
        double range = Math.min(MAConfig.MAX_SOUND_RANGE.get(), base * Math.max(0.5D, Math.min(2.0D, volume)));
        SwarmManager.get(level).signals().emit(SignalMap.Type.SOUND,
            position.x, position.y, position.z, range, Math.min(1.0D, volume),
            level.getGameTime(), MAConfig.SIGNAL_MEMORY_TICKS.get());
    }
}
