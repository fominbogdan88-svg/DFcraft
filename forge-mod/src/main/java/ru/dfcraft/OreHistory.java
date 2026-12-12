package ru.dfcraft;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.util.HashSet;
import java.util.Set;

/** Per-dimension persistent provenance for ore blocks placed while the mod is active. */
public final class OreHistory extends SavedData {
    private static final String KEY = "dfcraft_placed_ores";
    private final Set<Long> placed = new HashSet<>();

    private static OreHistory load(CompoundTag data, HolderLookup.Provider registries) {
        OreHistory history = new OreHistory();
        for (long position : data.getLongArray("positions")) history.placed.add(position);
        return history;
    }

    @Override public CompoundTag save(CompoundTag out, HolderLookup.Provider registries) {
        out.putLongArray("positions", placed.stream().mapToLong(Long::longValue).toArray());
        return out;
    }

    private static OreHistory of(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(new SavedData.Factory<>(OreHistory::new, OreHistory::load, null), KEY);
    }

    private void mark(BlockPos pos) {
        if (placed.add(pos.asLong())) setDirty();
    }
    private boolean consumeMark(BlockPos pos) {
        if (!placed.remove(pos.asLong())) return false;
        setDirty();
        return true;
    }

    private static int reward(Block block) {
        if (block == Blocks.COAL_ORE || block == Blocks.DEEPSLATE_COAL_ORE ||
            block == Blocks.COPPER_ORE || block == Blocks.DEEPSLATE_COPPER_ORE || block == Blocks.NETHER_QUARTZ_ORE) return 1;
        if (block == Blocks.IRON_ORE || block == Blocks.DEEPSLATE_IRON_ORE ||
            block == Blocks.GOLD_ORE || block == Blocks.DEEPSLATE_GOLD_ORE || block == Blocks.NETHER_GOLD_ORE ||
            block == Blocks.REDSTONE_ORE || block == Blocks.DEEPSLATE_REDSTONE_ORE ||
            block == Blocks.LAPIS_ORE || block == Blocks.DEEPSLATE_LAPIS_ORE) return 2;
        if (block == Blocks.DIAMOND_ORE || block == Blocks.DEEPSLATE_DIAMOND_ORE ||
            block == Blocks.EMERALD_ORE || block == Blocks.DEEPSLATE_EMERALD_ORE || block == Blocks.ANCIENT_DEBRIS) return 4;
        return 0;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (event.isCanceled() || !(event.getLevel() instanceof ServerLevel level) ||
            reward(event.getPlacedBlock().getBlock()) == 0) return;
        of(level).mark(event.getPos());
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onBreak(BlockEvent.BreakEvent event) {
        if (event.isCanceled() || !(event.getLevel() instanceof ServerLevel level)) return;
        int value = reward(event.getState().getBlock());
        if (value == 0) return;
        // Remove provenance even for creative/fake players so the saved set doesn't retain stale positions.
        boolean wasPlaced = of(level).consumeMark(event.getPos());
        if (wasPlaced || !(event.getPlayer() instanceof ServerPlayer player) || level.getServer().getPlayerList().getPlayer(player.getUUID()) != player ||
            player.isCreative() || player.isSpectator() || GreyWorld.inside(player) ||
            !ForgeHooks.isCorrectToolForDrops(event.getState(), player)) return;
        DFcraft.naturalReward(player, value);
    }
}
