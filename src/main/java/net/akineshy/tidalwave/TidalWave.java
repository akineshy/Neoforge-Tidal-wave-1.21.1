package net.akineshy.tidalwave;

import net.akineshy.tidalwave.registry.ModEntities;
import net.akineshy.tidalwave.wave.WaveSpawner;
import org.slf4j.Logger;
import com.mojang.logging.LogUtils;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.common.NeoForge;

@Mod(TidalWave.MOD_ID)
public class TidalWave {

    public static final String MOD_ID = "tidalwaves";
    public static final Logger LOGGER = LogUtils.getLogger();

    public TidalWave(IEventBus modEventBus, ModContainer modContainer) {
        modEventBus.addListener(this::commonSetup);

        // Register our custom entity type
        ModEntities.register(modEventBus);

        // Register the wave spawner to listen to game events
        NeoForge.EVENT_BUS.register(new WaveSpawner());

        modContainer.registerConfig(ModConfig.Type.COMMON, Config.SPEC);
    }

    private void commonSetup(FMLCommonSetupEvent event) {
        LOGGER.info("TidalWave mod loaded!");
    }
}