package ru.dfcraft;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

/** Owner-only diagnostics. Normal game events remain server authoritative. */
public final class TestCommands {
    static int value(CommandSourceStack source, ServerPlayer player, String key, int amount, boolean add) {
        var state = DFcraft.state(player);
        int result = Math.clamp((add ? state.getInt(key) : 0) + amount, 0, 100);
        state.putInt(key, result);
        if (key.equals("dopamine") && result == 0) state.putInt("diProtection", 0);
        PhoneNetwork.sync(player);
        source.sendSuccess(() -> Component.literal(player.getGameProfile().getName() + ": " + key + " = " + result), false);
        return 1;
    }
    private static int status(CommandSourceStack source, ServerPlayer player) {
        var s = DFcraft.state(player);
        MomoTaxiService.TaxiView taxi = MomoTaxiService.view(player);
        String taxiStatus = taxi.active() ? ", Момо такси: X=" + taxi.x() + ", Z=" + taxi.z() : "";
        source.sendSuccess(() -> Component.literal(player.getGameProfile().getName() + ": дофамин " + s.getInt("dopamine") +
            ", зависимость " + s.getInt("addiction") + ", белок " + NutritionSystem.proteinGrams(s) + " г, K⁺ " +
            NutritionSystem.potassiumMg(s) + " мг, просмотры " + s.getInt("views") +
            ", задержка телефона " + s.getInt("cooldown") + " с" + taxiStatus), false);
        return 1;
    }
    private static int help(CommandSourceStack source) {
        source.sendSuccess(() -> Component.literal("/dfcraft_admin dopamine set <0..100> [player]; /dfcraft_admin dopamine add <-100..100> [player]."), false);
        source.sendSuccess(() -> Component.literal("/dfcraft_admin addiction set <0..100> [player]; /dfcraft_admin addiction add <-100..100> [player]."), false);
        source.sendSuccess(() -> Component.literal("/dfcraft_admin views set <0..100> [player]; /dfcraft_admin views add <-100..100> [player]."), false);
        source.sendSuccess(() -> Component.literal("Состояние: /dfcraft_admin status [player]; /dfcraft_admin reset_timers [player]; /dfcraft_admin phone."), false);
        source.sendSuccess(() -> Component.literal("Выход/визуальный тест: /dfcraft_admin escape <player>; /dfcraft_admin lipstick_alert."), false);
        source.sendSuccess(() -> Component.literal("Момо такси: /dfcraft_admin taxi <X> <Z>; /dfcraft_admin taxi_cancel."), false);
        return 1;
    }
    static int resetTimers(CommandSourceStack source, ServerPlayer player) {
        var s = DFcraft.state(player);
        for (String key : new String[]{"cooldown", "restCooldown", "foodCooldown", "craftCooldown", "walkCooldown",
                "sugarCooldown", "sugarRecovery", "sugarConfirmTimer", "doubleWhopperCooldown", "octopusChatCooldown", "surgeCooldown"})
            s.putInt(key, 0);
        s.remove("doubleWhopperMuteUntilMs");
        s.remove("doubleWhopperSpamWindowStartMs");
        s.remove("doubleWhopperSpamAttempts");
        s.remove("doubleWhopperSpamTimesMs");
        s.remove("sessions");
        s.putString("session", ""); s.putInt("sessionTimer", 0);
        s.putBoolean("spotifyActive", false); s.putBoolean("spotifyPaused", false);
        s.putInt("spotifyLease", 0); s.putInt("lipstickLease", 0);
        PhoneNetwork.sync(player);
        source.sendSuccess(() -> Component.literal("Таймеры сброшены: " + player.getGameProfile().getName()), false);
        return 1;
    }
    private static int recoverPhone(CommandSourceStack source, ServerPlayer player) {
        var s = DFcraft.state(player);
        if (s.getBoolean("freedom")) {
            source.sendFailure(Component.literal("После «Свободы?» телефон больше не выдаётся."));
            return 0;
        }
        if (s.contains("lockedPhoneRecovery")) {
            source.sendFailure(Component.literal("Телефон уже ожидает возврата. Освободите ячейку инвентаря."));
            return 0;
        }
        boolean hasPhone = player.getInventory().items.stream().anyMatch(stack -> stack.is(DFcraft.PHONE.get())) ||
            player.getOffhandItem().is(DFcraft.PHONE.get()) || player.containerMenu.getCarried().is(DFcraft.PHONE.get());
        if (hasPhone) {
            source.sendFailure(Component.literal("Телефон уже находится у вас."));
            return 0;
        }
        if (!player.getInventory().add(new net.minecraft.world.item.ItemStack(DFcraft.PHONE.get()))) {
            source.sendFailure(Component.literal("Освободите ячейку инвентаря для телефона."));
            return 0;
        }
        s.putBoolean("receivedPhone", true);
        source.sendSuccess(() -> Component.literal("Телефон восстановлен."), false);
        return 1;
    }

