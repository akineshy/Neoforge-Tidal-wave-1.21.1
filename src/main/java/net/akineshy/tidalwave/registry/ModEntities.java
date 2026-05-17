package net.akineshy.tidalwave.registry;

import net.akineshy.tidalwave.TidalWave;
import net.akineshy.tidalwave.wave.WaveEntity;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.Supplier;

public class ModEntities {

    // DeferredRegister is NeoForge's way of safely registering things
    // during the correct lifecycle phase
    public static final DeferredRegister<EntityType<?>> ENTITY_TYPES =
            DeferredRegister.create(BuiltInRegistries.ENTITY_TYPE, TidalWave.MOD_ID);

    public static final Supplier<EntityType<WaveEntity>> WAVE =
            ENTITY_TYPES.register("wave", () ->
                    EntityType.Builder.<WaveEntity>of(WaveEntity::new, MobCategory.MISC)
                            .sized(0.5f, 0.5f)
                            .clientTrackingRange(8)
                            .updateInterval(1)   // ← add this
                            .noSave()
                            .build("wave")
            );

    // Call this from TidalWave constructor
    public static void register(IEventBus modEventBus) {
        ENTITY_TYPES.register(modEventBus);
    }
}