package ru.dfcraft;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

/** Owner-only diagnostics. Normal game events remain server authoritative. */
public final class TestCommands {
    static final String DEBUG_SPAWN_KEY = "dfcraftTestSpawn";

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
        int happinessSeconds = Math.clamp(s.getInt("sugarVisionSeconds"), 0, 300);
        String happinessStatus = happinessSeconds > 0
            ? ", счастье " + Math.round(happinessSeconds / 3.0f) + "% (" + happinessSeconds + " с)"
            : ", счастье неактивно";
        String mamoStatus = s.getBoolean("mamoTaskActive")
            ? ", задание Мамо " + s.getInt("mamoTaskSeconds") + " с"
            : s.getBoolean("mamoPunished") ? ", Мамо ждёт извинений" : "";
        source.sendSuccess(() -> Component.literal(player.getGameProfile().getName() + ": дофамин " + s.getInt("dopamine") +
            happinessStatus + ", голод " + player.getFoodData().getFoodLevel() + "/20, зависимость " + s.getInt("addiction") +
            ", белок " + NutritionSystem.proteinGrams(s) + " г, K⁺ " + NutritionSystem.potassiumMg(s) +
            " мг, просмотры " + s.getInt("views") + ", задержка телефона " + s.getInt("cooldown") + " с" +
            mamoStatus + taxiStatus), false);
        return 1;
    }
    private static int help(CommandSourceStack source) {
        source.sendSuccess(() -> Component.literal("/dfcraft_admin dopamine set <0..100> [player]; /dfcraft_admin dopamine add <-100..100> [player]."), false);
        source.sendSuccess(() -> Component.literal("/dfcraft_admin addiction set <0..100> [player]; /dfcraft_admin addiction add <-100..100> [player]."), false);
        source.sendSuccess(() -> Component.literal("/dfcraft_admin views set <0..100> [player]; /dfcraft_admin views add <-100..100> [player]."), false);
        source.sendSuccess(() -> Component.literal("Состояние: /dfcraft_admin status [player]; /dfcraft_admin reset_timers [player]; /dfcraft_admin phone."), false);
        source.sendSuccess(() -> Component.literal("Выход/визуальный тест: /dfcraft_admin escape <player>; /dfcraft_admin lipstick_alert."), false);
        source.sendSuccess(() -> Component.literal("Момо такси: /dfcraft_admin taxi <X> <Z>; /dfcraft_admin taxi_cancel."), false);
        source.sendSuccess(() -> Component.literal("Быстрые проверки: /dfcraft_admin test help или /dfcraft_admin test all."), false);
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

    private static int testHelp(CommandSourceStack source) {
        source.sendSuccess(() -> Component.literal("/dfcraft_admin test all — комплект, питание, семейный эпизод, спутники, Счастье и 10-секундный постэффект Ди."), false);
        source.sendSuccess(() -> Component.literal("test kit; test needs; test crafting; test family; test happiness; test aftermath."), false);
        source.sendSuccess(() -> Component.literal("test spawn <karina|momo|mamo|son>; test arena; test clear; test reset."), false);
        source.sendSuccess(() -> Component.literal("test needs обнуляет голод, белок и калий; test reset возвращает их к исходным значениям. Эффект aftermath замедляет и постепенно затемняет медиа, а по окончании останавливает активные видео и музыку."), false);
        source.sendSuccess(() -> Component.literal("Для еды, крафта и семейного события нужен режим Выживание. Такси и LIPSTICK: /dfcraft_admin taxi X Z, taxi_cancel, lipstick_alert. Допамин/зависимость/просмотры: команды set/add. Задания Мамо: /mamo task/status/refuse/apologize."), false);
        return 1;
    }

    private static void give(ServerPlayer player, Item item, int count) {
        ItemStack stack = new ItemStack(item, count);
        if (!player.getInventory().add(stack)) player.drop(stack, false);
    }

    private static int testKit(CommandSourceStack source, ServerPlayer player) {
        var items = DFcraft.userFacingCustomItems();
        for (Item item : items) give(player, item, 1);
        give(player, Items.WHEAT, 12);
        give(player, Items.BREAD, 12);
        give(player, Items.CHICKEN, 8);
        give(player, Items.COOKED_CHICKEN, 6);
        give(player, Items.STICK, 1);
        player.inventoryMenu.broadcastChanges();
        source.sendSuccess(() -> Component.literal("Выдан комплект: " + items.size() +
            " предмета DFcraft, ингредиенты шаурмы и материалы заданий Мамо."), false);
        return 1;
    }

    private static int testNeeds(CommandSourceStack source, ServerPlayer player) {
        var state = DFcraft.state(player);
        state.putInt("nutritionProteinGrams", 0);
        state.putInt("nutritionPotassiumMg", 0);
        player.getFoodData().setFoodLevel(0);
        player.getFoodData().setSaturation(0.0f);
        give(player, DFcraft.BANANA.get(), 2);
        give(player, DFcraft.SHAWARMA.get(), 2);
        give(player, Items.STONE, 1);
        player.inventoryMenu.broadcastChanges();
        PhoneNetwork.sync(player);
        source.sendSuccess(() -> Component.literal("Тест питания подготовлен: голод, белок и калий обнулены; выданы бананы, шаурма и камень для проверки еды из блоков."), false);
        return 1;
    }

    private static int testCrafting(CommandSourceStack source, ServerPlayer player) {
        var state = DFcraft.state(player);
        state.putInt("nutritionProteinGrams", 20);
        give(player, Items.CHICKEN, 1);
        give(player, Items.BREAD, 1);
        player.inventoryMenu.broadcastChanges();
        PhoneNetwork.sync(player);
        source.sendSuccess(() -> Component.literal("Крафт шаурмы подготовлен: выданы курица и хлеб, белок установлен на 20 г. При успешном крафте ожидаются списание 20 г, Тьма и щит в главной руке на 80 тиков."), false);
        return 1;
    }

    private static KarinaEntity prepareFamilyTest(ServerPlayer player) {
        KarinaEntity karina = spawnTestKarina(player);
        if (karina == null) return null;
        give(player, DFcraft.SHAWARMA.get(), 2);
        player.inventoryMenu.broadcastChanges();
        return karina;
    }

    private static int testFamily(CommandSourceStack source, ServerPlayer player) {
        if (prepareFamilyTest(player) == null) {
            source.sendFailure(Component.literal("Не удалось создать Карину. Проверьте, что рядом есть безопасная поверхность."));
            return 0;
        }
        source.sendSuccess(() -> Component.literal("Семейный тест готов: покормите Карину одной шаурмой, затем съешьте вторую в течение минуты. Рождение сына ожидается через несколько секунд; тестовый сын сам исчезнет через 30 секунд."), false);
        return 1;
    }

    private static int testHappiness(CommandSourceStack source, ServerPlayer player) {
        var state = DFcraft.state(player);
        state.putInt("sugarVisionSeconds", 300);
        state.putBoolean("happinessBarConverted", false);
        DFcraft.state(player);
        PhoneNetwork.sync(player);
        source.sendSuccess(() -> Component.literal("Тест счастья включён на 300 секунд: шкала должна показать «Счастье 100%». Сброс: /dfcraft_admin test reset."), false);
        return 1;
    }

    private static int testAftermath(CommandSourceStack source, ServerPlayer player) {
        PhoneNetwork.startDiAftermath(player, 200);
        source.sendSuccess(() -> Component.literal("Клиентский постэффект Ди запущен на 10 секунд."), false);
        return 1;
    }

    private static BlockPos findTestSpawn(ServerLevel level, ServerPlayer player, Mob mob) {
        BlockPos origin = player.blockPosition();
        int[] verticalOffsets = {0, 1, -1, 2, -2};
        for (int radius = 1; radius <= 8; radius++) {
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != radius) continue;
                    for (int dy : verticalOffsets) {
                        BlockPos pos = origin.offset(dx, dy, dz);
                        if (pos.getY() <= level.getMinBuildHeight() || pos.getY() + 1 >= level.getMaxBuildHeight() ||
                            !level.hasChunkAt(pos) || !level.getWorldBorder().isWithinBounds(pos) ||
                            !level.isEmptyBlock(pos) || !level.isEmptyBlock(pos.above()) ||
                            !level.getFluidState(pos).isEmpty() || !level.getFluidState(pos.above()).isEmpty() ||
                            !level.getBlockState(pos.below()).blocksMotion()) continue;
                        mob.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, player.getYRot(), 0.0f);
                        if (level.noCollision(mob)) return pos.immutable();
                    }
                }
            }
        }
        return null;
    }

    private static boolean addTestMob(ServerPlayer player, Mob mob) {
        if (GreyWorld.inside(player) || NazarArena.inside(player) || !(player.level() instanceof ServerLevel level)) {
            mob.discard();
            return false;
        }
        BlockPos pos = findTestSpawn(level, player, mob);
        if (pos == null) {
            mob.discard();
            return false;
        }
        mob.getPersistentData().putBoolean(DEBUG_SPAWN_KEY, true);
        mob.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, player.getYRot(), 0.0f);
        if (!level.noCollision(mob) || !level.addFreshEntity(mob)) {
            mob.discard();
            return false;
        }
        return true;
    }

    private static KarinaEntity spawnTestKarina(ServerPlayer player) {
        if (!(player.level() instanceof ServerLevel level)) return null;
        KarinaEntity entity = DFcraft.KARINA.get().create(level);
        if (entity == null) return null;
        entity.setFollowTarget(player.getUUID());
        return addTestMob(player, entity) ? entity : null;
    }

    private static MomoEntity spawnTestMomo(ServerPlayer player) {
        if (!(player.level() instanceof ServerLevel level)) return null;
        MomoEntity entity = DFcraft.MOMO.get().create(level);
        if (entity == null) return null;
        entity.setFollowTarget(player.getUUID());
        return addTestMob(player, entity) ? entity : null;
    }

    private static MamoEntity spawnTestMamo(ServerPlayer player) {
        if (!(player.level() instanceof ServerLevel level)) return null;
        MamoEntity entity = DFcraft.MAMO.get().create(level);
        if (entity == null) return null;
        entity.setTargetPlayer(player.getUUID());
        return addTestMob(player, entity) ? entity : null;
    }

    private static boolean spawnTestSon(ServerPlayer player) {
        if (!(player.level() instanceof ServerLevel level)) return false;
        KarinaEntity parent = null;
        double nearest = Double.MAX_VALUE;
        for (KarinaEntity candidate : level.getEntitiesOfClass(KarinaEntity.class,
                player.getBoundingBox().inflate(48.0), entity -> !(entity instanceof MomoEntity) &&
                    entity.getPersistentData().getBoolean(DEBUG_SPAWN_KEY))) {
            double distance = player.distanceToSqr(candidate);
            if (distance < nearest) {
                nearest = distance;
                parent = candidate;
            }
        }
        if (parent == null) parent = spawnTestKarina(player);
        if (parent == null) return false;
        SonEntity son = DFcraft.SON.get().create(level);
        if (son == null) return false;
        son.setParent(parent);
        return addTestMob(player, son);
    }

    private static int testSpawn(CommandSourceStack source, ServerPlayer player, String type) {
        boolean spawned = switch (type) {
            case "karina" -> spawnTestKarina(player) != null;
            case "momo" -> spawnTestMomo(player) != null;
            case "mamo" -> spawnTestMamo(player) != null;
            case "son" -> spawnTestSon(player);
            default -> false;
        };
        if (!spawned) {
            source.sendFailure(Component.literal("Не удалось создать " + type + ". Проверьте, что рядом есть безопасная поверхность."));
            return 0;
        }
        source.sendSuccess(() -> Component.literal("Тестовая сущность создана: " + type + ". Её можно удалить командой /dfcraft_admin test clear."), false);
        return 1;
    }

    private static int clearTestSpawns(CommandSourceStack source, ServerPlayer player) {
        int[] removed = {0};
        player.level().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(64.0),
            mob -> mob.getPersistentData().getBoolean(DEBUG_SPAWN_KEY))
            .forEach(mob -> { mob.discard(); removed[0]++; });
        source.sendSuccess(() -> Component.literal("Удалено тестовых сущностей поблизости: " + removed[0] + "."), false);
        return 1;
    }

    private static int resetTestState(CommandSourceStack source, ServerPlayer player) {
        var state = DFcraft.state(player);
        state.putInt("sugarVisionSeconds", 0);
        state.putBoolean("happinessBarConverted", false);
        state.putInt("dopamine", 60);
        state.putInt("dopamineDrainSeconds", 0);
        state.putInt("nutritionProteinGrams", NutritionSystem.INITIAL_PROTEIN_GRAMS);
        state.putInt("nutritionPotassiumMg", NutritionSystem.INITIAL_POTASSIUM_MG);
        player.getFoodData().setFoodLevel(20);
        player.getFoodData().setSaturation(5.0f);
        resetTimers(source, player);
        PhoneNetwork.stopDiAftermath(player);
        int[] removed = {0};
        player.level().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(64.0),
            mob -> mob.getPersistentData().getBoolean(DEBUG_SPAWN_KEY))
            .forEach(mob -> { mob.discard(); removed[0]++; });
        source.sendSuccess(() -> Component.literal("Тестовый сброс выполнен: голод полон, шкалы восстановлены до исходных значений, тестовые сущности удалены (" + removed[0] + ")."), false);
        return 1;
    }

    private static int testArena(CommandSourceStack source, ServerPlayer player) {
        int result = NazarArena.startForTesting(player);
        if (result != 1) {
            source.sendFailure(Component.literal("Не удалось открыть арену. Проверьте, что вы живы, в обычном измерении и не участвуете в другом бою."));
            return 0;
        }
        DFcraft.state(player).putBoolean("nazarFromMamo", false);
        source.sendSuccess(() -> Component.literal("Тестовая арена запущена; требования зависимости и первого приглашения пропущены. Выход без награды: /dfcraft_admin escape wendis."), false);
        return 1;
    }

    private static int testAll(CommandSourceStack source, ServerPlayer player) {
        testKit(source, player);
        testNeeds(source, player);
        int spawned = 0;
        KarinaEntity karina = prepareFamilyTest(player);
        if (karina != null) spawned++;
        if (spawnTestMomo(player) != null) spawned++;
        if (spawnTestMamo(player) != null) spawned++;
        var state = DFcraft.state(player);
        state.putInt("sugarVisionSeconds", 300);
        state.putBoolean("happinessBarConverted", false);
        DFcraft.state(player);
        PhoneNetwork.sync(player);
        PhoneNetwork.startDiAftermath(player, 200);
        final int spawnedCount = spawned;
        source.sendSuccess(() -> Component.literal("Smoke test готов: " + spawnedCount +
            " тестовых сущностей; выданы предметы/еда, питание обнулено, Счастье 100% и запущен эффект Ди на 10 секунд. Для семейного события накормите Карину шаурмой, затем съешьте вторую порцию. /dfcraft_admin test arena запускает бой с Батёком."), false);
        return 1;
    }

    @SubscribeEvent public void register(RegisterCommandsEvent event) {
        var root = Commands.literal("dfcraft_admin").requires(OwnerAccess::allowed);
        root.then(Commands.literal("help").executes(c -> help(c.getSource())));
        var test = Commands.literal("test").executes(c -> testHelp(c.getSource()));
        test.then(Commands.literal("help").executes(c -> testHelp(c.getSource())));
        test.then(Commands.literal("all").executes(c -> testAll(c.getSource(), c.getSource().getPlayerOrException())));
        test.then(Commands.literal("kit").executes(c -> testKit(c.getSource(), c.getSource().getPlayerOrException())));
        test.then(Commands.literal("needs").executes(c -> testNeeds(c.getSource(), c.getSource().getPlayerOrException())));
        test.then(Commands.literal("crafting").executes(c -> testCrafting(c.getSource(), c.getSource().getPlayerOrException())));
        test.then(Commands.literal("family").executes(c -> testFamily(c.getSource(), c.getSource().getPlayerOrException())));
        test.then(Commands.literal("happiness").executes(c -> testHappiness(c.getSource(), c.getSource().getPlayerOrException())));
        test.then(Commands.literal("aftermath").executes(c -> testAftermath(c.getSource(), c.getSource().getPlayerOrException())));
        var spawn = Commands.literal("spawn");
        for (String type : new String[]{"karina", "momo", "mamo", "son"})
            spawn.then(Commands.literal(type).executes(c -> testSpawn(c.getSource(),
                c.getSource().getPlayerOrException(), type)));
        test.then(spawn);
        test.then(Commands.literal("arena").executes(c -> testArena(c.getSource(), c.getSource().getPlayerOrException())));
        test.then(Commands.literal("clear").executes(c -> clearTestSpawns(c.getSource(), c.getSource().getPlayerOrException())));
        test.then(Commands.literal("reset").executes(c -> resetTestState(c.getSource(), c.getSource().getPlayerOrException())));
        root.then(test);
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
