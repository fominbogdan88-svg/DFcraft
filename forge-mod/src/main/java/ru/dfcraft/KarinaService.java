package ru.dfcraft;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.util.ArrayList;
import java.util.List;

/** Creates one persistent Karina companion for the world and records permanent death. */
public final class KarinaService {
    @SubscribeEvent public void playerLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer joining)) return;
        MinecraftServer server = joining.getServer();
        KarinaData data = KarinaData.of(server);
        if (data.spawned() || data.dead()) return;

        ServerPlayer target = randomPlayer(server);
        if (target == null && joining.isAlive() && !joining.isSpectator()) target = joining;
        if (target == null) return;
        ServerLevel level = (ServerLevel)target.level();
        BlockPos spawn = findSafePosition(level, target);
        if (spawn == null) return;

        KarinaEntity karina = DFcraft.KARINA.get().create(level);
        if (karina == null) return;
        karina.setFollowTarget(target.getUUID());
        karina.moveTo(spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5, target.getYRot(), 0.0f);
        if (!level.noCollision(karina)) {
            karina.discard();
            return;
        }
        if (level.addFreshEntity(karina)) data.markSpawned();
        else karina.discard();
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void death(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof KarinaEntity karina) || karina instanceof MomoEntity ||
            !(karina.level() instanceof ServerLevel level)) return;
        KarinaData.of(level.getServer()).markDead();
    }

    /** Uniformly selects a living, non-spectator player from all dimensions. */
    static ServerPlayer randomPlayer(MinecraftServer server) {
        List<ServerPlayer> candidates = new ArrayList<>();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (player.isAlive() && !player.isSpectator()) candidates.add(player);
        }
        return candidates.isEmpty()
            ? null
            : candidates.get(server.overworld().getRandom().nextInt(candidates.size()));
    }

    /** Re-targets among players in Karina's current dimension if her target leaves it. */
    static ServerPlayer randomPlayer(ServerLevel level) {
        List<ServerPlayer> candidates = new ArrayList<>();
        for (ServerPlayer player : level.players()) {
            if (player.isAlive() && !player.isSpectator()) candidates.add(player);
        }
        return candidates.isEmpty() ? null : candidates.get(level.getRandom().nextInt(candidates.size()));
    }

    static BlockPos findSafePosition(ServerLevel level, Player target) {
        BlockPos origin = target.blockPosition();
        int[] verticalOffsets = {0, 1, -1, 2, -2};
        for (int radius = 1; radius <= 4; radius++) {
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
                        return pos.immutable();
                    }
                }
            }
        }
        return null;
    }
}
