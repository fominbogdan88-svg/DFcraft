package ru.dfcraft;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Temporary, server-authoritative LIPSTICK domain; it never rewrites block entities. */
public final class LipstickDomain {
    private static final int MAX_RADIUS = 8;
    private static final int EXPANSION_STEP_TICKS = 6;
    private static final int HEIGHT = 6;
    private static final int CLOSE_RING_INTERVAL = 2;
    private static final int CLIENT_UPDATE = Block.UPDATE_CLIENTS;
    private static final ItemParticleOption DIAMOND_PARTICLE =
        new ItemParticleOption(ParticleTypes.ITEM, new ItemStack(Items.DIAMOND));
    private static final BlockState[] DANCE_FLOOR = {
        Blocks.MAGENTA_CONCRETE.defaultBlockState(),
        Blocks.PURPLE_GLAZED_TERRACOTTA.defaultBlockState(),
        Blocks.CYAN_CONCRETE.defaultBlockState(),
        Blocks.PINK_CONCRETE.defaultBlockState(),
        Blocks.SEA_LANTERN.defaultBlockState()
    };
    // Only ordinary terrain is temporarily skinned. Containers, furnaces, machines,
    // redstone components, modded blocks and every block entity remain untouched.
    private static final Set<Block> SAFE_TERRAIN = Set.of(
        Blocks.GRASS_BLOCK, Blocks.DIRT, Blocks.COARSE_DIRT, Blocks.ROOTED_DIRT,
        Blocks.PODZOL, Blocks.MYCELIUM, Blocks.MOSS_BLOCK, Blocks.CLAY,
        Blocks.STONE, Blocks.GRANITE, Blocks.DIORITE, Blocks.ANDESITE, Blocks.TUFF,
        Blocks.COBBLESTONE, Blocks.MOSSY_COBBLESTONE, Blocks.DEEPSLATE, Blocks.COBBLED_DEEPSLATE,
        Blocks.SAND, Blocks.RED_SAND, Blocks.GRAVEL, Blocks.SNOW_BLOCK,
        Blocks.NETHERRACK, Blocks.BASALT, Blocks.BLACKSTONE, Blocks.SOUL_SOIL,
        Blocks.CRIMSON_NYLIUM, Blocks.WARPED_NYLIUM, Blocks.END_STONE
    );

    private static final Map<UUID, Domain> ACTIVE = new HashMap<>();
    private static final Map<ServerLevel, Set<BlockPos>> CLAIMED_FLOOR = new HashMap<>();

    public LipstickDomain() { }

    /** Start or resume the effect; repeated heartbeats never restart its expansion. */
    static void start(ServerPlayer player) {
        if (!(player.level() instanceof ServerLevel level) || !shouldRun(player)) return;
        UUID id = player.getUUID();
        Domain current = ACTIVE.get(id);
        if (current != null && current.level == level && !current.tooFar(player)) {
            boolean wasClosing = current.closing;
            current.resume();
            if (wasClosing) PhoneNetwork.lipstickAlert(player, 60);
            return;
        }
        if (current != null) {
            current.restoreAll();
            if (!current.floor.isEmpty()) return;
            ACTIVE.remove(id);
        }
        Domain domain = new Domain(player, level);
        ACTIVE.put(id, domain);
        PhoneNetwork.lipstickAlert(player, 60);
        player.playNotifySound(SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.PLAYERS, 0.75f, 0.72f);
        level.sendParticles(ParticleTypes.FIREWORK, player.getX(), player.getY() + 1.4, player.getZ(),
            36, 1.2, 0.8, 1.2, 0.08);
        level.sendParticles(ParticleTypes.END_ROD, player.getX(), player.getY() + 1.2, player.getZ(),
            24, 1.1, 0.7, 1.1, 0.05);
    }

    /** Let the barrier contract and restore the floor over a short closing animation. */
    static void release(ServerPlayer player) {
        Domain domain = ACTIVE.get(player.getUUID());
        if (domain != null) domain.beginClosing();
    }

