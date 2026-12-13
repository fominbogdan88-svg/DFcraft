package ru.dfcraft;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.util.Set;
import java.util.UUID;

/** Server-authoritative first implementation of the isolated grey-world trial. */
public final class GreyWorld {
    static final ResourceKey<Level> DIMENSION = ResourceKey.create(Registries.DIMENSION,
        ResourceLocation.fromNamespaceAndPath("dfcraft", "grey_pit"));
    private static final ResourceKey<Level> LEGACY = ResourceKey.create(Registries.DIMENSION,
        ResourceLocation.fromNamespaceAndPath("dfcraft", "grey_world"));

    static boolean inside(Player player) { return player.level().dimension().equals(DIMENSION) || player.level().dimension().equals(LEGACY); }
    private static void say(ServerPlayer p, String text) { p.sendSystemMessage(Component.literal(text)); }
    private static int originX(UUID id) { return ((int)(id.getMostSignificantBits() & 0x3ffffL) - 131072) * 64; }
    private static int originZ(UUID id) { return ((int)(id.getLeastSignificantBits() & 0x3ffffL) - 131072) * 64; }
    private static BlockPos pos(ServerPlayer p, int x, int y, int z) {
        return new BlockPos(originX(p.getUUID()) + x, y, originZ(p.getUUID()) + z);
    }
    private static boolean near(ServerPlayer p, BlockPos b) { return p.distanceToSqr(b.getX() + .5, b.getY() + .5, b.getZ() + .5) < 16; }

    private static final int[] LECTERN_X = {8, 16, 24};

