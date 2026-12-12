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
        ResourceLocation.fromNamespaceAndPath("dfcraft", "grey_world"));

    static boolean inside(Player player) { return player.level().dimension().equals(DIMENSION); }
    private static void say(ServerPlayer p, String text) { p.sendSystemMessage(Component.literal(text)); }
    private static int originX(UUID id) { return ((int)(id.getMostSignificantBits() & 0x3ffffL) - 131072) * 64; }
    private static int originZ(UUID id) { return ((int)(id.getLeastSignificantBits() & 0x3ffffL) - 131072) * 64; }
    private static BlockPos pos(ServerPlayer p, int x, int y, int z) {
        return new BlockPos(originX(p.getUUID()) + x, y, originZ(p.getUUID()) + z);
    }
    private static boolean near(ServerPlayer p, BlockPos b) { return p.distanceToSqr(b.getX() + .5, b.getY() + .5, b.getZ() + .5) < 16; }

    private static void build(ServerLevel level, ServerPlayer player) {
        // The dimension is void: each player's area is generated only on first entry.
        int ox = originX(player.getUUID()), oz = originZ(player.getUUID());
        for (int x = 0; x <= 32; x++) for (int z = 0; z <= 8; z++) for (int y = 64; y <= 70; y++) {
            boolean boundary = x == 0 || x == 32 || z == 0 || z == 8 || y == 64 || y == 70 || x == 8 || x == 24;
            level.setBlockAndUpdate(new BlockPos(ox + x, y, oz + z),
                boundary ? Blocks.GRAY_CONCRETE.defaultBlockState() : Blocks.AIR.defaultBlockState());
        }
        // Alternating openings create a traversable zig-zag maze rather than a straight corridor.
        for (int x : new int[]{11, 15, 19, 22}) {
            int opening = (x == 11 || x == 19) ? 6 : 2;
            for (int z = 1; z < 8; z++) if (z != opening)
                for (int y = 65; y < 70; y++)
                    level.setBlockAndUpdate(pos(player, x, y, z), Blocks.GRAY_CONCRETE.defaultBlockState());
        }
        level.setBlockAndUpdate(pos(player, 4, 65, 4), Blocks.IRON_BLOCK.defaultBlockState());
        level.setBlockAndUpdate(pos(player, 12, 65, 2), Blocks.REDSTONE_LAMP.defaultBlockState());
        level.setBlockAndUpdate(pos(player, 16, 65, 6), Blocks.REDSTONE_LAMP.defaultBlockState());
        level.setBlockAndUpdate(pos(player, 21, 65, 2), Blocks.REDSTONE_LAMP.defaultBlockState());
        level.setBlockAndUpdate(pos(player, 29, 65, 4), Blocks.LECTERN.defaultBlockState());
        // Fixed lighting is supplied by a few ceiling blocks; no client-side shader is required.
        for (int x = 3; x < 32; x += 5) level.setBlockAndUpdate(pos(player, x, 70, 4), Blocks.SEA_LANTERN.defaultBlockState());
    }
    private static void door(ServerLevel level, ServerPlayer p, int x) {
        level.setBlockAndUpdate(pos(p, x, 65, 4), Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(pos(p, x, 66, 4), Blocks.AIR.defaultBlockState());
    }
    private static boolean apparition(ServerPlayer p, int stage) {
        ServerLevel level = (ServerLevel)p.level();
        // Each successful sighting gets closer; do not generate or force-load chunks.
        double minimum = stage == 0 ? 24 : stage == 1 ? 14 : 5;
        double spread = stage == 0 ? 8 : stage == 1 ? 7 : 4;
        var look = p.getLookAngle();
        double forward = Math.atan2(look.z, look.x);
        for (int attempt = 0; attempt < 64; attempt++) {
            // Prefer the area the player is looking at, not a random point behind them.
            double angle = forward + (p.getRandom().nextDouble() - 0.5) * Math.PI / 2;
            double radius = minimum + p.getRandom().nextDouble() * spread;
            int x = (int)Math.floor(p.getX() + Math.cos(angle) * radius);
            int z = (int)Math.floor(p.getZ() + Math.sin(angle) * radius);
            for (int dy = -8; dy <= 8; dy++) {
                BlockPos spawn = new BlockPos(x, (int)Math.floor(p.getY()) + dy, z);
                if (!level.hasChunkAt(spawn) || !level.getWorldBorder().isWithinBounds(spawn) || !level.isEmptyBlock(spawn) ||
                    !level.isEmptyBlock(spawn.above()) || !level.getBlockState(spawn.below()).blocksMotion()) continue;
                DiEntity di = DFcraft.DI.get().create(level);
                if (di == null) return false;
                di.configure(p, stage);
                float yaw = (float)(Math.atan2(p.getZ() - (z + .5), p.getX() - (x + .5)) * 180.0 / Math.PI) - 90;
                di.moveTo(x + .5, spawn.getY(), z + .5, yaw, 0);
                if (!p.hasLineOfSight(di)) continue;
                di.setYHeadRot(yaw);
                if (!level.addFreshEntity(di)) return false;
                // Only the player whose apparition it is hears the cue.
                p.playNotifySound(SoundEvents.ENDERMAN_STARE, SoundSource.AMBIENT,
                    stage == 0 ? 0.22f : stage == 1 ? 0.30f : 0.38f, stage == 0 ? 0.65f : 0.80f);
                return true;
            }
        }
        return false;
    }

    private static void enter(ServerPlayer p, CompoundTag state) {
        ServerLevel grey = p.getServer().getLevel(DIMENSION);
        if (grey == null) return;
        if (state.getInt("greyBuildVersion") < 2) {
            build(grey, p);
            state.putBoolean("greyBuilt", true);
            state.putInt("greyBuildVersion", 2);
        }
        state.putString("returnDimension", p.level().dimension().location().toString());
        state.putDouble("returnX", p.getX());
        state.putDouble("returnY", p.getY());
        state.putDouble("returnZ", p.getZ());
        state.putFloat("returnYaw", p.getYRot());
        state.putFloat("returnPitch", p.getXRot());
        state.putBoolean("greyActive", true);
        state.putInt("greyStage", 0);
        state.putInt("greyQuestion", p.getRandom().nextInt(RussianTrial.count()));
        state.putInt("greyLamps", 0);
        state.putInt("greySit", 0);
        state.putString("session", "");
        state.putInt("sessionTimer", 0);
        // Reset the reusable room after a previous completed trial.
        grey.setBlockAndUpdate(pos(p, 8, 65, 4), Blocks.GRAY_CONCRETE.defaultBlockState());
        grey.setBlockAndUpdate(pos(p, 8, 66, 4), Blocks.GRAY_CONCRETE.defaultBlockState());
        grey.setBlockAndUpdate(pos(p, 24, 65, 4), Blocks.GRAY_CONCRETE.defaultBlockState());
        grey.setBlockAndUpdate(pos(p, 24, 66, 4), Blocks.GRAY_CONCRETE.defaultBlockState());
        for (int[] lamp : new int[][]{{12,2},{16,6},{21,2}})
            grey.setBlockAndUpdate(pos(p, lamp[0], 65, lamp[1]), Blocks.REDSTONE_LAMP.defaultBlockState());
        boolean moved = p.teleportTo(grey, pos(p, 3, 65, 4).getX() + .5, 65, pos(p, 3, 65, 4).getZ() + .5,
            Set.of(), p.getYRot(), p.getXRot());
        if (!moved) state.putBoolean("greyActive", false);
    }
    private static boolean relocate(ServerPlayer p, CompoundTag s) {
        ResourceLocation id = ResourceLocation.tryParse(s.getString("returnDimension"));
        ServerLevel target = id == null ? null : p.getServer().getLevel(ResourceKey.create(Registries.DIMENSION, id));
        double x = s.getDouble("returnX"), y = s.getDouble("returnY"), z = s.getDouble("returnZ");
        if (target == null || !target.isEmptyBlock(BlockPos.containing(x, y, z)) ||
            !target.isEmptyBlock(BlockPos.containing(x, y + 1, z)) ||
            target.isEmptyBlock(BlockPos.containing(x, y - 1, z))) {
            target = p.getServer().overworld();
            BlockPos spawn = target.getSharedSpawnPos();
            x = spawn.getX() + .5; y = spawn.getY() + 1; z = spawn.getZ() + .5;
        }
        if (!p.teleportTo(target, x, y, z, Set.of(), s.getFloat("returnYaw"), s.getFloat("returnPitch"))) {
            say(p, "Не удалось вернуться. Попробуйте ещё раз.");
            return false;
        }
        return true;
    }
    private static void exit(ServerPlayer p, CompoundTag s) {
        if (!inside(p) || !s.getBoolean("greyActive") || s.getInt("greyStage") < 3 || !near(p, pos(p, 29, 65, 4))) return;
        if (!relocate(p, s)) return;
        s.putInt("addiction", 0);
        s.putInt("phoneGrowStage", 0);
        s.putInt("phoneGrowTimer", 0);
        s.putInt("dopamine", 60);
        s.putInt("sugarRecovery", 0);
        s.putInt("diProtection", 300);
        s.putBoolean("greyActive", false);
        say(p, "Вы вернулись.");
    }

    static int emergencyEscape(ServerPlayer p) {
        CompoundTag s = DFcraft.state(p);
        if (!s.getBoolean("greyActive")) return 0;
        if (!relocate(p, s)) return 0;
        s.putBoolean("greyActive", false);
        s.putInt("greySit", 0);
        s.putInt("diProtection", 300);
        say(p, "Администратор вернул вас из Серого мира. Зависимость не изменена.");
        return 1;
    }

    static int answer(ServerPlayer p, String choice) {
        CompoundTag s = DFcraft.state(p);
        if (!inside(p) || !s.getBoolean("greyActive") || s.getInt("greyStage") != 2 || !near(p, pos(p, 29, 65, 4))) {
            PhoneNetwork.closeTrial(p); return 0;
        }
        if (!RussianTrial.correct(s.getInt("greyQuestion"), choice)) {
            PhoneNetwork.openTrial(p, RussianTrial.options(s.getInt("greyQuestion")), "Ответ неверный. Попробуйте ещё раз.");
            return 0;
        }
        s.putInt("greyStage", 3);
        PhoneNetwork.closeTrial(p);
        exit(p, s);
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
        event.getDispatcher().register(Commands.literal("dfcraft_admin").requires(OwnerAccess::allowed)
            .then(Commands.literal("escape").then(Commands.argument("player", EntityArgument.player())
                .executes(c -> {
                    ServerPlayer target = EntityArgument.getPlayer(c, "player");
                    int result = emergencyEscape(target);
                    if (result == 0) result = NazarArena.emergencyEscape(target);
                    return result;
                }))));
    }

    @SubscribeEvent public void tick(TickEvent.PlayerTickEvent.Post event) {
        if (!(event.player instanceof ServerPlayer p)) return;
        CompoundTag s = DFcraft.state(p);
        if (NazarArena.inside(p)) return;
        if (!inside(p) && s.getBoolean("greyActive")) {
            ServerLevel grey = p.getServer().getLevel(DIMENSION);
            if (grey != null) {
                BlockPos start = pos(p, 3, 65, 4);
                p.teleportTo(grey, start.getX()+.5, start.getY(), start.getZ()+.5, Set.of(), p.getYRot(), p.getXRot());
            }
            return;
        }
        if (!inside(p)) {
            if (p.tickCount % 20 != 0) return;
            int protection = s.getInt("diProtection");
            if (protection > 0) s.putInt("diProtection", protection - 1);
            int dopamine = s.getInt("dopamine");
            if (dopamine <= 15) {
                int glimpse = s.getInt("diGlimpse");
                if (glimpse <= 0) {
                    int stage = Math.clamp(s.getInt("diApproachStage"), 0, 2);
                    boolean seen = apparition(p, stage);
                    if (seen) s.putInt("diApproachStage", Math.min(2, stage + 1));
                    // Retry promptly if terrain or unloaded chunks prevented a sighting.
                    s.putInt("diGlimpse", seen ? 7 : 2);
                } else s.putInt("diGlimpse", glimpse - 1);
            } else {
                s.putInt("diGlimpse", 0);
                s.putInt("diApproachStage", 0);
            }
            if (dopamine > 0 || protection > 0 || s.getBoolean("greyActive")) {
                s.putInt("diCountdown", 0);
                return;
            }
            int countdown = s.getInt("diCountdown");
            if (countdown <= 0) { s.putInt("diCountdown", 3); return; }
            if (countdown > 1) s.putInt("diCountdown", countdown - 1);
            else { s.putInt("diCountdown", 0); enter(p, s); }
            return;
        }
        if (!s.getBoolean("greyActive")) return;
        if (p.getY() < 60) {
            BlockPos start = pos(p, 3, 65, 4);
            p.teleportTo((ServerLevel)p.level(), start.getX()+.5, start.getY(), start.getZ()+.5, Set.of(), p.getYRot(), p.getXRot());
        }
        int sit = s.getInt("greySit");
        if (sit > 0 && p.tickCount % 20 == 0) {
            if (!near(p, pos(p, 4, 65, 4))) { s.putInt("greySit", 0); say(p, "Пауза прервана."); return; }
            sit--;
            s.putInt("greySit", sit);
            if (sit == 0) {
                s.putInt("greyStage", 1);
                s.putInt("addiction", Math.max(0, s.getInt("addiction") - 20));
                door((ServerLevel)p.level(), p, 8);
                say(p, "Дверь открылась. Найдите три неосвещённых светильника.");
            }
        }
    }

    @SubscribeEvent public void use(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || !inside(p) || event.getHand() != InteractionHand.MAIN_HAND) return;
        event.setCanceled(true);
        CompoundTag s = DFcraft.state(p);
        if (!s.getBoolean("greyActive")) return;
        BlockPos clicked = event.getPos();
        if (clicked.equals(pos(p, 4, 65, 4)) && s.getInt("greyStage") == 0 && s.getInt("greySit") == 0) {
            s.putInt("greySit", 60);
            say(p, "Останьтесь рядом с железным блоком на 60 секунд.");
            return;
        }
        if (s.getInt("greyStage") == 1) {
            int[][] lamps = {{12,2},{16,6},{21,2}};
            for (int i = 0; i < lamps.length; i++) {
                if (!clicked.equals(pos(p, lamps[i][0], 65, lamps[i][1]))) continue;
                int bit = 1 << i, mask = s.getInt("greyLamps");
                if ((mask & bit) != 0) return;
                mask |= bit;
                s.putInt("greyLamps", mask);
                s.putInt("addiction", Math.max(0, s.getInt("addiction") - 20));
                ((ServerLevel)p.level()).setBlockAndUpdate(clicked, Blocks.SEA_LANTERN.defaultBlockState());
                if (mask == 7) {
                    s.putInt("greyStage", 2);
                    door((ServerLevel)p.level(), p, 24);
                    say(p, "Открыт проход к кафедре. Решите задание, чтобы вернуться.");
                }
                return;
            }
        }
        if (clicked.equals(pos(p, 29, 65, 4)) && s.getInt("greyStage") == 2 && near(p, clicked)) {
            PhoneNetwork.openTrial(p, RussianTrial.options(s.getInt("greyQuestion")), "");
        } else if (clicked.equals(pos(p, 29, 65, 4)) && s.getInt("greyStage") >= 3 && near(p, clicked)) {
            exit(p, s);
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
