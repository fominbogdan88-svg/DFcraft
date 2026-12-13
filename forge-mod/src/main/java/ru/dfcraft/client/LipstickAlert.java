package ru.dfcraft.client;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import ru.dfcraft.DFcraft;

/** Short, client-side danger title shown when the LIPSTICK domain expands. */
@Mod.EventBusSubscriber(modid = DFcraft.ID, value = Dist.CLIENT)
public final class LipstickAlert {
    private static int remainingTicks;
    private static int durationTicks;

    private LipstickAlert() { }

    public static void show(int ticks) {
        durationTicks = Math.clamp(ticks, 1, 200);
        remainingTicks = durationTicks;
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent.Post event) {
        if (Minecraft.getInstance().level == null) {
            remainingTicks = 0;
            durationTicks = 0;
        } else if (remainingTicks > 0) {
            remainingTicks--;
        }
    }

    public static void render(GuiGraphics graphics) {
        if (remainingTicks <= 0) return;
        Minecraft minecraft = Minecraft.getInstance();
        int age = durationTicks - remainingTicks;
        boolean bright = (age / 6 & 1) == 0;
        int width = minecraft.getWindow().getGuiScaledWidth();
        int height = minecraft.getWindow().getGuiScaledHeight();

        // Pulse a visible red tint across the entire HUD while keeping the world legible.
        graphics.fill(0, 0, width, height, bright ? 0x60ff0018 : 0x24a00012);
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(width / 2.0, height / 2.0 - 13.0, 0.0);
        pose.scale(3.2f, 3.2f, 1.0f);
        graphics.drawCenteredString(minecraft.font,
            Component.literal("РАЗРЫВ ШВОВ").withStyle(ChatFormatting.BOLD),
            0, 0, bright ? 0xffffffff : 0xffff414a);
        pose.popPose();

        pose.pushPose();
        pose.translate(width / 2.0, height / 2.0 + 29.0, 0.0);
        pose.scale(1.65f, 1.65f, 1.0f);
        graphics.drawCenteredString(minecraft.font,
            Component.literal("(полюция неизбежна)").withStyle(ChatFormatting.BOLD),
            0, 0, bright ? 0xffffdddd : 0xffb50d22);
        pose.popPose();
    }
}