    private static void prepare(ServerLevel level, ServerPlayer player, CompoundTag s) {
        // Safety floor for existing/generated chunks; the new dimension itself is flat.
        for (int x = 0; x <= 31; x++) for (int z = 0; z <= 8; z++) {
            level.setBlockAndUpdate(pos(player, x, 64, z), Blocks.GRAY_CONCRETE.defaultBlockState());
            for (int y = 65; y <= 67; y++) level.setBlockAndUpdate(pos(player, x, y, z), Blocks.AIR.defaultBlockState());
        }
        for (int x : LECTERN_X) level.setBlockAndUpdate(pos(player, x, 65, 4), Blocks.LECTERN.defaultBlockState());
        int[] pool = new int[RussianTrial.count()];
        for (int i = 0; i < pool.length; i++) pool[i] = i;
        for (int i = 0; i < 3; i++) {
            int j = i + player.getRandom().nextInt(pool.length - i);
            int tmp = pool[i]; pool[i] = pool[j]; pool[j] = tmp;
            s.putInt("greyQuestion" + i, pool[i]);
        }
        s.putInt("greySolved", 0);
        s.putInt("greySelected", -1);
        s.putInt("greyStage", 0);
        s.putInt("greyBuildVersion", 3);
        s.putInt("greyDiTimer", 0);
        village(level, player, s);
    }
    /** Three small abandoned grey houses and a bare tree, clear of all three lecterns. */
    private static void village(ServerLevel level, ServerPlayer p, CompoundTag s) {
        int[][] houses = {{4, -10}, {15, 11}, {25, -10}};
        for (int[] house : houses) {
            int ox = house[0], oz = house[1];
            for (int x = 0; x < 5; x++) for (int z = 0; z < 5; z++) {
                level.setBlockAndUpdate(pos(p, ox + x, 64, oz + z), Blocks.GRAY_CONCRETE.defaultBlockState());
                for (int y = 65; y <= 68; y++) {
                    boolean boundary = x == 0 || x == 4 || z == 0 || z == 4;
                    boolean doorway = z == (oz < 0 ? 4 : 0) && x == 2 && y <= 66;
                    boolean window = y == 67 && ((x == 0 || x == 4) && z == 2);
                    var block = !boundary || doorway ? Blocks.AIR : window ? Blocks.LIGHT_GRAY_STAINED_GLASS : Blocks.GRAY_CONCRETE;
                    level.setBlockAndUpdate(pos(p, ox + x, y, oz + z), block.defaultBlockState());
                }
                level.setBlockAndUpdate(pos(p, ox + x, 69, oz + z), Blocks.DEEPSLATE_TILES.defaultBlockState());
            }
        }
        // A single leafless tree, built from blocks so it is deterministic and needs no sapling ticks.
        for (int y = 65; y <= 71; y++) level.setBlockAndUpdate(pos(p, 15, y, -3), Blocks.DEEPSLATE_TILES.defaultBlockState());
        for (int dx = -2; dx <= 2; dx++) level.setBlockAndUpdate(pos(p, 15 + dx, 70, -3), Blocks.DEEPSLATE_TILES.defaultBlockState());
        for (int dz = -2; dz <= 2; dz++) level.setBlockAndUpdate(pos(p, 15, 71, -3 + dz), Blocks.DEEPSLATE_TILES.defaultBlockState());
        s.putInt("greyVillageVersion", 1);
    }
    private static void title(ServerPlayer player) {
        player.connection.send(new ClientboundSetTitlesAnimationPacket(10, 80, 20));
        player.connection.send(new ClientboundSetSubtitleTextPacket(Component.literal("Решите три задания, чтобы вернуться")));
        player.connection.send(new ClientboundSetTitleTextPacket(Component.literal("ДОФАМИНОВАЯ ЯМА")));
    }
    private static boolean apparition(ServerPlayer p, int stage) {
        // Prefer a visible location at the intended distance; if the terrain blocks it,
        // search progressively closer safe ground, including behind the player.
        double[] distances = stage == 0 ? new double[]{24, 18, 12} :
            stage == 1 ? new double[]{14, 10, 8} : new double[]{6, 5};
        ServerLevel level = (ServerLevel)p.level();
        var look = p.getLookAngle();
        double forward = Math.atan2(look.z, look.x);
        for (int pass = 0; pass < distances.length; pass++) {
            for (int attempt = 0; attempt < 32; attempt++) {
                double arc = pass == 0 ? Math.PI / 2 : Math.PI * 2;
                double angle = forward + (p.getRandom().nextDouble() - 0.5) * arc;
                double radius = distances[pass] + p.getRandom().nextDouble() * (pass == 0 ? 6 : 3);
                int x = (int)Math.floor(p.getX() + Math.cos(angle) * radius);
                int z = (int)Math.floor(p.getZ() + Math.sin(angle) * radius);
                for (int dy = -8; dy <= 8; dy++) {
                    BlockPos spawn = new BlockPos(x, (int)Math.floor(p.getY()) + dy, z);
                    if (!level.hasChunkAt(spawn) || !level.getWorldBorder().isWithinBounds(spawn) ||
                        !level.isEmptyBlock(spawn) || !level.isEmptyBlock(spawn.above()) ||
                        !level.getBlockState(spawn.below()).blocksMotion()) continue;
                    DiEntity di = DFcraft.DI.get().create(level);
                    if (di == null) return false;
                    di.configure(p, stage);
                    float yaw = (float)(Math.atan2(p.getZ() - (z + .5), p.getX() - (x + .5)) * 180.0 / Math.PI) - 90;
                    di.moveTo(x + .5, spawn.getY(), z + .5, yaw, 0);
                    if (!level.noCollision(di) || (pass < distances.length - 1 && !p.hasLineOfSight(di))) continue;
                    di.setYHeadRot(yaw);
                    if (!level.addFreshEntity(di)) continue;
                    p.playNotifySound(SoundEvents.ENDERMAN_STARE, SoundSource.AMBIENT,
                        stage == 0 ? 0.22f : stage == 1 ? 0.30f : 0.38f, stage == 0 ? 0.65f : 0.80f);
                    return true;
                }
            }
        }
        return false;
    }

