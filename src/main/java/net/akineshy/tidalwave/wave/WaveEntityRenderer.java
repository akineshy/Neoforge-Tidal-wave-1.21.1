package net.akineshy.tidalwave.wave;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;

// A renderer that renders nothing — our wave is invisible,
// it only exists to move through the world and emit particles.
public class WaveEntityRenderer extends EntityRenderer<WaveEntity> {

    public WaveEntityRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(WaveEntity entity, float entityYaw, float partialTick,
                       PoseStack poseStack, MultiBufferSource bufferSource, int packedLight) {
        // Intentionally empty — nothing to render
    }

    @Override
    public ResourceLocation getTextureLocation(WaveEntity entity) {
        // Required by the abstract class, but never used since render() is empty
        return ResourceLocation.withDefaultNamespace("textures/entity/pig/pig.png");
    }
}