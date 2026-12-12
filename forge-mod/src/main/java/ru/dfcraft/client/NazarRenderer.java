package ru.dfcraft.client;

import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;
import ru.dfcraft.NazarEntity;

public final class NazarRenderer extends MobRenderer<NazarEntity, PlayerModel<NazarEntity>> {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath("dfcraft", "textures/entity/nazar.png");
    public NazarRenderer(EntityRendererProvider.Context context) {
        super(context, new PlayerModel<>(context.bakeLayer(ModelLayers.PLAYER), false), 0.5f);
    }
    @Override public ResourceLocation getTextureLocation(NazarEntity entity) { return TEXTURE; }
}