    private static void enter(ServerPlayer p, CompoundTag state) {
        ServerLevel grey = p.getServer().getLevel(DIMENSION);
        if (grey == null) return;
        state.putString("returnDimension", p.level().dimension().location().toString());
        state.putDouble("returnX", p.getX());
        state.putDouble("returnY", p.getY());
        state.putDouble("returnZ", p.getZ());
        state.putFloat("returnYaw", p.getYRot());
        state.putFloat("returnPitch", p.getXRot());
        state.putBoolean("greyActive", true);
        state.putInt("diCountdown", 0);
        state.putInt("diProtection", 0);
        prepare(grey, p, state);
        state.putString("session", "");
        state.putInt("sessionTimer", 0);
        state.remove("sessions");
        state.putBoolean("spotifyActive", false);
        state.putBoolean("spotifyPaused", false);
        state.putInt("spotifyLease", 0);
        state.putInt("lipstickLease", 0);
        boolean moved = p.teleportTo(grey, pos(p, 3, 65, 4).getX() + .5, 65, pos(p, 3, 65, 4).getZ() + .5,
            Set.of(), p.getYRot(), p.getXRot());
        if (!moved) state.putBoolean("greyActive", false);
        else {
            state.putBoolean("addictionBarUnlocked", true);
            title(p);
            say(p, "Решите задания — или ударьте Ди, чтобы немедленно вернуться. Удар навсегда лишит мир красок и музыки; привычные приложения больше не принесут дофамин.");
        }
    }
    private static boolean relocate(ServerPlayer p, CompoundTag s) {
        ResourceLocation id = ResourceLocation.tryParse(s.getString("returnDimension"));
        ServerLevel target = id == null ? null : p.getServer().getLevel(ResourceKey.create(Registries.DIMENSION, id));
        BlockPos safe = target == null ? null : SafeReturn.find(target,
            s.getDouble("returnX"), s.getDouble("returnY"), s.getDouble("returnZ"), 6);
        if (safe == null) {
            target = p.getServer().overworld();
            BlockPos spawn = target.getSharedSpawnPos();
            safe = SafeReturn.find(target, spawn.getX() + .5, spawn.getY() + 1, spawn.getZ() + .5, 16);
        }
        if (target == null || safe == null || !p.teleportTo(target,
                safe.getX() + .5, safe.getY(), safe.getZ() + .5, Set.of(),
                s.getFloat("returnYaw"), s.getFloat("returnPitch"))) {
            say(p, "Не удалось найти безопасное место для возвращения. Попробуйте ещё раз.");
            return false;
        }
        return true;
    }
    private static void exit(ServerPlayer p, CompoundTag s) {
        if (!p.level().dimension().equals(DIMENSION) || !s.getBoolean("greyActive") || s.getInt("greySolved") != 7) return;
        if (!relocate(p, s)) return;
        s.putInt("phoneGrowStage", 0);
        s.putInt("phoneGrowTimer", 0);
        s.putInt("dopamine", 60);
        s.putInt("sugarRecovery", 0);
        s.putInt("diProtection", 300);
        s.putBoolean("greyActive", false);
        DFcraft.grantFreedom(p);
        p.playNotifySound(SoundEvents.PLAYER_LEVELUP, SoundSource.AMBIENT, .4f, 1.0f);
        say(p, "Вы вернулись. Ди больше не удерживает вас.");
        DFcraft.storyOctopus(p, "Мы заметили, что ты больше не нуждаешься в наших услугах. Будем скучать.");
    }

    static boolean strikeDi(ServerPlayer p) {
        CompoundTag s = DFcraft.state(p);
        if (!inside(p) || !s.getBoolean("greyActive") || !relocate(p, s)) return false;
        s.putBoolean("greyActive", false);
        s.putBoolean("diBargain", true);
        p.playNotifySound(SoundEvents.ENDERMAN_TELEPORT, SoundSource.AMBIENT, .5f, .7f);
        s.putInt("octopusMessageTimer", 10);
        s.putInt("dopamine", 60);
        s.putInt("dopamineDrainSeconds", 0);
        s.putInt("diCountdown", 0);
        s.putString("session", "");
        s.remove("sessions");
        s.putBoolean("spotifyActive", false);
        s.putBoolean("spotifyPaused", false);
        s.putInt("spotifyLease", 0);
        s.putInt("lipstickLease", 0);
        closeTrialForBargain(p);
        PhoneNetwork.sync(p);
        PhoneNetwork.startDiAftermath(p, 200);
        say(p, "Вы ударили Ди и вернулись. Мир навсегда серый и без музыки; дофамин дают товары и заряд OCTOPUS, а также сообщения в группе «дабл воперр».");
        DFcraft.storyOctopus(p, "Мы видели, что произошло. Теперь вокруг всё кажется пустым? Не переживай. У нас есть то, что тебе нужно.");
        return true;
    }

