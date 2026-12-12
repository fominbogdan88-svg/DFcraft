package ru.dfcraft.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Client-only launcher; app results and all rewards remain server-authoritative. */
public final class PhoneScreen extends Screen {
    private PhoneScreen() { super(Component.literal("Телефон")); }
    public static void open() { Minecraft.getInstance().setScreen(new PhoneScreen()); }

    @Override protected void init() {
        int x = width / 2, y = height / 2 - 72;
        add("TikTok", "tiktok", x - 90, y, 86);
        add("YouTube", "youtube", x + 4, y, 86);
        add("Telegram", "telegram", x - 90, y + 24, 86);
        add("18+", "adult", x + 4, y + 24, 86);
        add("Dota", "dota", x - 90, y + 48, 86);
        add("Пауза", "rest", x + 4, y + 48, 86);
        add("Набор заряда", "surge", x - 90, y + 72, 180);
        add("Встреча с Назаром", "nazar", x - 90, y + 96, 180);
    }
    private void add(String label, String command, int x, int y, int width) {
        addRenderableWidget(Button.builder(Component.literal(label), button -> {
            Minecraft client = Minecraft.getInstance();
            if (client.player != null) client.player.connection.sendCommand("dfcraft " + command);
            client.setScreen(null);
        }).bounds(x, y, width, 20).build());
    }
    @Override public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics, mouseX, mouseY, partialTick);
        int x = width / 2, y = height / 2;
        graphics.fill(x - 102, y - 105, x + 102, y + 72, 0xff191620);
        graphics.fill(x - 98, y - 101, x + 98, y + 68, 0xff30263b);
        graphics.drawCenteredString(font, title, x, y - 96, 0xffe7dbf7);
        super.render(graphics, mouseX, mouseY, partialTick);
    }
    @Override public boolean isPauseScreen() { return false; }
}
