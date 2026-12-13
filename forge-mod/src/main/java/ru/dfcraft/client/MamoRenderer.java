package ru.dfcraft.client;

import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;
import ru.dfcraft.DFcraft;
import ru.dfcraft.MamoEntity;

/** Player-skin renderer for the Mamo visitor. */
public final class MamoRenderer extends MobRenderer<MamoEntity, PlayerModel<MamoEntity>> {
    private static final ResourceLocation TEXTURE =
        ResourceLocation.fromNamespaceAndPath(DFcraft.ID, "textures/entity/mamo.png");

    public MamoRenderer(EntityRendererProvider.Context context) {
        super(context, new MamoModel(context.bakeLayer(ModelLayers.PLAYER)), 0.35f);
    }

    @Override public ResourceLocation getTextureLocation(MamoEntity entity) { return TEXTURE; }

    private static final class MamoModel extends PlayerModel<MamoEntity> {
        private MamoModel(ModelPart root) { super(root, false); }

        @Override public void setupAnim(MamoEntity entity, float limbSwing, float limbSwingAmount,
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
