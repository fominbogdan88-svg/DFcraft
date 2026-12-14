package ru.dfcraft.client;

import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import ru.dfcraft.DFcraft;
import ru.dfcraft.MomoEntity;

/** Momo uses Karina's player-skin appearance and companion animations. */
public final class MomoRenderer extends MobRenderer<MomoEntity, PlayerModel<MomoEntity>> {
    private static final ResourceLocation TEXTURE =
        ResourceLocation.fromNamespaceAndPath(DFcraft.ID, "textures/entity/karina.png");

    public MomoRenderer(EntityRendererProvider.Context context) {
        super(context, new MomoModel(context.bakeLayer(ModelLayers.PLAYER)), 0.35f);
    }

    @Override public ResourceLocation getTextureLocation(MomoEntity entity) { return TEXTURE; }

    @Override public Vec3 getRenderOffset(MomoEntity entity, float partialTick) {
        Vec3 offset = super.getRenderOffset(entity, partialTick);
        return entity.isSitting() ? offset.add(0.0, -0.22, 0.0) : offset;
    }

    private static final class MomoModel extends PlayerModel<MomoEntity> {
        private MomoModel(ModelPart root) { super(root, false); }

        @Override public void setupAnim(MomoEntity entity, float limbSwing, float limbSwingAmount,
                                        float ageInTicks, float netHeadYaw, float headPitch) {
            super.setupAnim(entity, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch);
            hat.visible = true;
            jacket.visible = true;
            leftPants.visible = true;
            rightPants.visible = true;
            leftSleeve.visible = true;
            rightSleeve.visible = true;
            if (!entity.isSitting()) return;
            leftLeg.xRot = -1.4137167f;
            leftLeg.yRot = 0.31415927f;
            leftLeg.zRot = -0.07853982f;
            rightLeg.xRot = -1.4137167f;
            rightLeg.yRot = -0.31415927f;
            rightLeg.zRot = 0.07853982f;
            leftArm.xRot = -0.62831855f;
            rightArm.xRot = -0.62831855f;
            leftArm.yRot = -0.08f;
            rightArm.yRot = 0.08f;
            // Keep skin overlays aligned after applying the custom seated limb pose.
            leftPants.copyFrom(leftLeg);
            rightPants.copyFrom(rightLeg);
            leftSleeve.copyFrom(leftArm);
            rightSleeve.copyFrom(rightArm);
        }
    }
}