    private static void closeTrialForBargain(ServerPlayer p) { PhoneNetwork.closeTrial(p); }

    static int emergencyEscape(ServerPlayer p) {
        CompoundTag s = DFcraft.state(p);
        if (!s.getBoolean("greyActive")) return 0;
        if (!relocate(p, s)) return 0;
        int solved = s.getInt("greySolved");
        s.putBoolean("greyActive", false);
        s.putInt("greySit", 0);
        s.putInt("diProtection", 300);
        if (solved != 7) PhoneNetwork.startDiAftermath(p, 200);
        say(p, "Администратор вернул вас из Серого мира. Зависимость не изменена.");
        return 1;
    }

    static int answer(ServerPlayer p, String choice) {
        CompoundTag s = DFcraft.state(p);
        int selected = s.getInt("greySelected");
        if (!p.level().dimension().equals(DIMENSION) || !s.getBoolean("greyActive") ||
            selected < 0 || selected >= 3 || (s.getInt("greySolved") & (1 << selected)) != 0 ||
            !near(p, pos(p, LECTERN_X[selected], 65, 4))) {
            PhoneNetwork.closeTrial(p); return 0;
        }
        int question = s.getInt("greyQuestion" + selected);
        if (!RussianTrial.correct(question, choice)) {
            PhoneNetwork.openTrial(p, RussianTrial.options(question), "Ответ неверный. Попробуйте ещё раз.");
            return 0;
        }
        int solved = s.getInt("greySolved") | (1 << selected);
        s.putInt("greySolved", solved);
        s.putInt("greySelected", -1);
        PhoneNetwork.closeTrial(p);
        say(p, "Решено заданий: " + Integer.bitCount(solved) + "/3.");
        if (solved == 7) {
            say(p, "Ди отпускает вас.");
            exit(p, s);
        }
        return 1;
    }

