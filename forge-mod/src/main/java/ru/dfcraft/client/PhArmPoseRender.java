package ru.dfcraft.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.effect.MobEffects;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderArmEvent;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import ru.dfcraft.DFcraft;

/** Gives the player a short, shield-like empty-hand pose during the PH blindness cue. */
@Mod.EventBusSubscriber(modid = DFcraft.ID, value = Dist.CLIENT)
public final class PhArmPoseRender {
    private PhArmPoseRender() { }

    @SubscribeEvent
    public static void thirdPersonPose(RenderPlayerEvent.Pre event) {
        if (!event.getEntity().hasEffect(MobEffects.BLINDNESS)) return;
        PlayerModel<?> model = event.getRenderer().getModel();
        HumanoidArm shieldArm = shieldArm(event.getEntity().getMainArm());
        if (shieldArm == HumanoidArm.RIGHT) model.rightArmPose = HumanoidModel.ArmPose.BLOCK;
        else model.leftArmPose = HumanoidModel.ArmPose.BLOCK;
    }

    @SubscribeEvent
    public static void firstPersonPose(RenderArmEvent event) {
        AbstractClientPlayer player = event.getPlayer();
        if (!player.hasEffect(MobEffects.BLINDNESS) || event.getArm() != shieldArm(player.getMainArm())) return;
        if (!(Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(player) instanceof PlayerRenderer renderer)) return;

        PlayerModel<?> model = renderer.getModel();
        boolean right = event.getArm() == HumanoidArm.RIGHT;
        ModelPart arm = right ? model.rightArm : model.leftArm;
        ModelPart sleeve = right ? model.rightSleeve : model.leftSleeve;
        float armX = arm.xRot, armY = arm.yRot, armZ = arm.zRot;
        float sleeveX = sleeve.xRot, sleeveY = sleeve.yRot, sleeveZ = sleeve.zRot;
        arm.xRot = arm.xRot * 0.5F - 0.9424779F;
        arm.yRot = right ? -0.5235988F : 0.5235988F;
        sleeve.xRot = arm.xRot;
        sleeve.yRot = arm.yRot;
        sleeve.zRot = arm.zRot;

        event.setCanceled(true);
        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        try {
            VertexConsumer skin = event.getMultiBufferSource().getBuffer(
                RenderType.entityCutoutNoCull(player.getSkin().texture()));
            arm.render(pose, skin, event.getPackedLight(), OverlayTexture.NO_OVERLAY);
            sleeve.render(pose, skin, event.getPackedLight(), OverlayTexture.NO_OVERLAY);
        } finally {
            pose.popPose();
            arm.xRot = armX; arm.yRot = armY; arm.zRot = armZ;
            sleeve.xRot = sleeveX; sleeve.yRot = sleeveY; sleeve.zRot = sleeveZ;
        }
    }

    private static HumanoidArm shieldArm(HumanoidArm mainArm) {
        return mainArm == HumanoidArm.RIGHT ? HumanoidArm.LEFT : HumanoidArm.RIGHT;
    }
}
