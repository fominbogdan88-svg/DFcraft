package ru.dfcraft.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import ru.dfcraft.PhoneNetwork;

/** Phone UI; the server decides every result and sends the displayed state. */
public final class PhoneScreen extends Screen {
    private String page = "home";
    private EditBox input;
    private PhoneScreen() { super(Component.literal("Телефон")); }
    public static void open() {
        PhoneNetwork.send("sync", "");
        Minecraft.getInstance().setScreen(new PhoneScreen());
    }
    private void go(String next) { page = next; rebuildWidgets(); }
    private void send(String action) { PhoneNetwork.send(action, ""); }
    private void button(String label, int x, int y, int w, Runnable action) {
        addRenderableWidget(Button.builder(Component.literal(label), b -> action.run()).bounds(x, y, w, 20).build());
    }
    @Override protected void init() {
        int x = width / 2 - 100, y = height / 2 - 100;
        input = null;
        if (page.equals("home")) {
            button("TikTok", x+10,y+32,87, () -> { send("tiktok"); go("app"); });
            button("YouTube", x+103,y+32,87, () -> { send("youtube"); go("app"); });
            button("Telegram", x+10,y+57,87, () -> { send("telegram"); go("chat"); });
            button("18+", x+103,y+57,87, () -> { send("adult"); go("adult"); });
            button("Dota", x+10,y+82,87, () -> { send("dota"); go("dota"); });
            button("Плюшки", x+103,y+82,87, () -> go("perks"));
            button("ОКТОПУС", x+10,y+107,180, () -> { send("octopus"); go("octopus"); });
        } else {
            button("Назад", x+10,y+170,87, () -> { send("cancel"); go("home"); });
            switch (page) {
                case "adult" -> {
                    button("Да",x+10,y+92,87, () -> { send("yes"); go("app"); });
                    button("Нет",x+103,y+92,87, () -> { send("no"); go("home"); });
                }
                case "dota" -> {
                    button("Атака",x+10,y+92,87, () -> send("dota_attack"));
                    button("Защита",x+103,y+92,87, () -> send("dota_defend"));
                }
                case "perks" -> {
                    button("Кирка",x+10,y+62,87, () -> send("surge_pickaxe"));
                    button("Топор",x+103,y+62,87, () -> send("surge_axe"));
                    button("Лопата",x+10,y+87,87, () -> send("surge_shovel"));
                    button("Меч",x+103,y+87,87, () -> send("surge_sword"));
                }
                case "octopus" -> {
                    button("Быстрый заряд",x+10,y+54,180, () -> { send("octopus_charge"); go("app"); });
                    button("Магазин сахарочка",x+10,y+79,180, () -> { send("shop"); go("shop"); });
                }
                case "shop" -> {
                    button("Искра · 1 алмаз",x+10,y+54,180, () -> { send("buy_spark"); go("order"); });
                    button("Волна · 2 алмаза",x+10,y+79,180, () -> { send("buy_wave"); go("order"); });
                    button("Чёрный · 4 алмаза",x+10,y+104,180, () -> { send("buy_black"); go("order"); });
                }
                case "order" -> {
                    button("Заказать",x+10,y+92,87, () -> { send("order_yes"); go("app"); });
                    button("Отмена",x+103,y+92,87, () -> { send("order_no"); go("shop"); });
                }
                case "chat" -> {
                    input = new EditBox(font,x+10,y+140,120,20,Component.literal("Сообщение"));
                    input.setMaxLength(160); addRenderableWidget(input);
                    button("→",x+135,y+140,55, () -> {
                        if (input != null && !input.getValue().isBlank()) {
                            PhoneNetwork.send("chat_message",input.getValue()); input.setValue("");
                        }
                    });
                }
            }
        }
    }
    @Override public void render(GuiGraphics g, int mx, int my, float partial) {
        renderBackground(g,mx,my,partial);
        int x=width/2-100, y=height/2-100;
        g.fill(x,y,x+200,y+196,0xff191620);
        g.fill(x+4,y+4,x+196,y+192,0xff30263b);
        var state = PhoneClientState.get();
        g.drawCenteredString(font, page.equals("home") ? "Телефон · " + state.dopamine() + "%" : pageTitle(),x+100,y+10,0xffe7dbf7);
        if (page.equals("chat")) {
            var lines = font.split(Component.literal(state.chat()),180);
            int start = Math.max(0,lines.size()-9);
            for (int i=start;i<lines.size();i++) g.drawString(font,lines.get(i),x+10,y+32+(i-start)*10,0xffeeeeee,false);
        } else if (!page.equals("home")) {
            String info = switch (page) {
                case "adult" -> "Продолжить? Контент не показывается.";
                case "perks" -> "От 85: выберите до двух предметов.";
                case "dota" -> state.session().equals("dota") ? "Раунд " + Math.min(3,state.dotaStep()+1) + "/3 · " + state.timer() + " с" : "Матч не запущен.";
                case "app" -> state.session().isEmpty() ? "Приложение закрыто." : "Осталось: " + state.timer() + " с";
                default -> "";
            };
            g.drawWordWrap(font,Component.literal(info),x+10,y+32,180,0xffeeeeee);
            if (!state.status().isEmpty()) g.drawWordWrap(font,Component.literal(state.status()),x+10,y+120,180,0xfff6d57c);
        }
        super.render(g,mx,my,partial);
    }
    private String pageTitle() { return switch(page) {
        case "chat" -> "Telegram"; case "adult" -> "18+"; case "dota" -> "Dota";
        case "perks" -> "Плюшки"; case "octopus", "shop", "order" -> "ОКТОПУС"; default -> "Приложение";
    }; }
    @Override public void onClose() { send("cancel"); super.onClose(); }
    @Override public boolean isPauseScreen() { return false; }
}
