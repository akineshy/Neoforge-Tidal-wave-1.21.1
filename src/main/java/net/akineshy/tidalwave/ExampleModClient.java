package net.akineshy.tidalwave;

import net.akineshy.tidalwave.registry.ModEntities;
import net.akineshy.tidalwave.wave.WaveEntityRenderer;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

@Mod(value = TidalWave.MOD_ID, dist = Dist.CLIENT)
@EventBusSubscriber(modid = TidalWave.MOD_ID, value = Dist.CLIENT)
public class ExampleModClient {

    public ExampleModClient(ModContainer container) {
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
    }

    @SubscribeEvent
    static void onClientSetup(FMLClientSetupEvent event) {
        TidalWave.LOGGER.info("TidalWave client setup complete.");
    }

    // This is where we bind our WaveEntity type to its (empty) renderer
    @SubscribeEvent
    static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntities.WAVE.get(), WaveEntityRenderer::new);
    }
}