package ru.dfcraft.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import ru.dfcraft.DFcraft;
import ru.dfcraft.PhoneGrowth;

/** Added to the local player's arm only during their own survival inventory render. */
@Mod.EventBusSubscriber(modid = DFcraft.ID, value = Dist.CLIENT)
public final class PhoneGrowthRender {
    private PhoneGrowthRender() { }
    @SubscribeEvent public static void render(RenderPlayerEvent.Post event) {
        Minecraft client = Minecraft.getInstance();
        if (!(client.screen instanceof InventoryScreen) || client.player == null || event.getEntity() != client.player) return;
        int stage = 0;
        for (ItemStack stack : client.player.getInventory().items) stage = Math.max(stage, PhoneGrowth.stage(stack));
        if (stage == 0) return;
        Item overlay = stage == 1 ? DFcraft.PHONE_GROWN_1.get() : stage == 2 ? DFcraft.PHONE_GROWN_2.get() : DFcraft.PHONE_GROWN_3.get();
        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        event.getRenderer().getModel().rightArm.translateAndRotate(pose);
        pose.translate(0.0, 0.35, -0.14);
        pose.scale(0.35f, 0.35f, 0.35f);
        client.getItemRenderer().renderStatic(new ItemStack(overlay), ItemDisplayContext.FIXED,
            event.getPackedLight(), OverlayTexture.NO_OVERLAY, pose, event.getMultiBufferSource(), client.level, 0);
        pose.popPose();
    }
}
