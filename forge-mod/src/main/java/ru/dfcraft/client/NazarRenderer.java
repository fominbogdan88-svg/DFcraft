package ru.dfcraft.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;
import ru.dfcraft.NazarEntity;

public final class NazarRenderer extends MobRenderer<NazarEntity, PlayerModel<NazarEntity>> {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath("dfcraft", "textures/entity/nazar.png");
    public NazarRenderer(EntityRendererProvider.Context context) {
        super(context, new PlayerModel<>(context.bakeLayer(ModelLayers.PLAYER), false), 1.0f);
    }
    @Override protected void scale(NazarEntity entity, PoseStack stack, float partialTick) { stack.scale(2.0f, 2.0f, 2.0f); }
    @Override public ResourceLocation getTextureLocation(NazarEntity entity) { return TEXTURE; }
}
