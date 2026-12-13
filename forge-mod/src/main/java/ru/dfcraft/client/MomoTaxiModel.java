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
import ru.dfcraft.DFcraft;
import ru.dfcraft.MomoTaxiEntity;

public final class MomoTaxiModel extends HierarchicalModel<MomoTaxiEntity> {
    public static final ModelLayerLocation LAYER_LOCATION = new ModelLayerLocation(
        ResourceLocation.fromNamespaceAndPath(DFcraft.ID, "momo_taxi"), "main");

    private final ModelPart root;

    public MomoTaxiModel(ModelPart root) {
        this.root = root;
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        // A broad cab, long chassis and four wheels make the taxi read clearly at its enlarged scale.
        root.addOrReplaceChild("body", CubeListBuilder.create().texOffs(0, 0)
            .addBox(-10.0F, 8.0F, -24.0F, 20.0F, 16.0F, 48.0F), PartPose.ZERO);
        root.addOrReplaceChild("wheel_left_front", CubeListBuilder.create().texOffs(200, 80)
            .addBox(-13.0F, 16.0F, -17.0F, 4.0F, 8.0F, 8.0F), PartPose.ZERO);
        root.addOrReplaceChild("wheel_left_rear", CubeListBuilder.create().texOffs(200, 80)
            .addBox(-13.0F, 16.0F, 9.0F, 4.0F, 8.0F, 8.0F), PartPose.ZERO);
        root.addOrReplaceChild("wheel_right_front", CubeListBuilder.create().texOffs(200, 80)
            .addBox(9.0F, 16.0F, -17.0F, 4.0F, 8.0F, 8.0F), PartPose.ZERO);
        root.addOrReplaceChild("wheel_right_rear", CubeListBuilder.create().texOffs(200, 80)
            .addBox(9.0F, 16.0F, 9.0F, 4.0F, 8.0F, 8.0F), PartPose.ZERO);
        return LayerDefinition.create(mesh, 256, 128);
    }

    @Override public void setupAnim(MomoTaxiEntity entity, float limbSwing, float limbSwingAmount,
                                    float ageInTicks, float netHeadYaw, float headPitch) { }

    @Override public ModelPart root() { return root; }
}
