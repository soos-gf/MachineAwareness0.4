package dev.machineawareness.world;

import com.mojang.logging.LogUtils;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import org.slf4j.Logger;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;

/**
 * Доступ к устройству города Ground Zero без compile-зависимости от мода.
 *
 * <p>Все классы Ground Zero берутся из <b>экземпляра</b> генератора ({@code getClass()},
 * типы возвращаемых значений и полей), а не через Class.forName: так не нужно думать
 * о загрузчиках классов между модами. Если что-то не нашлось, совместимость выключается
 * целиком и мод продолжает работать без патрулей по улицам.
 *
 * <p>Используемый API Ground Zero 1.4.0: {@code CityGenerator.city(RandomState)},
 * {@code City.owner(x,z)}, {@code City.height(x,z)}, поля {@code District.rx/rz/cx/cz/radius/kind/ax/az},
 * методы {@code Axis.line/linePos/half/avenue}.
 *
 * <p>Потокобезопасность проверена по коду Ground Zero 1.4.0: {@code CityGenerator.city()} кэширует City
 * в синхронизированной карте, а кэши City это ConcurrentHashMap, так что вызовы с серверного потока
 * параллельно с генерацией мира безопасны. Любой сбой рефлексии отключает совместимость, а не роняет игру.
 */
public final class GroundZeroCompat {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String GENERATOR_CLASS = "com.dadjo.groundzero.world.CityGenerator";

    /** Снимок района: всё, что нужно для графа улиц, без ссылок на классы Ground Zero. */
    public record DistrictInfo(int rx, int rz, int cx, int cz, double radius, String kind,
                               StreetGraph.Lines ax, StreetGraph.Lines az) {
        public long key() {
            return ((long) rx << 32) | (rz & 0xFFFFFFFFL);
        }
    }

    private static boolean resolved;
    private static boolean usable;
    private static Method cityMethod;
    private static Method ownerMethod;
    private static Method heightMethod;
    private static Field fRx, fRz, fCx, fCz, fRadius, fKind, fAx, fAz;
    private static Method axisLine, axisLinePos, axisHalf, axisAvenue;

    private static final Map<ResourceKey<Level>, Object> CITIES = new HashMap<>();
    private static final Map<ResourceKey<Level>, Map<Long, DistrictInfo>> DISTRICTS = new HashMap<>();

    private GroundZeroCompat() {
    }

    /** Генератор измерения это CityGenerator Ground Zero (в любом режиме мира). */
    public static boolean isCityGenerator(ServerLevel level) {
        return cityGeneratorClass(level.getChunkSource().getGenerator()) != null;
    }

    private static Class<?> cityGeneratorClass(ChunkGenerator generator) {
        for (Class<?> c = generator.getClass(); c != null; c = c.getSuperclass()) {
            if (GENERATOR_CLASS.equals(c.getName())) return c;
        }
        return null;
    }

    /** Район под точкой (x, z) или null: вне города, не загружен Ground Zero или сбой рефлексии. */
    public static DistrictInfo districtAt(ServerLevel level, int x, int z) {
        try {
            Object city = city(level);
            if (city == null) return null;
            Object district = ownerMethod.invoke(city, x, z);
            if (district == null) return null;

            int rx = fRx.getInt(district);
            int rz = fRz.getInt(district);
            long key = ((long) rx << 32) | (rz & 0xFFFFFFFFL);
            Map<Long, DistrictInfo> cache = DISTRICTS.computeIfAbsent(level.dimension(), k -> new HashMap<>());
            DistrictInfo cached = cache.get(key);
            if (cached != null) return cached;

            int cx = fCx.getInt(district);
            int cz = fCz.getInt(district);
            double radius = fRadius.getDouble(district);
            String kind = String.valueOf(fKind.get(district));
            StreetGraph.Lines ax = snapshot(fAx.get(district), cx, radius);
            StreetGraph.Lines az = snapshot(fAz.get(district), cz, radius);
            DistrictInfo info = new DistrictInfo(rx, rz, cx, cz, radius, kind, ax, az);
            cache.put(key, info);
            return info;
        } catch (ReflectiveOperationException | RuntimeException e) {
            disable("районы", e);
            return null;
        }
    }

