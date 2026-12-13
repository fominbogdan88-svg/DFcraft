package ru.dfcraft.client;

import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;
import ru.dfcraft.DFcraft;
import ru.dfcraft.KarinaEntity;

public final class KarinaRenderer extends MobRenderer<KarinaEntity, PlayerModel<KarinaEntity>> {
    private static final ResourceLocation TEXTURE =
        ResourceLocation.fromNamespaceAndPath(DFcraft.ID, "textures/entity/karina.png");

    public KarinaRenderer(EntityRendererProvider.Context context) {
        super(context, new KarinaModel(context.bakeLayer(ModelLayers.PLAYER)), 0.35f);
    }

    @Override public ResourceLocation getTextureLocation(KarinaEntity entity) { return TEXTURE; }

    private static final class KarinaModel extends PlayerModel<KarinaEntity> {
        private KarinaModel(ModelPart root) { super(root, false); }

        @Override public void setupAnim(KarinaEntity entity, float limbSwing, float limbSwingAmount,
                                        float ageInTicks, float netHeadYaw, float headPitch) {
            super.setupAnim(entity, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch);
            if (!entity.isSitting()) return;
            leftLeg.xRot = -1.35f;
            leftLeg.yRot = 0.22f;
            rightLeg.xRot = -1.35f;
            rightLeg.yRot = -0.22f;
            leftArm.xRot = -0.48f;
            leftArm.yRot = -0.12f;
            rightArm.xRot = -0.48f;
            rightArm.yRot = 0.12f;
        }
    }
}
