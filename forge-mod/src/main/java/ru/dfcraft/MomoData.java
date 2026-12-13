package ru.dfcraft;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/** World-persistent one-time unlock/death state for the Momo companion. */
public final class MomoData extends SavedData {
    private boolean spawned;
    private boolean dead;

    private static MomoData load(CompoundTag tag, HolderLookup.Provider registries) {
        MomoData data = new MomoData();
        data.spawned = tag.getBoolean("spawned");
        data.dead = tag.getBoolean("dead");
        return data;
    }

    @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putBoolean("spawned", spawned);
        tag.putBoolean("dead", dead);
        return tag;
    }

    static MomoData of(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
            new SavedData.Factory<>(MomoData::new, MomoData::load, null), "dfcraft_momo");
    }

    boolean spawned() { return spawned; }
    boolean dead() { return dead; }

    void markSpawned() {
        if (!spawned) {
            spawned = true;
            setDirty();
        }
    }

    void markDead() {
        boolean changed = !dead || !spawned;
        spawned = true;
        dead = true;
        if (changed) setDirty();
    }
}
