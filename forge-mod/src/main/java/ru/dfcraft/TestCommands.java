package ru.dfcraft;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

/** Operator-only diagnostics. Normal game events remain server authoritative. */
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
        source.sendSuccess(() -> Component.literal(player.getGameProfile().getName() + ": дофамин " + s.getInt("dopamine") +
            ", зависимость " + s.getInt("addiction") + ", просмотры " + s.getInt("views") +
            ", задержка телефона " + s.getInt("cooldown") + " с"), false);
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
        event.getDispatcher().register(root);
    }
}
