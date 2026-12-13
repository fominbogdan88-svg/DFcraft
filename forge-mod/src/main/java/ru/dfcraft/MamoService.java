package ru.dfcraft;

import java.util.List;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

/** Server-owned Mamo tasks, gear confiscation, apologies, and the linked Batyok finale. */
public final class MamoService {
    private static final int TASK_DURATION_SECONDS = 5 * 60;
    private static final int FIRST_VISIT_SECONDS = 45;
    private static final int REPEAT_VISIT_SECONDS = 5 * 60;
    private static final int REQUIRED_APOLOGIES = 3;
    private static final int REQUIRED_VIOLATIONS = 4;

    private record Task(Item item, int amount, String description) { }
    private static final List<Task> TASKS = List.of(
        new Task(Items.WHEAT, 12, "12 пшеницы"),
        new Task(Items.BREAD, 4, "4 хлеба"),
        new Task(Items.COOKED_CHICKEN, 3, "3 жареные курицы")
    );

    MamoService() { }

    @SubscribeEvent
    public void commands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("mamo")
            .then(Commands.literal("task").executes(context -> {
                ServerPlayer player = context.getSource().getPlayerOrException();
                CompoundTag state = DFcraft.state(player);
                if (state.getBoolean("mamoPunished")) {
                    say(player, "Мамо ждёт ещё " + Math.max(0, state.getInt("mamoApologiesRequiredCurrent") -
                        state.getInt("mamoApologiesSinceViolation")) + " извинений: /mamo apologize.");
                } else if (state.getBoolean("mamoTaskActive")) {
                    showTask(player, state);
                } else {
                    assignTask(player, state);
                }
                return 1;
            }))
            .then(Commands.literal("apologize").executes(context -> apologize(context.getSource().getPlayerOrException())))
            .then(Commands.literal("refuse").executes(context -> refuse(context.getSource().getPlayerOrException())))
            .then(Commands.literal("status").executes(context -> status(context.getSource().getPlayerOrException()))));
    }

    @SubscribeEvent
    public void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        CompoundTag state = DFcraft.state(player);
        if (!state.contains("mamoNextVisitSeconds")) state.putInt("mamoNextVisitSeconds", FIRST_VISIT_SECONDS);
    }

    @SubscribeEvent
    public void tick(TickEvent.PlayerTickEvent.Post event) {
        if (!(event.player instanceof ServerPlayer player) || player.tickCount % 20 != 0) return;
        CompoundTag state = DFcraft.state(player);

        if (state.getBoolean("mamoPunished")) enforceConfiscation(player, state);
        if (state.getBoolean("mamoTaskActive") && !GreyWorld.inside(player) && !NazarArena.inside(player)) {
            int remaining = state.getInt("mamoTaskSeconds") - 1;
            state.putInt("mamoTaskSeconds", Math.max(0, remaining));
            if (remaining <= 0) {
                violate(player, state, "Время задания истекло.");
                return;
            }
        }

        int bossRetry = state.getInt("mamoBossRetrySeconds");
        if (bossRetry > 0) state.putInt("mamoBossRetrySeconds", bossRetry - 1);
        else maybeStartBoss(player, state);
        if (state.getBoolean("mamoArcComplete") || state.getBoolean("mamoBossTriggered") ||
            state.getBoolean("nazarActive") || player.isCreative() || player.isSpectator() ||
            !player.isAlive() || GreyWorld.inside(player) || NazarArena.inside(player)) return;

        int visitSeconds = state.contains("mamoNextVisitSeconds")
            ? state.getInt("mamoNextVisitSeconds") : FIRST_VISIT_SECONDS;
        if (visitSeconds > 0) {
            state.putInt("mamoNextVisitSeconds", visitSeconds - 1);
            return;
        }
        if (hasNearbyMamo(player)) {
            state.putInt("mamoNextVisitSeconds", 30);
            return;
        }
        if (spawnMamo(player)) {
            state.putInt("mamoNextVisitSeconds", REPEAT_VISIT_SECONDS);
            say(player, "Мамо пришла. Подойдите и нажмите ПКМ, чтобы получить задание.");
        } else {
            state.putInt("mamoNextVisitSeconds", 10);
        }
    }

    static void interact(ServerPlayer player, MamoEntity mamo) {
        CompoundTag state = DFcraft.state(player);
        if (GreyWorld.inside(player) || NazarArena.inside(player)) {
            say(player, "Мамо сейчас не может поговорить с вами.");
            return;
        }
        if (state.getBoolean("mamoPunished")) {
            say(player, "Мамо: извинись " + Math.max(1, state.getInt("mamoApologiesRequiredCurrent") -
                state.getInt("mamoApologiesSinceViolation")) + " раз(а) — ПКМ или /mamo apologize.");
            return;
        }
        if (!state.getBoolean("mamoTaskActive")) {
            assignTask(player, state);
            return;
        }
        turnInTask(player, state);
    }

    private static boolean spawnMamo(ServerPlayer player) {
        if (!(player.level() instanceof ServerLevel level)) return false;
        BlockPos spawn = KarinaService.findSafePosition(level, player);
        if (spawn == null) return false;
        MamoEntity mamo = DFcraft.MAMO.get().create(level);
        if (mamo == null) return false;
        mamo.setTargetPlayer(player.getUUID());
        mamo.moveTo(spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5, player.getYRot(), 0.0f);
        if (!level.noCollision(mamo)) {
            mamo.discard();
            return false;
        }
        if (level.addFreshEntity(mamo)) return true;
        mamo.discard();
        return false;
    }

    private static boolean hasNearbyMamo(ServerPlayer player) {
        return !player.level().getEntitiesOfClass(MamoEntity.class, player.getBoundingBox().inflate(48.0),
            entity -> player.getUUID().equals(entity.targetPlayer())).isEmpty();
    }

    private static void assignTask(ServerPlayer player, CompoundTag state) {
        if (state.getBoolean("mamoPunished")) {
            say(player, "Нужно ещё " + Math.max(0, state.getInt("mamoApologiesRequiredCurrent") -
                state.getInt("mamoApologiesSinceViolation")) + " извинений: /mamo apologize.");
            return;
        }
        if (state.getBoolean("mamoArcComplete")) {
            say(player, "Мамо больше не выдаёт вам заданий.");
            return;
        }
        int index = player.getRandom().nextInt(TASKS.size());
        state.putInt("mamoTaskIndex", index);
        state.putInt("mamoTaskSeconds", TASK_DURATION_SECONDS);
        state.putBoolean("mamoTaskActive", true);
        say(player, "Мамо: принеси " + TASKS.get(index).description() +
            " за 5 минут. Вернись ко мне и нажми ПКМ. Отказ: /mamo refuse.");
    }

    private static void showTask(ServerPlayer player, CompoundTag state) {
        int index = Math.clamp(state.getInt("mamoTaskIndex"), 0, TASKS.size() - 1);
        say(player, "Задание Мамо: принести " + TASKS.get(index).description() +
            ". Осталось " + state.getInt("mamoTaskSeconds") + " с. Вернитесь к Мамо и нажмите ПКМ.");
    }

    private static void turnInTask(ServerPlayer player, CompoundTag state) {
        int index = Math.clamp(state.getInt("mamoTaskIndex"), 0, TASKS.size() - 1);
        Task task = TASKS.get(index);
        if (count(player, task.item()) < task.amount()) {
            say(player, "Мамо ждёт " + task.description() + ". Осталось " + state.getInt("mamoTaskSeconds") + " с.");
            return;
        }
        remove(player, task.item(), task.amount());
        state.putBoolean("mamoTaskActive", false);
        state.putInt("mamoTaskSeconds", 0);
        state.putInt("mamoCompletedTasks", state.getInt("mamoCompletedTasks") + 1);
        player.getInventory().setChanged();
        player.inventoryMenu.broadcastChanges();
        say(player, "Мамо: задание выполнено. Спасибо. Новое задание можно получить при следующем визите или командой /mamo task.");
    }

    private static int count(ServerPlayer player, Item item) {
        int count = 0;
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (stack.is(item)) count += stack.getCount();
        }
        return count;
    }

    private static void remove(ServerPlayer player, Item item, int amount) {
        int remaining = amount;
        for (int slot = 0; slot < player.getInventory().getContainerSize() && remaining > 0; slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (!stack.is(item)) continue;
            int taken = Math.min(remaining, stack.getCount());
            stack.shrink(taken);
            remaining -= taken;
        }
    }

    static int apologize(ServerPlayer player) {
        CompoundTag state = DFcraft.state(player);
        if (!state.getBoolean("mamoPunished")) {
            say(player, "Сейчас извиняться не за что.");
            return 0;
        }
        int localApologies = state.getInt("mamoApologiesSinceViolation") + 1;
        state.putInt("mamoApologiesSinceViolation", localApologies);
        state.putInt("mamoApologies", state.getInt("mamoApologies") + 1);
        int requiredApologies = Math.max(1, state.getInt("mamoApologiesRequiredCurrent"));
        say(player, "Мамо: извинение принято (" + localApologies + "/" + requiredApologies + ").");
        if (localApologies >= requiredApologies) {
            state.putBoolean("mamoPunished", false);
            state.putInt("mamoApologiesSinceViolation", 0);
            restoreConfiscatedItems(player, state);
            say(player, "Мамо вернула сохранённые вещи.");
            maybeStartBoss(player, state);
        }
        return 1;
    }

    private static int refuse(ServerPlayer player) {
        CompoundTag state = DFcraft.state(player);
        if (!state.getBoolean("mamoTaskActive")) {
            say(player, "У вас нет активного задания Мамо.");
            return 0;
        }
        violate(player, state, "Вы отказались от задания.");
        return 1;
    }

    private static int status(ServerPlayer player) {
        CompoundTag state = DFcraft.state(player);
        if (state.getBoolean("mamoPunished")) {
            say(player, "Нарушений: " + state.getInt("mamoViolations") + "/" + REQUIRED_VIOLATIONS +
                "; извинений всего: " + state.getInt("mamoApologies") + "; нужно ещё " +
                Math.max(0, state.getInt("mamoApologiesRequiredCurrent") - state.getInt("mamoApologiesSinceViolation")) +
                " извинений для возврата вещей.");
        } else if (state.getBoolean("mamoTaskActive")) showTask(player, state);
        else say(player, "Нарушений: " + state.getInt("mamoViolations") + "/" + REQUIRED_VIOLATIONS +
            "; извинений: " + state.getInt("mamoApologies") + ". Следующий визит Мамо — примерно через " +
            state.getInt("mamoNextVisitSeconds") + " с. Команда /mamo task выдаёт задание.");
        return 1;
    }

    private static void violate(ServerPlayer player, CompoundTag state, String reason) {
        if (state.getBoolean("mamoPunished")) return;
        state.putBoolean("mamoTaskActive", false);
        state.putInt("mamoTaskSeconds", 0);
        state.putInt("mamoViolations", state.getInt("mamoViolations") + 1);
        state.putBoolean("mamoPunished", true);
        state.putInt("mamoApologiesSinceViolation", 0);
        int apologiesAlreadyMade = Math.max(0, state.getInt("mamoApologies"));
        state.putInt("mamoApologiesRequiredCurrent",
            Math.max(1, REQUIRED_APOLOGIES - Math.min(REQUIRED_APOLOGIES, apologiesAlreadyMade)));
        state.putInt("mamoNextVisitSeconds", 30);
        player.closeContainer();
        confiscateInventory(player, state);
        say(player, "Мамо: " + reason + " Нарушение " + state.getInt("mamoViolations") +
            "/" + REQUIRED_VIOLATIONS + ". Я забираю вещи. Чтобы вернуть их, извинись " +
            state.getInt("mamoApologiesRequiredCurrent") + " раз(а): /mamo apologize.");
        if (state.getInt("mamoViolations") >= REQUIRED_VIOLATIONS &&
            state.getInt("mamoApologies") >= REQUIRED_APOLOGIES) {
            state.putBoolean("mamoPunished", false);
            state.putInt("mamoApologiesSinceViolation", 0);
            restoreConfiscatedItems(player, state);
            maybeStartBoss(player, state);
        }
    }

    private static void confiscateInventory(ServerPlayer player, CompoundTag state) {
        ListTag saved = state.getList("mamoConfiscatedItems", Tag.TAG_COMPOUND);
        var inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack.isEmpty()) continue;
            CompoundTag entry = new CompoundTag();
            entry.putInt("slot", slot);
            entry.put("stack", stack.save(player.registryAccess()));
            saved.add(entry);
            inventory.setItem(slot, ItemStack.EMPTY);
        }
        state.put("mamoConfiscatedItems", saved);
        inventory.setChanged();
        player.inventoryMenu.broadcastChanges();
    }

    private static void enforceConfiscation(ServerPlayer player, CompoundTag state) {
        // Any item obtained while punished is added to the same sealed cache, not lost.
        confiscateInventory(player, state);
    }

    private static void restoreConfiscatedItems(ServerPlayer player, CompoundTag state) {
        ListTag saved = state.getList("mamoConfiscatedItems", Tag.TAG_COMPOUND);
        var inventory = player.getInventory();
        for (int i = 0; i < saved.size(); i++) {
            CompoundTag entry = saved.getCompound(i);
            ItemStack stack = ItemStack.parseOptional(player.registryAccess(), entry.getCompound("stack"));
            if (stack.isEmpty()) continue;
            int slot = entry.getInt("slot");
            if (slot >= 0 && slot < inventory.getContainerSize() && inventory.getItem(slot).isEmpty())
                inventory.setItem(slot, stack);
            else if (!inventory.add(stack)) player.drop(stack, false);
        }
        state.remove("mamoConfiscatedItems");
        inventory.setChanged();
        player.inventoryMenu.broadcastChanges();
    }

    private static void maybeStartBoss(ServerPlayer player, CompoundTag state) {
        if (state.getBoolean("mamoArcComplete") || state.getBoolean("mamoBossTriggered") ||
            state.getBoolean("mamoPunished") || state.getBoolean("nazarActive") ||
            state.getInt("mamoViolations") < REQUIRED_VIOLATIONS || state.getInt("mamoApologies") < REQUIRED_APOLOGIES ||
            state.getInt("mamoBossRetrySeconds") > 0 || !player.isAlive() || player.isCreative() || player.isSpectator() ||
            GreyWorld.inside(player) || NazarArena.inside(player)) return;
        if (NazarArena.startFromMamo(player) == 1) {
            state.putBoolean("mamoBossTriggered", true);
            state.putBoolean("mamoTaskActive", false);
            say(player, "Три извинения и четыре нарушения позади. Мамо зовёт вас на бой с Батёком.");
        }
    }

    private static void say(ServerPlayer player, String text) {
        player.sendSystemMessage(Component.literal(text));
    }
}
