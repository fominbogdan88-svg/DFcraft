package ru.dfcraft.client;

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

    @Override public ResourceLocation getTextureLocation(MomoTaxiEntity entity) { return TEXTURE; }
}
