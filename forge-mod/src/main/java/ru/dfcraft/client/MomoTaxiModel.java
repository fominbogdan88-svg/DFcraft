package ru.dfcraft.client;

import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import ru.dfcraft.DFcraft;
import ru.dfcraft.MomoTaxiEntity;

public final class MomoTaxiModel extends HierarchicalModel<MomoTaxiEntity> {
    public static final ModelLayerLocation LAYER_LOCATION = new ModelLayerLocation(
        ResourceLocation.fromNamespaceAndPath(DFcraft.ID, "momo_taxi"), "main");

    private final ModelPart root;
    private final ModelPart leftElytra;
    private final ModelPart rightElytra;

    public MomoTaxiModel(ModelPart root) {
        this.root = root;
        leftElytra = root.getChild("left_elytra");
        rightElytra = root.getChild("right_elytra");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        // The side UVs carry the complete MOMO TAXI livery; custom wheel and wing parts
        // sit outside the body so the transparent wheel arches remain real openings.
        root.addOrReplaceChild("body", CubeListBuilder.create().texOffs(0, 0)
            .addBox(-10.0F, 8.0F, -24.0F, 20.0F, 16.0F, 48.0F), PartPose.ZERO);
        CubeListBuilder wheel = CubeListBuilder.create().texOffs(200, 80);
        root.addOrReplaceChild("wheel_left_front", wheel.addBox(-13.0F, 16.0F, -17.0F, 4.0F, 8.0F, 8.0F), PartPose.ZERO);
        root.addOrReplaceChild("wheel_left_rear", CubeListBuilder.create().texOffs(200, 80)
            .addBox(-13.0F, 16.0F, 9.0F, 4.0F, 8.0F, 8.0F), PartPose.ZERO);
        root.addOrReplaceChild("wheel_right_front", CubeListBuilder.create().texOffs(200, 80)
            .addBox(9.0F, 16.0F, -17.0F, 4.0F, 8.0F, 8.0F), PartPose.ZERO);
        root.addOrReplaceChild("wheel_right_rear", CubeListBuilder.create().texOffs(200, 80)
            .addBox(9.0F, 16.0F, 9.0F, 4.0F, 8.0F, 8.0F), PartPose.ZERO);
        root.addOrReplaceChild("left_elytra", CubeListBuilder.create().texOffs(0, 96)
            .addBox(-16.0F, 0.0F, -7.0F, 16.0F, 1.0F, 14.0F), PartPose.offset(0.0F, 7.0F, -12.0F));
        root.addOrReplaceChild("right_elytra", CubeListBuilder.create().texOffs(18, 96)
            .addBox(0.0F, 0.0F, -7.0F, 16.0F, 1.0F, 14.0F), PartPose.offset(0.0F, 7.0F, -12.0F));
        return LayerDefinition.create(mesh, 256, 128);
    }

    @Override public void setupAnim(MomoTaxiEntity entity, float limbSwing, float limbSwingAmount,
                                    float ageInTicks, float netHeadYaw, float headPitch) {
        if (entity.isFlyingAway()) {
            float flutter = Mth.sin(ageInTicks * 0.55F) * 0.08F;
            leftElytra.zRot = flutter;
            rightElytra.zRot = -flutter;
        } else {
            leftElytra.zRot = 1.28F;
            rightElytra.zRot = -1.28F;
        }
    }

    @Override public ModelPart root() { return root; }
}
