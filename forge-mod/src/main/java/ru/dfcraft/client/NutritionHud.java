package ru.dfcraft.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import ru.dfcraft.NutritionSystem;

/** Small server-synchronised nutrient meters positioned over health and food. */
public final class NutritionHud {
    private static final int METER_WIDTH = 81;
    private NutritionHud() { }

    public static void render(GuiGraphics graphics) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.screen != null) return;
        var state = PhoneClientState.get();
        int width = mc.getWindow().getGuiScaledWidth();
        int height = mc.getWindow().getGuiScaledHeight();
        if (state.proteinGrams() >= NutritionSystem.HIGH_PROTEIN_GRAMS)
            drawHighProteinWarning(graphics, mc, width, height);
        int y = height - 69;
        int healthX = width / 2 - 91;
        int foodX = width / 2 + 10;
        drawMeter(graphics, mc, healthX, y,
            Component.translatable("hud.dfcraft.potassium", state.potassiumMg()).getString(),
            state.potassiumMg() / (float)NutritionSystem.MAX_POTASSIUM_MG, 0xff53d7e8);
        drawMeter(graphics, mc, foodX, y,
            Component.translatable("hud.dfcraft.protein", state.proteinGrams()).getString(),
            state.proteinGrams() / (float)NutritionSystem.MAX_PROTEIN_GRAMS, 0xffffbd58);
    }

    private static void drawHighProteinWarning(GuiGraphics graphics, Minecraft mc, int width, int height) {
        boolean bright = (mc.player.tickCount / 6 & 1) == 0;
        graphics.fill(0, 0, width, height, bright ? 0x55b8001c : 0x32950016);
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(width / 2.0, height / 2.0 - 22.0, 0.0);
        pose.scale(1.8f, 1.8f, 1.0f);
        graphics.drawCenteredString(mc.font, Component.literal("ВЫСОКИЙ УРОВЕНЬ БЕЛКА"), 0, 0,
            bright ? 0xffffffff : 0xffffc7d0);
        pose.popPose();
        graphics.drawCenteredString(mc.font,
            Component.literal("Подойдите к спутнице, посадите её палкой и нажмите G."),
            width / 2, height / 2 + 16, 0xffffffff);
    }

    private static void drawMeter(GuiGraphics graphics, Minecraft mc, int x, int y,
                                  String label, float progress, int color) {
        graphics.fill(x - 2, y - 2, x + METER_WIDTH + 2, y + 15, 0x990b1020);
        graphics.drawString(mc.font, label, x, y, 0xfff5f5ff, true);
        int barY = y + 10;
        graphics.fill(x, barY, x + METER_WIDTH, barY + 4, 0xff292d39);
        int fill = Math.clamp(Math.round(METER_WIDTH * progress), 0, METER_WIDTH);
        if (fill > 0) graphics.fill(x, barY, x + fill, barY + 4, color);
        graphics.fill(x, barY, x + METER_WIDTH, barY + 1, 0x55ffffff);
    }
}