    /** Immediate cleanup for logout, respawn, and server shutdown. */
    static void stopNow(ServerPlayer player) {
        UUID id = player.getUUID();
        Domain domain = ACTIVE.get(id);
        if (domain == null) return;
        domain.restoreAll();
        if (domain.floor.isEmpty()) ACTIVE.remove(id);
    }

    private static boolean shouldRun(ServerPlayer player) {
        var state = DFcraft.state(player);
        boolean hasPhone = player.getInventory().items.stream().anyMatch(stack -> stack.is(DFcraft.PHONE.get())) ||
            player.getOffhandItem().is(DFcraft.PHONE.get());
        return hasPhone && !state.getBoolean("freedom") && !state.getBoolean("diBargain") &&
            state.getBoolean("spotifyActive") && !state.getBoolean("spotifyPaused") &&
            state.getInt("lipstickLease") > 0 && !GreyWorld.inside(player) && !NazarArena.inside(player);
    }

    @SubscribeEvent
    public void playerTick(TickEvent.PlayerTickEvent.Post event) {
        if (!(event.player instanceof ServerPlayer player)) return;
        UUID id = player.getUUID();
        Domain domain = ACTIVE.get(id);
        if (shouldRun(player)) {
            // Only a client confirmation sent after its sound instance becomes active
            // (or a later active-track heartbeat) may create a fresh domain.
            if (domain == null) return;
            ServerLevel level = (ServerLevel)player.level();
            if (domain.level != level || domain.tooFar(player)) {
                domain.restoreAll();
                if (!domain.floor.isEmpty()) return;
                ACTIVE.remove(id);
                domain = null;
            }
            if (domain == null) {
                domain = new Domain(player, level);
                ACTIVE.put(id, domain);
            } else if (domain.closing) {
                domain.resume();
            }
            domain.tickOpen();
        } else if (domain != null) {
            domain.beginClosing();
            if (domain.tickClosing()) ACTIVE.remove(id);
        }
    }

    @SubscribeEvent
    public void breakTemporaryFloor(BlockEvent.BreakEvent event) {
        if (event.getLevel() instanceof ServerLevel level && isClaimed(level, event.getPos()))
            event.setCanceled(true);
    }

    @SubscribeEvent
    public void placeOnTemporaryFloor(BlockEvent.EntityPlaceEvent event) {
        if (event.getLevel() instanceof ServerLevel level && isClaimed(level, event.getPos()))
            event.setCanceled(true);
    }