    /** Высота поверхности земли по генератору Ground Zero (без построек), либо Integer.MIN_VALUE. */
    public static int surfaceY(ServerLevel level, int x, int z) {
        try {
            Object city = city(level);
            if (city == null) return Integer.MIN_VALUE;
            return (Integer) heightMethod.invoke(city, x, z);
        } catch (ReflectiveOperationException | RuntimeException e) {
            disable("высота", e);
            return Integer.MIN_VALUE;
        }
    }

    public static void forget(ResourceKey<Level> dimension) {
        CITIES.remove(dimension);
        DISTRICTS.remove(dimension);
    }

    public static void forgetAll() {
        CITIES.clear();
        DISTRICTS.clear();
    }

    private static Object city(ServerLevel level) throws ReflectiveOperationException {
        if (resolved && !usable) return null;
        ChunkGenerator generator = level.getChunkSource().getGenerator();
        Class<?> generatorClass = cityGeneratorClass(generator);
        if (generatorClass == null) return null;
        if (!resolved) resolve(generatorClass);
        if (!usable) return null;
        Object city = CITIES.get(level.dimension());
        if (city == null) {
            RandomState random = level.getChunkSource().randomState();
            city = cityMethod.invoke(generator, random);
            if (city != null) CITIES.put(level.dimension(), city);
        }
        return city;
    }

    private static void resolve(Class<?> generatorClass) {
        resolved = true;
        try {
            cityMethod = generatorClass.getMethod("city", RandomState.class);
            Class<?> cityClass = cityMethod.getReturnType();
            ownerMethod = cityClass.getMethod("owner", int.class, int.class);
            heightMethod = cityClass.getMethod("height", int.class, int.class);
            Class<?> districtClass = ownerMethod.getReturnType();
            fRx = districtClass.getField("rx");
            fRz = districtClass.getField("rz");
            fCx = districtClass.getField("cx");
            fCz = districtClass.getField("cz");
            fRadius = districtClass.getField("radius");
            fKind = districtClass.getField("kind");
            fAx = districtClass.getField("ax");
            fAz = districtClass.getField("az");
            Class<?> axisClass = fAx.getType();
            axisLine = axisClass.getMethod("line", int.class);
            axisLinePos = axisClass.getMethod("linePos", int.class);
            axisHalf = axisClass.getMethod("half", int.class);
            axisAvenue = axisClass.getMethod("avenue", int.class);
            usable = true;
            LOGGER.info("MachineAwareness: Ground Zero API найден, патрули по улицам включены");
        } catch (ReflectiveOperationException | RuntimeException e) {
            usable = false;
            LOGGER.warn("MachineAwareness: API Ground Zero не совпал с ожидаемым ({}), патрули по улицам выключены", e.toString());
        }
    }

    private static StreetGraph.Lines snapshot(Object axis, int center, double radius) throws ReflectiveOperationException {
        int kMin = (Integer) axisLine.invoke(axis, (int) Math.floor(center - radius)) - 1;
        int kMax = (Integer) axisLine.invoke(axis, (int) Math.ceil(center + radius)) + 1;
        int n = kMax - kMin + 1;
        int[] pos = new int[n];
        int[] half = new int[n];
        boolean[] avenue = new boolean[n];
        for (int k = kMin; k <= kMax; k++) {
            pos[k - kMin] = (Integer) axisLinePos.invoke(axis, k);
            half[k - kMin] = (Integer) axisHalf.invoke(axis, k);
            avenue[k - kMin] = (Boolean) axisAvenue.invoke(axis, k);
        }
        return new StreetGraph.Lines(kMin, pos, half, avenue);
    }

    private static void disable(String what, Exception e) {
        if (usable) {
            usable = false;
            LOGGER.warn("MachineAwareness: сбой при чтении Ground Zero ({}): {}. Патрули по улицам выключены.", what, e.toString());
        }
    }
}
