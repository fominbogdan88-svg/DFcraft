package ru.dfcraft.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;
import ru.dfcraft.DFcraft;
import ru.dfcraft.SonEntity;

/** Small player-skin renderer for the short-lived child entity. */
public final class SonRenderer extends MobRenderer<SonEntity, PlayerModel<SonEntity>> {
    private static final ResourceLocation TEXTURE =
        ResourceLocation.fromNamespaceAndPath(DFcraft.ID, "textures/entity/son.png");

    public SonRenderer(EntityRendererProvider.Context context) {
        super(context, new SonModel(context.bakeLayer(ModelLayers.PLAYER)), 0.12f);
    }

    @Override protected void scale(SonEntity entity, PoseStack stack, float partialTick) {
        stack.scale(0.42f, 0.42f, 0.42f);
    }

    @Override public ResourceLocation getTextureLocation(SonEntity entity) { return TEXTURE; }

    private static final class SonModel extends PlayerModel<SonEntity> {
        private SonModel(ModelPart root) { super(root, false); }

        @Override public void setupAnim(SonEntity entity, float limbSwing, float limbSwingAmount,
                                        float ageInTicks, float netHeadYaw, float headPitch) {
            super.setupAnim(entity, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch);
            hat.visible = true;
            jacket.visible = true;
            leftPants.visible = true;
            rightPants.visible = true;
            leftSleeve.visible = true;
            rightSleeve.visible = true;
        }
    }
}
