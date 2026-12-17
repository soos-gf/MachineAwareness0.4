package dev.machineawareness;

import com.mojang.logging.LogUtils;
import dev.machineawareness.config.MAConfig;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import org.slf4j.Logger;

/**
 * Точка входа. Вся логика живёт в обработчиках событий (core.MAEvents, sense.*, ai.TargetAwareness,
 * MACommands), каждый регистрируется через @Mod.EventBusSubscriber.
 */
@Mod(MachineAwareness.MOD_ID)
public final class MachineAwareness {
    public static final String MOD_ID = "machineawareness";
    public static final Logger LOGGER = LogUtils.getLogger();

    public MachineAwareness() {
        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, MAConfig.SPEC);
        LOGGER.info("Warium: Machine Awareness 0.4.0 initialized.");
    }
}