    @SubscribeEvent
    public void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) stopNow(player);
    }

    @SubscribeEvent
    public void respawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) stopNow(player);
    }

    @SubscribeEvent
    public void serverStopping(ServerStoppingEvent event) {
        for (Domain domain : new ArrayList<>(ACTIVE.values())) domain.restoreAll();
        ACTIVE.clear();
        CLAIMED_FLOOR.clear();
    }

    private static boolean isClaimed(ServerLevel level, BlockPos pos) {
        Set<BlockPos> positions = CLAIMED_FLOOR.get(level);
        return positions != null && positions.contains(pos);
    }

    private static void claim(ServerLevel level, BlockPos pos) {
        CLAIMED_FLOOR.computeIfAbsent(level, ignored -> new HashSet<>()).add(pos.immutable());
    }

    private static void unclaim(ServerLevel level, BlockPos pos) {
        Set<BlockPos> positions = CLAIMED_FLOOR.get(level);
        if (positions == null) return;
        positions.remove(pos);
        if (positions.isEmpty()) CLAIMED_FLOOR.remove(level);
    }

    private static final class TileSnapshot {
        private final BlockState original;
        private BlockState applied;
        private TileSnapshot(BlockState original, BlockState applied) {
            this.original = original;
            this.applied = applied;
        }
    }

    private static final class Domain {
        private final ServerLevel level;
        private final int centerX;
        private final int floorY;
        private final int centerZ;
        private final Map<BlockPos, TileSnapshot> floor = new LinkedHashMap<>();
        private int age;
        private int radius;
        private int closeAge;
        private boolean closing;

        private Domain(ServerPlayer player, ServerLevel level) {
            this.level = level;
            BlockPos playerBlock = player.blockPosition();
            BlockPos floorBlock = player.getOnPos();
            this.centerX = playerBlock.getX();
            this.floorY = floorBlock.getY();
            this.centerZ = playerBlock.getZ();
        }

        private boolean tooFar(ServerPlayer player) {
            double dx = player.getX() - (centerX + 0.5);
            double dz = player.getZ() - (centerZ + 0.5);
            double limit = MAX_RADIUS + 5.0;
            return dx * dx + dz * dz > limit * limit;
        }

        private void beginClosing() {
            if (closing) return;
            closing = true;
            closeAge = 0;
            level.sendParticles(ParticleTypes.PORTAL, centerX + 0.5, floorY + 3.0, centerZ + 0.5,
                42, Math.max(1, radius), 1.5, Math.max(1, radius), 0.08);
        }

        private void resume() {
            if (closing) age = Math.max(0, (radius - 1) * EXPANSION_STEP_TICKS);
            closing = false;
            closeAge = 0;
        }

        private void tickOpen() {
            age++;
            int targetRadius = Math.min(MAX_RADIUS, 1 + age / EXPANSION_STEP_TICKS);
            if (targetRadius > radius) {
                for (int ring = radius + 1; ring <= targetRadius; ring++) addRing(ring);
                radius = targetRadius;
            }
            if (age % 8 == 0) flashFloor();
            if (age % 3 == 0) drawBarrier();
            if (age % 2 == 0) diamondRain();
            if (age % 6 == 0) danceSparks();
        }

        private void addRing(int ring) {
            int outer = ring * ring;
            int inner = (ring - 1) * (ring - 1);
            for (int dx = -ring; dx <= ring; dx++) {
                for (int dz = -ring; dz <= ring; dz++) {
                    int distance = dx * dx + dz * dz;
                    if (distance > outer || (ring > 1 && distance <= inner)) continue;
                    addFloorTile(dx, dz);
                }
            }
        }

        private void addFloorTile(int dx, int dz) {
            BlockPos pos = new BlockPos(centerX + dx, floorY, centerZ + dz).immutable();
            if (!level.hasChunkAt(pos) || isClaimed(level, pos)) return;
            BlockState original = level.getBlockState(pos);
            if (!SAFE_TERRAIN.contains(original.getBlock()) || !original.isSolidRender(level, pos) ||
                original.hasBlockEntity() || level.getBlockEntity(pos) != null || !level.getFluidState(pos).isEmpty()) return;

            BlockState temporary = palette(pos, age);
            if (!level.setBlock(pos, temporary, CLIENT_UPDATE)) return;
            floor.put(pos, new TileSnapshot(original, temporary));
            claim(level, pos);
        }

        private BlockState palette(BlockPos pos, int pulse) {
            int index = Math.floorMod(pos.getX() * 31 + pos.getZ() * 17 + pulse / 8, DANCE_FLOOR.length);
            return DANCE_FLOOR[index];
        }

        private void flashFloor() {
            for (BlockPos pos : new ArrayList<>(floor.keySet())) {
                TileSnapshot snapshot = floor.get(pos);
                if (snapshot == null) continue;
                if (!level.getBlockState(pos).equals(snapshot.applied) || level.getBlockEntity(pos) != null) {
                    restoreTile(pos);
                    continue;
                }
                BlockState next = palette(pos, age);
                if (!next.equals(snapshot.applied) && level.setBlock(pos, next, CLIENT_UPDATE)) snapshot.applied = next;
            }
        }

        private void drawBarrier() {
            int points = 24;
            double radiusNow = Math.max(1.0, radius);
            for (int i = 0; i < points; i++) {
                double angle = Math.PI * 2.0 * i / points;
                double x = centerX + 0.5 + Math.cos(angle) * radiusNow;
                double z = centerZ + 0.5 + Math.sin(angle) * radiusNow;
                level.sendParticles(ParticleTypes.END_ROD, x, floorY + 1.4, z, 1, 0, 0, 0, 0.01);
                if ((i & 1) == 0) {
                    level.sendParticles(ParticleTypes.WITCH, x, floorY + 3.2, z, 1, 0, 0, 0, 0.01);
                    level.sendParticles(ParticleTypes.HAPPY_VILLAGER, x, floorY + HEIGHT, z, 1, 0, 0, 0, 0.01);
                }
                if ((i & 3) == 0) {
                    for (int y = 2; y < HEIGHT; y += 2)
                        level.sendParticles(ParticleTypes.PORTAL, x, floorY + y, z, 1, 0.02, 0.04, 0.02, 0.02);
                }
            }
            level.sendParticles(ParticleTypes.FIREWORK, centerX + 0.5, floorY + 2.0, centerZ + 0.5,
                3, radiusNow / 2.0, 0.5, radiusNow / 2.0, 0.04);
        }

        private void diamondRain() {
            // Item particles fall naturally, so spawn a broad, conspicuous shower well
            // above the whole dance floor rather than a couple of near-ground sparks.
            var random = level.getRandom();
            int count = 10 + radius;
            for (int i = 0; i < count; i++) {
                double x = centerX + 0.5 + (random.nextDouble() * 2.0 - 1.0) * Math.max(1, radius);
                double z = centerZ + 0.5 + (random.nextDouble() * 2.0 - 1.0) * Math.max(1, radius);
                double y = floorY + HEIGHT + 10.0 + random.nextDouble() * 8.0;
                level.sendParticles(DIAMOND_PARTICLE, x, y, z, 1, 0.02, 0.04, 0.02, 0.06);
            }
        }

        private void danceSparks() {
            if (floor.isEmpty()) return;
            List<BlockPos> positions = new ArrayList<>(floor.keySet());
            int samples = Math.min(12, positions.size());
            for (int i = 0; i < samples; i++) {
                BlockPos pos = positions.get(level.getRandom().nextInt(positions.size()));
                level.sendParticles((i & 1) == 0 ? ParticleTypes.FIREWORK : ParticleTypes.HAPPY_VILLAGER,
                    pos.getX() + 0.5, pos.getY() + 1.02, pos.getZ() + 0.5, 1, 0.08, 0.02, 0.08, 0.01);
            }
        }

        private boolean tickClosing() {
            closeAge++;
            int keepRadius = Math.max(0, radius - closeAge / CLOSE_RING_INTERVAL);
            if (keepRadius < radius) {
                restoreOutsideRadius(keepRadius);
                radius = keepRadius;
            }
            if (closeAge % 3 == 0 && radius > 0) {
                level.sendParticles(ParticleTypes.PORTAL, centerX + 0.5, floorY + 2.5, centerZ + 0.5,
                    30, radius, 1.2, radius, 0.05);
                level.sendParticles(ParticleTypes.END_ROD, centerX + 0.5, floorY + 1.5, centerZ + 0.5,
                    18, radius / 2.0, 0.5, radius / 2.0, 0.02);
            }
            if (closeAge >= (MAX_RADIUS + 1) * CLOSE_RING_INTERVAL || (radius == 0 && floor.isEmpty())) {
                restoreAll();
                return floor.isEmpty();
            }
            return false;
        }

        private void restoreOutsideRadius(int keepRadius) {
            int keepSquared = keepRadius * keepRadius;
            for (BlockPos pos : new ArrayList<>(floor.keySet())) {
                int dx = pos.getX() - centerX;
                int dz = pos.getZ() - centerZ;
                if (keepRadius == 0 || dx * dx + dz * dz > keepSquared) restoreTile(pos);
            }
        }

        private void restoreTile(BlockPos pos) {
            TileSnapshot snapshot = floor.get(pos);
            if (snapshot == null) return;
            if (!level.hasChunkAt(pos)) level.getChunkAt(pos);
            // This is a protected cosmetic tile: even an unexpected overwrite is
            // rolled back to the saved source block when its tile expires.
            if (!level.getBlockState(pos).equals(snapshot.original))
                level.setBlock(pos, snapshot.original, CLIENT_UPDATE);
            if (!level.getBlockState(pos).equals(snapshot.original) || level.getBlockEntity(pos) != null) return;
            floor.remove(pos);
            unclaim(level, pos);
        }

        private void restoreAll() {
            for (BlockPos pos : new ArrayList<>(floor.keySet())) restoreTile(pos);
            closing = true;
        }
    }
}
