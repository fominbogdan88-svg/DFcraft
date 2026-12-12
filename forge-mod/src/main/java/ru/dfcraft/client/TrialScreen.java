package ru.dfcraft.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import ru.dfcraft.PhoneNetwork;

/** Multi-select answer screen. The server checks proximity, progress and the full answer. */
public final class TrialScreen extends Screen {
    private final String[] options;
    private final boolean[] selected = new boolean[5];
    private final String feedback;
    private TrialScreen(String[] options, String feedback) {
        super(Component.literal("Испытание Ди"));
        this.options = options.clone(); this.feedback = feedback;
    }
    public static void receive(PhoneNetwork.Trial trial) {
        Minecraft mc = Minecraft.getInstance();
        if (trial.close()) { if (mc.screen instanceof TrialScreen) mc.setScreen(null); }
        else mc.setScreen(new TrialScreen(trial.options(), trial.feedback()));
    }
    @Override protected void init() {
        int x = width / 2 - 170, y = height / 2 - 105;
        for (int i = 0; i < 5; i++) {
            final int row = i;
            Button button = Button.builder(label(row), b -> {
                selected[row] = !selected[row]; b.setMessage(label(row));
            }).bounds(x + 10, y + 54 + i * 25, 320, 20).build();
            addRenderableWidget(button);
        }
        addRenderableWidget(Button.builder(Component.literal("Проверить"), b -> {
            StringBuilder answer = new StringBuilder();
            for (int i = 0; i < selected.length; i++) if (selected[i]) answer.append(i + 1);
            PhoneNetwork.send("trial_answer", answer.toString());
        }).bounds(x + 10, y + 185, 155, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Закрыть"), b -> onClose())
            .bounds(x + 175, y + 185, 155, 20).build());
    }
    private Component label(int i) {
        return Component.literal((selected[i] ? "[x] " : "[ ] ") + (i + 1) + ") " + options[i]);
    }
    @Override public void render(GuiGraphics g, int mx, int my, float partial) {
        g.fill(0, 0, width, height, 0x40000000);
        int x = width / 2 - 170, y = height / 2 - 105;
        g.fill(x, y, x + 340, y + 210, 0xee171a26);
        g.drawCenteredString(font, title, width / 2, y + 7, 0xffb8e8e6);
        g.drawWordWrap(font, Component.literal("Отметьте все ряды, где пропущена одна и та же буква."), x + 10, y + 22, 320, 0xffffffff);
        if (!feedback.isEmpty()) g.drawCenteredString(font, feedback, width / 2, y + 174, 0xffff7777);
        super.render(g, mx, my, partial);
    }
    // Screen.render may invoke this again just before it draws widgets.
    // Never let the default screen blur post-process the already drawn UI.
    @Override public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partial) { }
    @Override public boolean isPauseScreen() { return false; }
}
