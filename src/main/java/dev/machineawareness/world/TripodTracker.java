package dev.machineawareness.world;

import dev.machineawareness.config.MAConfig;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.registries.ForgeRegistries;

import java.lang.reflect.Method;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Трипод как хищник над мехами. Сам трипод не трогаем: он живёт по правилам Tripode,
 * а всё остальное подстраивается.
 *
 * <p>Что известно из кода Tripode 0.5.3: тепловой луч жжёт любое LivingEntity на линии огня
 * (кроме существ самого Tripode) и дополнительно выбирает целью 25% всех Mob
 * детерминированно по UUID пары (трипод, моб). Луч бьёт на ~150 блоков и требует прямой видимости,
 * поэтому здания реально прикрывают.
 *
 * <p>Учёт ведётся по событиям входа и выхода сущности, а не сканированием: запрос
 * "есть ли рядом трипод" стоит обход пары сущностей, а не getEntities по кубу 300x300.
 */
public final class TripodTracker {
    /** Угроза мху: трипод, центр его корпуса, расстояние и признак "выбран лучом". */
    public record Threat(Entity tripod, Vec3 hull, double distance, boolean doomed) {
    }

    private static final ResourceLocation TRIPOD_ID = new ResourceLocation("tripode", "tripode");
    private static final Map<ResourceKey<Level>, Set<Entity>> TRIPODS = new ConcurrentHashMap<>();

    private static boolean hullTried;
    private static Method hullMethod;
    private static boolean chosenTried;
    private static Method chosenMethod;

    private TripodTracker() {
    }

    public static boolean isTripod(Entity entity) {
        return TRIPOD_ID.equals(ForgeRegistries.ENTITY_TYPES.getKey(entity.getType()));
    }

    public static void onJoin(ServerLevel level, Entity entity) {
        if (isTripod(entity)) {
            TRIPODS.computeIfAbsent(level.dimension(), k -> ConcurrentHashMap.newKeySet()).add(entity);
        }
    }

    public static void onLeave(ServerLevel level, Entity entity) {
        Set<Entity> set = TRIPODS.get(level.dimension());
        if (set != null) set.remove(entity);
    }

    public static int count(ServerLevel level) {
        Set<Entity> set = TRIPODS.get(level.dimension());
        if (set == null) return 0;
        set.removeIf(e -> e.isRemoved() || !e.isAlive());
        return set.size();
    }

    public static void forget(ResourceKey<Level> dimension) {
        TRIPODS.remove(dimension);
    }

    public static void forgetAll() {
        TRIPODS.clear();
    }

    /** Любой трипод ближе radius блоков по горизонтали. Дёшево, без трассировки. */
    public static boolean nearTripod(ServerLevel level, double x, double z, double radius) {
        Set<Entity> set = TRIPODS.get(level.dimension());
        if (set == null || set.isEmpty()) return false;
        double r2 = radius * radius;
        for (Entity t : set) {
            if (t.isRemoved() || !t.isAlive()) continue;
            double dx = t.getX() - x;
            double dz = t.getZ() - z;
            if (dx * dx + dz * dz <= r2) return true;
        }
        return false;
    }

    /**
     * Ближайший трипод, который может обстрелять меха сейчас: в радиусе опасности и с прямой линией огня.
     * Укрытый зданием мех угрозой не считается.
     */
    public static Threat threatFor(ServerLevel level, Mob mob) {
        Set<Entity> set = TRIPODS.get(level.dimension());
        if (set == null || set.isEmpty()) return null;
        double danger = MAConfig.APEX_DANGER_RADIUS.get();
        Vec3 eye = mob.getEyePosition();
        Threat best = null;
        for (Entity t : set) {
            if (t.isRemoved() || !t.isAlive()) continue;
            double dx = t.getX() - mob.getX();
            double dz = t.getZ() - mob.getZ();
            double d2 = dx * dx + dz * dz;
            if (d2 > danger * danger) continue;
            Vec3 hull = hullCenter(t);
            if (!hasLineOfFire(level, t, hull, eye)) continue;
            double d = Math.sqrt(d2);
            if (best == null || d < best.distance()) {
                best = new Threat(t, hull, d, MAConfig.APEX_DOOMED_PANIC.get() && isChosen(t, mob.getUUID()));
            }
        }
        return best;
    }

    /** Есть ли у трипода линия огня в точку: луч от корпуса и от плеча (корпус + 5 блоков). */
    public static boolean hasLineOfFire(ServerLevel level, Entity tripod, Vec3 hull, Vec3 to) {
        return clear(level, tripod, hull, to) || clear(level, tripod, hull.add(0.0D, 5.0D, 0.0D), to);
    }

    private static boolean clear(ServerLevel level, Entity tripod, Vec3 from, Vec3 to) {
        BlockHitResult hit = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, tripod));
        // Незагруженные чанки дают пустоту, то есть "виден": осторожная оценка в пользу укрытия.
        return hit.getType() == HitResult.Type.MISS || hit.getLocation().distanceToSqr(to) < 4.0D;
    }

    private static Vec3 hullCenter(Entity tripod) {
        if (!hullTried) {
            hullTried = true;
            try {
                hullMethod = tripod.getClass().getMethod("hullCenter");
            } catch (ReflectiveOperationException | RuntimeException ignored) {
                hullMethod = null;
            }
        }
        if (hullMethod != null) {
            try {
                Object v = hullMethod.invoke(tripod);
                if (v instanceof Vec3 vec) return vec;
            } catch (ReflectiveOperationException | RuntimeException ignored) {
                hullMethod = null;
            }
        }
        return tripod.position().add(0.0D, 7.0D, 0.0D);
    }

    /** HeatRay.chosen(tripodUuid, mobUuid): публичный детерминированный выбор луча. При сбое считаем, что не выбран. */
    private static boolean isChosen(Entity tripod, UUID mob) {
        if (!chosenTried) {
            chosenTried = true;
            try {
                Class<?> heatRay = tripod.getClass().getClassLoader().loadClass("com.dadjo.tripode.entity.HeatRay");
                chosenMethod = heatRay.getMethod("chosen", UUID.class, UUID.class);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
                chosenMethod = null;
            }
        }
        if (chosenMethod == null) return false;
        try {
            return (Boolean) chosenMethod.invoke(null, tripod.getUUID(), mob);
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            chosenMethod = null;
            return false;
        }
    }
}
