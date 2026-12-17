package dev.machineawareness.world;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

public final class WorldChecks {
    public static final String WARIUM = "crusty_chunks";
    public static final String TRIPODE = "tripode";

    /** Официальный тег Warium со всеми роботами (включая prototype_hull). */
    private static final TagKey<EntityType<?>> ROBOT_TAG =
        TagKey.create(Registries.ENTITY_TYPE, new ResourceLocation(WARIUM, "robot"));

    /** Кто патрулирует улицы. */
    private static final Set<String> PATROL_TYPES = Set.of("commander", "raidscout", "worker", "rifler", "striker");
    /** Наземные мехи, которые прячутся от трипода. Воздушные, турели и тяжёлые корпуса не входят. */
    private static final Set<String> APEX_AVOIDERS = Set.of(
        "commander", "raidscout", "worker", "rifler", "striker", "assassin", "mortarer", "breacher");

    private static final Map<ResourceKey<Level>, Boolean> GROUND_ZERO = new HashMap<>();

    private WorldChecks() {
    }

    /** Измерение построено генератором Ground Zero. Результат кэшируется на измерение. */
    public static boolean isGroundZero(ServerLevel level) {
        return GROUND_ZERO.computeIfAbsent(level.dimension(),
            k -> ModList.get().isLoaded("groundzero") && GroundZeroCompat.isCityGenerator(level));
    }

    public static boolean isWarium(Mob mob) {
        return mob.getType().is(ROBOT_TAG) || WARIUM.equals(namespace(mob.getType()));
    }

    public static boolean isPatrolCandidate(Mob mob) {
        return WARIUM.equals(namespace(mob.getType())) && PATROL_TYPES.contains(path(mob.getType()));
    }

    public static boolean isApexAvoider(Mob mob) {
        return WARIUM.equals(namespace(mob.getType())) && APEX_AVOIDERS.contains(path(mob.getType()));
    }

    /** Существа мода Tripode: трипод, сталкер, краулер, зонд. */
    public static boolean isTripodeFamily(net.minecraft.world.entity.Entity entity) {
        return TRIPODE.equals(namespace(entity.getType()));
    }

    public static void forget(ResourceKey<Level> dimension) {
        GROUND_ZERO.remove(dimension);
    }

    public static void forgetAll() {
        GROUND_ZERO.clear();
    }

    private static String namespace(EntityType<?> type) {
        ResourceLocation key = ForgeRegistries.ENTITY_TYPES.getKey(type);
        return key == null ? "" : key.getNamespace();
    }

    private static String path(EntityType<?> type) {
        ResourceLocation key = ForgeRegistries.ENTITY_TYPES.getKey(type);
        return key == null ? "" : key.getPath();
    }
}