    @SubscribeEvent public void commands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("di_return")
            .then(Commands.argument("confirm", StringArgumentType.word()).executes(c -> {
                ServerPlayer p = c.getSource().getPlayerOrException();
                if (StringArgumentType.getString(c, "confirm").equals("yes")) exit(p, DFcraft.state(p));
                return 1;
            })));
        event.getDispatcher().register(Commands.literal("di_answer")
            .then(Commands.argument("choice", StringArgumentType.word()).executes(c ->
                answer(c.getSource().getPlayerOrException(), StringArgumentType.getString(c, "choice")))));
    }

    @SubscribeEvent public void tick(TickEvent.PlayerTickEvent.Post event) {
        if (!(event.player instanceof ServerPlayer p)) return;
        CompoundTag s = DFcraft.state(p);
        if (NazarArena.inside(p)) return;
        if (s.getBoolean("greyActive") && !p.level().dimension().equals(DIMENSION)) {
            ServerLevel grey = p.getServer().getLevel(DIMENSION);
            if (grey != null) {
                if (s.getInt("greyBuildVersion") < 3) prepare(grey, p, s);
                BlockPos start = pos(p, 3, 65, 4);
                if (p.teleportTo(grey, start.getX()+.5, start.getY(), start.getZ()+.5, Set.of(), p.getYRot(), p.getXRot())) title(p);
            }
            return;
        }
        if (!inside(p)) {
            if (p.tickCount % 20 != 0) return;
            int protection = s.getInt("diProtection");
            if (protection > 0) s.putInt("diProtection", protection - 1);
            // Hitting Di is an irreversible ending; never start another transfer for this player.
            if (s.getBoolean("freedom") || s.getBoolean("diBargain")) {
                s.putInt("diGlimpse", 0); s.putInt("diCountdown", 0); return;
            }
            int dopamine = s.getInt("dopamine");
            if (dopamine <= 15) {
                int glimpse = s.getInt("diGlimpse");
                if (glimpse <= 0) {
                    int stage = Math.clamp(s.getInt("diApproachStage"), 0, 2);
                    boolean seen = apparition(p, stage);
                    if (seen) {
                        s.putInt("diApproachStage", Math.min(2, stage + 1));
                        if (!s.getBoolean("storyDiSeen")) {
                            s.putBoolean("storyDiSeen", true);
                            say(p, "Кажется, кто-то наблюдает за вами издалека...");
                        }
                    }
                    // Retry promptly if terrain or unloaded chunks prevented a sighting.
                    s.putInt("diGlimpse", seen ? 4 : 1);
                } else {
                    if (glimpse == 1) p.playNotifySound(SoundEvents.WARDEN_STEP, SoundSource.AMBIENT, .18f, 1.3f);
                    s.putInt("diGlimpse", glimpse - 1);
                }
            } else {
                s.putInt("diGlimpse", 0);
                s.putInt("diApproachStage", 0);
            }
            if (dopamine > 0 || protection > 0 || s.getBoolean("greyActive")) {
                s.putInt("diCountdown", 0);
                return;
            }
            int countdown = s.getInt("diCountdown");
            if (countdown <= 0) {
                // Allow time for the distant and closer sightings when zero is reached suddenly;
                // do not wait forever if the surroundings cannot fit an entity.
                s.putInt("diCountdown", s.getInt("diApproachStage") < 2 ? 12 : 3);
                return;
            }
            if (countdown > 1) s.putInt("diCountdown", countdown - 1);
            else { s.putInt("diCountdown", 0); enter(p, s); }
            return;
        }
        if (!s.getBoolean("greyActive")) return;
        if (s.getInt("greyVillageVersion") < 1) village((ServerLevel)p.level(), p, s);
        DFcraft.applyGreySlowness(p);
        if (p.getY() < 60) {
            BlockPos start = pos(p, 3, 65, 4);
            p.teleportTo((ServerLevel)p.level(), start.getX()+.5, start.getY(), start.getZ()+.5, Set.of(), p.getYRot(), p.getXRot());
        }
        if (p.tickCount % 20 == 0) {
            int timer = s.getInt("greyDiTimer");
            if (timer <= 0) {
                boolean seen = apparition(p, 1);
                s.putInt("greyDiTimer", seen ? 10 : 2);
            } else s.putInt("greyDiTimer", timer - 1);
        }
    }

    @SubscribeEvent public void use(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || !inside(p) || event.getHand() != InteractionHand.MAIN_HAND) return;
        event.setCanceled(true);
        CompoundTag s = DFcraft.state(p);
        if (!s.getBoolean("greyActive") || !p.level().dimension().equals(DIMENSION)) return;
        for (int i = 0; i < LECTERN_X.length; i++) {
            BlockPos lectern = pos(p, LECTERN_X[i], 65, 4);
            if (!event.getPos().equals(lectern) || !near(p, lectern)) continue;
            if (s.getInt("greySolved") == 7) { exit(p, s); return; }
            if ((s.getInt("greySolved") & (1 << i)) != 0) {
                say(p, "Это задание уже решено. Найдите оставшиеся кафедры.");
                return;
            }
            s.putInt("greySelected", i);
            PhoneNetwork.openTrial(p, RussianTrial.options(s.getInt("greyQuestion" + i)), "");
            return;
        }
    }

    @SubscribeEvent public void preventBreak(BlockEvent.BreakEvent e) {
        if (e.getPlayer() instanceof ServerPlayer p && inside(p)) e.setCanceled(true);
    }
    @SubscribeEvent public void preventPlace(BlockEvent.EntityPlaceEvent e) {
        if (e.getEntity() instanceof ServerPlayer p && inside(p)) e.setCanceled(true);
    }
    @SubscribeEvent public void preventDeath(LivingDeathEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || !inside(p) || !DFcraft.state(p).getBoolean("greyActive")) return;
        e.setCanceled(true);
        p.setHealth(p.getMaxHealth());
        p.getFoodData().setFoodLevel(20);
        BlockPos spawn = pos(p, 3, 65, 4);
        p.teleportTo((ServerLevel)p.level(), spawn.getX() + .5, 65, spawn.getZ() + .5, Set.of(), p.getYRot(), p.getXRot());
    }
}
