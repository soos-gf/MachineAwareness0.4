package dev.machineawareness.ai;

import dev.machineawareness.config.MAConfig;
import dev.machineawareness.core.SignalMap;
import dev.machineawareness.core.SwarmManager;
import dev.machineawareness.world.WorldChecks;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.living.LivingChangeTargetEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Ограничивает назначение целей Warium: каждый получатель цели должен сам проходить проверку
 * дальности и видимости. Это же блокирует AutoscoutingProcedure Warium, который выбирает
 * самую дальнюю цель в кубе 400x400 и раздаёт её удалённым мехам.
 *
 * <p>Warium ставит цели через Mob.setTarget, а Forge 1.20.1 шлёт при этом LivingChangeTargetEvent,
 * поэтому перехват работает. Дополнительно: потерянный контакт превращается в сигнал для роя
 * (рой идёт проверить последнее место), а трипод и его создания никогда не становятся целью мехов.
 */
@Mod.EventBusSubscriber(modid = "machineawareness", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class TargetAwareness {
    private TargetAwareness() {
    }

    @SubscribeEvent
    public static void onLivingTick(LivingEvent.LivingTickEvent event) {
        if (!(event.getEntity() instanceof Mob mob)) return;
        if (mob.level().isClientSide || mob.tickCount % 10 != 0) return;
        if (!(mob.getTarget() instanceof Player player)) return;
        if (!(mob.level() instanceof ServerLevel level)) return;
        if (!WorldChecks.isWarium(mob) || !WorldChecks.isGroundZero(level)) return;

        double maxRange = getMaxRange(mob);
        boolean outOfRange = mob.distanceToSqr(player) > maxRange * maxRange;
        boolean hidden = MAConfig.REQUIRE_DIRECT_LINE_OF_SIGHT.get() && !mob.hasLineOfSight(player);
        if (outOfRange || hidden) {
            mob.setTarget(null);
            SwarmManager.get(level).signals().emit(SignalMap.Type.SIGHT,
                player.getX(), player.getY(), player.getZ(),
                48.0D, 0.9D, level.getGameTime(), MAConfig.SIGNAL_MEMORY_TICKS.get());
        }
    }

    @SubscribeEvent
    public static void onTargetChange(LivingChangeTargetEvent event) {
        if (!(event.getEntity() instanceof Mob mob)) return;
        LivingEntity newTarget = event.getNewTarget();
        if (newTarget == null) return;
        if (!(mob.level() instanceof ServerLevel level)) return;
        if (!WorldChecks.isWarium(mob) || !WorldChecks.isGroundZero(level)) return;

        // Трипода с 1000 HP мех не победит, а взрыв луча запускает HurtByTargetGoal против него.
        if (MAConfig.IGNORE_TRIPOD_FAMILY.get() && WorldChecks.isTripodeFamily(newTarget)) {
            event.setCanceled(true);
            return;
        }

        if (!(newTarget instanceof Player player)) return;
        double maxRange = getMaxRange(mob);
        if (mob.distanceToSqr(player) > maxRange * maxRange) {
            event.setCanceled(true);
            return;
        }
        if (MAConfig.REQUIRE_DIRECT_LINE_OF_SIGHT.get() && !mob.hasLineOfSight(player)) {
            event.setCanceled(true);
        }
    }

    private static double getMaxRange(Mob mob) {
        var key = ForgeRegistries.ENTITY_TYPES.getKey(mob.getType());
        if (key == null) return MAConfig.INFANTRY_TARGET_RANGE.get();
        return switch (key.getPath()) {
            case "scout", "raidscout" -> MAConfig.SCOUT_TARGET_RANGE.get();
            case "striker", "rifler", "worker" -> MAConfig.INFANTRY_TARGET_RANGE.get();
            case "commander" -> MAConfig.COMMAND_TARGET_RANGE.get();
            case "assassin", "mortarer", "ciws", "breacher" -> MAConfig.SPECIALIST_TARGET_RANGE.get();
            case "hunter", "reaper" -> MAConfig.AIR_TARGET_RANGE.get();
            case "eradicator_hull", "eradicator_turret", "eradicator_tank_turret",
                 "decimator_hull", "decimator_ifv_turret", "decimator_flamer_turret",
                 "decimator_support_turret", "prototype_hull" -> MAConfig.HEAVY_TARGET_RANGE.get();
            default -> MAConfig.INFANTRY_TARGET_RANGE.get();
        };
    }
}
