package ru.dfcraft.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;
import ru.dfcraft.MomoTaxiEntity;

public final class MomoTaxiRenderer extends MobRenderer<MomoTaxiEntity, MomoTaxiModel> {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(
        "dfcraft", "textures/entity/momo_taxi.png");

    public MomoTaxiRenderer(EntityRendererProvider.Context context) {
        super(context, new MomoTaxiModel(context.bakeLayer(MomoTaxiModel.LAYER_LOCATION)), 0.9F);
    }

    @Override protected void scale(MomoTaxiEntity entity, PoseStack stack, float partialTick) {
        stack.scale(1.5f, 1.5f, 1.5f);
    }

    @Override public ResourceLocation getTextureLocation(MomoTaxiEntity entity) { return TEXTURE; }
}
