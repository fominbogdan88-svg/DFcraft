package ru.dfcraft;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

public final class NazarResults extends SavedData {
    private final Set<UUID> won = new HashSet<>();
    private static NazarResults load(CompoundTag tag, HolderLookup.Provider registries) {
        NazarResults result = new NazarResults();
        CompoundTag victories = tag.getCompound("victories");
        for (String id : victories.getAllKeys()) {
            try { if (victories.getBoolean(id)) result.won.add(UUID.fromString(id)); }
            catch (IllegalArgumentException ignored) { }
        }
        return result;
    }
    @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        CompoundTag victories = new CompoundTag();
        for (UUID id : won) victories.putBoolean(id.toString(), true);
        tag.put("victories", victories);
        return tag;
    }
    static NazarResults of(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(new SavedData.Factory<>(NazarResults::new, NazarResults::load, null), "dfcraft_nazar_results");
    }
    boolean won(UUID boss) { return won.contains(boss); }
    void record(UUID boss) { if (won.add(boss)) setDirty(); }
}
