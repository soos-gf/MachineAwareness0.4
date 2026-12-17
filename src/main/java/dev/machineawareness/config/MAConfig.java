package dev.machineawareness.config;

import net.minecraftforge.common.ForgeConfigSpec;

public final class MAConfig {
    public static final ForgeConfigSpec SPEC;

    // Возможности
    public static final ForgeConfigSpec.BooleanValue PATROLS_ENABLED;
    public static final ForgeConfigSpec.BooleanValue SOUND_AWARENESS_ENABLED;
    public static final ForgeConfigSpec.BooleanValue LIGHT_AWARENESS_ENABLED;
    public static final ForgeConfigSpec.BooleanValue LIGHT_HELD_ITEMS;

    // Рой
    public static final ForgeConfigSpec.IntValue SWARM_JOIN_RADIUS;
    public static final ForgeConfigSpec.IntValue SWARM_MAX_MEMBERS;
    public static final ForgeConfigSpec.IntValue SWARM_LISTEN_RADIUS;

    // Трипод (сам трипод не меняется, подстраиваются мехи)
    public static final ForgeConfigSpec.BooleanValue APEX_AVOIDANCE_ENABLED;
    public static final ForgeConfigSpec.BooleanValue APEX_DOOMED_PANIC;
    public static final ForgeConfigSpec.BooleanValue IGNORE_TRIPOD_FAMILY;
    public static final ForgeConfigSpec.IntValue APEX_DANGER_RADIUS;
    public static final ForgeConfigSpec.IntValue APEX_HIDE_SEARCH_RADIUS;

    // Сигналы
    public static final ForgeConfigSpec.IntValue BASE_SOUND_RANGE;
    public static final ForgeConfigSpec.IntValue MAX_SOUND_RANGE;
    public static final ForgeConfigSpec.IntValue LIGHT_SIGNAL_RANGE;
    public static final ForgeConfigSpec.IntValue LIGHT_THRESHOLD;
    public static final ForgeConfigSpec.IntValue SIGNAL_MEMORY_TICKS;

    // Обнаружение игрока (ограничение дальности захвата цели)
    public static final ForgeConfigSpec.BooleanValue REQUIRE_DIRECT_LINE_OF_SIGHT;
    public static final ForgeConfigSpec.IntValue SCOUT_TARGET_RANGE;
    public static final ForgeConfigSpec.IntValue INFANTRY_TARGET_RANGE;
    public static final ForgeConfigSpec.IntValue COMMAND_TARGET_RANGE;
    public static final ForgeConfigSpec.IntValue SPECIALIST_TARGET_RANGE;
    public static final ForgeConfigSpec.IntValue AIR_TARGET_RANGE;
    public static final ForgeConfigSpec.IntValue HEAVY_TARGET_RANGE;

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();

        b.comment("Возможности мода").push("awareness");
        PATROLS_ENABLED = b.comment("Мехи патрулируют улицы районов Ground Zero.")
            .define("patrolsEnabled", true);
        SOUND_AWARENESS_ENABLED = b.comment("Мехи реагируют на звуки игрока (шаги, взрывы, стрельба).")
            .define("soundAwarenessEnabled", true);
        LIGHT_AWARENESS_ENABLED = b.comment("Мехи реагируют на свет игрока (факел в руке, лампы).")
            .define("lightAwarenessEnabled", true);
        LIGHT_HELD_ITEMS = b.comment("Считать светом предметы со свечением в руках (факел, фонарь, лава).")
            .define("lightHeldItems", true);
        b.pop();

        b.comment("Рой: группы мехов с общей целью").push("swarm");
        SWARM_JOIN_RADIUS = b.comment("Новый мех вступает в рой, лидер которого ближе этого расстояния.")
            .defineInRange("joinRadius", 48, 16, 128);
        SWARM_MAX_MEMBERS = b.comment("Максимальный размер роя.")
            .defineInRange("maxMembers", 12, 2, 32);
        SWARM_LISTEN_RADIUS = b.comment("Как далеко от лидера рой замечает сигналы.")
            .defineInRange("listenRadius", 96, 16, 256);
        b.pop();

        b.comment("Трипод. Мод Tripode не изменяется: мехи сами прячутся от его теплового луча.").push("apex");
        APEX_AVOIDANCE_ENABLED = b.comment("Мехи прячутся от трипода за зданиями или уходят из зоны обстрела.")
            .define("avoidanceEnabled", true);
        APEX_DOOMED_PANIC = b.comment("Мехи, которых луч выбрал целью (25% по UUID), уходят дальше и быстрее.")
            .define("doomedPanic", true);
        IGNORE_TRIPOD_FAMILY = b.comment("Мехи не берут целью трипода, сталкера, краулера и зонд (например, после взрыва луча).")
            .define("ignoreTripodFamily", true);
        APEX_DANGER_RADIUS = b.comment("Радиус опасности: луч бьёт примерно на 150 блоков, остальное запас.")
            .defineInRange("dangerRadius", 165, 64, 300);
        APEX_HIDE_SEARCH_RADIUS = b.comment("Как далеко от себя мех ищет укрытие.")
            .defineInRange("hideSearchRadius", 28, 8, 64);
        b.pop();

        b.comment("Сигналы").push("signals");
        BASE_SOUND_RANGE = b.defineInRange("baseSoundRange", 36, 8, 128);
        MAX_SOUND_RANGE = b.defineInRange("maxSoundRange", 72, 8, 256);
        LIGHT_SIGNAL_RANGE = b.comment("Базовая дальность света: днём 60%, ночью 150%.")
            .defineInRange("lightSignalRange", 40, 8, 128);
        LIGHT_THRESHOLD = b.comment("Минимальный уровень света (0..15), который считается заметным.")
            .defineInRange("lightThreshold", 12, 1, 15);
        SIGNAL_MEMORY_TICKS = b.comment("Сколько тиков сигнал остаётся в памяти роя.")
            .defineInRange("signalMemoryTicks", 240, 20, 6000);
        b.pop();

        b.comment("Дальность захвата цели игрока по типам мехов").push("detection");
        REQUIRE_DIRECT_LINE_OF_SIGHT = b.comment("Захват цели только при прямой видимости.")
            .define("requireDirectLineOfSight", true);
        SCOUT_TARGET_RANGE = b.defineInRange("scoutTargetRange", 48, 8, 256);
        INFANTRY_TARGET_RANGE = b.defineInRange("infantryTargetRange", 30, 8, 256);
        COMMAND_TARGET_RANGE = b.defineInRange("commandTargetRange", 40, 8, 256);
        SPECIALIST_TARGET_RANGE = b.defineInRange("specialistTargetRange", 42, 8, 256);
        AIR_TARGET_RANGE = b.defineInRange("airTargetRange", 64, 8, 256);
        HEAVY_TARGET_RANGE = b.defineInRange("heavyTargetRange", 56, 8, 256);
        b.pop();

        SPEC = b.build();
    }

    private MAConfig() {
    }
}