    @SubscribeEvent public void register(RegisterCommandsEvent event) {
        var root = Commands.literal("dfcraft_admin").requires(OwnerAccess::allowed);
        root.then(Commands.literal("help").executes(c -> help(c.getSource())));
        for (String key : new String[]{"dopamine", "addiction", "views"}) {
            var property = Commands.literal(key);
            for (String mode : new String[]{"set", "add"}) {
                boolean add = mode.equals("add");
                var number = Commands.argument("amount", IntegerArgumentType.integer(add ? -100 : 0, 100))
                    .executes(c -> value(c.getSource(), c.getSource().getPlayerOrException(), key, IntegerArgumentType.getInteger(c, "amount"), add))
                    .then(Commands.argument("player", EntityArgument.player()).executes(c ->
                        value(c.getSource(), EntityArgument.getPlayer(c, "player"), key, IntegerArgumentType.getInteger(c, "amount"), add)));
                property.then(Commands.literal(mode).then(number));
            }
            root.then(property);
        }
        root.then(Commands.literal("phone").executes(c -> recoverPhone(c.getSource(), c.getSource().getPlayerOrException())));
        root.then(Commands.literal("status")
            .executes(c -> status(c.getSource(), c.getSource().getPlayerOrException()))
            .then(Commands.argument("player", EntityArgument.player()).executes(c -> status(c.getSource(), EntityArgument.getPlayer(c, "player")))));
        root.then(Commands.literal("reset_timers")
            .executes(c -> resetTimers(c.getSource(), c.getSource().getPlayerOrException()))
            .then(Commands.argument("player", EntityArgument.player()).executes(c -> resetTimers(c.getSource(), EntityArgument.getPlayer(c, "player")))));
        root.then(Commands.literal("escape")
            .then(Commands.argument("player", EntityArgument.player()).executes(c -> {
                ServerPlayer target = EntityArgument.getPlayer(c, "player");
                int result = GreyWorld.emergencyEscape(target);
                if (result == 0) result = NazarArena.emergencyEscape(target);
                return result;
            })));
        root.then(Commands.literal("lipstick_alert").executes(c -> {
            ServerPlayer player = c.getSource().getPlayerOrException();
            PhoneNetwork.lipstickAlert(player, 60);
            c.getSource().sendSuccess(() -> Component.literal("Тест полноэкранного предупреждения LIPSTICK запущен на 3 секунды."), false);
            return 1;
        }));
        root.then(Commands.literal("taxi")
            .then(Commands.argument("x", IntegerArgumentType.integer(-29_999_984, 29_999_984))
                .then(Commands.argument("z", IntegerArgumentType.integer(-29_999_984, 29_999_984)).executes(c ->
                    MomoTaxiService.request(c.getSource().getPlayerOrException(),
                        IntegerArgumentType.getInteger(c, "x"), IntegerArgumentType.getInteger(c, "z"))))));
        root.then(Commands.literal("taxi_cancel").executes(c ->
            MomoTaxiService.cancel(c.getSource().getPlayerOrException())));
        event.getDispatcher().register(root);
    }
}
