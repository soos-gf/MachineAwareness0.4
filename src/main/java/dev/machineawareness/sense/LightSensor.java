package dev.machineawareness.sense;

import dev.machineawareness.config.MAConfig;
import dev.machineawareness.core.SignalMap;
import dev.machineawareness.core.SwarmManager;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.LightLayer;

/**
 * Свет игрока как сигнал. Раз в секунду для каждого игрока (а не для каждого меха):
 * уровень блочного света под ним и свечение предметов в руках. Видимость
 * проверяет рой при расследовании (трассировка от лидера), поэтому свет за стеной не виден.
 * Днём свет заметен хуже (60%), ночью лучше (150%).
 */
public final class LightSensor {
    private LightSensor() {
    }

    public static void tick(ServerLevel level) {
        if (!MAConfig.LIGHT_AWARENESS_ENABLED.get()) return;
        long now = level.getGameTime();
        if (now % 20L != 0L) return;

        int threshold = MAConfig.LIGHT_THRESHOLD.get();
        double dayFactor = level.isNight() ? 1.5D : 0.6D;
        SignalMap map = SwarmManager.get(level).signals();

        for (ServerPlayer player : level.players()) {
            if (player.isSpectator() || player.isCreative()) continue;
            int light = level.getBrightness(LightLayer.BLOCK, player.blockPosition());
            if (MAConfig.LIGHT_HELD_ITEMS.get()) light = Math.max(light, heldEmission(player));
            if (light < threshold) continue;

            double strength = (light - threshold + 1) / (double) (16 - threshold);
            map.emit(SignalMap.Type.LIGHT, player.getX(), player.getY(), player.getZ(),
                MAConfig.LIGHT_SIGNAL_RANGE.get() * dayFactor, Math.min(1.0D, strength),
                now, MAConfig.SIGNAL_MEMORY_TICKS.get());
        }
    }

    private static int heldEmission(ServerPlayer player) {
        int best = 0;
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack stack = player.getItemInHand(hand);
            if (stack.getItem() instanceof BlockItem blockItem) {
                best = Math.max(best, blockItem.getBlock().defaultBlockState().getLightEmission());
            }
        }
        return best;
    }
}
